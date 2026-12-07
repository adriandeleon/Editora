package com.editora.ai;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Which backend the AI features use: Codex, the Claude Code CLI, Anthropic's Messages API, or the OpenAI-compatible
 * chat-completions API that local inference servers expose (LM Studio, Ollama, vLLM, llama.cpp).
 * Pure (java.base only) and unit-tested; persisted in {@code Settings.aiProvider} by {@link #id()}.
 */
public enum AiProvider {
    /** api.anthropic.com — needs an API key. */
    ANTHROPIC("https://api.anthropic.com/v1/messages"),
    /** An OpenAI-compatible server; the default endpoint is LM Studio's local server. */
    OPENAI("http://127.0.0.1:1234/v1/chat/completions"),
    /** LM Studio / Bionic local model server, with its own saved configuration. */
    LMSTUDIO("http://127.0.0.1:1234/v1/chat/completions"),
    /** Codex ACP adapter, authenticated by the user's Codex login. No HTTP endpoint or API key. */
    CODEX(""),
    /**
     * The official {@code claude} program in print mode, signed in as the user (their Claude plan). No HTTP endpoint
     * or API key; each action runs it once with every tool switched off.
     */
    CLAUDE_CLI(""),
    /**
     * The Editora Agent's provider, endpoint, model and key (Settings → AI Agent), shared so one key serves both.
     * OpenAI-compatible; its fields live in the agent's settings, never in AI Actions' own.
     */
    AGENT("");

    private final String defaultEndpoint;

    AiProvider(String defaultEndpoint) {
        this.defaultEndpoint = defaultEndpoint;
    }

    /** The endpoint used when {@code Settings.aiEndpoint} is blank. */
    public String defaultEndpoint() {
        return defaultEndpoint;
    }

    /** Local OpenAI-compatible servers need no key; Anthropic always does. */
    public boolean requiresApiKey() {
        return this == ANTHROPIC;
    }

    /**
     * Whether the provider is a program that signs in on its own (Codex, the Claude Code CLI): no endpoint, no API
     * key, and no inline completion, which needs a fast HTTP round trip.
     */
    public boolean ownsLogin() {
        return this == CODEX || this == CLAUDE_CLI;
    }

    public boolean usesOpenAiApi() {
        return this == OPENAI || this == LMSTUDIO || this == AGENT;
    }

    public static List<String> ids() {
        return Arrays.stream(values()).map(AiProvider::id).toList();
    }

    /** The stable persisted provider id. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Parses a persisted id; blank/unknown → {@link #ANTHROPIC} (the pre-provider default). */
    public static AiProvider from(String id) {
        for (AiProvider provider : values()) {
            if (id != null && provider.id().equalsIgnoreCase(id.strip())) {
                return provider;
            }
        }
        return ANTHROPIC;
    }
}
