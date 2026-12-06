package com.editora.lsp;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.eclipse.lsp4j.ApplyWorkspaceEditParams;
import org.eclipse.lsp4j.ApplyWorkspaceEditResponse;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A server's {@code workspace/applyEdit}, sent while a command of ours runs: the command does not time out while the
 * edit waits on a confirmation (M8), and the edit goes to the window that ran the command, not the focused one (M9).
 */
class LspServerApplyEditTest {

    private static LanguageServerSession attached(FakeLanguageServer fake) {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/p"), d -> {}, (type, message) -> {});
        s.attachForTest(fake, new ServerCapabilities());
        return s;
    }

    @Test
    void aCommandDoesNotTimeOutWhileItsEditWaitsOnTheUser() throws Exception {
        var fake = new FakeLanguageServer();
        var commandAnswer = new CompletableFuture<Object>();
        fake.executeCommandPending = commandAnswer;
        LanguageServerSession s = attached(fake);
        List<Consumer<Boolean>> asked = new CopyOnWriteArrayList<>();
        s.setOnApplyEdit((edit, respond) -> asked.add(respond)); // a "delete these files?" dialog, still open

        CompletableFuture<Object> command = s.executeCommand("java.move", List.of(), Duration.ofMillis(300));
        CompletableFuture<ApplyWorkspaceEditResponse> applied =
                s.applyEdit(new ApplyWorkspaceEditParams(new WorkspaceEdit()));
        assertEquals(1, asked.size());

        // Well past the command's 300 ms: it is held while the edit is being applied.
        assertThrows(TimeoutException.class, () -> command.get(1, TimeUnit.SECONDS), "not timed out under the dialog");

        asked.get(0).accept(true); // the user answered
        assertTrue(applied.get(5, TimeUnit.SECONDS).isApplied());
        commandAnswer.complete("moved");
        assertEquals("moved", command.get(5, TimeUnit.SECONDS), "the command's answer still arrives");
    }

    @Test
    void aCommandStillTimesOutWhenNoEditIsBeingApplied() {
        var fake = new FakeLanguageServer();
        fake.executeCommandPending = new CompletableFuture<>();
        CompletableFuture<Object> command =
                attached(fake).executeCommand("java.move", List.of(), Duration.ofMillis(200));
        var failure = assertThrows(ExecutionException.class, () -> command.get(10, TimeUnit.SECONDS));
        assertInstanceOf(TimeoutException.class, failure.getCause());
    }

    @Test
    void anEditGoesToTheWindowThatRanTheCommand() throws Exception {
        LanguageServerSession s = attached(new FakeLanguageServer());
        List<String> heard = new CopyOnWriteArrayList<>();
        LanguageServerSession.Client first = s.primaryClient();
        first.onApplyEdit = (edit, respond) -> {
            heard.add("first");
            respond.accept(true);
        };
        first.awaitsApplyEdit = () -> true; // it ran the command
        var second = new LanguageServerSession.Client(null, null);
        second.onApplyEdit = (edit, respond) -> {
            heard.add("second");
            respond.accept(false);
        };
        second.focused = () -> true; // the user has switched to the other window meanwhile
        assertTrue(s.attach(second));

        assertTrue(s.applyEdit(new ApplyWorkspaceEditParams(new WorkspaceEdit()))
                .get(5, TimeUnit.SECONDS)
                .isApplied());
        assertEquals(List.of("first"), heard, "the window that holds what the edit was computed against");

        first.awaitsApplyEdit = () -> false; // no command waiting: as before, the focused window
        s.applyEdit(new ApplyWorkspaceEditParams(new WorkspaceEdit())).get(5, TimeUnit.SECONDS);
        assertEquals(List.of("first", "second"), heard);
    }

    @Test
    void aCommandsOutcomeWaitsForEveryEditAndNeedsEachToApply() {
        var pending = new LspCodeActions.PendingApply(WorkspaceEditDrafts.EditBasis.UNKNOWN);
        List<String> told = new CopyOnWriteArrayList<>();
        pending.editStarted();
        pending.editStarted();
        pending.afterEdits(() -> told.add("applied=" + pending.applied().get())); // the command answered first
        assertTrue(told.isEmpty(), "not while its edits are still being applied");
        pending.editEnded(false);
        assertTrue(told.isEmpty());
        pending.editEnded(true); // a later success does not hide the failed one
        assertEquals(List.of("applied=false"), told);

        var none = new LspCodeActions.PendingApply(WorkspaceEditDrafts.EditBasis.UNKNOWN);
        none.afterEdits(() -> told.add("no edit"));
        assertEquals(List.of("applied=false", "no edit"), told, "a command that sent no edit is told at once");
    }
}
