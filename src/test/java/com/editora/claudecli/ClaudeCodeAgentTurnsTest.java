package com.editora.claudecli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A prompt sent during a turn (G4), a rewind of the conversation and a fork (G6) through {@link ClaudeCodeAgent}, end
 * to end as the ADE drives them: {@link AcpClient} over an {@link InProcessAcpTransport}, with {@link FakeClaudeCli}
 * replaying sessions recorded from the real program (CLI 2.1.332, {@code --replay-user-messages}):
 * {@code steer.jsonl}, a message written while a Bash step ran, taken into the same turn (one result names both
 * messages); {@code steer-queued.jsonl}, a message written while the final text streamed, run by the CLI as a turn of
 * its own (two results).
 */
class ClaudeCodeAgentTurnsTest {

    @TempDir
    Path dir;

    private final ObjectMapper m = new ObjectMapper();

    /** The ADE's session: keeps the updates. */
    static final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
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

        boolean has(AcpJson.UpdateKind kind) {
            return updates.stream().anyMatch(u -> u.kind() == kind);
        }

        String text(AcpJson.UpdateKind kind) {
            StringBuilder sb = new StringBuilder();
            updates.stream().filter(u -> u.kind() == kind).forEach(u -> sb.append(u.text()));
            return sb.toString();
        }

        List<String> marks() {
            return updates.stream()
                    .filter(u -> u.kind() == AcpJson.UpdateKind.MESSAGE_MARK)
                    .map(AcpJson.Update::text)
                    .toList();
        }
    }

    private final Host host = new Host();
    private @Nullable ClaudeTranscript kept;

    /** An agent whose {@code claude} replays {@code fixture} in {@code folder}. */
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
                () -> Path.of("claude"), List.of(), "", file -> null, file -> {}, starter, false, kept);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport(
                        "claude-cli", ClaudeCodeAgent.server(config, new ClaudePlanUsage(java.time.Clock.systemUTC()))),
                dir,
                host);
        assertTrue(client.start());
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    private List<JsonNode> received(Path folder) throws IOException {
        Path file = folder.resolve(FakeClaudeCli.RECEIVED);
        List<JsonNode> out = new ArrayList<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                out.add(m.readTree(line));
            }
        }
        return out;
    }

    /** The user messages the fake CLI read, in order. */
    private List<JsonNode> userLines(Path folder) throws IOException {
        return received(folder).stream()
                .filter(n -> n.path("type").asText().equals("user"))
                .toList();
    }

    /** The command lines the fake CLI was started with for a chat, one per start. */
    private List<String> starts(Path folder) throws IOException {
        String all = Files.readString(folder.resolve(FakeClaudeCli.ARGV), StandardCharsets.UTF_8);
        List<String> out = new ArrayList<>();
        StringBuilder one = new StringBuilder();
        for (String line : all.split("\n")) {
            if (line.endsWith(".jsonl") && !one.isEmpty()) {
                out.add(one.toString());
                one.setLength(0);
            }
            one.append(line).append('\n');
        }
        out.add(one.toString());
        out.removeIf(start -> !start.contains("stream-json")); // the sign-in checks
        return out;
    }

    private static String textOf(JsonNode userLine) {
        return userLine.path("message").path("content").get(0).path("text").asText();
    }

    @Test
    void theAgentSaysItSteersRewindsAndForks() throws Exception {
        AcpClient client = start("text.jsonl");
        try {
            assertTrue(client.steers());
            assertTrue(client.rewindsConversation());
            assertTrue(client.forks());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aMessageSentDuringAStepIsWrittenAtOnceAndTheTurnEndsOnceItIsAnswered() throws Exception {
        AcpClient client = start("steer.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            String first = UUID.randomUUID().toString();
            CompletableFuture<String> turn = client.prompt(sid, "Run sleep 8, then reply APPLE.", List.of(), first);
            Await.until(() -> host.has(AcpJson.UpdateKind.TOOL_CALL), "the Bash step");
            String during = UUID.randomUUID().toString();
            client.steer(sid, "Also add the word BANANA to your reply.", List.of(), during)
                    .get(30, TimeUnit.SECONDS);

            assertEquals("end_turn", turn.get(60, TimeUnit.SECONDS));
            List<JsonNode> users = userLines(dir);
            assertEquals(2, users.size(), "the prompt, then the message written during the turn: " + users);
            assertEquals(first, users.get(0).path("uuid").asText(), "the CLI keeps the prompt under the ADE's uuid");
            assertEquals(during, users.get(1).path("uuid").asText());
            assertEquals("Also add the word BANANA to your reply.", textOf(users.get(1)));
            assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("APPLE BANANA"));
            List<String> marks = host.marks();
            assertTrue(
                    marks.contains("dc4c6361-095b-454a-b571-dc1b15b7438c"),
                    "the tool-use message is named, where a rewind may resume: " + marks);
            assertTrue(marks.contains("ea493301-8b09-4db4-b0d0-11fe35584104"), "and the reply: " + marks);
        } finally {
            client.dispose();
        }
    }

    @Test
    void aMessageTheCliRunsAsATurnOfItsOwnKeepsThePromptsTurnOpenUntilItIsAnswered() throws Exception {
        AcpClient client = start("steer-queued.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            CompletableFuture<String> turn = client.prompt(
                    sid, "Write a story.", List.of(), UUID.randomUUID().toString());
            Await.until(() -> host.has(AcpJson.UpdateKind.AGENT_MESSAGE), "the story streams");
            String during = UUID.randomUUID().toString();
            client.steer(sid, "After the story, add the line THE END.", List.of(), during)
                    .get(30, TimeUnit.SECONDS);

            assertEquals("end_turn", turn.get(60, TimeUnit.SECONDS));
            // Two results came: the turn ended with the second, so both replies were shown in it.
            assertEquals(
                    2,
                    host.marks().stream()
                            .filter(id -> id.equals("a5286de3-3bdb-4db4-ac7d-a79ba9e07fd8")
                                    || id.equals("2f76efa5-51d5-45d4-9e93-eba0d2106c55"))
                            .count(),
                    "both replies are this turn's: " + host.marks());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aMessageWithNoTurnRunningIsRefused() throws Exception {
        AcpClient client = start("text.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            ExecutionException e = assertThrows(
                    ExecutionException.class,
                    () -> client.steer(sid, "late", List.of(), UUID.randomUUID().toString())
                            .get(30, TimeUnit.SECONDS));
            assertTrue(String.valueOf(e.getCause().getMessage()).contains("No turn"), e.toString());
            assertTrue(userLines(dir).isEmpty(), "nothing reached the CLI");
        } finally {
            client.dispose();
        }
    }

    @Test
    void aRewindRestartsTheCliAtTheMessageBeforeTheRewoundPrompt() throws Exception {
        kept = new ClaudeTranscript(dir.resolve("transcripts"), m);
        AcpClient client = start("text.jsonl");
        String sid;
        String prompt = UUID.randomUUID().toString();
        String at = UUID.randomUUID().toString();
        try {
            sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals(
                    "end_turn",
                    client.prompt(sid, "Say hello", List.of(), prompt).get(60, TimeUnit.SECONDS));
            client.rewindConversation(sid, new AcpClient.ConversationRewind(at, prompt))
                    .get(60, TimeUnit.SECONDS);

            List<String> starts = starts(dir);
            assertEquals(2, starts.size(), "the CLI was started again: " + starts);
            String again = starts.get(1);
            assertTrue(again.contains("--resume\n" + sid + "\n--resume-session-at\n" + at + "\n"), again);
            assertFalse(again.contains("--resume-drops-turn"), "a rewind may drop several turns: " + again);
            assertTrue(again.contains("--replay-user-messages\n"), again);
        } finally {
            client.dispose();
        }
        // Reopened, the chat shows no rewound prompt, and its CLI still resumes at the message until a prompt goes.
        host.updates.clear();
        AcpClient reopened = start("text.jsonl");
        try {
            reopened.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            assertEquals("", host.text(AcpJson.UpdateKind.USER_MESSAGE), "the rewound prompt is not shown again");
            String last = starts(dir).getLast();
            assertTrue(last.contains("--resume-session-at\n" + at + "\n"), last);
        } finally {
            reopened.dispose();
        }
    }

    @Test
    void aRewindToBeforeTheFirstPromptStartsANewCliSession() throws Exception {
        kept = new ClaudeTranscript(dir.resolve("transcripts"), m);
        AcpClient client = start("text.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            String prompt = UUID.randomUUID().toString();
            assertEquals(
                    "end_turn",
                    client.prompt(sid, "Say hello", List.of(), prompt).get(60, TimeUnit.SECONDS));
            client.rewindConversation(sid, new AcpClient.ConversationRewind(null, prompt))
                    .get(60, TimeUnit.SECONDS);
            String again = starts(dir).getLast();
            assertFalse(again.contains("--resume"), again);
            String[] args = again.split("\n");
            String session = null;
            for (int i = 0; i < args.length - 1; i++) {
                if (args[i].equals("--session-id")) {
                    session = args[i + 1];
                }
            }
            assertNotEquals(sid, session, "the old session still holds the rewound turns: " + again);
        } finally {
            client.dispose();
        }
    }

    @Test
    void aRewindWhileATurnRunsIsRefused() throws Exception {
        AcpClient client = start("steer.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            CompletableFuture<String> turn = client.prompt(
                    sid, "Run sleep 8", List.of(), UUID.randomUUID().toString());
            Await.until(() -> host.has(AcpJson.UpdateKind.TOOL_CALL), "the Bash step");
            ExecutionException e = assertThrows(
                    ExecutionException.class,
                    () -> client.rewindConversation(
                                    sid,
                                    new AcpClient.ConversationRewind(
                                            UUID.randomUUID().toString(), null))
                            .get(30, TimeUnit.SECONDS));
            assertTrue(String.valueOf(e.getCause().getMessage()).contains("turn is running"), e.toString());
            assertEquals(1, starts(dir).size(), "the CLI was not restarted");
            client.steer(
                            sid,
                            "Also add the word BANANA to your reply.",
                            List.of(),
                            UUID.randomUUID().toString())
                    .get(30, TimeUnit.SECONDS); // the recorded session goes on to its end
            assertEquals("end_turn", turn.get(60, TimeUnit.SECONDS));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aReleasedChatRewoundAsItResumesResumesAtTheMessage() throws Exception {
        kept = new ClaudeTranscript(dir.resolve("transcripts"), m);
        String sid;
        String prompt = UUID.randomUUID().toString();
        AcpClient first = start("text.jsonl");
        try {
            sid = first.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals(
                    "end_turn",
                    first.prompt(sid, "Say hello", List.of(), prompt).get(60, TimeUnit.SECONDS));
        } finally {
            first.dispose();
        }
        host.updates.clear();
        String at = UUID.randomUUID().toString();
        AcpClient again = start("text.jsonl");
        try {
            again.resumeSession(sid, dir, List.of(), List.of(), new AcpClient.ConversationRewind(at, prompt))
                    .get(60, TimeUnit.SECONDS);
            assertEquals("", host.text(AcpJson.UpdateKind.USER_MESSAGE), "the replay leaves the rewound prompt out");
            String last = starts(dir).getLast();
            assertTrue(last.contains("--resume\n" + sid + "\n--resume-session-at\n" + at + "\n"), last);
        } finally {
            again.dispose();
        }
    }

    @Test
    void aForkStartsTheChildCliAsACopyOfTheParentsSessionInItsOwnFolder() throws Exception {
        kept = new ClaudeTranscript(dir.resolve("transcripts"), m);
        Path parentFolder = Files.createDirectories(dir.resolve("parent"));
        Path childFolder = Files.createDirectories(dir.resolve("child"));
        AcpClient client = start("text.jsonl");
        try {
            String parent =
                    client.newSession(parentFolder).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(parent, "Say hello").get(60, TimeUnit.SECONDS));
            String child = client.newSession(childFolder, List.of(), List.of(), parent)
                    .get(60, TimeUnit.SECONDS)
                    .sessionId();
            String argv = starts(childFolder).getLast();
            assertTrue(
                    argv.contains("--resume\n" + parent + "\n--fork-session\n--session-id\n" + child + "\n"),
                    "the child's own session, copied from the parent's: " + argv);
        } finally {
            client.dispose();
        }
    }

    /** Fork from here (H10): the copy ends at the message the fork names, not where the parent is now. */
    @Test
    void aForkAtAMessageCopiesTheParentOnlyUpToIt() throws Exception {
        kept = new ClaudeTranscript(dir.resolve("transcripts"), m);
        Path parentFolder = Files.createDirectories(dir.resolve("parent"));
        Path childFolder = Files.createDirectories(dir.resolve("child"));
        AcpClient client = start("text.jsonl");
        try {
            String parent =
                    client.newSession(parentFolder).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(parent, "Say hello").get(60, TimeUnit.SECONDS));
            String at = "33333333-3333-3333-3333-333333333333";
            String child = client.newSession(childFolder, List.of(), List.of(), parent, at)
                    .get(60, TimeUnit.SECONDS)
                    .sessionId();
            String argv = starts(childFolder).getLast();
            assertTrue(argv.contains("--resume\n" + parent + "\n"), argv);
            assertTrue(argv.contains("--fork-session\n--session-id\n" + child + "\n"), argv);
            assertTrue(argv.contains("--resume-session-at\n" + at + "\n"), "copied up to the message: " + argv);

            ExecutionException e = assertThrows(
                    ExecutionException.class,
                    () -> client.newSession(childFolder, List.of(), List.of(), parent, "not-a-message")
                            .get(60, TimeUnit.SECONDS));
            assertTrue(String.valueOf(e.getCause().getMessage()).contains("Not a message id"), e.toString());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aForkOfANotAnIdIsRefused() throws Exception {
        AcpClient client = start("text.jsonl");
        try {
            ExecutionException e = assertThrows(
                    ExecutionException.class,
                    () -> client.newSession(dir, List.of(), List.of(), "../../etc")
                            .get(60, TimeUnit.SECONDS));
            assertTrue(String.valueOf(e.getCause().getMessage()).contains("Not a session id"), e.toString());
        } finally {
            client.dispose();
        }
    }
}
