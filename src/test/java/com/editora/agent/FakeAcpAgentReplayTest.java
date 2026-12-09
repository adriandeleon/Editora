package com.editora.agent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FakeAcpAgent}'s {@code replay} scenario, which the screenshot harness's ADE pictures run on: each prompt
 * plays the fixture's turn it names, an edit goes through the editor's read and write, and an approval waits for
 * the editor's answer before the turn goes on.
 */
class FakeAcpAgentReplayTest {

    /** Records what the agent asks of the editor. */
    static final class Host implements AcpClient.Host {
        final StringBuilder text = new StringBuilder();
        final Map<String, String> files = new ConcurrentHashMap<>();
        final List<String> asked = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            if (update.kind() == AcpJson.UpdateKind.AGENT_MESSAGE) {
                synchronized (text) {
                    text.append(update.text());
                }
            }
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, Integer line, Integer limit) throws Exception {
            return files.containsKey(path) ? files.get(path) : Files.readString(Path.of(path));
        }

        @Override
        public void writeTextFile(String path, String content) {
            files.put(path, content);
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            asked.add(title);
            return CompletableFuture.completedFuture(options.getFirst().optionId());
        }

        String text() {
            synchronized (text) {
                return text.toString();
            }
        }
    }

    @Test
    void eachPromptPlaysItsTurnWithItsEditsAndQuestions(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\ntwo\nthree\n");
        Path fixture = Files.writeString(dir.resolve("turns.jsonl"), """
                // a comment, then a blank line

                {"turn": "fix the file"}
                {"update": {"sessionUpdate": "agent_message_chunk", "content": {"type": "text", "text": "Fixing. "}}}
                {"edit": "a.txt", "replace": [["two", "TWO"], ["three", "3"]]}
                {"ask": {"toolCall": {"toolCallId": "x", "title": "Run the tests", "kind": "execute"}, \
                "options": [{"optionId": "ok", "name": "Allow", "kind": "allow_once"}]}}
                {"update": {"sessionUpdate": "agent_message_chunk", "content": {"type": "text", "text": "Done."}}}
                {"turn": "explain"}
                {"update": {"sessionUpdate": "agent_message_chunk", "content": {"type": "text", "text": "Because."}}}
                """);
        Host host = new Host();
        AcpClient client =
                new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.replayServer(fixture)), dir, host);
        assertTrue(client.start(), "the agent did not start");
        try {
            client.initialize().get(30, TimeUnit.SECONDS);
            String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();

            assertEquals(
                    "end_turn", client.prompt(session, "Please fix the file").get(30, TimeUnit.SECONDS));
            assertEquals("Fixing. Done.", host.text());
            assertEquals(
                    Map.of(file.toAbsolutePath().normalize().toString(), "one\nTWO\n3\n"),
                    host.files,
                    "one write, both replacements made, the path in the session's folder");
            assertEquals(List.of("Run the tests"), host.asked);

            assertEquals("end_turn", client.prompt(session, "Now explain").get(30, TimeUnit.SECONDS));
            assertEquals("Fixing. Done.Because.", host.text());
            assertEquals("end_turn", client.prompt(session, "no turn says this").get(30, TimeUnit.SECONDS));
            assertEquals("Fixing. Done.Because.", host.text(), "a prompt no turn names ends at once");
        } finally {
            client.dispose();
        }
    }
}
