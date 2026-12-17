package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One acceptance criterion of an objective. A {@link Kind#MANUAL} one is marked met or not met by the developer, and
 * when ({@code checkedAt}). A {@link Kind#TEST} one is met only by a test run Editora observed at the current files
 * ({@link EvidenceRules}, O4): nobody's word marks it, the developer's or the agent's. The agent's word never marks
 * any.
 *
 * @param id unique within its objective ({@code c1}, {@code c2}, …)
 * @param text what must be true, as the developer wrote it
 * @param kind what kind of evidence can meet it
 * @param check for {@link Kind#TEST}, the test class that must pass ({@code ParserTest} or {@code
 *     com.example.ParserTest}); empty for every test of the folder. Empty for the other kinds
 * @param status whether it is met
 * @param checkedAt when {@code status} last changed (epoch ms); 0 when never
 */
public record Criterion(String id, String text, Kind kind, String check, Status status, long checkedAt) {

    /** Longest {@link #check}, in characters. */
    public static final int MAX_CHECK = 200;

    /**
     * What can meet a criterion. {@link #MANUAL} and {@link #TEST} are used (O4); the others are kept as they are read,
     * for a later step, and checked by hand meanwhile.
     */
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
        check = kind == Kind.TEST ? cleanCheck(check) : "";
    }

    /** {@code check} as a test class name: stripped, one word, at most {@link #MAX_CHECK} characters. */
    static String cleanCheck(@Nullable String check) {
        String c = check == null ? "" : check.strip();
        int space = c.indexOf(' ');
        if (space >= 0) {
            c = c.substring(0, space);
        }
        return c.length() > MAX_CHECK ? c.substring(0, MAX_CHECK) : c;
    }

    /** A new, unchecked manual criterion. */
    public static Criterion manual(String id, String text) {
        return new Criterion(id, text, Kind.MANUAL, "", Status.UNVERIFIED, 0);
    }

    /** Whether only evidence can mark it: its kind is not {@link Kind#MANUAL}, and evidence for it is observed. */
    public boolean byEvidence() {
        return kind == Kind.TEST;
    }

    /** Whether it counts as met. */
    public boolean met() {
        return status == Status.MET;
    }

    /** This criterion with {@code value}, set by the developer at {@code at}. */
    public Criterion withStatus(Status value, long at) {
        return new Criterion(id, text, kind, check, value, at);
    }

    /** This criterion checked by {@code newKind} ({@code newCheck} for a test class), unchecked again at {@code at}. */
    public Criterion withCheck(Kind newKind, String newCheck, long at) {
        return new Criterion(id, text, newKind, newCheck, Status.UNVERIFIED, at);
    }
}
