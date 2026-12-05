package com.editora.harness;

import com.editora.ai.AgentProviders;
import org.jspecify.annotations.Nullable;

/**
 * The tokens one model request used, as the provider reported them in its final stream chunk, and what they cost.
 * {@code cachedTokens} is the part of {@code promptTokens} served from the provider's prompt cache.
 * {@code reportedCost} is the provider's own figure (OpenRouter), when it gives one.
 */
public record Usage(
        long promptTokens,
        long cachedTokens,
        long completionTokens,
        @Nullable Double reportedCost) {

    public static final Usage NONE = new Usage(0, 0, 0, null);

    /** What this request cost in US dollars: the provider's own figure, else the table's price, else null. */
    public @Nullable Double cost(AgentProviders.Model model) {
        if (reportedCost != null) {
            return reportedCost;
        }
        if (!model.priced()) {
            return null;
        }
        long cached = Math.min(cachedTokens, promptTokens);
        double cachedPrice =
                model.cachedInputPerMillion() >= 0 ? model.cachedInputPerMillion() : model.inputPerMillion();
        return ((promptTokens - cached) * model.inputPerMillion()
                        + cached * cachedPrice
                        + completionTokens * model.outputPerMillion())
                / 1_000_000.0;
    }

    public long totalTokens() {
        return promptTokens + completionTokens;
    }
}
