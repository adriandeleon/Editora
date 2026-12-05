package com.editora.harness;

import java.util.List;

import com.editora.ai.AgentProviders;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatStreamTest {

    private final StringBuilder text = new StringBuilder();
    private final StringBuilder reasoning = new StringBuilder();
    private final ChatStream stream = new ChatStream(new ChatStream.Listener() {
        @Override
        public void onText(String delta) {
            text.append(delta);
        }

        @Override
        public void onReasoning(String delta) {
            reasoning.append(delta);
        }
    });

    @Test
    void textReasoningFinishAndDeepSeekUsage() {
        assertTrue(stream.feed(
                "{\"model\":\"deepseek-reasoner\",\"choices\":[{\"delta\":" + "{\"reasoning_content\":\"think\"}}]}"));
        assertTrue(stream.feed("{\"choices\":[{\"delta\":{\"content\":\"Hel\"}}]}"));
        assertTrue(stream.feed("{\"choices\":[{\"delta\":{\"content\":\"lo\"},\"finish_reason\":\"stop\"}]}"));
        assertTrue(stream.feed("{\"choices\":[],\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":7,"
                + "\"prompt_cache_hit_tokens\":60,\"prompt_cache_miss_tokens\":40}}"));
        assertFalse(stream.feed("[DONE]"));
        assertEquals("Hello", text.toString());
        assertEquals("think", reasoning.toString());
        assertEquals("stop", stream.finishReason());
        assertEquals(new Usage(100, 60, 7, null), stream.usage());
        assertEquals("deepseek-reasoner", stream.model());
        assertTrue(stream.done());
    }

    @Test
    void openAiCachedTokensOpenRouterCostAndReasoningField() {
        stream.feed("{\"choices\":[{\"delta\":{\"reasoning\":\"r\",\"content\":null}}]}");
        stream.feed("{\"choices\":[],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2,"
                + "\"prompt_tokens_details\":{\"cached_tokens\":4},\"cost\":0.0012}}");
        assertEquals("r", reasoning.toString());
        assertEquals("", text.toString(), "a null content is no text");
        assertEquals(new Usage(10, 4, 2, 0.0012), stream.usage());
    }

    @Test
    void anInStreamErrorEndsTheStream() {
        assertFalse(stream.feed("{\"error\":{\"message\":\"rate limited\"}}"));
        assertEquals("rate limited", stream.error());
    }

    @Test
    void junkIsSkipped() {
        assertTrue(stream.feed(""));
        assertTrue(stream.feed("not json"));
        assertTrue(stream.feed("[1,2]"));
        assertTrue(stream.feed("{\"choices\":[{\"delta\":{}}]}"));
        assertEquals("", text.toString());
        assertNull(stream.finishReason());
        assertFalse(stream.done());
    }

    @Test
    void theRequestStreamsAsksForUsageAndLeavesABlankModelOut() {
        ObjectMapper m = new ObjectMapper();
        List<ChatRequests.Message> msgs = List.of(new ChatRequests.Message("user", "hi"));
        ObjectNode r = ChatRequests.streaming(m, AgentProviders.DEEPSEEK, "deepseek-chat", msgs);
        assertEquals("deepseek-chat", r.path("model").asText());
        assertTrue(r.path("stream").asBoolean());
        assertTrue(r.path("stream_options").path("include_usage").asBoolean());
        assertFalse(r.has("usage"));
        assertEquals("hi", r.path("messages").get(0).path("content").asText());
        ObjectNode local = ChatRequests.streaming(m, AgentProviders.LMSTUDIO, "", msgs);
        assertFalse(local.has("model"), "LM Studio answers with the loaded model");
        ObjectNode or = ChatRequests.streaming(m, AgentProviders.OPENROUTER, "x/y", msgs);
        assertTrue(or.path("usage").path("include").asBoolean(), "OpenRouter reports its own cost");
    }
}
