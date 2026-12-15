package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.build.BuildTool;
import com.editora.build.NpmPackageManager;
import com.editora.config.RunConfiguration;
import com.editora.dap.CustomAdapters;
import com.editora.dap.LaunchJson;
import com.editora.i18n.Messages;
import com.editora.perf.BlockingSites;
import com.editora.perf.Looked;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.process.ProgramArgs;
import com.editora.run.BuildBeforeLaunch;
import com.editora.run.EnvVars;
import com.editora.run.JavaLaunchPlan;
import com.editora.run.JvmScriptRun;
import com.editora.run.JvmTools;
import com.editora.run.KotlinBuild;
import com.editora.run.KotlinRun;
import com.editora.run.MainMethodScanner;
import com.editora.run.RunConfigWorkingDirectory;
import com.editora.run.RunTrust;
import com.editora.run.ScalaRun;
import com.editora.run.ScriptRunCommand;
import com.editora.toolchain.JdkToolchain;
import org.jspecify.annotations.Nullable;

/**
 * The disk work Debug plans a launch by, off the FX thread (PERF-01, Pauta 6.2.0): the user's and the project's
 * {@code debug-adapters.json}, {@code launch.json} and {@code tasks.json}, a configuration's script, folder and
 * environment file, the build roots of a Go, Rust, C# or C/C++ file, a Kotlin program's plan. {@link DebugCoordinator}
 * asks here and goes on with the answer on the FX thread; a failure comes back as the exception, said there.
 */
final class DebugPlanning {

    private DebugPlanning() {}

    /**
     * Where a plan is read: a virtual thread named for it. TEST SEAM — a test may plan in place
     * ({@code (name, task) -> task.run()}), and then the plan lands at once.
     */
    static BiConsumer<String, Runnable> planner =
            (name, task) -> Thread.ofVirtual().name(name).start(task);

    /** Runs {@code work} on a thread called {@code name}, then {@code then} with its answer (or failure) on FX. */
    static <T> void offFx(String name, Callable<T> work, Consumer<Answer<T>> then) {
        planner.accept(name, () -> {
            BlockingSites.enter("DebugPlanning " + name);
            Object[] result = new Object[2];
            Looked.asOffFxWork(() -> {
                try {
                    result[0] = work.call();
                } catch (Exception e) {
                    result[1] = e;
                }
            });
            @SuppressWarnings("unchecked")
            Answer<T> done = new Answer<>((T) result[0], (Exception) result[1]);
            if (Platform.isFxApplicationThread()) {
                then.accept(done);
            } else {
                Platform.runLater(() -> then.accept(done));
            }
        });
    }

    /** What a plan read: its value, or why it could not be read. */
    record Answer<T>(@Nullable T value, @Nullable Exception failure) {

        /** The failure's message, for the status line. */
        String why() {
            Exception f = failure;
            return f == null ? "" : String.valueOf(f.getMessage());
        }
    }

    // --- debug-adapters.json ----------------------------------------------------------------------------------

    /** The adapters of the files that exist among {@code paths}, in order, and what was wrong with them. */
    record Adapters(List<List<CustomAdapters.Adapter>> files, List<String> problems) {}

    static Adapters readAdapters(List<Path> paths) {
        List<List<CustomAdapters.Adapter>> files = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Path p : paths) {
            if (!Files.isRegularFile(p)) {
                continue;
            }
            try {
                var parsed = CustomAdapters.parse(Files.readString(p));
                files.add(parsed.adapters());
                parsed.problems().forEach(problem -> problems.add(p.getFileName() + ": " + problem));
            } catch (IOException e) {
                problems.add(p + ": " + e.getMessage());
            }
        }
        return new Adapters(files, problems);
    }

    /** Writes the example {@code debug-adapters.json} when there is none yet. */
    static Path ensureAdaptersFile(Path file) throws IOException {
        if (!Files.exists(file)) {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, CustomAdapters.EXAMPLE);
        }
        return file;
    }

    // --- launch.json and tasks.json -------------------------------------------------------------------------

    /**
     * The launch.json for {@code file}'s project, read and parsed; {@code launch} null with {@code where} null when
     * there is none, with {@code where} set when it could not be read ({@code error} says why).
     */
    record LaunchRead(
            DebugCoordinator.@Nullable LaunchFile launch,
            @Nullable Path where,
            @Nullable String error) {}

    static LaunchRead readLaunchJson(@Nullable Path project, @Nullable Path file) {
        Path launchJson = LaunchJson.find(project, file);
        if (launchJson == null) {
            return new LaunchRead(null, null, null);
        }
        LaunchJson.File parsed;
        try {
            parsed = LaunchJson.parse(Files.readString(launchJson));
        } catch (IOException | LaunchJson.LaunchJsonException e) {
            return new LaunchRead(null, launchJson, String.valueOf(e.getMessage()));
        }
        Path vscode = launchJson.toAbsolutePath().getParent();
        Path workspace = vscode == null || vscode.getParent() == null ? launchJson : vscode.getParent();
        return new LaunchRead(new DebugCoordinator.LaunchFile(launchJson, workspace, parsed), launchJson, null);
    }

    /** The {@code tasks.json} beside {@code launchJson}, read and parsed; null when it cannot be read. */
    static LaunchJson.@Nullable File readTasks(Path launchJson) throws LaunchJson.LaunchJsonException {
        try {
            return LaunchJson.parse(Files.readString(launchJson.resolveSibling("tasks.json")));
        } catch (IOException e) {
            return null;
        }
    }

    /** {@code file}'s text when it is at most 2 MB, else (or unreadable) empty. */
    static String readQuietly(Path file) {
        try {
            return Files.size(file) > 2_000_000 ? "" : Files.readString(file);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /**
     * Reads the launch.json for {@code file}'s project off the FX thread, then {@code then} with it on the FX thread;
     * null after saying why it cannot be used (that there is none only when {@code sayNone}).
     */
    static void readLaunchJson(
            CoordinatorHost host,
            @Nullable Path project,
            @Nullable Path file,
            boolean sayNone,
            Consumer<DebugCoordinator.@Nullable LaunchFile> then) {
        offFx("launch-json-read", () -> readLaunchJson(project, file), answer -> {
            LaunchRead read = answer.value();
            if (read == null || read.where() == null) {
                if (sayNone) {
                    host.setStatus(tr("status.debug.noLaunchJson"));
                }
                then.accept(null);
                return;
            }
            if (read.launch() == null) {
                host.setStatus(tr("status.debug.launchJsonInvalid", read.where(), read.error()));
            }
            then.accept(read.launch());
        });
    }

    /** Asks the {@code ${input:…}} values {@code ids} of {@code inputs}, then hands all the answers on. */
    @FunctionalInterface
    interface InputAsker {
        void ask(
                Map<String, LaunchJson.Input> inputs,
                List<String> ids,
                Map<String, String> answers,
                Consumer<Map<String, String>> done);
    }

    /**
     * What runs {@code tasks.json}'s task {@code label} (command line, folder, variables), to {@code then} on the FX
     * thread, after its own inputs are asked; {@code notRun} when it cannot be run here (said) or the asking was
     * cancelled. The file is read off the FX thread; its variables are put in on it.
     */
    static void preLaunchTask(
            CoordinatorHost host,
            Path launchJson,
            String label,
            Function<Map<String, String>, LaunchJson.Context> context,
            Map<String, String> answers,
            InputAsker ask,
            Consumer<LaunchJson.TaskCommand> then,
            Runnable notRun) {
        offFx("tasks-json-read", () -> readTasks(launchJson), read -> {
            LaunchJson.File tasks = read.value();
            if (read.failure() instanceof LaunchJson.LaunchJsonException e) {
                host.setStatus(tr("status.debug.launchVariable", e.getMessage()));
                notRun.run();
                return;
            }
            Map<String, Object> task = tasks == null ? null : LaunchJson.task(tasks, label);
            if (tasks == null || task == null) {
                host.setStatus(tr("status.debug.taskMissing", label));
                notRun.run();
                return;
            }
            if (LaunchJson.isBackgroundTask(task)) {
                // It never exits, so the launch after it would never start: said, rather than waiting silently.
                host.setStatus(tr("status.debug.taskBackground", label));
                notRun.run();
                return;
            }
            Map<String, Object> platformTask = LaunchJson.forPlatform(task, LaunchJson.osKey(Os.current()));
            // The task's own ${input:…}s: only the launch body's were asked, and an unasked one cancelled the task
            // (and so the launch) without a word.
            List<String> missing = LaunchJson.inputsUsed(platformTask).stream()
                    .filter(id -> !answers.containsKey(id))
                    .toList();
            ask.ask(tasks.inputs(), missing, new LinkedHashMap<>(answers), all -> {
                try {
                    Object resolved =
                            LaunchJson.substitute(platformTask, context.apply(all), tasks.inputs(), new HashMap<>(all));
                    @SuppressWarnings("unchecked")
                    Map<String, Object> t = (Map<String, Object>) resolved;
                    LaunchJson.TaskCommand command = t == null ? null : LaunchJson.taskCommand(t, Os.isWindows());
                    if (command == null) {
                        host.setStatus(tr("status.debug.taskUnsupported", label));
                        notRun.run();
                    } else {
                        then.accept(command);
                    }
                } catch (LaunchJson.LaunchJsonException e) {
                    host.setStatus(tr("status.debug.launchVariable", e.getMessage()));
                    notRun.run();
                } catch (LaunchJson.Cancelled e) {
                    notRun.run(); // asked and cancelled: the task does not run
                }
            });
        });
    }

    private static String tr(String key, @Nullable Object... args) {
        return Messages.tr(key, args);
    }

    // --- a configuration's files ----------------------------------------------------------------------------

    /**
     * What a configuration's Debug read: its folder and script (null when it names none), whether the script and
     * (when asked) its own folder are missing, its environment with any {@code @file} loaded (or the error), the
     * script's text (when asked), and the trust gate a JVM script's project asks (when asked).
     */
    record ConfigRead(
            @Nullable Path cwd,
            @Nullable Path script,
            boolean scriptMissing,
            boolean dirMissing,
            Map<String, String> env,
            @Nullable RuntimeException envError,
            String text,
            RunTrust.@Nullable Gate gate) {}

    static ConfigRead readConfig(RunConfiguration cfg, @Nullable Path root, boolean readText, boolean jvmGate) {
        Path cwd = RunConfigWorkingDirectory.resolve(cfg, root);
        Path script = cwd == null ? null : RunConfigWorkingDirectory.script(cfg, root, cwd);
        if (cwd == null || script == null || !ExecTargets.runsHere(script)) {
            return new ConfigRead(cwd, script, false, false, Map.of(), null, "", null);
        }
        boolean scriptMissing = !Files.isRegularFile(script);
        boolean dirMissing = !cfg.workingDir().isBlank() && !Files.isDirectory(cwd);
        Map<String, String> env = Map.of();
        RuntimeException envError = null;
        try {
            env = EnvVars.resolve(cfg.env(), RunCoordinator.inheritedVariables(false), cwd);
        } catch (ProgramArgs.UnclosedQuoteException | EnvVars.EnvFileException e) {
            envError = e;
        }
        String text = readText && !scriptMissing ? readQuietly(script) : "";
        RunTrust.Gate gate = null;
        if (jvmGate && !scriptMissing) {
            // A Clojure file's project (project.clj, deps.edn, bb.edn) or a Scala CLI project folder is loaded with
            // it: that tool's workspace-trust gate, as Run asks it.
            gate = ScriptRunCommand.SCALA.equals(cfg.type())
                    ? RunTrust.scalaCli(ScalaRun.ownerOf(script, null, Files::isRegularFile))
                    : JvmScriptRun.trustGate(
                            cfg.type(), script, cfg.workingDir().isBlank() ? null : cwd);
        }
        return new ConfigRead(cwd, script, scriptMissing, dirMissing, env, envError, text, gate);
    }

    /** Says what is wrong with {@code read}'s environment and opens the form there; false when nothing is. */
    static boolean envProblem(
            CoordinatorHost host,
            Consumer<String> edit,
            RunConfiguration cfg,
            Map<String, String> env,
            @Nullable RuntimeException envError) {
        if (envError instanceof ProgramArgs.UnclosedQuoteException e) {
            host.setStatus(tr("status.run.envUnclosedQuote", cfg.name(), String.valueOf(e.quote())));
        } else if (envError instanceof EnvVars.EnvFileException e) {
            host.setStatus(
                    tr("status.run.envFileUnreadable", cfg.name(), e.file().toString()));
        } else {
            return false;
        }
        edit.accept(cfg.name());
        return true;
    }

    /** A Kotlin program's compiler and plan, read off the FX thread; {@code plan} null without a compiler. */
    record KotlinRead(@Nullable String kotlinc, KotlinBuild.@Nullable Plan plan) {}

    static KotlinRead readKotlin(Path source, @Nullable Path configDir) throws IOException {
        String kotlinc = JvmTools.locate(KotlinRun.TOOL);
        return new KotlinRead(kotlinc, kotlinc == null ? null : KotlinBuild.plan(source, kotlinc, configDir));
    }

    /** What a Node.js or npm configuration's Debug read: its folder, environment, package manager and script. */
    record NodeRead(
            @Nullable Path cwd,
            Map<String, String> env,
            @Nullable RuntimeException envError,
            NpmPackageManager.@Nullable Detection npm,
            @Nullable Path script,
            boolean scriptMissing) {}

    static NodeRead readNode(RunConfiguration cfg, @Nullable Path root) {
        Path cwd = RunConfigWorkingDirectory.resolve(cfg, root);
        if (cwd == null || !ExecTargets.runsHere(cwd)) {
            return new NodeRead(cwd, Map.of(), null, null, null, false);
        }
        Map<String, String> env = Map.of();
        RuntimeException envError = null;
        try {
            env = EnvVars.resolve(cfg.env(), RunCoordinator.inheritedVariables(false), cwd);
        } catch (ProgramArgs.UnclosedQuoteException | EnvVars.EnvFileException e) {
            envError = e;
        }
        boolean npm = ScriptRunCommand.NPM.equals(cfg.type());
        Path script = npm ? null : RunConfigWorkingDirectory.script(cfg, root, cwd);
        return new NodeRead(
                cwd,
                env,
                envError,
                npm ? BuildTool.npmManager(cwd, root) : null,
                script,
                !npm && (script == null || !Files.isRegularFile(script)));
    }

    /** What Debug File read before its launch: the project trust gate (null: none). The rest it warmed. */
    record FileRead(RunTrust.@Nullable Gate gate, @Nullable String ownMain) {}

    /** The class of the first {@code main} method {@code source} declares, or null: a parse, never on the FX thread. */
    static @Nullable String ownMainClass(String source) {
        List<MainMethodScanner.MainMethod> mains = MainMethodScanner.scan(source == null ? "" : source);
        return mains.isEmpty() ? null : mains.get(0).fqn();
    }

    /**
     * Reads the trust gate of {@code path}'s project and looks, so the FX thread then answers from memory, at what
     * Debug File asks next: the Java build root and its build files, the Settings JDK's {@code java}, the
     * inherited {@code JAVA_HOME}'s, and PATH's {@code java}.
     */
    static FileRead warmJavaLaunch(String language, Path path, String text, String settingsJdk) {
        var gate = RunTrust.forFile(language, path, text, null, Files::isRegularFile);
        if ("java".equals(language) || JvmScriptRun.supports(language)) {
            Path root = JavaProjectRoot.find(path);
            if (root != null) {
                RunOpsHost.buildFiles(root);
            }
            JdkToolchain.isGone(settingsJdk);
            JdkToolchain.inheritedJavaExecutable(System.getenv());
            ProcessRunner.resolveExecutable(List.of("java"));
        }
        return new FileRead(gate, "java".equals(language) ? ownMainClass(text) : null);
    }

    /** A Java configuration's Debug plan: its build root, its project, its plan (one for Run and Debug). */
    record JavaRead(@Nullable Path buildRoot, @Nullable Path root, JavaLaunchPlan.@Nullable Result planned) {}

    /** Reads it, and looks at what its launch asks next (the build tool, PATH's java) for the FX thread. */
    static JavaRead planJava(RunConfiguration cfg, Path routing, @Nullable Path window, String settingsJdk) {
        Path buildRoot = JavaProjectRoot.find(routing);
        Path root = JavaLaunchPrep.projectOf(routing, buildRoot, window);
        if (root == null) {
            return new JavaRead(buildRoot, null, null);
        }
        if (buildRoot != null) {
            BuildBeforeLaunch.toolAt(buildRoot);
        }
        ProcessRunner.resolveExecutable(List.of("java"));
        return new JavaRead(
                buildRoot, root, JavaLaunchPlan.forConfiguration(cfg, JavaLaunchPlan.Inputs.of(root, settingsJdk)));
    }
}
