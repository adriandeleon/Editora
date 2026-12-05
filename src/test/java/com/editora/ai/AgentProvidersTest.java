package com.editora.ai;

import com.editora.harness.Usage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentProvidersTest {

    @Test
    void anUnknownOrBlankIdIsDeepSeek() {
        assertSame(AgentProviders.DEEPSEEK, AgentProviders.from(null));
        assertSame(AgentProviders.DEEPSEEK, AgentProviders.from(" "));
        assertSame(AgentProviders.DEEPSEEK, AgentProviders.from("nope"));
        assertSame(AgentProviders.OPENROUTER, AgentProviders.from(" OpenRouter "));
    }

    @Test
    void theEndpointIsTheConfiguredOneElseTheProvidersAndABaseIsCompleted() {
        assertEquals("https://api.deepseek.com/chat/completions", AgentProviders.endpoint(AgentProviders.DEEPSEEK, ""));
        assertEquals(
                "http://127.0.0.1:1234/v1/chat/completions",
                AgentProviders.endpoint(AgentProviders.CUSTOM, "http://127.0.0.1:1234"));
        assertEquals(
                "https://x.example/v1/chat/completions",
                AgentProviders.endpoint(AgentProviders.CUSTOM, "https://x.example/v1/"));
        assertEquals(
                "https://x.example/api/chat/completions",
                AgentProviders.endpoint(AgentProviders.CUSTOM, "https://x.example/api/chat/completions/"));
        assertEquals("", AgentProviders.endpoint(AgentProviders.CUSTOM, " "), "Custom has no endpoint of its own");
        assertEquals(
                "https://x.example/other",
                AgentProviders.endpoint(AgentProviders.CUSTOM, "https://x.example/other"),
                "an unusual path is left as typed");
    }

    @Test
    void theModelIsTheConfiguredOneElseTheProvidersDefault() {
        assertEquals("deepseek-chat", AgentProviders.modelId(AgentProviders.DEEPSEEK, ""));
        assertEquals("deepseek-reasoner", AgentProviders.modelId(AgentProviders.DEEPSEEK, " deepseek-reasoner "));
        assertEquals("", AgentProviders.modelId(AgentProviders.LMSTUDIO, ""), "LM Studio uses the loaded model");
    }

    @Test
    void pricesComeFromTheTableAndLocalModelsAreFree() {
        assertTrue(
                AgentProviders.model(AgentProviders.DEEPSEEK, "deepseek-chat").priced());
        assertFalse(
                AgentProviders.model(AgentProviders.DEEPSEEK, "something-new").priced());
        assertFalse(AgentProviders.model(AgentProviders.OPENROUTER, "qwen/qwen3-coder")
                .priced());
        AgentProviders.Model local = AgentProviders.model(AgentProviders.LMSTUDIO, "qwen");
        assertEquals(0.0, new Usage(1_000_000, 0, 1_000_000, null).cost(local));
    }

    @Test
    void costCountsCachedInputAtItsOwnPriceAndPrefersTheProvidersFigure() {
        AgentProviders.Model m = new AgentProviders.Model("m", "m", 0, 1.0, 0.1, 2.0);
        // 1M prompt (400k of it cached) + 500k out = 0.6 + 0.04 + 1.0
        assertEquals(1.64, new Usage(1_000_000, 400_000, 500_000, null).cost(m), 1e-9);
        assertEquals(0.5, new Usage(1_000_000, 0, 0, 0.5).cost(m), "the provider's own figure wins");
        assertEquals(null, new Usage(10, 0, 10, null).cost(AgentProviders.Model.unpriced("x")));
    }
}
