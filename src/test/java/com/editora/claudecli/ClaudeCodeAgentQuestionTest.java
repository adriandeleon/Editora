package com.editora.claudecli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.agent.InProcessAcpTransport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Claude Code's {@code AskUserQuestion} (G2) and effort level (G10) through {@link ClaudeCodeAgent}, end to end as the
 * panel drives it: {@link AcpClient} over an {@link InProcessAcpTransport}, with {@link FakeClaudeCli} replaying
 * sessions recorded from the real program (CLI 2.1.332): {@code ask-question.jsonl}, a turn that asks two questions
 * (one with a preview, one multi-select) and was answered "Blue" and "Unit, FX"; {@code effort.jsonl}, a start whose
 * models list their effort levels, then a live switch.
 */
class ClaudeCodeAgentQuestionTest {

    @TempDir
    Path dir;

    private final ObjectMapper m = new ObjectMapper();

    /** The panel: keeps what it is asked and answers with {@link #answer}. */
    static final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<AcpJson.PermissionRequest> requests = new CopyOnWriteArrayList<>();
        volatile @Nullable String answer = "allow_once";
        volatile AcpJson.@Nullable SessionInfo config;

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

        @Override
        public void onSessionConfig(String sessionId, AcpJson.SessionInfo info) {
            config = info;
        }
    }

    private final Host host = new Host();
    private @Nullable ClaudeTranscript transcripts;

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
                () -> Path.of("claude"), List.of(), "", file -> null, file -> {}, starter, false, transcripts);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport(
                        "claude-cli", ClaudeCodeAgent.server(config, new ClaudePlanUsage(java.time.Clock.systemUTC()))),
                dir,
                host);
        assertTrue(client.start());
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    /** The lines the fake CLI read from the agent, as written. */
    private List<String> receivedLines() throws IOException {
        Path file = dir.resolve(FakeClaudeCli.RECEIVED);
        return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
    }

    private List<JsonNode> received() throws IOException {
        List<JsonNode> out = new ArrayList<>();
        for (String line : receivedLines()) {
            out.add(m.readTree(line));
        }
        return out;
    }

    /**
     * The first line the fake CLI received that {@code wanted} matches, waiting for it up to 10 s: a control request sent
     * without waiting for its answer ({@code apply_flag_settings}) reaches the fake's file after the call returns.
     */
    private JsonNode receivedWhen(java.util.function.Predicate<JsonNode> wanted) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (true) {
            for (String line : receivedLines()) {
                JsonNode n;
                try {
                    n = m.readTree(line);
                } catch (IOException halfWritten) {
                    continue; // the fake is still writing it
                }
                if (wanted.test(n)) {
                    return n;
                }
            }
            if (System.nanoTime() > deadline) {
                throw new AssertionError("never received; got " + receivedLines());
            }
            Thread.sleep(20);
        }
    }

    /** The {@code in} line of {@code fixture} the real CLI read as the answer to its {@code can_use_tool}. */
    private JsonNode recordedAnswer(String fixture) throws IOException {
        for (String raw : Files.readAllLines(FakeClaudeCli.fixturePath(fixture), StandardCharsets.UTF_8)) {
            JsonNode rec = m.readTree(raw);
            if (rec.path("dir").asText().equals("in")
                    && rec.path("line").path("type").asText().equals("control_response")) {
                return rec.path("line");
            }
        }
        throw new AssertionError("no answer in " + fixture);
    }

    private String args() throws IOException {
        return Files.readString(dir.resolve(FakeClaudeCli.ARGV), StandardCharsets.UTF_8);
    }

    @Test
    void theCliAsksTheQuestionCardAndGetsTheAnswersBackAsTheRealCliTookThem() throws Exception {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("Which color should the button be?", "Blue");
        answers.put("Which tests should I add?", "Unit, FX");
        host.answer = AcpQuestions.answered(answers);
        AcpClient client = start("ask-question.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertNotNull(sid);
            assertFalse(args().contains("AskUserQuestion"), "the tool is no longer banned: " + args());
            assertEquals("end_turn", client.prompt(sid, "Ask me").get(60, TimeUnit.SECONDS));

            assertEquals(1, host.requests.size());
            AcpJson.PermissionRequest asked = host.requests.getFirst();
            assertTrue(asked.isQuestion(), "asked as questions, not as a permission");
            assertEquals("Which color should the button be?", asked.title());
            List<AcpQuestions.Question> qs = asked.questions();
            assertEquals(2, qs.size());
            assertEquals("Color", qs.get(0).header());
            assertFalse(qs.get(0).multiSelect());
            assertEquals(
                    List.of("Red", "Blue"),
                    qs.get(0).options().stream().map(AcpQuestions.Option::label).toList());
            assertEquals("<button class=blue>", qs.get(0).options().get(1).preview());
            assertNull(qs.get(0).options().get(0).preview());
            assertTrue(qs.get(1).multiSelect());
            assertEquals(
                    List.of(AcpQuestions.ANSWER_OPTION, AcpQuestions.DECLINE_OPTION),
                    asked.options().stream()
                            .map(AcpJson.PermissionOption::optionId)
                            .toList(),
                    "a client that knows no questions can still decline");

            // The answer, byte for byte the one the real CLI took (and answered with "Your questions have been
            // answered: …" in the recording).
            String expected = m.writeValueAsString(recordedAnswer("ask-question.jsonl"));
            String written = receivedLines().stream()
                    .filter(l -> l.contains("\"control_response\"") && l.contains("updatedInput"))
                    .findFirst()
                    .orElseThrow();
            assertEquals(expected, written);
            assertTrue(
                    host.updates.stream()
                            .anyMatch(u -> u.kind() == AcpJson.UpdateKind.TOOL_CALL
                                    && u.text().contains("Ask Which color")),
                    "the call's row names the question");
        } finally {
            client.dispose();
        }
    }

    @Test
    void aDeclinedQuestionIsRefusedAndTheTurnGoesOn() throws Exception {
        host.answer = AcpQuestions.DECLINE_OPTION;
        AcpClient client = start("ask-question.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, "Ask me").get(60, TimeUnit.SECONDS);
            JsonNode denied = received().stream()
                    .filter(n -> n.path("response").path("response").has("behavior"))
                    .findFirst()
                    .orElseThrow()
                    .path("response")
                    .path("response");
            assertEquals("deny", denied.path("behavior").asText());
            assertFalse(denied.path("interrupt").asBoolean(), "a decline is an answer: the turn goes on");
            assertTrue(denied.path("message").asText().contains("declined"), denied.toString());
        } finally {
            client.dispose();
        }
    }

    @Test
    void anUnansweredQuestionStopsTheTurn() throws Exception {
        host.answer = null; // the card ended unanswered: the turn was stopped or ended
        AcpClient client = start("ask-question.jsonl");
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, "Ask me").get(60, TimeUnit.SECONDS);
            JsonNode denied = received().stream()
                    .filter(n -> n.path("response").path("response").has("behavior"))
                    .findFirst()
                    .orElseThrow()
                    .path("response")
                    .path("response");
            assertEquals("deny", denied.path("behavior").asText());
            assertTrue(denied.path("interrupt").asBoolean());
        } finally {
            client.dispose();
        }
    }

    @Test
    void theModelsEffortLevelsAreTheEffortSelectorAndAPickSwitchesTheRunningCli() throws Exception {
        AcpClient client = start("effort.jsonl");
        try {
            AcpJson.SessionInfo session = client.newSession(dir).get(60, TimeUnit.SECONDS);
            String sid = session.sessionId();
            assertNotNull(sid);
            assertEquals(
                    List.of("default", "low", "medium", "high", "xhigh", "max"),
                    session.efforts().stream().map(AcpJson.ModeInfo::id).toList(),
                    "the CLI's own level, then the model's, lowest first");
            assertEquals("default", session.currentEffortId());
            assertFalse(args().contains("--effort"), "no level picked: the CLI's own");

            client.setEffort(sid, "high").get(60, TimeUnit.SECONDS);
            AcpJson.SessionInfo after = host.config;
            assertNotNull(after);
            assertEquals("high", after.currentEffortId());
            JsonNode applied =
                    receivedWhen(n -> n.path("request").path("subtype").asText().equals("apply_flag_settings"));
            assertEquals(
                    "high",
                    applied.path("request").path("settings").path("effortLevel").asText());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aReopenedChatStartsInTheEffortLevelItWasLeftIn() throws Exception {
        transcripts = new ClaudeTranscript(dir.resolve("transcripts"), m);
        AcpClient first = start("effort.jsonl");
        String sid;
        try {
            sid = first.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertNotNull(sid);
            first.setEffort(sid, "max").get(60, TimeUnit.SECONDS);
        } finally {
            first.dispose();
        }
        Files.deleteIfExists(dir.resolve(FakeClaudeCli.ARGV));
        AcpClient again = start("effort.jsonl");
        try {
            AcpJson.SessionInfo resumed = again.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            String args = args();
            assertTrue(args.contains("--resume\n" + sid + "\n"), args);
            assertTrue(args.contains("--effort\nmax\n"), "started in the level kept with the chat: " + args);
            assertEquals("max", resumed.currentEffortId());
            assertTrue(
                    host.updates.stream().noneMatch(u -> u.text().contains(ClaudeTranscript.EFFORT_UPDATE)),
                    "the kept level is not shown as part of the chat");
        } finally {
            again.dispose();
        }
    }

    @Test
    void aCliThatListsNoEffortLevelsOffersNoSelector() throws Exception {
        AcpClient client = start("text.jsonl"); // recorded before the CLI listed its models' levels
        try {
            AcpJson.SessionInfo session = client.newSession(dir).get(60, TimeUnit.SECONDS);
            assertTrue(session.efforts().isEmpty(), "no effort chip for a CLI that names no levels");
            assertNull(session.currentEffortId());
        } finally {
            client.dispose();
        }
    }

    @Test
    void theLevelsFollowTheModelAndAnUnlistedModelTakesAnyListedModelsLevels() {
        List<ClaudeCodeAgent.ModelChoice> models = List.of(
                new ClaudeCodeAgent.ModelChoice("default", "Default", "", List.of("max", "low", "high")),
                new ClaudeCodeAgent.ModelChoice("haiku", "Haiku", "", List.of()),
                new ClaudeCodeAgent.ModelChoice("opus", "Opus", "", List.of("medium", "xhigh")));
        assertEquals(List.of("low", "high", "max"), ClaudeCodeAgent.effortsOf(models, ""), "blank is the default");
        assertEquals(List.of(), ClaudeCodeAgent.effortsOf(models, "haiku"), "a model without levels");
        assertEquals(
                List.of("low", "medium", "high", "xhigh", "max"),
                ClaudeCodeAgent.effortsOf(models, "claude-opus-5-5"),
                "a model the CLI did not list");
        assertEquals(List.of(), ClaudeCodeAgent.effortsOf(List.of(), "opus"));
    }
}
