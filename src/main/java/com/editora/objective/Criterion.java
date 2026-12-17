package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One acceptance criterion of an objective. In the first slice every criterion is {@link Kind#MANUAL}: the developer
 * marks it met or not met, and when ({@code checkedAt}). The agent's word never marks one.
 *
 * @param id unique within its objective ({@code c1}, {@code c2}, …)
 * @param text what must be true, as the developer wrote it
 * @param kind what kind of evidence can meet it
 * @param status whether it is met
 * @param checkedAt when the developer last set {@code status} (epoch ms); 0 when never
 */
public record Criterion(String id, String text, Kind kind, Status status, long checkedAt) {

    /** What can meet a criterion. Only {@link #MANUAL} is used before evidence (O4). */
    public enum Kind {
        MANUAL,
        TEST,
        BUILD,
        DIAGNOSTICS,
        COVERAGE,
        REVIEW;

        static Kind parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's kind: the developer can still check it by hand
                }
            }
            return MANUAL;
        }
    }

    /** Whether a criterion is met. {@link #STALE} comes with evidence (O4). */
    public enum Status {
        UNVERIFIED,
        MET,
        NOT_MET,
        STALE;

        static Status parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's status: not counted as met
                }
            }
            return UNVERIFIED;
        }
    }

    public Criterion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(status, "status");
        text = text.strip();
    }

    /** A new, unchecked manual criterion. */
    public static Criterion manual(String id, String text) {
        return new Criterion(id, text, Kind.MANUAL, Status.UNVERIFIED, 0);
    }

    /** Whether it counts as met. */
    public boolean met() {
        return status == Status.MET;
    }

    /** This criterion with {@code value}, set by the developer at {@code at}. */
    public Criterion withStatus(Status value, long at) {
        return new Criterion(id, text, kind, value, at);
    }
}
