package com.editora.harness;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * The model providers the Editora Agent knows: where each serves OpenAI-compatible chat completions, whether it
 * needs a key, and the models it offers with their context windows and list prices. Pure and unit-tested.
 *
 * <p>Prices are US dollars per million tokens, as the providers list them; they change, so a cost the provider
 * reports itself (OpenRouter's {@code usage.cost}) always wins over this table, and a model without a price shows
 * tokens only.
 */
public final class AgentProviders {

    /** One model: its id as the provider takes it, a display name, its context window and prices (USD per 1M). */
    public record Model(
            String id,
            String name,
            long contextWindow,
            double inputPerMillion,
            double cachedInputPerMillion,
            double outputPerMillion) {

        /** A model whose price the table does not know. */
        public static Model unpriced(String id) {
            return new Model(id, id, 0, -1, -1, -1);
        }

        public boolean priced() {
            return inputPerMillion >= 0 && outputPerMillion >= 0;
        }
    }

    /** One provider. {@code models} is what the model picker offers; the first is the default. */
    public record Provider(String id, String name, String endpoint, boolean needsKey, List<Model> models) {

        /** The model used when none is configured; blank when the provider has no list (Custom). */
        public String defaultModel() {
            return models.isEmpty() ? "" : models.get(0).id();
        }
    }

    public static final Provider DEEPSEEK = new Provider(
            "deepseek",
            "DeepSeek",
            "https://api.deepseek.com/chat/completions",
            true,
            List.of(
                    new Model("deepseek-chat", "DeepSeek Chat", 128_000, 0.28, 0.028, 0.42),
                    new Model("deepseek-reasoner", "DeepSeek Reasoner", 128_000, 0.28, 0.028, 0.42)));

    public static final Provider OPENROUTER = new Provider(
            "openrouter",
            "OpenRouter",
            "https://openrouter.ai/api/v1/chat/completions",
            true,
            List.of(
                    Model.unpriced("deepseek/deepseek-chat"),
                    Model.unpriced("qwen/qwen3-coder"),
                    Model.unpriced("moonshotai/kimi-k2"),
                    Model.unpriced("google/gemini-2.5-flash")));

    public static final Provider LMSTUDIO = new Provider(
            "lmstudio", "LM Studio / Bionic", "http://127.0.0.1:1234/v1/chat/completions", false, List.of());

    public static final Provider CUSTOM = new Provider("custom", "Custom (OpenAI-compatible)", "", false, List.of());

    private static final List<Provider> ALL = List.of(DEEPSEEK, OPENROUTER, LMSTUDIO, CUSTOM);

    private AgentProviders() {}

    public static List<Provider> all() {
        return ALL;
    }

    /** The provider for a persisted id; blank or unknown → DeepSeek. */
    public static Provider from(@Nullable String id) {
        if (id != null) {
            String key = id.strip().toLowerCase(Locale.ROOT);
            for (Provider p : ALL) {
                if (p.id().equals(key)) {
                    return p;
                }
            }
        }
        return DEEPSEEK;
    }

    /**
     * The chat-completions URL: the configured one, else the provider's. A server URL or a {@code /v1} base is
     * completed to its {@code chat/completions} path, as people paste either. Blank when neither is set.
     */
    public static String endpoint(Provider provider, @Nullable String configured) {
        String url = configured == null || configured.isBlank() ? provider.endpoint() : configured.strip();
        if (url.isEmpty()) {
            return "";
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return url; // the request reports the bad URL
        }
        if (uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return url;
        }
        String clean = url.replaceAll("/+$", "");
        String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("/+$", "");
        if (path.endsWith("/chat/completions")) {
            return clean;
        }
        if (path.isEmpty()) {
            return clean + "/v1/chat/completions";
        }
        if (path.endsWith("/v1")) {
            return clean + "/chat/completions";
        }
        return url;
    }

    /** The model to request: the configured id, else the provider's default. */
    public static String modelId(Provider provider, @Nullable String configured) {
        return configured == null || configured.isBlank() ? provider.defaultModel() : configured.strip();
    }

    /** What the table knows about {@code modelId} at {@code provider}; an unpriced entry when nothing. */
    public static Model model(Provider provider, String modelId) {
        for (Model m : provider.models()) {
            if (m.id().equals(modelId)) {
                return m;
            }
        }
        if (provider == LMSTUDIO) {
            return new Model(modelId, modelId, 0, 0, 0, 0); // local: free
        }
        return Model.unpriced(modelId);
    }
}
