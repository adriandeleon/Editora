package com.editora.harness;

import java.util.Locale;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * What keeps a long Editora Agent turn going when things go wrong, as pure decisions: which provider failures are
 * worth another try and how long to wait first, which mean the context window is full, and the notes the agent
 * itself adds to a turn (marked so a reopened chat does not show them as the user's). Milestone 8 of {@code
 * docs/agent-harness-plan.md}. Unit-tested.
 */
final class Endurance {

    private Endurance() {}

    /** What a failed request was. */
    enum Kind {
        /** Worth another try: rate limits, an overloaded or failing server, a dropped connection. */
        TRANSIENT,
        /** The request did not fit the model's context window: compact, then try again. */
        CONTEXT_FULL,
        /** Anything else: a bad key, a bad request. Said to the user. */
        OTHER
    }

    /** How many times a request is sent in all before a transient failure is given up on. */
    static final int MAX_ATTEMPTS = 4;

    /** The longest wait before another try, in milliseconds, whatever the provider asks for. */
    static final long MAX_WAIT_MILLIS = 30_000;

    /** How many times a reply cut at the length limit is continued, per turn. */
    static final int MAX_CONTINUATIONS = 2;

    /** The same call (tool and arguments) this many times in a turn gets a note that it already ran. */
    static final int LOOP_WARN = 3;

    /** The same call this many times in a turn stops the turn. */
    static final int LOOP_STOP = 5;

    /** The start of a message the agent adds to a turn itself; a replay never shows it as a prompt. */
    static final String NOTE_TAG = "<harness_note>";

    static final String CONTINUE = NOTE_TAG + " Your reply was cut off at the length limit. Continue exactly where it"
            + " stopped, without repeating what you already wrote.";

    static final String ANSWER_NOW = NOTE_TAG + " You ended without saying anything to the user. Answer them now, or"
            + " call the tool you need.";

    private static final Pattern CONTEXT_FULL = Pattern.compile(
            "context[ _-]?length|context window|maximum context|too many tokens|prompt is too long|"
                    + "reduce the length|token limit|context_length_exceeded",
            Pattern.CASE_INSENSITIVE);

    /** What an HTTP {@code status} with error {@code message} means. Pure. */
    static Kind classify(int status, String message) {
        String m = message == null ? "" : message;
        if ((status == 400 || status == 413 || status == 422)
                && CONTEXT_FULL.matcher(m).find()) {
            return Kind.CONTEXT_FULL;
        }
        if (status == 408 || status == 409 || status == 425 || status == 429 || status == 529 || status >= 500) {
            return Kind.TRANSIENT;
        }
        return Kind.OTHER;
    }

    /**
     * How long to wait before try {@code attempt + 1} (attempt 1 was the first send): what the provider's {@code
     * Retry-After} asked for, else 1, 2, 4… times {@code baseMillis}; never more than {@link #MAX_WAIT_MILLIS}. Pure.
     */
    static long waitMillis(int attempt, @Nullable Long retryAfterMillis, long baseMillis) {
        long wait = retryAfterMillis != null && retryAfterMillis >= 0
                ? retryAfterMillis
                : baseMillis * (1L << Math.min(10, Math.max(0, attempt - 1)));
        return Math.min(MAX_WAIT_MILLIS, wait);
    }

    /** A {@code Retry-After} header's seconds as milliseconds; null when absent or a date (not worth parsing). */
    static @Nullable Long retryAfterMillis(@Nullable String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            double seconds = Double.parseDouble(header.strip());
            return seconds < 0 ? null : (long) (seconds * 1000);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Whether {@code content} is a note the agent added, not something the user typed. Pure. */
    static boolean isNote(String content) {
        return content.startsWith(NOTE_TAG);
    }

    /** The key two calls share when they are the same call: the tool and its arguments, spacing aside. Pure. */
    static String callKey(String name, String arguments) {
        return name + " "
                + (arguments == null ? "" : arguments.strip().replaceAll("\\s+", " ")).toLowerCase(Locale.ROOT);
    }

    /** The note put in front of a result the model asked for {@code count} times already this turn. Pure. */
    static String loopNote(int count) {
        return "[You have made this same call " + count + " times this turn and the answer is the one you had."
                + " Use it, or try something else; " + LOOP_STOP + " identical calls stop the turn.]\n";
    }
}
