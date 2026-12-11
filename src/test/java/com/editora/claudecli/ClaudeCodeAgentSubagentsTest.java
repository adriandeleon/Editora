package com.editora.claudecli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Claude Code CLI's subagents end to end, as the ADE drives them: {@link AcpClient}, opted in to ACP's subagent
 * sessions, over an {@link InProcessAcpTransport} to a {@link ClaudeCodeAgent}, whose {@code claude} is
 * {@link FakeClaudeCli} replaying {@code subagents.jsonl} (two foreground subagents and a background one, recorded
 * from the real CLI: see {@link ClaudeSubagentsTest}). Docs: docs/ade-side-sessions.md, part A.
 */
class ClaudeCodeAgentSubagentsTest {

    @TempDir
    Path dir;

    private final ObjectMapper m = new ObjectMapper();

    static final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<AcpJson.PermissionRequest> requests = new CopyOnWriteArrayList<>();
        /** Told of each request before it is answered. */
        volatile Consumer<AcpJson.PermissionRequest> onAsk = r -> {};

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
            Await.changed();
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws IOException {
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

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            requests.add(request);
            onAsk.accept(request);
            return CompletableFuture.completedFuture("allow_once");
        }

        List<AcpJson.SubagentPatch> subagents() {
            return updates.stream()
                    .filter(u -> u.kind() == AcpJson.UpdateKind.SUBAGENT)
                    .map(AcpJson.Update::subagent)
                    .toList();
        }

        List<AcpJson.Update> of(String session) {
            return updates.stream().filter(u -> session.equals(u.sessionId())).toList();
        }
    }

    private final Host host = new Host();
    private @Nullable ClaudeTranscript transcripts;

    private AcpClient start(boolean offerSubagents) throws Exception {
        ClaudeCodeAgent.Starter starter = (argv, folder) -> {
            if (argv.contains("auth")) {
                return new ProcessBuilder(FakeClaudeCli.command("subagents.jsonl", "auth", "true"))
                        .directory(folder.toFile())
                        .start();
            }
            return new ProcessBuilder(FakeClaudeCli.command(
                            "subagents.jsonl", argv.subList(1, argv.size()).toArray(String[]::new)))
                    .directory(folder.toFile())
                    .start();
        };
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> Path.of("claude"), List.of(), "", file -> null, file -> {}, starter, false, transcripts, false);
        AcpClient client =
                new AcpClient(new InProcessAcpTransport("claude-cli", ClaudeCodeAgent.server(config)), dir, host);
        assertTrue(client.start());
        client.initialize(offerSubagents).get(30, TimeUnit.SECONDS);
        return client;
    }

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

    /** Waits until each of the three subagents has gone idle. */
    private void awaitAllEnded() throws InterruptedException {
        Await.until(
                () -> host.subagents().stream()
                                .filter(p -> "idle".equals(p.state()))
                                .count()
                        >= 3,
                "the three subagents end");
    }

    @Test
    void eachSubagentIsAChildSessionAndTheBackgroundOneEndsAfterItsTurn() throws Exception {
        AcpClient client = start(true);
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            AtomicInteger atTurnEnd = new AtomicInteger(-1);
            String stop = client.prompt(sid, "start the three agents")
                    .whenComplete((r, e) -> atTurnEnd.set(host.updates.size()))
                    .get(60, TimeUnit.SECONDS);
            assertEquals("end_turn", stop);
            awaitAllEnded();

            List<AcpJson.SubagentPatch> announced =
                    host.subagents().stream().filter(p -> p.title() != null).toList();
            assertEquals(
                    List.of("Alpha check", "Beta read", "Gamma scan"),
                    announced.stream().map(AcpJson.SubagentPatch::title).toList());
            for (AcpJson.SubagentPatch a : announced) {
                assertTrue(a.sessionId().startsWith(sid + "/"), a.sessionId());
                assertEquals(Boolean.TRUE, a.cancellable());
            }
            // Each child has its own text and calls, under its own id.
            String alpha = announced.get(0).sessionId();
            String beta = announced.get(1).sessionId();
            String gamma = announced.get(2).sessionId();
            assertTrue(text(host.of(alpha)).contains("Alpha report"), text(host.of(alpha)));
            assertTrue(text(host.of(beta)).contains("Beta report"));
            assertTrue(text(host.of(gamma)).contains("Gamma report"));
            assertFalse(text(host.of(sid)).contains("report:"), "never the chat's own words: " + text(host.of(sid)));
            assertEquals(2, calls(host.of(alpha)), "its call and that call's end");

            // The background one ended after its turn: its end came after the prompt's answer.
            int endOfGamma = -1;
            for (int i = 0; i < host.updates.size(); i++) {
                AcpJson.Update u = host.updates.get(i);
                if (u.subagent() != null
                        && u.subagent().sessionId().equals(gamma)
                        && "idle".equals(u.subagent().state())) {
                    endOfGamma = i;
                }
            }
            assertTrue(endOfGamma >= atTurnEnd.get(), "gamma ended at " + endOfGamma + ", the turn at " + atTurnEnd);

            // The CLI was asked for its subagents' words.
            assertTrue(received()
                    .get(0)
                    .path("request")
                    .path("forwardSubagentText")
                    .asBoolean());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aPermissionASubagentAsksIsAskedOnItsChildSessionWhichWaitsMeanwhile() throws Exception {
        AcpClient client = start(true);
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, "go").get(60, TimeUnit.SECONDS);
            assertEquals(1, host.requests.size());
            AcpJson.PermissionRequest asked = host.requests.get(0);
            String alpha = host.subagents().get(0).sessionId();
            assertEquals(alpha, asked.sessionId(), "named by the subagent that asks");
            assertEquals("Run touch alpha.txt", asked.title());
            List<String> states = host.subagents().stream()
                    .filter(p -> p.sessionId().equals(alpha) && p.state() != null)
                    .map(AcpJson.SubagentPatch::state)
                    .toList();
            assertEquals(List.of("running", "requires_action", "running", "idle"), states);
        } finally {
            client.dispose();
        }
    }

    @Test
    void stoppingASubagentAsksTheCliToStopItsTask() throws Exception {
        AcpClient client = start(true);
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            // While Alpha waits on its request, Stop on it (before the answer, which the CLI reads after).
            host.onAsk = r -> client.cancel(r.sessionId());
            client.prompt(sid, "go").get(60, TimeUnit.SECONDS);
            Await.until(
                    () -> {
                        try {
                            return received().stream()
                                    .anyMatch(n -> n.path("request")
                                            .path("subtype")
                                            .asText()
                                            .equals("stop_task"));
                        } catch (IOException e) {
                            return false;
                        }
                    },
                    "the CLI is asked to stop the task");
            JsonNode stopTask = received().stream()
                    .filter(n -> n.path("request").path("subtype").asText().equals("stop_task"))
                    .findFirst()
                    .orElseThrow();
            String alpha = host.subagents().get(0).sessionId();
            assertEquals(
                    alpha.substring(sid.length() + 1),
                    stopTask.path("request").path("task_id").asText());
        } finally {
            client.dispose();
        }
    }

    @Test
    void aClientThatDoesNotOptInIsShownNoSubagentsAsBefore() throws Exception {
        AcpClient client = start(false);
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "go").get(60, TimeUnit.SECONDS));
            Await.until(() -> text(host.of(sid)).contains("Gamma is done too"), "the background report's own turn");
            assertTrue(host.subagents().isEmpty());
            assertTrue(host.updates.stream().allMatch(u -> sid.equals(u.sessionId())), "only the chat's updates");
            assertTrue(host.updates.stream().allMatch(u -> u.childSession() == null));
            assertEquals(sid, host.requests.get(0).sessionId(), "asked on the chat, as before");
            assertFalse(received().get(0).path("request").has("forwardSubagentText"));
        } finally {
            client.dispose();
        }
    }

    @Test
    void aReopenedChatShowsItsSubagentsWithTheirSteps() throws Exception {
        transcripts = new ClaudeTranscript(dir.resolve("transcripts"), m);
        AcpClient first = start(true);
        String sid;
        try {
            sid = first.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            first.prompt(sid, "go").get(60, TimeUnit.SECONDS);
            awaitAllEnded();
            Await.until(() -> text(host.of(sid)).contains("Gamma is done too"), "the last turn");
        } finally {
            first.dispose();
        }
        List<AcpJson.Update> live = List.copyOf(host.updates);

        host.updates.clear();
        AcpClient again = start(true);
        try {
            again.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            List<AcpJson.SubagentPatch> runs =
                    host.subagents().stream().filter(p -> p.title() != null).toList();
            assertEquals(3, runs.size());
            for (AcpJson.SubagentPatch run : runs) {
                String child = run.sessionId();
                assertEquals(
                        text(live.stream()
                                .filter(u -> child.equals(u.sessionId()))
                                .toList()),
                        text(host.of(child)),
                        "its words again: " + child);
                assertEquals(
                        calls(live.stream()
                                .filter(u -> child.equals(u.sessionId()))
                                .toList()),
                        calls(host.of(child)),
                        "its calls again: " + child);
            }
            for (AcpJson.SubagentPatch run : runs) {
                AcpJson.SubagentPatch last = host.subagents().stream()
                        .filter(p -> p.sessionId().equals(run.sessionId()) && p.state() != null)
                        .reduce((a, b) -> b)
                        .orElseThrow();
                assertEquals("idle", last.state(), "each shown ended: " + run.sessionId());
                assertEquals("end_turn", last.stopReason(), "as it ended, not stopped: " + run.sessionId());
            }
            assertTrue(host.updates.stream().anyMatch(u -> u.childSession() != null), "the calls name them again");
        } finally {
            again.dispose();
        }

        host.updates.clear();
        AcpClient plain = start(false);
        try {
            plain.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            assertTrue(host.subagents().isEmpty(), "a client that shows none is replayed none");
            assertTrue(host.updates.stream().allMatch(u -> sid.equals(u.sessionId())));
        } finally {
            plain.dispose();
        }
    }

    @Test
    void aSubagentStillRunningWhenItsChatWasKeptIsShownStoppedWhenReopened() throws Exception {
        transcripts = new ClaudeTranscript(dir.resolve("transcripts"), m);
        String sid = "0f6d1c38-7a1e-4d4c-9a55-2f1d2b0c7e12";
        ClaudeTranscript.Recorder r = transcripts.recorder(sid);
        com.fasterxml.jackson.databind.node.ObjectNode announce = m.createObjectNode()
                .put("sessionUpdate", "subagent_update")
                .put("sessionId", sid + "/a1")
                .put("title", "Long one");
        announce.putObject("state").put("state", "running");
        r.record(announce);
        com.fasterxml.jackson.databind.node.ObjectNode call = m.createObjectNode()
                .put("sessionUpdate", "tool_call")
                .put("toolCallId", "toolu_x")
                .put("title", "Read A")
                .put("status", "in_progress");
        r.record(call, sid + "/a1");
        r.flush();

        AcpClient client = start(true);
        try {
            client.resumeSession(sid, dir).get(60, TimeUnit.SECONDS);
            AcpJson.SubagentPatch last = host.subagents().getLast();
            assertEquals("idle", last.state());
            assertEquals("cancelled", last.stopReason());
            AcpJson.Update ended = host.of(sid + "/a1").getLast();
            assertNotNull(ended.toolCall());
            assertEquals("failed", ended.toolCall().status(), "its call that never ended is shown ended");
        } finally {
            client.dispose();
        }
    }

    private static String text(List<AcpJson.Update> updates) {
        StringBuilder sb = new StringBuilder();
        updates.stream()
                .filter(u -> u.kind() == AcpJson.UpdateKind.AGENT_MESSAGE)
                .forEach(u -> sb.append(u.text()));
        return sb.toString();
    }

    private static long calls(List<AcpJson.Update> updates) {
        return updates.stream()
                .filter(u ->
                        u.kind() == AcpJson.UpdateKind.TOOL_CALL || u.kind() == AcpJson.UpdateKind.TOOL_CALL_UPDATE)
                .count();
    }
}
