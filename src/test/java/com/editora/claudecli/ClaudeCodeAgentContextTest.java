package com.editora.claudecli;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The context window of a Claude Code CLI chat (docs/ade-sessions.md, "Context and usage"): the agent asks the CLI
 * how full it is ({@code get_context_usage}) when the chat starts and after each turn, and sends the window's size and
 * its parts as a {@code usage_update}; the usage updates during a turn carry that size, so the composer's ring fills.
 * Before this, the CLI's usage updates had no size and the ring stayed empty.
 */
class ClaudeCodeAgentContextTest {

    @TempDir
    Path dir;

    /** The ADE's session: keeps the usage updates. */
    static final class Host implements AcpClient.Host {
        final List<AcpJson.Usage> usages = new CopyOnWriteArrayList<>();
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
            Await.changed();
        }

        @Override
        public void onUsage(String sessionId, AcpJson.Usage usage) {
            usages.add(usage);
            Await.changed();
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws Exception {
            return Files.readString(Path.of(path));
        }

        @Override
        public void writeTextFile(String path, @Nullable String content) {
            throw new UnsupportedOperationException("the CLI writes files itself");
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            return CompletableFuture.completedFuture("allow_once");
        }

        List<AcpJson.Usage> broken() {
            return usages.stream().filter(u -> !u.parts().isEmpty()).toList();
        }
    }

    private final Host host = new Host();

    private AcpClient start(String fixture) throws Exception {
        ClaudeCodeAgent.Starter starter = (argv, folder) -> {
            if (argv.contains("auth")) {
                return new ProcessBuilder(FakeClaudeCli.command(fixture, "auth", "true"))
                        .directory(folder.toFile())
                        .start();
            }
            return new ProcessBuilder(FakeClaudeCli.command(
                            fixture, argv.subList(1, argv.size()).toArray(String[]::new)))
                    .directory(folder.toFile())
                    .start();
        };
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> Path.of("claude"), List.of(), "", file -> null, file -> {}, starter, false, null);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport(
                        "claude-cli", ClaudeCodeAgent.server(config, new ClaudePlanUsage(java.time.Clock.systemUTC()))),
                dir,
                host);
        assertTrue(client.start());
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    @Test
    void aNewChatSaysWhatFillsItsContextBeforeItsFirstPrompt() throws Exception {
        AcpClient client = start("context.jsonl");
        try {
            client.newSession(dir).get(60, TimeUnit.SECONDS);
            Await.until(() -> !host.broken().isEmpty(), "the context's parts at the chat's start");
            AcpJson.Usage first = host.broken().getFirst();
            assertEquals(1_000_000, first.size());
            assertEquals(3809 + 23167 + 9302 + 6579 + 1549, first.used());
            assertEquals(
                    List.of(
                            "system_prompt",
                            "system_tools",
                            "system_tools_deferred",
                            "memory_files",
                            "skills",
                            "messages",
                            "autocompact_buffer",
                            "free_space"),
                    first.parts().stream().map(AcpJson.ContextPart::id).toList());
            assertEquals(AcpJson.ContextPart.DEFERRED, first.parts().get(2).kind());
            assertEquals("Memory files", first.parts().get(3).name());
            assertEquals(9302, first.parts().get(3).tokens());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aTurnsUsageCarriesTheWindowAndItsEndSaysTheContextAgain() throws Exception {
        AcpClient client = start("context.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            Await.until(() -> !host.broken().isEmpty(), "the context's parts at the chat's start");
            assertEquals(
                    "end_turn",
                    client.prompt(sid, "Say hello", List.of(), UUID.randomUUID().toString())
                            .get(60, TimeUnit.SECONDS));
            Await.until(() -> host.broken().size() == 2, "the context's parts after the turn");
            List<AcpJson.Usage> during =
                    host.usages.stream().filter(u -> u.parts().isEmpty()).toList();
            assertTrue(!during.isEmpty(), "the turn's own usage update");
            during.forEach(u -> assertEquals(1_000_000, u.size(), "the window the chat's start said"));
            AcpJson.Usage after = host.broken().getLast();
            assertEquals(3809 + 23167 + 9302 + 6579 + 1641, after.used());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aCliThatDoesNotAnswerTheAskStillRunsItsTurns() throws Exception {
        AcpClient client = start("text.jsonl"); // recorded without the ask: the fake leaves it unanswered
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals(
                    "end_turn",
                    client.prompt(sid, "Say hello", List.of(), UUID.randomUUID().toString())
                            .get(60, TimeUnit.SECONDS));
            Path asked = dir.resolve(FakeClaudeCli.CONTEXT_ASKED);
            Await.until(() -> Files.exists(asked) && lines(asked) == 2, "the ask at the start and after the turn");
            assertTrue(host.broken().isEmpty());
            host.usages.forEach(u -> assertEquals(0, u.size(), "no window said: none sent"));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aCompactionIsTheTranscriptsCompactedMarkAndTheContextIsAskedAgainAtOnce() throws Exception {
        // H9: the CLI's compact_boundary (compact.jsonl: /compact recorded against fakeapi.py) is Editora's
        // _editora_compacted update, and the CLI is asked how full the context is as it comes, not at the turn's end.
        AcpClient client = start("compact.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals(
                    "end_turn",
                    client.prompt(
                                    sid,
                                    "Reply with exactly: hi",
                                    List.of(),
                                    UUID.randomUUID().toString())
                            .get(60, TimeUnit.SECONDS));
            assertTrue(
                    host.updates.stream().noneMatch(u -> u.kind() == AcpJson.UpdateKind.COMPACTED),
                    "no compaction before one");
            Path asked = dir.resolve(FakeClaudeCli.CONTEXT_ASKED);
            Await.until(() -> Files.exists(asked) && lines(asked) == 2, "the ask at the start and after the turn");
            client.prompt(sid, "/compact", List.of(), UUID.randomUUID().toString())
                    .get(60, TimeUnit.SECONDS);
            List<AcpJson.Update> compacted = host.updates.stream()
                    .filter(u -> u.kind() == AcpJson.UpdateKind.COMPACTED)
                    .toList();
            assertEquals(1, compacted.size(), "one mark: " + host.updates);
            assertEquals(
                    new AcpJson.Compacted("manual", 70),
                    AcpJson.Compacted.of(compacted.getFirst().text()));
            Await.until(() -> lines(asked) == 4, "asked as the compaction came, and again as the turn ended");
        } finally {
            client.dispose();
        }
    }

    private static long lines(Path file) {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8).stream()
                    .filter(l -> !l.isBlank())
                    .count();
        } catch (java.io.IOException e) {
            return -1;
        }
    }
}
