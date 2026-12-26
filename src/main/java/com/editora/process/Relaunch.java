package com.editora.process;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;

/**
 * Starting Editora again after it quits ("Restart now" for a setting that applies only at startup).
 *
 * <p>{@link #arm()} remembers this process's own command line; when the JVM then exits, a shutdown hook starts
 * that command again with {@value #WAIT_FOR} naming this process, and the new process waits for this one to be
 * gone ({@link #awaitPreviousInstance()}, the first thing {@code App.main} does) before it claims the config
 * folder — otherwise it would find this editor still running and hand its launch over to it. The quit itself
 * goes through the normal quit path, so unsaved files are asked about and a cancelled quit disarms the restart.
 */
public final class Relaunch {

    /** The environment variable naming the process a relaunched Editora waits for. */
    static final String WAIT_FOR = "EDITORA_RELAUNCH_WAIT_PID";

    private static final Logger LOG = Logger.getLogger(Relaunch.class.getName());
    private static volatile @Nullable List<String> armed;
    private static volatile boolean hooked;

    private Relaunch() {}

    /** This process's command line, or empty when the platform does not tell it. */
    static Optional<List<String>> commandLine() {
        ProcessHandle.Info info = ProcessHandle.current().info();
        Optional<String> command = info.command();
        if (command.isEmpty()) {
            return Optional.empty();
        }
        List<String> line = new ArrayList<>();
        line.add(command.get());
        info.arguments().ifPresentOrElse(args -> line.addAll(List.of(args)), () -> line.addAll(procArguments()));
        return Optional.of(line);
    }

    /**
     * This process's arguments as Linux keeps them, for a command line over 4 KB (a long class path), whose
     * arguments {@link ProcessHandle.Info} leaves out. Empty elsewhere, or when there are none.
     */
    static List<String> procArguments() {
        try {
            String all = Files.readString(Path.of("/proc/self/cmdline"));
            List<String> line = List.of(all.split("\0", -1)); // each argument ends with a NUL, the last one too
            return line.size() < 3 ? List.of() : line.subList(1, line.size() - 1);
        } catch (IOException | RuntimeException notLinux) {
            return List.of();
        }
    }

    /** Whether a restart can be offered: the command line of this process is known. */
    public static boolean available() {
        return commandLine().isPresent();
    }

    /**
     * Starts another Editora with {@code args} that outlives this process and its terminal ({@code editora --wait}
     * with no editor running). {@code given} is what this process was started with, which its command line ends with.
     * False when the command line is not known or the process could not start.
     */
    public static boolean startSeparate(List<String> given, List<String> args) {
        Optional<List<String>> line = commandLine().flatMap(l -> separateCommand(l, given, args));
        if (line.isEmpty()) {
            return false;
        }
        List<String> command = line.get();
        if (!Os.isWindows()) {
            // In a process group of its own (-m), so Ctrl+C in the terminal ends the wait and not the editor, and
            // deaf to the hang-up a closing terminal sends.
            command = new ArrayList<>(List.of("sh", "-m", "-c", "nohup \"$@\" </dev/null >/dev/null 2>&1 &", "sh"));
            command.addAll(line.get());
        }
        try {
            ProcessBuilder pb = new ProcessBuilder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            ProcessRunner.applyUserEnv(pb);
            Process started = pb.start();
            started.getOutputStream().close(); // the pipe this process reads stays its own
            return true;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not start Editora", e);
            return false;
        }
    }

    /**
     * {@code line} with its own arguments {@code given} replaced by {@code args}. A packaged launcher is its first
     * element alone (on Windows the window program rather than the console one, which would hold the console); under
     * {@code java} the JVM's options stay, and an unknown tail gives empty rather than a guess. Pure.
     */
    static Optional<List<String>> separateCommand(List<String> line, List<String> given, List<String> args) {
        String program = line.get(0);
        String name = program.substring(Math.max(program.lastIndexOf('/'), program.lastIndexOf('\\')) + 1)
                .toLowerCase(Locale.ROOT);
        List<String> out;
        if (Set.of("java", "java.exe", "javaw.exe").contains(name)) {
            int own = line.size() - given.size();
            if (own < 2 || !line.subList(own, line.size()).equals(given)) {
                return Optional.empty();
            }
            out = new ArrayList<>(line.subList(0, own));
        } else {
            out = new ArrayList<>();
            out.add(
                    name.equals("editora-cli.exe")
                            ? program.substring(0, program.length() - name.length()) + "Editora.exe"
                            : program);
        }
        out.addAll(args);
        return Optional.of(out);
    }

    /** Starts this command line again once the JVM exits. False (and nothing armed) when it is not known. */
    public static synchronized boolean arm() {
        Optional<List<String>> line = commandLine();
        if (line.isEmpty()) {
            return false;
        }
        armed = line.get();
        if (!hooked) {
            hooked = true;
            Runtime.getRuntime().addShutdownHook(new Thread(Relaunch::startArmed, "relaunch"));
        }
        return true;
    }

    /** Forgets an armed restart (the quit was cancelled). */
    public static void disarm() {
        armed = null;
    }

    private static void startArmed() {
        List<String> armedLine = armed;
        if (armedLine == null) {
            return;
        }
        // A "Restart now" after enabling plugins in a --disable-plugins session is meant to load them.
        List<String> line = new ArrayList<>(armedLine);
        line.removeIf("--disable-plugins"::equals);
        try {
            ProcessBuilder pb = new ProcessBuilder(line)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            ProcessRunner.applyUserEnv(pb); // the editor runs in the user's own locale
            pb.environment().put(WAIT_FOR, Long.toString(ProcessHandle.current().pid()));
            pb.start();
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not start Editora again", e);
        }
    }

    /**
     * In a relaunched process: waits (at most 30 s) for the process it replaces to exit, so the config folder and
     * the single-instance endpoint are free. Does nothing for an ordinary launch.
     */
    public static void awaitPreviousInstance() {
        awaitExit(System.getenv(WAIT_FOR), 30);
    }

    /** Waits up to {@code seconds} for process {@code pid} to exit; returns at once for a blank or unknown pid. */
    static void awaitExit(String pid, long seconds) {
        if (pid == null || pid.isBlank()) {
            return;
        }
        try {
            Optional<ProcessHandle> previous = ProcessHandle.of(Long.parseLong(pid.strip()));
            if (previous.isPresent()) {
                previous.get().onExit().get(seconds, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) { // NumberFormatException, ExecutionException, TimeoutException: start anyway
            LOG.log(Level.FINE, "Not waiting for the previous Editora", e);
        }
    }
}
