package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.editora.text.LinkedEditRanges;
import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.CompletionItem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of a Jinja template on the real vscode-html-language-server, its template tags blanked out: the tag
 * pair of an element with template code in it links up at the template's own columns, an attribute is completed
 * inside a {@code {% for %}}, the outline has the page's elements, a value in a {@code <script>} is no syntax error,
 * and the template is not offered to the server's formatter.
 *
 * <p>Locally: {@code ./mvnw test -Dtest=HtmlTemplateNodeProbeFxTest -Dgroups=node -Dnode.probe=true}, with
 * {@code vscode-html-language-server} (vscode-langservers-extracted) on the PATH.
 */
@Tag("node")
@Tag("fx")
class HtmlTemplateNodeProbeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void aJinjaTemplateOnTheRealServer(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("node.probe"), "opt-in: -Dnode.probe=true");
        Path root = Files.createDirectories(dir.resolve("site"));
        Files.writeString(root.resolve("package.json"), "{\"name\":\"probe\",\"version\":\"1.0.0\"}\n");
        Path file = root.resolve("list.html.j2");
        String text = """
                {% extends "base.html" %}
                {% block content %}
                <ul class="{{ cls }}">
                  {% for item in items %}<li ><a href="{{ item.url }}">{{ item.name }}</a></li>{% endfor %}
                </ul>
                <script>var count = {{ items|length }}; console.log(count);</script>
                {% endblock %}
                """;
        Files.writeString(file, text);

        CompletableFuture<List<LspDiagnostic>> diagnostics = new CompletableFuture<>();
        StringBuffer status = new StringBuffer();
        LspManager manager = new LspManager(
                (f, d) -> {
                    if (f.equals(file) && d != null) {
                        diagnostics.complete(d);
                    }
                },
                (type, message) ->
                        status.append(type).append(": ").append(message).append('\n'));
        try {
            manager.configure(true, Map.of());
            Platform.runLater(() -> manager.openDocument(file, root, "html-template", text));
            assertTrue(
                    Await.holdsWithin(() -> manager.supportsLinkedEditing(file), Duration.ofSeconds(60)),
                    () -> "the HTML server did not get ready:\n" + status);

            // First: the document is open and analysed by the time its diagnostics come.
            manager.pullDiagnostics(file);
            List<LspDiagnostic> got = diagnostics.get(30, TimeUnit.SECONDS);
            assertTrue(got.isEmpty(), "var count = ________; parses: " + got);

            assertFalse(manager.supportsFormatting(file), "a template is never formatted by the server");

            // <a …> on line 3 pairs with its </a>, at the template's own columns past {% for %} and {{ }}.
            String line3 = text.lines().toList().get(3);
            int open = line3.indexOf("<a ") + 1;
            int close = line3.indexOf("</a>") + 2;
            // The server answers nothing until it has parsed the document: ask again until it pairs them.
            List<LinkedEditRanges.Span> expected = List.of(
                    new LinkedEditRanges.Span(3, open, 3, open + 1), new LinkedEditRanges.Span(3, close, 3, close + 1));
            List<List<LinkedEditRanges.Span>> last = new ArrayList<>();
            boolean paired = Await.holdsWithin(
                    () -> {
                        CompletableFuture<LinkedEditRanges> pair = new CompletableFuture<>();
                        manager.linkedEditingRanges(file, 3, open, pair::complete);
                        try {
                            last.add(pair.get(30, TimeUnit.SECONDS).ranges());
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        return expected.equals(last.getLast());
                    },
                    Duration.ofSeconds(30));
            assertTrue(paired, "<a> and </a>: " + last);

            // An attribute of <li > inside the {% for %}.
            CompletableFuture<List<CompletionItem>> items = new CompletableFuture<>();
            manager.completion(file, 3, line3.indexOf("<li ") + 4, items::complete);
            List<String> labels = new ArrayList<>();
            items.get(30, TimeUnit.SECONDS).forEach(i -> labels.add(i.getLabel()));
            assertTrue(labels.contains("class"), "attributes of <li>: " + labels);

            CompletableFuture<List<SymbolNode>> symbols = new CompletableFuture<>();
            manager.documentSymbols(file, symbols::complete);
            List<String> names = new ArrayList<>();
            collect(symbols.get(30, TimeUnit.SECONDS), names);
            assertTrue(
                    names.contains("ul.") || names.stream().anyMatch(n -> n.startsWith("ul")), "the outline: " + names);
            assertTrue(names.stream().anyMatch(n -> n.startsWith("script")), "the outline: " + names);

        } finally {
            manager.close();
        }
    }

    private static void collect(List<SymbolNode> nodes, List<String> out) {
        for (SymbolNode n : nodes) {
            out.add(n.name());
            collect(n.children(), out);
        }
    }
}
