package com.editora.browser;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The DevTools protocol's message layer, fed the messages Chrome 158 sent in a recorded session (ids, results, errors,
 * events, a flattened tab session), with no browser and no socket.
 */
class CdpConnectionTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration LONG = Duration.ofSeconds(30);

    /** What the connection sent, and whether it closed the socket. */
    private static final class Recorder implements CdpConnection.Transport {
        final List<String> sent = new ArrayList<>();
        boolean closed;
        boolean failSends;

        @Override
        public void send(String text) {
            if (failSends) {
                throw new IllegalStateException("socket gone");
            }
            sent.add(text);
        }

        @Override
        public void close() {
            closed = true;
        }

        JsonNode last() throws Exception {
            return JSON.readTree(sent.get(sent.size() - 1));
        }
    }

    @Test
    void aCallGetsTheNextIdAndItsResultCompletesIt() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        ObjectNode params = cdp.params();
        params.put("url", "about:blank");

        CompletableFuture<JsonNode> created = cdp.call(null, "Target.createTarget", params);
        JsonNode sent = out.last();
        assertEquals(1, sent.get("id").asInt());
        assertEquals("Target.createTarget", sent.get("method").asText());
        assertEquals("about:blank", sent.get("params").get("url").asText());
        assertFalse(sent.has("sessionId"), "a browser-level call carries no session");

        CompletableFuture<JsonNode> second = cdp.call(null, "Target.getTargets", null);
        assertEquals(2, out.last().get("id").asInt());
        assertTrue(out.last().get("params").isObject(), "params is always an object");

        // Recorded: the answers can come in any order.
        cdp.received("{\"id\":2,\"result\":{\"targetInfos\":[]}}");
        cdp.received("{\"id\":1,\"result\":{\"targetId\":\"6C1F0E5A9D3B4C2A8E7F6D5C4B3A2918\"}}");
        assertEquals(
                "6C1F0E5A9D3B4C2A8E7F6D5C4B3A2918",
                created.get().get("targetId").asText());
        assertTrue(second.get().get("targetInfos").isArray());
        assertEquals(0, cdp.pendingForTest());
    }

    @Test
    void aTabsCallsCarryItsFlattenedSessionAndItsEventsSayWhichSession() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        List<CdpConnection.Event> heard = new ArrayList<>();
        Runnable stop = cdp.onEvent(heard::add);

        ObjectNode attach = cdp.params();
        attach.put("targetId", "6C1F");
        attach.put("flatten", true);
        CompletableFuture<JsonNode> attached = cdp.call(null, "Target.attachToTarget", attach);
        assertTrue(out.last().get("params").get("flatten").asBoolean());
        // Recorded: Chrome announces the attach as an event before it answers the call.
        cdp.received("{\"method\":\"Target.attachedToTarget\",\"params\":{\"sessionId\":\"A1B2\",\"targetInfo\":"
                + "{\"targetId\":\"6C1F\",\"type\":\"page\",\"title\":\"about:blank\",\"url\":\"about:blank\"},"
                + "\"waitingForDebugger\":false}}");
        cdp.received("{\"id\":1,\"result\":{\"sessionId\":\"A1B2\"}}");
        String session = attached.get().get("sessionId").asText();

        CompletableFuture<JsonNode> nav = cdp.call(session, "Page.navigate", null);
        assertEquals("A1B2", out.last().get("sessionId").asText());
        cdp.received("{\"method\":\"Page.lifecycleEvent\",\"params\":{\"frameId\":\"F1\",\"loaderId\":\"L9\","
                + "\"name\":\"load\",\"timestamp\":1234.5},\"sessionId\":\"A1B2\"}");
        cdp.received("{\"id\":2,\"result\":{\"frameId\":\"F1\",\"loaderId\":\"L9\"},\"sessionId\":\"A1B2\"}");
        assertEquals("L9", nav.get().get("loaderId").asText());

        assertEquals(2, heard.size());
        assertNull(heard.get(0).sessionId(), "the attach event is the browser's");
        assertEquals("Target.attachedToTarget", heard.get(0).method());
        assertEquals("A1B2", heard.get(1).sessionId());
        assertEquals("load", heard.get(1).params().get("name").asText());

        stop.run();
        cdp.received("{\"method\":\"Page.loadEventFired\",\"params\":{\"timestamp\":1}}");
        assertEquals(2, heard.size(), "a listener that stopped hears nothing more");
    }

    @Test
    void anErrorReplyFailsTheCallWithTheProtocolsWords() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        CompletableFuture<JsonNode> close = cdp.call(null, "Target.closeTarget", null);
        // Recorded: closing a target that is gone.
        cdp.received("{\"id\":1,\"error\":{\"code\":-32602,\"message\":\"No target with given id found\"}}");
        ExecutionException e = assertThrows(ExecutionException.class, close::get);
        CdpConnection.CallFailed failed = assertInstanceOf(CdpConnection.CallFailed.class, e.getCause());
        assertEquals(-32602, failed.code());
        assertEquals("Target.closeTarget: No target with given id found (-32602)", failed.getMessage());

        CompletableFuture<JsonNode> eval = cdp.call(null, "Runtime.evaluate", null);
        cdp.received("{\"id\":2,\"error\":{\"code\":-32000,\"message\":\"Invalid parameters\","
                + "\"data\":\"Failed to deserialize params.expression\"}}");
        ExecutionException e2 = assertThrows(ExecutionException.class, eval::get);
        assertTrue(e2.getCause().getMessage().contains("Failed to deserialize params.expression"), "the data too");
    }

    @Test
    void aCallWithNoAnswerTimesOutAndALateAnswerIsDropped() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        CompletableFuture<JsonNode> slow = cdp.call(null, "Page.navigate", null, Duration.ofMillis(20));
        ExecutionException e = assertThrows(ExecutionException.class, slow::get);
        assertInstanceOf(TimeoutException.class, e.getCause());
        assertEquals(0, cdp.pendingForTest(), "a timed-out call is forgotten");
        cdp.received("{\"id\":1,\"result\":{}}"); // too late: nothing to complete, nothing thrown
        BrowserException b = assertThrows(
                BrowserException.class, () -> CdpEngine.await(slow, "Page.navigate", Duration.ofMillis(20)));
        assertEquals(BrowserException.Reason.TIMEOUT, b.reason());
        assertEquals("Page.navigate had no answer in 20 ms", b.detail());
    }

    @Test
    void aClosedSocketFailsEveryPendingCallAndEveryLaterOne() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        List<String> why = new ArrayList<>();
        cdp.onClose(why::add);
        CompletableFuture<JsonNode> a = cdp.call(null, "Target.getTargets", null);
        CompletableFuture<JsonNode> b = cdp.call("S1", "Page.navigate", null);

        cdp.closed("the DevTools socket closed (1006)");
        cdp.closed("a second reason is not kept");
        for (CompletableFuture<JsonNode> call : List.of(a, b)) {
            ExecutionException e = assertThrows(ExecutionException.class, call::get);
            assertInstanceOf(CdpConnection.Closed.class, e.getCause());
            assertEquals("the DevTools socket closed (1006)", e.getCause().getMessage());
        }
        assertEquals(List.of("the DevTools socket closed (1006)"), why);
        assertTrue(cdp.isClosed());

        int sent = out.sent.size();
        CompletableFuture<JsonNode> later = cdp.call(null, "Target.getTargets", null);
        assertTrue(later.isCompletedExceptionally());
        assertEquals(sent, out.sent.size(), "nothing is sent on a closed connection");
        BrowserException gone =
                assertThrows(BrowserException.class, () -> CdpEngine.await(later, "Target.getTargets", LONG));
        assertEquals(BrowserException.Reason.EXITED, gone.reason());

        List<String> lateListener = new ArrayList<>();
        cdp.onClose(lateListener::add);
        assertEquals(List.of("the DevTools socket closed (1006)"), lateListener, "a late listener hears it at once");
    }

    @Test
    void closeClosesTheSocketAndASendThatThrowsFailsOnlyThatCall() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        out.failSends = true;
        CompletableFuture<JsonNode> lost = cdp.call(null, "Target.getTargets", null);
        ExecutionException e = assertThrows(ExecutionException.class, lost::get);
        assertInstanceOf(CdpConnection.Closed.class, e.getCause());
        assertFalse(cdp.isClosed(), "the reader decides when the socket is gone");

        cdp.close();
        assertTrue(out.closed);
        assertTrue(cdp.isClosed());
    }

    @Test
    void garbageAndMessagesThatAreNotOursAreIgnored() throws Exception {
        Recorder out = new Recorder();
        CdpConnection cdp = new CdpConnection(out, LONG);
        List<CdpConnection.Event> heard = new ArrayList<>();
        cdp.onEvent(e -> {
            heard.add(e);
            throw new IllegalStateException("a listener that fails does not stop the others");
        });
        cdp.onEvent(heard::add);
        CompletableFuture<JsonNode> call = cdp.call(null, "Target.getTargets", null);
        cdp.received("not json");
        cdp.received("[1,2]");
        cdp.received("{\"id\":99,\"result\":{}}");
        cdp.received("{\"params\":{}}");
        cdp.received("{\"method\":\"Target.targetDestroyed\",\"params\":null}");
        assertFalse(call.isDone());
        assertEquals(2, heard.size());
        assertTrue(heard.get(0).params().isObject(), "a null params reads as an empty object");
        cdp.received("{\"id\":1}");
        assertTrue(call.get().isObject(), "a reply with no result is an empty one");
    }

    @Test
    void theReasonsHaveWords() {
        for (BrowserException.Reason r : BrowserException.Reason.values()) {
            BrowserException e = new BrowserException(r, "/usr/bin/chrome");
            assertFalse(e.userMessage().equals(r.messageKey()), r + " has a sentence in the catalog");
            assertEquals(r, e.reason());
        }
        assertTrue(new BrowserException(BrowserException.Reason.NOT_FOUND, "/opt/x/chrome")
                .userMessage()
                .contains("/opt/x/chrome"));
    }
}
