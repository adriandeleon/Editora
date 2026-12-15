package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.build.BuildTool;
import com.editora.build.NpmProject;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.run.MissingProgram;
import com.editora.run.NpmLaunch;
import com.editora.toolchain.NodeRuntimes;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** What an npm-script run adds around the launch: its environment, a missing-program message, an install hint. */
final class NpmRunSupport {

    private NpmRunSupport() {}

    /** {@code FORCE_COLOR=1} — the consoles draw colours — unless {@code NO_COLOR} is set. */
    static Map<String, String> environment(@Nullable String noColor) {
        return noColor != null && !noColor.isEmpty() ? Map.of() : Map.of("FORCE_COLOR", "1");
    }

    /**
     * TEST SEAM — how many npm runs have been planned: every npm launch is, before it starts (off the FX thread), so
     * a test that declined one checks no plan was made instead of waiting a fixed time for a launch to show.
     */
    static final AtomicInteger PREPARED_FOR_TEST = new AtomicInteger();

    /**
     * Plans an npm / pnpm / yarn / bun run of {@code managerArgv} in {@code root} on the Node.js Run File would
     * pick there ({@link com.editora.toolchain.NodeRuntimes}: a project's {@code .nvmrc}, the Node.js setting, PATH) and
     * hands it to {@code onReady} on the FX thread. Which Node is a disk and PATH question, so a local run is
     * planned off the FX thread; on a remote host, WSL or a container the host's own PATH decides (no Node here).
     */
    static void prepare(
            Path root,
            @Nullable Path projectRoot,
            String nodeSetting,
            List<String> managerArgv,
            Consumer<NpmLaunch> onReady) {
        PREPARED_FOR_TEST.incrementAndGet();
        if (!ExecTargets.runsHere(root)) {
            onReady.accept(NpmLaunch.plan(managerArgv, null, null, false, false, p -> false));
            return;
        }
        String noColor = System.getenv("NO_COLOR");
        Thread.ofVirtual().name("npm-node").start(() -> {
            NpmLaunch launch = planLocal(root, projectRoot, nodeSetting, managerArgv, noColor);
            Platform.runLater(() -> onReady.accept(launch));
        });
    }

    /** The blocking part of {@link #prepare}. Not on the FX thread. */
    static NpmLaunch planLocal(
            Path root,
            @Nullable Path projectRoot,
            String nodeSetting,
            List<String> managerArgv,
            @Nullable String noColor) {
        NodeRuntimes.NodeRuntime node =
                NodeRuntimes.resolveLocal(root.resolve("package.json"), projectRoot, "", nodeSetting);
        return NpmLaunch.plan(
                managerArgv,
                node,
                ProcessRunner.augmentedPath(),
                Os.isWindows(),
                noColor != null && !noColor.isEmpty(),
                Files::isRegularFile);
    }

    /**
     * What to say when {@code executable} could not start because it is not installed — with why a package
     * manager was chosen ({@code reason}, e.g. {@code pnpm-lock.yaml}) — or null for any other failure.
     */
    static @Nullable String missingMessage(String executable, String error, String reason) {
        if (!MissingProgram.notFound(error)) {
            return null;
        }
        MissingProgram.Message m = MissingProgram.forProgram(executable, reason);
        return m == null ? null : tr(m.key(), m.args());
    }

    /**
     * Calls {@code onMissing} (on the FX thread) with the package manager's name when the package in {@code root}
     * declares dependencies but no {@code node_modules} exists in it or above it up to {@code projectRoot}.
     * Local folders only; the checks run off the FX thread.
     */
    static void whenDependenciesMissing(Path root, @Nullable Path projectRoot, Consumer<String> onMissing) {
        if (root == null || root.getFileSystem() != FileSystems.getDefault()) {
            return;
        }
        Thread.ofVirtual().name("npm-install-hint").start(() -> {
            if (dependenciesMissing(root, projectRoot)) {
                String manager = BuildTool.npmManager(root, projectRoot).manager();
                Platform.runLater(() -> onMissing.accept(manager));
            }
        });
    }

    /** Whether {@code root}'s package declares dependencies none of which can be installed (no node_modules). */
    static boolean dependenciesMissing(Path root, @Nullable Path projectRoot) {
        try {
            NpmProject p = NpmProject.parse(Files.readString(root.resolve("package.json")));
            if (!p.hasDependencies()) {
                return false;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        Path top = projectRoot == null ? null : projectRoot.toAbsolutePath().normalize();
        Path dir = root.toAbsolutePath().normalize();
        for (int i = 0; dir != null && i < 8; i++) {
            if (Files.isDirectory(dir.resolve("node_modules"))) {
                return false;
            }
            if (top == null || dir.equals(top) || !dir.startsWith(top)) {
                break;
            }
            dir = dir.getParent();
        }
        return true;
    }
}
