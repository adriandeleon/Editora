package com.editora.agent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AcpClient} over an {@link InProcessAcpTransport}: the agent that runs inside the editor must look to the
 * client exactly like a child process. The session tests run the same {@link FakeAcpAgent} scenario over both
 * transports, so a difference between them fails here rather than in the panel.
 */
class InProcessAcpTransportTest {

    /** Records what the client hands its host. */
    static final class RecordingHost implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<String> reads = new CopyOnWriteArrayList<>();
        final CompletableFuture<Integer> exit = new CompletableFuture<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
        }

        @Override
        public void onExit(int code) {
            exit.complete(code);
        }

        @Override
        public String readTextFile(String path, Integer line, Integer limit) {
            reads.add(path);
            return "file text";
        }

        @Override
        public void writeTextFile(String path, String content) {}

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            return CompletableFuture.completedFuture(null);
        }

        /** The streamed assistant text, in order. */
        String messageText() {
            StringBuilder sb = new StringBuilder();
            for (AcpJson.Update u : updates) {
                if (u.kind() == AcpJson.UpdateKind.AGENT_MESSAGE) {
                    sb.append(u.text());
                }
            }
            return sb.toString();
        }
    }

    static Stream<Arguments> transports() {
        BiFunction<String, Path, AcpTransport> inProcess =
                (scenario, dir) -> new InProcessAcpTransport("fake", FakeAcpAgent.server(scenario));
        BiFunction<String, Path, AcpTransport> process =
                (scenario, dir) -> new ProcessAcpTransport(FakeAcpAgent.command(scenario), java.util.Map.of());
        return Stream.of(Arguments.of("in-process", inProcess), Arguments.of("process", process));
    }

    private static AcpClient started(AcpTransport transport, Path dir, AcpClient.Host host) throws Exception {
        AcpClient client = new AcpClient(transport, dir, host);
        assertTrue(client.start(), "the agent did not start");
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("transports")
    void aTurnStreamsTheSameOverEitherTransport(
            String name, BiFunction<String, Path, AcpTransport> transport, @TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpClient client = started(transport.apply("ok", dir), dir, host);
        try {
            AcpJson.SessionInfo session = client.newSession(dir).get(30, TimeUnit.SECONDS);
            assertEquals("sess-1", session.sessionId());
            assertEquals("m1", session.currentModelId());

            // #stream also sends blank, unparseable and unsolicited lines the client must shrug off.
            assertEquals(
                    "end_turn", client.prompt(session.sessionId(), "#stream").get(30, TimeUnit.SECONDS));
            assertEquals("Hello, world. Done.", host.messageText());
            List<AcpJson.UpdateKind> kinds = new ArrayList<>();
            host.updates.forEach(u -> kinds.add(u.kind()));
            assertTrue(kinds.contains(AcpJson.UpdateKind.TOOL_CALL), "tool call row: " + kinds);
            assertTrue(kinds.contains(AcpJson.UpdateKind.PLAN), "plan: " + kinds);
        } finally {
            client.dispose();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("transports")
    void theAgentsFileReadsReachTheHostConfinedToTheSessionFolder(
            String name, BiFunction<String, Path, AcpTransport> transport, @TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.txt"), "on disk");
        RecordingHost host = new RecordingHost();
        AcpClient client = started(transport.apply("ok", dir), dir, host);
        try {
            String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(session, "#read a.txt").get(30, TimeUnit.SECONDS));
            // One read, of that file. Compared as files, not spellings: the agent process names it from its own
            // working directory, which the OS resolves (macOS: /private/var for /var; Windows: the long name for
            // RUNNER~1), and the host matches buffers by canonical path anyway.
            assertEquals(1, host.reads.size(), host.reads.toString());
            assertEquals(
                    dir.resolve("a.txt").toRealPath(),
                    Path.of(host.reads.get(0)).toRealPath());
            assertTrue(host.messageText().contains("file text"), host.messageText());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aCancelEndsTheTurn(@TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpClient client = started(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            CompletableFuture<String> turn = client.prompt(session, "#hang");
            Await.until(() -> host.messageText().equals("working"), "the turn to start");
            client.cancel(session);
            assertEquals("cancelled", turn.get(30, TimeUnit.SECONDS));
        } finally {
            client.dispose();
        }
    }

    /**
     * Once the agent's exit status is known it no longer runs: the client reports the exit as soon as its stream
     * ends, and asks {@code isAlive} right after (CI, PR #2404: {@link #anAgentThatFailsEndsLikeACrashedProcess} saw
     * status 1 reported while the agent still said it ran, three runs in a row). The status was set, the stream
     * closed, and only then the agent marked ended. A watcher spinning on both through each end sees them disagree
     * there; never once they agree by construction.
     */
    @Test
    void anAgentWhoseExitStatusIsKnownNoLongerRuns(@TempDir Path dir) throws Exception {
        int disagreed = 0;
        for (int i = 0; i < 200; i++) {
            AcpTransport.Connection c = new InProcessAcpTransport("dies", (in, out, cwd) -> {
                        throw new IllegalStateException("agent failed on purpose");
                    })
                    .open(dir);
            while (!c.ended().isDone()) {
                int code = c.exitCode(); // first the status, then whether it runs: a known status means it ended
                if (code != -1 && c.isAlive()) {
                    disagreed++;
                }
            }
            assertFalse(c.isAlive());
            assertEquals(1, c.exitCode());
        }
        assertEquals(0, disagreed, "times an agent with a known exit status still said it ran");
    }

    @Test
    void anAgentThatFailsEndsLikeACrashedProcess(@TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpClient client = started(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            CompletableFuture<String> turn = client.prompt(session, "#die");
            assertEquals(1, host.exit.get(30, TimeUnit.SECONDS), "a thrown agent reports status 1");
            assertThrows(ExecutionException.class, () -> turn.get(30, TimeUnit.SECONDS), "the turn fails");
            assertFalse(client.isAlive());
            client.ended().get(30, TimeUnit.SECONDS);
        } finally {
            client.dispose();
        }
    }

    @Test
    void anAgentThatStopsByItselfReportsACleanExit(@TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpClient client = new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.server("exit")), dir, host);
        try {
            assertTrue(client.start());
            assertEquals(0, host.exit.get(30, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class, () -> client.initialize().get(30, TimeUnit.SECONDS));
        } finally {
            client.dispose();
        }
    }

    /**
     * An in-process agent closes its output before it marks itself ended, so for a moment its connection still says it
     * is alive after the client's reader has failed what was pending and reported the exit. A request made in that
     * moment was written and then waited for good: {@code anAgentThatStopsByItselfReportsACleanExit} timed out in a
     * full verify (2026-12-12). This connection stays "alive" for ever after its output ends, to hold that moment open.
     */
    @Test
    void aRequestMadeAfterTheAgentsOutputEndedFailsInsteadOfWaiting(@TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpTransport stillAlive = new AcpTransport() {
            @Override
            public AcpTransport.Connection open(Path cwd) {
                return new AcpTransport.Connection() {
                    @Override
                    public java.io.InputStream input() {
                        return java.io.InputStream.nullInputStream(); // the output has ended
                    }

                    @Override
                    public java.io.OutputStream output() {
                        return java.io.OutputStream.nullOutputStream(); // writes still go somewhere
                    }

                    @Override
                    public boolean isAlive() {
                        return true;
                    }

                    @Override
                    public int exitCode() {
                        return 0;
                    }

                    @Override
                    public void kill() {}

                    @Override
                    public CompletableFuture<Void> ended() {
                        return new CompletableFuture<>();
                    }
                };
            }

            @Override
            public String describe() {
                return "still alive";
            }
        };
        AcpClient client = new AcpClient(stillAlive, dir, host);
        try {
            assertTrue(client.start());
            assertEquals(0, host.exit.get(30, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class, () -> client.initialize().get(30, TimeUnit.SECONDS));
        } finally {
            client.dispose();
        }
    }

    /** Stop and New Chat dispose a client mid-turn: the agent must end, and the host must not hear an "exit". */
    @Test
    void disposeStopsTheAgentWithoutReportingAnExit(@TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpClient client = started(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
        CompletableFuture<String> turn = client.prompt(session, "#hang");
        Await.until(() -> host.messageText().equals("working"), "the turn to start");

        client.dispose();

        client.ended().get(30, TimeUnit.SECONDS);
        assertFalse(client.isAlive());
        assertThrows(ExecutionException.class, () -> turn.get(30, TimeUnit.SECONDS), "the open turn fails");
        assertFalse(host.exit.isDone(), "a disposed agent is not reported as exited");
    }

    /** {@code start} on a client whose agent is running keeps that agent rather than opening another. */
    @Test
    void startKeepsALiveAgent(@TempDir Path dir) throws Exception {
        RecordingHost host = new RecordingHost();
        AcpClient client = started(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            client.newSession(dir).get(30, TimeUnit.SECONDS);
            assertTrue(client.start(), "a live agent is kept");
            assertTrue(client.isAlive());
        } finally {
            client.dispose();
        }
    }
}
