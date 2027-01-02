package com.editora.claudecli;

import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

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
import static org.junit.jupiter.api.Assertions.assertNull;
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

        /** The mode of each selectors report, answers and updates alike, in the order the client applied them. */
        final List<String> modes = new CopyOnWriteArrayList<>();

        @Override
        public void onSessionConfig(String sessionId, AcpJson.SessionInfo info) {
            config = info;
            modes.add(String.valueOf(info.currentModeId()));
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
    private final List<Path> afterWrites = new CopyOnWriteArrayList<>();
    private ClaudeTranscript transcripts;

    /** Where the agents this test starts send the CLI's plan limits: this test's own, never the process's. */
    private final ClaudePlanUsage planUsage = new ClaudePlanUsage(java.time.Clock.systemUTC());

    /** Which of Editora's tools Editora asks about itself, for the agents this test starts ({@code editoraAsks}). */
    private java.util.function.BiPredicate<String, JsonNode> editoraAsks = (tool, input) -> false;

    /** The {@code agentPreferEditoraTools} setting the agents this test starts are made with. */
    private boolean preferTools;

    /** An agent whose {@code claude} replays {@code fixture}; the auth check says {@code loggedIn}. */
    private AcpClient start(String fixture, boolean found, boolean loggedIn, ClaudeCodeAgent.BeforeWrite before)
            throws Exception {
        return start(fixture, found, loggedIn, before, UnaryOperator.identity());
    }

    /** As above, with each chat's {@code claude} process (not the auth check's) passed through {@code chat}. */
    private AcpClient start(
            String fixture,
            boolean found,
            boolean loggedIn,
            ClaudeCodeAgent.BeforeWrite before,
            UnaryOperator<Process> chat)
            throws Exception {
        ClaudeCodeAgent.Starter starter = (argv, folder) -> {
            if (argv.contains("auth")) {
                return new ProcessBuilder(FakeClaudeCli.command(fixture, "auth", String.valueOf(loggedIn)))
                        .directory(folder.toFile())
                        .start();
            }
            List<String> cmd =
                    FakeClaudeCli.command(fixture, argv.subList(1, argv.size()).toArray(String[]::new));
            return chat.apply(new ProcessBuilder(cmd).directory(folder.toFile()).start());
        };
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> found ? Path.of("claude") : null,
                List.of(),
                "",
                before,
                afterWrites::add,
                starter,
                false,
                transcripts,
                preferTools,
                null,
                editoraAsks);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport("claude-cli", ClaudeCodeAgent.server(config, planUsage)), dir, host);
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
            assertTrue(client.acceptsImages(), "the composer may attach images");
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
    void theCliPlanLimitsReachThePlanUsageStore() throws Exception {
        assertNull(planUsage.latest());
        AcpClient client = start("rate-limit.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));
            ClaudePlanUsage.Snapshot s = planUsage.latest();
            assertNotNull(s, "the turn's rate_limit_event was taken in");
            assertEquals("allowed_warning", s.status());
            assertEquals(
                    List.of(ClaudePlanUsage.FIVE_HOUR, ClaudePlanUsage.SEVEN_DAY),
                    s.windows().stream().map(ClaudePlanUsage.Window::id).toList());
            ClaudePlanUsage.Window week = s.window(ClaudePlanUsage.SEVEN_DAY);
            assertNotNull(week);
            assertEquals(0.91, week.used(), 1e-9);
            assertTrue(week.warning());
            assertEquals("Hello from Claude", host.text(AcpJson.UpdateKind.AGENT_MESSAGE), "the turn is unchanged");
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

    /**
     * The flake of 2026-12-11: under load the selector stayed on Auto after the CLI refused it. The switch is
     * answered with the selectors (Auto), and the refusal sends an update (back to Ask); the refusal, read on the CLI's
     * output thread, wrote its update before the answer was written, and the answer then put the selector back on
     * Auto. Here the CLI's refusal is always read before the switch is answered ({@link RefusalReadFirst}), and the
     * answer must still come first, the update after it.
     */
    @Test
    void aRefusalReadBeforeTheSwitchIsAnsweredStillComesAfterTheAnswer() throws Exception {
        List<RefusalReadFirst> clis = new CopyOnWriteArrayList<>();
        AcpClient client = start("auto-refused.jsonl", true, true, file -> null, p -> {
            RefusalReadFirst cli = new RefusalReadFirst(p);
            clis.add(cli);
            return cli;
        });
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Hi").get(60, TimeUnit.SECONDS));
            int before = host.modes.size();

            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            assertEquals(1, clis.size());
            assertTrue(clis.get(0).refusalRead, "the refusal was read before the switch was answered");
            Await.until(() -> host.modes.size() >= before + 2, "the answer and the refusal's update");
            assertEquals(
                    List.of("auto", "ask"),
                    host.modes.subList(before, before + 2),
                    "the answer says Auto, then the refusal's update puts the selector back on Ask");
            assertEquals("ask", modeOf(host));
        } finally {
            client.dispose();
        }
    }

    /**
     * A chat's {@code claude} whose input holds the agent's {@code set_permission_mode} request, once written, until
     * the agent has read the CLI's answer to it (its output reader comes back for more after a whole line), so the
     * answer is handled before the agent goes on from sending the request.
     */
    private static final class RefusalReadFirst extends Process {
        private final Process p;
        private final CountDownLatch answerRead = new CountDownLatch(1);
        private volatile boolean waiting;
        private volatile boolean lineRead;
        /** Whether the answer was read while the request was held (false: the hold timed out). */
        volatile boolean refusalRead;

        private final OutputStream in;
        private final InputStream out;

        RefusalReadFirst(Process p) {
            this.p = p;
            this.in = new OutputStream() {
                private final ByteArrayOutputStream line = new ByteArrayOutputStream();

                @Override
                public void write(int b) {
                    line.write(b);
                }

                @Override
                public void write(byte[] b, int off, int len) {
                    line.write(b, off, len);
                }

                @Override
                public void flush() throws IOException {
                    boolean hold = line.toString(StandardCharsets.UTF_8).contains("\"set_permission_mode\"");
                    lineRead = false;
                    waiting = hold;
                    p.getOutputStream().write(line.toByteArray());
                    line.reset();
                    p.getOutputStream().flush();
                    if (hold) {
                        try {
                            refusalRead = answerRead.await(30, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                }

                @Override
                public void close() throws IOException {
                    flush();
                    p.getOutputStream().close();
                }
            };
            this.out = new FilterInputStream(p.getInputStream()) {
                @Override
                public int read() throws IOException {
                    comingBack();
                    int b = super.read();
                    if (waiting && b == '\n') {
                        lineRead = true;
                    }
                    return b;
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    comingBack();
                    int n = super.read(b, off, len);
                    for (int i = 0; waiting && i < n; i++) {
                        if (b[off + i] == '\n') {
                            lineRead = true;
                        }
                    }
                    return n;
                }
            };
        }

        /** The reader asks for more after reading the answer's line: that line has been handled. */
        private void comingBack() {
            if (waiting && lineRead) {
                waiting = false;
                answerRead.countDown();
            }
        }

        @Override
        public OutputStream getOutputStream() {
            return in;
        }

        @Override
        public InputStream getInputStream() {
            return out;
        }

        @Override
        public InputStream getErrorStream() {
            return p.getErrorStream();
        }

        @Override
        public int waitFor() throws InterruptedException {
            return p.waitFor();
        }

        @Override
        public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
            return p.waitFor(timeout, unit);
        }

        @Override
        public int exitValue() {
            return p.exitValue();
        }

        @Override
        public void destroy() {
            p.destroy();
        }

        @Override
        public Process destroyForcibly() {
            p.destroyForcibly();
            return this;
        }

        @Override
        public boolean isAlive() {
            return p.isAlive();
        }

        @Override
        public long pid() {
            return p.pid();
        }

        @Override
        public ProcessHandle toHandle() {
            return p.toHandle();
        }

        @Override
        public ProcessHandle.Info info() {
            return p.info();
        }

        @Override
        public Stream<ProcessHandle> children() {
            return p.children();
        }

        @Override
        public Stream<ProcessHandle> descendants() {
            return p.descendants();
        }

        @Override
        public CompletableFuture<Process> onExit() {
            return p.onExit().thenApply(ended -> this);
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
    void aPromptsImagesGoToTheCliAsImageBlocks() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        JsonNode prompt = m.readTree("""
                [{"type":"text","text":"What is this?"},
                 {"type":"image","mimeType":"image/png","data":"iVBORw0=","uri":"file:///p/shot.png"},
                 {"type":"resource","resource":{"uri":"file:///p/a.txt","text":"hello"}},
                 {"type":"image","mimeType":"image/tiff","data":"AAAA","uri":"file:///p/scan.tiff"}]""");
        JsonNode content = ClaudeCodeAgent.promptContent(m, prompt);
        assertEquals(3, content.size(), content.toString());
        assertEquals("What is this?", content.get(0).path("text").asText());
        JsonNode image = content.get(1);
        assertEquals("image", image.path("type").asText());
        assertEquals("base64", image.path("source").path("type").asText());
        assertEquals("image/png", image.path("source").path("media_type").asText());
        assertEquals("iVBORw0=", image.path("source").path("data").asText());
        String rest = content.get(2).path("text").asText();
        assertTrue(rest.startsWith("<attached uri=\"file:///p/a.txt\">"), rest);
        assertTrue(rest.endsWith("[attached: file:///p/scan.tiff]"), "a TIFF is named, not sent: " + rest);

        JsonNode message =
                m.readTree(ClaudeStream.userMessage(m, (com.fasterxml.jackson.databind.node.ArrayNode) content));
        assertEquals(content, message.path("message").path("content"));
        assertEquals(
                "text",
                ClaudeCodeAgent.promptContent(m, m.createArrayNode())
                        .get(0)
                        .path("type")
                        .asText());
    }

    @Test
    void theSignInCheckReadsClaudeAuthStatus() {
        for (boolean in : new boolean[] {true, false}) {
            ClaudeCodeAgent.Starter starter = (argv, folder) -> {
                assertEquals(List.of("claude", "auth", "status"), argv);
                return new ProcessBuilder(FakeClaudeCli.command("text.jsonl", "auth", String.valueOf(in)))
                        .directory(folder.toFile())
                        .start();
            };
            try (var readers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
                assertEquals(in, ClaudeCodeAgent.signedIn(starter, Path.of("claude"), dir, false, readers));
            }
        }
        ClaudeCodeAgent.Starter broken = (argv, folder) -> {
            throw new java.io.IOException("no such program");
        };
        try (var readers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            assertNull(ClaudeCodeAgent.signedIn(broken, Path.of("claude"), dir, false, readers));
        }
        assertNull(ClaudeCodeAgent.parseSignedIn("Not JSON"));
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
            assertEquals(beforeWrites, afterWrites, "the editor is told once the edit is done");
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

    /**
     * 2026-12-15: in an Ask chat, an edit_buffer while every agent edit needs approval was asked about twice: the CLI's
     * permission card, then Editora's diff card. The CLI's request is allowed without a card when Editora asks itself.
     */
    @Test
    void anEditoraToolEditoraAsksAboutItselfGetsNoSecondCard() throws Exception {
        Files.writeString(dir.resolve("note.txt"), "hello world\n");
        List<String> consulted = new CopyOnWriteArrayList<>();
        editoraAsks = (tool, input) ->
                consulted.add(tool + " " + input.path("new_string").asText()) && tool.equals("edit_buffer");
        AcpClient client = start("editora-edit-ask.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Edit it").get(60, TimeUnit.SECONDS));

            assertEquals(List.of("edit_buffer goodbye"), consulted, "asked with the call's own arguments");
            assertEquals(List.of(), host.requests, "no permission card: Editora's own card asks");
            JsonNode answer = received().stream()
                    .filter(n -> n.path("type").asText().equals("control_response"))
                    .reduce((a, b) -> b)
                    .orElseThrow();
            assertEquals(
                    "allow",
                    answer.path("response").path("response").path("behavior").asText());
        } finally {
            client.dispose();
        }
    }

    @Test
    void anEditoraToolEditoraDoesNotAskAboutStillGetsTheCard() throws Exception {
        Files.writeString(dir.resolve("note.txt"), "hello world\n");
        AcpClient client = start("editora-edit-ask.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Edit it").get(60, TimeUnit.SECONDS));
            assertEquals(1, host.requests.size(), "the setting is off: the CLI's card is the only one");
            assertEquals("editora: edit_buffer", host.requests.get(0).title());
        } finally {
            client.dispose();
        }
    }

    @Test
    void editoraToolNamesItsOwnToolsOnly() {
        assertEquals("edit_buffer", ClaudeCodeAgent.editoraTool("mcp__editora__edit_buffer"));
        assertNull(ClaudeCodeAgent.editoraTool("mcp__other__edit_buffer"));
        assertNull(ClaudeCodeAgent.editoraTool("mcp__editora__"));
        assertNull(ClaudeCodeAgent.editoraTool("Edit"));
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

    /** The outward hook's answer the fake CLI read (H5): the agent's reply to its {@code editora_outward} callback. */
    private JsonNode outwardHookAnswer() throws IOException {
        return received().stream()
                .filter(n -> n.path("type").asText().equals("control_response")
                        && n.path("response").path("request_id").asText().equals("outward-hook-1"))
                .findFirst()
                .orElseThrow()
                .path("response")
                .path("response");
    }

    /**
     * H5: in Auto mode, where the CLI asks nothing, a push to another branch than the chat's own is asked about first
     * through the Bash hook, as the chat's permission card; rejected, the hook denies it.
     */
    @Test
    void anOutwardCommandIsAskedInAutoModeAndARejectDeniesIt() throws Exception {
        AcpClient client = start("outward-auto.jsonl");
        String sid = null;
        try {
            sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            com.editora.agent.AgentOutward.watch(sid, new com.editora.agent.AgentOutward.Gate("agent/fix"));
            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            host.answer = "reject_once";
            assertEquals("end_turn", client.prompt(sid, "Push it to main").get(60, TimeUnit.SECONDS));
            AcpJson.PermissionRequest asked = host.requests.stream()
                    .filter(r -> r.toolCall() != null
                            && "git push origin HEAD:main".equals(r.toolCall().command()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no card for the push: " + host.requests));
            assertEquals("execute", asked.toolCall().kind());
            assertEquals(
                    List.of("allow_once", "reject_once"),
                    asked.options().stream().map(AcpJson.PermissionOption::kind).toList(),
                    "this once, never for the chat");
            JsonNode hook = outwardHookAnswer();
            assertEquals(
                    "deny",
                    hook.path("hookSpecificOutput").path("permissionDecision").asText());
            assertTrue(hook.path("hookSpecificOutput")
                    .path("permissionDecisionReason")
                    .asText()
                    .contains("git push origin HEAD:main"));
        } finally {
            if (sid != null) {
                com.editora.agent.AgentOutward.watch(sid, null);
            }
            client.dispose();
        }
    }

    /** H5: allowed on its card, the outward command runs without the CLI's own check (one card, not two). */
    @Test
    void anAllowedOutwardCommandRunsWithoutASecondCard() throws Exception {
        AcpClient client = start("outward-auto.jsonl");
        String sid = null;
        try {
            sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            com.editora.agent.AgentOutward.watch(sid, new com.editora.agent.AgentOutward.Gate("agent/fix"));
            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            host.answer = "allow_once";
            assertEquals("end_turn", client.prompt(sid, "Push it to main").get(60, TimeUnit.SECONDS));
            assertEquals(
                    "allow",
                    outwardHookAnswer()
                            .path("hookSpecificOutput")
                            .path("permissionDecision")
                            .asText());
        } finally {
            if (sid != null) {
                com.editora.agent.AgentOutward.watch(sid, null);
            }
            client.dispose();
        }
    }

    /** H5: a chat nobody watches (the IDE's panel) is not gated: the hook lets the CLI decide, unasked. */
    @Test
    void anUnwatchedChatIsNotAskedAboutOutwardCommands() throws Exception {
        AcpClient client = start("outward-auto.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            assertEquals("end_turn", client.prompt(sid, "Push it to main").get(60, TimeUnit.SECONDS));
            assertTrue(host.requests.isEmpty(), "nothing asked: " + host.requests);
            JsonNode hook = outwardHookAnswer();
            assertTrue(hook.path("continue").asBoolean());
            assertTrue(hook.path("hookSpecificOutput").isMissingNode());
        } finally {
            client.dispose();
        }
    }

    /** C9: what the chat's stage does not permit is denied with why, in Auto mode too, before any card. */
    @Test
    void aCommandTheChatsLimitsRefuseIsDeniedUnasked() throws Exception {
        assertDeniedByLimits("outward-auto.jsonl", com.editora.agent.AgentLimits.Tool.RUN);
    }

    /** C9: the web too, which neither of the other hooks is about. */
    @Test
    void aWebToolTheChatsLimitsRefuseIsDenied() throws Exception {
        assertDeniedByLimits("limits-auto.jsonl", com.editora.agent.AgentLimits.Tool.WEB);
    }

    private void assertDeniedByLimits(String script, com.editora.agent.AgentLimits.Tool refused) throws Exception {
        AcpClient client = start(script);
        String sid = null;
        try {
            sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            com.editora.agent.AgentOutward.watch(sid, new com.editora.agent.AgentOutward.Gate("agent/fix"));
            com.editora.agent.AgentLimits.hold(sid, (tool, file) -> tool == refused ? "Refused: not yet." : null);
            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            assertEquals("end_turn", client.prompt(sid, "Push it to main").get(60, TimeUnit.SECONDS));
            assertTrue(host.requests.isEmpty(), "nothing asked: " + host.requests);
            JsonNode hook = outwardHookAnswer().path("hookSpecificOutput");
            assertEquals("deny", hook.path("permissionDecision").asText());
            assertEquals(
                    "Refused: not yet.", hook.path("permissionDecisionReason").asText());
        } finally {
            if (sid != null) {
                com.editora.agent.AgentOutward.watch(sid, null);
                com.editora.agent.AgentLimits.hold(sid, null);
            }
            client.dispose();
        }
    }

    /** C11: a file left out of the chat's objective is not read, in Auto mode too. */
    @Test
    void aReadTheChatsLimitsRefuseIsDenied() throws Exception {
        AcpClient client = start("read-auto.jsonl");
        String sid = null;
        List<String> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        try {
            sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            com.editora.agent.AgentLimits.hold(sid, new com.editora.agent.AgentLimits.Rule() {
                @Override
                public String refusal(com.editora.agent.AgentLimits.Tool tool, Path file) {
                    return null;
                }

                @Override
                public String readRefusal(Path file) {
                    asked.add(String.valueOf(file.getFileName()));
                    return "Refused: left out.";
                }
            });
            client.setMode(sid, "auto").get(30, TimeUnit.SECONDS);
            assertEquals("end_turn", client.prompt(sid, "Read the keys").get(60, TimeUnit.SECONDS));
            JsonNode hook = outwardHookAnswer().path("hookSpecificOutput");
            assertEquals("deny", hook.path("permissionDecision").asText());
            assertEquals(
                    "Refused: left out.", hook.path("permissionDecisionReason").asText());
            assertEquals(List.of(".env"), asked);
        } finally {
            if (sid != null) {
                com.editora.agent.AgentLimits.hold(sid, null);
            }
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

    /**
     * G16 and G17: a session's extra folders reach the CLI as {@code --add-dir}, and its MCP servers are read
     * ({@code mcp_status}) and one turned off ({@code mcp_toggle}) through Editora's ACP extension methods.
     */
    @Test
    void extraFoldersAreAddDirsAndTheMcpServersAreReadAndToggled() throws Exception {
        Path other = Files.createDirectories(dir.resolve("other")).toAbsolutePath();
        AcpClient client = start("mcp.jsonl");
        try {
            String sid = client.newSession(dir, List.of(), List.of(other.toString(), "relative/not/taken"))
                    .get(60, TimeUnit.SECONDS)
                    .sessionId();
            String args = argv();
            assertTrue(args.contains("--add-dir\n" + other + "\n"), args);
            assertFalse(args.contains("relative/not/taken"), "only absolute folders: " + args);

            JsonNode status = client.mcpStatus(sid).get(30, TimeUnit.SECONDS);
            assertEquals(3, status.path("mcpServers").size());
            assertEquals(
                    "failed", status.path("mcpServers").get(1).path("status").asText());
            assertEquals(
                    "Connection closed",
                    status.path("mcpServers").get(1).path("error").asText());

            client.mcpToggle(sid, "notes", false).get(30, TimeUnit.SECONDS);
            assertTrue(
                    received().stream()
                            .map(n -> n.path("request"))
                            .anyMatch(r -> r.path("subtype").asText().equals("mcp_toggle")
                                    && r.path("serverName").asText().equals("notes")
                                    && !r.path("enabled").asBoolean(true)),
                    "the CLI was asked to turn notes off");
            assertEquals(
                    "disabled",
                    client.mcpStatus(sid)
                            .get(30, TimeUnit.SECONDS)
                            .path("mcpServers")
                            .get(1)
                            .path("status")
                            .asText());

            ExecutionException unknown = assertThrows(
                    ExecutionException.class,
                    () -> client.mcpStatus("no-such-session").get(30, TimeUnit.SECONDS));
            assertTrue(String.valueOf(unknown.getCause().getMessage()).contains("Unknown session"), unknown::toString);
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

    /**
     * The Plan pane stayed empty for every Claude Code chat: the CLI keeps its task list with TaskCreate and
     * TaskUpdate, and the agent showed those as tool cards only, never as the chat's plan. Each change is now sent as
     * a plan, after its result, and a reopened chat's agent takes the list up again with the ids its CLI resumes with.
     */
    @Test
    void theClisTaskListIsTheChatsPlanAndAReopenedChatKeepsItsIds() throws Exception {
        transcripts =
                new ClaudeTranscript(dir.resolve("transcripts"), new com.fasterxml.jackson.databind.ObjectMapper());
        AcpClient client = start("tasks.jsonl");
        String sid;
        try {
            sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "Say hello").get(60, TimeUnit.SECONDS));
            List<AcpJson.Update> plans = host.updates.stream()
                    .filter(u -> u.kind() == AcpJson.UpdateKind.PLAN)
                    .toList();
            assertEquals(3, plans.size(), "one plan per task call: " + plans);
            assertEquals(
                    List.of(
                            new AcpJson.PlanEntry("Sketch the main window", "completed", ""),
                            new AcpJson.PlanEntry("Package the app", "pending", "")),
                    plans.getLast().planEntries());
        } finally {
            client.dispose();
        }
        JsonNode keptPlan = transcripts.read(sid).stream()
                .filter(n -> n.path("sessionUpdate").asText().equals("plan"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals(
                "[\"1\",\"2\"]",
                keptPlan.path("_meta")
                        .path("editora")
                        .path(ClaudeTasks.TASK_IDS)
                        .toString(),
                "kept with the CLI's ids: " + keptPlan);

        host.updates.clear();
        AcpClient again = start("text.jsonl");
        try {
            again.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            assertEquals(
                    List.of(
                            new AcpJson.PlanEntry("Sketch the main window", "completed", ""),
                            new AcpJson.PlanEntry("Package the app", "pending", "")),
                    host.updates.stream()
                            .filter(u -> u.kind() == AcpJson.UpdateKind.PLAN)
                            .reduce((a, b) -> b)
                            .orElseThrow()
                            .planEntries(),
                    "a reopened chat shows its plan again");
        } finally {
            again.dispose();
        }
    }

    @Test
    void aReopenedChatShowsWhatItShowedBefore() throws Exception {
        transcripts =
                new ClaudeTranscript(dir.resolve("transcripts"), new com.fasterxml.jackson.databind.ObjectMapper());
        AcpClient first = start("text.jsonl");
        String sid;
        try {
            sid = first.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", first.prompt(sid, "Say hello").get(60, TimeUnit.SECONDS));
        } finally {
            first.dispose();
        }
        List<JsonNode> kept =
                transcripts.read(sid).stream().map(JsonNode.class::cast).toList();
        assertEquals("user_message_chunk", kept.get(0).path("sessionUpdate").asText());
        assertEquals(
                1,
                kept.stream()
                        .filter(n -> n.path("sessionUpdate").asText().equals("agent_message_chunk"))
                        .count(),
                "the streamed answer is kept as one message: " + kept);
        if (!com.editora.base.Os.isWindows()) {
            assertEquals(
                    "rw-------",
                    java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(
                            dir.resolve("transcripts").resolve(sid + ".jsonl"))));
        }

        host.updates.clear();
        AcpClient again = start("text.jsonl");
        try {
            again.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            assertEquals("Say hello", host.text(AcpJson.UpdateKind.USER_MESSAGE));
            assertEquals("Hello from Claude", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
        } finally {
            again.dispose();
        }

        transcripts.delete(sid);
        assertTrue(transcripts.read(sid).isEmpty(), "a deleted chat is not shown again");
    }

    @Test
    void aReopenedPromptShowsItsAttachmentsByName() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        assertEquals("Look\n\n[image: shot.png]\n\n[attached: a.txt]", ClaudeCodeAgent.shownPrompt(om.readTree("""
                        [{"type":"text","text":"Look"},
                         {"type":"image","mimeType":"image/png","data":"AAAA","uri":"file:///p/shot.png"},
                         {"type":"resource","resource":{"uri":"file:///p/a.txt","text":"secret text"}}]""")));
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
    /** The value after {@code flag} on the fake CLI's last command line, as a path; null when it was not given. */
    private @Nullable Path flagValue(String flag) throws IOException {
        String[] lines = argv().split("\n");
        Path value = null;
        for (int i = 0; i < lines.length - 1; i++) {
            if (lines[i].equals(flag)) {
                value = Path.of(lines[i + 1]);
            }
        }
        return value;
    }

    /**
     * Claude Code used its own Bash, Read and Grep even with Editora's tools offered: nothing said when Editora's did
     * better. A chat offered Editora's MCP server is asked to prefer them (a file appended to the CLI's system prompt,
     * deleted with the agent) while the setting is on; a chat offered none, or with the setting off, is asked nothing.
     */
    @Test
    void aChatOfferedEditorasToolsIsAskedToPreferThemWhileTheSettingIsOn() throws Exception {
        List<AcpJson.McpServer> editora = List.of(new AcpJson.McpServer("editora", "editora", List.of("mcp")));
        String flag = "--append-system-prompt-file";
        preferTools = true;
        AcpClient on = start("text.jsonl");
        Path prompt;
        try {
            on.newSession(dir, editora).get(60, TimeUnit.SECONDS);
            prompt = flagValue(flag);
            assertNotNull(prompt, argv());
            assertEquals(ClaudeCli.EDITORA_TOOLS_PROMPT, Files.readString(prompt, StandardCharsets.UTF_8));
            assertNotNull(flagValue("--mcp-config"), "with the tools it names");
        } finally {
            on.dispose();
        }
        Path file = prompt;
        Await.until(() -> !Files.exists(file), "the prompt file is deleted with the agent");

        Files.delete(dir.resolve(FakeClaudeCli.ARGV));
        AcpClient noTools = start("text.jsonl");
        try {
            noTools.newSession(dir).get(60, TimeUnit.SECONDS);
            assertNull(flagValue(flag), "no Editora tools offered: nothing to prefer");
            noTools.resumeSession(
                            "0f6d1c38-7a1e-4d4c-9a55-2f1d2b0c7e11",
                            dir,
                            List.of(new AcpJson.McpServer("other", "other-mcp", List.of())))
                    .get(60, TimeUnit.SECONDS);
            assertNull(flagValue(flag), "another server is not Editora's");
        } finally {
            noTools.dispose();
        }

        Files.delete(dir.resolve(FakeClaudeCli.ARGV));
        preferTools = false;
        AcpClient off = start("text.jsonl");
        try {
            off.resumeSession("0f6d1c38-7a1e-4d4c-9a55-2f1d2b0c7e11", dir, editora)
                    .get(60, TimeUnit.SECONDS);
            assertNull(flagValue(flag), "turned off in Settings");
            assertNotNull(flagValue("--mcp-config"), "the tools are still offered");
        } finally {
            off.dispose();
        }
    }

    /**
     * Standing instructions (docs/ade-harness-wants.md, H2): the agent says it takes them, and a session sent some has
     * them in the CLI's system prompt, after the ask to prefer Editora's tools when it is made, on a new session and a
     * resume alike; a session sent none, offered no Editora tools, has no prompt file.
     */
    @Test
    void standingInstructionsGoInTheSystemPromptOnNewAndResume() throws Exception {
        List<AcpJson.McpServer> editora = List.of(new AcpJson.McpServer("editora", "editora", List.of("mcp")));
        String flag = "--append-system-prompt-file";
        preferTools = true;
        AcpClient c = start("text.jsonl");
        try {
            assertTrue(c.takesInstructions(), "the CLI agent says it takes them");
            c.instructions("Run the tests before you say you are done.");
            c.newSession(dir).get(60, TimeUnit.SECONDS);
            Path prompt = flagValue(flag);
            assertNotNull(prompt, "no Editora tools, but instructions: " + argv());
            assertEquals(
                    "Run the tests before you say you are done.", Files.readString(prompt, StandardCharsets.UTF_8));

            Files.delete(dir.resolve(FakeClaudeCli.ARGV));
            c.resumeSession("0f6d1c38-7a1e-4d4c-9a55-2f1d2b0c7e11", dir, editora)
                    .get(60, TimeUnit.SECONDS);
            String both = Files.readString(flagValue(flag), StandardCharsets.UTF_8);
            assertTrue(both.startsWith(ClaudeCli.EDITORA_TOOLS_PROMPT.strip()), both);
            assertTrue(both.endsWith("Run the tests before you say you are done."), both);

            Files.delete(dir.resolve(FakeClaudeCli.ARGV));
            c.instructions("  ");
            c.newSession(dir).get(60, TimeUnit.SECONDS);
            assertNull(flagValue(flag), "blank is none");
        } finally {
            c.dispose();
        }
        assertNull(ClaudeCodeAgent.appendedPrompt(false, null));
        assertEquals(ClaudeCli.EDITORA_TOOLS_PROMPT, ClaudeCodeAgent.appendedPrompt(true, " "));
    }

    /**
     * ADE review 2026-12-10, L2: the wrapper replays a resumed chat from what it kept, so it says it loads sessions;
     * a client then takes the replay as the chat instead of showing it below what it kept. With nowhere to keep chats
     * nothing is replayed, and nothing is promised.
     */
    @Test
    void itSaysItLoadsSessionsOnlyWhenItKeepsChatsToReplay() throws Exception {
        AcpClient none = start("text.jsonl");
        try {
            assertFalse(none.loadsSessions(), "nothing is kept, so a resume replays nothing");
        } finally {
            none.dispose();
        }
        transcripts =
                new ClaudeTranscript(dir.resolve("transcripts"), new com.fasterxml.jackson.databind.ObjectMapper());
        AcpClient kept = start("text.jsonl");
        try {
            assertTrue(kept.loadsSessions(), "a resume replays what was kept");
        } finally {
            kept.dispose();
        }
    }

    /**
     * ADE review 2026-12-10, L5: the {@code claude} processes were not in the {@link
     * com.editora.process.ProcessRegistry}, so a crash left them running, the Activity view did not list them, and at
     * quit they raced the JVM's exit. Each is tracked as an agent while it runs, and untracked once stopped.
     */
    @Test
    void theCliProcessIsTrackedAsAnAgentWhileItRuns() throws Exception {
        List<Process> started = new CopyOnWriteArrayList<>();
        ClaudeCodeAgent.Starter starter = (argv, folder) -> {
            List<String> cmd = argv.contains("auth")
                    ? FakeClaudeCli.command("text.jsonl", "auth", "true")
                    : FakeClaudeCli.command(
                            "text.jsonl", argv.subList(1, argv.size()).toArray(String[]::new));
            Process p = new ProcessBuilder(cmd).directory(folder.toFile()).start();
            if (!argv.contains("auth")) {
                started.add(p);
            }
            return p;
        };
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> Path.of("claude"), List.of(), "", f -> null, f -> {}, starter, false, null);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport("claude-cli", ClaudeCodeAgent.server(config, planUsage)), dir, host);
        assertTrue(client.start());
        try {
            client.initialize().get(30, TimeUnit.SECONDS);
            client.newSession(dir).get(60, TimeUnit.SECONDS);
            assertEquals(1, started.size());
            Process p = started.get(0);
            assertTrue(com.editora.process.ProcessRegistry.isTracked(p), "the CLI process is tracked");
            com.editora.process.ProcessRegistry.Tracked row = com.editora.process.ProcessRegistry.tracked().stream()
                    .filter(t -> t.process() == p)
                    .findFirst()
                    .orElseThrow();
            assertEquals(com.editora.process.ProcessKind.AGENT, row.label().kind());
        } finally {
            client.dispose();
        }
        Process p = started.get(0);
        Await.until(() -> !com.editora.process.ProcessRegistry.isTracked(p), "untracked once the chat stops");
    }
}
