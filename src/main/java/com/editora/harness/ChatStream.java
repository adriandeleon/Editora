package com.editora.harness;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Reads the {@code data:} payloads of a streamed OpenAI-compatible chat completion, one at a time, and hands the
 * parts to a {@link Listener}: answer text, reasoning text (DeepSeek's {@code reasoning_content}, OpenRouter's
 * {@code reasoning}), the finish reason and the usage. Pure and unit-tested; {@link ModelClient} feeds it.
 */
public final class ChatStream {

    /** What a stream produced. Called on the reading thread. */
    public interface Listener {
        void onText(String delta);

        void onReasoning(String delta);
    }

    private final ObjectMapper mapper = new ObjectMapper();
    private final Listener listener;
    private @Nullable String finishReason;
    private Usage usage = Usage.NONE;
    private @Nullable String error;
    private boolean done;
    private @Nullable String model;
    /** Tool calls as they arrive, by their {@code index}: id and name come once, the arguments in pieces. */
    private final java.util.TreeMap<Integer, String[]> calls = new java.util.TreeMap<>();

    public ChatStream(Listener listener) {
        this.listener = listener;
    }

    /** Feeds one event's data. Returns false once the stream says it is over ({@code [DONE]}) or failed. */
    public boolean feed(String data) {
        String d = data.strip();
        if (d.isEmpty()) {
            return true;
        }
        if (d.equals("[DONE]")) {
            done = true;
            return false;
        }
        JsonNode chunk;
        try {
            chunk = mapper.readTree(d);
        } catch (Exception e) {
            return true; // a provider's keep-alive or comment in an unexpected shape: skip it
        }
        if (chunk == null || !chunk.isObject()) {
            return true;
        }
        if (chunk.hasNonNull("error")) {
            JsonNode e = chunk.get("error");
            error = e.isTextual() ? e.asText() : e.path("message").asText("the provider reported an error");
            return false;
        }
        if (model == null && chunk.hasNonNull("model")) {
            model = chunk.get("model").asText();
        }
        for (JsonNode choice : chunk.path("choices")) {
            JsonNode delta = choice.path("delta");
            String reasoning = text(delta, "reasoning_content");
            if (reasoning == null) {
                reasoning = text(delta, "reasoning");
            }
            if (reasoning != null && !reasoning.isEmpty()) {
                listener.onReasoning(reasoning);
            }
            String content = text(delta, "content");
            if (content != null && !content.isEmpty()) {
                listener.onText(content);
            }
            for (JsonNode call : delta.path("tool_calls")) {
                int index = call.path("index").asInt(calls.size());
                String[] parts = calls.computeIfAbsent(index, i -> new String[] {"", "", ""});
                String id = text(call, "id");
                if (id != null && !id.isEmpty()) {
                    parts[0] = id;
                }
                JsonNode fn = call.path("function");
                String name = text(fn, "name");
                if (name != null && !name.isEmpty()) {
                    parts[1] = parts[1].isEmpty() ? name : parts[1];
                }
                String args = text(fn, "arguments");
                if (args != null) {
                    parts[2] += args;
                }
            }
            String finish = text(choice, "finish_reason");
            if (finish != null && !finish.isEmpty()) {
                finishReason = finish;
            }
        }
        if (chunk.hasNonNull("usage")) {
            usage = parseUsage(chunk.get("usage"));
        }
        return true;
    }

    /** Reads a usage object: OpenAI's {@code prompt_tokens_details.cached_tokens} or DeepSeek's cache-hit count. */
    static Usage parseUsage(JsonNode u) {
        long prompt = u.path("prompt_tokens").asLong(0);
        long completion = u.path("completion_tokens").asLong(0);
        long cached = u.path("prompt_tokens_details").path("cached_tokens").asLong(0);
        if (cached == 0) {
            cached = u.path("prompt_cache_hit_tokens").asLong(0);
        }
        Double cost =
                u.hasNonNull("cost") && u.get("cost").isNumber() ? u.get("cost").asDouble() : null;
        return new Usage(prompt, cached, completion, cost);
    }

    private static @Nullable String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    /** {@code stop}, {@code length}, … or null when the stream ended without one. */
    public @Nullable String finishReason() {
        return finishReason;
    }

    public Usage usage() {
        return usage;
    }

    /** The provider's in-stream error message, if it sent one. */
    public @Nullable String error() {
        return error;
    }

    /** Whether the stream ended with {@code [DONE]}. */
    public boolean done() {
        return done;
    }

    /**
     * The tool calls the reply asked for, in order. A call the provider sent without an id gets one, so its result
     * can name it; a call without a name is dropped (nothing could answer it).
     */
    public java.util.List<ChatRequests.ToolCall> toolCalls() {
        java.util.List<ChatRequests.ToolCall> out = new java.util.ArrayList<>();
        for (var e : calls.entrySet()) {
            String[] p = e.getValue();
            if (p[1].isEmpty()) {
                continue;
            }
            out.add(new ChatRequests.ToolCall(p[0].isEmpty() ? "call_" + e.getKey() : p[0], p[1], p[2]));
        }
        return out;
    }

    /** The model the provider says answered, when it says. */
    public @Nullable String model() {
        return model;
    }
}
