package com.editora.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;

/**
 * How the running Editora was installed, which decides how it is updated ({@link UpdateSteps}): through the package
 * manager that owns it, or by downloading the release's file for it. Worked out from {@link Facts} by {@link #of},
 * which is pure; {@link Facts#gather} reads the disk and asks dpkg and rpm, so never on the FX thread.
 */
public enum InstallKind {
    /** The Homebrew cask ({@code brew install --cask}). */
    HOMEBREW,
    /** A Mac app from the {@code .dmg}, dragged to Applications. */
    MAC_APP,
    /** The Windows {@code .msi}. */
    WINDOWS_MSI,
    /** The {@code .deb}, with the Vitrina apt repository set up: {@code apt upgrade} brings new releases. */
    APT_REPOSITORY,
    /** The {@code .deb}, installed from a downloaded file. */
    DEB,
    /** The {@code .rpm}. */
    RPM,
    /** The {@code .AppImage}. */
    APPIMAGE,
    /** The tarball, installed for one user ({@code ~/.local/editora}). */
    TARBALL_USER,
    /** The tarball, installed system-wide ({@code /opt/editora}, by root). */
    TARBALL_SYSTEM,
    /** A portable jar, run with {@code java -jar}. */
    JAR,
    /** A development build (run from the source tree). */
    DEVELOPMENT,
    /** None of the above (an app image moved somewhere of its own). */
    UNKNOWN;

    /** The package name the Linux packages install as (jpackage's default: the app name, lower case). */
    public static final String LINUX_PACKAGE = "editora";

    /**
     * What decides the kind.
     *
     * @param appPath the launcher jpackage started ({@code jpackage.app-path}), or null when not a jpackage app
     * @param appImage the {@code APPIMAGE} variable an AppImage's runtime sets, or null
     * @param javaCommand what {@code java} was started with ({@code sun.java.command}), or null
     * @param snapshot whether this is a development version
     * @param homebrewCask whether Homebrew's Caskroom holds Editora
     * @param dpkgOwned whether dpkg lists the package as installed
     * @param rpmOwned whether rpm lists the package as installed
     * @param aptRepository whether an apt source names the Vitrina repository
     */
    public record Facts(
            Os.Kind os,
            @Nullable String appPath,
            @Nullable String appImage,
            @Nullable String javaCommand,
            boolean snapshot,
            String home,
            boolean homebrewCask,
            boolean dpkgOwned,
            boolean rpmOwned,
            boolean aptRepository) {

        /** The facts about this process and this machine: reads the disk, and may run {@code rpm}. */
        public static Facts gather() {
            Os.Kind os = Os.current();
            String appPath = System.getProperty("jpackage.app-path");
            String home = System.getProperty("user.home", "");
            boolean linux = os == Os.Kind.LINUX;
            boolean mac = os == Os.Kind.MAC;
            boolean optInstall = linux && appPath != null && appPath.startsWith("/opt/" + LINUX_PACKAGE + "/");
            boolean dpkg = optInstall && Files.isRegularFile(Path.of("/var/lib/dpkg/info", LINUX_PACKAGE + ".list"));
            boolean rpm = optInstall && !dpkg && rpmOwns();
            return new Facts(
                    os,
                    appPath,
                    System.getenv("APPIMAGE"),
                    System.getProperty("sun.java.command"),
                    com.editora.base.AppInfo.isSnapshot(),
                    home,
                    mac
                            && (Files.isDirectory(Path.of("/opt/homebrew/Caskroom", LINUX_PACKAGE))
                                    || Files.isDirectory(Path.of("/usr/local/Caskroom", LINUX_PACKAGE))),
                    dpkg,
                    rpm,
                    dpkg && aptSourceNamesVitrina());
        }

        private static boolean rpmOwns() {
            if (!Files.isExecutable(Path.of("/usr/bin/rpm")) && !Files.isExecutable(Path.of("/bin/rpm"))) {
                return false;
            }
            try {
                return com.editora.process.ProcessRunner.run(
                                        null,
                                        java.time.Duration.ofSeconds(5),
                                        java.util.List.of("rpm", "-q", LINUX_PACKAGE))
                                .exit()
                        == 0;
            } catch (RuntimeException e) {
                return false;
            }
        }

        private static boolean aptSourceNamesVitrina() {
            if (names(Path.of("/etc/apt/sources.list"))) {
                return true;
            }
            try (DirectoryStream<Path> sources = Files.newDirectoryStream(Path.of("/etc/apt/sources.list.d"))) {
                for (Path source : sources) {
                    if (names(source)) {
                        return true;
                    }
                }
            } catch (IOException | RuntimeException e) {
                // no sources folder: no repository
            }
            return false;
        }

        private static boolean names(Path source) {
            try {
                return Files.isRegularFile(source)
                        && Files.size(source) < 1_000_000
                        && Files.readString(source, StandardCharsets.UTF_8).contains(VITRINA_HOST);
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }
    }

    /** The host of the Vitrina apt repository. */
    public static final String VITRINA_HOST = "vitrina-project.dev";

    /** The kind {@code facts} describe. Pure. */
    public static InstallKind of(Facts facts) {
        if (facts.appImage() != null && !facts.appImage().isBlank()) {
            return APPIMAGE;
        }
        String app = facts.appPath();
        if (app == null || app.isBlank()) {
            String cmd = facts.javaCommand() == null ? "" : facts.javaCommand().strip();
            String first = cmd.isEmpty() ? "" : cmd.split("\\s+")[0].toLowerCase(Locale.ROOT);
            if (first.endsWith(".jar")) {
                return JAR;
            }
            return facts.snapshot() ? DEVELOPMENT : UNKNOWN;
        }
        String path = app.replace('\\', '/');
        return switch (facts.os()) {
            case MAC -> facts.homebrewCask() ? HOMEBREW : path.contains(".app/") ? MAC_APP : UNKNOWN;
            case WINDOWS -> WINDOWS_MSI; // the .msi is the only Windows installer
            case LINUX -> {
                if (facts.dpkgOwned()) {
                    yield facts.aptRepository() ? APT_REPOSITORY : DEB;
                }
                if (facts.rpmOwned()) {
                    yield RPM;
                }
                if (path.startsWith("/opt/" + LINUX_PACKAGE + "/")) {
                    yield TARBALL_SYSTEM;
                }
                String home = facts.home().replace('\\', '/');
                yield !home.isEmpty() && path.startsWith(home + "/.local/" + LINUX_PACKAGE + "/")
                        ? TARBALL_USER
                        : UNKNOWN;
            }
        };
    }
}
