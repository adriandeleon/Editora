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
import java.util.function.Supplier;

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

    /**
     * The kind of a run the Run pane reads off the folder's {@code pom.xml} ({@link #detect}): a Maven goal, its target,
     * run by the folder's {@code mvnw}, else Maven ({@code interpreter}: the Settings command, blank for {@code mvn}).
     * Never saved: the run-configuration model has no Maven goal kind.
     */
    static final String MAVEN = "maven";

    /** As {@link #MAVEN}, a Gradle task read off {@code build.gradle(.kts)}, run by {@code gradlew}, else Gradle. */
    static final String GRADLE = "gradle";

    /** The run the folder's project files name ({@link #detect}): it, and the file it was read from. */
    record Found(RunConfiguration config, String file) {}

    /** {@code plugins { application }}, {@code id 'application'}, {@code apply plugin: 'application'}. */
    private static final java.util.regex.Pattern GRADLE_APPLICATION = java.util.regex.Pattern.compile(
            "(?m)^\\s*(?:id\\s*\\(?\\s*[\"']application[\"']\\s*\\)?|application\\s*(?:\\{.*)?"
                    + "|apply\\s+plugin\\s*:\\s*[\"']application[\"'])\\s*$");

    /** Where a Python project's app starts, after a Django {@code manage.py}: the first of these that is there. */
    static final List<String> PYTHON_MAINS = List.of("main.py", "app.py", "run.py", "server.py");

    /**
     * The app run {@code folder}'s project files name, for a project that saved no run configuration, the first of:
     * <ul>
     *   <li>the JavaFX or Spring Boot Maven plugin's {@code javafx:run} / {@code spring-boot:run} in {@code pom.xml};
     *   <li>Gradle's {@code bootRun} (the Spring Boot plugin) or {@code run} (the {@code application} or JavaFX
     *       plugin) in {@code build.gradle(.kts)};
     *   <li>the {@code dev} script of {@code package.json}, else its {@code start}: {@code dev} is what runs while
     *       developing ({@code start} of Next.js or {@code preview} of Vite serve a build made first), run by the
     *       folder's package manager;
     *   <li>a Django {@code manage.py}'s {@code runserver}, else the first of {@link #PYTHON_MAINS}: a Flask or
     *       FastAPI app's file served as Run File serves it ({@code flask run}, {@code uvicorn module:app}), any
     *       other run as a script, by the folder's virtual environment's Python.
     * </ul>
     * A JavaFX app has no other way to start from the Run pane: a plain main-class launch of it fails, so the IDE
     * saves it no configuration. {@code isFile} says whether a file is there and {@code read} gives a file's text, null
     * when there is none; {@code mavenCommand} and {@code gradleCommand} are the Settings overrides (blank: none). Null
     * when the folder names none. Pure but for {@code isFile} and {@code read}.
     */
    static @Nullable Found detect(
            Path folder,
            Predicate<Path> isFile,
            Function<Path, @Nullable String> read,
            String mavenCommand,
            String gradleCommand) {
        String goal = com.editora.maven.GeneratedProject.mavenRunGoal(read.apply(folder.resolve("pom.xml")));
        if (goal != null) {
            return new Found(detected("mvn " + goal, MAVEN, goal, "", mavenCommand), "pom.xml");
        }
        for (String file : List.of("build.gradle.kts", "build.gradle")) {
            String text = read.apply(folder.resolve(file));
            if (text == null) {
                continue;
            }
            String task = text.contains("org.springframework.boot")
                    ? "bootRun"
                    : text.contains("org.openjfx.javafxplugin")
                                    || GRADLE_APPLICATION.matcher(text).find()
                            ? "run"
                            : null;
            if (task != null) {
                return new Found(detected("gradle " + task, GRADLE, task, "", gradleCommand), file);
            }
            break; // a Gradle build that runs nothing: build.gradle beside a .kts is not read
        }
        Found npm = npmRun(folder, isFile, read);
        return npm != null ? npm : pythonRun(folder, isFile, read);
    }

    private static @Nullable Found npmRun(Path folder, Predicate<Path> isFile, Function<Path, @Nullable String> read) {
        String json = read.apply(folder.resolve("package.json"));
        if (json == null) {
            return null;
        }
        List<String> scripts;
        try {
            scripts = com.editora.build.NpmProject.parse(json).scripts();
        } catch (RuntimeException e) {
            return null; // malformed: nothing to name
        }
        String script = scripts.contains("dev") ? "dev" : scripts.contains("start") ? "start" : null;
        if (script == null) {
            return null;
        }
        String manager = NpmPackageManager.detect(
                "",
                isFile.test(folder.resolve("package-lock.json")),
                isFile.test(folder.resolve("yarn.lock")),
                isFile.test(folder.resolve("pnpm-lock.yaml")),
                isFile.test(folder.resolve("bun.lockb")) || isFile.test(folder.resolve("bun.lock")));
        return new Found(detected(manager + " run " + script, ScriptRunCommand.NPM, script, "", ""), "package.json");
    }

    private static @Nullable Found pythonRun(
            Path folder, Predicate<Path> isFile, Function<Path, @Nullable String> read) {
        String manage = read.apply(folder.resolve("manage.py"));
        if (com.editora.run.PythonWebApps.framework("manage.py", manage) != null) {
            return new Found(
                    detected("python manage.py runserver", ScriptRunCommand.PYTHON, "manage.py", "runserver", ""),
                    "manage.py");
        }
        for (String file : PYTHON_MAINS) {
            String text = read.apply(folder.resolve(file));
            if (text == null) {
                continue;
            }
            com.editora.run.PythonWebApps.Server server = com.editora.run.PythonWebApps.serve(
                    folder.resolve(file), text, List.of(), dir -> isFile.test(dir.resolve("__init__.py")));
            String module = server == null ? null : server.module();
            if (server != null && module != null && server.folder().equals(folder)) {
                String args = String.join(" ", server.args());
                String name = "flask".equals(module)
                        ? "flask run"
                        : module + " " + server.args().getFirst();
                return new Found(detected(name, ScriptRunCommand.PYTHON_MODULE, module, args, ""), file);
            }
            return new Found(detected("python " + file, ScriptRunCommand.PYTHON, file, "", ""), file);
        }
        return null;
    }

    private static RunConfiguration detected(String name, String type, String target, String args, String command) {
        return new RunConfiguration(
                name, type, target, "", "", args, "", "", "", "", "", command.strip(), "", false, "");
    }

    /** {@code file}'s text for {@link #detect}, null when it is missing, too large or unreadable. Blocking. */
    static @Nullable String readBuildFile(Path file) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > 1_000_000) {
                return null;
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * One run started here: its configuration's name, the folder it runs for, its process and log, when its start began
     * (a source changed from then on may be newer than what it runs), and what starts it again (null for one the
     * debugger waits on and for a worktree's setup or teardown).
     */
    record Run(
            String name,
            Path folder,
            Process process,
            Path log,
            Instant started,
            @Nullable Again again) {}

    /** What Restart starts again: the configuration as it was started, and its project. */
    record Again(RunConfiguration config, Path project) {}

    /** Stops a run and starts it again: {@code AdePaneServices} tells the chats too. */
    interface Restarter {
        void restart(Run run, Again again, java.util.function.Consumer<@Nullable String> done);
    }

    private final Restarter restarter;

    /** The window closed: nothing starts any more. */
    private volatile boolean closed;

    private final Path logs;
    private final BiConsumer<Path, Path> showLog;
    private final List<Run> runs = new CopyOnWriteArrayList<>();
    private final Supplier<Instant> clock;

    /**
     * Runs whose logs go in {@code logs}, whose Log button shows a log with {@code showLog(folder, file)}, and whose
     * Restart is {@code restarter}'s.
     */
    AdeConfigRuns(Path logs, BiConsumer<Path, Path> showLog, Restarter restarter) {
        this(logs, showLog, restarter, Instant::now);
    }

    /** As above, with the time read from {@code clock} (tests). */
    AdeConfigRuns(Path logs, BiConsumer<Path, Path> showLog, Restarter restarter, Supplier<Instant> clock) {
        this.clock = clock;
        this.restarter = restarter;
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
     * 5): a Python script or module, a Node.js program, or an npm script, that the ADE also starts; or a Maven or
     * Gradle run read off the project's files whose JVM it can make wait for the debugger ({@link #debugsBuildRun}).
     * Pure.
     */
    static boolean debugsHere(RunConfiguration cfg) {
        return ideOnly(cfg) == null
                && (ScriptRunCommand.isPython(cfg.type())
                        || ScriptRunCommand.NODE.equals(cfg.type())
                        || ScriptRunCommand.NPM.equals(cfg.type())
                        || debugsBuildRun(cfg));
    }

    /**
     * Whether {@code cfg} is a Maven or Gradle run whose app JVM the ADE starts waiting for the debugger ({@link
     * #debugPlan}): {@code javafx:run} and {@code spring-boot:run}, and a Gradle task ({@code run}, {@code bootRun}:
     * {@code --debug-jvm}). Pure.
     */
    static boolean debugsBuildRun(RunConfiguration cfg) {
        String goal = cfg.target().strip();
        return MAVEN.equals(cfg.type()) && (JAVAFX_RUN.equals(goal) || SPRING_BOOT_RUN.equals(goal))
                || GRADLE.equals(cfg.type()) && !goal.isEmpty();
    }

    private static final String JAVAFX_RUN = "javafx:run";
    private static final String SPRING_BOOT_RUN = "spring-boot:run";

    /** The agent that makes a JVM wait for a debugger on {@code port} of the loopback interface. */
    static String jdwpAgent(int port) {
        return "-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:" + port;
    }

    /**
     * How a Maven or Gradle run ({@link #debugsBuildRun}) starts under the debugger: its {@link #plan}, with the JVM
     * the build forks for the app waiting for one. {@code javafx:run} takes no JVM option from the command line, so its
     * {@code javafx.executable} is {@code javaWrapper}, a script that runs {@code java} with the agent ({@link
     * #javaWrapperScript}); {@code spring-boot:run} takes the agent in {@code spring-boot.run.jvmArguments}; both on
     * {@code port}. A Gradle task gets {@code --debug-jvm}, and the port is the one its JVM's banner names. Pure but for
     * {@code machine}.
     *
     * @throws IllegalArgumentException when {@code cfg} is no such run
     */
    static Plan debugPlan(
            RunConfiguration cfg, Path project, Path folder, Machine machine, int port, @Nullable Path javaWrapper) {
        if (!debugsBuildRun(cfg)) {
            throw new IllegalArgumentException(tr("ade.debugStart.configInIde", kindName(cfg.type())));
        }
        Plan plan = plan(cfg, project, folder, machine);
        List<String> argv = new ArrayList<>(plan.argv());
        String goal = cfg.target().strip();
        int at = argv.indexOf(goal);
        if (GRADLE.equals(cfg.type())) {
            argv.add(at + 1, "--debug-jvm");
        } else if (JAVAFX_RUN.equals(goal)) {
            if (javaWrapper == null) {
                throw new IllegalArgumentException("javafx:run is debugged through a java wrapper");
            }
            argv.add(at, "-Djavafx.executable=" + javaWrapper);
        } else {
            argv.add(at, "-Dspring-boot.run.jvmArguments=" + jdwpAgent(port));
        }
        return new Plan(List.copyOf(argv), plan.dir(), plan.env());
    }

    /**
     * The script {@code javafx:run} runs in place of {@code java} under the debugger ({@link #debugPlan}): the Java
     * Maven itself runs on ({@code JAVA_HOME}'s, else the one on the PATH), with the agent on {@code port} before the
     * plugin's own arguments. Pure.
     */
    static String javaWrapperScript(int port, boolean windows) {
        String agent = jdwpAgent(port);
        if (windows) {
            return "@echo off\r\n"
                    + "set \"EDITORA_JAVA=java\"\r\n"
                    + "if defined JAVA_HOME if exist \"%JAVA_HOME%\\bin\\java.exe\" set"
                    + " \"EDITORA_JAVA=%JAVA_HOME%\\bin\\java.exe\"\r\n"
                    + "\"%EDITORA_JAVA%\" " + agent + " %*\r\n";
        }
        return "#!/bin/sh\n"
                + "# Editora: javafx:run's java under the debugger.\n"
                + "if [ -n \"$JAVA_HOME\" ] && [ -x \"$JAVA_HOME/bin/java\" ]; then JAVA=\"$JAVA_HOME/bin/java\"; else JAVA=java;"
                + " fi\n"
                + "exec \"$JAVA\" " + agent + " \"$@\"\n";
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
        return MAVEN.equals(type)
                || GRADLE.equals(type)
                || ScriptRunCommand.SHELL.equals(type)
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
            case MAVEN, GRADLE -> {
                boolean maven = MAVEN.equals(here.type());
                Path wrapper = folder.resolve(
                        maven
                                ? (machine.windows() ? "mvnw.cmd" : "mvnw")
                                : (machine.windows() ? "gradlew.bat" : "gradlew"));
                if (machine.windows()) {
                    argv.addAll(List.of("cmd.exe", "/c")); // mvn and gradle are .cmd/.bat scripts there
                }
                if (machine.isFile().test(wrapper)) {
                    argv.add(wrapper.toString()); // the version the project pins
                } else if (!here.interpreter().isBlank()) {
                    argv.addAll(ProgramArgs.parse(here.interpreter()));
                } else {
                    argv.add(maven ? "mvn" : "gradle");
                }
                argv.add(target);
                argv.addAll(args);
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
        return launch(cfg.name(), plan.argv(), plan.dir(), env, folder, new Again(cfg, project));
    }

    /**
     * Starts {@code cfg}, a Maven or Gradle run ({@link #debugsBuildRun}), with its app's JVM waiting for the debugger
     * on {@code port} (Maven; Gradle's names its own), as {@link #start} starts it: logged, tracked, listed under
     * Running. {@code javafx:run}'s {@code java} script is written beside the logs. Blocking.
     *
     * @throws IOException when the script or the log cannot be written or the build not started
     */
    Run startDebug(RunConfiguration cfg, Path project, Path folder, int port) throws IOException {
        Machine machine = Machine.here();
        Path wrapper = null;
        if (MAVEN.equals(cfg.type()) && JAVAFX_RUN.equals(cfg.target().strip())) {
            Files.createDirectories(logs);
            wrapper = logs.resolve(logName(folder, "javafx-debug-java").replaceFirst("\\.log$", "")
                    + (machine.windows() ? ".cmd" : ".sh"));
            Files.writeString(wrapper, javaWrapperScript(port, machine.windows()), StandardCharsets.UTF_8);
            if (!machine.windows() && !wrapper.toFile().setExecutable(true, true)) {
                throw new IOException("cannot make " + wrapper + " executable");
            }
        }
        Plan plan = debugPlan(cfg, project, folder, machine, port, wrapper);
        Map<String, String> env = new LinkedHashMap<>(AdeWorktreeSetup.env(AdeWorktreeSetup.PORTS.leased(folder)));
        env.putAll(plan.env());
        return launch(cfg.name(), plan.argv(), plan.dir(), env, folder, null);
    }

    /**
     * Starts {@code argv} in {@code folder} as a run named {@code name}, with {@code env} on top of the user's
     * environment: a worktree's setup or teardown (docs/ade-worktrees.md, "Worktree setup"). Its output goes to its log,
     * it is tracked as a Run process, and the Running section lists it with its Stop and its Log. Blocking.
     *
     * @throws IOException when the log cannot be written or the program not started
     */
    Run startCommand(String name, List<String> argv, Path folder, Map<String, String> env) throws IOException {
        return launch(name, argv, folder, env, folder, null);
    }

    private Run launch(
            String name, List<String> argv, Path dir, Map<String, String> env, Path folder, @Nullable Again again)
            throws IOException {
        if (closed) {
            throw new IOException("the window is closed"); // a Restart whose app took its time to end
        }
        // Before the process is there: a file saved while it starts counts as changed, for it may have read the old
        // one.
        Instant started = clock.get();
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
        Run run = new Run(name, folder.toAbsolutePath().normalize(), p, log, started, again);
        runs.add(run);
        if (closed) {
            stop(run); // closed while it started: stopAll did not see it
        }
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
                Again again = r.again();
                out.add(new AdeRunningApps.IdeRun(
                        r.process().pid(),
                        r.folder(),
                        () -> stop(r),
                        () -> showLog.accept(r.folder(), r.log()),
                        r.name(),
                        again == null
                                ? null
                                : (java.util.function.Consumer<@Nullable String> done) ->
                                        restarter.restart(r, again, done),
                        again == null ? null : r.started()));
            }
        }
        return out;
    }

    /** The runs started here, alive or not yet heard to end. */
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

    /** How long {@link #end} waits past the registry's grace period, once what is left was forced. */
    private static final long FORCED_MS = 3000;

    /**
     * Ends {@code run} and what it started, and waits until all of it is gone, so what starts next finds its ports
     * free. False when something is still alive after the grace period and a force. Blocking: off the FX thread.
     */
    static boolean end(Run run) {
        List<ProcessHandle> all = new ArrayList<>(run.process().descendants().toList());
        all.add(run.process().toHandle());
        ProcessRegistry.killTree(run.process());
        long deadline = System.nanoTime()
                + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(ProcessRegistry.GRACE_MS + FORCED_MS);
        for (ProcessHandle h : all) {
            try {
                h.onExit().get(Math.max(0, deadline - System.nanoTime()), java.util.concurrent.TimeUnit.NANOSECONDS);
            } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
                if (h.isAlive()) {
                    return false;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /** Ends every run, and starts none from now on (the window closed). */
    void stopAll() {
        closed = true;
        for (Run r : runs) {
            stop(r);
        }
    }
}
