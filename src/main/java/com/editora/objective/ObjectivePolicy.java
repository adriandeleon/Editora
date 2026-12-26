package com.editora.objective;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * How an objective may run, apart from the agent's tool permissions (its mode), which stay where they are. The first
 * slice records the autonomy only; the composer (O2) sets it and the gates follow it.
 *
 * @param autonomy how much the agent decides alone
 */
public record ObjectivePolicy(Autonomy autonomy) {

    /** The default: major decisions gated. */
    public static final ObjectivePolicy DEFAULT = new ObjectivePolicy(Autonomy.COLLABORATIVE);

    /** How much the agent decides alone (BLUEPRINT.md §4). */
    public enum Autonomy {
        /** Read-only investigation. */
        PLAN_ONLY,
        /** Major decisions wait for the developer. */
        COLLABORATIVE,
        /** Within the permissions given, no gates. */
        AUTONOMOUS;

        static Autonomy parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's value: the gated one
                }
            }
            return COLLABORATIVE;
        }
    }
}
