package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.editora.text.LinkedEditRanges;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe against the real lemminx (the native binary Editora installs into {@code ~/.editora/plugins/lsp/xml}):
 * its linked editing ranges pair an XML element's opening and closing names, with its own word pattern.
 *
 * <p>Locally: {@code ./mvnw test -Dtest=LemminxLinkedEditingProbeFxTest -Dgroups=probe -Dlsp.probe=true}, after
 * installing the XML server from Editora's Language Servers settings.
 */
@Tag("probe")
@Tag("fx")
class LemminxLinkedEditingProbeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void anElementsNamesAreLinkedByTheRealServer(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        Path lemminx = Path.of(System.getProperty("user.home"), ".editora", "plugins", "lsp", "xml", "lemminx");
        assumeTrue(Files.isExecutable(lemminx), "needs lemminx installed by Editora: " + lemminx);
        Path root = Files.createDirectories(dir.resolve("data"));
        Path file = root.resolve("items.xml");
        String text = "<root>\n  <item>x</item>\n</root>\n";
        Files.writeString(file, text);
        StringBuffer status = new StringBuffer();
        LspManager manager = new LspManager(
                (f, d) -> {},
                (type, message) ->
                        status.append(type).append(": ").append(message).append('\n'));
        try {
            manager.configure(true, Map.of(LspServerRegistry.serverIdFor("xml"), lemminx.toString()));
            Platform.runLater(() -> manager.openDocument(file, root, "xml", text));
            Await.holdsWithin(() -> manager.supportsLinkedEditing(file), Duration.ofSeconds(60));
            assertTrue(manager.supportsLinkedEditing(file), "lemminx did not get ready:\n" + status);

            CompletableFuture<LinkedEditRanges> answer = new CompletableFuture<>();
            manager.linkedEditingRanges(file, 1, 4, answer::complete);
            LinkedEditRanges item = answer.get(30, TimeUnit.SECONDS);
            assertEquals(
                    List.of(new LinkedEditRanges.Span(1, 3, 1, 7), new LinkedEditRanges.Span(1, 11, 1, 15)),
                    item.ranges(),
                    "<item> and </item>");
            assertTrue(item.wordPattern() != null, "lemminx sends its word pattern");
        } finally {
            manager.close();
        }
    }
}
