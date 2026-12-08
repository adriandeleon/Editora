package com.editora.harness;

import java.nio.file.Path;
import java.util.List;

import com.editora.ai.AgentProviders;
import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nothing a model sends can fail the turn: every mistake comes back as an answer it can act on. */
class ToolRegistryTest {

    private static final Tool ECHO = ReadTools.tool(
            "echo_text",
            "other",
            "Echoes.",
            List.of(Tool.Param.string("text", true, "What to echo."), Tool.Param.integer("times", false, "How often.")),
            a -> "Echo",
            (a, ctx) -> {
                if (a.path("text").asText().equals("fail")) {
                    throw new Tool.Failure("it failed");
                }
                if (a.path("text").asText().equals("crash")) {
                    throw new IllegalStateException("boom");
                }
                return a.path("text").asText().repeat(a.path("times").asInt(1));
            });

    private final ToolRegistry registry = new ToolRegistry(List.of(ECHO));
    private final Tool.Context ctx = new Tool.Context() {
        @Override
        public Path root() {
            return Path.of(".");
        }

        @Override
        public McpBridge bridge() {
            return null;
        }

        @Override
        public String readFile(Path file) {
            return "";
        }
    };

    @Test
    void aGoodCallRunsAndIntegersMayComeAsText() {
        assertEquals(
                new ToolRegistry.Outcome("abab", true, "Echo"),
                registry.call("echo_text", "{\"text\":\"ab\",\"times\":2}", ctx));
        assertEquals(
                "abab",
                registry.call("echo_text", "{\"text\":\"ab\",\"times\":\"2\"}", ctx)
                        .text());
    }

    @Test
    void anUnknownToolGetsTheNearestName() {
        ToolRegistry.Outcome r = registry.call("echoText", "{}", ctx);
        assertFalse(r.ok());
        assertTrue(r.text().contains("Did you mean echo_text?"), r.text());
    }

    @Test
    void badArgumentsGetTheSchemaBack() {
        String expected = "Expected: echo_text(text: string, times?: integer)";
        ToolRegistry.Outcome notJson = registry.call("echo_text", "{text: ab", ctx);
        assertTrue(notJson.text().startsWith("The arguments are not a JSON object"), notJson.text());
        assertTrue(notJson.text().endsWith(expected), notJson.text());
        assertTrue(registry.call("echo_text", "{}", ctx).text().startsWith("Missing required argument \"text\"."));
        assertTrue(registry.call("echo_text", "{\"text\":\"a\",\"times\":1.5}", ctx)
                .text()
                .startsWith("Argument \"times\""));
        assertTrue(registry.call("echo_text", "{\"text\":\"a\",\"x\":1}", ctx)
                .text()
                .startsWith("Unknown argument \"x\"."));
        assertTrue(registry.call("echo_text", "", ctx).text().startsWith("Missing required"), "blank means {}");
    }

    @Test
    void aFailureOrACrashIsAnAnswerNotAnError() {
        assertEquals(
                new ToolRegistry.Outcome("it failed", false, "Echo"),
                registry.call("echo_text", "{\"text\":\"fail\"}", ctx));
        assertEquals(
                "echo_text failed: boom",
                registry.call("echo_text", "{\"text\":\"crash\"}", ctx).text());
    }

    @Test
    void secretsAreHiddenBeforeTheCapCutsThemInTwo() {
        String key = "Zk9vQmFyQmF6UXV4MTIzNDU2Nzg5MGFiY2RlZg";
        SecretRedactor redactor = new SecretRedactor(List.of(key));
        // a known key that starts 10 characters before the cap: cut first, its first 10 characters would go out
        String arguments = "{\"text\":\"" + "x".repeat(ToolRegistry.MAX_RESULT_CHARS - 10) + key + "\"}";
        ToolRegistry.Outcome r = registry.call("echo_text", arguments, ctx, redactor);
        assertTrue(r.ok());
        assertFalse(
                r.text().contains(key.substring(0, 10)),
                "no part of the key: " + r.text().substring(19_900));
        assertTrue(r.text().contains("[REDACTED"), r.text().substring(19_900));
        assertTrue(
                r.text().contains("secret value was hidden"),
                "the model is told: " + r.text().substring(19_900));
        ToolRegistry.Outcome failed = registry.call("echo_text", "{\"text\":\"fail\"}", ctx, redactor);
        assertEquals(new ToolRegistry.Outcome("it failed", false, "Echo"), failed);
    }

    @Test
    void aLongAnswerIsCutWithANote() {
        String text = registry.call("echo_text", "{\"text\":\"x\",\"times\":30000}", ctx)
                .text();
        assertTrue(text.length() < 20_200, "cut: " + text.length());
        assertTrue(text.endsWith("ask for a smaller part, such as a line range or one symbol)"), text);
    }

    @Test
    void theDefinitionIsAnOpenAiFunctionWithRequiredFields() {
        JsonNode def = registry.definitions().get(0);
        assertEquals("function", def.path("type").asText());
        assertEquals("echo_text", def.path("function").path("name").asText());
        assertEquals(
                "[\"text\"]",
                def.path("function").path("parameters").path("required").toString());
    }

    @Test
    void requestsCarryToolCallsToolResultsAndDeepSeeksReasoningWithinATurn() {
        ObjectMapper m = new ObjectMapper();
        List<ChatRequests.Message> msgs = List.of(
                new ChatRequests.Message("user", "hi"),
                ChatRequests.Message.assistant(
                        "", List.of(new ChatRequests.ToolCall("c1", "echo_text", "{\"text\":\"a\"}")), "thinking"),
                ChatRequests.Message.toolResult("c1", "a"));
        ObjectNode ds = ChatRequests.streaming(m, AgentProviders.DEEPSEEK, "m", msgs, registry.definitions());
        JsonNode assistant = ds.path("messages").get(1);
        assertTrue(assistant.get("content").isNull(), "a reply that only called tools has null content");
        assertEquals("c1", assistant.path("tool_calls").get(0).path("id").asText());
        assertEquals(
                "echo_text",
                assistant
                        .path("tool_calls")
                        .get(0)
                        .path("function")
                        .path("name")
                        .asText());
        assertEquals("thinking", assistant.path("reasoning_content").asText());
        JsonNode tool = ds.path("messages").get(2);
        assertEquals("tool", tool.path("role").asText());
        assertEquals("c1", tool.path("tool_call_id").asText());
        assertEquals(1, ds.path("tools").size());
        ObjectNode or = ChatRequests.streaming(m, AgentProviders.OPENROUTER, "m", msgs, null);
        assertFalse(or.path("messages").get(1).has("reasoning_content"), "only DeepSeek wants it back");
        assertFalse(or.has("tools"));
        assertEquals(null, msgs.get(1).withoutReasoning().reasoning());
    }

    @Test
    void streamedToolCallsAreAssembledFromTheirPieces() {
        ChatStream s = new ChatStream(new ChatStream.Listener() {
            @Override
            public void onText(String delta) {}

            @Override
            public void onReasoning(String delta) {}
        });
        s.feed("{\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"a\",\"type\":\"function\","
                + "\"function\":{\"name\":\"outline\",\"arguments\":\"\"}}]}}]}");
        s.feed("{\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"{\\\"pa\"}}]}}]}");
        s.feed(
                "{\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"th\\\":\\\"x\\\"}\"}},"
                        + "{\"index\":1,\"function\":{\"name\":\"git_status\"}},{\"index\":2,\"function\":{\"arguments\":\"{}\"}}]},"
                        + "\"finish_reason\":\"tool_calls\"}]}");
        assertEquals(
                List.of(
                        new ChatRequests.ToolCall("a", "outline", "{\"path\":\"x\"}"),
                        new ChatRequests.ToolCall("call_1", "git_status", "")),
                s.toolCalls(),
                "an id-less call gets one; a nameless one is dropped");
        assertEquals("tool_calls", s.finishReason());
    }
}
