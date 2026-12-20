package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * Something a run of an objective made that is worth keeping beside its changes (C8): a role's report. Its text is a
 * file of its own ({@link ObjectiveStore#artifact}), not in the index, which is written whole on each change.
 *
 * @param id unique within its objective ({@code a1}, {@code a2}, …), never given again; given when it is kept
 * @param kind what it is
 * @param runId the chat that made it
 * @param turn the turn it ended, in that chat
 * @param title its first line, at most {@link #MAX_TITLE} characters
 * @param at when it was made (epoch ms)
 */
public record Artifact(String id, Kind kind, String runId, int turn, String title, long at) {

    /** Most artifacts one objective keeps: past it the oldest goes. */
    public static final int MAX = 20;

    /** The longest title. */
    public static final int MAX_TITLE = 160;

    /** Most characters kept of one's text: its start, where a report says what it found. */
    public static final int MAX_CHARS = 20_000;

    /** What an artifact is. */
    public enum Kind {
        /** What a role said as its turn ended. */
        REPORT;

        static @Nullable Kind parse(@Nullable String name) {
            for (Kind k : values()) {
                if (k.name().equals(name == null ? null : name.strip().toUpperCase(Locale.ROOT))) {
                    return k;
                }
            }
            return null;
        }
    }

    public Artifact {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(runId, "runId");
        title = title.strip();
        title = title.length() <= MAX_TITLE
                ? title
                : title.substring(0, MAX_TITLE - 1).stripTrailing() + "…";
    }

    /** The title of {@code text}: its first line that says something, its Markdown marks gone. */
    public static String titleOf(String text) {
        for (String line : (Iterable<String>) text.lines()::iterator) {
            String plain = line.strip()
                    .replaceAll("^(#+|[-*>]|\\d+[.)])\\s+", "")
                    .replace("**", "")
                    .replace("`", "")
                    .strip();
            if (plain.codePoints().anyMatch(Character::isLetterOrDigit)) {
                return plain;
            }
        }
        return "";
    }
}
