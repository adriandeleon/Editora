package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.editora.text.LspTextEdit;
import com.editora.text.TemplateMask;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An HTML Template on the HTML server: it opens as {@code html} under its own name with its template tags blanked out,
 * an edit goes out as a splice of the blanked texts, and it is never formatted (the format would replace the template
 * code with the blanks), while a plain page of the same server still is.
 */
@Tag("fx")
class HtmlTemplateServerFxTest {

    private static final String TEMPLATE =
            "{% block body %}\n<ul class=\"{{ cls }}\">\n  <li>{{ name }}</li>\n</ul>\n" + "{% endblock %}\n";

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();
    private final ServerCapabilities caps = new ServerCapabilities();
    private Path template;
    private Path page;

    @BeforeEach
    void setUp() throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        caps.setTextDocumentSync(TextDocumentSyncKind.Incremental);
        caps.setDocumentFormattingProvider(true);
        caps.setDocumentRangeFormattingProvider(true);
        manager.setSessionStarterForTest(s -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            s.setRawSinkForTest(fake.rawSink());
            s.attachForTest(fake, caps);
        });
        manager.configure(true, Map.of("html", "vscode-html-language-server"));
        Files.writeString(root.resolve("package.json"), "{}\n");
        template = root.resolve("page.html.j2");
        page = root.resolve("plain.html");
        Files.writeString(template, TEMPLATE);
        Files.writeString(page, "<p>plain</p>\n");
        runOnFx(() -> {
            manager.openDocument(template, root, "html-template", TEMPLATE);
            manager.openDocument(page, root, "html", "<p>plain</p>\n");
        });
        Await.until(() -> !fakes.isEmpty() && fakes.get(0).opened.size() == 2, "both documents opened on the server");
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
    }

    private static void runOnFx(Runnable r) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                r.run();
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(10, TimeUnit.SECONDS));
    }

    @Test
    void theTemplateOpensAsHtmlWithItsTagsBlankedOut() {
        var opened = fakes.get(0).opened.get(0).getTextDocument();
        assertEquals(LspManager.uri(template), opened.getUri(), "under its own name");
        assertEquals("html", opened.getLanguageId());
        assertEquals(TemplateMask.mask(TEMPLATE), opened.getText());
        assertTrue(opened.getText().contains("<ul class=\"_________\">"), opened.getText()); // {{ cls }}
        assertFalse(opened.getText().contains("{%"), opened.getText());
    }

    @Test
    void anEditGoesOutAsASpliceOfTheBlankedTexts() throws Exception {
        String edited = TEMPLATE.replace("{{ name }}", "{{ title }}");
        runOnFx(() -> manager.changeDocument(template, edited));
        Await.until(() -> !fakes.get(0).changed.isEmpty(), "the change sent");
        List<TextDocumentContentChangeEvent> changes =
                fakes.get(0).changed.get(0).getContentChanges();
        assertEquals(1, changes.size());
        TextDocumentContentChangeEvent splice = changes.get(0);
        assertEquals(new Range(new Position(2, 16), new Position(2, 16)), splice.getRange(), "a splice, not the text");
        assertEquals("_", splice.getText(), "one more underscore: {{ title }} is a char longer than {{ name }}");
    }

    @Test
    void theTemplateIsNeverFormattedAPlainPageStillIs() throws Exception {
        assertFalse(manager.supportsFormatting(template), "formatting the blanks would lose the template code");
        assertFalse(manager.supportsRangeFormatting(template));
        assertTrue(manager.supportsFormatting(page));

        AtomicReference<List<LspTextEdit>> edits = new AtomicReference<>();
        CountDownLatch answered = new CountDownLatch(1);
        manager.formatDocument(template, 4, true, e -> {
            edits.set(e);
            answered.countDown();
        });
        assertTrue(answered.await(10, TimeUnit.SECONDS));
        assertEquals(List.of(), edits.get());
        assertTrue(fakes.get(0).formattings.isEmpty(), "nothing asked of the server");
    }
}
