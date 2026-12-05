package com.editora.harness;

import java.util.function.Supplier;

/**
 * What one Editora Agent runs with, read from Settings when the agent starts: the provider, the resolved endpoint
 * and model, the key, the cost cap, and where the editor state comes from. A changed setting applies from the next
 * chat, as for the other agents.
 *
 * @param costCapUsd what one chat may spend before the agent stops and says so; 0 = no cap
 */
public record AgentConfig(
        AgentProviders.Provider provider,
        String endpoint,
        String model,
        String apiKey,
        double costCapUsd,
        Supplier<EditorState> editorState) {

    /** From the settings values: the endpoint and model resolved against the provider's defaults. */
    public static AgentConfig of(
            String providerId,
            String endpoint,
            String model,
            String apiKey,
            double costCapUsd,
            Supplier<EditorState> editorState) {
        AgentProviders.Provider provider = AgentProviders.from(providerId);
        return new AgentConfig(
                provider,
                AgentProviders.endpoint(provider, endpoint),
                AgentProviders.modelId(provider, model),
                apiKey == null ? "" : apiKey,
                costCapUsd,
                editorState);
    }
}
