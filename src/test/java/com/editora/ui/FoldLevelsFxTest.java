package com.editora.ui;

import java.time.Duration;

import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives the fold-level / recursive-fold / fold-navigation commands (#633) through the real
 * {@link CommandRegistry} against a Java buffer with a three-deep brace nest, asserting the collapsed
 * state and caret placement the pure {@code FoldTree} math feeds.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FoldLevelsFxTest {

    // outer {0..6}  ⊃  method {1..5}  ⊃  if {2..4}
    private static final String SRC = "class A {\n" + "    void m() {\n" + "        if (x) {\n" + "            y();\n"
            + "        }\n" + "    }\n" + "}\n";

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

    private void run(String id) throws Exception {
        FxTestSupport.runOnFx(() -> registry.run(id));
    }

    private EditorBuffer addJavaBuffer() throws Exception {
        EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(SRC);
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, b, true);
            b.getFoldManager().setLanguage("java");
            b.getFoldManager().recompute();
            return b;
        });
        // The scan runs off the FX thread (PERF-01) and lands later: wait for it, not for the FX queue to drain.
        OnFx.until(() -> buffer.getFoldManager().scansSettledForTest(), "the fold scan of the Java buffer");
        return buffer;
    }

    private boolean collapsed(EditorBuffer b, int startLine) throws Exception {
        return FxTestSupport.callOnFx(() -> b.getFoldManager().isCollapsed(startLine));
    }

    private void caretTo(EditorBuffer b, int line) throws Exception {
        CodeArea area = FxTestSupport.field(b, "area");
        FxTestSupport.runOnFx(() -> area.moveTo(line, 0));
    }

    @Test
    void foldLevelCollapsesExactlyThatNestingLevel() throws Exception {
        EditorBuffer b = addJavaBuffer();
        assertEquals(
                3, FxTestSupport.callOnFx(() -> b.getFoldManager().regions().size()), "three nested regions");

        run("view.foldLevel2");
        assertFalse(collapsed(b, 0), "outer (level 1) stays open");
        assertTrue(collapsed(b, 1), "method (level 2) is folded");

        run("view.foldLevel1");
        assertTrue(collapsed(b, 0), "outer (level 1) is folded");

        run("view.unfoldAll");
        assertFalse(collapsed(b, 0));
        closeActiveTab(b);
    }

    @Test
    void foldAllKeepsAJavaFilesTypeBodyOpen() throws Exception {
        EditorBuffer b = addJavaBuffer();

        run("view.foldAll");
        assertFalse(collapsed(b, 0), "the class spanning the file stays open (Java review A19)");
        assertTrue(collapsed(b, 1), "its method is folded");

        run("view.unfoldAll");
        closeActiveTab(b);
    }

    /** Fold All and Unfold All leave the caret on its line, or on the fold that hides it. */
    @Test
    void foldAllAndUnfoldAllKeepTheCaret() throws Exception {
        EditorBuffer b = addJavaBuffer();
        CodeArea area = FxTestSupport.field(b, "area");
        FxTestSupport.runOnFx(() -> area.moveTo(0, 5));
        run("view.foldAll");
        assertEquals(5, FxTestSupport.callOnFx(area::getCaretPosition).intValue(), "visible: it stays");
        run("view.unfoldAll");
        assertEquals(5, FxTestSupport.callOnFx(area::getCaretPosition).intValue());

        FxTestSupport.runOnFx(() -> area.moveTo(3, 12)); // in y();
        run("view.foldAll");
        assertEquals(1, FxTestSupport.callOnFx(area::getCurrentParagraph).intValue(), "on the fold that hides it");
        assertEquals(
                "    void m() {".length(),
                FxTestSupport.callOnFx(area::getCaretColumn).intValue());
        run("view.unfoldAll");
        assertEquals(1, FxTestSupport.callOnFx(area::getCurrentParagraph).intValue(), "not the last fold's header");
        closeActiveTab(b);
    }

    /** A Collapse All then Expand All round trip leaves the caret's line on screen. */
    @Test
    void aFoldRoundTripKeepsTheCaretLineOnScreen() throws Exception {
        StringBuilder src = new StringBuilder("class Big {\n");
        for (int m = 0; m < 30; m++) {
            src.append("    void m")
                    .append(m)
                    .append("() {\n        int x = ")
                    .append(m)
                    .append(";\n    }\n");
        }
        src.append("}\n");
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer buf = new EditorBuffer();
            buf.setContent(src.toString());
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, buf, true);
            buf.getFoldManager().setLanguage("java");
            buf.getFoldManager().recompute();
            return buf;
        });
        CodeArea area = FxTestSupport.field(b, "area");
        FxTestSupport.runOnFx(() -> {
            area.moveTo(70, 8);
            area.requestFollowCaret();
        });
        FxTestSupport.drainFx();
        run("view.foldAll");
        FxTestSupport.drainFx();
        run("view.unfoldAll");
        // the re-anchor and the follow land on layout pulses, the follow one after the other: draining the queue
        // alone does not wait for those, and a slow macOS runner had not had them yet
        int caretLine = FxTestSupport.callOnFx(area::getCurrentParagraph);
        FxTestSupport.awaitFxCondition(
                () -> area.allParToVisibleParIndex(caretLine).isPresent(),
                "the caret's line " + caretLine + " to be on screen",
                Duration.ofSeconds(5));
        closeActiveTab(b);
    }

    @Test
    void recursiveFoldAndUnfoldCoverTheWholeNest() throws Exception {
        EditorBuffer b = addJavaBuffer();
        caretTo(b, 0); // inside the outer region

        run("view.foldRecursively");
        assertTrue(collapsed(b, 0), "outer folded");
        assertTrue(collapsed(b, 1), "method folded");
        assertTrue(collapsed(b, 2), "if folded");

        run("view.unfoldRecursively");
        assertFalse(collapsed(b, 0));
        assertFalse(collapsed(b, 1));
        assertFalse(collapsed(b, 2));
        closeActiveTab(b);
    }

    @Test
    void foldNavigationWalksHeaders() throws Exception {
        EditorBuffer b = addJavaBuffer();
        CodeArea area = FxTestSupport.field(b, "area");

        caretTo(b, 0);
        run("view.gotoNextFold");
        assertEquals(1, FxTestSupport.callOnFx(area::getCurrentParagraph), "next fold is the method header");
        run("view.gotoNextFold");
        assertEquals(2, FxTestSupport.callOnFx(area::getCurrentParagraph), "next fold is the if header");

        caretTo(b, 4); // deep in the if body
        run("view.gotoPreviousFold");
        assertEquals(2, FxTestSupport.callOnFx(area::getCurrentParagraph), "previous fold is the if header");

        caretTo(b, 3); // body of the if
        run("view.gotoParentFold");
        assertEquals(2, FxTestSupport.callOnFx(area::getCurrentParagraph), "parent fold is the if header");
        run("view.gotoParentFold");
        assertEquals(1, FxTestSupport.callOnFx(area::getCurrentParagraph), "then the enclosing method header");

        closeActiveTab(b);
    }

    /**
     * Narrow to Fold Region takes the innermost region around the caret, from the fold scan; narrowed, the regions
     * are those of the whole document, so it narrows to the same block again. Before this test the command was
     * only reached by the command sweep, which ran it before or after the scan landed, as timing had it.
     */
    @Test
    void narrowToFoldRegionTakesTheInnermostRegionAroundTheCaret() throws Exception {
        EditorBuffer b = addJavaBuffer();
        caretTo(b, 3); // in y(): inside the class, the method and the if
        String ifBlock = "        if (x) {\n            y();\n        }";

        run("edit.narrowToFoldRegion");
        assertTrue(FxTestSupport.callOnFx(b::isNarrowed));
        assertEquals(ifBlock, FxTestSupport.callOnFx(() -> b.getArea().getText()), "the if, the innermost");
        assertEquals(2, FxTestSupport.callOnFx(b::narrowFirstLine).intValue());

        caretTo(b, 1); // "y();", document line 3 again
        run("edit.narrowToFoldRegion");
        assertEquals(
                ifBlock,
                FxTestSupport.callOnFx(() -> b.getArea().getText()),
                "narrowed, the whole document's regions are asked: the same block");

        run("edit.widen");
        assertFalse(FxTestSupport.callOnFx(b::isNarrowed));
        assertEquals(SRC, FxTestSupport.callOnFx(() -> b.getArea().getText()));
        closeActiveTab(b);
    }

    private void closeActiveTab(EditorBuffer b) throws Exception {
        FxTestSupport.runOnFx(() -> {
            b.markClean();
            TabPane tabPane = FxTestSupport.field(fx.controller, "tabPane");
            Tab sel = tabPane.getSelectionModel().getSelectedItem();
            if (sel != null) {
                FxTestSupport.call(fx.controller, "closeTab", new Class[] {Tab.class}, sel);
            }
        });
    }
}
