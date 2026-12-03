package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Tab;

import com.editora.editor.EditorBuffer;
import com.editora.mcp.McpBridge;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code propose_edit} against a real window: the proposal tab with the diff, Accept applying one undoable edit,
 * Reject with a reason, closing the tab, an edit typed meanwhile, and no answer in time.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpProposeEditFxTest {

    private static final String TEXT = "int a = 1;\nint b = 2;\nint c = 3;\n";

    @TempDir
    static Path work;

    private FxWindowFixture fx;
    private McpBridge mcp;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        mcp = fx.controller;
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @AfterEach
    void shortWaitOff() {
        fx.controller.mcpBridge.setProposalWaitMillisForTest(WindowMcpBridge.PROPOSAL_WAIT_MILLIS);
    }

    private EditorBuffer open(String name) throws Exception {
        Path file = work.toRealPath().resolve(name);
        Files.writeString(file, TEXT);
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(
                () -> {
                    EditorBuffer b = onFx(
                            () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
                    return b != null && file.equals(b.getPath()) && !b.isLoading() && TEXT.equals(onFx(b::getContent));
                },
                "the file opened");
        return onFx(() -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
    }

    private static <T> T onFx(Callable<T> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Proposes on another thread (the call waits for the user) and returns the proposal tab and the answer. */
    private record Asked(ProposalPane pane, Tab tab, CompletableFuture<McpBridge.ProposalOutcome> answer) {}

    private Asked propose(String path, String oldText, String newText, String why) throws Exception {
        CompletableFuture<McpBridge.ProposalOutcome> answer =
                onOwnThread(() -> mcp.proposeEdit(path, oldText, newText, false, false, why, "Claude Code"));
        Await.until(
                () -> onFx(() -> fx.controller.editorArea.selectedTab() != null
                        && fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane),
                "the proposal tab opened");
        Tab tab = onFx(() -> fx.controller.editorArea.selectedTab());
        return new Asked((ProposalPane) tab.getUserData(), tab, answer);
    }

    private boolean gone(Tab tab) {
        return !onFx(() -> fx.controller.editorArea.contains(tab));
    }

    @Test
    void acceptAppliesTheEditAsOneUndoStepAndClosesTheTab() throws Exception {
        EditorBuffer b = open("Accept.java");
        Asked asked = propose(b.getPath().toString(), "int b = 2;", "int b = 20;", "Bigger.");
        assertEquals(TEXT, onFx(b::getContent), "nothing changes before the answer");
        assertTrue(onFx(() -> asked.pane().title().contains("Accept.java")));
        FxTestSupport.runOnFx(asked.pane()::accept);
        McpBridge.ProposalOutcome o = asked.answer().get(10, TimeUnit.SECONDS);
        assertEquals("accepted", o.outcome());
        assertEquals("int a = 1;\nint b = 20;\nint c = 3;\n", onFx(b::getContent));
        Await.until(() -> gone(asked.tab()), "the tab closed");
        FxTestSupport.runOnFx(() -> b.getArea().undo());
        assertEquals(TEXT, onFx(b::getContent), "one undo takes it back");
    }

    /** Regression: Claude Code writes the file after FILE_SAVED, so an accepted review applying it too wrote it twice. */
    @Test
    void anAcceptedReviewOnlyAnswersAndLeavesTheBufferAlone() throws Exception {
        EditorBuffer b = open("Review.java");
        CompletableFuture<McpBridge.ProposalOutcome> answer = onOwnThread(
                () -> mcp.reviewProposal(b.getPath().toString(), "// new\n" + TEXT, "edit A", "Claude Code"));
        Await.until(
                () -> onFx(() -> fx.controller.editorArea.selectedTab() != null
                        && fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane),
                "the proposal tab opened");
        Tab tab = onFx(() -> fx.controller.editorArea.selectedTab());
        FxTestSupport.runOnFx(((ProposalPane) tab.getUserData())::accept);
        assertEquals("accepted", answer.get(10, TimeUnit.SECONDS).outcome());
        assertEquals(TEXT, onFx(b::getContent), "the agent writes it, not Editora");
        assertTrue(!onFx(b::isDirty));
    }

    @Test
    void editingTheProposalBeforeAcceptAppliesTheUsersText() throws Exception {
        EditorBuffer b = open("Edited.java");
        Asked asked = propose(b.getPath().toString(), "int b = 2;", "int b = 20;", null);
        FxTestSupport.runOnFx(() -> asked.pane().setEditing(true));
        assertTrue(onFx(asked.pane()::editing));
        assertEquals(
                "int a = 1;\nint b = 20;\nint c = 3;\n",
                onFx(() -> asked.pane().editor().getText()));
        assertEquals(null, onFx(asked.pane()::edited), "not changed yet");
        FxTestSupport.runOnFx(() -> {
            asked.pane().editor().replaceText(0, 0, "// mine\n");
            asked.pane().setEditing(false); // back to the diff: the change is kept
            asked.pane().accept();
        });
        McpBridge.ProposalOutcome o = asked.answer().get(10, TimeUnit.SECONDS);
        assertEquals("accepted_with_changes", o.outcome());
        String mine = "// mine\nint a = 1;\nint b = 20;\nint c = 3;\n";
        assertEquals(mine, o.finalText());
        assertEquals(mine, onFx(b::getContent));
        FxTestSupport.runOnFx(() -> b.getArea().undo());
        assertEquals(TEXT, onFx(b::getContent), "one undo takes it back");
    }

    /**
     * MCP review 2026-11-29, finding 43: the editor of the proposed text was filled for every proposal, and its
     * listener compared the whole text with the proposal twice per keystroke on the FX thread. It is filled when
     * Edit first shows it, a keystroke only sets a flag, and the one comparison is made on Accept: text changed and
     * changed back is accepted as the proposal.
     */
    @Test
    void theProposalsEditorIsFilledOnlyWhenShownAndComparedOnlyOnAccept() throws Exception {
        EditorBuffer b = open("Lazy.java");
        Asked asked = propose(b.getPath().toString(), "int b = 2;", "int b = 20;", null);
        ProposalPane pane = asked.pane();
        assertEquals("", onFx(() -> pane.editor().getText()), "not laid out for a proposal nobody edits");
        String proposed = "int a = 1;\nint b = 20;\nint c = 3;\n";
        FxTestSupport.runOnFx(() -> pane.setEditing(true));
        assertEquals(proposed, onFx(() -> pane.editor().getText()));
        assertTrue(!onFx(pane::editedNoteShown), "showing it is not changing it");
        assertEquals(null, onFx(pane::edited));
        FxTestSupport.runOnFx(() -> pane.editor().insertText(0, "x"));
        assertTrue(onFx(pane::editedNoteShown), "a keystroke shows the note");
        assertEquals("x" + proposed, onFx(pane::edited));
        FxTestSupport.runOnFx(() -> {
            pane.editor().deleteText(0, 1); // changed back
            pane.accept();
        });
        McpBridge.ProposalOutcome o = asked.answer().get(10, TimeUnit.SECONDS);
        assertEquals("accepted", o.outcome(), "the text is the proposal again: it is applied as proposed");
        assertEquals(proposed, onFx(b::getContent));
    }

    @Test
    void anEditedReviewIsAnsweredWithTheUsersTextAndLeavesTheBufferAlone() throws Exception {
        EditorBuffer b = open("EditedReview.java");
        CompletableFuture<McpBridge.ProposalOutcome> answer =
                onOwnThread(() -> mcp.reviewProposal(b.getPath().toString(), "// new\n" + TEXT, null, "Claude Code"));
        Await.until(
                () -> onFx(() -> fx.controller.editorArea.selectedTab() != null
                        && fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane),
                "the proposal tab opened");
        ProposalPane pane = (ProposalPane)
                onFx(() -> fx.controller.editorArea.selectedTab()).getUserData();
        FxTestSupport.runOnFx(() -> {
            pane.setEditing(true);
            pane.editor().setText("// newer\n" + TEXT);
            pane.accept();
        });
        McpBridge.ProposalOutcome o = answer.get(10, TimeUnit.SECONDS);
        assertEquals("accepted_with_changes", o.outcome());
        assertEquals("// newer\n" + TEXT, o.finalText());
        assertEquals(TEXT, onFx(b::getContent), "Claude Code writes it");
    }

    @Test
    void aProposalNamedByTheAgentIsClosedByThatNameAndAFileNotOpenNeedsTheProject() throws Exception {
        EditorBuffer b = open("Tagged.java");
        CompletableFuture<McpBridge.ProposalOutcome> answer = onOwnThread(
                () -> mcp.reviewProposal(b.getPath().toString(), "// x\n" + TEXT, null, "Claude Code", "edit 1"));
        Await.until(
                () -> onFx(() -> fx.controller.editorArea.selectedTab() != null
                        && fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane),
                "the proposal tab opened");
        Tab tab = onFx(() -> fx.controller.editorArea.selectedTab());
        assertEquals(0, mcp.closeProposals("another name"));
        assertEquals(1, mcp.closeProposals("edit 1"));
        assertEquals(
                "closed", answer.get(10, java.util.concurrent.TimeUnit.SECONDS).outcome());
        Await.until(() -> !onFx(() -> fx.controller.editorArea.contains(tab)), "its tab closed");

        // A window with no project shows no file that is not open in it.
        McpBridge.ProposalOutcome elsewhere =
                mcp.reviewProposal(work.resolve("not-open.txt").toString(), "x\n", null, "Claude Code", "edit 2");
        assertEquals("refused", elsewhere.outcome());
        assertTrue(elsewhere.reason().contains("no project"), elsewhere.reason());
    }

    @Test
    void rejectSendsTheReasonAndClosingTheTabRejects() throws Exception {
        EditorBuffer b = open("Reject.java");
        String path = b.getPath().toString();
        Asked asked = propose(path, "int c = 3;", "int c = 30;", null);
        FxTestSupport.runOnFx(() -> {
            asked.pane().reasonField().setText("  Keep three.  ");
            asked.pane().reject();
        });
        McpBridge.ProposalOutcome o = asked.answer().get(10, TimeUnit.SECONDS);
        assertEquals("rejected", o.outcome());
        assertEquals("Keep three.", o.reason());
        assertEquals(TEXT, onFx(b::getContent));
        Await.until(() -> gone(asked.tab()), "the tab closed");

        Asked again = propose(path, "int c = 3;", "int c = 30;", null);
        FxTestSupport.runOnFx(() -> fx.controller.closeTab(again.tab()));
        McpBridge.ProposalOutcome closed = again.answer().get(10, TimeUnit.SECONDS);
        assertEquals("rejected", closed.outcome(), "closing the tab is a rejection");
        assertEquals("", closed.reason());
    }

    @Test
    void anEditTypedMeanwhileIsNotOverwritten() throws Exception {
        EditorBuffer b = open("Typed.java");
        Asked asked = propose(b.getPath().toString(), "int a = 1;", "int a = 10;", null);
        FxTestSupport.runOnFx(() -> b.getArea().insertText(0, "// typed\n"));
        FxTestSupport.runOnFx(asked.pane()::accept);
        McpBridge.ProposalOutcome o = asked.answer().get(10, TimeUnit.SECONDS);
        assertEquals("refused", o.outcome());
        assertTrue(o.reason().contains("changed"), o.reason());
        assertEquals("// typed\n" + TEXT, onFx(b::getContent));
    }

    @Test
    void aProposalInACancelledTaskClosesItsTabAndChangesNothing() throws Exception {
        EditorBuffer b = open("Cancelled.java");
        String path = b.getPath().toString();
        CompletableFuture<McpBridge.ProposalOutcome> answer = new CompletableFuture<>();
        Thread call = Thread.ofVirtual()
                .start(() -> answer.complete(ScopedValue.where(McpBridge.IN_TASK, true)
                        .call(() -> mcp.proposeEdit(
                                path, "int a = 1;", "int a = 10;", false, false, null, "Claude Code"))));
        Await.until(
                () -> onFx(() -> fx.controller.editorArea.selectedTab() != null
                        && fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane),
                "the proposal tab opened");
        Tab tab = onFx(() -> fx.controller.editorArea.selectedTab());
        call.interrupt(); // what tasks/cancel does to the task's thread
        assertEquals(
                "closed", answer.get(10, java.util.concurrent.TimeUnit.SECONDS).outcome());
        Await.until(() -> gone(tab), "the tab closed");
        assertEquals(TEXT, onFx(b::getContent));
    }

    @Test
    void noAnswerInTimeChangesNothingAndClosesTheTab() throws Exception {
        EditorBuffer b = open("Late.java");
        fx.controller.mcpBridge.setProposalWaitMillisForTest(300);
        // Not through propose(): its wait to see the tab raced the 300 ms the tab is open for. The "timeout" outcome
        // is given only to a proposal whose tab was shown and waited on.
        String path = b.getPath().toString();
        McpBridge.ProposalOutcome o = onOwnThread(
                        () -> mcp.proposeEdit(path, "int a = 1;", "int a = 10;", false, false, null, "Claude Code"))
                .get(30, TimeUnit.SECONDS);
        assertEquals("timeout", o.outcome());
        Await.until(
                () -> onFx(() -> fx.controller.editorArea.tabs().stream()
                        .noneMatch(t -> t.getUserData() instanceof ProposalPane)),
                "the tab closed");
        assertEquals(TEXT, onFx(b::getContent));
    }

    @Test
    void whatCannotBeProposedIsRefusedWithoutATab() throws Exception {
        EditorBuffer b = open("Refused.java");
        String path = b.getPath().toString();
        assertEquals(
                "refused",
                mcp.proposeEdit(path, "nope", "x", false, false, null, "A").outcome());
        assertEquals(
                "refused",
                mcp.proposeEdit(path, null, TEXT, false, true, null, "A").outcome(),
                "the same text: nothing to change");
        assertEquals(
                "refused",
                mcp.proposeEdit("/no/such/file", "a", "b", false, false, null, "A")
                        .outcome());
        assertTrue(onFx(() -> !(fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane)));
    }

    @Test
    void theApprovalSettingIsWhatTheBridgeReports() throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.config.getSettings().setMcpEditsNeedApproval(true));
        assertTrue(mcp.editsNeedApproval());
        FxTestSupport.runOnFx(() -> fx.controller.config.getSettings().setMcpEditsNeedApproval(false));
        assertEquals(false, mcp.editsNeedApproval());
    }
    /**
     * MCP review 2026-11-29, finding 6: a proposal waiting in a window that closed was never decided, so its call
     * waited out its 30 minutes for a tab nobody could see, holding the closed window. It is rejected, saying why.
     */
    @Test
    void closingTheWindowAnswersItsProposals() throws Exception {
        FxWindowFixture other = FxWindowFixture.create();
        try {
            Path file = work.toRealPath().resolve("Closing.java");
            Files.writeString(file, TEXT);
            FxTestSupport.runOnFx(() -> other.controller.openAndNavigate(file, 0));
            Await.until(
                    () -> onFx(() -> {
                        EditorBuffer b =
                                (EditorBuffer) FxTestSupport.call(other.controller, "activeBuffer", new Class<?>[] {});
                        return b != null && file.equals(b.getPath()) && !b.isLoading();
                    }),
                    "the file opened");
            McpBridge bridge = other.controller;
            CompletableFuture<McpBridge.ProposalOutcome> answer = onOwnThread(() -> bridge.proposeEdit(
                    file.toString(), "int a = 1;", "int a = 10;", false, false, null, "Claude Code"));
            Await.until(
                    () -> onFx(() -> other.controller.editorArea.selectedTab() != null
                            && other.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane),
                    "the proposal tab opened");
            other.dispose();
            McpBridge.ProposalOutcome o = answer.get(10, TimeUnit.SECONDS);
            assertEquals("rejected", o.outcome());
            assertEquals(ProposalPane.WINDOW_CLOSED, o.reason());
        } finally {
            other.dispose();
        }
    }

    /** Finding 3: an Accept clicked as the wait ran out closed the tab as accepted and applied nothing. */
    @Test
    void aDecisionMadeAsTheWaitEndsStands() {
        CompletableFuture<ProposalPane.Decision> decided = new CompletableFuture<>();
        decided.complete(ProposalPane.Decision.accept()); // the user, a moment before the timeout was handled
        assertTrue(
                WindowMcpBridge.settle(decided, ProposalPane.Decision.timeout()).accepted());
        CompletableFuture<ProposalPane.Decision> open = new CompletableFuture<>();
        assertTrue(WindowMcpBridge.settle(open, ProposalPane.Decision.timeout()).timedOut());
        assertTrue(open.join().timedOut(), "the timeout closes the tab");
    }

    /**
     * Runs {@code call} on a virtual thread of its own: it blocks until the user answers, and on the common pool such
     * waits could hold every worker another test needs.
     */
    private static <T> CompletableFuture<T> onOwnThread(java.util.function.Supplier<T> call) {
        CompletableFuture<T> result = new CompletableFuture<>();
        Thread.ofVirtual().name("mcp-test-call").start(() -> {
            try {
                result.complete(call.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result;
    }
}
