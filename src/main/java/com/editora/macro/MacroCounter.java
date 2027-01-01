package com.editora.macro;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The number a macro can insert and count on ({@code macro.insertCounter}): one pass types {@code 1}, the next
 * {@code 2}. It starts again when a recording starts, and otherwise goes on from one replay to the next. Pure.
 */
public final class MacroCounter {

    /** A number, and after it the step when that is not 1: {@code 1}, {@code 001}, {@code 10 +10}, {@code 5 -1}. */
    private static final Pattern WRITTEN = Pattern.compile("(-?)(\\d{1,15})(?:\\s+([+-]\\d{1,9}))?");

    private long start = 1;
    private long step = 1;
    /** Digits a number is padded to with zeros: as many as the start was written with when it begins with one. */
    private int width;

    private long next = start;

    /**
     * Starts the counter at what {@code written} says; false, changing nothing, when it is not a number and an
     * optional step.
     */
    public boolean set(String written) {
        Matcher m = WRITTEN.matcher(written == null ? "" : written.strip());
        if (!m.matches()) {
            return false;
        }
        String digits = m.group(2);
        start = Long.parseLong(m.group(1) + digits);
        step = m.group(3) == null ? 1 : Long.parseLong(m.group(3));
        width = digits.length() > 1 && digits.startsWith("0") ? digits.length() : 0;
        next = start;
        return true;
    }

    /** Back to where the counter starts. */
    public void restart() {
        next = start;
    }

    /** The number to insert now; the one after it comes next. */
    public String take() {
        String text = format(next);
        next += step;
        return text;
    }

    /** What {@link #set} would take to start at the number that comes next, with this step and padding. */
    public String written() {
        return format(next) + (step == 1 ? "" : (step < 0 ? " " : " +") + step);
    }

    private String format(long value) {
        String digits = String.valueOf(Math.abs(value));
        return (value < 0 ? "-" : "") + "0".repeat(Math.max(0, width - digits.length())) + digits;
    }
}
