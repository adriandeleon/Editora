package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.agent.FakeAcpAgent;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two chats live at once in one window (ADE milestone M1b): each runs its own agent and session, shows only its own
 * replies, keeps its own record of what its agent read, and ends on its own; the window's end ends both.
 */
@Tag("fx")
class AgentTwoSessionsFxTest {

    private static final long WAIT_SECONDS = 30;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AgentCoordinator coordinator() {
        Host host = new Host();
        host.settings.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        return new AgentCoordinator(host, new AgentPermissionFxTest.Ops());
    }

    /** Everything {@code transcript} has of the agent's replies, joined. FX thread. */
    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    @Test
    void twoChatsInOneWindowRunSideBySideAndEachShowsOnlyItsOwnReplies() throws Exception {
        AgentCoordinator coordinator = coordinator();
        try {
            AgentSession first = coordinator.session();
            AgentSession second = FxTestSupport.callOnFx(coordinator::startSession);
            CompletableFuture<String> one =
                    FxTestSupport.callOnFx(() -> first.send("one", "first chat #echo", List.of()));
            CompletableFuture<String> two =
                    FxTestSupport.callOnFx(() -> second.send("two", "second chat #echo", List.of()));
            assertEquals("end_turn", one.get(WAIT_SECONDS, TimeUnit.SECONDS));
            assertEquals("end_turn", two.get(WAIT_SECONDS, TimeUnit.SECONDS));

            FxTestSupport.awaitFxCondition(
                    () -> replies(first.transcript()).contains("PROMPT[[first chat #echo]]")
                            && replies(second.transcript()).contains("PROMPT[[second chat #echo]]"),
                    "each chat to show its own reply");
            FxTestSupport.runOnFx(() -> {
                assertFalse(replies(first.transcript()).contains("second chat"), "not the other chat's reply");
                assertFalse(replies(second.transcript()).contains("first chat"), "not the other chat's reply");
                assertTrue(first.isLive() && second.isLive(), "both sessions are live at once");
                assertNotNull(first.sessionId());
                assertNotEquals(
                        first.folder(),
                        second.folder(),
                        "two agents, each in its own private folder (the fake numbers its sessions per process)");
            });

            FxTestSupport.runOnFx(first::dispose); // New Session in one chat
            FxTestSupport.runOnFx(() -> {
                assertFalse(first.hasClient(), "that chat's agent is stopped");
                assertTrue(second.isLive(), "the other chat's goes on");
            });
            CompletableFuture<String> again =
                    FxTestSupport.callOnFx(() -> second.send("two", "still here #echo", List.of()));
            assertEquals("end_turn", again.get(WAIT_SECONDS, TimeUnit.SECONDS));
        } finally {
            FxTestSupport.runOnFx(coordinator::shutdown);
        }
        FxTestSupport.runOnFx(
                () -> assertFalse(coordinator.session().hasClient(), "the window's end ends its own chat"));
    }

    @Test
    void theWindowsEndEndsTheOtherChatsToo() throws Exception {
        AgentCoordinator coordinator = coordinator();
        AgentSession other = FxTestSupport.callOnFx(coordinator::startSession);
        CompletableFuture<String> turn = FxTestSupport.callOnFx(() -> other.send("x", "hi #echo", List.of()));
        assertEquals("end_turn", turn.get(WAIT_SECONDS, TimeUnit.SECONDS));
        Path folder = FxTestSupport.callOnFx(other::folder);
        assertNotNull(folder);

        FxTestSupport.runOnFx(coordinator::shutdown);

        FxTestSupport.runOnFx(() -> assertFalse(other.hasClient(), "its agent is stopped"));
        Await.until(() -> !Files.exists(folder), "its private folder is deleted once its agent ended");
    }

    @Test
    void eachChatKeepsItsOwnRecordOfWhatItsAgentRead(@TempDir Path dir) throws Exception {
        AgentCoordinator coordinator = coordinator();
        try {
            AgentSession first = coordinator.session();
            AgentSession second = FxTestSupport.callOnFx(coordinator::startSession);
            Path file = Files.writeString(dir.resolve("notes.txt"), "v1\n");

            assertEquals("v1\n", first.readTextFile(file.toString(), null, null));
            Files.writeString(file, "v2\n"); // changed since the first chat's agent read it
            assertEquals("v2\n", second.readTextFile(file.toString(), null, null));

            second.writeTextFile(file.toString(), "by the second\n"); // it read what is there: allowed
            assertEquals("by the second\n", Files.readString(file));

            IOException refused = assertThrows(
                    IOException.class,
                    () -> first.writeTextFile(file.toString(), "by the first\n"),
                    "the first chat's agent never saw the text it would replace");
            assertTrue(refused.getMessage().contains("changed after you last read it"), refused.getMessage());
            assertEquals("by the second\n", Files.readString(file), "left untouched");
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
