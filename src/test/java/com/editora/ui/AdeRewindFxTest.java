package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.history.HistoryRevision;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rewind to here (docs/ade-transcript.md): one turn and three turns put back newest first; a file edited since that
 * falls back to Local History; a file whose text the change sets dropped; created files left; a busy chat refused,
 * before and after the question; nothing changed until the question is answered yes; the composer refill and the
 * agent's note. Runs {@link AdeRewind} against a chat of memory files, with the real change sets, book and model.
 */
@Tag("fx")
@Tag("windows-fx")
@ExtendWith(OffFxInPlace.class)
class AdeRewindFxTest {

    /** The chat's folder: absolute on this OS (C:\p on Windows, where /p is not), as a chat's folder always is. */
    private static final Path P = Path.of("/p").toAbsolutePath();

    private static final Path A = P.resolve("A.java");
    private static final Path B = P.resolve("B.java");
    private static final Path C = P.resolve("C.java");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A chat whose files live in memory: what a turn writes, what a rewind puts back. */
    static class Chat implements AdeRewind.Host {
        final AtomicLong clock = new AtomicLong(1_000);
        final TranscriptModel model = new TranscriptModel();
        AgentChangeSets changes = new AgentChangeSets(clock::get);
        final AgentRewindBook book = new AgentRewindBook(clock::get);
        final Map<Path, String> files = new LinkedHashMap<>();
        final Map<Path, AdeRewind.Version> history = new HashMap<>();
        final List<String> said = new ArrayList<>();
        final List<Confirm.Question> asked = new ArrayList<>();
        /** The files as they were when the question was asked: nothing may change before the answer. */
        @Nullable
        Map<Path, String> filesWhenAsked;
        /** The chat's folder, or null. */
        @Nullable
        Path root;

        @Override
        public @Nullable Path root() {
            return root;
        }

        boolean answer = true;

        @Nullable
        Runnable whileAsking;

        @Nullable
        String refilled;

        @Nullable
        String note;

        /** One turn: the prompt, then the agent's writes, then its end, as AgentSession does it. */
        void turn(String prompt, Map<Path, String> writes) {
            model.add(new TranscriptEvent.UserPrompt(prompt, null, false));
            clock.addAndGet(10);
            book.begin(model.turn(), changes.beginTurn("Agent"));
            writes.forEach((file, text) -> {
                changes.beforeAgentWrite(file, files.get(file), false);
                files.put(file, text);
            });
            clock.addAndGet(10);
            AgentChangeSets.Turn done = changes.endTurn();
            AgentRewindBook.Mark mark = book.end(done == null ? Map.of() : done.before());
            if (mark != null && done != null) {
                Map<Path, Long> after = new HashMap<>();
                done.before().keySet().forEach(f -> after.put(f, AgentRewindBook.hash(files.getOrDefault(f, ""))));
                mark.after.complete(after);
            }
            model.add(new TranscriptEvent.AgentText("done " + prompt));
        }

        @Override
        public TranscriptModel transcript() {
            return model;
        }

        @Override
        public AgentChangeSets changes() {
            return changes;
        }

        @Override
        public AgentRewindBook book() {
            return book;
        }

        @Override
        public @Nullable String textNow(Path file) {
            return files.get(file);
        }

        @Override
        public CompletableFuture<@Nullable String> putBack(Path file, String expected, String text) {
            if (!files.getOrDefault(file, "").equals(expected)) {
                return CompletableFuture.completedFuture(file.getFileName() + " changed since");
            }
            files.put(file, text);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public AdeRewind.History history() {
            return (file, startedAt, endedAt, answer) -> answer.accept(history.get(file));
        }

        @Override
        public boolean confirm(Confirm.Question question) {
            asked.add(question);
            filesWhenAsked = new LinkedHashMap<>(files);
            Runnable meanwhile = whileAsking;
            if (meanwhile != null) {
                meanwhile.run();
            }
            return answer;
        }

        @Override
        public void say(String text) {
            said.add(text);
        }

        @Override
        public void rewound(@Nullable String prompt, String agentNote) {
            refilled = prompt;
            note = agentNote;
        }

        List<TranscriptEvent.Rewound> rewinds() {
            return model.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.Rewound)
                    .map(e -> (TranscriptEvent.Rewound) e)
                    .toList();
        }
    }

    private static Chat chat() {
        Chat c = new Chat();
        c.files.put(A, "a0");
        c.files.put(B, "b0");
        return c;
    }

    @Test
    void oneTurnIsPutBackAfterTheQuestionListsItsFiles() throws Exception {
        Chat c = chat();
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        assertEquals(1, c.asked.size(), "asked first");
        assertEquals("a1", c.filesWhenAsked.get(A), "nothing changed before the answer");
        Confirm.Question q = c.asked.get(0);
        assertEquals(tr("ade.rewind.header.one", 1), q.header());
        assertTrue(q.message().contains(A + " — " + tr("ade.rewind.step.changeSet", 1)), q.message());
        assertTrue(q.message().contains(tr("ade.rewind.context")), "it says the agent keeps its context");

        assertEquals("a0", c.files.get(A));
        assertEquals("b0", c.files.get(B), "a file the agent did not change is not touched");
        assertEquals(List.of(new TranscriptEvent.Rewound(1, 1, tr("ade.rewind.line.one", 1, 1))), c.rewinds());
        assertEquals("Fix A", c.refilled, "the prompt goes back to the composer");
        assertEquals(tr("ade.rewind.agent.put", tr("ade.rewind.agent.turn", 1), 1, A.toString()), c.note);
        assertTrue(c.book.mark(1).rewound());
    }

    /**
     * ADE full review 2026-12-10, U10: the question names files from the chat's folder, and says plainly that the agent
     * still remembers the turns put back.
     */
    @Test
    void theQuestionNamesFilesFromTheChatsFolderAndSaysTheAgentStillRemembers() throws Exception {
        Chat c = chat();
        c.root = P;
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        Confirm.Question q = c.asked.get(0);
        assertTrue(q.message().contains("  A.java — "), q.message());
        assertFalse(q.message().contains(A.toString()), "never the whole path inside the folder");
        assertTrue(q.message().endsWith(tr("ade.rewind.context")));

        assertEquals("A.java", AdeRewind.shown(A, P));
        assertEquals(A.toString(), AdeRewind.shown(A, null));
        assertEquals(A.toString(), AdeRewind.shown(A, Path.of("/q").toAbsolutePath()), "outside the folder: whole");
        assertEquals(P.toString(), AdeRewind.shown(P, P));
        Path relative = Path.of("x", "A.java");
        assertEquals(relative.toString(), AdeRewind.shown(relative, P), "relative: as it is");
    }

    @Test
    void threeTurnsArePutBackToBeforeTheFirstAndACreatedFileIsLeft() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1"));
        c.turn("two", Map.of(A, "a2", B, "b2"));
        c.turn("three", Map.of(A, "a3", C, "c3")); // C is new
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        Confirm.Question q = c.asked.get(0);
        assertEquals(tr("ade.rewind.header.many", 1, 3), q.header());
        assertTrue(q.message().contains(tr("ade.rewind.files", 2)), q.message());
        assertTrue(q.message().contains(C + " — " + tr("ade.rewind.step.created")), "a created file is listed");
        assertTrue(q.message().contains(B + " — " + tr("ade.rewind.step.changeSet", 2)), "B goes to before turn 2");

        assertEquals("a0", c.files.get(A), "back to before the oldest rewound turn that changed it");
        assertEquals("b0", c.files.get(B));
        assertEquals("c3", c.files.get(C), "left, as Revert Turn leaves a created file");
        assertEquals(1, c.rewinds().get(0).fromTurn());
        assertEquals(3, c.rewinds().get(0).toTurn());
        assertEquals("one", c.refilled);
        assertTrue(c.note.contains(tr("ade.rewind.agent.created", C.toString())), c.note);
        for (int turn = 1; turn <= 3; turn++) {
            assertTrue(c.book.mark(turn).rewound(), "turn " + turn + " is marked");
        }
        assertEquals(List.of(), c.book.rewindable(), "nothing left to rewind");
    }

    /**
     * Smoke S7 (M6 checks): when no file is put back, only created ones left, the list is not introduced as files
     * put back ("No file is put back:" then a file read as a contradiction).
     */
    @Test
    void aTurnThatOnlyCreatedAFileSaysNoFileIsPutBackAndWhichAreLeft() throws Exception {
        Chat c = chat();
        c.turn("new file", Map.of(C, "c1")); // C is new
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        String message = c.asked.get(0).message();
        assertTrue(message.startsWith(tr("ade.rewind.filesKept") + "\n"), message);
        assertFalse(message.contains(tr("ade.rewind.files", 0)), message);
        assertTrue(message.contains(C + " — " + tr("ade.rewind.step.created")), message);
    }

    @Test
    void rewindingFromTheMiddleLeavesTheEarlierTurnsWork() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1", B, "b1"));
        c.turn("two", Map.of(A, "a2"));
        c.turn("three", Map.of(A, "a3"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 2));

        assertEquals("a1", c.files.get(A), "as turn 1 left it");
        assertEquals("b1", c.files.get(B), "only turn 1 changed B: not rewound");
        assertFalse(c.book.mark(1).rewound());
        assertEquals(List.of(1), c.book.rewindable());
        assertEquals("two", c.refilled);
    }

    @Test
    void aFileEditedSinceFallsBackToLocalHistory() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1", B, "b1"));
        c.files.put(A, "a1 and my edit"); // edited after the turn
        c.history.put(A, new AdeRewind.Version("a0 from history", 1_015));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        String message = c.asked.get(0).message();
        assertTrue(
                message.contains(A + " — "
                        + tr("ade.rewind.step.historyEdited", 1, "")
                                .substring(
                                        0,
                                        tr("ade.rewind.step.historyEdited", 1, "")
                                                .indexOf('('))),
                message);
        assertEquals("a0 from history", c.files.get(A), "Local History's version from before the turn");
        assertEquals("b0", c.files.get(B), "an unedited file comes back from the change sets");
    }

    @Test
    void aFileEditedSinceWithNoLocalHistoryUsesTheChangeSetsAndSaysSo() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1"));
        c.files.put(A, "a1 edited");
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        assertTrue(c.asked.get(0).message().contains(tr("ade.rewind.step.changeSetEdited", 1)));
        assertEquals("a0", c.files.get(A));
    }

    @Test
    void aTurnTheChangeSetsDroppedComesBackFromLocalHistoryOrIsLeft() throws Exception {
        Chat c = chat();
        c.changes = new AgentChangeSets(c.clock::get, 3); // room for one small turn: the older is dropped
        c.turn("one", Map.of(A, "a1", B, "b1"));
        c.turn("two", Map.of(C, "c2"));
        assertNull(c.changes.turn(1), "the change sets dropped turn 1");
        c.history.put(A, new AdeRewind.Version("a0", 1_015));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        String message = c.asked.get(0).message();
        assertTrue(message.contains(B + " — " + tr("ade.rewind.step.skipped", 1)), message);
        assertEquals("a0", c.files.get(A), "from Local History");
        assertEquals("b1", c.files.get(B), "no copy anywhere: left, and said");
    }

    @Test
    void aBusyChatRefusesAndAsksNothing() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1"));
        c.model.add(new TranscriptEvent.Busy(true));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        assertEquals(List.of(tr("ade.rewind.busy")), c.said);
        assertTrue(c.asked.isEmpty());
        assertEquals("a1", c.files.get(A));
        assertFalse(c.book.mark(1).rewound());
    }

    @Test
    void aTurnThatStartsWhileTheQuestionIsUpRefusesTheRewind() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1"));
        c.whileAsking = () -> c.model.add(new TranscriptEvent.Busy(true));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        assertEquals(List.of(tr("ade.rewind.busy")), c.said);
        assertEquals("a1", c.files.get(A));
        assertNull(c.refilled);
    }

    @Test
    void noChangesUntilTheQuestionIsAnsweredYes() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1"));
        c.answer = false;
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        assertEquals(1, c.asked.size());
        assertEquals("a1", c.files.get(A));
        assertTrue(c.rewinds().isEmpty());
        assertNull(c.refilled, "the composer is left alone");
        assertFalse(c.book.mark(1).rewound());
    }

    @Test
    void aPromptWithNoRecordOrRewoundAlreadyIsRefused() throws Exception {
        Chat c = chat();
        c.model.add(new TranscriptEvent.UserPrompt("from before the chat was opened here", null, true));
        c.turn("one", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        assertEquals(List.of(tr("ade.rewind.unknown", 1)), c.said);

        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 2));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 2));
        assertEquals(tr("ade.rewind.already", 2), c.said.get(c.said.size() - 1));
        assertEquals(1, c.asked.size(), "asked once");
    }

    @Test
    void aFileChangedWhileTheQuestionWasUpIsNotOverwritten() throws Exception {
        Chat c = chat();
        c.turn("one", Map.of(A, "a1", B, "b1"));
        c.whileAsking = () -> c.files.put(A, "typed while asked");
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));

        assertEquals("typed while asked", c.files.get(A), "put back only while it holds what was shown");
        assertEquals("b0", c.files.get(B));
        assertTrue(c.said.get(c.said.size() - 1).contains("A.java changed since"), c.said.toString());
        // ADE full review 2026-12-10, W9: only what landed counts. The turn is not marked rewound, so the file that
        // did not go back can be tried again; the agent is told what did.
        assertEquals(tr("ade.rewind.partial", 1, 1, "A.java changed since"), c.said.get(c.said.size() - 1));
        assertFalse(c.book.mark(1).rewound(), "a partial rewind leaves the turn rewindable");
        assertEquals(List.of(), c.rewinds(), "not marked rewound in the transcript either");
        assertNull(c.refilled, "the prompt stays until the rewind is whole");
        assertEquals(tr("ade.rewind.agent.put", tr("ade.rewind.agent.turn", 1), 1, B.toString()), c.note);

        c.whileAsking = null;
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        assertEquals(2, c.asked.size(), "asked again");
        assertEquals("a0", c.files.get(A), "the retry puts back the file that failed");
        assertEquals("b0", c.files.get(B), "and leaves the one already back");
        assertTrue(c.book.mark(1).rewound(), "now the turn is rewound");
        assertEquals(1, c.rewinds().size());
    }

    @Test
    void localHistoryPicksTheCopyTakenAsTheTurnFirstWroteElseTheNewestBefore() {
        HistoryRevision old = rev(100);
        HistoryRevision newer = rev(400);
        HistoryRevision during = rev(1_005);
        HistoryRevision laterDuring = rev(1_008);
        HistoryRevision after = rev(2_000);
        assertSame(during, AdeRewind.pick(List.of(old, laterDuring, during, after), 1_000, 1_010));
        assertSame(newer, AdeRewind.pick(List.of(old, newer, after), 1_000, 1_010));
        assertNull(AdeRewind.pick(List.of(after), 1_000, 1_010));
    }

    private static HistoryRevision rev(long at) {
        return new HistoryRevision(A.toString(), at, 1, "sha" + at, HistoryRevision.REASON_AGENT);
    }

    /** A Claude Code chat (G6): its agent can be rewound too, and the question offers that first. */
    static final class ConversationChat extends Chat {
        AdeRewind.@Nullable Scope scope = AdeRewind.Scope.FILES_AND_CONVERSATION;
        final List<Confirm.Choice> scopes = new ArrayList<>();
        final List<Integer> conversationRewinds = new ArrayList<>();
        CompletableFuture<Boolean> conversation = CompletableFuture.completedFuture(true);

        @Override
        public boolean rewindsConversation() {
            return true;
        }

        @Override
        public AdeRewind.@Nullable Scope askScope(Confirm.Choice question) {
            scopes.add(question);
            filesWhenAsked = new LinkedHashMap<>(files);
            return scope;
        }

        @Override
        public CompletableFuture<Boolean> rewindConversation(int turn) {
            conversationRewinds.add(turn);
            return conversation;
        }

        List<String> lines() {
            return model.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.Line)
                    .map(e -> ((TranscriptEvent.Line) e).text())
                    .toList();
        }
    }

    private static ConversationChat conversationChat() {
        ConversationChat c = new ConversationChat();
        c.files.put(A, "a0");
        c.files.put(B, "b0");
        return c;
    }

    @Test
    void filesAndConversationIsTheFirstAnswerAndRewindsTheAgentToo() throws Exception {
        ConversationChat c = conversationChat();
        c.turn("Fix A", Map.of(A, "a1"));
        c.turn("Fix B", Map.of(B, "b1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 2));
        FxTestSupport.drainFx();

        assertTrue(c.asked.isEmpty(), "asked as a choice, not a yes or no");
        assertEquals(1, c.scopes.size());
        Confirm.Choice q = c.scopes.getFirst();
        assertEquals(
                List.of(tr("ade.rewind.scope.conversation"), tr("ade.rewind.scope.files")),
                q.answers(),
                "Files and Conversation first: the default");
        assertTrue(q.message().contains(tr("ade.rewind.scope.explain")), q.message());
        assertFalse(q.message().contains(tr("ade.rewind.context")), "not the Files only words: " + q.message());
        assertEquals("b1", c.filesWhenAsked.get(B), "nothing changed before the answer");

        assertEquals("b0", c.files.get(B));
        assertEquals("a1", c.files.get(A), "turn 1 is not rewound");
        assertEquals(List.of(2), c.conversationRewinds);
        assertEquals("Fix B", c.refilled);
        assertNull(c.note, "the agent forgets the turn: it needs no note of what was put back");
        assertTrue(
                c.lines().contains(tr("ade.rewind.conversation.done")),
                c.lines().toString());
    }

    @Test
    void filesOnlyLeavesTheAgentsConversationAndTellsItWhatWasPutBack() throws Exception {
        ConversationChat c = conversationChat();
        c.scope = AdeRewind.Scope.FILES;
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        FxTestSupport.drainFx();

        assertEquals("a0", c.files.get(A));
        assertTrue(c.conversationRewinds.isEmpty());
        assertEquals(tr("ade.rewind.agent.put", tr("ade.rewind.agent.turn", 1), 1, A.toString()), c.note);
    }

    @Test
    void aCancelledChoiceRewindsNothing() throws Exception {
        ConversationChat c = conversationChat();
        c.scope = null;
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        FxTestSupport.drainFx();

        assertEquals("a1", c.files.get(A));
        assertTrue(c.conversationRewinds.isEmpty());
        assertTrue(c.rewinds().isEmpty());
    }

    @Test
    void aConversationTheAgentCannotRewindFallsBackToTheNote() throws Exception {
        ConversationChat c = conversationChat();
        c.conversation = CompletableFuture.failedFuture(new java.io.IOException("the CLI did not start"));
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        FxTestSupport.awaitFxCondition(() -> c.note != null, "the note");

        assertEquals("a0", c.files.get(A), "the files are back all the same");
        assertEquals(tr("ade.rewind.agent.put", tr("ade.rewind.agent.turn", 1), 1, A.toString()), c.note);
        assertTrue(
                c.lines().contains(tr("ade.rewind.conversation.failed", "the CLI did not start")),
                c.lines().toString());
    }

    @Test
    void aReleasedSessionsConversationIsRewoundAsItResumes() throws Exception {
        ConversationChat c = conversationChat();
        c.conversation = CompletableFuture.completedFuture(false);
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rewind(c, 1));
        FxTestSupport.awaitFxCondition(
                () -> c.lines().contains(tr("ade.rewind.conversation.pending")), "the pending line");
        assertNull(c.note);
    }
}
