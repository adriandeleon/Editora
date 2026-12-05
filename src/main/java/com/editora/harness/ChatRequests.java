package com.editora.harness;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Builds OpenAI-compatible chat-completions requests for the Editora Agent. Pure and unit-tested. The request is
 * always streamed and always asks for usage in the last chunk, which is what the cost meter reads.
 */
public final class ChatRequests {

    /** Output cap per reply. */
    public static final int MAX_TOKENS = 8192;

    /** One conversation message: {@code system}, {@code user} or {@code assistant}. */
    public record Message(String role, String content) {}

    private ChatRequests() {}

    /**
     * A streamed request for {@code messages}. A blank model is left out (LM Studio then uses the loaded one).
     * OpenRouter is asked to report its own cost.
     */
    public static ObjectNode streaming(
            ObjectMapper m, AgentProviders.Provider provider, String model, List<Message> messages) {
        ObjectNode r = m.createObjectNode();
        if (!model.isBlank()) {
            r.put("model", model);
        }
        ArrayNode list = r.putArray("messages");
        for (Message msg : messages) {
            list.addObject().put("role", msg.role()).put("content", msg.content());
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
