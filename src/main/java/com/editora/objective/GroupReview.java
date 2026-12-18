package com.editora.objective;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

/**
 * What the developer said of one review group (O8): accepted, or a revision asked, with each of its files' fingerprint
 * as it was then. It is review metadata: it applies, keeps or undoes nothing. A file whose text is no longer the one
 * fingerprinted makes the group to be reviewed again ({@link ReviewGroup#status}).
 *
 * @param key the group's key ({@link ReviewGroup#key})
 * @param status accepted, or a revision asked
 * @param note what the developer asked to be revised, in their words; empty for an acceptance; at most {@link
 *     #MAX_NOTE} characters
 * @param fingerprints each file of the group, as {@link TurnRecord#files} names it, and the fingerprint of its text then
 * @param at when it was said (epoch ms)
 */
public record GroupReview(String key, Status status, String note, Map<String, String> fingerprints, long at) {

    /** The longest note kept; a longer one is cut there. */
    public static final int MAX_NOTE = 2_000;

    /** What the developer said of a group. */
    public enum Status {
        /** Accepted as it is. */
        ACCEPTED,
        /** A revision asked of its agent. */
        REVISION;

        /** {@code name} as a status; null for none or a newer build's. */
        static @Nullable Status parse(@Nullable String name) {
            if (name == null) {
                return null;
            }
            try {
                return valueOf(name.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    public GroupReview {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(status, "status");
        note = note.strip();
        if (note.length() > MAX_NOTE) {
            note = note.substring(0, MAX_NOTE);
        }
        fingerprints = java.util.Collections.unmodifiableMap(new TreeMap<>(fingerprints));
    }
}
