package com.editora.activity;

import java.util.Locale;

/**
 * How the Activity view writes its numbers: sizes, CPU, durations. Unit symbols are the same in every
 * language, so these need no catalog; an unknown value is an em dash.
 */
public final class ActivityText {

    /** What an unknown value reads as. */
    public static final String UNKNOWN = "—";

    private ActivityText() {}

    /** {@code 512 KB}, {@code 12.3 MB}, {@code 1.50 GB}; {@link #UNKNOWN} below zero. */
    public static String bytes(long bytes) {
        if (bytes < 0) {
            return UNKNOWN;
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.ROOT, "%.0f KB", kb);
        }
        double mb = kb / 1024;
        if (mb < 1024) {
            return String.format(Locale.ROOT, mb < 100 ? "%.1f MB" : "%.0f MB", mb);
        }
        return String.format(Locale.ROOT, "%.2f GB", mb / 1024);
    }

    /** {@code 0.4 %}, {@code 12 %}, {@code 230 %} (of one core); {@link #UNKNOWN} below zero. */
    public static String percent(double percent) {
        if (percent < 0) {
            return UNKNOWN;
        }
        return String.format(Locale.ROOT, percent < 10 ? "%.1f %%" : "%.0f %%", percent);
    }

    /** {@code 0 ms}, {@code 850 ms}, {@code 3.2 s}; {@link #UNKNOWN} below zero. */
    public static String millis(double millis) {
        if (millis < 0) {
            return UNKNOWN;
        }
        if (millis < 1000) {
            return String.format(Locale.ROOT, "%.0f ms", millis);
        }
        return String.format(Locale.ROOT, "%.1f s", millis / 1000);
    }

    /** A running time: {@code 45 s}, {@code 12 min}, {@code 3 h 05 min}, {@code 2 d 4 h}; {@link #UNKNOWN} below zero. */
    public static String elapsed(long millis) {
        if (millis < 0) {
            return UNKNOWN;
        }
        long s = millis / 1000;
        if (s < 60) {
            return s + " s";
        }
        long min = s / 60;
        if (min < 60) {
            return min + " min";
        }
        long h = min / 60;
        if (h < 24) {
            return String.format(Locale.ROOT, "%d h %02d min", h, min % 60);
        }
        return (h / 24) + " d " + (h % 24) + " h";
    }
}
