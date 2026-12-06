package com.editora.harness;

import java.util.function.Supplier;

import com.editora.ai.AgentProviders;

/**
 * What one Editora Agent runs with, read from Settings when the agent starts: the provider, the resolved endpoint
 * and model, the key, the cost cap, and where the editor state comes from. A changed setting applies from the next
 * chat, as for the other agents.
 *
 * @param costCapUsd what one chat may spend before the agent stops and says so; 0 = no cap
 * @param bridge the window the tools look into (language server, search, diagnostics, Git); null outside one
 * @param maxSteps how many model requests one turn may make before it stops and says so
 * @param chatsDir where chats are kept between runs ({@link ChatStore}); null: they are not kept
 */
public record AgentConfig(
        AgentProviders.Provider provider,
        String endpoint,
        String model,
        String apiKey,
        double costCapUsd,
        Supplier<EditorState> editorState,
        com.editora.mcp.@org.jspecify.annotations.Nullable McpBridge bridge,
        int maxSteps,
        java.nio.file.@org.jspecify.annotations.Nullable Path chatsDir) {

    /** A config whose chats are not kept between runs. */
    public AgentConfig(
            AgentProviders.Provider provider,
            String endpoint,
            String model,
            String apiKey,
            double costCapUsd,
            Supplier<EditorState> editorState,
            com.editora.mcp.@org.jspecify.annotations.Nullable McpBridge bridge,
            int maxSteps) {
        this(provider, endpoint, model, apiKey, costCapUsd, editorState, bridge, maxSteps, null);
    }

    /** This config keeping its chats in {@code dir}. */
    public AgentConfig withChats(java.nio.file.@org.jspecify.annotations.Nullable Path dir) {
        return new AgentConfig(provider, endpoint, model, apiKey, costCapUsd, editorState, bridge, maxSteps, dir);
    }

    /** The default {@link #maxSteps}. */
    public static final int DEFAULT_MAX_STEPS = 40;

    /** From the settings values: the endpoint and model resolved against the provider's defaults. */
    public static AgentConfig of(
            String providerId,
            String endpoint,
            String model,
            String apiKey,
            double costCapUsd,
            Supplier<EditorState> editorState,
            com.editora.mcp.@org.jspecify.annotations.Nullable McpBridge bridge) {
        AgentProviders.Provider provider = AgentProviders.from(providerId);
        return new AgentConfig(
                provider,
                AgentProviders.endpoint(provider, endpoint),
                AgentProviders.modelId(provider, model),
                apiKey == null ? "" : apiKey,
                costCapUsd,
                editorState,
                bridge,
                DEFAULT_MAX_STEPS);
    }
}
