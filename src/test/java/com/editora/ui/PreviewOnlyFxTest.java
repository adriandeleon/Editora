package com.editora.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DataFormat;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorBuffer.MarkdownViewMode;
import com.editora.editor.EditorFxBridge;
import com.editora.editor.markdown.PreviewFind;
import com.editora.perf.OffFx;
import com.editora.text.SearchMatcher;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A buffer that shows only its rendered preview: editing commands are refused (the text they would change is
 * not on screen), and the Find bar searches what is rendered. {@code CommandSweepFxTest}'s
 * {@code MARKDOWN_PREVIEW} state runs every command against the same rule; this names a few and checks what
 * the user is told.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PreviewOnlyFxTest {

    private static final String DOC = "# Title\n\nFirst needle here, and a second Needle.\n\n"
            + "Some `needle code` too.\n\n```\nplain needle block\n```\n\nLast line without it.   \n\n\n\nTrailing spaces and blank lines for the lint fixer.\n";

    private FxWindowFixture fx;
    private CommandRegistry registry;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        registry = FxTestSupport.field(fx.controller, "registry");
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    /**
     * A buffer showing {@code content}, its edit settled: the settled edit asks for a render of its own, which landed
     * in the middle of a test and moved or re-searched the preview under it (two CI-flaky tests here).
     */
    private EditorBuffer open(String content) throws Exception {
        EditorBuffer opened = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(content);
            b.setLanguageOverride("markdown");
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, b, true);
            b.getArea().moveTo(0);
            return b;
        });
        OnFx.untilEditsSettled(opened);
        FxTestSupport.drainFx();
        return opened;
    }

    private void run(String id) throws Exception {
        FxTestSupport.runOnFx(() -> registry.run(id));
        FxTestSupport.drainFx();
    }

    @Test
    void editingCommandsAreRefusedWhileOnlyThePreviewShowsAndSaySo() throws Exception {
        EditorBuffer b = open(DOC);
        // An edit made in the editor, so there is something to undo.
        FxTestSupport.runOnFx(() -> b.getArea().insertText(0, "X"));
        String text = FxTestSupport.callOnFx(b::getContent);
        FxTestSupport.runOnFx(() -> {
            Clipboard.getSystemClipboard().setContent(Map.of(DataFormat.PLAIN_TEXT, "PASTED"));
            b.setMarkdownViewMode(MarkdownViewMode.PREVIEW);
        });
        assertTrue(FxTestSupport.callOnFx(b::isPreviewOnly));
        for (String id : List.of(
                "edit.killLine",
                "edit.deleteChar",
                "edit.paste",
                "edit.cut",
                "edit.undo",
                "edit.duplicateLine",
                "edit.toggleComment",
                "markdown.bold",
                "markdown.toc",
                "markdownLint.fix")) {
            run(id);
            assertEquals(text, FxTestSupport.callOnFx(b::getContent), id + " must not edit text nobody can see");
        }
        run("edit.killLine");
        assertEquals(tr("status.previewCannotEdit"), SaveDecisionsFxTest.lastMessage(fx), "and the user is told why");

        // With the editor on screen again the same command edits.
        FxTestSupport.runOnFx(() -> b.setMarkdownViewMode(MarkdownViewMode.SPLIT));
        assertFalse(FxTestSupport.callOnFx(b::isPreviewOnly));
        run("edit.killLine");
        assertNotEquals(text, FxTestSupport.callOnFx(b::getContent));
        FxTestSupport.runOnFx(() -> b.setMarkdownViewMode(MarkdownViewMode.EDITOR));
    }

    /**
     * A re-render keeps a first ↓ from the top of the document. That scroll stays inside the space above the first
     * block (the column's top padding), which the re-render turned into line 0 and so back to the top: the nav test
     * below failed on CI when the render of the buffer's settled edit landed after its ↓.
     */
    @Test
    void aRerenderKeepsAScrollIntoTheSpaceAboveTheFirstBlock() throws Exception {
        StringBuilder md = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            md.append("Paragraph ").append(i).append(".\n\n");
        }
        EditorBuffer b = open(md.toString());
        FxTestSupport.runOnFx(() -> b.setMarkdownViewMode(MarkdownViewMode.PREVIEW));
        ScrollPane[] pane = new ScrollPane[1];
        PulseChecks.untilOnFx(
                () -> {
                    pane[0] = FxTestSupport.field(FxTestSupport.field(b, "previewPanes"), "previewPane");
                    b.getNode().applyCss();
                    b.getNode().layout();
                    return pane[0] != null
                            && pane[0].getContent() != null
                            && pane[0].getContent().getLayoutBounds().getHeight()
                                    > pane[0].getViewportBounds().getHeight() + 500;
                },
                "the preview never rendered taller than its pane");
        FxTestSupport.drainFx();
        run("nav.docStart");
        run("nav.lineDown");
        Object preview = FxTestSupport.field(FxTestSupport.field(b, "previewPanes"), "markdownPreview");
        // In px: the re-render can measure blocks further down, so the same place is another fraction of the whole.
        double y = FxTestSupport.callOnFx(() -> (Double) FxTestSupport.call(preview, "scrollY", new Class<?>[] {}));
        ReadOnlyIntegerProperty shows =
                (ReadOnlyIntegerProperty) FxTestSupport.call(preview, "showsProperty", new Class<?>[] {});
        int before = shows.get();
        FxTestSupport.runOnFx(b::refreshPreview);
        PulseChecks.untilOnFx(() -> shows.get() > before, "the preview never re-rendered");
        FxTestSupport.drainFx();
        assertTrue(y > 0, "line-down scrolled the preview");
        assertEquals(
                y,
                FxTestSupport.callOnFx(() -> (Double) FxTestSupport.call(preview, "scrollY", new Class<?>[] {})),
                0.5,
                "and the re-render kept it there");
    }

    @Test
    void lineAndDocumentNavigationScrollThePreviewNotTheHiddenCaret() throws Exception {
        StringBuilder md = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            md.append("Paragraph ").append(i).append(".\n\n");
        }
        EditorBuffer b = open(md.toString());
        FxTestSupport.runOnFx(() -> b.setMarkdownViewMode(MarkdownViewMode.PREVIEW));
        ScrollPane[] pane = new ScrollPane[1];
        PulseChecks.untilOnFx(
                () -> {
                    pane[0] = FxTestSupport.field(FxTestSupport.field(b, "previewPanes"), "previewPane");
                    b.getNode().applyCss();
                    b.getNode().layout();
                    return pane[0] != null
                            && pane[0].getContent() != null
                            && pane[0].getContent().getLayoutBounds().getHeight()
                                    > pane[0].getViewportBounds().getHeight() + 500;
                },
                "the preview never rendered taller than its pane");
        int caret = FxTestSupport.callOnFx(() -> b.getArea().getCaretPosition());
        // Every move of the preview, and what made it, for a failure to name the cause.
        List<String> moves = Collections.synchronizedList(new ArrayList<>());
        FxTestSupport.runOnFx(() -> pane[0].vvalueProperty()
                .addListener((o, was, now) -> moves.add(was + "->" + now
                        + " by "
                        + Arrays.stream(new Throwable().getStackTrace())
                                .filter(f -> f.getClassName().startsWith("com.editora")
                                        && !f.getClassName().startsWith("com.editora.ui.PreviewOnlyFxTest"))
                                .limit(3)
                                .map(StackTraceElement::toString)
                                .toList())));
        Supplier<String> why = () -> " (content "
                + pane[0].getContent().getLayoutBounds().getHeight() + " in a viewport of "
                + pane[0].getViewportBounds().getHeight() + "; moves: " + moves + ")";
        // To the top the way a reader gets there (a key): that also ends the render's hold on the line it opened at,
        // which a bare setVvalue does not, so a re-anchor after blocks are measured could pull the view back.
        run("nav.docStart");
        run("nav.lineDown");
        double line = FxTestSupport.callOnFx(() -> pane[0].getVvalue());
        assertTrue(line > 0, () -> "line-down scrolls the preview a little" + why.get());
        run("nav.lineUp");
        assertEquals(0.0, FxTestSupport.callOnFx(() -> pane[0].getVvalue()), 1e-6, why);
        run("nav.docEnd");
        assertEquals(
                1.0,
                FxTestSupport.callOnFx(() -> pane[0].getVvalue()),
                1e-6,
                () -> "end of document: end of preview" + why.get());
        run("nav.docStart");
        assertEquals(0.0, FxTestSupport.callOnFx(() -> pane[0].getVvalue()), 1e-6, why);
        assertEquals(caret, FxTestSupport.callOnFx(() -> b.getArea().getCaretPosition()), "the hidden caret stayed");
        FxTestSupport.runOnFx(() -> b.setMarkdownViewMode(MarkdownViewMode.EDITOR));
        run("nav.docEnd");
        assertNotEquals(
                caret,
                FxTestSupport.callOnFx(() -> b.getArea().getCaretPosition()),
                "in the editor it moves the caret");
    }

    /** A find bar on a buffer in Preview, in a shown stage so the preview is laid out. */
    @Test
    void findSearchesTheRenderedPreviewAndReplaceIsRefusedThere() throws Exception {
        List<String> statuses = new ArrayList<>();
        EditorBuffer[] ref = new EditorBuffer[1];
        FindReplaceBar[] barRef = new FindReplaceBar[1];
        Stage[] stage = new Stage[1];
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setLanguageOverride("markdown");
            b.setContent(DOC);
            FindReplaceBar bar = new FindReplaceBar(() -> b, statuses::add);
            bar.searchOn(Runnable::run, Runnable::run, SearchMatcher.DEFAULT_PAGE); // in place
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new VBox(bar, b.getNode()), 700, 500));
            stage[0].show();
            ref[0] = b;
            barRef[0] = bar;
        });
        // The content's edit settles first: the render it asks for re-searched the preview after the wait below.
        OnFx.untilEditsSettled(ref[0]);
        FxTestSupport.runOnFx(() -> ref[0].setMarkdownViewMode(MarkdownViewMode.PREVIEW));
        EditorBuffer b = ref[0];
        FindReplaceBar bar = barRef[0];
        // (the render lands from the preview pool)
        PulseChecks.untilOnFx(() -> b.previewFind() != null, "the preview never rendered");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            bar.show(false);
            FxTestSupport.<TextField>field(bar, "findField").setText("needle");
            FxTestSupport.invoke(bar, "recompute");
        });
        // The preview's text is searched off the FX thread, and the marks sit on the blocks as they are built: wait
        // for both. (Not by searching again while waiting: each search drops the answer of the one still out, so
        // on a loaded machine none ever landed.)
        PulseChecks.untilOnFx(
                () -> b.previewFind().count() == 4
                        && b.getNode().lookupAll(".md-find-match").size() >= 4,
                "the search of the preview never landed");
        FxTestSupport.runOnFx(() -> {
            PreviewFind find = b.previewFind();
            // "needle" + "Needle" in the paragraph, the inline code and the plain code block (one each).
            assertEquals(4, find.count(), "found in what is rendered, case-insensitively");
            assertEquals(0, find.current());
            assertEquals(
                    tr("find.count", 1, 4),
                    FxTestSupport.<Label>field(bar, "countLabel").getText());
            assertEquals(4, b.getNode().lookupAll(".md-find-match").size(), "every match is marked");
            assertEquals(1, b.getNode().lookupAll(".md-find-current").size());
            assertEquals(0, b.getArea().getSelection().getLength(), "the hidden editor is not searched");

            bar.findNext();
            assertEquals(1, find.current());
            assertEquals(
                    tr("find.count", 2, 4),
                    FxTestSupport.<Label>field(bar, "countLabel").getText());
            bar.findPrevious();
            bar.findPrevious();
            assertEquals(3, find.current(), "stepping wraps around");

            // The preview's text is searched off the FX thread (PERF-01): from here run in place, so each lands at
            // once.
            OffFx.runnerForTest((name, task) -> task.run());
            FxTestSupport.<CheckBox>field(bar, "caseSensitive").setSelected(true);
            FxTestSupport.invoke(bar, "recompute");
            assertEquals(3, find.count(), "the options are the Find bar's: \"Needle\" no longer matches");

            String before = b.getContent();
            FxTestSupport.<TextField>field(bar, "replaceField").setText("pin");
            bar.replaceCurrentMatch();
            bar.replaceAllMatches();
            assertEquals(before, b.getContent(), "replace needs the text on screen");
            assertEquals(tr("status.previewCannotEdit"), statuses.get(statuses.size() - 1));

            FxTestSupport.<TextField>field(bar, "findField").setText("no such text");
            FxTestSupport.invoke(bar, "recompute");
            assertEquals(0, find.count());
            assertEquals("", FxTestSupport.<Label>field(bar, "countLabel").getText());
            assertEquals(tr("find.notFound", "no such text"), statuses.get(statuses.size() - 1));

            FxTestSupport.<TextField>field(bar, "findField").setText("needle");
            FxTestSupport.invoke(bar, "recompute");
            bar.hideBar();
            assertTrue(b.getNode().lookupAll(".md-find-match").isEmpty(), "closing the bar removes the marks");
            assertTrue(
                    EditorFxBridge.previewText(b).contains("First needle here, and a second Needle."),
                    "and the text is whole again");
            OffFx.runnerForTest(null);
            stage[0].close();
            b.dispose();
        });
    }
}
