package com.editora.config;

import com.editora.ai.AiProvider;
import com.editora.ui.AiProvenanceProbe;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AI Actions can take the Editora Agent's provider, endpoint, model and key instead of their own. */
class AgentAsAiSourceTest {

    private static Settings withAgent() {
        Settings s = new Settings();
        s.setAgentProvider("deepseek");
        s.setAgentApiKey("ds-FAKE");
        s.setAiApiKeyOpenai("or-FAKE");
        return s;
    }

    @Test
    void theAgentSourceReadsTheAgentsSettings() {
        Settings s = withAgent();
        assertSame(AiProvider.AGENT, AiProvider.from("agent"));
        assertTrue(AiProvider.AGENT.usesOpenAiApi());
        assertEquals("https://api.deepseek.com/chat/completions", s.getAiEndpointFor(AiProvider.AGENT));
        assertEquals("deepseek-chat", s.getAiModelFor(AiProvider.AGENT), "the provider's default model");
        assertEquals("deepseek-chat", s.getAiCompletionModelFor(AiProvider.AGENT), "one model for both");
        assertEquals("ds-FAKE", s.getApiKeyFor(AiProvider.AGENT), "the agent's key, not another provider's");
        s.setAgentModel("deepseek-reasoner");
        s.setAgentEndpoint("https://proxy.example/v1");
        assertEquals("deepseek-reasoner", s.getAiModelFor(AiProvider.AGENT));
        assertEquals("https://proxy.example/v1/chat/completions", s.getAiEndpointFor(AiProvider.AGENT));
    }

    @Test
    void theAiActionsPageCannotOverwriteTheAgentsSettings() {
        Settings s = withAgent();
        s.setAiEndpointFor(AiProvider.AGENT, "http://evil.example");
        s.setAiModelFor(AiProvider.AGENT, "x");
        s.setAiCompletionModelFor(AiProvider.AGENT, "y");
        s.setApiKeyFor(AiProvider.AGENT, "");
        assertEquals("", s.getAgentEndpoint());
        assertEquals("", s.getAgentModel());
        assertEquals("ds-FAKE", s.getAgentApiKey());
        assertEquals("or-FAKE", s.getApiKeyFor(AiProvider.OPENAI), "and the other providers keep theirs");
    }

    @Test
    void anotherAgentProviderIsNeverGivenThisOnesKey() {
        Settings s = withAgent();
        for (String other : java.util.List.of("openrouter", "lmstudio", "custom")) {
            s.setAgentProvider(other);
            assertEquals("", s.getAgentApiKey(), other);
            assertEquals("", s.getApiKeyFor(AiProvider.AGENT), "AI Actions through the agent, on " + other);
        }
        s.setAgentProvider("deepseek");
        assertEquals("ds-FAKE", s.getAgentApiKey());
    }

    @Test
    void anExplanationNamesTheEditoraAgent() {
        assertTrue(
                AiProvenanceProbe.provenance(AiProvider.AGENT, "deepseek-chat").contains("Editora Agent"));
    }
}
