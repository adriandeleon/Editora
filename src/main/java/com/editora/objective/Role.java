package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * A run that works on an objective beside its lead (O10): a side session of the lead's chat, given a role. Its turns
 * end as notes to the lead, as any side session's do, and its test runs are evidence in the folder they share. A
 * reviewer is held in Plan mode, so it never edits.
 *
 * @param runId the role's chat
 * @param kind what it does
 * @param model the model it was started with; empty for its agent's own
 * @param addedAt when it was added (epoch ms)
 */
public record Role(String runId, Kind kind, String model, long addedAt) {

    /** Most roles one objective has. */
    public static final int MAX = 4;

    /** What a role does. */
    public enum Kind {
        /** Writes and runs the tests that check the criteria; leaves the production code to the lead. */
        TESTER,
        /** Reads the lead's changes and reports what it finds; held in Plan mode. */
        REVIEWER;

        /** Its key, as stored and in message keys: {@code tester}, {@code reviewer}. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The kind {@code key} names, or null for none. */
        public static @Nullable Kind parse(@Nullable String key) {
            for (Kind k : values()) {
                if (k.key().equals(key)) {
                    return k;
                }
            }
            return null;
        }
    }

    public Role {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(kind, "kind");
        model = model.strip();
        if (runId.isBlank()) {
            throw new IllegalArgumentException("A role needs a run");
        }
    }
}
