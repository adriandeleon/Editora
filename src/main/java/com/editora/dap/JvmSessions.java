package com.editora.dap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.dap.jvm.JvmDebugAdapter;
import com.editora.dap.jvm.JvmDebugServer;
import com.editora.process.ProgramArgs;
import com.editora.run.ClojureRun;
import com.editora.run.JvmScriptRun;
import com.editora.run.KotlinRun;
import com.editora.run.RunService;
import com.editora.run.ScalaRun;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Debug sessions of the other JVM languages: a script or program run under Editora's own JVM adapter, an
 * attach to a running JVM, and the sessions a language server hosts (Metals).
 *
 * <p>Moved out of {@link DapManager} for size: the code is the manager's, reaching its session state through
 * {@link #dap}, and runs on the same threads with the same session checks as it did there.
 */
final class JvmSessions {
    private final DapManager dap;

    JvmSessions(DapManager dap) {
        this.dap = dap;
    }

    /**
     * Debugs JVM-language script {@code file} ({@code groovy}, {@code clojure}) in {@code cwd} — a run
     * configuration's folder, or null for the one the tool runs it in —
     * with the arguments and environment set beforehand. Restart repeats it.
     */
    void startJvmScript(Path file, String language, @Nullable Path cwd) {
        dap.jvmCwd = cwd;
        dap.jvmJar = null;
        dap.startProgram(file, language);
        dap.restartAction = () -> startJvmScript(file, language, cwd);
    }

    /** The {@code java} that runs {@link DapManager#jvmJar}: the session JDK's. */
    private volatile String jvmJava = "java";

    /**
     * Debugs compiled Kotlin program {@code file} — its {@code jar}, built beforehand — as
     * {@code java [VM arguments] -jar <jar> args…} on {@code java}, in {@code cwd} (null: the file's folder), with
     * the arguments, VM arguments and environment set beforehand. The debugger's agent goes on that command line.
     * Restart repeats it with the same jar; the coordinator's own restart compiles an edited file again.
     */
    void startJvmProgram(Path file, String language, @Nullable Path cwd, Path jar, String java) {
        dap.jvmCwd = cwd;
        dap.jvmJar = jar;
        jvmJava = java == null || java.isBlank() ? "java" : java;
        dap.startProgram(file, language);
        dap.restartAction = () -> startJvmProgram(file, language, cwd, jar, java);
    }

    /**
     * Attaches Editora's JVM adapter to a JVM listening at {@code host:port} — one a build tool started under a
     * suspended JDWP agent — for a program in a language java-debug cannot map ({@code language}), anchored at
     * {@code file}. Ending the session detaches; the JVM's owner stops it. Restart attaches again.
     */
    void startJvmAttach(Path file, String language, String host, int port) {
        DapServerRegistry.DapServerSpec spec = DapServerRegistry.specFor(language);
        if (spec == null || spec.kind() != DapServerRegistry.Kind.JVM) {
            dap.listener.onError(tr("debug.error.noAdapter"));
            return;
        }
        dap.restartAction = () -> startJvmAttach(file, language, host, port);
        dap.debugFile = file;
        long epoch = dap.beginSession();
        dap.setState(DapManager.State.STARTING);
        List<DapModels.FileBreakpoints> bps = dap.shared.breakpointsSupplier.get();
        List<String> filters = dap.filtersFor(language);
        dap.startupTask = dap.io.submit(() -> {
            try {
                Map<String, Object> attach = new LinkedHashMap<>();
                attach.put("hostName", host == null || host.isBlank() ? "localhost" : host);
                attach.put("port", port);
                attach.put("language", language);
                Path root = file == null ? null : jvmSourceRoot(file);
                if (root != null) {
                    attach.put("cwd", root.toString());
                }
                if (file != null) {
                    addSourceSets(attach, file); // a frame in any of the build's files finds it
                }
                if (file != null) {
                    attach.put("sourceFiles", List.of(file.toString()));
                }
                JvmDebugServer.Connection adapter = JvmDebugServer.open(new JvmDebugAdapter()); // no port (M4)
                DapClient c = new DapClient(dap.sessionHost(epoch));
                c.setPaths(DapPaths.LOCAL);
                c.setBreakpoints(bps);
                c.setExceptionFilters(filters);
                if (!dap.publishClient(epoch, c)) {
                    c.dispose();
                    closeQuietly(adapter);
                    return;
                }
                c.connectStreams(adapter.fromAdapter(), adapter.toAdapter(), adapter, spec.adapterId())
                        .whenComplete((caps, e) -> {
                            if (e != null) {
                                dap.fail(epoch, tr("debug.error.connectFailed", DapManager.msg(e)), e);
                                return;
                            }
                            if (!dap.isCurrent(epoch)) {
                                c.dispose();
                                return;
                            }
                            c.attach(attach).whenComplete((v, ae) -> {
                                if (ae != null) {
                                    dap.fail(epoch, tr("debug.error.launchFailed", DapManager.msg(ae)), ae);
                                }
                            });
                            dap.fx(() -> {
                                if (dap.isCurrent(epoch, c)) {
                                    dap.setState(DapManager.State.RUNNING);
                                }
                            });
                        });
            } catch (Exception e) {
                dap.fail(epoch, tr("debug.error.startFailed", DapManager.msg(e)), e);
            }
        });
    }

    /** Ends an in-process adapter connection nobody will use (its session was replaced while starting). */
    private static void closeQuietly(JvmDebugServer.Connection adapter) {
        try {
            adapter.close();
        } catch (Exception ignored) {
            // the adapter thread ends when its end of the pipe closes; nothing else to do
        }
    }

    /** The folder an attached program's sources are looked up under: the file's build root, else its folder. */
    private static @Nullable Path jvmSourceRoot(Path file) {
        Path root = buildRoot(file);
        return root != null ? root : file.toAbsolutePath().getParent();
    }

    private static final List<String> BUILD_MARKERS = List.of(
            "settings.gradle.kts",
            "settings.gradle",
            "build.gradle.kts",
            "build.gradle",
            "pom.xml",
            "build.sbt",
            "deps.edn",
            "project.clj");

    /** The nearest folder above {@code file} with a build file (Gradle, Maven, sbt, Clojure), or null. */
    static @Nullable Path buildRoot(Path file) {
        Path dir = file.toAbsolutePath().getParent();
        for (Path p = dir; p != null; p = p.getParent()) {
            for (String marker : BUILD_MARKERS) {
                if (Files.isRegularFile(p.resolve(marker))) {
                    return p;
                }
            }
        }
        return null;
    }

    /** Language folders of a source set ({@code src/main/kotlin}) whose files a class's source path is under. */
    private static final java.util.Set<String> SOURCE_SET_LANGUAGES =
            java.util.Set.of("java", "kotlin", "groovy", "scala", "clojure", "resources");

    /** Folders never walked for source sets: build output, tools' own, dependencies. */
    private static final java.util.Set<String> NOT_SOURCES = java.util.Set.of(
            "build",
            "target",
            "out",
            "bin",
            "node_modules",
            ".git",
            ".gradle",
            ".idea",
            ".bsp",
            ".metals",
            ".bloop",
            ".cpcache",
            ".shadow-cljs",
            ".editora");

    /** At most this many folders are looked at, and this many roots kept: a huge tree costs a bounded walk. */
    static final int MAX_WALKED = 5_000;

    static final int MAX_ROOTS = 64;

    /**
     * The source folders of the build at {@code root}, each module's: {@code src/<set>/<language>} (Gradle and
     * Maven: {@code src/main/kotlin}, {@code src/test/groovy}) and a bare {@code src} (Clojure, a plain layout).
     * JDI names a class's source by its package path ({@code com/acme/Util.kt}), which is found only under such a
     * folder; without them an attach, or a Kotlin program in a multi-file build, showed no source for any file
     * but the launched one and those with breakpoints, and an uncaught exception that passed only through such
     * files was the runtime's, no stop. Empty for no root.
     */
    static List<String> sourceSetRoots(@Nullable Path root) {
        if (root == null || !Files.isDirectory(root)) {
            return List.of();
        }
        List<String> out = new java.util.ArrayList<>();
        int[] walked = {0};
        try {
            Files.walkFileTree(
                    root,
                    java.util.EnumSet.noneOf(java.nio.file.FileVisitOption.class),
                    6,
                    new java.nio.file.SimpleFileVisitor<>() {
                        @Override
                        public java.nio.file.FileVisitResult preVisitDirectory(
                                Path dir, java.nio.file.attribute.BasicFileAttributes attrs) {
                            if (++walked[0] > MAX_WALKED || out.size() >= MAX_ROOTS) {
                                return java.nio.file.FileVisitResult.TERMINATE;
                            }
                            Path name = dir.getFileName();
                            if (!dir.equals(root) && name != null && NOT_SOURCES.contains(name.toString())) {
                                return java.nio.file.FileVisitResult.SKIP_SUBTREE;
                            }
                            Path parent = dir.getParent();
                            Path grand = parent == null ? null : parent.getParent();
                            if (name != null && "src".equals(name.toString())) {
                                out.add(dir.toString()); // Clojure's src/, and src/<package> layouts
                                return java.nio.file.FileVisitResult.CONTINUE;
                            }
                            if (name != null
                                    && grand != null
                                    && grand.getFileName() != null
                                    && "src".equals(grand.getFileName().toString())
                                    && SOURCE_SET_LANGUAGES.contains(name.toString())) {
                                out.add(dir.toString());
                                return java.nio.file.FileVisitResult.SKIP_SUBTREE; // packages below: no more roots
                            }
                            return java.nio.file.FileVisitResult.CONTINUE;
                        }

                        @Override
                        public java.nio.file.FileVisitResult visitFileFailed(Path file, IOException e) {
                            return java.nio.file.FileVisitResult.CONTINUE; // an unreadable folder: skipped
                        }
                    });
        } catch (IOException e) {
            // what was found so far is still right
        }
        return List.copyOf(out);
    }

    /** {@code launch}'s source roots with the build's source sets of {@code file} after them. */
    static void addSourceSets(Map<String, Object> launch, Path file) {
        List<String> sets = sourceSetRoots(buildRoot(file));
        if (sets.isEmpty()) {
            return;
        }
        List<String> roots = new java.util.ArrayList<>();
        if (launch.get("sourceRoots") instanceof List<?> given) {
            given.forEach(r -> roots.add(String.valueOf(r)));
        }
        for (String set : sets) {
            if (!roots.contains(set)) {
                roots.add(set);
            }
        }
        launch.put("sourceRoots", List.copyOf(roots));
    }

    /**
     * Editora's own JVM adapter ({@link com.editora.dap.jvm.JvmDebugAdapter}), served in this process on a
     * loopback port: the program runs as Run runs it ({@code groovy Script.groovy args…} on the session's JDK),
     * with the JDWP agent in the variable its launcher hands the JVM, started by this client
     * ({@code runInTerminal}) so its output, input and exit code are the Debug console's.
     */
    void startJvm(
            Path file,
            DapServerRegistry.DapServerSpec spec,
            List<DapModels.FileBreakpoints> bps,
            @Nullable List<String> filters,
            long epoch)
            throws IOException {
        String language = spec.language();
        if ("clojure".equals(language)
                && file.getFileName() != null
                && !ClojureRun.runnable(file.getFileName().toString())) {
            dap.fail(
                    epoch,
                    tr(
                            "debug.error.notDebuggable.clojureFile",
                            file.getFileName().toString()));
            return;
        }
        String toolName = JvmScriptRun.tool(language, file);
        if (!JvmScriptRun.debuggable(toolName)) {
            // Babashka is a native program: there is no JVM for a debugger to attach to.
            dap.fail(epoch, tr("debug.error.notDebuggable." + toolName));
            return;
        }
        String tool = toolName == null ? null : dap.jvmToolLocator.apply(toolName);
        if (toolName == null || tool == null) {
            dap.fail(epoch, tr(JvmScriptRun.missingToolKeyFor(toolName)));
            return;
        }
        Map<String, Object> launch = new LinkedHashMap<>();
        Map<String, String> launchEnv = dap.env;
        Path directory = null;
        Path jar = dap.jvmJar;
        List<String> argv;
        if (jar != null) {
            // A Kotlin program: `java` is its own launcher, its VM arguments on that command line.
            argv = KotlinRun.programArgv(jvmJava, jvmOptions(), jar.toString(), dap.programArgs);
            launch.put("jvmOptionsInArgv", true); // the agent goes first
        } else if (JvmScriptRun.takesJvmOptionsInArgv(language)) {
            // Scala CLI: the agent (and the VM arguments) as --java-opt; the file, or its project folder with
            // the file's main class. It compiles before the JVM starts — a first run fetches the compiler too.
            ScalaRun.Owner owner = ScalaRun.ownerOf(file, null, Files::isRegularFile);
            List<String> inputs = ScalaRun.cliInputs(
                    file.toString(),
                    owner,
                    owner.root() == null ? null : owner.root().toString(),
                    ScalaRun.mainClass(DapManager.readQuietly(file)));
            argv = JvmScriptRun.scalaCliDebug(tool, inputs, jvmOptions(), dap.programArgs);
            launch.put("agentArgument", JvmScriptRun.AGENT_ARGUMENT);
            launch.put("connectTimeoutMs", SCALA_CLI_CONNECT_TIMEOUT_MS);
            if (owner.root() != null) {
                launch.put("sourceRoots", List.of(owner.root().toString()));
            }
        } else {
            // The configuration's VM arguments go where the tool hands them to its JVM, beside the debugger's agent.
            JvmScriptRun.Launch how = JvmScriptRun.launch(
                    language,
                    toolName,
                    tool,
                    file,
                    file.toString(),
                    dap.programArgs,
                    dap.vmArgsFor(LaunchConfig.Target.LOCAL),
                    true,
                    dap.env,
                    System.getenv());
            JvmScriptRun.Notice notice = how.notice();
            if (notice != null && notice.fatal()) {
                // A plain `clojure` launcher (Debian's) that cannot run this file: what to install, not "-M".
                dap.fail(epoch, tr(notice.key(), notice.argArray()));
                return;
            }
            if (notice != null) {
                dap.sessionEvents.onOutput(
                        epoch, tr(notice.key(), notice.argArray()) + "\n", DapManager.COMMAND_CATEGORY);
            }
            argv = how.argv();
            launchEnv = how.env();
            directory = how.directory();
            if (how.javaFirst()) {
                launch.put("jvmOptionsInArgv", true); // java … clojure.main: the agent right after java
            } else {
                launch.put("jvmOptionsVariable", JvmScriptRun.jvmOptionsVariable(language, toolName));
                String prefix = JvmScriptRun.jvmOptionPrefix(toolName);
                if (prefix != null) {
                    launch.put("jvmOptionPrefix", prefix);
                }
            }
            if (directory != null) {
                launch.put("sourceRoots", List.of(directory.toString()));
            }
        }
        Map<String, String> programEnv = launchEnv;
        launch.put("argv", argv);
        Path folder = dap.jvmCwd != null ? dap.jvmCwd : directory;
        launch.put("cwd", folder != null ? folder.toString() : DapManager.cwdOf(file));
        launch.put("env", programEnv);
        launch.put("language", language);
        launch.put("sourceFiles", List.of(file.toString())); // its frames find it whatever folder it sits in
        addSourceSets(launch, file); // and the build's other files theirs
        dap.sessionEvents.onOutput(epoch, RunService.commandLine(argv) + "\n", DapManager.COMMAND_CATEGORY);
        JvmDebugServer.Connection adapter = JvmDebugServer.open(new JvmDebugAdapter()); // no port (M4)
        DapClient c = new DapClient(dap.sessionHost(epoch));
        c.setPaths(DapPaths.LOCAL);
        c.setBreakpoints(bps);
        c.setExceptionFilters(filters);
        c.setRunsDebuggee(true); // the program is this client's: the Debug console's output, input and exit code
        if (!dap.publishClient(epoch, c)) {
            c.dispose();
            closeQuietly(adapter);
            return;
        }
        c.connectStreams(adapter.fromAdapter(), adapter.toAdapter(), adapter, spec.adapterId())
                .whenComplete((caps, e) -> {
                    if (e != null) {
                        dap.fail(epoch, tr("debug.error.connectFailed", DapManager.msg(e)), e);
                        return;
                    }
                    if (!dap.isCurrent(epoch)) {
                        c.dispose();
                        return;
                    }
                    c.launch(launch).whenComplete((v, le) -> {
                        if (le != null) {
                            dap.fail(epoch, tr("debug.error.launchFailed", DapManager.msg(le)), le);
                        }
                    });
                    dap.fx(() -> {
                        if (dap.isCurrent(epoch, c)) {
                            dap.setState(DapManager.State.RUNNING);
                            dap.listener.onDebuggeeRuntime(List.of(tool), DapManager.runtimeWhere(file), programEnv);
                        }
                    });
                });
    }

    /** How long a Scala CLI program may take to compile and connect back (a first run downloads the compiler). */
    private static final long SCALA_CLI_CONNECT_TIMEOUT_MS = 5 * 60_000;

    /** How long a language server may take to start a debug adapter: Metals compiles the build target first. */
    private static final Duration HOSTED_START_TIMEOUT = Duration.ofMinutes(10);

    /** The VM arguments set for the next launch, as arguments. */
    private List<String> jvmOptions() {
        List<String> list = dap.vmArgList;
        return list != null ? list : ProgramArgs.tokenize(dap.vmArgs);
    }

    /**
     * Whether {@code file} is debugged by its language server's own adapter ({@link DapServerRegistry.Kind
     * #LANGUAGE_SERVER}) rather than the fallback: for Scala, a file of an sbt, Mill, Gradle or Maven build —
     * Metals has imported it and knows its classpath. A script, or a Scala CLI project, runs under Scala CLI.
     */
    static boolean serverDebugs(Path file, String language) {
        if (!"scala".equals(language)) {
            return true;
        }
        ScalaRun.Build build =
                ScalaRun.ownerOf(file, null, Files::isRegularFile).build();
        return build == ScalaRun.Build.SBT || build == ScalaRun.Build.MILL || build == ScalaRun.Build.OTHER;
    }

    /**
     * A debug adapter the file's language server starts ({@link HostedDebugAdapter}): Metals'
     * {@code debug-adapter-start} with the file, its arguments, VM arguments and environment compiles the build
     * target, starts scala-debug-adapter and answers its socket. The adapter runs the program and reports its
     * output; this client only connects, sends {@code launch} and the breakpoints.
     */
    void startHosted(
            Path file,
            DapServerRegistry.DapServerSpec spec,
            List<DapModels.FileBreakpoints> bps,
            @Nullable List<String> filters,
            long epoch) {
        String language = spec.language();
        String command = HostedDebugAdapter.startCommand(language);
        Map<String, Object> params =
                HostedDebugAdapter.discovery(file.toUri().toString(), false, dap.programArgs, jvmOptions(), dap.env);
        dap.fx(() -> {
            if (!dap.isCurrent(epoch)) {
                return;
            }
            if (command == null || !dap.lsp.isManaged(file)) {
                dap.fail(
                        epoch,
                        tr("debug.error.hostedNoServer", file.getFileName().toString()));
                return;
            }
            dap.sessionEvents.onOutput(epoch, tr("debug.hosted.starting") + "\n", DapManager.COMMAND_CATEGORY);
            dap.executeCommand(file, command, List.of(params), HOSTED_START_TIMEOUT, (res, err) -> {
                if (!dap.isCurrent(epoch)) {
                    return;
                }
                if (err != null) {
                    dap.fail(epoch, tr("debug.error.sessionFailed", DapManager.msg(err)), err);
                    return;
                }
                HostedDebugAdapter.Address address = HostedDebugAdapter.address(res);
                if (address == null) {
                    dap.fail(epoch, tr("debug.error.noPort"));
                    return;
                }
                // The adapter (and the program it starts) live inside that server: pin it for the session.
                dap.lspLease.run();
                dap.lspLease = dap.lsp.retain(file);
                DapClient c = new DapClient(dap.sessionHost(epoch));
                c.setPaths(DapPaths.LOCAL);
                c.setBreakpoints(bps);
                c.setExceptionFilters(filters);
                if (!dap.publishClient(epoch, c)) {
                    c.dispose();
                    return;
                }
                Map<String, Object> launch = new LinkedHashMap<>();
                launch.put("name", address.name().isBlank() ? file.getFileName().toString() : address.name());
                launch.put("noDebug", false);
                dap.io.submit(() -> c.connect(address.port(), spec.adapterId()).whenComplete((caps, e) -> {
                    if (e != null) {
                        dap.fail(epoch, tr("debug.error.connectFailed", DapManager.msg(e)), e);
                        return;
                    }
                    if (!dap.isCurrent(epoch, c)) {
                        c.dispose();
                        return;
                    }
                    c.launch(launch).whenComplete((v, le) -> {
                        if (le != null) {
                            dap.fail(epoch, tr("debug.error.launchFailed", DapManager.msg(le)), le);
                            return;
                        }
                        dap.fx(() -> {
                            if (dap.isCurrent(epoch, c) && dap.state == DapManager.State.STARTING) {
                                dap.setState(DapManager.State.RUNNING);
                            }
                        });
                    });
                }));
            });
        });
    }
}
