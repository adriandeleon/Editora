package com.editora.config;

import com.editora.ai.AgentProviders;
import com.editora.ai.AiProvider;

/**
 * A key the {@link ApiKeyVault} keeps: one per AI Actions provider that takes a key, plus one per Editora Agent
 * provider.
 * The account names ({@link #account()}) are the ones the providers' keys were always filed under, so a stored key
 * is found again.
 */
public enum KeySlot {
    ANTHROPIC("anthropic"),
    OPENAI("openai"),
    LMSTUDIO("lmstudio"),
    /**
     * The one Editora Agent key that versions up to 0.30 kept for all its providers. Only read: {@link ApiKeyVault}
     * moves it to the provider it was entered for ({@link #legacyAgentKeyOwner}) and empties it.
     */
    AGENT("agent"),
    /** The Editora Agent's key for DeepSeek: never shared with AI Actions or the agent's other providers. */
    AGENT_DEEPSEEK("agent.deepseek"),
    /** The Editora Agent's key for OpenRouter. */
    AGENT_OPENROUTER("agent.openrouter"),
    /** The Editora Agent's key for LM Studio. */
    AGENT_LMSTUDIO("agent.lmstudio"),
    /** The Editora Agent's key for its Custom (OpenAI-compatible) endpoint. */
    AGENT_CUSTOM("agent.custom");

    private final String id;

    KeySlot(String id) {
        this.id = id;
    }

    /** The account the key is filed under, in the keychain and in the encrypted file alike. */
    public String account() {
        return "ai-api-key." + id;
    }

    /** The slot of the Editora Agent's key for agent provider {@code providerId} (unknown → DeepSeek). */
    public static KeySlot agent(String providerId) {
        return switch (AgentProviders.from(providerId).id()) {
            case "openrouter" -> AGENT_OPENROUTER;
            case "lmstudio" -> AGENT_LMSTUDIO;
            case "custom" -> AGENT_CUSTOM;
            default -> AGENT_DEEPSEEK;
        };
    }

    /**
     * Which agent provider the one key of older versions ({@link #AGENT}) was entered for, so it moves to that
     * provider only: an OpenRouter key by its {@code sk-or-} prefix, a DeepSeek key by its shape; else the
     * provider selected now when that is LM Studio or Custom (whose keys have no shape); else DeepSeek, the
     * default. A key that looks like DeepSeek's stays DeepSeek's even when another provider is selected: that is
     * the switch that used to send it elsewhere. Pure.
     */
    public static KeySlot legacyAgentKeyOwner(String key, String selectedProvider) {
        String k = key.strip();
        if (k.startsWith("sk-or-")) {
            return AGENT_OPENROUTER;
        }
        if (k.matches("sk-[0-9a-f]{32}")) {
            return AGENT_DEEPSEEK;
        }
        KeySlot selected = agent(selectedProvider);
        return selected == AGENT_LMSTUDIO || selected == AGENT_CUSTOM ? selected : AGENT_DEEPSEEK;
    }

    /** The slot of an AI Actions provider's key; providers without a key of their own share Anthropic's field. */
    public static KeySlot of(AiProvider provider) {
        return switch (provider) {
            case OPENAI -> OPENAI;
            case LMSTUDIO -> LMSTUDIO;
            case AGENT -> AGENT;
            default -> ANTHROPIC;
        };
    }
}
