package com.editora.tray;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * Start the ADE at login, per person and per OS (docs/ade-tray.md, "Start at login"; Pauta TRAY-06 and TRAY-07): an
 * XDG autostart entry on Linux (GNOME, KDE and the rest read {@code ~/.config/autostart}), a LaunchAgent on macOS, the
 * {@code HKCU} Run value on Windows. The installers never write it (they run for every account), and the entry itself
 * is the one truth, with no setting beside it to drift: turned off in GNOME Tweaks, KDE's Autostart page or Task
 * Manager, the box shows unticked. Only "start behind the tray icon" is a setting ({@code adeStartInTray}), written
 * into the entry as {@code --minimized}. Torrenta's {@code Autostart}, with Editora's names.
 *
 * <p>Only an installed Editora can do it: jpackage's launcher sets {@code jpackage.app-path} (an AppImage's own path
 * is {@code $APPIMAGE}, the mount being temporary), and a run from source has nothing worth starting at login. Every
 * call may block on the file system or {@code reg.exe}: never on the FX thread.
 */
public final class Autostart {

    /** What a change or a look came to; the Settings row turns it into words. */
    public enum Result {
        /** The entry is there and runs. */
        ON,
        /** No entry, or one turned off by the person. */
        OFF,
        /** Not an installed Editora: nothing to start. */
        NOT_INSTALLED,
        /** The file or {@code reg} failed; the log has why. */
        FAILED
    }

    /** Runs a command and answers its exit status and output; the tests answer instead. */
    @FunctionalInterface
    public interface Exec {
        Answer run(List<String> argv) throws IOException, InterruptedException;
    }

    /** A command's exit status and standard output. */
    public record Answer(int exit, String output) {}

    private static final Logger LOG = Logger.getLogger(Autostart.class.getName());

    private final Os.Kind os;
    private final Optional<String> launcher;
    private final Path home;
    private final Map<String, String> env;
    private final Exec exec;

    public Autostart(Os.Kind os, Optional<String> launcher, Path home, Map<String, String> env, Exec exec) {
        this.os = os;
        this.launcher = launcher.filter(path -> !path.isBlank());
        this.home = home;
        this.env = env;
        this.exec = exec;
    }

    /** This machine: the OS, the launcher this process came from, the real home and environment. */
    public static Autostart here() {
        Map<String, String> env = System.getenv();
        return new Autostart(
                Os.current(),
                launcher(Os.current(), System.getProperty("jpackage.app-path"), env.get("APPIMAGE")),
                Path.of(System.getProperty("user.home", ".")),
                env,
                Autostart::runQuietly);
    }

    /**
     * The program a login should start: an AppImage's own file on Linux (its {@code jpackage.app-path} is inside a
     * mount that goes with the process), else jpackage's launcher, else none: an {@code $APPIMAGE} with no jpackage
     * launcher is another program's (a test run from inside one). Pure.
     */
    static Optional<String> launcher(Os.Kind os, @Nullable String appPath, @Nullable String appImage) {
        if (appPath == null || appPath.isBlank()) {
            return Optional.empty();
        }
        if (os == Os.Kind.LINUX && appImage != null && !appImage.isBlank()) {
            return Optional.of(appImage);
        }
        return Optional.ofNullable(appPath);
    }

    /** Whether there is anything to start: an installed launcher. */
    public boolean available() {
        return launcher.isPresent();
    }

    /** The entry as it stands: {@link Result#ON}, {@link Result#OFF} or {@link Result#NOT_INSTALLED}. */
    public Result state() {
        if (!available()) {
            return Result.NOT_INSTALLED;
        }
        try {
            return runs() ? Result.ON : Result.OFF;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not read the start-at-login entry", e);
            return Result.OFF;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.OFF;
        }
    }

    /** Writes or removes the entry and answers what is true afterwards. */
    public Result set(boolean on, boolean minimized) {
        if (!available()) {
            return Result.NOT_INSTALLED;
        }
        String path = launcher.orElseThrow();
        try {
            switch (os) {
                case LINUX -> {
                    if (on) {
                        write(linuxEntry(), AutostartSpec.linuxDesktopEntry(path, minimized, linuxIcon(path)));
                    } else {
                        Files.deleteIfExists(linuxEntry());
                    }
                }
                // No launchctl: a load would start a second Editora now (RunAtLoad), and the agent is read at the next
                // login anyway, which is the whole point.
                case MAC -> {
                    if (on) {
                        write(macEntry(), AutostartSpec.macLaunchAgent(path, minimized));
                    } else {
                        Files.deleteIfExists(macEntry());
                    }
                }
                case WINDOWS -> {
                    if (on) {
                        if (!importReg(AutostartSpec.windowsRunRegFile(path, minimized))) {
                            return Result.FAILED;
                        }
                        exec.run(AutostartSpec.windowsApprovedRemove());
                    } else {
                        Answer removed = exec.run(AutostartSpec.windowsRemove());
                        // reg.exe answers 1 for a value that is not there, which is "off" too.
                        if (removed.exit() != 0
                                && exec.run(AutostartSpec.windowsQuery()).exit() == 0) {
                            return Result.FAILED;
                        }
                    }
                }
            }
            Result now = runs() ? Result.ON : Result.OFF;
            return now == (on ? Result.ON : Result.OFF) ? now : Result.FAILED;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not change the start-at-login entry", e);
            return Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        }
    }

    /**
     * At start: an entry that runs but names another launcher (Editora moved, a new version in another folder) or the
     * other {@code --minimized} is written again; one turned off is left off. Answers whether it wrote.
     */
    public boolean refresh(boolean minimized) {
        if (!available()) {
            return false;
        }
        String path = launcher.orElseThrow();
        try {
            if (!runs()) {
                return false;
            }
            return switch (os) {
                case LINUX -> rewrite(linuxEntry(), AutostartSpec.linuxDesktopEntry(path, minimized, linuxIcon(path)));
                case MAC -> rewrite(macEntry(), AutostartSpec.macLaunchAgent(path, minimized));
                case WINDOWS -> {
                    String wanted = AutostartSpec.windowsCommand(path, minimized);
                    Optional<String> data = AutostartSpec.regQueryData(
                            exec.run(AutostartSpec.windowsQuery()).output());
                    yield data.isPresent()
                            && !data.get().equals(wanted)
                            && importReg(AutostartSpec.windowsRunRegFile(path, minimized));
                }
            };
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not refresh the start-at-login entry", e);
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private boolean runs() throws IOException, InterruptedException {
        return switch (os) {
            case LINUX ->
                Files.isRegularFile(linuxEntry())
                        && AutostartSpec.linuxEntryRuns(Files.readString(linuxEntry(), StandardCharsets.UTF_8));
            case MAC -> Files.isRegularFile(macEntry());
            case WINDOWS -> {
                if (exec.run(AutostartSpec.windowsQuery()).exit() != 0) {
                    yield false;
                }
                Answer approved = exec.run(AutostartSpec.windowsApprovedQuery());
                yield approved.exit() != 0
                        || !AutostartSpec.approvedSaysDisabled(
                                AutostartSpec.regQueryData(approved.output()).orElse(""));
            }
        };
    }

    Path linuxEntry() {
        String base = env.getOrDefault("XDG_CONFIG_HOME", "");
        Path config = base.isBlank() ? home.resolve(".config") : Path.of(base);
        return config.resolve("autostart").resolve(AutostartSpec.LINUX_FILE);
    }

    Path macEntry() {
        return home.resolve("Library").resolve("LaunchAgents").resolve(AutostartSpec.MAC_LABEL + ".plist");
    }

    /** jpackage puts the icon beside the launcher's folder: {@code /opt/editora/lib/Editora.png}. */
    static Optional<String> linuxIcon(String launcher) {
        Path bin = Path.of(launcher).getParent();
        if (bin == null || bin.getParent() == null) {
            return Optional.empty();
        }
        Path icon = bin.getParent().resolve("lib").resolve(AutostartSpec.NAME + ".png");
        return Files.isRegularFile(icon) ? Optional.of(icon.toString()) : Optional.empty();
    }

    private static boolean rewrite(Path file, String content) throws IOException {
        if (Files.readString(file, StandardCharsets.UTF_8).equals(content)) {
            return false;
        }
        write(file, content);
        return true;
    }

    /** Written beside and moved over, so a crash never leaves half an entry the desktop then reads. */
    private static void write(Path file, String content) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** UTF-16LE with a BOM, the encoding regedit exports and reg.exe reads unambiguously. */
    private boolean importReg(String content) throws IOException, InterruptedException {
        Path file = Files.createTempFile("editora-autostart", ".reg");
        try {
            Files.writeString(file, "\uFEFF" + content, StandardCharsets.UTF_16LE);
            return exec.run(AutostartSpec.windowsImport(file.toString())).exit() == 0;
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /**
     * The real {@link Exec}: {@code reg.exe} through {@link ProcessRunner#run} (parse-stable: its output is read),
     * bounded to ten seconds.
     */
    static Answer runQuietly(List<String> argv) {
        ProcessRunner.Result r = ProcessRunner.run(null, Duration.ofSeconds(10), argv);
        return new Answer(r.exit(), r.out() == null ? "" : r.out());
    }
}
