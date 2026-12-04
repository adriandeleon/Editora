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
import com.editora.text.ColorChoice;
import com.editora.text.ColorSwatch;
import com.editora.text.LspTextEdit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in probe against the real vscode-css-language-server: its colour provider reports {@code #ff0000} with the
 * literal's whole range, and {@code textDocument/colorPresentation} for another colour answers several forms
 * ({@code rgb()}, hex, {@code hsl()} …), each an edit over exactly that range.
 *
 * <p>Locally: {@code ./mvnw test -Dtest=CssColorPresentationNodeProbeFxTest -Dgroups=node -Dnode.probe=true}, with
 * {@code vscode-css-language-server} (vscode-langservers-extracted) on the PATH.
 */
@Tag("node")
@Tag("fx")
class CssColorPresentationNodeProbeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void theRealServerOffersSeveralFormsForThePickedColour(@TempDir Path dir) throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(Boolean.getBoolean("node.probe"), "opt-in: -Dnode.probe=true");
        Path root = Files.createDirectories(dir.resolve("site"));
        Files.writeString(root.resolve("package.json"), "{\"name\":\"probe\",\"version\":\"1.0.0\"}\n");
        Path file = root.resolve("a.css");
        String text = "body {\n  color: #ff0000;\n}\n";
        Files.writeString(file, text);

        StringBuffer status = new StringBuffer();
        LspManager manager = new LspManager(
                (f, d) -> {},
                (type, message) ->
                        status.append(type).append(": ").append(message).append('\n'));
        try {
            manager.configure(true, Map.of());
            Platform.runLater(() -> manager.openDocument(file, root, "css", text));
            assertTrue(
                    Await.holdsWithin(() -> manager.supportsDocumentColor(file), Duration.ofSeconds(60)),
                    () -> "the CSS server did not get ready:\n" + status);

            // Ready to answer colours is not the same as having parsed this file: an ask that comes first is answered
            // with none. Ask again until the swatch is there.
            List<List<ColorSwatch>> asked = new java.util.ArrayList<>();
            boolean found = Await.holdsWithin(
                    () -> {
                        CompletableFuture<List<ColorSwatch>> colors = new CompletableFuture<>();
                        manager.documentColors(file, colors::complete);
                        try {
                            asked.add(colors.get(30, TimeUnit.SECONDS));
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        return !asked.getLast().isEmpty();
                    },
                    Duration.ofSeconds(30));
            assertTrue(found, "the CSS server never found the colour: " + asked);
            List<ColorSwatch> swatches = asked.getLast();
            assertEquals(1, swatches.size(), swatches.toString());
            ColorSwatch red = swatches.getFirst();
            assertEquals("1:9-1:16", red.line() + ":" + red.column() + "-" + red.endLine() + ":" + red.endColumn());

            CompletableFuture<List<ColorChoice>> forms = new CompletableFuture<>();
            manager.colorPresentations(file, red.withColor(0, 0, 1, 0.5), forms::complete);
            List<ColorChoice> choices = forms.get(30, TimeUnit.SECONDS);
            System.out.println("vscode-css-language-server colorPresentation: " + choices);
            assertTrue(choices.size() >= 3, "several forms: " + choices);
            List<String> labels = choices.stream().map(ColorChoice::label).toList();
            assertTrue(labels.stream().anyMatch(l -> l.startsWith("rgb")), labels.toString());
            assertTrue(labels.stream().anyMatch(l -> l.startsWith("#0000ff")), labels.toString());
            assertTrue(labels.stream().anyMatch(l -> l.startsWith("hsl")), labels.toString());
            for (ColorChoice c : choices) {
                LspTextEdit main = c.edits().getFirst();
                assertEquals(
                        List.of(1, 9, 1, 16),
                        List.of(main.startLine(), main.startCol(), main.endLine(), main.endCol()),
                        "each form replaces the whole literal: " + c);
                assertEquals(c.label(), main.newText());
            }
            // Written into a buffer as the picker writes it: all-or-nothing, one undo step.
            ColorChoice hsl = choices.stream()
                    .filter(c -> c.label().startsWith("hsl"))
                    .findFirst()
                    .orElseThrow();
            CompletableFuture<List<String>> written = new CompletableFuture<>();
            Platform.runLater(() -> {
                var buffer = new com.editora.editor.EditorBuffer();
                buffer.setContent(text);
                boolean applied = buffer.applyLspEditsAtomically(hsl.edits());
                String after = buffer.text();
                buffer.getArea().undo();
                written.complete(List.of(String.valueOf(applied), after, buffer.text()));
            });
            assertEquals(
                    List.of("true", "body {\n  color: " + hsl.label() + ";\n}\n", text),
                    written.get(30, TimeUnit.SECONDS),
                    "written, then taken back by one undo");
        } finally {
            manager.close();
        }
    }
}
