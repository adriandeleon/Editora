package com.editora.config;

import com.editora.ai.AiProvider;

/**
 * A key the {@link ApiKeyVault} keeps: one per AI Actions provider that takes a key, plus the Editora Agent's own.
 * The account names ({@link #account()}) are the ones the providers' keys were always filed under, so a stored key
 * is found again.
 */
public enum KeySlot {
    ANTHROPIC("anthropic"),
    OPENAI("openai"),
    LMSTUDIO("lmstudio"),
    /** The Editora Agent's model provider (DeepSeek, OpenRouter, …): never shared with AI Actions. */
    AGENT("agent");

    private final String id;

    KeySlot(String id) {
        this.id = id;
    }

    /** The account the key is filed under, in the keychain and in the encrypted file alike. */
    public String account() {
        return "ai-api-key." + id;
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
