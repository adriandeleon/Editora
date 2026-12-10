package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.base.Os;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FakeLanguageServer;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.ExecuteCommandOptions;
import org.eclipse.lsp4j.InlineCompletionItem;
import org.eclipse.lsp4j.InlineCompletionTriggerKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.StringValue;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A language server's ghost-text suggestions ({@code textDocument/inlineCompletion}) through the real wiring: the
 * coordinator, the buffer, and a fake server at the other end of a pipe. The ghost is never in the document — not
 * while it shows, not in the undo history — until Tab puts the whole suggestion in as one step.
 */
@Tag("fx")
class InlineCompletionFxTest {

    @TempDir
    Path root;

    private LspCoordinatorFixture fx;
    private EditorBuffer b;
    private FakeLanguageServer server;

    private static final String SOURCE = "class A {\n    void go() {\n        \n    }\n}\n";

    @BeforeEach
    void setUp() throws Exception {
        ServerCapabilities caps = new ServerCapabilities();
        caps.setTextDocumentSync(TextDocumentSyncKind.Incremental);
        caps.setInlineCompletionProvider(true);
        caps.setExecuteCommandProvider(new ExecuteCommandOptions(List.of("copilot.accepted")));
        fx = new LspCoordinatorFixture(root, caps, true);
        b = fx.open("A.java", SOURCE);
        server = fx.server();
        FxTestSupport.runOnFx(() -> {
            fx.coordinator.wireBuffer(b);
            b.getArea().requestFocus();
            b.getArea().moveTo(2, 8);
        });
        Await.until(() -> fxv(() -> b.getArea().isFocused()), "the editor has the keyboard");
        fx.layout();
        // The opened text's edit settles first: its pause asks the server on its own (an automatic request), which
        // otherwise raced a test's invoked one (CI: "expected Invoked but was Automatic").
        OnFx.untilEditsSettled(b);
        Await.until(() -> !server.inlineCompletions.isEmpty(), "the settled edit's own automatic request");
        FxTestSupport.drainFx();
        server.inlineCompletions.clear(); // each test counts the requests it makes itself
    }

    @AfterEach
    void tearDown() throws Exception {
        fx.close();
    }

    private static InlineCompletionItem item(String text) {
        return new InlineCompletionItem(Either.forLeft(text));
    }

    /** An item replacing the {@code typed} characters typed on line 2 from column 8, as the Copilot server sends. */
    private static InlineCompletionItem typed(String text, int typed) {
        InlineCompletionItem it = item(text);
        it.setRange(new Range(new Position(2, 8), new Position(2, 8 + typed)));
        return it;
    }

    private void answer(InlineCompletionItem... items) {
        server.inlineCompletionResponse = Either.forLeft(List.of(items));
    }

    private void type(String text) throws Exception {
        FxTestSupport.runOnFx(() -> b.typeString(text));
    }

    /** {@link FxTestSupport#callOnFx}, for a condition an {@link Await} polls. */
    private static <T> T fxv(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String ghost() {
        return fxv(() -> b.inlineSuggestionShowing() ? b.ghostText() : null);
    }

    /** What the ghost looks like when its block is missing: a macOS CI run found the first line but no block. */
    private String ghostBlockState() {
        return fxv(() -> {
            StringBuilder out =
                    new StringBuilder("ghost=" + (b.inlineSuggestionShowing() ? b.ghostText() : null) + " blocks=[");
            for (Node n : b.getNode().lookupAll(".completion-ghost-block")) {
                out.append(n.isVisible() ? "visible " : "hidden ")
                        .append(((Label) n).getText().replace("\n", "\\n"));
                out.append(' ');
            }
            return out.append("] text column x=")
                    .append(com.editora.editor.AfterLayoutPaint.textColumnOnScreen(b.getArea()))
                    .toString();
        });
    }

    private void awaitGhost(String expected) throws Exception {
        Await.until(() -> expected.equals(ghost()), "the ghost reads " + expected + " (it reads " + ghost() + ")");
    }

    private void press(KeyCode code, boolean ctrl, boolean alt) throws Exception {
        FxTestSupport.runOnFx(
                () -> b.getArea().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, ctrl, alt, false)));
        fx.settle();
    }

    private String line2() throws Exception {
        return FxTestSupport.callOnFx(() -> b.getArea().getParagraph(2).getText());
    }

    /** Waits out the typing pause: every settled-edit milestone of the last edit has run. */
    private void awaitPause() throws Exception {
        Await.until(() -> !fxv(b::settledEditsPendingForTest), "the typing pause");
        fx.settle();
    }

    @Test
    void aPauseAsksAndTabAcceptsTheWholeSuggestionAsOneUndoStep() throws Exception {
        answer(typed("System.out.println();", 3));
        type("Sys");
        awaitGhost("tem.out.println();");
        var asked = server.inlineCompletions.getLast();
        assertEquals(new Position(2, 11), asked.getPosition());
        assertEquals(InlineCompletionTriggerKind.Automatic, asked.getContext().getTriggerKind());
        assertEquals("        Sys", line2(), "the ghost is not in the document");
        long version = FxTestSupport.callOnFx(b::docVersion);

        press(KeyCode.TAB, false, false);
        assertEquals("        System.out.println();", line2());
        assertNull(ghost(), "accepted: the ghost is gone");
        assertTrue(FxTestSupport.callOnFx(b::docVersion) > version);

        FxTestSupport.runOnFx(() -> b.undoOrRedo(b.getArea(), false));
        assertEquals("        Sys", line2(), "one undo takes the whole suggestion back, and only it");
    }

    @Test
    void everyKeystrokeCancelsTheRequestAndAStaleAnswerIsNeverShown() throws Exception {
        server.holdInlineCompletions = true;
        type("S");
        Await.until(() -> server.heldInline.size() == 1, "the first request");
        type("y");
        Await.until(() -> server.heldInline.get(0).isCancelled(), "the keystroke cancelled it on the server");
        server.heldInline.get(0).complete(Either.forLeft(List.of(item("System"))));
        Await.until(() -> server.heldInline.size() == 2, "the pause after the second keystroke asked again");
        fx.settle();
        assertNull(ghost(), "the cancelled request's answer is dropped");
        server.heldInline.get(1).complete(Either.forLeft(List.of(typed("Sync", 2))));
        awaitGhost("nc");
    }

    @Test
    void anAnswerForAnotherCaretIsDropped() throws Exception {
        server.holdInlineCompletions = true;
        type("x");
        Await.until(() -> server.heldInline.size() == 1, "asked");
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(0, 0)); // no edit, only the caret moves
        fx.settle();
        server.heldInline.get(0).complete(Either.forLeft(List.of(item("xyz"))));
        fx.settle();
        assertNull(ghost());
    }

    @Test
    void escapeDismissesAndTabIsATabAgain() throws Exception {
        answer(typed("return;", 1));
        type("r");
        awaitGhost("eturn;");
        press(KeyCode.ESCAPE, false, false);
        assertNull(ghost());
        assertEquals("        r", line2());
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(2, 9));
        fx.settle();
        assertNull(ghost(), "a dismissed suggestion does not come back with a caret move");
    }

    @Test
    void typingWhatTheGhostSaysKeepsTheRestShowing() throws Exception {
        answer(typed("System.exit(0);", 3));
        type("Sys");
        awaitGhost("tem.exit(0);");
        int asked = server.inlineCompletions.size();
        type("te");
        awaitGhost("m.exit(0);");
        assertEquals("        Syste", line2());
        type("x");
        Await.until(() -> ghost() == null, "typing against it drops it");
        assertTrue(server.inlineCompletions.size() >= asked);
    }

    @Test
    void acceptWordTypesOneWordAndLeavesTheRest() throws Exception {
        answer(typed("System.out.println();", 3));
        type("Sys");
        awaitGhost("tem.out.println();");
        if (Os.isMac()) {
            press(KeyCode.RIGHT, false, true);
        } else {
            press(KeyCode.RIGHT, true, false);
        }
        assertEquals("        System", line2());
        awaitGhost(".out.println();");
        FxTestSupport.runOnFx(b::acceptInlineCompletionWord); // the command does the same
        assertEquals("        System.", line2());
        awaitGhost("out.println();");
    }

    @Test
    void altBracketsStepThroughTheSuggestions() throws Exception {
        answer(item("alpha()"), item("beta()"), item("gamma()"));
        FxTestSupport.runOnFx(b::triggerInlineCompletion); // the explicit command, at once
        awaitGhost("alpha()");
        assertEquals(
                InlineCompletionTriggerKind.Invoked,
                server.inlineCompletions.getLast().getContext().getTriggerKind());
        press(KeyCode.CLOSE_BRACKET, false, true);
        awaitGhost("beta()");
        FxTestSupport.runOnFx(() -> b.cycleInlineCompletion(1));
        awaitGhost("gamma()");
        press(KeyCode.CLOSE_BRACKET, false, true);
        awaitGhost("alpha()");
        press(KeyCode.OPEN_BRACKET, false, true);
        awaitGhost("gamma()");
        press(KeyCode.TAB, false, false);
        assertEquals("        gamma()", line2());
    }

    @Test
    void acceptWordOnTheLastWordAcceptsTheWholeSuggestion() throws Exception {
        answer(item("done"));
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        awaitGhost("done");
        FxTestSupport.runOnFx(b::acceptInlineCompletionWord); // one word left: accepting it is accepting it all
        assertEquals("        done", line2());
        assertNull(ghost());
    }

    @Test
    void aSuggestionWhoseRangeMissesTheCaretIsNeverShown() throws Exception {
        InlineCompletionItem elsewhere = item("class B {}");
        elsewhere.setRange(new Range(new Position(0, 0), new Position(0, 5))); // line 0: not where it was asked
        answer(elsewhere);
        int asked = server.inlineCompletions.size();
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        Await.until(() -> server.inlineCompletions.size() > asked, "the request");
        fx.settle();
        assertNull(ghost(), "a range must contain the position asked about");
        assertEquals("        ", line2());
    }

    @Test
    void theRangeIsReplacedAndTheCommandGoesToTheServer() throws Exception {
        var it = item("System.exit(0);");
        it.setRange(new Range(new Position(2, 8), new Position(2, 11)));
        it.setCommand(new Command("accepted", "copilot.accepted", List.of("id-7")));
        answer(it);
        type("Sys");
        awaitGhost("tem.exit(0);");
        press(KeyCode.TAB, false, false);
        assertEquals("        System.exit(0);", line2(), "the range was replaced, not added to");
        Await.until(() -> !server.executedCommands.isEmpty(), "the item's command ran on the server");
        assertEquals("copilot.accepted", server.executedCommands.getFirst().getCommand());
    }

    @Test
    void aSuggestionReplacingTheClosingParenthesisCoversIt() throws Exception {
        type("go(");
        awaitPause();
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(2, 11));
        String before = line2();
        assertTrue(before.equals("        go()") || before.equals("        go("), before);
        var it = item("1, 2)");
        it.setRange(new Range(new Position(2, 11), new Position(2, before.length())));
        answer(it);
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        awaitGhost("1, 2)");
        press(KeyCode.TAB, false, false);
        assertEquals("        go(1, 2)", line2());
    }

    @Test
    void aSnippetSuggestionShowsItsDefaultsAndExpandsWithTheSnippetEngine() throws Exception {
        var it = new InlineCompletionItem();
        it.setInsertText(new StringValue("snippet", "foo(${1:bar}, ${2:baz});$0"));
        server.inlineCompletionResponse = Either.forLeft(List.of(it));
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        awaitGhost("foo(bar, baz);");
        press(KeyCode.TAB, false, false);
        assertEquals("        foo(bar, baz);", line2(), () -> fxv(b::text));
        assertTrue(FxTestSupport.callOnFx(b::hasActiveSnippet), "its fields are live: Tab now moves between them");
        assertEquals("bar", FxTestSupport.callOnFx(() -> b.getArea().getSelectedText()), "the first field is selected");
    }

    @Test
    void aMultiLineSuggestionDrawsItsOtherLinesBelowWithoutTouchingThem() throws Exception {
        answer(item("if (ok) {\n            run();\n        }"));
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        awaitGhost("if (ok) {\n            run();\n        }");
        Label block = FxTestSupport.callOnFx(() -> {
            for (Node n : b.getNode().lookupAll(".completion-ghost-block")) {
                if (n instanceof Label l && l.isVisible()) {
                    return l;
                }
            }
            return null;
        });
        assertTrue(block != null, () -> "the lines after the first are drawn below; " + ghostBlockState());
        assertEquals("            run();\n        }", FxTestSupport.callOnFx(block::getText));
        assertEquals(SOURCE, FxTestSupport.callOnFx(b::text), "nothing of it is in the document");
        assertFalse(FxTestSupport.callOnFx(b::isDirty), "nor does it make the file modified");
        press(KeyCode.TAB, false, false);
        assertEquals(
                "class A {\n    void go() {\n        if (ok) {\n            run();\n        }\n    }\n}\n",
                FxTestSupport.callOnFx(b::text));
        assertFalse(FxTestSupport.callOnFx(block::isVisible));
    }

    @Test
    void tabsInTheLinesBelowAreDrawnToTheBuffersTabStopsAndTheAcceptCommandWritesThemAsTyped() throws Exception {
        answer(item("if (ok) {\n\trun();\n}"));
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        awaitGhost("if (ok) {\n\trun();\n}");
        Label block = FxTestSupport.callOnFx(() -> {
            for (Node n : b.getNode().lookupAll(".completion-ghost-block")) {
                if (n instanceof Label l && l.isVisible()) {
                    return l;
                }
            }
            return null;
        });
        assertTrue(block != null, () -> "the lines after the first are drawn below; " + ghostBlockState());
        int tab = FxTestSupport.callOnFx(b::getTabSize);
        assertEquals(" ".repeat(tab) + "run();\n}", FxTestSupport.callOnFx(block::getText), "a tab is spaces there");
        FxTestSupport.runOnFx(b::acceptInlineCompletion); // edit.inlineCompletion.accept, as Tab
        assertTrue(FxTestSupport.callOnFx(b::text).contains("if (ok) {\n\trun();\n}"), "the text keeps its tab");
        assertFalse(FxTestSupport.callOnFx(block::isVisible));
    }

    @Test
    void theSettingOffAsksNothing() throws Exception {
        answer(item("System"));
        FxTestSupport.runOnFx(() -> b.setInlineCompletionEnabled(false));
        type("S");
        awaitPause();
        assertEquals(List.of(), server.inlineCompletions);
        assertNull(ghost());
    }

    @Test
    void vimsNormalModeShowsNoSuggestion() throws Exception {
        awaitPause(); // the open's own settled milestone may ask at the caret first (no answer yet): not this test's
        server.inlineCompletions.clear();
        answer(item("System"));
        FxTestSupport.runOnFx(
                () -> b.getArea().pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("vim-normal"), true));
        assertTrue(
                fxv(() -> b.getArea()
                        .getPseudoClassStates()
                        .contains(javafx.css.PseudoClass.getPseudoClass("vim-normal"))),
                "precondition");
        type("S");
        awaitPause();
        assertTrue(
                fxv(() -> b.getArea()
                        .getPseudoClassStates()
                        .contains(javafx.css.PseudoClass.getPseudoClass("vim-normal"))),
                "still");
        assertNull(ghost());
        assertEquals(List.of(), server.inlineCompletions, "not even asked");
    }

    @Test
    void aServerThatDoesNotOfferItIsNeverAsked() throws Exception {
        FxTestSupport.runOnFx(() -> b.setInlineCompletionAvailable(false));
        answer(item("System"));
        type("S");
        awaitPause();
        FxTestSupport.runOnFx(b::triggerInlineCompletion);
        fx.settle();
        assertEquals(List.of(), server.inlineCompletions);
    }
}
