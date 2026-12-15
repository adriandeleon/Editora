package com.editora.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

import com.editora.build.NpmPackageManager;
import com.editora.config.RunConfiguration;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.process.ProgramArgs;
import com.editora.run.EnvVars;
import com.editora.run.PythonInterpreters;
import com.editora.run.RunConfigWorkingDirectory;
import com.editora.run.ScriptRunCommand;
import com.editora.run.ShellCommand;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Run pane's Start (docs/ade-side-panes.md, "Run"; ADE vs CCD gap G13): the folder's run configurations, the ones
 * the IDE saved for the project, started with no IDE window. A configuration of a kind that needs the IDE window's
 * services (Java and Spring Boot, resolved by the language server; the JVM and compiled languages; a run on a
 * deployment, in a terminal, or with a before-launch step) is not started here: {@link #ideOnly} says why, and the Run
 * pane starts it in the IDE window on the folder instead ({@code AdePaneServices#startConfiguration}). The rest (shell scripts, Make, npm scripts, Node.js and Python) start in the chat's
 * folder (its worktree, else its project) with the configuration's arguments, environment and working folder, their
 * output, both streams, to a log file of their own; each run is tracked as a Run process (the Activity view lists it,
 * and quitting Editora ends it), shows in the Running section as started from the ADE, and Stop ends it and what it
 * started. Thread-safe; {@link #start} blocks (it reads the script's first line and starts the process).
 */
final class AdeConfigRuns {

    /** One run started here: its configuration's name, the folder it runs for, its process and log, and when. */
    record Run(String name, Path folder, Process process, Path log, Instant started) {}

    private final Path logs;
    private final BiConsumer<Path, Path> showLog;
    private final List<Run> runs = new CopyOnWriteArrayList<>();

    /** Runs whose logs go in {@code logs}, and whose Log button shows a log with {@code showLog(folder, file)}. */
    AdeConfigRuns(Path logs, BiConsumer<Path, Path> showLog) {
        this.logs = logs;
        this.showLog = showLog;
    }

    /**
     * Why {@code cfg} starts only from an IDE window (the reason, in words), or null when the ADE starts it. Pure.
     */
    static @Nullable String ideOnly(RunConfiguration cfg) {
        if (!cfg.deployment().isBlank()) {
            return tr("ade.configs.ideOnly.deployment");
        }
        if (cfg.runInTerminal()) {
            return tr("ade.configs.ideOnly.terminal");
        }
        if (!cfg.beforeLaunch().isBlank()) {
            return tr("ade.configs.ideOnly.beforeLaunch");
        }
        String type = cfg.type();
        if (ScriptRunCommand.JAVA.equals(type) || ScriptRunCommand.SPRING_BOOT.equals(type)) {
            return tr("ade.configs.ideOnly.java");
        }
        if (!startsHere(type)) {
            return tr("ade.configs.ideOnly.kind", kindName(type));
        }
        if (ScriptRunCommand.needsTarget(type) && cfg.target().isBlank()) {
            return tr("ade.configs.ideOnly.incomplete");
        }
        return null;
    }

    /**
     * Whether the folder's own debugger launches {@code cfg} with no IDE window (docs/ade-debugger.md §2f, decision
     * 5): a Python script or module, or a Node.js program, that the ADE also starts. Pure.
     */
    static boolean debugsHere(RunConfiguration cfg) {
        return ideOnly(cfg) == null
                && (ScriptRunCommand.isPython(cfg.type()) || ScriptRunCommand.NODE.equals(cfg.type()));
    }

    /**
     * Whether {@code cfg} has a Debug in the Run pane: the folder's debugger launches it ({@link #debugsHere}), or the
     * IDE window's Debug does (Java and the JVM languages, npm scripts, the compiled languages). A shell script or a
     * Make target has none: no debugger runs it. Pure.
     */
    static boolean debuggable(RunConfiguration cfg) {
        if (debugsHere(cfg)) {
            return true;
        }
        String type = cfg.type();
        return cfg.isJava()
                || ScriptRunCommand.SPRING_BOOT.equals(type)
                || ScriptRunCommand.isJvmScript(type)
                || ScriptRunCommand.NODE.equals(type)
                || ScriptRunCommand.NPM.equals(type)
                || ScriptRunCommand.isCompiled(type)
                || ScriptRunCommand.isPython(type);
    }

    /** Whether the ADE starts configurations of {@code type}. Pure. */
    static boolean startsHere(String type) {
        return ScriptRunCommand.SHELL.equals(type)
                || ScriptRunCommand.MAKE.equals(type)
                || ScriptRunCommand.NPM.equals(type)
                || ScriptRunCommand.NODE.equals(type)
                || ScriptRunCommand.isPython(type);
    }

    /** How a row names a configuration's kind: {@code Shell}, {@code npm}, {@code Python}, … Pure. */
    static String kindName(String type) {
        return switch (type) {
            case ScriptRunCommand.JAVA -> "Java";
            case ScriptRunCommand.SPRING_BOOT -> "Spring Boot";
            case ScriptRunCommand.SHELL -> "Shell";
            case ScriptRunCommand.MAKE -> "Make";
            case ScriptRunCommand.NPM -> "npm";
            case ScriptRunCommand.NODE -> "Node.js";
            case ScriptRunCommand.PYTHON, ScriptRunCommand.PYTHON_MODULE -> "Python";
            case ScriptRunCommand.C -> "C";
            case ScriptRunCommand.CPP -> "C++";
            case ScriptRunCommand.GO -> "Go";
            case ScriptRunCommand.RUST -> "Rust";
            case ScriptRunCommand.DART -> "Dart";
            default ->
                type.isEmpty()
                        ? "?"
                        : Character.toUpperCase(type.charAt(0))
                                + type.substring(1).toLowerCase(Locale.ROOT);
        };
    }

    /** What a start needs from the machine: files, a script's first line, the OS. Tests give their own. */
    record Machine(Predicate<Path> isFile, Function<Path, @Nullable String> firstLine, boolean windows) {

        /** This computer. */
        static Machine here() {
            return new Machine(Files::isRegularFile, AdeConfigRuns::firstLineOf, PythonInterpreters.isWindows());
        }
    }

    /** A planned start: the command line, the folder it runs in, and the variables set on top of the user's. */
    record Plan(List<String> argv, Path dir, Map<String, String> env) {}

    /**
     * How {@code cfg} of the project at {@code project} starts in {@code folder} (the project, or a worktree of it: a
     * path in the project is taken to the same path in the worktree). Pure but for {@code machine}.
     *
     * @throws IllegalArgumentException when the configuration cannot start here ({@link #ideOnly}), or its arguments
     *     do not parse
     */
    static Plan plan(RunConfiguration cfg, Path project, Path folder, Machine machine) {
        String why = ideOnly(cfg);
        if (why != null) {
            throw new IllegalArgumentException(why);
        }
        RunConfiguration here = rebased(cfg, project, folder);
        Path dir = RunConfigWorkingDirectory.resolve(here, folder);
        if (dir == null) {
            dir = folder;
        }
        List<String> args = ProgramArgs.parse(here.args());
        Map<String, String> env = new LinkedHashMap<>(EnvVars.parse(here.env()));
        String target = here.target().strip();
        List<String> argv = new ArrayList<>();
        switch (here.type()) {
            case ScriptRunCommand.SHELL -> {
                Path script = RunConfigWorkingDirectory.script(here, folder, dir);
                Path s = script == null ? folder.resolve(target) : script;
                ShellCommand.Launch launch = ShellCommand.launch(
                        machine.firstLine().apply(s),
                        s.getFileName() == null ? target : s.getFileName().toString(),
                        here.interpreter(),
                        here.interpreterOptions(),
                        p -> machine.isFile().test(Path.of(p)));
                argv.addAll(ShellCommand.argv(launch, s.toString(), args));
                launch.env().forEach(env::putIfAbsent);
            }
            case ScriptRunCommand.MAKE -> {
                argv.add("make");
                if (!target.isEmpty()) {
                    argv.add(target);
                }
                argv.addAll(args);
            }
            case ScriptRunCommand.NPM -> {
                String manager = NpmPackageManager.detect(
                        "",
                        machine.isFile().test(dir.resolve("package-lock.json")),
                        machine.isFile().test(dir.resolve("yarn.lock")),
                        machine.isFile().test(dir.resolve("pnpm-lock.yaml")),
                        machine.isFile().test(dir.resolve("bun.lockb"))
                                || machine.isFile().test(dir.resolve("bun.lock")));
                List<String> npm = ScriptRunCommand.npm(List.of(manager), target, args);
                if (machine.windows()) {
                    argv.addAll(List.of("cmd.exe", "/c")); // npm, yarn and pnpm are .cmd scripts there
                }
                argv.addAll(npm);
            }
            case ScriptRunCommand.NODE -> {
                argv.add(
                        here.interpreter().isBlank()
                                ? "node"
                                : here.interpreter().strip());
                argv.add(folder.resolve(target).normalize().toString());
                argv.addAll(args);
            }
            default -> { // Python: a script, or a module (python -m)
                argv.add(python(here, folder, machine));
                if (ScriptRunCommand.PYTHON_MODULE.equals(here.type())) {
                    argv.add("-m");
                    argv.add(target);
                } else {
                    Path script = RunConfigWorkingDirectory.script(here, folder, dir);
                    argv.add((script == null ? folder.resolve(target) : script).toString());
                }
                argv.addAll(args);
                env.putIfAbsent("PYTHONUNBUFFERED", "1"); // its output reaches the log as it prints
            }
        }
        return new Plan(List.copyOf(argv), dir, env);
    }

    /** The Python a configuration runs: its own Interpreter, else the folder's virtual environment, else python3. */
    private static String python(RunConfiguration cfg, Path folder, Machine machine) {
        if (!cfg.interpreter().isBlank()) {
            return cfg.interpreter().strip();
        }
        for (String venv : PythonInterpreters.VENV_DIRS) {
            Path exe = PythonInterpreters.venvPython(folder.resolve(venv), machine.windows());
            if (machine.isFile().test(exe)) {
                return exe.toString();
            }
        }
        return machine.windows() ? "python" : "python3";
    }

    /**
     * {@code cfg} with an absolute target or working folder inside {@code project} moved into {@code folder} (a
     * worktree of it), so a worktree's session runs its own copy. Pure.
     */
    static RunConfiguration rebased(RunConfiguration cfg, Path project, Path folder) {
        if (project.equals(folder)) {
            return cfg;
        }
        return new RunConfiguration(
                cfg.name(),
                cfg.type(),
                rebase(cfg.target(), project, folder),
                cfg.mainClass(),
                cfg.projectName(),
                cfg.args(),
                cfg.vmArgs(),
                rebase(cfg.workingDir(), project, folder),
                cfg.env(),
                cfg.beforeLaunch(),
                cfg.jdkHome(),
                cfg.interpreter(),
                cfg.interpreterOptions(),
                cfg.runInTerminal(),
                cfg.deployment(),
                cfg.noLiveData());
    }

    private static String rebase(String path, Path project, Path folder) {
        if (path.isBlank()) {
            return path;
        }
        try {
            Path p = Path.of(path.strip());
            if (p.isAbsolute() && p.normalize().startsWith(project)) {
                return folder.resolve(project.relativize(p.normalize())).toString();
            }
        } catch (InvalidPathException e) {
            // not a path (an npm script's name, a make target): as it is
        }
        return path;
    }

    /** The first line of {@code file}, or null when it cannot be read. Blocking. */
    static @Nullable String firstLineOf(Path file) {
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return r.readLine();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Starts {@code cfg} of the project at {@code project} in {@code folder}: its output, both streams, goes to its log
     * (the last run's, replaced), it is tracked as a Run process, and the Running section lists it. Blocking.
     *
     * @throws IOException when the log cannot be written or the program not started
     * @throws IllegalArgumentException when the configuration cannot start here, with why
     */
    Run start(RunConfiguration cfg, Path project, Path folder) throws IOException {
        Plan plan = plan(cfg, project, folder, Machine.here());
        // A worktree session's port (docs/ade-worktrees.md, "Worktree setup"): the app it runs listens there, unless
        // the
        // configuration sets EDITORA_PORT itself.
        Map<String, String> env = new LinkedHashMap<>(AdeWorktreeSetup.env(AdeWorktreeSetup.PORTS.leased(folder)));
        env.putAll(plan.env());
        return launch(cfg.name(), plan.argv(), plan.dir(), env, folder);
    }

    /**
     * Starts {@code argv} in {@code folder} as a run named {@code name}, with {@code env} on top of the user's
     * environment: a worktree's setup or teardown (docs/ade-worktrees.md, "Worktree setup"). Its output goes to its log,
     * it is tracked as a Run process, and the Running section lists it with its Stop and its Log. Blocking.
     *
     * @throws IOException when the log cannot be written or the program not started
     */
    Run startCommand(String name, List<String> argv, Path folder, Map<String, String> env) throws IOException {
        return launch(name, argv, folder, env, folder);
    }

    private Run launch(String name, List<String> argv, Path dir, Map<String, String> env, Path folder)
            throws IOException {
        Files.createDirectories(logs);
        Path log = logs.resolve(logName(folder, name));
        Files.writeString(
                log,
                "$ " + String.join(" ", argv) + System.lineSeparator() + "# in " + dir + System.lineSeparator(),
                StandardCharsets.UTF_8);
        ProcessBuilder pb = new ProcessBuilder(argv);
        pb.directory(dir.toFile());
        ProcessRunner.applyUserEnv(pb.environment(), env);
        pb.redirectErrorStream(true);
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        pb.redirectInput(ProcessBuilder.Redirect.PIPE);
        Process p = pb.start();
        p.getOutputStream().close(); // no input: a program that reads it sees its end
        ProcessRegistry.track(p, ProcessLabel.of(ProcessKind.RUN, name, folder));
        Run run = new Run(name, folder.toAbsolutePath().normalize(), p, log, Instant.now());
        runs.add(run);
        p.onExit().thenRun(() -> {
            runs.remove(run);
            ProcessRegistry.untrack(p);
        });
        return run;
    }

    /** The log's file name: the folder's hash and the configuration's name, safe on every file system. Pure. */
    static String logName(Path folder, String name) {
        String safe = name.replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("(^-+|-+$)", "");
        return Integer.toHexString(
                        folder.toAbsolutePath().normalize().toString().hashCode()) + "-"
                + (safe.isEmpty() ? "run" : safe) + ".log";
    }

    /** The runs alive in {@code folder}, as the Running section takes them: each with its Stop and its Log. */
    List<AdeRunningApps.IdeRun> runs(Path folder) {
        Path key = folder.toAbsolutePath().normalize();
        List<AdeRunningApps.IdeRun> out = new ArrayList<>();
        for (Run r : runs) {
            if (r.folder().equals(key) && r.process().isAlive()) {
                out.add(new AdeRunningApps.IdeRun(
                        r.process().pid(),
                        r.folder(),
                        () -> stop(r),
                        () -> showLog.accept(r.folder(), r.log()),
                        r.name()));
            }
        }
        return out;
    }

    /** The runs started here, alive or not yet heard to end (tests). */
    List<Run> all() {
        return List.copyOf(runs);
    }

    /** Ends {@code run} and what it started: politely, then forcibly after the registry's grace period. */
    static void stop(Run run) {
        Process p = run.process();
        p.descendants().forEach(ProcessHandle::destroy);
        p.destroy();
        p.onExit()
                .completeOnTimeout(p, ProcessRegistry.GRACE_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                .thenAccept(done -> {
                    if (done.isAlive()) {
                        done.descendants().forEach(ProcessHandle::destroyForcibly);
                        done.destroyForcibly();
                    }
                });
    }

    /** Ends every run (the window closed). */
    void stopAll() {
        for (Run r : runs) {
            stop(r);
        }
    }
}
