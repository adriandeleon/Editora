package com.editora.harness;

import java.util.List;

import com.editora.ai.AgentProviders;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Builds OpenAI-compatible chat-completions requests for the Editora Agent. Pure and unit-tested. The request is
 * always streamed and always asks for usage in the last chunk, which is what the cost meter reads.
 */
public final class ChatRequests {

    /** Output cap per reply. */
    public static final int MAX_TOKENS = 8192;

    /** A tool call the model asked for: its id, the tool's name and the arguments as the model wrote them (JSON). */
    public record ToolCall(String id, String name, String arguments) {}

    /**
     * One conversation message: {@code system}, {@code user}, {@code assistant} (with the tool calls it asked for,
     * if any) or {@code tool} (the result of the call {@code toolCallId}).
     */
    public record Message(
            String role,
            String content,
            List<ToolCall> toolCalls,
            @Nullable String toolCallId,
            @Nullable String reasoning) {

        public Message(String role, String content) {
            this(role, content, List.of(), null, null);
        }

        /**
         * A reply. {@code reasoning} is kept only while its turn runs: DeepSeek's thinking mode wants it back
         * between the tool calls of one turn, and no provider wants it after.
         */
        public static Message assistant(String content, List<ToolCall> calls, @Nullable String reasoning) {
            return new Message("assistant", content, List.copyOf(calls), null, reasoning);
        }

        public static Message toolResult(String callId, String content) {
            return new Message("tool", content, List.of(), callId, null);
        }

        /** This message without its reasoning, for the history kept after the turn. */
        public Message withoutReasoning() {
            return reasoning == null ? this : new Message(role, content, toolCalls, toolCallId, null);
        }
    }

    private ChatRequests() {}

    /**
     * A streamed request for {@code messages}. A blank model is left out (LM Studio then uses the loaded one).
     * OpenRouter is asked to report its own cost.
     */
    public static ObjectNode streaming(
            ObjectMapper m, AgentProviders.Provider provider, String model, List<Message> messages) {
        return streaming(m, provider, model, messages, null);
    }

    /** As above, offering the model {@code tools} (OpenAI {@code tools} entries) when non-null and non-empty. */
    public static ObjectNode streaming(
            ObjectMapper m,
            AgentProviders.Provider provider,
            String model,
            List<Message> messages,
            @Nullable ArrayNode tools) {
        ObjectNode r = m.createObjectNode();
        if (!model.isBlank()) {
            r.put("model", model);
        }
        ArrayNode list = r.putArray("messages");
        for (Message msg : messages) {
            ObjectNode o = list.addObject().put("role", msg.role());
            if (msg.role().equals("assistant") && !msg.toolCalls().isEmpty()) {
                // A reply that only called tools has no text: providers want null there, not "".
                if (msg.content().isEmpty()) {
                    o.putNull("content");
                } else {
                    o.put("content", msg.content());
                }
                ArrayNode calls = o.putArray("tool_calls");
                for (ToolCall c : msg.toolCalls()) {
                    ObjectNode call = calls.addObject().put("id", c.id()).put("type", "function");
                    call.putObject("function").put("name", c.name()).put("arguments", c.arguments());
                }
            } else {
                o.put("content", msg.content());
            }
            if (msg.reasoning() != null && !msg.reasoning().isEmpty() && provider == AgentProviders.DEEPSEEK) {
                o.put("reasoning_content", msg.reasoning());
            }
            if (msg.toolCallId() != null) {
                o.put("tool_call_id", msg.toolCallId());
            }
        }
        if (tools != null && !tools.isEmpty()) {
            r.set("tools", tools);
        }
        r.put("max_tokens", MAX_TOKENS);
        r.put("stream", true);
        r.putObject("stream_options").put("include_usage", true);
        if (provider == AgentProviders.OPENROUTER) {
            r.putObject("usage").put("include", true);
        }
        return r;
    }
}
