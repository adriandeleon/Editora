package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of {@code workspace/diagnostic} against the real Pyright, with pull diagnostics on (Editora starts the
 * Python server with {@code disablePullDiagnostics}, as it publishes the whole project by itself; a server started
 * without it is what a pull server looks like). In its workspace mode Pyright registers {@code workspaceDiagnostics},
 * streams every file's report as a partial result and then holds the request open for good, streaming each change:
 * <ul>
 *   <li>a file never opened reaches the diagnostics callback (the Problems window's project scope);</li>
 *   <li>the request stays open, and a fix on disk arrives on it as a clean report;</li>
 *   <li>narrowing Problems to the open files cancels it.</li>
 * </ul>
 *
 * <p>Locally: {@code ./mvnw test -Dtest=PyrightWorkspaceDiagnosticsProbeFxTest -Dgroups=probe -Dlsp.probe=true},
 * with {@code pyright-langserver} on the PATH (or {@code -Dlsp.probe.pyright=<path>}).
 */
@Tag("probe")
@Tag("fx")
class PyrightWorkspaceDiagnosticsProbeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private static void waitFor(BooleanSupplier condition, String what) throws Exception {
        Await.until(condition, what, Duration.ofSeconds(90));
    }

    @Test
    void pyrightStreamsTheWholeWorkspaceOnOneHeldRequest() throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        String pyright = System.getProperty("lsp.probe.pyright", "pyright-langserver");
        Path open = root.resolve("a.py");
        Files.writeString(open, "x = 1\n");
        Path closed = root.resolve("b.py");
        Files.writeString(closed, "import nosuchmodule\ny = undefined_name\n");
        Files.writeString(root.resolve("c.py"), "z = 1\n");

        Map<Path, List<LspDiagnostic>> delivered = new ConcurrentHashMap<>();
        LspManager manager = new LspManager((f, d) -> delivered.put(f, d), (type, message) -> {});
        try {
            manager.setSessionStarterForTest(session -> {
                session.configureStart(List.of(pyright, "--stdio"), () -> null); // pull diagnostics left on
                Thread start = new Thread(session::start, "probe-pyright-start");
                start.setDaemon(true);
                start.start();
            });
            manager.configure(true, Map.of("python", pyright + " --stdio"));
            manager.setOpenDocumentDiagnosticsOnly(false); // Problems → Whole project
            Platform.runLater(() -> manager.openDocument(open, root, "python", "x = 1\n"));

            waitFor(() -> delivered.containsKey(closed), "Pyright's report for the file never opened");
            List<LspDiagnostic> problems = delivered.get(closed);
            assertTrue(
                    problems.stream().anyMatch(d -> d.message().contains("nosuchmodule")),
                    "the unresolved import: " + problems);
            assertTrue(
                    problems.stream().anyMatch(d -> d.message().contains("undefined_name")),
                    "the undefined name: " + problems);
            var state = manager.workspaceDiagnosticsStateForTest(open);
            assertNotNull(state, "Pyright was asked for its workspace");
            synchronized (state) {
                assertNotNull(state.inFlight, "Pyright holds the request open");
            }

            Files.writeString(closed, "y = 1\n"); // fixed outside the editor: the folder watcher tells Pyright
            waitFor(() -> delivered.get(closed).isEmpty(), "the clean report streamed on the held request");
            synchronized (state) {
                assertNotNull(state.inFlight, "still the same held request");
                assertEquals(1L, state.generation, "never asked again");
            }

            manager.setOpenDocumentDiagnosticsOnly(true);
            assertNull(manager.workspaceDiagnosticsStateForTest(open), "narrowing the scope cancels it");
        } finally {
            manager.close();
        }
    }
}
