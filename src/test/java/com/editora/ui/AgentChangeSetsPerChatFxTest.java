package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.editora.agent.FakeAcpAgent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each chat keeps its own turn change sets (ADE milestone M5, docs/subsystems/ai.md "Change sets per chat"): what one
 * chat's agent wrote is in that chat's turns only, and undoing a turn in one chat leaves the other chat's files and
 * turns alone.
 */
@Tag("fx")
class AgentChangeSetsPerChatFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void answerAgain() {
        Confirm.answerWith(null);
    }

    @Test
    void twoChatsKeepSeparateChangeSetsAndUndoInOneLeavesTheOtherAlone() throws Exception {
        Host host = new Host();
        host.settings.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        AgentCoordinator coordinator = new AgentCoordinator(host, new AgentPermissionFxTest.Ops());
        try {
            AgentSession first = FxTestSupport.callOnFx(coordinator::startSession);
            AgentSession second = FxTestSupport.callOnFx(coordinator::startSession);
            Path a = Files.writeString(dir.resolve("a.txt"), "a0\n");
            Path b = Files.writeString(dir.resolve("b.txt"), "b0\n");

            FxTestSupport.runOnFx(() -> {
                first.beginTurn();
                second.beginTurn();
            });
            first.readTextFile(a.toString(), null, null);
            first.writeTextFile(a.toString(), "by the first\n");
            second.readTextFile(b.toString(), null, null);
            second.writeTextFile(b.toString(), "by the second\n");
            AgentChangeSets.Turn firstTurn = FxTestSupport.callOnFx(first::endTurn);
            AgentChangeSets.Turn secondTurn = FxTestSupport.callOnFx(second::endTurn);
            assertNotNull(firstTurn);
            assertNotNull(secondTurn);

            AgentChangeSets mine = first.changes();
            AgentChangeSets theirs = second.changes();
            assertNotNull(mine);
            assertNotNull(theirs);
            assertNotSame(mine, theirs, "each chat has its own change sets");
            FxTestSupport.runOnFx(() -> {
                assertEquals(Set.of(a), mine.sinceReview().keySet());
                assertEquals(Set.of(b), theirs.sinceReview().keySet());
                assertEquals(1, mine.turns().size());
                assertEquals(1, theirs.turns().size());
            });

            // Undo the first chat's turn (yes to the question): only its file goes back.
            List<Confirm.Question> asked = new ArrayList<>();
            Confirm.answerWith(q -> {
                asked.add(q);
                return true;
            });
            List<String> status = new ArrayList<>();
            FxTestSupport.runOnFx(() -> AdeTurnActions.revert(first, firstTurn, null, status::add));
            FxTestSupport.awaitFxCondition(() -> !status.isEmpty(), "the undo to finish");
            assertEquals(1, asked.size(), "Undo asks first");
            // ADE review round 2, D4: the put-back writes a closed file to disk, so "nothing is saved" was not true.
            assertEquals(
                    tr("ade.turn.revertConfirm", firstTurn.agent(), 1),
                    asked.getFirst().message(),
                    "the question says a closed file is written, with a Local History copy");
            assertEquals(List.of(tr("ade.turn.reverted", 1)), status, "and so does the status");
            assertEquals("a0\n", Files.readString(a));
            assertEquals("by the second\n", Files.readString(b), "the other chat's file is left alone");
            FxTestSupport.runOnFx(() -> {
                assertEquals(Set.of(b), theirs.sinceReview().keySet(), "and its turn too");
                assertEquals(1, theirs.turns().size());
            });

            // Keep All in the second chat: its change is reviewed; the first chat's record is untouched by it.
            List<String> kept = new ArrayList<>();
            FxTestSupport.runOnFx(() -> AdeTurnActions.keep(second, secondTurn, kept::add));
            FxTestSupport.awaitFxCondition(() -> !kept.isEmpty(), "the keep to finish");
            FxTestSupport.runOnFx(() -> {
                assertEquals("by the second\n", theirs.sinceReview().get(b), "reviewed as it is now");
                assertEquals(Set.of(a), mine.sinceReview().keySet());
                assertEquals("a0\n", mine.sinceReview().get(a), "the other chat's review is its own");
            });
        } finally {
            FxTestSupport.runOnFx(coordinator::shutdown);
        }
    }

    @Test
    void anUndoThatCannotPutAFileBackSaysWhichFile() throws Exception {
        // ADE review round 2, D2: a file the Undo could not write was dropped from the status, which read as done.
        Host host = new Host();
        host.settings.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        AgentCoordinator coordinator = new AgentCoordinator(host, new AgentPermissionFxTest.Ops());
        Path locked = Files.createDirectories(dir.resolve("locked"));
        Path b = locked.resolve("b.txt");
        try {
            AgentSession chat = FxTestSupport.callOnFx(coordinator::startSession);
            Path a = Files.writeString(dir.resolve("a.txt"), "a0\n");
            Files.writeString(b, "b0\n");
            FxTestSupport.runOnFx(chat::beginTurn);
            chat.readTextFile(a.toString(), null, null);
            chat.writeTextFile(a.toString(), "a1\n");
            chat.readTextFile(b.toString(), null, null);
            chat.writeTextFile(b.toString(), "b1\n");
            AgentChangeSets.Turn turn = FxTestSupport.callOnFx(chat::endTurn);
            assertNotNull(turn);
            assertTrue(b.toFile().setWritable(false) && locked.toFile().setWritable(false), "made read-only");

            Confirm.answerWith(q -> true);
            List<String> status = new ArrayList<>();
            FxTestSupport.runOnFx(() -> AdeTurnActions.revert(chat, turn, null, status::add));
            FxTestSupport.awaitFxCondition(() -> !status.isEmpty(), "the undo to finish");
            assertEquals("a0\n", Files.readString(a));
            assertEquals("b1\n", Files.readString(b), "not put back");
            assertTrue(status.getFirst().contains("b.txt"), "the status names the file left as it was: " + status);
        } finally {
            locked.toFile().setWritable(true);
            b.toFile().setWritable(true);
            FxTestSupport.runOnFx(coordinator::shutdown);
        }
    }

    @Test
    void theIdePanelsChatKeepsTheWindowsChangeRecord() throws Exception {
        AgentChangeSets window = new AgentChangeSets(System::currentTimeMillis);
        Host host = new Host();
        host.settings.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        AgentCoordinator coordinator = new AgentCoordinator(host, new AgentPermissionFxTest.Ops() {
            @Override
            public AgentChangeSets agentChanges() {
                return window;
            }
        });
        try {
            AgentSession panel = coordinator.session();
            AgentSession other = FxTestSupport.callOnFx(coordinator::startSession);
            assertTrue(panel.changes() == window, "the IDE panel shares the window's record (MCP, gutter review)");
            assertNotSame(window, other.changes(), "another chat has its own");
        } finally {
            FxTestSupport.runOnFx(coordinator::shutdown);
        }
    }

    private static final class Host extends CoordinatorHostStub {
        final com.editora.config.Settings settings = new com.editora.config.Settings();

        @Override
        public com.editora.config.Settings settings() {
            return settings;
        }
    }
}
