package com.editora.agent;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

/**
 * The variables an agent started in a folder gets on top of the user's environment, and so every command it runs: an
 * ADE session's {@code EDITORA_PORT} (docs/ade-worktrees.md, "Worktree setup"). The ADE installs the {@link #provider}
 * once; until it does, and for a folder it knows nothing of, there are none. Thread-safe: agents start and run their
 * commands off the FX thread.
 */
public final class AgentProcessEnv {

    private AgentProcessEnv() {}

    /** What a folder gets; never null, empty for none. */
    private static volatile Function<Path, Map<String, String>> provider = folder -> Map.of();

    /** Makes {@code p} the source of every agent's extra variables (the ADE, as its first window opens). */
    public static void install(Function<Path, Map<String, String>> p) {
        provider = p;
    }

    /**
     * The variables an agent (or a command it runs) started in {@code folder} gets; empty for none, for a null folder,
     * and when the provider fails (an agent never fails to start for this).
     */
    public static Map<String, String> forFolder(@Nullable Path folder) {
        if (folder == null) {
            return Map.of();
        }
        try {
            Map<String, String> env = provider.apply(folder);
            return env == null ? Map.of() : Map.copyOf(env);
        } catch (RuntimeException e) {
            return Map.of();
        }
    }
}
