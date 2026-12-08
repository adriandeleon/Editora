package com.editora.editor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.shape.SVGPath;

import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import com.editora.text.SemanticToken;
import org.fxmisc.richtext.Inlay;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a buffer draws of plugins' decorations (plugin API level 2): washes on their overlay, notes among the inlays,
 * marks in their gutter column, clicks told back, text colours on the highlighter's plugin lane, and problems drawn
 * where no language server runs.
 */
@Tag("fx")
class PluginMarkupFxTest {

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    private static EditorBuffer buffer(String language, String text) {
        EditorBuffer b = new EditorBuffer();
        b.setLanguageOverride(language);
        b.getArea().replaceText(text);
        b.getArea().moveTo(0);
        return b;
    }

    private static PluginMarkup markup(
            List<PluginMarkup.Wash> washes,
            Map<Integer, List<PluginMarkup.Note>> notes,
            Map<Integer, PluginMarkup.Mark> marks,
            List<LspDiagnostic> problems) {
        return new PluginMarkup(washes, notes, marks, problems);
    }

    @Test
    void nothingIsBuiltUntilAPluginDrawsSomething() throws Exception {
        EditorFx.onFx(() -> {
            EditorBuffer b = buffer("plaintext", "one\ntwo\n");
            assertNull(b.pluginMarkup.overlayForTest(), "no overlay");
            assertFalse(b.pluginMarkup.marksShown(), "no gutter column");
            assertFalse(b.diagnosticsShown());
            b.setPluginMarkup(PluginMarkup.NONE);
            assertNull(b.pluginMarkup.overlayForTest(), "nothing drawn: still nothing built");
            b.dispose();
        });
    }

    @Test
    void washesGoOnTheirOverlayAndFollowTheText() throws Exception {
        EditorFx.onFx(() -> {
            EditorBuffer b = buffer("plaintext", "one\ntwo\nthree\n");
            PluginMarkup.Wash wash = new PluginMarkup.Wash(2, 0, 2, 5, "warning");
            b.setPluginMarkup(markup(List.of(wash), Map.of(), Map.of(), List.of()));
            PluginHighlightOverlay overlay = b.pluginMarkup.overlayForTest();
            assertNotNull(overlay);
            assertEquals(List.of(wash), overlay.washes());
            assertTrue(overlay.isVisible());
            assertFalse(overlay.fill("warning").equals(overlay.fill("muted")), "a tint is the theme's colour");

            b.getArea().insertText(0, "zero\n"); // a line above: the wash moves down with "three"
            assertEquals(List.of(new PluginMarkup.Wash(3, 0, 3, 5, "warning")), overlay.washes());
            b.getArea().insertText(b.getArea().getAbsolutePosition(3, 1), "x"); // typed inside it: hidden
            assertTrue(overlay.washes().isEmpty());
            assertFalse(overlay.isVisible());
            b.dispose();
        });
    }

    @Test
    void notesAreDrawnAmongTheInlaysAndAtTheLinesEnd() throws Exception {
        EditorFx.onFx(() -> {
            EditorBuffer b = buffer("plaintext", "alpha beta\n");
            PluginMarkup.Note atColumn = new PluginMarkup.Note(0, 6, "→", "accent", "tip", "dec", "k");
            PluginMarkup.Note atEnd = new PluginMarkup.Note(0, -1, "12 ms", "muted", null, "dec", null);
            b.setPluginMarkup(markup(List.of(), Map.of(0, List.of(atEnd, atColumn)), Map.of(), List.of()));
            List<Inlay> inlays = b.inlayDecor.inlaysOn(0);
            assertNotNull(inlays);
            assertEquals(2, inlays.size());
            assertEquals(new Inlay(6, "→", "plugin-note-accent"), inlays.get(0));
            assertEquals(new Inlay(10, "12 ms", "plugin-note-muted"), inlays.get(1), "after the line's last character");
            assertNull(b.inlayDecor.inlaysOn(1));
            assertEquals(atColumn, b.pluginMarkup.noteLabelled(0, "→"));

            List<String> clicks = new ArrayList<>();
            b.setPluginClickHandler((owner, key, line) -> clicks.add(owner + "/" + key + "@" + line));
            b.pluginMarkup.clickNote(atColumn, 0);
            b.pluginMarkup.clickNote(atEnd, 0); // no key: not clickable
            assertEquals(List.of("dec/k@0"), clicks);
            b.dispose();
        });
    }

    @Test
    void marksGetAGutterColumnAndTellTheirClicks() throws Exception {
        EditorFx.onFx(() -> {
            EditorBuffer b = buffer("plaintext", "one\ntwo\nthree\n");
            List<String> clicks = new ArrayList<>();
            b.setPluginClickHandler((owner, key, line) -> clicks.add(owner + "/" + key + "@" + line));
            b.setPluginMarkup(markup(
                    List.of(),
                    Map.of(),
                    Map.of(
                            1, new PluginMarkup.Mark(1, "flag", "error", "old TODO", "dec", "todo"),
                            2, new PluginMarkup.Mark(2, "star", "accent", null, "dec", null)),
                    List.of()));
            assertTrue(b.pluginMarkup.marksShown());

            Node row = b.folds.gutterFactory(true).apply(1);
            SVGPath mark = (SVGPath) row.lookup(".plugin-gutter-mark");
            assertNotNull(mark, "the mark is drawn on its line");
            assertTrue(mark.getStyleClass().contains("plugin-tint-error"));
            Node slot = mark.getParent();
            slot.fireEvent(click(slot));
            assertEquals(List.of("dec/todo@1"), clicks);

            Node plain = b.folds.gutterFactory(true).apply(2);
            Node star = plain.lookup(".plugin-gutter-mark");
            assertNotNull(star);
            star.getParent().fireEvent(click(star.getParent()));
            assertEquals(1, clicks.size(), "a mark without a key is not clickable");
            Node none = b.folds.gutterFactory(true).apply(0);
            assertNotNull(none.lookup(".plugin-mark-slot"), "the column is reserved on every row");
            assertNull(none.lookup(".plugin-gutter-mark"));

            b.getArea().insertText(0, "zero\n");
            assertEquals(2, b.pluginMarkup().marks().get(2).line(), "the mark moved down with its line");
            b.setPluginMarkup(PluginMarkup.NONE);
            assertFalse(b.pluginMarkup.marksShown(), "the column goes with the last mark");
            b.dispose();
        });
    }

    @Test
    void editorasOwnMarksShareTheColumnUnderThePlugins() throws Exception {
        EditorFx.onFx(() -> {
            EditorBuffer b = buffer("java", "one\ntwo\nthree\n");
            List<String> own = new ArrayList<>();
            List<String> plugin = new ArrayList<>();
            b.setPluginClickHandler((owner, key, line) -> plugin.add(key + "@" + line));
            b.setFrameworkMarks(
                    Map.of(
                            1, new PluginMarkup.Mark(1, "bean", "success", "a bean", "spring-boot", "b"),
                            2, new PluginMarkup.Mark(2, "globe", "info", "GET /", "spring-boot", "m")),
                    (owner, key, line) -> own.add(owner + "/" + key + "@" + line));
            assertTrue(b.pluginMarkup.marksShown(), "the column, with no plugin mark");
            SVGPath leaf = (SVGPath) b.folds.gutterFactory(true).apply(1).lookup(".plugin-gutter-mark");
            assertNotNull(leaf);
            assertTrue(leaf.getStyleClass().contains("plugin-tint-success"));
            leaf.getParent().fireEvent(click(leaf.getParent()));
            assertEquals(List.of("spring-boot/b@1"), own);

            // a plugin's mark on the same line is drawn (and clicked) instead; Editora's stays under it
            b.setPluginMarkup(markup(
                    List.of(),
                    Map.of(),
                    Map.of(2, new PluginMarkup.Mark(2, "flag", "error", null, "dec", "p")),
                    List.of()));
            Node flag = b.folds.gutterFactory(true).apply(2).lookup(".plugin-gutter-mark");
            assertTrue(flag.getStyleClass().contains("plugin-tint-error"));
            flag.getParent().fireEvent(click(flag.getParent()));
            assertEquals(List.of("p@2"), plugin);
            assertEquals(1, own.size());
            b.setPluginMarkup(PluginMarkup.NONE);
            assertTrue(b.pluginMarkup.marksShown(), "plugins' marks gone: Editora's keep the column");

            b.getArea().insertText(0, "zero\n");
            assertEquals(java.util.Set.of(2, 3), b.frameworkMarks().keySet(), "they follow the text");
            b.setFrameworkMarks(Map.of(), null);
            assertFalse(b.pluginMarkup.marksShown(), "the column goes with the last mark");
            b.dispose();
        });
    }

    private static MouseEvent click(Node target) {
        return new MouseEvent(
                MouseEvent.MOUSE_CLICKED,
                0,
                0,
                0,
                0,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                true,
                false,
                true,
                null);
    }

    @Test
    void problemsAreDrawnWhereNoServerRuns() throws Exception {
        EditorFx.onFx(() -> {
            EditorBuffer b = buffer("plaintext", "one\ntwo\n");
            LspDiagnostic p = new LspDiagnostic(1, 0, 1, 3, LspDiagnostic.Severity.WARNING, "hm", null, "Plugin X");
            b.setPluginMarkup(markup(List.of(), Map.of(), Map.of(), List.of(p)));
            assertTrue(b.diagnosticsShown(), "no server, but a plugin's problem");
            b.setLspDiagnostics(List.of(p));
            assertNotNull(b.lspOverlay);
            assertTrue(b.lspOverlay.isVisible(), "the squiggle overlay is on");
            assertEquals(List.of(p), b.lspOverlay.diagnostics());
            assertEquals(List.of(p), b.lspOverlay.at(1, 1), "and the hover finds it");
            b.dispose();
        });
    }

    @Test
    void textColoursLieOverTheGrammarsAndUnderTheServers() throws Exception {
        EditorBuffer b = EditorFx.callFx(() -> buffer("java", "int alpha = 1;\n"));
        try {
            EditorFx.onFx(() ->
                    b.setPluginTokens(List.of(new SemanticToken(0, 4, 5, "keyword plugin-bold")), b.docVersion() - 1));
            EditorFx.onFx(() -> assertTrue(b.highlighter.pluginTokensForTest().isEmpty(), "an older text's: dropped"));

            EditorFx.onFx(() ->
                    b.setPluginTokens(List.of(new SemanticToken(0, 4, 5, "keyword plugin-bold")), b.docVersion()));
            Await.until(EditorFx.checkOnFx(() -> styleAt(b, 5).contains("plugin-bold")), "the plugin's colour");
            EditorFx.onFx(() -> assertTrue(styleAt(b, 5).contains("keyword")));

            EditorFx.onFx(() -> {
                b.setSemanticActive(true);
                b.setSemanticTokens(List.of(new SemanticToken(0, 4, 5, "sem-variable")));
            });
            Await.until(EditorFx.checkOnFx(() -> styleAt(b, 5).contains("sem-variable")), "the server's colour wins");
            EditorFx.onFx(() -> assertFalse(styleAt(b, 5).contains("plugin-bold")));
        } finally {
            EditorFx.onFx(b::dispose);
        }
    }

    private static Collection<String> styleAt(EditorBuffer b, int offset) {
        return b.getArea().getStyleOfChar(offset);
    }
}
