package com.editora.harness;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import com.editora.ai.AiEndpoints;
import com.editora.ai.SseParser;
import com.editora.io.LazyHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Sends one streamed chat-completions request and reads the reply through {@link ChatStream}. Blocking: the agent
 * calls it from its turn thread. Dependency-free (the JDK's {@link HttpClient}), like {@code ai.AiClient}.
 *
 * <p>A turn can be stopped at any point through its {@link Turn}: before the headers arrive (the request future is
 * cancelled) or mid-stream (the body is closed under the reader). A stream that goes quiet for
 * {@link #idleTimeout} is closed the same way, so a dead connection cannot hold a turn forever.
 */
public final class ModelClient implements AutoCloseable {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    /** How long a reasoning model may think before its first byte, and between bytes after that. */
    static final Duration DEFAULT_IDLE_TIMEOUT = Duration.ofSeconds(180);

    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "agent-model-watchdog");
        t.setDaemon(true);
        return t;
    });

    /**
     * Why a request failed, in words the panel can show; its {@link Endurance.Kind} says whether another try may
     * work, and {@code retryAfterMillis} what the provider asked to wait (null when it did not say).
     */
    public static final class ModelException extends Exception {
        private final Endurance.Kind kind;
        private final @Nullable Long retryAfterMillis;

        public ModelException(String message) {
            this(message, Endurance.Kind.OTHER, null);
        }

        ModelException(String message, Endurance.Kind kind, @Nullable Long retryAfterMillis) {
            super(message);
            this.kind = kind;
            this.retryAfterMillis = retryAfterMillis;
        }

        Endurance.Kind kind() {
            return kind;
        }

        @Nullable
        Long retryAfterMillis() {
            return retryAfterMillis;
        }
    }

    /** The turn was stopped. */
    public static final class Stopped extends Exception {
        public Stopped() {
            super("stopped");
        }
    }

    /** What a finished request produced. */
    public record Result(
            String text,
            @Nullable String finishReason,
            Usage usage,
            @Nullable String model,
            java.util.List<ChatRequests.ToolCall> toolCalls) {}

    /** A handle to stop the request in flight from another thread. One per turn; reusable across its requests. */
    public static final class Turn {
        private volatile boolean stopped;
        private volatile @Nullable CompletableFuture<?> pending;
        private volatile @Nullable InputStream body;

        /** Stops the request in flight, and every later one on this turn. */
        public void stop() {
            stopped = true;
            CompletableFuture<?> p = pending;
            if (p != null) {
                p.cancel(true);
            }
            closeBody();
        }

        public boolean stopped() {
            return stopped;
        }

        private void closeBody() {
            InputStream b = body;
            if (b != null) {
                try {
                    b.close();
                } catch (IOException ignored) {
                    // closing is all that matters
                }
            }
        }
    }

    private final ObjectMapper mapper = new ObjectMapper();
    private final LazyHttpClient http = new LazyHttpClient(
            () -> HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
    private final Duration idleTimeout;

    public ModelClient() {
        this(DEFAULT_IDLE_TIMEOUT);
    }

    ModelClient(Duration idleTimeout) {
        this.idleTimeout = idleTimeout;
    }

    @Override
    public void close() {
        http.close();
    }

    /**
     * Sends {@code request} to {@code endpoint} and streams the reply into {@code listener}. Returns once the
     * reply ended; throws {@link Stopped} when {@code turn} stopped it, {@link ModelException} for anything the
     * provider or the network refused.
     */
    public Result stream(String endpoint, String apiKey, JsonNode request, Turn turn, ChatStream.Listener listener)
            throws ModelException, Stopped {
        if (endpoint.isBlank()) {
            throw new ModelException("No endpoint is set for the Editora Agent's provider.");
        }
        if (!apiKey.isBlank() && AiEndpoints.isCleartextRemote(endpoint)) {
            throw new ModelException("Refusing to send the API key over plain http to " + AiEndpoints.hostOf(endpoint)
                    + ". Use an https endpoint.");
        }
        HttpRequest.Builder b;
        try {
            b = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(idleTimeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(request.toString(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new ModelException("The endpoint is not a valid URL: " + endpoint);
        }
        if (!apiKey.isBlank()) {
            b.header("Authorization", "Bearer " + apiKey.strip());
        }
        if (turn.stopped()) {
            throw new Stopped();
        }
        CompletableFuture<HttpResponse<InputStream>> future =
                http.get().sendAsync(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        turn.pending = future;
        HttpResponse<InputStream> response;
        try {
            response = future.get();
        } catch (CancellationException e) {
            throw new Stopped();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Stopped();
        } catch (ExecutionException e) {
            if (turn.stopped()) {
                throw new Stopped();
            }
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new ModelException(
                    "Could not reach " + AiEndpoints.hostOf(endpoint) + ": " + describe(cause),
                    Endurance.Kind.TRANSIENT,
                    null);
        } finally {
            turn.pending = null;
        }
        InputStream body = response.body();
        turn.body = body;
        try {
            if (turn.stopped()) {
                throw new Stopped();
            }
            if (response.statusCode() / 100 != 2) {
                String message = httpError(response.statusCode(), body);
                throw new ModelException(
                        message,
                        Endurance.classify(response.statusCode(), message),
                        Endurance.retryAfterMillis(
                                response.headers().firstValue("retry-after").orElse(null)));
            }
            return read(body, turn, listener);
        } finally {
            turn.body = null;
            try {
                body.close();
            } catch (IOException ignored) {
                // done with it
            }
        }
    }

    private Result read(InputStream body, Turn turn, ChatStream.Listener listener) throws ModelException, Stopped {
        StringBuilder text = new StringBuilder();
        ChatStream stream = new ChatStream(new ChatStream.Listener() {
            @Override
            public void onText(String delta) {
                text.append(delta);
                listener.onText(delta);
            }

            @Override
            public void onReasoning(String delta) {
                listener.onReasoning(delta);
            }
        });
        long[] lastRead = {System.nanoTime()};
        boolean[] idled = {false};
        ScheduledFuture<?> watchdog = WATCHDOG.scheduleWithFixedDelay(
                () -> {
                    if (System.nanoTime() - lastRead[0] > idleTimeout.toNanos()) {
                        idled[0] = true;
                        turn.closeBody();
                    }
                },
                1,
                1,
                TimeUnit.SECONDS);
        SseParser sse = new SseParser();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String line;
            boolean more = true;
            while (more && (line = r.readLine()) != null) {
                lastRead[0] = System.nanoTime();
                SseParser.Event event = sse.feed(line);
                if (event != null) {
                    more = stream.feed(event.data());
                }
            }
        } catch (IOException e) {
            if (turn.stopped()) {
                throw new Stopped();
            }
            if (idled[0]) {
                throw new ModelException("The model sent nothing for " + idleTimeout.toSeconds() + " seconds.");
            }
            throw new ModelException("The connection broke: " + describe(e), Endurance.Kind.TRANSIENT, null);
        } finally {
            watchdog.cancel(false);
        }
        if (turn.stopped()) {
            throw new Stopped();
        }
        if (stream.error() != null) {
            throw new ModelException("The provider reported an error: " + stream.error());
        }
        if (!stream.done() && stream.finishReason() == null) {
            throw new ModelException("The reply ended before it was complete.", Endurance.Kind.TRANSIENT, null);
        }
        return new Result(text.toString(), stream.finishReason(), stream.usage(), stream.model(), stream.toolCalls());
    }

    /** "HTTP 401: Authentication failed" from an error body in the OpenAI shape, or its first line otherwise. */
    private String httpError(int status, InputStream body) {
        String text;
        try {
            text = new String(body.readNBytes(64 * 1024), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            text = "";
        }
        String message = text;
        try {
            JsonNode json = mapper.readTree(text);
            if (json != null && json.has("error")) {
                JsonNode e = json.get("error");
                message = e.isTextual() ? e.asText() : e.path("message").asText(text);
            }
        } catch (Exception ignored) {
            // not JSON: keep the text
        }
        int nl = message.indexOf('\n');
        if (nl >= 0) {
            message = message.substring(0, nl);
        }
        if (message.length() > 300) {
            message = message.substring(0, 300) + "…";
        }
        String hint = status == 401 || status == 403 ? " Check the Editora Agent's API key in Settings → AI." : "";
        return "HTTP " + status + (message.isEmpty() ? "" : ": " + message) + "." + hint;
    }

    private static String describe(Throwable t) {
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
    }
}
