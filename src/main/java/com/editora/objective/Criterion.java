package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One acceptance criterion of an objective. A {@link Kind#MANUAL} one is marked met or not met by the developer, and
 * when ({@code checkedAt}). One checked by tests, a build, static analysis, diagnostics or an artifact is met only by
 * evidence of that kind that Editora observed at the current files ({@link EvidenceRules}, O4, C4): nobody's word marks
 * it, the developer's or the agent's. The agent's word never marks any.
 *
 * @param id unique within its objective ({@code c1}, {@code c2}, …)
 * @param text what must be true, as the developer wrote it
 * @param kind what kind of evidence can meet it
 * @param check what must pass: for {@link Kind#TEST}, a test class or method ({@code ParserTest}, {@code
 *     com.example.ParserTest}, {@code ParserTest#parses}), empty for every test of the folder; for {@link Kind#BUILD},
 *     the build's tasks, empty for any build; for {@link Kind#ANALYSIS}, the analyser's tasks ({@code spotbugs:check});
 *     for {@link Kind#DIAGNOSTICS}, {@link #NEW_ISSUES} or empty for no errors; for {@link Kind#ARTIFACT}, the file's
 *     path in the folder. Empty for the other kinds
 * @param status whether it is met
 * @param checkedAt when {@code status} last changed (epoch ms); 0 when never
 */
public record Criterion(String id, String text, Kind kind, String check, Status status, long checkedAt) {

    /** Longest {@link #check}, in characters. */
    public static final int MAX_CHECK = 200;

    /** The {@link #check} of a {@link Kind#DIAGNOSTICS} criterion that no problem be new since the base (C4). */
    public static final String NEW_ISSUES = "new";

    /**
     * What can meet a criterion. {@link #COVERAGE} and {@link #REVIEW} are kept as they are read, for a later step, and
     * checked by hand meanwhile.
     */
    public enum Kind {
        MANUAL,
        TEST,
        BUILD,
        ANALYSIS,
        DIAGNOSTICS,
        ARTIFACT,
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
        check = cleanCheck(kind, check);
    }

    /**
     * {@code check} as {@code kind} reads it, at most {@link #MAX_CHECK} characters: one word for tests, a method's
     * parentheses left out; single spaces between a build's or an analyser's tasks; a path with forward slashes for an
     * artifact.
     */
    static String cleanCheck(Kind kind, @Nullable String check) {
        String c = check == null ? "" : check.strip();
        c = switch (kind) {
            case TEST -> {
                int space = c.indexOf(' ');
                String word = space >= 0 ? c.substring(0, space) : c;
                int hash = word.indexOf('#');
                int paren = word.indexOf('(');
                String name = hash > 0 && paren > hash ? word.substring(0, paren) : word;
                yield name.endsWith("#") ? name.substring(0, name.length() - 1) : name;
            }
            case BUILD, ANALYSIS -> c.replaceAll("\\s+", " ");
            case DIAGNOSTICS -> NEW_ISSUES.equals(c) ? c : "";
            case ARTIFACT -> c.replace('\\', '/');
            case MANUAL, COVERAGE, REVIEW -> "";
        };
        return c.length() > MAX_CHECK ? c.substring(0, MAX_CHECK) : c;
    }

    /** Whether {@code check} names one test method ({@code ParserTest#parses}, C4). */
    public static boolean namesMethod(String check) {
        return check.indexOf('#') > 0;
    }

    /** A new, unchecked manual criterion. */
    public static Criterion manual(String id, String text) {
        return new Criterion(id, text, Kind.MANUAL, "", Status.UNVERIFIED, 0);
    }

    /** Whether only evidence can mark it: Editora observes checks of its kind. */
    public boolean byEvidence() {
        return observable(kind);
    }

    /** Whether Editora observes checks of {@code kind}: the ones the developer can choose beside by hand. */
    static boolean observable(Kind kind) {
        return switch (kind) {
            case TEST, BUILD, ANALYSIS, DIAGNOSTICS, ARTIFACT -> true;
            case MANUAL, COVERAGE, REVIEW -> false;
        };
    }

    /** Whether Editora can run its check itself, on Run Check (C4): not tests, which Run Tests runs. */
    public boolean runnable() {
        return byEvidence() && kind != Kind.TEST;
    }

    /** Whether it counts as met. */
    public boolean met() {
        return status == Status.MET;
    }

    /** This criterion with {@code value}, set by the developer at {@code at}. */
    public Criterion withStatus(Status value, long at) {
        return new Criterion(id, text, kind, check, value, at);
    }

    /** This criterion checked by {@code newKind} ({@code newCheck}: see {@link #check}), unchecked again at {@code at}. */
    public Criterion withCheck(Kind newKind, String newCheck, long at) {
        return new Criterion(id, text, newKind, newCheck, Status.UNVERIFIED, at);
    }
}
