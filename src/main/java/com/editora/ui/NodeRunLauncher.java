package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.dap.JsLaunch;
import com.editora.doctor.NodeRuntimeRow;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.process.ProgramArgs;
import com.editora.run.DenoRun;
import com.editora.run.JsTestRunner;
import com.editora.run.NodeRunPlan;
import com.editora.run.RuntimeVersion;
import com.editora.run.TsRunRoute;
import com.editora.toolchain.NodeRuntimes;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Plans a Node.js launch ({@link NodeRunPlan}) for {@code RunCoordinator}: Run File, a {@code node} run
 * configuration, or a test file's ▶. Which Node and which folder are disk and PATH questions
 * ({@link NodeRuntimes}), and a TypeScript file also asks that Node for its version, so the plan is made off the
 * FX thread and handed back on it.
 */
final class NodeRunLauncher {

    private NodeRunLauncher() {}

    /**
     * What to plan.
     *
     * @param file the script
     * @param projectRoot this window's project root, or null
     * @param configured a run configuration's Interpreter ("" for Run File)
     * @param setting the Node.js setting ("" = automatic)
     * @param args program arguments
     * @param nodeOptions a run configuration's Node arguments (tokenized)
     * @param test whether to run the file's tests ({@code node --test})
     * @param userEnv a run configuration's variables
     * @param workingDir a configuration's own working directory, or null for the package root
     */
    record Spec(
            Path file,
            @Nullable Path projectRoot,
            String configured,
            String setting,
            List<String> args,
            List<String> nodeOptions,
            boolean test,
            Map<String, String> userEnv,
            @Nullable Path workingDir) {}

    /**
     * A ready launch.
     *
     * @param plan what to run
     * @param dir the folder it runs in
     * @param target the file as the plan names it (the compiled {@code .js} when that runs instead of a
     *     {@code .ts}): where the program starts in {@code plan.argv()}
     * @param notice a line for the console before the program's output (which file runs, a stale build), or null
     * @param route how a TypeScript file runs ({@link TsRunRoute.Kind#PLAIN} for everything else)
     * @param source why this Node.js was chosen ({@code .nvmrc, via nvm}), for the runtime chip
     */
    record Ready(
            NodeRunPlan plan,
            @Nullable Path dir,
            String target,
            @Nullable String notice,
            TsRunRoute.Kind route,
            @Nullable String source) {}

    /** Why {@code node} was chosen, in the user's words ({@code .nvmrc, via nvm}); null when unknown. */
    static @Nullable String source(NodeRuntimes.@Nullable NodeRuntime node) {
        return node == null ? null : NodeRuntimeRow.reason(node);
    }

    /**
     * The console line for a version file that asks for a Node.js nvm does not have, or null: the run goes on
     * with another Node, and says which.
     */
    static @Nullable String pinNotice(NodeRuntimes.@Nullable NodeRuntime node) {
        if (node == null || node.unmetVersion() == null) {
            return null;
        }
        return tr(
                "run.console.nodePinMissing",
                String.valueOf(node.versionFile()),
                node.unmetVersion(),
                NodeRuntimeRow.reason(node));
    }

    /** {@code version} with "Chosen from: {@code source}" under its banner, for the chip's tooltip. */
    static com.editora.run.@Nullable RuntimeVersion withSource(
            com.editora.run.@Nullable RuntimeVersion version, @Nullable String source) {
        if (version == null || source == null || source.isBlank()) {
            return version;
        }
        String detail = version.detail().isBlank() ? "" : version.detail() + "\n";
        return new RuntimeVersion(version.label(), detail + tr("run.runtimeSource", source));
    }

    private static final Duration VERSION_TIMEOUT = Duration.ofSeconds(10);

    /** i18n key: planning the run failed (a lookup threw); the launch says so rather than waiting forever. */
    static final String PLAN_FAILED = "status.run.nodePlanFailed";

    /**
     * Plans {@code spec} off the FX thread; {@code onReady} runs on the FX thread — always, with a plan whose {@link
     * NodeRunPlan#error} is {@link #PLAN_FAILED} when planning failed.
     */
    static void plan(Spec spec, Consumer<Ready> onReady) {
        plan(spec, onReady, NodeRunLauncher::planNow);
    }

    static void plan(Spec spec, Consumer<Ready> onReady, Function<Spec, Ready> planner) {
        Thread.ofVirtual().name("node-run-plan").start(() -> {
            Ready ready = planSafely(spec, planner);
            Platform.runLater(() -> onReady.accept(ready));
        });
    }

    /** {@code planner}'s plan of {@code spec}, or a failed one when it throws. */
    static Ready planSafely(Spec spec, Function<Spec, Ready> planner) {
        try {
            return planner.apply(spec);
        } catch (RuntimeException | Error e) {
            if (e instanceof VirtualMachineError vm) {
                throw vm;
            }
            Logger.getLogger(NodeRunLauncher.class.getName()).log(Level.WARNING, "planning the Node.js run failed", e);
            return new Ready(
                    new NodeRunPlan(List.of(), Map.of(), null, PLAN_FAILED),
                    null,
                    String.valueOf(spec.file()),
                    null,
                    TsRunRoute.Kind.PLAIN,
                    null);
        }
    }

    /** The blocking part of {@link #plan} (disk, PATH, a version probe). Not on the FX thread. */
    static Ready planNow(Spec spec) {
        Path file = spec.file();
        boolean here = ExecTargets.runsHere(file);
        String firstLine = RunCoordinator.firstLine(file);
        if (here
                && (spec.configured() == null || spec.configured().isBlank())
                && (firstLine == null || !firstLine.startsWith("#!"))) {
            // A file of a Deno project runs under Deno: its shebang or a configuration's Interpreter says otherwise.
            Optional<Path> deno = DenoRun.root(file, spec.projectRoot());
            if (deno.isPresent()) {
                return denoReady(spec, deno.get());
            }
            // A test file of a Jest or Vitest package runs under its runner, not node --test.
            if (spec.workingDir() == null && JsLaunch.isTestFile(file)) { // .jsx/.tsx too
                Optional<JsTestRunner.Runner> runner = JsTestRunner.find(file, spec.projectRoot());
                if (runner.isPresent()) {
                    return runnerReady(spec, runner.get());
                }
            }
        }
        Path dir = spec.workingDir() != null
                ? spec.workingDir()
                : here
                        ? NodeRuntimes.workingDirectory(file, spec.projectRoot())
                        : hostPackageRoot(file, spec.projectRoot());
        NodeRuntimes.NodeRuntime runtime = here
                ? NodeRuntimes.resolveLocal(file, spec.projectRoot(), spec.configured(), spec.setting())
                : hostRuntime(
                        file,
                        spec.projectRoot(),
                        spec.configured(),
                        ExecTargets.remoteTool(file, "node"),
                        () -> hostNvmNodes(dir != null ? dir : file.getParent()));
        String name = file.getFileName() == null ? "" : file.getFileName().toString();
        String version = null;
        Path runFile = file;
        String notice = null;
        List<String> loaderFlags = List.of();
        TsRunRoute.Kind route = TsRunRoute.Kind.PLAIN;
        boolean typeScript = NodeRunPlan.isTypeScript(name);
        if (typeScript) {
            version = version(runtime, dir);
            if (here && (firstLine == null || !firstLine.startsWith("#!"))) {
                // The project's tsx, else the compiled file, else plain Node.
                TsRunRoute chosen = TsRunRoute.choose(
                        file,
                        spec.projectRoot(),
                        Files::isRegularFile,
                        NodeRunLauncher::readSmall,
                        NodeRunLauncher::modified);
                route = chosen.kind();
                if (route == TsRunRoute.Kind.TSX) {
                    loaderFlags = TsRunRoute.tsxFlags(version);
                } else if (route == TsRunRoute.Kind.BUILT) {
                    runFile = chosen.target();
                    name = String.valueOf(runFile.getFileName());
                    notice = tr(
                            chosen.stale() ? "run.console.builtFileStale" : "run.console.builtFile",
                            relative(dir, runFile),
                            relative(dir, file));
                }
            }
        }
        String noColor = here ? System.getenv("NO_COLOR") : null;
        String target = ExecTargets.forPath(runFile).toTargetPath(runFile);
        NodeRunPlan plan = NodeRunPlan.plan(new NodeRunPlan.Request(
                target,
                name,
                spec.args(),
                firstLine,
                runtime,
                spec.configured() != null && !spec.configured().isBlank(),
                version,
                DenoRun.withoutFilter(spec.nodeOptions()), // a Deno test's name is not Node's
                spec.test(),
                noColor != null && !noColor.isEmpty(),
                spec.userEnv(),
                here ? p -> Files.isExecutable(Path.of(p)) : null,
                loaderFlags));
        String pin = pinNotice(runtime);
        if (pin != null) {
            notice = notice == null ? pin : pin + "\n" + notice;
        }
        return new Ready(plan, dir, target, notice, route, source(runtime));
    }

    /**
     * {@code spec} in the Deno project at {@code root} ({@link com.editora.run.DenoRun}): {@code deno run}, or
     * {@code deno test} for a test file, a Node test run ({@code --test}) or a Deno test's name carried in its Node
     * arguments; from {@code root}, with colours as Node's runs have them.
     */
    static Ready denoReady(Spec spec, Path root) {
        Path file = spec.file();
        String name = file.getFileName() == null ? "" : file.getFileName().toString();
        String filter = DenoRun.filterOf(spec.nodeOptions());
        boolean test =
                spec.test() || spec.nodeOptions().contains("--test") || filter != null || DenoRun.isTestFile(name);
        String target = file.toString();
        List<String> argv = DenoRun.argv(DenoRun.executable(), test, filter, target, spec.args());
        Map<String, String> env = new LinkedHashMap<>();
        String noColor = System.getenv("NO_COLOR");
        if ((noColor == null || noColor.isEmpty()) && !spec.userEnv().containsKey("NO_COLOR")) {
            env.put("FORCE_COLOR", "1"); // the Run console draws colours; Deno reads this as Node does
        }
        env.putAll(spec.userEnv());
        String config = Files.isRegularFile(root.resolve("deno.json")) ? "deno.json" : "deno.jsonc";
        return new Ready(
                new NodeRunPlan(argv, Collections.unmodifiableMap(env), null, null),
                spec.workingDir() != null ? spec.workingDir() : root,
                target,
                null,
                TsRunRoute.Kind.PLAIN,
                relative(spec.projectRoot(), root.resolve(config)));
    }

    /**
     * Test file {@code spec}'s tests under {@code runner} (Jest or Vitest) on the Node.js Run would pick, from the
     * package's folder: the runner's entry script on the file, narrowed to the test a debug launch carries in its Node
     * arguments ({@link com.editora.run.JsTestRunner#NAMES_ARG}). The runner's script is where the program starts.
     */
    static Ready runnerReady(Spec spec, JsTestRunner.Runner runner) {
        Path file = spec.file();
        NodeRuntimes.NodeRuntime node =
                NodeRuntimes.resolveLocal(file, spec.projectRoot(), spec.configured(), spec.setting());
        List<String> argv =
                node.argv(JsTestRunner.args(runner, file.toString(), JsTestRunner.namesOf(spec.nodeOptions())));
        Map<String, String> env = new LinkedHashMap<>();
        String noColor = System.getenv("NO_COLOR");
        if ((noColor == null || noColor.isEmpty()) && !spec.userEnv().containsKey("NO_COLOR")) {
            env.put("FORCE_COLOR", "1"); // the Run console draws colours
        }
        env.putAll(spec.userEnv());
        return new Ready(
                new NodeRunPlan(List.copyOf(argv), Collections.unmodifiableMap(env), null, null),
                runner.root(),
                runner.entry().toString(),
                pinNotice(node),
                TsRunRoute.Kind.PLAIN,
                source(node));
    }

    /**
     * On a remote host, WSL or a container: the package root as there, read through the file's own file system
     * (a few file checks, off the FX thread), so a program runs from the same folder as it does here (review
     * C109); the file's folder when there is none or the host cannot be asked.
     */
    static @Nullable Path hostPackageRoot(Path file, @Nullable Path projectRoot) {
        try {
            Path root = projectRoot != null && projectRoot.getFileSystem() == file.getFileSystem() ? projectRoot : null;
            return NodeRuntimes.packageRoot(file, root, null, Files::isRegularFile)
                    .orElse(file.getParent());
        } catch (RuntimeException e) {
            return file.getParent();
        }
    }

    /** {@code file} relative to {@code dir} when below it, else the whole path ('/'-separated for the console). */
    static String relative(@Nullable Path dir, Path file) {
        try {
            Path rel = dir != null && file.startsWith(dir) ? dir.relativize(file) : file;
            return rel.toString().replace('\\', '/');
        } catch (RuntimeException e) {
            return file.toString();
        }
    }

    private static Optional<String> readSmall(Path p) {
        try {
            return Files.size(p) > 256 * 1024 ? Optional.empty() : Optional.of(Files.readString(p));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static long modified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    private static final Duration NVM_LIST_TIMEOUT = Duration.ofSeconds(10);

    /**
     * A host's Node, chosen as here ({@link NodeRuntimes#resolveOnHost}): the configuration's Interpreter, else
     * the version a {@code .nvmrc}/{@code .node-version} on the host names when the host's nvm has it (review
     * C109), else the host's {@code node} tool ({@code hostTool}), else {@code node} on its PATH. A host that
     * cannot be asked counts as having no nvm.
     */
    static NodeRuntimes.NodeRuntime hostRuntime(
            Path file,
            @Nullable Path projectRoot,
            String configured,
            @Nullable String hostTool,
            Supplier<List<String>> nvmNodes) {
        Path root = projectRoot != null && projectRoot.getFileSystem() == file.getFileSystem() ? projectRoot : null;
        try {
            return NodeRuntimes.resolveOnHost(file, root, configured, hostTool, nvmNodes);
        } catch (RuntimeException e) {
            // The host's file system failed mid-walk: its own Node, as before version files counted there.
            String command = configured != null && !configured.isBlank() ? configured : hostTool;
            List<String> argv =
                    command == null || command.isBlank() ? List.of() : ProgramArgs.tokenize(command.strip());
            return new NodeRuntimes.NodeRuntime(
                    argv.isEmpty() ? List.of("node") : argv,
                    configured != null && !configured.isBlank()
                            ? NodeRuntimes.Source.CONFIGURATION
                            : argv.isEmpty() ? NodeRuntimes.Source.PATH : NodeRuntimes.Source.SETTING,
                    null);
        }
    }

    /**
     * The nvm-installed {@code node}s on the host that holds {@code dir} ({@link NodeRuntimes#HOST_NVM_NODES_SCRIPT}
     * run there, one round trip); empty when the host cannot say.
     */
    private static List<String> hostNvmNodes(@Nullable Path dir) {
        try {
            ProcessRunner.Result r = ProcessRunner.run(
                    dir, NVM_LIST_TIMEOUT, List.of("/bin/sh", "-c", NodeRuntimes.HOST_NVM_NODES_SCRIPT));
            return r == null || !r.ok() ? List.of() : r.out().lines().toList();
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** What {@code runtime --version} prints, or null when it cannot say. */
    private static @Nullable String version(NodeRuntimes.NodeRuntime runtime, @Nullable Path dir) {
        try {
            ProcessRunner.Result r = ProcessRunner.run(dir, VERSION_TIMEOUT, runtime.argv(List.of("--version")));
            return r == null ? null : (r.out() + "\n" + r.err()).strip();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
