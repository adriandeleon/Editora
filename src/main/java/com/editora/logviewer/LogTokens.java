package com.editora.logviewer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Splits one log line into the parts a console colours: its timestamp, level, process id, thread, logger, the
 * exception classes it names, and — on a stack-trace line — the frame and its source location. Pure (java.base
 * only), so it is unit-tested and the consoles call it per line as output arrives.
 *
 * <p>It reads the layouts Java servers write without being told which one: Spring Boot's
 * ({@code 2026-12-06T10:30:45.123+01:00  INFO 4242 --- [app] [main] c.e.DemoApplication : Started}), Logback's
 * ({@code 10:30:45.123 [main] INFO  com.example.Foo - message}), Log4j's, java.util.logging's two-line records and
 * Python's {@code logging}. The <em>header</em> of a line — what comes before its message — is the part up to the
 * separator after the level ({@code " : "}, {@code " - "}); threads, the process id and the logger are only looked
 * for there, so a bracket or a dotted name inside a message is left alone. A line with no level gets no header
 * parts: it is a continuation (a wrapped message, a stack trace) or not a log line at all.
 *
 * <p>The scans are bounded ({@link #HEADER_LIMIT}, {@link #MESSAGE_LIMIT}) so a 64 KiB line costs no more than a
 * short one.
 */
public final class LogTokens {

    private LogTokens() {}

    /** Characters of a line searched for its header (timestamp, level, thread, logger). */
    static final int HEADER_LIMIT = 256;

    /** Characters of a header searched for its level, as {@link LogPatterns} does. */
    private static final int LEVEL_PREFIX = 96;

    /** Characters of a line searched for exception names. */
    static final int MESSAGE_LIMIT = 2048;

    /** {@code [start, end)} of the line is drawn with {@code styleClass}. */
    public record Token(int start, int end, String styleClass) {}

    /** The style class of a level token. */
    public static String levelClass(LogLevel level) {
        return switch (level) {
            case ERROR, FATAL -> "log-level-error";
            case WARN -> "log-level-warn";
            case INFO -> "log-level-info";
            case DEBUG -> "log-level-debug";
            case TRACE -> "log-level-trace";
        };
    }

    private static final String DATE_TIME = "\\d{4}[-/]\\d{2}[-/]\\d{2}[ T]\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d{1,9})?"
            + "(?:Z|[+-]\\d{2}:?\\d{2}|\\s?(?:UTC|GMT))?";
    private static final String TIME = "\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d{1,9})?";
    private static final String SYSLOG = "[A-Z][a-z]{2}\\s+\\d{1,2}\\s+\\d{2}:\\d{2}:\\d{2}";
    /** java.util.logging's SimpleFormatter: {@code Dec 06, 2026 10:30:45 AM}. */
    private static final String JUL = "[A-Z][a-z]{2}\\s+\\d{1,2},\\s+\\d{4}\\s+\\d{1,2}:\\d{2}:\\d{2}\\s+[AP]M";

    private static final Pattern TIMESTAMP =
            Pattern.compile("^\\s*\\[?(?:" + DATE_TIME + "|" + JUL + "|" + SYSLOG + "|" + TIME + ")\\]?");

    /** An uppercase level word standing alone (not part of an identifier or a file name), as {@link LogPatterns}. */
    private static final Pattern LEVEL_UPPER =
            Pattern.compile("(?<![A-Za-z0-9_.$])(?:" + LogLevel.wordAlternation() + ")(?![A-Za-z0-9_])(?!\\.[A-Za-z])");

    /** A bracketed level of any case: {@code [error]}, {@code [ WARN ]}. */
    private static final Pattern LEVEL_BRACKETED =
            Pattern.compile("(?i)\\[\\s*(?:" + LogLevel.wordAlternation() + ")\\s*\\]");

    /** A level of any case opening the line (after a timestamp) and followed by a colon: {@code info: …}. */
    private static final Pattern LEVEL_LEADING_WORD =
            Pattern.compile("(?i)\\G\\s*(?:" + LogLevel.wordAlternation() + ")(?=:)");

    /** Spring Boot's process id and the separator after it: {@code 4242 ---}. */
    private static final Pattern PID = Pattern.compile("(?<![\\w.])(\\d{1,10})\\s+(---)(?=\\s)");

    /**
     * A bracketed part of the header standing alone — a thread, or Spring Boot 3's application name — not one inside
     * a name (Tomcat's logger {@code o.a.c.c.C.[.[.[/].[dispatcherServlet]}).
     */
    private static final Pattern BRACKET = Pattern.compile("(?<!\\S)\\[[^\\[\\]]{1,120}\\]");

    /** A logger: a dotted name ({@code com.example.Foo}, Spring's {@code c.e.d.DemoApplication}) or a bare word. */
    private static final Pattern LOGGER = Pattern.compile("[A-Za-z_$][\\w$]*(?:[.$][\\w$]+)*");

    /** The message separator after the header: Spring Boot's padded colon, a dash, or a colon. */
    private static final Pattern SEPARATOR = Pattern.compile("\\s+:\\s|\\s+-\\s|:\\s");

    /** A thrown class named in a message: {@code java.lang.IllegalStateException}, {@code SQLException}. */
    private static final Pattern EXCEPTION =
            Pattern.compile("(?<![\\w$.])(?:[a-zA-Z_$][\\w$]*\\.)*[A-Z][\\w$]*(?:Exception|Error|Throwable)(?![\\w$])");

    /** {@code Caused by:} / {@code Suppressed:} opening a nested exception. */
    private static final Pattern CAUSED_BY = Pattern.compile("^\\s*(?:Caused by|Suppressed):");

    /** A Java stack frame: {@code \tat com.example.Foo.bar(Foo.java:12)}. */
    private static final Pattern FRAME = Pattern.compile("^\\s+(at\\s.*?)\\s*$");

    /** A frame's source location, in parentheses at its end. */
    private static final Pattern LOCATION = Pattern.compile("\\(([^()]*)\\)\\s*$");

    /** The {@code ... 12 more} / {@code ... 3 common frames omitted} line ending a nested trace. */
    private static final Pattern MORE = Pattern.compile("^\\s*\\.\\.\\. \\d+ (?:more|common frames omitted)\\s*$");

    /** A Python traceback's {@code File "x.py", line 12, in f} line. */
    private static final Pattern PY_FRAME = Pattern.compile("^\\s+File \"[^\"]+\", line \\d+(?:, in .*)?$");

    /** A {@code key=} of a structured (logfmt) line. */
    private static final Pattern KEY = Pattern.compile("(?<![\\w.=\"])([A-Za-z_][\\w.-]{0,40})=(?=[^\\s=])");

    /** Spring Boot's start-up banner line: {@code  :: Spring Boot ::  (v3.4.0)}. */
    private static final Pattern BANNER = Pattern.compile("^\\s*:: [A-Za-z][\\w .-]* ::\\s+\\(v?[\\w.-]+\\)\\s*$");

    /** The parts of {@code line}, in order and not overlapping; an empty list for a line with nothing to colour. */
    public static List<Token> of(String line) {
        List<Token> out = new ArrayList<>();
        if (line.isEmpty()) {
            return out;
        }
        if (frame(line, out)) {
            return out;
        }
        if (BANNER.matcher(line).find()) {
            out.add(new Token(0, line.length(), "log-banner"));
            return out;
        }
        String head = line.length() > HEADER_LIMIT ? line.substring(0, HEADER_LIMIT) : line;
        int messageStart = header(head, out);
        exceptions(line, messageStart, out);
        if (messageStart > 0) {
            keys(line, messageStart, out);
        }
        out.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return out;
    }

    /** A stack-trace line, coloured whole; false when {@code line} is not one. */
    private static boolean frame(String line, List<Token> out) {
        if (line.charAt(0) != ' '
                && line.charAt(0) != '\t'
                && line.charAt(0) != '.'
                && line.charAt(0) != 'C'
                && line.charAt(0) != 'S') {
            return false;
        }
        String head = line.length() > MESSAGE_LIMIT ? line.substring(0, MESSAGE_LIMIT) : line;
        Matcher caused = CAUSED_BY.matcher(head);
        if (caused.find()) {
            int start = caused.end() - (caused.group().strip().length());
            out.add(new Token(start, caused.end(), "log-exception-cause"));
            exceptions(line, caused.end(), out);
            return true;
        }
        if (MORE.matcher(head).find()) {
            int start = head.indexOf('.');
            out.add(new Token(start, head.stripTrailing().length(), "log-frame"));
            return true;
        }
        if (PY_FRAME.matcher(head).find()) {
            int start = head.indexOf('F');
            out.add(new Token(start, head.length(), "log-frame"));
            return true;
        }
        Matcher frame = FRAME.matcher(head);
        if (!frame.find() || head.length() < line.length()) {
            return false;
        }
        int start = frame.start(1);
        int end = frame.end(1);
        Matcher location = LOCATION.matcher(line.substring(start, end));
        if (location.find()) {
            int locStart = start + location.start(1);
            int locEnd = start + location.end(1);
            out.add(new Token(start, locStart, "log-frame"));
            out.add(new Token(locStart, locEnd, "log-location"));
            if (locEnd < end) {
                out.add(new Token(locEnd, end, "log-frame"));
            }
        } else {
            out.add(new Token(start, end, "log-frame"));
        }
        return true;
    }

    /**
     * The header of {@code head}: adds its timestamp, level, process id, threads and logger, and returns where its
     * message starts (0 when the line has no level, so no header).
     */
    private static int header(String head, List<Token> out) {
        int pos = 0;
        Matcher ts = TIMESTAMP.matcher(head);
        int tsStart = -1;
        int tsEnd = 0;
        if (ts.find()) {
            tsStart = ts.start() + (head.length() - head.stripLeading().length());
            tsEnd = ts.end();
            pos = tsEnd;
        }
        int[] level = level(head, pos);
        if (level == null) {
            if (tsStart >= 0) {
                out.add(new Token(tsStart, tsEnd, "log-timestamp"));
            }
            return 0;
        }
        LogLevel parsed = LogLevel.fromToken(head.substring(level[0], level[1]).replaceAll("[\\[\\]\\s]", ""));
        if (parsed == null) {
            return 0;
        }
        if (tsStart >= 0) {
            out.add(new Token(tsStart, tsEnd, "log-timestamp"));
        }
        out.add(new Token(level[0], level[1], levelClass(parsed)));

        // The message starts after the first separator past the level and every bracket of the header.
        int searchFrom = level[1];
        Matcher pid = PID.matcher(head);
        if (pid.find(level[1]) && head.substring(level[1], pid.start()).isBlank()) {
            out.add(new Token(pid.start(1), pid.end(1), "log-pid"));
            out.add(new Token(pid.start(2), pid.end(2), "log-punctuation"));
            searchFrom = pid.end();
        }
        int headerEnd = head.length();
        int messageStart = head.length();
        Matcher sep = SEPARATOR.matcher(head);
        int from = searchFrom;
        while (sep.find(from)) {
            if (insideBracket(head, sep.start())) {
                from = sep.start() + 1;
                continue;
            }
            if (!headerLike(head, searchFrom, sep.start())) {
                break; // "[INFO] Downloading from central: https://…" — a colon of the message
            }
            headerEnd = sep.start();
            messageStart = sep.end();
            int colon = firstNonSpace(head, sep.start());
            out.add(new Token(colon, colon + 1, "log-punctuation"));
            break;
        }
        if (headerEnd == head.length()) {
            // No separator: the header ends at the level (and its brackets), the rest is the message.
            headerEnd = searchFrom;
            messageStart = searchFrom;
        }

        // Threads before and after the level, and the logger: the last name of the header outside the brackets.
        Matcher bracket = BRACKET.matcher(head);
        int scan = tsEnd;
        int loggerFrom = searchFrom;
        while (bracket.find(scan) && bracket.start() < headerEnd) {
            if (!overlaps(out, bracket.start(), bracket.end())) {
                out.add(new Token(bracket.start(), bracket.end(), "log-thread"));
                if (bracket.end() > loggerFrom) {
                    loggerFrom = bracket.end();
                }
            }
            scan = bracket.end();
        }
        int loggerEnd = headerEnd;
        while (loggerEnd > loggerFrom && Character.isWhitespace(head.charAt(loggerEnd - 1))) {
            loggerEnd--;
        }
        if (loggerEnd > loggerFrom) {
            // The last word of the header, read backwards from its end, is the logger if it reads as a name.
            int start = loggerEnd;
            while (start > loggerFrom && !Character.isWhitespace(head.charAt(start - 1))) {
                start--;
            }
            if (LOGGER.matcher(head).region(start, loggerEnd).matches() && !overlaps(out, start, loggerEnd)) {
                out.add(new Token(start, loggerEnd, "log-logger"));
            }
        }
        // A level after the bracket, the timestamp after the thread (Logback): the header ends at the separator.
        return Math.max(messageStart, 1);
    }

    /** {@code [start, end)} of the level token of {@code head} from {@code from}, or null. */
    private static int @Nullable [] level(String head, int from) {
        int limit = Math.min(head.length(), from + LEVEL_PREFIX);
        if (from >= limit) {
            return null;
        }
        Matcher upper = LEVEL_UPPER.matcher(head).region(from, limit);
        upper.useTransparentBounds(true); // the look-behind sees what precedes the region
        int[] best = null;
        if (upper.find()) {
            best = new int[] {upper.start(), upper.end()};
        }
        int bracket = head.indexOf('[', from);
        if (bracket >= 0 && bracket < limit && (best == null || bracket < best[0])) {
            Matcher bracketed = LEVEL_BRACKETED.matcher(head).region(bracket, limit);
            if (bracketed.find() && (best == null || bracketed.start() < best[0])) {
                best = new int[] {bracketed.start(), bracketed.end()};
            }
        }
        if (best == null) {
            Matcher word = LEVEL_LEADING_WORD.matcher(head);
            if (word.find(from)) {
                best = new int[] {firstNonSpace(head, word.start()), word.end()};
            }
        }
        return best;
    }

    private static void exceptions(String line, int from, List<Token> out) {
        int limit = Math.min(line.length(), MESSAGE_LIMIT);
        if (from >= limit) {
            return;
        }
        Matcher m = EXCEPTION.matcher(line).region(from, limit);
        while (m.find()) {
            if (!overlaps(out, m.start(), m.end())) {
                out.add(new Token(m.start(), m.end(), "log-exception"));
            }
        }
    }

    private static void keys(String line, int from, List<Token> out) {
        int limit = Math.min(line.length(), MESSAGE_LIMIT);
        if (from >= limit || line.indexOf('=', from) < 0) {
            return;
        }
        Matcher m = KEY.matcher(line).region(from, limit);
        while (m.find()) {
            if (!overlaps(out, m.start(1), m.end(1))) {
                out.add(new Token(m.start(1), m.end(1), "log-key"));
            }
        }
    }

    /**
     * Whether {@code head[from, to)} reads as the rest of a header: brackets (threads) and at most one name (the
     * logger), not words of a message.
     */
    static boolean headerLike(String head, int from, int to) {
        String rest = BRACKET.matcher(head.substring(from, to)).replaceAll(" ").strip();
        for (int i = 0; i < rest.length(); i++) {
            if (Character.isWhitespace(rest.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean insideBracket(String s, int at) {
        int open = s.lastIndexOf('[', at);
        return open >= 0 && s.lastIndexOf(']', at) < open && s.indexOf(']', at) >= 0;
    }

    private static int firstNonSpace(String s, int from) {
        int i = from;
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
            i++;
        }
        return i;
    }

    private static boolean overlaps(List<Token> tokens, int start, int end) {
        for (Token t : tokens) {
            if (start < t.end() && t.start() < end) {
                return true;
            }
        }
        return false;
    }
}
