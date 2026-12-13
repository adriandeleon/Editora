package com.editora.mcp;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MCP tasks over real loopback HTTP in both eras: a {@code propose_edit} that waits for the user answers at once with
 * a task, which runs with {@link McpBridge#IN_TASK} bound (the long wait) and is read, waited for, listed and
 * cancelled; and {@link McpTasks} itself (time to live, room, the client's declaration).
 */
class McpTasksTest {

    /**
     * A blocking call the test waits on runs on a thread of its own: on the common pool it waited behind whatever
     * other tests had left parked there.
     */
    private static final Executor OWN_THREAD = r -> Thread.ofVirtual().start(r);

    private static final String MODERN_META = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
            + "\"io.modelcontextprotocol/clientCapabilities\":{\"extensions\":{\"io.modelcontextprotocol/tasks\":{}}}}";

    private static final String MODERN_META_NO_TASKS =
            "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
                    + "\"io.modelcontextprotocol/clientCapabilities\":{}}";

    private static final String PROPOSE =
            "\"name\":\"propose_edit\",\"arguments\":{\"old_text\":\"a\",\"new_text\":\"b\"}";

    /** A bridge whose proposal waits for the test's answer, and says whether it ran as a task. */
    static final class WaitingBridge extends McpToolsTest.StubBridge {
        volatile CompletableFuture<McpBridge.ProposalOutcome> answer = new CompletableFuture<>();
        volatile CompletableFuture<Boolean> asked = new CompletableFuture<>();
        volatile boolean interrupted;
        /** Held before an accepted outcome is "applied", once the call has committed; null: not held. */
        volatile java.util.concurrent.CountDownLatch applying;

        final CompletableFuture<Boolean> committed = new CompletableFuture<>();

        @Override
        public ProposalOutcome proposeEdit(
                String path,
                String oldText,
                String newText,
                boolean replaceAll,
                boolean wholeBuffer,
                String why,
                String agent) {
            asked.complete(McpBridge.inTask());
            try {
                ProposalOutcome o = answer.get(30, TimeUnit.SECONDS);
                if (o.outcome().startsWith("accepted")) {
                    boolean go = McpBridge.commit(); // what WindowMcpBridge asks before it applies an accepted edit
                    committed.complete(go);
                    if (!go) {
                        return new ProposalOutcome("closed", "");
                    }
                    var held = applying;
                    if (held != null) {
                        held.await(30, TimeUnit.SECONDS); // the FX thread applying it, busy for a moment
                    }
                }
                return o;
            } catch (InterruptedException e) {
                interrupted = true;
                return new ProposalOutcome("closed", "");
            } catch (Exception e) {
                return new ProposalOutcome("timeout", "");
            }
        }
    }

    private final ObjectMapper m = new ObjectMapper();
    private final HttpClient client =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @TempDir
    Path dir;

    private WaitingBridge bridge;
    private McpServer server;

    @BeforeEach
    void start() throws Exception {
        bridge = new WaitingBridge();
        server = new McpServer(bridge, dir);
        server.start();
    }

    @AfterEach
    void stop() {
        bridge.answer.complete(new McpBridge.ProposalOutcome("rejected", ""));
        server.stop();
    }

    private JsonNode post(String json, Map<String, String> headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(server.url()))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + server.token())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        headers.forEach(b::header);
        HttpResponse<String> r = client.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return r.body().isEmpty() ? m.nullNode() : m.readTree(r.body());
    }

    private JsonNode legacy(int id, String method, String params) throws Exception {
        return post(
                "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":{" + params + "}}",
                Map.of());
    }

    private JsonNode modern(int id, String method, String meta, String params) throws Exception {
        String p = params.isEmpty() ? "{" + meta + "}" : "{" + meta + "," + params + "}";
        Map<String, String> headers =
                new java.util.HashMap<>(Map.of("MCP-Protocol-Version", "2026-07-28", "Mcp-Method", method));
        if (method.equals("tools/call")) {
            headers.put("Mcp-Name", m.readTree(p).get("name").asText());
        }
        return post(
                "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":" + p + "}", headers);
    }

    private String statusOf(String id) {
        try {
            return modern(3, "tasks/get", MODERN_META, "\"taskId\":\"" + id + "\"")
                    .at("/result/status")
                    .asText();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String payloadOutcome(JsonNode toolResult) throws Exception {
        return m.readTree(toolResult.at("/content/0/text").asText())
                .get("outcome")
                .asText();
    }

    // --- what the server says it supports ---------------------------------------------------------------

    @Test
    void theServerOffersTasksInEachEraAndMarksTheToolsThatWait() throws Exception {
        String init =
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"%s\"}}";
        JsonNode caps = post(init.formatted("2025-11-25"), Map.of()).at("/result/capabilities/tasks");
        assertTrue(caps.at("/requests/tools/call").isObject(), caps.toString());
        assertTrue(caps.has("list") && caps.has("cancel"));
        assertTrue(
                post(init.formatted("2025-06-18"), Map.of())
                        .at("/result/capabilities/tasks")
                        .isMissingNode(),
                "a revision without tasks is not offered them");
        JsonNode discover = modern(2, "server/discover", MODERN_META, "");
        assertTrue(discover.at("/result/capabilities/extensions").has(McpTasks.EXTENSION), discover.toString());
        for (JsonNode t : legacy(3, "tools/list", "").at("/result/tools")) {
            String support = t.at("/execution/taskSupport").asText("");
            assertEquals(McpTasks.TOOLS.contains(t.get("name").asText()) ? "optional" : "", support, t.toString());
        }
    }

    // --- legacy (2025-11-25) ------------------------------------------------------------------------------

    @Test
    void aLegacyTaskAnswersAtOnceAndItsResultWaitsForTheUser() throws Exception {
        JsonNode created = legacy(1, "tools/call", PROPOSE + ",\"task\":{\"ttl\":60000}");
        JsonNode task = created.at("/result/task");
        String id = task.get("taskId").asText();
        assertEquals("working", task.get("status").asText(), created.toString());
        assertEquals(McpTasks.MIN_TTL_MILLIS, task.get("ttl").asLong(), "raised past the proposal's own wait");
        assertTrue(task.has("createdAt") && task.has("lastUpdatedAt") && task.has("pollInterval"));
        assertTrue(bridge.asked.get(10, TimeUnit.SECONDS), "the proposal runs as a task: the long wait");

        assertEquals(
                "working",
                legacy(2, "tasks/get", "\"taskId\":\"" + id + "\"")
                        .at("/result/status")
                        .asText());
        assertEquals(
                id, legacy(3, "tasks/list", "").at("/result/tasks/0/taskId").asText());

        CompletableFuture<JsonNode> result = CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return legacy(4, "tasks/result", "\"taskId\":\"" + id + "\"");
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                OWN_THREAD);
        assertThrows(
                TimeoutException.class,
                () -> result.get(200, TimeUnit.MILLISECONDS),
                "tasks/result waits for the answer");
        bridge.answer.complete(new McpBridge.ProposalOutcome("accepted", ""));
        JsonNode r = result.get(10, TimeUnit.SECONDS).get("result");
        assertEquals("accepted", payloadOutcome(r));
        assertEquals(
                id, r.at("/_meta/io.modelcontextprotocol~1related-task/taskId").asText());
        assertEquals(
                "completed",
                legacy(5, "tasks/get", "\"taskId\":\"" + id + "\"")
                        .at("/result/status")
                        .asText());
        assertEquals(
                JsonRpc.INVALID_PARAMS,
                legacy(6, "tasks/cancel", "\"taskId\":\"" + id + "\"")
                        .at("/error/code")
                        .asInt(),
                "an ended task cannot be cancelled");
    }

    @Test
    void cancellingALegacyTaskInterruptsTheProposal() throws Exception {
        String id = legacy(1, "tools/call", PROPOSE + ",\"task\":{}")
                .at("/result/task/taskId")
                .asText();
        bridge.asked.get(10, TimeUnit.SECONDS);
        JsonNode cancelled = legacy(2, "tasks/cancel", "\"taskId\":\"" + id + "\"");
        assertEquals("cancelled", cancelled.at("/result/status").asText(), cancelled.toString());
        Await.until(() -> bridge.interrupted, "the proposal was interrupted (its tab closes)");
        JsonNode r = legacy(3, "tasks/result", "\"taskId\":\"" + id + "\"").get("result");
        assertTrue(r.get("isError").asBoolean());
        assertTrue(r.at("/content/0/text").asText().contains("cancelled"));
    }

    @Test
    void legacyCallsWithoutATaskOrOnOtherToolsAreAsBefore() throws Exception {
        bridge.answer.complete(new McpBridge.ProposalOutcome("rejected", "No."));
        assertEquals("rejected", payloadOutcome(legacy(1, "tools/call", PROPOSE).get("result")));
        JsonNode refused = legacy(2, "tools/call", "\"name\":\"list_open_files\",\"arguments\":{},\"task\":{}");
        assertEquals(JsonRpc.METHOD_NOT_FOUND, refused.at("/error/code").asInt(), refused.toString());
        assertEquals(
                JsonRpc.INVALID_PARAMS,
                legacy(3, "tasks/get", "\"taskId\":\"nope\"").at("/error/code").asInt());
        assertEquals(
                JsonRpc.METHOD_NOT_FOUND,
                legacy(4, "tasks/update", "\"taskId\":\"nope\"")
                        .at("/error/code")
                        .asInt(),
                "tasks/update is the modern era's");
    }

    // --- modern (2026-07-28) ------------------------------------------------------------------------------

    @Test
    void aModernClientThatTakesTasksPollsForTheOutcome() throws Exception {
        JsonNode created = modern(1, "tools/call", MODERN_META, PROPOSE).get("result");
        assertEquals("task", created.get("resultType").asText(), created.toString());
        assertEquals("working", created.get("status").asText());
        assertTrue(created.has("ttlMs") && created.has("pollIntervalMs"));
        String id = created.get("taskId").asText();
        assertTrue(bridge.asked.get(10, TimeUnit.SECONDS));

        JsonNode working =
                modern(2, "tasks/get", MODERN_META, "\"taskId\":\"" + id + "\"").get("result");
        assertEquals("complete", working.get("resultType").asText());
        assertEquals("working", working.get("status").asText());
        assertFalse(working.has("result"));

        bridge.answer.complete(new McpBridge.ProposalOutcome("accepted", ""));
        Await.until(() -> statusOf(id).equals("completed"), "the task completed");
        JsonNode done =
                modern(4, "tasks/get", MODERN_META, "\"taskId\":\"" + id + "\"").get("result");
        assertEquals("accepted", payloadOutcome(done.get("result")));
        assertEquals(
                "complete",
                modern(5, "tasks/update", MODERN_META, "\"taskId\":\"" + id + "\",\"inputResponses\":{}")
                        .at("/result/resultType")
                        .asText());
    }

    @Test
    void aModernCancelIsAcknowledgedAndInterruptsTheProposal() throws Exception {
        String id = modern(1, "tools/call", MODERN_META, PROPOSE)
                .at("/result/taskId")
                .asText();
        bridge.asked.get(10, TimeUnit.SECONDS);
        JsonNode ack = modern(2, "tasks/cancel", MODERN_META, "\"taskId\":\"" + id + "\"")
                .get("result");
        assertEquals("complete", ack.get("resultType").asText());
        assertFalse(ack.has("status"), "an empty acknowledgement");
        Await.until(() -> bridge.interrupted, "the proposal was interrupted");
        assertEquals(
                "cancelled",
                modern(3, "tasks/get", MODERN_META, "\"taskId\":\"" + id + "\"")
                        .at("/result/status")
                        .asText());
    }

    @Test
    void aModernClientWithoutTheExtensionWaitsAsBeforeAndCannotUseTheTaskMethods() throws Exception {
        bridge.answer.complete(new McpBridge.ProposalOutcome("accepted", ""));
        JsonNode plain = modern(1, "tools/call", MODERN_META_NO_TASKS, PROPOSE).get("result");
        assertEquals("complete", plain.get("resultType").asText());
        assertEquals("accepted", payloadOutcome(plain));
        assertFalse(bridge.asked.get(), "a plain call: the short wait");
        JsonNode refused = modern(2, "tasks/get", MODERN_META_NO_TASKS, "\"taskId\":\"x\"");
        assertEquals(
                McpTasks.MISSING_CLIENT_CAPABILITY, refused.at("/error/code").asInt(), refused.toString());
        assertTrue(refused.at("/error/data/requiredCapabilities/extensions").has(McpTasks.EXTENSION));
    }

    @Test
    void aModernCallThatDoesNotWaitIsNeverATask() throws Exception {
        JsonNode r = modern(
                        1,
                        "tools/call",
                        MODERN_META,
                        "\"name\":\"edit_buffer\",\"arguments\":{\"old_text\":\"a\",\"new_text\":\"b\"}")
                .get("result");
        assertEquals("complete", r.get("resultType").asText(), "edit_buffer without approval applies at once");
        bridge.needApproval = true;
        bridge.answer.complete(new McpBridge.ProposalOutcome("accepted", ""));
        JsonNode t = modern(
                        2,
                        "tools/call",
                        MODERN_META,
                        "\"name\":\"edit_buffer\",\"arguments\":{\"old_text\":\"a\",\"new_text\":\"b\"}")
                .get("result");
        assertEquals("task", t.get("resultType").asText(), "under approval it waits for the user: a task");
    }

    // --- the store ----------------------------------------------------------------------------------------

    @Test
    void timeToLiveIsAtLeastTheProposalsWaitAndAtMostTwoHours() {
        assertEquals(McpTasks.MIN_TTL_MILLIS, McpTasks.ttl(null));
        assertEquals(McpTasks.MIN_TTL_MILLIS, McpTasks.ttl(1_000L));
        assertEquals(McpTasks.MAX_TTL_MILLIS, McpTasks.ttl(Long.MAX_VALUE));
        long between = McpTasks.MIN_TTL_MILLIS + 1;
        assertEquals(between, McpTasks.ttl(between));
        assertTrue(McpTasks.MIN_TTL_MILLIS > McpBridge.TASK_PROPOSAL_WAIT_MILLIS);
    }

    @Test
    void aTaskIsForgottenOnceItsTimeToLiveIsOverAndAWorkingOneIsCancelled() throws Exception {
        AtomicLong now = new AtomicLong(1_000);
        McpTasks tasks = new McpTasks(m, now::get);
        CompletableFuture<Void> release = new CompletableFuture<>();
        McpTasks.Task t = tasks.start(
                () -> {
                    try {
                        release.get();
                    } catch (InterruptedException e) {
                        return m.createObjectNode().put("interrupted", true);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                    return m.createObjectNode();
                },
                null);
        assertNotNull(tasks.get(t.id));
        now.addAndGet(McpTasks.MIN_TTL_MILLIS + 1);
        assertNull(tasks.get(t.id), "forgotten");
        tasks.await(t);
        assertEquals(McpTasks.Status.CANCELLED, t.status, "its work was stopped");
    }

    @Test
    void theStoreKeepsAtMostSoManyDroppingFinishedOnesFirst() throws Exception {
        McpTasks tasks = new McpTasks(m, System::currentTimeMillis);
        McpTasks.Task first = tasks.start(m::createObjectNode, null);
        tasks.await(first);
        CompletableFuture<Void> hold = new CompletableFuture<>();
        McpTasks.Task working = tasks.start(
                () -> {
                    try {
                        hold.get();
                    } catch (Exception e) {
                        // interrupted: the store is closing
                    }
                    return m.createObjectNode();
                },
                null);
        for (int i = 2; i < McpTasks.MAX_TASKS; i++) {
            tasks.await(tasks.start(m::createObjectNode, null));
        }
        assertEquals(McpTasks.MAX_TASKS, tasks.list().size());
        tasks.start(m::createObjectNode, null);
        assertEquals(McpTasks.MAX_TASKS, tasks.list().size());
        assertNull(tasks.get(first.id), "the oldest finished one went");
        assertNotNull(tasks.get(working.id), "the working one stays");
        tasks.close();
        tasks.await(working);
        assertEquals(McpTasks.Status.CANCELLED, working.status);
    }

    @Test
    void aClientDeclaresTasksInItsRequestsMeta() throws Exception {
        assertTrue(McpTasks.declared(m.readTree("{" + MODERN_META + "}")));
        assertFalse(McpTasks.declared(m.readTree("{" + MODERN_META_NO_TASKS + "}")));
        assertFalse(McpTasks.declared(null));
        assertFalse(McpTasks.declared(m.readTree("{}")));
    }

    @Test
    void theRelayWaitsLongForATasksResultOnly() {
        assertTrue(McpStdio.timeout("tasks/result").toMillis() > McpBridge.TASK_PROPOSAL_WAIT_MILLIS);
        assertEquals(Duration.ofMinutes(5), McpStdio.timeout("tools/call"));
        assertEquals(Duration.ofMinutes(5), McpStdio.timeout("tasks/get"));
    }
    // --- MCP review 2026-11-29 ---------------------------------------------------------------------------

    /**
     * Finding 3: a cancel that came after the user's Accept interrupted the apply: the edit landed, and the task said
     * "cancelled; nothing was changed". Once the call has committed, the cancel is refused and the result is the truth.
     */
    @Test
    void aCancelAfterTheUsersAcceptIsRefusedAndTheResultSaysWhatHappened() throws Exception {
        bridge.applying = new java.util.concurrent.CountDownLatch(1);
        String id = legacy(1, "tools/call", PROPOSE + ",\"task\":{}")
                .at("/result/task/taskId")
                .asText();
        bridge.asked.get(10, TimeUnit.SECONDS);
        bridge.answer.complete(new McpBridge.ProposalOutcome("accepted", ""));
        assertTrue(bridge.committed.get(10, TimeUnit.SECONDS), "the accepted edit goes on");
        JsonNode cancel = legacy(2, "tasks/cancel", "\"taskId\":\"" + id + "\"");
        assertTrue(cancel.has("error"), "too late to cancel: " + cancel);
        bridge.applying.countDown();
        JsonNode r = legacy(3, "tasks/result", "\"taskId\":\"" + id + "\"").get("result");
        assertEquals("accepted", payloadOutcome(r), r.toString());
        assertFalse(bridge.interrupted, "the apply was not interrupted");
    }

    /**
     * Finding 5: {@code notifications/cancelled} for a plain (not task) call was acknowledged and ignored, so the
     * proposal kept waiting for the user, and an Accept then applied an edit nobody waited for.
     */
    @Test
    void aCancelledPlainCallStopsWaitingForTheUser() throws Exception {
        CompletableFuture<JsonNode> call = CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return legacy(7, "tools/call", PROPOSE);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                OWN_THREAD);
        bridge.asked.get(10, TimeUnit.SECONDS);
        assertEquals(1, server.plainCallCountForTest());
        assertTrue(post(
                        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\","
                                + "\"params\":{\"requestId\":8,\"reason\":\"another call\"}}",
                        Map.of())
                .isNull());
        assertFalse(bridge.interrupted, "a cancel of another id stops nothing");
        post(
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\","
                        + "\"params\":{\"requestId\":7,\"reason\":\"user pressed Esc\"}}",
                Map.of());
        Await.until(() -> bridge.interrupted, "the proposal was interrupted (its tab closes)");
        assertTrue(call.get(10, TimeUnit.SECONDS).has("result"), "the call still answers, with nothing changed");
        Await.until(() -> server.plainCallCountForTest() == 0, "the call is forgotten");
    }

    /**
     * Finding 33 (low): the relay sends a call and its cancel on different connections, so the editor can read the
     * cancel first. A cancel from a client with a session id, naming no call yet, now stops the call when it comes;
     * one from a client without a session id (it could be anyone's) is not kept.
     */
    @Test
    void aCancelThatComesBeforeItsCallStillStopsIt() throws Exception {
        Map<String, String> relay = Map.of("Mcp-Session-Id", "relay-a");
        post(cancelled(9), relay);
        post(cancelled(10), Map.of());
        JsonNode first = post(toolCall(9), relay);
        assertTrue(bridge.interrupted, "the call its cancel came before stops at once");
        assertTrue(first.has("result"), "and still answers, with nothing changed");

        bridge.interrupted = false;
        bridge.asked = new CompletableFuture<>();
        CompletableFuture<JsonNode> anonymous = CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return post(toolCall(10), Map.of());
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                OWN_THREAD);
        bridge.asked.get(10, TimeUnit.SECONDS);
        assertFalse(bridge.interrupted, "a cancel without a session id, before its call, is not kept");
        post(cancelled(10), Map.of());
        Await.until(() -> bridge.interrupted, "a cancel while it runs still stops it");
        assertTrue(anonymous.get(10, TimeUnit.SECONDS).has("result"));
    }

    private static String cancelled(int id) {
        return "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":" + id + "}}";
    }

    private static String toolCall(int id) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"tools/call\",\"params\":{" + PROPOSE + "}}";
    }

    /** A client-posted JSON-RPC response is acknowledged with 202, not answered as an unknown method. */
    @Test
    void aResponseTheClientPostsIsAcknowledged() throws Exception {
        assertTrue(
                post("{\"jsonrpc\":\"2.0\",\"id\":5,\"result\":{}}", Map.of()).isNull());
    }

    /**
     * Finding 13 (low): a task whose work threw an Error stayed working, and tasks/result waited for good.
     *
     * <p>The Error must also stop at the task. It used to go on to the default uncaught-exception handler,
     * which in the test JVM is TestFX's: it kept the Error and failed the next class that waited through
     * TestFX ({@code MarkdownStreamCodeFxTest} in CI shard 5), with this test's "boom".
     */
    @Test
    void aTaskWhoseWorkThrowsAnErrorFails() throws Exception {
        List<Throwable> uncaught = new CopyOnWriteArrayList<>();
        AtomicReference<Thread> worker = new AtomicReference<>();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
            if (thread == worker.get()) {
                uncaught.add(failure);
            } else if (previous != null) {
                previous.uncaughtException(thread, failure);
            }
        });
        try {
            McpTasks store = new McpTasks(m, System::currentTimeMillis);
            McpTasks.Task t = store.start(
                    () -> {
                        worker.set(Thread.currentThread());
                        throw new AssertionError("boom");
                    },
                    null);
            t.done.get(10, TimeUnit.SECONDS);
            assertEquals("failed", store.legacyJson(t).get("status").asText());
            assertTrue(worker.get().join(Duration.ofSeconds(10)), "the task's thread did not end");
            assertEquals(List.of(), uncaught, "the tool's Error escaped the task as an uncaught exception");
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }
}
