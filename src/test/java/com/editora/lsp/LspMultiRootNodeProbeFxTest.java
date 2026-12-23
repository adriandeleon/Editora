package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of multi-root {@code workspaceFolders} against the real servers: two roots opened in one window.
 * Pyright takes workspace-folder changes, so the second root joins the first root's process
 * ({@code didChangeWorkspaceFolders}) and both roots' diagnostics and definitions come from that one process; a root
 * nested in the first has a Pyright of its own.
 * typescript-language-server does not advertise folder changes (probed 2026-11-30), so each root keeps a server of
 * its own, and both still work.
 *
 * <p>Locally: {@code ./mvnw test -Dtest=LspMultiRootNodeProbeFxTest -Dgroups=node -Dnode.probe=true}, with
 * {@code pyright-langserver} and {@code typescript-language-server} on the PATH.
 */
@Tag("node")
@Tag("fx")
class LspMultiRootNodeProbeFxTest {

    private static final long WAIT_SECONDS = 90;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path work;

    /** How long a server must have said nothing about a file for its last word on it to stand. */
    private static final long QUIET_MILLIS = 2_000;

    private record Published(List<LspDiagnostic> diagnostics, long atNanos) {}

    private final Map<Path, Published> latest = new ConcurrentHashMap<>();

    /**
     * Waits until {@code file}'s diagnostics are {@code right} and no more came for {@link #QUIET_MILLIS}.
     * The first publish is not enough: Pyright publishes again as its settings arrive, and a wrong second one was the
     * bug a test that stopped at the first never saw.
     */
    private void settled(Path file, Predicate<List<LspDiagnostic>> right, String what) throws Exception {
        boolean held = Await.holdsWithin(
                () -> {
                    Published p = latest.get(file);
                    return p != null
                            && right.test(p.diagnostics())
                            && System.nanoTime() - p.atNanos() > TimeUnit.MILLISECONDS.toNanos(QUIET_MILLIS);
                },
                Duration.ofSeconds(WAIT_SECONDS));
        assertTrue(held, () -> "waited for " + what + "; last published: " + latest.get(file));
    }

    private static Predicate<List<LspDiagnostic>> says(String text) {
        return all -> all.stream().anyMatch(d -> d.message().contains(text));
    }

    private LspManager manager() {
        LspManager manager = new LspManager(
                (f, d) -> {
                    if (d != null && !d.isEmpty()) {
                        latest.put(f, new Published(d, System.nanoTime()));
                    }
                },
                (type, message) -> {});
        manager.configure(true, Map.of());
        return manager;
    }

    private static void onFx(Runnable task) {
        Platform.runLater(task);
    }

    private static <T> T onFxGet(java.util.concurrent.Callable<T> task) throws Exception {
        var f = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                f.complete(task.call());
            } catch (Exception e) {
                f.completeExceptionally(e);
            }
        });
        return f.get(10, TimeUnit.SECONDS);
    }

    private static List<LspManager.Target> definition(LspManager m, Path file, int line, int character)
            throws Exception {
        var got = new CompletableFuture<List<LspManager.Target>>();
        onFx(() -> m.definition(file, line, character, got::complete));
        return got.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    /** The live descendants of this JVM started since {@code since} whose command line names {@code program}. */
    private static long processesRunning(String program, java.time.Instant since) {
        return ProcessHandle.current()
                .descendants()
                .filter(ProcessHandle::isAlive)
                .filter(p -> p.info().commandLine().orElse("").contains(program))
                .filter(p -> !p.info().startInstant().orElse(since).isBefore(since))
                .count();
    }

    @Test
    void pyrightServesTwoRootsFromOneProcess() throws Exception {
        pyrightServesBoth(work.resolve("alpha"), work.resolve("beta"), true);
    }

    /**
     * A Python sub-project ({@code backend/} with its own venv) inside the project has a Pyright of its own: in one
     * process, the outer folder's program checked its files as well, with the outer interpreter.
     */
    @Test
    void aNestedPythonSubProjectIsCheckedWithItsOwnInterpreter() throws Exception {
        pyrightServesBoth(work.resolve("app"), work.resolve("app/backend"), false);
    }

    private void pyrightServesBoth(Path alpha, Path beta, boolean oneProcess) throws Exception {
        assumeTrue(Boolean.getBoolean("node.probe"), "opt-in: -Dnode.probe=true");
        assumeTrue(LspManager.available(List.of("pyright-langserver")), "needs pyright-langserver");
        java.time.Instant started = java.time.Instant.now().minusSeconds(1);
        Path rootA = Files.createDirectories(alpha);
        Path rootB = Files.createDirectories(beta);
        Files.writeString(rootA.resolve("helper_a.py"), "def fa(x: int) -> int:\n    return x\n");
        Files.writeString(rootB.resolve("helper_b.py"), "def fb(x: int) -> int:\n    return x\n");
        // beta has a venv with a package alpha lacks: each folder must be analysed with its own interpreter
        Process venv = new ProcessBuilder(
                        "python3",
                        "-m",
                        "venv",
                        "--without-pip",
                        rootB.resolve(".venv").toString())
                .redirectErrorStream(true)
                .start();
        assumeTrue(venv.waitFor(60, TimeUnit.SECONDS) && venv.exitValue() == 0, "python3 can make a venv");
        Path sitePackages;
        try (var walk = Files.walk(rootB.resolve(".venv/lib"))) {
            sitePackages = walk.filter(p -> p.getFileName().toString().equals("site-packages"))
                    .findFirst()
                    .orElseThrow();
        }
        Files.createDirectories(sitePackages.resolve("betapkg"));
        Files.writeString(sitePackages.resolve("betapkg/__init__.py"), "VALUE = 1\n");
        String textA = "from helper_a import fa\nfa(1)\nimport betapkg\nprint(undefined_alpha, betapkg)\n";
        String textB = "from helper_b import fb\nfb(2)\nimport betapkg\nprint(undefined_beta, betapkg)\n";
        Path a = Files.writeString(rootA.resolve("app_a.py"), textA);
        Path b = Files.writeString(rootB.resolve("app_b.py"), textB);

        LspManager m = manager();
        m.setPythonInterpreterResolver(root -> {
            Path python = root.resolve(".venv/bin/python");
            return Files.exists(python) ? python.toString() : null;
        });
        try {
            onFx(() -> m.openDocument(a, rootA, "python", textA));
            settled(a, says("undefined_alpha").and(says("betapkg")), "alpha's diagnostics, without betapkg");
            onFx(() -> m.openDocument(b, rootB, "python", textB));
            // beta's interpreter is found off the FX thread and pushed: Pyright re-reads beta's folder settings
            settled(b, says("undefined_beta").and(says("betapkg").negate()), "beta to find betapkg in its own venv");
            settled(a, says("undefined_alpha").and(says("betapkg")), "alpha still lacks betapkg");
            assertEquals(rootB.resolve(".venv/bin/python").toString(), onFxGet(() -> m.pythonPathFor(b)));

            LanguageServerSession sa = onFxGet(() -> m.runningSessionFor(a));
            LanguageServerSession sb = onFxGet(() -> m.runningSessionFor(b));
            assertNotNull(sa);
            assertNotNull(sb);
            if (oneProcess) {
                assertSame(sa, sb, "beta joined alpha's Pyright");
                assertEquals(2, sa.workspaceFolders().get().size());
            } else {
                assertNotSame(sa, sb, "a nested root's Pyright is its own");
            }
            assertEquals(oneProcess ? 1 : 2, processesRunning("pyright-langserver", started), "Pyright processes");

            List<LspManager.Target> defB = definition(m, b, 1, 0); // fb(2) → helper_b.py
            assertTrue(defB.stream().anyMatch(t -> rootB.resolve("helper_b.py").equals(t.file())), "beta's: " + defB);
            List<LspManager.Target> defA = definition(m, a, 1, 0);
            assertTrue(defA.stream().anyMatch(t -> rootA.resolve("helper_a.py").equals(t.file())), "alpha's: " + defA);
        } finally {
            m.close();
        }
    }

    @Test
    void typescriptLanguageServerKeepsOneProcessPerRootAndBothWork() throws Exception {
        assumeTrue(Boolean.getBoolean("node.probe"), "opt-in: -Dnode.probe=true");
        assumeTrue(LspManager.available(List.of("typescript-language-server")), "needs typescript-language-server");
        Path rootA = Files.createDirectories(work.resolve("alpha"));
        Path rootB = Files.createDirectories(work.resolve("beta"));
        for (Path r : List.of(rootA, rootB)) {
            Files.writeString(
                    r.resolve("package.json"), "{\"name\":\"" + r.getFileName() + "\",\"version\":\"1.0.0\"}\n");
            Files.writeString(r.resolve("lib.ts"), "export function twice(n: number): number {\n  return n * 2;\n}\n");
        }
        String text = "import { twice } from './lib';\nconst n: number = twice(1);\nn.nope();\n";
        Path a = Files.writeString(rootA.resolve("app.ts"), text);
        Path b = Files.writeString(rootB.resolve("app.ts"), text);

        LspManager m = manager();
        try {
            onFx(() -> m.openDocument(a, rootA, "typescript", text));
            settled(a, says("nope"), "alpha's diagnostics");
            onFx(() -> m.openDocument(b, rootB, "typescript", text));
            settled(b, says("nope"), "beta's diagnostics");

            LanguageServerSession sa = onFxGet(() -> m.runningSessionFor(a));
            LanguageServerSession sb = onFxGet(() -> m.runningSessionFor(b));
            assertNotNull(sa);
            assertNotSame(sa, sb, "typescript-language-server keeps a server per root");

            List<LspManager.Target> defB = definition(m, b, 1, 18); // twice( → beta's lib.ts
            assertTrue(defB.stream().anyMatch(t -> rootB.resolve("lib.ts").equals(t.file())), "beta's: " + defB);
        } finally {
            m.close();
        }
    }
}
