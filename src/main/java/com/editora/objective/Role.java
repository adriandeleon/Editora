package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

/**
 * A run that works on an objective beside its lead (O10): a side session of the lead's chat, given a role. Its turns
 * end as notes to the lead, as any side session's do. One that only reads ({@link Kind#reads}) is held in Plan mode and
 * works in the lead's folder; one that writes works in a worktree of its own where it can (C8), so that two runs never
 * write the same files: what it changed is not the objective's until the developer merges it into the lead's folder.
 *
 * @param runId the role's chat
 * @param kind what it does
 * @param model the model it was started with; empty for its agent's own
 * @param addedAt when it was added (epoch ms)
 * @param folder its own worktree's folder, as evidence is keyed by; empty when it works in the lead's (C8)
 * @param base the commit of the files both folders had when they were last brought together, which the next merge
 *     starts from; empty in the lead's folder (C8)
 * @param mergedAt when its changes were last merged into the lead's folder (epoch ms); 0 for never (C8)
 * @param allowed the files outside its steps the developer let it change (C8), sorted, at most {@link #MAX_ALLOWED}
 * @param profile the project's agent file it works by (C9); {@link AgentProfile.Use#NONE} for none
 */
public record Role(
        String runId,
        Kind kind,
        String model,
        long addedAt,
        String folder,
        String base,
        long mergedAt,
        List<String> allowed,
        AgentProfile.Use profile) {

    /** One with no agent file. */
    public Role(
            String runId,
            Kind kind,
            String model,
            long addedAt,
            String folder,
            String base,
            long mergedAt,
            List<String> allowed) {
        this(runId, kind, model, addedAt, folder, base, mergedAt, allowed, AgentProfile.Use.NONE);
    }

    /** Most roles one objective has. */
    public static final int MAX = 4;

    /** Most files let outside its steps. */
    public static final int MAX_ALLOWED = 200;

    /** What a role does. */
    public enum Kind {
        /** Splits the plan between the lead and the other roles; held in Plan mode, at most one (C8). */
        COORDINATOR,
        /** Writes and runs the tests that check the criteria; leaves the production code to the lead. */
        TESTER,
        /** Reads the lead's changes and reports what it finds; held in Plan mode. */
        REVIEWER;

        /** Its key, as stored and in message keys: {@code coordinator}, {@code tester}, {@code reviewer}. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Whether it only reads: held in Plan mode, in the lead's folder, its edits no one's. */
        public boolean reads() {
            return this != TESTER;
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
        folder = folder.strip();
        base = base.strip();
        Objects.requireNonNull(profile, "profile");
        allowed = new TreeSet<>(allowed).stream().limit(MAX_ALLOWED).toList();
        if (runId.isBlank()) {
            throw new IllegalArgumentException("A role needs a run");
        }
    }

    /** A role that works in the lead's folder. */
    public Role(String runId, Kind kind, String model, long addedAt) {
        this(runId, kind, model, addedAt, "", "", 0, List.of());
    }

    /** Whether it works in a worktree of its own (C8). */
    public boolean apart() {
        return !folder.isEmpty();
    }

    /** Brought together with the lead's folder at commit {@code commit}; {@code merged}: into the lead's too, now. */
    Role brought(String commit, boolean merged, long at) {
        return new Role(runId, kind, model, addedAt, folder, commit, merged ? at : mergedAt, allowed, profile);
    }

    /** With {@code files} let it change. */
    Role allowing(List<String> files) {
        TreeSet<String> all = new TreeSet<>(allowed);
        all.addAll(files);
        return new Role(runId, kind, model, addedAt, folder, base, mergedAt, List.copyOf(all), profile);
    }
}
