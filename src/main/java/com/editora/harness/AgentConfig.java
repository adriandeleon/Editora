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
 * @param secrets values never sent to the model as they are (the editor's API keys): see {@link SecretRedactor}
 * @param sideSessions what the agent's chat may do with side sessions ({@link SessionTools}: an ADE chat's, the same
 *     service its Claude Code CLI agent reaches over MCP); null: the agent offers no session tools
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
        java.nio.file.@org.jspecify.annotations.Nullable Path chatsDir,
        java.util.Set<String> secrets,
        com.editora.mcp.McpChats.@org.jspecify.annotations.Nullable Sessions sideSessions) {

    /** A config with no side sessions ({@link #withSideSessions} adds them). */
    public AgentConfig(
            AgentProviders.Provider provider,
            String endpoint,
            String model,
            String apiKey,
            double costCapUsd,
            Supplier<EditorState> editorState,
            com.editora.mcp.@org.jspecify.annotations.Nullable McpBridge bridge,
            int maxSteps,
            java.nio.file.@org.jspecify.annotations.Nullable Path chatsDir,
            java.util.Set<String> secrets) {
        this(provider, endpoint, model, apiKey, costCapUsd, editorState, bridge, maxSteps, chatsDir, secrets, null);
    }

    /** A config whose chats are kept in {@code chatsDir}, hiding only the standard secret formats. */
    public AgentConfig(
            AgentProviders.Provider provider,
            String endpoint,
            String model,
            String apiKey,
            double costCapUsd,
            Supplier<EditorState> editorState,
            com.editora.mcp.@org.jspecify.annotations.Nullable McpBridge bridge,
            int maxSteps,
            java.nio.file.@org.jspecify.annotations.Nullable Path chatsDir) {
        this(
                provider,
                endpoint,
                model,
                apiKey,
                costCapUsd,
                editorState,
                bridge,
                maxSteps,
                chatsDir,
                java.util.Set.of());
    }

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
        return new AgentConfig(
                provider,
                endpoint,
                model,
                apiKey,
                costCapUsd,
                editorState,
                bridge,
                maxSteps,
                dir,
                secrets,
                sideSessions);
    }

    /** This config also hiding {@code values} (the editor's other API keys) from the model. */
    public AgentConfig withSecrets(java.util.Set<String> values) {
        return new AgentConfig(
                provider,
                endpoint,
                model,
                apiKey,
                costCapUsd,
                editorState,
                bridge,
                maxSteps,
                chatsDir,
                java.util.Set.copyOf(values),
                sideSessions);
    }

    /**
     * This config with the chat's side-session tools ({@code sessions}; null: none): the agent then offers
     * {@code start_session}, {@code send_to_session} and {@code list_sessions} (docs/ade-side-sessions.md, S4).
     */
    public AgentConfig withSideSessions(com.editora.mcp.McpChats.@org.jspecify.annotations.Nullable Sessions sessions) {
        return new AgentConfig(
                provider,
                endpoint,
                model,
                apiKey,
                costCapUsd,
                editorState,
                bridge,
                maxSteps,
                chatsDir,
                secrets,
                sessions);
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
