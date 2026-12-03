package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe against the real Pyright: Go to Symbol's {@code workspace/symbol} streamed. Pyright is the server
 * that answers a request carrying a {@code partialResultToken} with every match in {@code $/progress} batches and
 * an empty reply (checked by hand on 1.1.x, 2026-11-30) — without the streaming plumbing the picker would show
 * nothing at all.
 *
 * <p>Locally: {@code ./mvnw test -Dtest=PyrightWorkspaceSymbolProbeFxTest -Dgroups=node -Dpyright.probe=true},
 * with {@code pyright-langserver} on the PATH. Not run by the CI {@code node-probes} job, which installs no
 * Pyright.
 */
@Tag("node")
@Tag("fx")
class PyrightWorkspaceSymbolProbeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void pyrightStreamsGoToSymbolAndEveryMatchArrives(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("pyright.probe"), "opt-in: -Dpyright.probe=true");
        Path root = Files.createDirectories(dir.resolve("app"));
        Files.writeString(root.resolve("pyproject.toml"), "[project]\nname = \"probe\"\nversion = \"0.1\"\n");
        Path file = root.resolve("shelf.py");
        String text = "class Item:\n    pass\n\n\ndef checkout(items: list[Item]) -> int:\n    return len(items)\n";
        Files.writeString(file, text);
        Files.writeString(root.resolve("pricing.py"), "from shelf import Item\n\n\nclass ItemPrice:\n    pass\n");

        LspManager manager = new LspManager((f, d) -> {}, (type, message) -> {});
        try {
            manager.configure(true, Map.of());
            Platform.runLater(() -> manager.openDocument(file, root, "python", text));
            assumeTrue(
                    Await.holdsWithin(() -> manager.supportsWorkspaceSymbols(file), Duration.ofSeconds(60)),
                    "pyright-langserver did not start");

            List<List<LspManager.WorkspaceSymbolMatch>> partials = new CopyOnWriteArrayList<>();
            var latest = new AtomicReference<List<LspManager.WorkspaceSymbolMatch>>(List.of());
            // Ask again until Pyright has read both files (it answers from what it has indexed so far).
            Await.until(
                    () -> {
                        partials.clear();
                        var answer = new CompletableFuture<List<LspManager.WorkspaceSymbolMatch>>();
                        Platform.runLater(
                                () -> manager.streamWorkspaceSymbols(file, "Item", partials::add, answer::complete));
                        try {
                            latest.set(answer.get(30, TimeUnit.SECONDS));
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        return named(latest.get(), "ItemPrice");
                    },
                    "Pyright indexed both files (ItemPrice)",
                    Duration.ofSeconds(60));
            List<LspManager.WorkspaceSymbolMatch> got = latest.get();

            assertTrue(
                    got.stream().anyMatch(m -> m.name().equals("Item") && m.line() == 0 && file.equals(m.file())),
                    "class Item at line 0 of shelf.py: " + got);
            assertTrue(named(got, "ItemPrice"), "and the other file's: " + got);
            assertFalse(partials.isEmpty(), "Pyright streams its matches as partial results");
            assertTrue(got.stream().noneMatch(LspManager.WorkspaceSymbolMatch::needsResolve), "Pyright sends ranges");
        } finally {
            manager.close();
        }
    }

    private static boolean named(List<LspManager.WorkspaceSymbolMatch> matches, String name) {
        return matches.stream().anyMatch(m -> m.name().equals(name));
    }
}
