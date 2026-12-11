package com.editora.harness;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

/**
 * A loopback stand-in for an OpenAI-compatible chat-completions server: each request takes the next scripted
 * reply. It records every request body and its Authorization header, so tests check what the agent sent without
 * contacting a paid service.
 */
public final class FakeModelServer implements AutoCloseable {

    /** One scripted reply: a status, its body (SSE for 200), and whether it stalls after the first part. */
    public record Reply(int status, String body, String rest, CountDownLatch release) {
        public static Reply sse(String body) {
            return new Reply(200, body, "", new CountDownLatch(0));
        }

        public static Reply error(int status, String json) {
            return new Reply(status, json, "", new CountDownLatch(0));
        }

        /** Sends {@code first}, then waits for {@code release} (or the client hanging up) before {@code rest}. */
        public static Reply stalling(String first, String rest, CountDownLatch release) {
            return new Reply(200, first, rest, release);
        }
    }

    private static final ObjectMapper M = new ObjectMapper();

    private final HttpServer server;
    private final BlockingQueue<Reply> replies = new LinkedBlockingQueue<>();
    public final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    public final List<String> authorizations = new CopyOnWriteArrayList<>();

    public FakeModelServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            JsonNode request = M.readTree(body);
            requests.add(request);
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            authorizations.add(auth == null ? "" : auth);
            java.util.function.Function<JsonNode, Reply> route = router;
            Reply reply = route == null ? null : route.apply(request);
            try {
                if (reply == null) {
                    reply = replies.poll(30, TimeUnit.SECONDS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (reply == null) {
                reply = Reply.error(500, "{\"error\":{\"message\":\"no scripted reply\"}}");
            }
            exchange.getResponseHeaders()
                    .set("Content-Type", reply.status() == 200 ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(reply.status(), 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(reply.body().getBytes(StandardCharsets.UTF_8));
                out.flush();
                if (reply.release().getCount() > 0) {
                    reply.release().await(30, TimeUnit.SECONDS);
                }
                out.write(reply.rest().getBytes(StandardCharsets.UTF_8));
            } catch (IOException | InterruptedException e) {
                // the client hung up: a stopped turn
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "fake-model-server");
            t.setDaemon(true);
            return t;
        }));
        server.start();
    }

    public String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
    }

    /**
     * Answers each request with {@code route}'s reply for its body, before the scripted ones (null from it: the next
     * scripted reply). For several chats on one server, whose requests come in no fixed order.
     */
    public FakeModelServer route(java.util.function.Function<JsonNode, Reply> route) {
        router = route;
        return this;
    }

    private volatile java.util.function.@org.jspecify.annotations.Nullable Function<JsonNode, Reply> router;

    public FakeModelServer reply(Reply r) {
        replies.add(r);
        return this;
    }

    /** A complete streamed answer: the text in two chunks, a finish reason, usage, and [DONE]. */
    public static String answer(String text, long promptTokens, long completionTokens) {
        int half = text.length() / 2;
        return chunk("{\"content\":" + q(text.substring(0, half)) + "}", null)
                + chunk("{\"content\":" + q(text.substring(half)) + "}", "stop")
                + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":" + promptTokens + ",\"completion_tokens\":"
                + completionTokens + "}}\n\n"
                + "data: [DONE]\n\n";
    }

    /** A reply that only calls one tool, then ends with usage and [DONE]. */
    public static String toolCall(String id, String name, String argumentsJson) {
        return chunk(
                        "{\"tool_calls\":[{\"index\":0,\"id\":" + q(id)
                                + ",\"type\":\"function\",\"function\":{\"name\":" + q(name) + ",\"arguments\":"
                                + q(argumentsJson) + "}}]}",
                        "tool_calls")
                + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":5}}\n\n"
                + "data: [DONE]\n\n";
    }

    public static String chunk(String delta, String finish) {
        return "data: {\"choices\":[{\"delta\":" + delta + ",\"finish_reason\":" + (finish == null ? "null" : q(finish))
                + "}]}\n\n";
    }

    public static String q(String s) {
        try {
            return M.writeValueAsString(s);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
