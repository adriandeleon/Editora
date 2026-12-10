package com.editora.ai;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.claudecli.ClaudeCodeAgent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * The UI-facing AI facade (the {@code GitService} idiom): every request runs on a daemon executor,
 * streamed deltas + completion are posted to the FX thread, and a generation guard makes {@link #cancel}
 * (or a newer request) silently drop a stale stream. One in-flight request at a time is the intended
 * use — callers gate their own UI.
 */
public final class AiService {

    /** FX-thread callbacks for one streamed generation. */
    public interface Callbacks {
        /** The model the provider reports for this response, when available. */
        default void onModel(String model) {}

        void onText(String delta);

        void onDone(String stopReason);

        void onError(String message);
    }

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ai-service");
        t.setDaemon(true);
        return t;
    });

    private final AiClient client;
    /** False when the client is shared with other services, whose owner closes it. */
    private final boolean ownsClient;

    public AiService() {
        this(new AiClient(), true);
    }

    /** A service on a client shared with others: one connection pool (and selector thread) between them. */
    public AiService(AiClient shared) {
        this(shared, false);
    }

    private AiService(AiClient client, boolean ownsClient) {
        this.client = client;
        this.ownsClient = ownsClient;
    }

    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicLong generation = new AtomicLong();

    /** Streams one generation; a later {@link #cancel}/generate supersedes it (stale callbacks dropped). */
    public void generate(
            AiProvider provider,
            String endpoint,
            String apiKey,
            String model,
            String system,
            String user,
            Callbacks cb) {
        generate(provider, endpoint, apiKey, model, system, user, AiRequests.MAX_TOKENS, List.of(), cb);
    }

    /** The full form: an explicit output cap + stop sequences (inline completion stops at end-of-line). */
    public void generate(
            AiProvider provider,
            String endpoint,
            String apiKey,
            String model,
            String system,
            String user,
            int maxTokens,
            List<String> stopSequences,
            Callbacks cb) {
        long gen = generation.incrementAndGet();
        exec.submit(() -> client.stream(
                provider,
                endpoint,
                apiKey,
                AiRequests.requestFor(mapper, provider, model, system, user, maxTokens, stopSequences),
                () -> gen != generation.get(),
                new AiClient.Listener() {
                    @Override
                    public void onModel(String model) {
                        post(gen, () -> cb.onModel(model));
                    }

                    @Override
                    public void onText(String delta) {
                        post(gen, () -> cb.onText(delta));
                    }

                    @Override
                    public void onDone(String stopReason) {
                        post(gen, () -> cb.onDone(stopReason));
                    }

                    @Override
                    public void onError(String message) {
                        post(gen, () -> cb.onError(message));
                    }
                }));
    }

    /** Codex actions reuse the adapter command and login, but own a fresh text-only session. */
    public void generateCodex(List<String> command, String model, String system, String user, Callbacks cb) {
        long gen = generation.incrementAndGet();
        exec.submit(() -> new CodexAiClient()
                .run(
                        command,
                        model,
                        system + "\n\nUse only the supplied text. Return the requested answer without using tools.\n\n"
                                + user,
                        CodexAiClient.REQUEST_TIMEOUT,
                        () -> gen != generation.get(),
                        new AiClient.Listener() {
                            @Override
                            public void onModel(String model) {
                                post(gen, () -> cb.onModel(model));
                            }

                            @Override
                            public void onText(String delta) {
                                post(gen, () -> cb.onText(delta));
                            }

                            @Override
                            public void onDone(String reason) {
                                post(gen, () -> cb.onDone(reason));
                            }

                            @Override
                            public void onError(String message) {
                                post(gen, () -> cb.onError(message));
                            }
                        }));
    }

    /**
     * Claude Code CLI actions run {@code claude -p} once, signed in as the user, with every tool off. {@code binary}
     * finds the program (called on the worker, never the FX thread); {@code extra} is the rest of its command setting.
     */
    public void generateClaudeCli(
            Supplier<@Nullable Path> binary,
            List<String> extra,
            String model,
            String system,
            String user,
            Callbacks cb) {
        long gen = generation.incrementAndGet();
        exec.submit(() -> claudeCli(binary, extra)
                .run(
                        model,
                        system,
                        user,
                        ClaudeCliAiClient.REQUEST_TIMEOUT,
                        () -> gen != generation.get(),
                        new AiClient.Listener() {
                            @Override
                            public void onModel(String model) {
                                post(gen, () -> cb.onModel(model));
                            }

                            @Override
                            public void onText(String delta) {
                                post(gen, () -> cb.onText(delta));
                            }

                            @Override
                            public void onDone(String reason) {
                                post(gen, () -> cb.onDone(reason));
                            }

                            @Override
                            public void onError(String message) {
                                post(gen, () -> cb.onError(message));
                            }
                        }));
    }

    /** Checks that the Claude Code CLI is there and signed in, without spending a generation. */
    public void pingClaudeCli(Supplier<@Nullable Path> binary, List<String> extra, Consumer<Ping> cb) {
        exec.submit(() -> claudeCli(binary, extra)
                .run(
                        "",
                        "",
                        null,
                        AiClient.PING_TIMEOUT,
                        () -> Thread.currentThread().isInterrupted(),
                        new AiClient.Listener() {
                            @Override
                            public void onText(String delta) {}

                            @Override
                            public void onDone(String reason) {
                                Platform.runLater(() -> cb.accept(new Ping("end_turn".equals(reason), reason)));
                            }

                            @Override
                            public void onError(String message) {
                                Platform.runLater(() -> cb.accept(new Ping(false, message)));
                            }
                        }));
    }

    private static ClaudeCliAiClient claudeCli(Supplier<@Nullable Path> binary, List<String> extra) {
        return new ClaudeCliAiClient(binary, extra, ClaudeCodeAgent::startIsolated, Os.isWindows());
    }

    /** Checks Codex startup/authentication/model without spending a generation or interrupting an action. */
    public void pingCodex(List<String> command, String model, Consumer<Ping> cb) {
        exec.submit(() -> new CodexAiClient()
                .run(
                        command,
                        model,
                        null,
                        AiClient.PING_TIMEOUT,
                        () -> Thread.currentThread().isInterrupted(),
                        new AiClient.Listener() {
                            @Override
                            public void onText(String delta) {}

                            @Override
                            public void onDone(String reason) {
                                Platform.runLater(() -> cb.accept(new Ping("end_turn".equals(reason), reason)));
                            }

                            @Override
                            public void onError(String message) {
                                Platform.runLater(() -> cb.accept(new Ping(false, message)));
                            }
                        }));
    }

    /** The result of a connection check: whether the endpoint accepted a minimal request, plus a message
     *  (a stop reason on success, or the HTTP/connection error on failure). */
    public record Ping(boolean ok, String message) {}

    /**
     * Sends a tiny (1-token) request to verify the provider/endpoint/key/model actually work — the
     * Settings green/red health check. Never touches the generation counter, so it can't cancel (or be
     * cancelled by) a real generation; the result is posted to the FX thread exactly once.
     */
    public void ping(AiProvider provider, String endpoint, String apiKey, String model, Consumer<Ping> cb) {
        exec.submit(() -> {
            String error = client.check(
                    provider, endpoint, apiKey, AiRequests.pingRequest(mapper, provider, model), AiClient.PING_TIMEOUT);
            Platform.runLater(() -> cb.accept(new Ping(error == null, error == null ? "" : error)));
        });
    }

    /** Cancels the in-flight generation (the reader stops at the next event boundary). */
    public void cancel() {
        generation.incrementAndGet();
    }

    /** Runs {@code action} on FX unless a newer generation superseded {@code gen}. */
    private void post(long gen, Runnable action) {
        if (gen == generation.get()) {
            Platform.runLater(() -> {
                if (gen == generation.get()) {
                    action.run();
                }
            });
        }
    }

    public void shutdown() {
        cancel();
        exec.shutdownNow();
        if (ownsClient) {
            client.close();
        }
    }
}
