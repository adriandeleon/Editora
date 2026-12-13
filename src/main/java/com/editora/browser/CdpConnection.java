package com.editora.browser;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The Chrome DevTools protocol's messages over one connection, with no socket of its own: calls get an id and a
 * future, replies complete them (a {@code result}, or an {@code error} as {@link CallFailed}), and everything else is
 * an {@link Event}. A tab's calls and events carry its {@code sessionId} ({@code Target.attachToTarget} with {@code
 * flatten: true}), so every tab shares the browser's one socket.
 *
 * <p>Every call times out ({@link TimeoutException}) after the connection's timeout unless given its own. When the
 * socket closes, every pending call fails with {@link Closed}, and so does every call after it. Pure: the {@link
 * Transport} sends text, and whatever reads the socket hands each message to {@link #received} and its end to {@link
 * #closed}. Thread-safe.
 */
final class CdpConnection {

    private static final Logger LOG = Logger.getLogger(CdpConnection.class.getName());

    /** Where the messages go: a WebSocket ({@link CdpSocket}), or a test's recorder. */
    interface Transport {
        /** Sends one whole message. May throw when the socket is gone. */
        void send(String text);

        /** Closes the socket; {@link #closed} follows from whoever reads it. */
        void close();
    }

    /** A message that answers no call: {@code method} and {@code params}, and the tab's session when it is a tab's. */
    record Event(@Nullable String sessionId, String method, JsonNode params) {}

    /** The protocol answered a call with an error. */
    static final class CallFailed extends Exception {
        private final int code;

        CallFailed(String method, int code, String message) {
            super(method + ": " + message + " (" + code + ")");
            this.code = code;
        }

        int code() {
            return code;
        }
    }

    /** A call waiting for its reply. */
    private record Pending(String method, CompletableFuture<JsonNode> reply) {}

    /** The connection closed: the call was pending then, or came after. */
    static final class Closed extends Exception {
        Closed(String why) {
            super(why);
        }
    }

    private final ObjectMapper json = new ObjectMapper();
    private final Transport transport;
    private final Duration timeout;
    private final AtomicLong ids = new AtomicLong();
    private final Map<Long, Pending> pending = new ConcurrentHashMap<>();
    private final List<Consumer<Event>> listeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<String>> closeListeners = new CopyOnWriteArrayList<>();
    private volatile @Nullable String closedWhy;

    CdpConnection(Transport transport, Duration timeout) {
        this.transport = transport;
        this.timeout = timeout;
    }

    /** {@link #call(String, String, ObjectNode, Duration)} with the connection's timeout. */
    CompletableFuture<JsonNode> call(@Nullable String sessionId, String method, @Nullable ObjectNode params) {
        return call(sessionId, method, params, timeout);
    }

    /**
     * Sends {@code method} to the browser ({@code sessionId} null) or to a tab's session. The future completes with
     * the reply's {@code result} (an empty object when it has none), or fails with {@link CallFailed}, {@link Closed}
     * or {@link TimeoutException} after {@code within}.
     */
    CompletableFuture<JsonNode> call(
            @Nullable String sessionId, String method, @Nullable ObjectNode params, Duration within) {
        long id = ids.incrementAndGet();
        CompletableFuture<JsonNode> reply = new CompletableFuture<>();
        String why = closedWhy;
        if (why != null) {
            reply.completeExceptionally(new Closed(why));
            return reply;
        }
        pending.put(id, new Pending(method, reply));
        reply.whenComplete((r, e) -> pending.remove(id));
        why = closedWhy;
        if (why != null) { // closed while it was being added: closed() may have missed it
            reply.completeExceptionally(new Closed(why));
            return reply;
        }
        reply.orTimeout(Math.max(1, within.toMillis()), TimeUnit.MILLISECONDS);
        ObjectNode message = json.createObjectNode();
        message.put("id", id);
        message.put("method", method);
        message.set("params", params == null ? json.createObjectNode() : params);
        if (sessionId != null) {
            message.put("sessionId", sessionId);
        }
        try {
            transport.send(json.writeValueAsString(message));
        } catch (JsonProcessingException | RuntimeException e) {
            reply.completeExceptionally(new Closed("could not send " + method + ": " + e));
        }
        return reply;
    }

    /** A new, empty params object for a call. */
    ObjectNode params() {
        return json.createObjectNode();
    }

    /** {@code listener} hears every event from now on, on the socket's thread; run what it returns to stop. */
    Runnable onEvent(Consumer<Event> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** {@code listener} hears why the connection closed, once; at once when it already has. */
    void onClose(Consumer<String> listener) {
        closeListeners.add(listener);
        String why = closedWhy;
        if (why != null && closeListeners.remove(listener)) {
            listener.accept(why);
        }
    }

    /** One whole message from the browser: a reply completes its call, anything else goes to the listeners. */
    void received(String text) {
        JsonNode message;
        try {
            message = json.readTree(text);
        } catch (JsonProcessingException e) {
            LOG.log(Level.FINE, "CDP: unreadable message dropped", e);
            return;
        }
        if (message == null || !message.isObject()) {
            return;
        }
        JsonNode id = message.get("id");
        if (id != null && id.canConvertToLong()) {
            Pending call = pending.remove(id.asLong());
            if (call == null) {
                return; // timed out already, or not ours
            }
            CompletableFuture<JsonNode> reply = call.reply();
            JsonNode error = message.get("error");
            if (error != null && error.isObject()) {
                String words = error.path("message").asText("error");
                JsonNode data = error.get("data");
                reply.completeExceptionally(new CallFailed(
                        call.method(),
                        error.path("code").asInt(),
                        data != null && data.isTextual() ? words + ": " + data.asText() : words));
            } else {
                JsonNode result = message.get("result");
                reply.complete(result == null || result.isNull() ? json.createObjectNode() : result);
            }
            return;
        }
        JsonNode method = message.get("method");
        if (method == null || !method.isTextual()) {
            return;
        }
        JsonNode session = message.get("sessionId");
        JsonNode params = message.get("params");
        Event event = new Event(
                session != null && session.isTextual() ? session.asText() : null,
                method.asText(),
                params == null || params.isNull() ? json.createObjectNode() : params);
        for (Consumer<Event> l : listeners) {
            try {
                l.accept(event);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "CDP: an event listener failed on " + event.method(), e);
            }
        }
    }

    /** The socket closed ({@code why}): every pending call fails, every later one too. The first reason is kept. */
    void closed(String why) {
        synchronized (this) {
            if (closedWhy != null) {
                return;
            }
            closedWhy = why;
        }
        for (Pending call : new ArrayList<>(pending.values())) {
            call.reply().completeExceptionally(new Closed(why));
        }
        pending.clear();
        List<Consumer<String>> heard = new ArrayList<>(closeListeners);
        closeListeners.clear();
        for (Consumer<String> l : heard) {
            try {
                l.accept(why);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "CDP: a close listener failed", e);
            }
        }
    }

    /** Whether the connection has closed. */
    boolean isClosed() {
        return closedWhy != null;
    }

    /** Closes the socket and the connection. */
    void close() {
        try {
            transport.close();
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "CDP: closing the socket failed", e);
        }
        closed("closed by Editora");
    }

    /** How many calls wait for a reply (tests). */
    int pendingForTest() {
        return pending.size();
    }
}
