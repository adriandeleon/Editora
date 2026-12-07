package com.editora.claudecli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Claude Code CLI agent end to end, the way the AI Agent panel drives it: {@link AcpClient} over an
 * {@link InProcessAcpTransport} to a {@link ClaudeCodeAgent}, whose {@code claude} is {@link FakeClaudeCli} replaying
 * a session recorded from the real program.
 */
class ClaudeCodeAgentTest {

    @TempDir
    Path dir;

    private final ObjectMapper m = new ObjectMapper();

    static final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<AcpJson.PermissionRequest> requests = new CopyOnWriteArrayList<>();
        /** The option the user picks when asked. */
        volatile String answer = "allow_once";

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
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
            return CompletableFuture.completedFuture(answer);
        }

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            requests.add(request);
            return requestPermission(request.title(), request.options());
        }

        /** The model/mode selectors as the agent last reported them. */
        volatile AcpJson.@Nullable SessionInfo config;

        @Override
        public void onSessionConfig(String sessionId, AcpJson.SessionInfo info) {
            config = info;
            Await.changed();
        }

        String text(AcpJson.UpdateKind kind) {
            StringBuilder sb = new StringBuilder();
            updates.stream().filter(u -> u.kind() == kind).forEach(u -> sb.append(u.text()));
            return sb.toString();
        }
    }

    private final Host host = new Host();
    private final List<Path> beforeWrites = new CopyOnWriteArrayList<>();

    /** An agent whose {@code claude} replays {@code fixture}; the auth check says {@code loggedIn}. */
    private AcpClient start(String fixture, boolean found, boolean loggedIn, ClaudeCodeAgent.BeforeWrite before)
            throws Exception {
        ClaudeCodeAgent.Starter starter = (argv, folder) -> {
            List<String> cmd = argv.contains("auth")
                    ? FakeClaudeCli.command(fixture, "auth", String.valueOf(loggedIn))
                    : FakeClaudeCli.command(
                            fixture, argv.subList(1, argv.size()).toArray(String[]::new));
            return new ProcessBuilder(cmd).directory(folder.toFile()).start();
        };
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> found ? Path.of("claude") : null, List.of(), "", before, starter, false);
        AcpClient client =
                new AcpClient(new InProcessAcpTransport("claude-cli", ClaudeCodeAgent.server(config)), dir, host);
        assertTrue(client.start());
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    private AcpClient start(String fixture) throws Exception {
        return start(fixture, true, true, file -> {
            beforeWrites.add(file);
            return null;
        });
    }

    /** The lines the fake CLI read from the agent. */
    private List<JsonNode> received() throws IOException {
        List<JsonNode> out = new ArrayList<>();
        Path file = dir.resolve(FakeClaudeCli.RECEIVED);
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                out.add(m.readTree(line));
            }
        }
        return out;
    }

    private String argv() throws IOException {
        return Files.readString(dir.resolve(FakeClaudeCli.ARGV), StandardCharsets.UTF_8);
    }

    @Test
    void aChatStartsTheCliAndStreamsItsAnswer() throws Exception {
        AcpClient client = start("text.jsonl");
        try {
            AcpJson.SessionInfo session = client.newSession(dir).get(60, TimeUnit.SECONDS);
            String sid = session.sessionId();
            assertNotNull(sid);
            assertEquals("default", session.currentModelId());
            assertTrue(session.models().size() > 1, "the CLI's models are the model picker's");
            assertEquals("ask", session.currentModeId(), "a chat starts asking, as Claude Code does");

            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));
            assertEquals("Hello from Claude", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));

            List<JsonNode> got = received();
            assertEquals(
                    "initialize", got.get(0).path("request").path("subtype").asText());
            assertEquals(
                    ClaudeStream.BEFORE_WRITE_HOOK,
                    got.get(0)
                            .path("request")
                            .path("hooks")
                            .path("PreToolUse")
                            .get(0)
                            .path("hookCallbackIds")
                            .get(0)
                            .asText());
            assertEquals("user", got.get(1).path("type").asText());
            assertEquals(
                    "Hi",
                    got.get(1)
                            .path("message")
                            .path("content")
                            .get(0)
                            .path("text")
                            .asText());
            String args = argv();
            assertTrue(args.contains("--session-id\n" + sid + "\n"), args);
            assertTrue(args.contains("--permission-mode\ndefault\n"), args);
        } finally {
            client.dispose();
        }
    }

    @Test
    void autoIsOfferedAndTheChatRunsInIt() throws Exception {
        // the switch, its answer and the status line are shaped after the real CLI's (2.1.332), recorded by hand
        AcpClient client = start("auto.jsonl");
        try {
            AcpJson.SessionInfo session = client.newSession(dir).get(60, TimeUnit.SECONDS);
            String sid = session.sessionId();
            assertTrue(
                    session.modes().stream()
                            .anyMatch(mo -> mo.id().equals("auto") && mo.name().equals("Auto")),
                    "Auto is in the mode list, as in Claude Code Desktop: " + session.modes());

            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));
            assertTrue(askedFor("auto"), "the CLI is asked for Auto");
            assertEquals("auto", modeOf(host), "the CLI's init says auto: the selector stays on Auto");
        } finally {
            client.dispose();
        }
    }

    @Test
    void aCliThatTakesAnotherModeThanAutoMovesTheSelector() throws Exception {
        // the CLI answers the switch with the mode it took: here not Auto (the plan or the model has none)
        AcpClient client = start("auto-fallback.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));
            Await.until(() -> "edit".equals(modeOf(host)), "the selector follows the CLI to Edit");
        } finally {
            client.dispose();
        }
    }

    @Test
    void aSwitchToAutoTheCliRefusesLeavesTheModeItHad() throws Exception {
        // the refusal at the end of this fixture is written by hand: the rest was recorded from the real program
        AcpClient client = start("auto-refused.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));

            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            Await.until(() -> askedFor("auto"), "the CLI is asked for Auto");
            Await.until(() -> "ask".equals(modeOf(host)), "the selector goes back to Ask");
        } finally {
            client.dispose();
        }
    }

    /** Whether the agent asked the CLI to switch to {@code cliMode}. */
    private boolean askedFor(String cliMode) {
        try {
            return received().stream()
                    .anyMatch(l -> l.path("request").path("subtype").asText().equals("set_permission_mode")
                            && l.path("request").path("mode").asText().equals(cliMode));
        } catch (IOException e) {
            return false; // the fake is still writing it
        }
    }

    private static @Nullable String modeOf(Host host) {
        AcpJson.SessionInfo config = host.config;
        return config == null ? null : config.currentModeId();
    }

    @Test
    void aFileTheCliNamesUnderTheFoldersRealPathIsNamedUnderTheFolder() {
        Path folder = Path.of(java.io.File.separator + "var", "proj").toAbsolutePath();
        Path real = Path.of(java.io.File.separator + "private", "var", "proj").toAbsolutePath();
        assertEquals(
                folder.resolve("src").resolve("a.txt"),
                ClaudeCodeAgent.local(
                        folder, real, real.resolve("src").resolve("a.txt").toString()));
        assertEquals(folder.resolve("b.txt"), ClaudeCodeAgent.local(folder, real, "b.txt"));
        Path elsewhere = Path.of(java.io.File.separator + "etc", "hosts").toAbsolutePath();
        assertEquals(elsewhere, ClaudeCodeAgent.local(folder, real, elsewhere.toString()));
    }

    @Test
    void anEditKeepsACopyFirstAndAsksThePanel() throws Exception {
        Files.writeString(dir.resolve("note.txt"), "hello world\n");
        AcpClient client = start("edit-ask.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Edit it").get(60, TimeUnit.SECONDS));

            assertEquals(List.of(dir.resolve("note.txt").toAbsolutePath().normalize()), beforeWrites);
            assertEquals(1, host.requests.size());
            AcpJson.PermissionRequest asked = host.requests.get(0);
            assertTrue(asked.title().startsWith("Edit "), asked.title());
            assertTrue(asked.title().endsWith("note.txt"), asked.title());
            assertNotNull(asked.toolCall());
            assertEquals("edit", asked.toolCall().kind());
            assertFalse(asked.toolCall().diffs().isEmpty(), "the card shows what the edit will change");

            List<JsonNode> answers = received().stream()
                    .filter(n -> n.path("type").asText().equals("control_response"))
                    .toList();
            assertEquals(2, answers.size());
            assertTrue(answers.get(0)
                    .path("response")
                    .path("response")
                    .path("continue")
                    .asBoolean());
            assertEquals(
                    "allow",
                    answers.get(1)
                            .path("response")
                            .path("response")
                            .path("behavior")
                            .asText());
            assertTrue(host.updates.stream()
                    .anyMatch(u ->
                            u.kind() == AcpJson.UpdateKind.TOOL_CALL && u.text().contains("note.txt")));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aRejectedEditIsDeniedToTheCli() throws Exception {
        host.answer = "reject_once";
        AcpClient client = start("edit-ask.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, "Edit it").get(60, TimeUnit.SECONDS);
            JsonNode denied = received().stream()
                    .filter(n -> n.path("response").path("response").has("behavior"))
                    .findFirst()
                    .orElseThrow();
            assertEquals(
                    "deny",
                    denied.path("response").path("response").path("behavior").asText());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aWriteWithoutACopyIsRefusedByTheHook() throws Exception {
        AcpClient client = start("write-accept.jsonl", true, true, file -> "Refused: no copy of " + file);
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, "Write it").get(60, TimeUnit.SECONDS);
            JsonNode hook = received().stream()
                    .filter(n -> n.path("type").asText().equals("control_response"))
                    .findFirst()
                    .orElseThrow()
                    .path("response")
                    .path("response");
            assertEquals(
                    "deny",
                    hook.path("hookSpecificOutput").path("permissionDecision").asText());
            assertTrue(hook.path("hookSpecificOutput")
                    .path("permissionDecisionReason")
                    .asText()
                    .contains("new.txt"));
        } finally {
            client.dispose();
        }
    }

    @Test
    void stopInterruptsTheCliAndTheTurnEndsCancelled() throws Exception {
        AcpClient client = start("interrupt.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            CompletableFuture<String> turn = client.prompt(sid, "Count");
            Await.until(() -> !host.text(AcpJson.UpdateKind.AGENT_MESSAGE).isEmpty(), "the first streamed text");
            client.cancel(sid);
            assertEquals("cancelled", turn.get(60, TimeUnit.SECONDS));
            assertTrue(received().stream()
                    .anyMatch(n -> n.path("request").path("subtype").asText().equals("interrupt")));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aMissingProgramSaysHowToGetIt() throws Exception {
        AcpClient client = start("text.jsonl", false, true, file -> null);
        try {
            ExecutionException e = assertThrows(
                    ExecutionException.class, () -> client.newSession(dir).get(60, TimeUnit.SECONDS));
            assertTrue(String.valueOf(e.getCause().getMessage()).contains(tr("agent.claudeCli.notFound")));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aSignedOutCliSaysToSignInBeforeTheChatStarts() throws Exception {
        AcpClient client = start("text.jsonl", true, false, file -> null);
        try {
            ExecutionException e = assertThrows(
                    ExecutionException.class, () -> client.newSession(dir).get(60, TimeUnit.SECONDS));
            assertTrue(String.valueOf(e.getCause().getMessage()).contains(tr("agent.claudeCli.signedOut")));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aTurnThatFindsTheCliSignedOutSaysToSignIn() throws Exception {
        AcpClient client = start("signed-out.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));
            assertEquals(tr("agent.claudeCli.signedOut"), host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
        } finally {
            client.dispose();
        }
    }

    @Test
    void editorasToolsAreOfferedAsAnMcpServerAndAResumedChatResumesTheCli() throws Exception {
        AcpClient client = start("text.jsonl");
        try {
            client.resumeSession(
                            "0f6d1c38-7a1e-4d4c-9a55-2f1d2b0c7e11",
                            dir,
                            List.of(new AcpJson.McpServer("editora", "editora", List.of("mcp"))))
                    .get(60, TimeUnit.SECONDS);
            String args = argv();
            assertTrue(args.contains("--resume\n0f6d1c38-7a1e-4d4c-9a55-2f1d2b0c7e11\n"), args);
            String[] lines = args.split("\n");
            Path mcp = null;
            for (int i = 0; i < lines.length - 1; i++) {
                if (lines[i].equals("--mcp-config")) {
                    mcp = Path.of(lines[i + 1]);
                }
            }
            assertNotNull(mcp, args);
            JsonNode servers = m.readTree(Files.readString(mcp)).path("mcpServers");
            assertEquals("editora", servers.path("editora").path("command").asText());
            assertEquals("mcp", servers.path("editora").path("args").get(0).asText());
            client.dispose();
            Path file = mcp;
            Await.until(() -> !Files.exists(file), "the MCP config file is deleted with the agent");
        } finally {
            client.dispose();
        }
    }
}
