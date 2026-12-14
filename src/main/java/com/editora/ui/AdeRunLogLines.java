package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import com.editora.logviewer.LogLevel;
import com.editora.logviewer.LogPatterns;
import com.editora.run.RunnerPaths;
import com.editora.run.StackTraceLinks;
import com.editora.search.SourceFileFinder;
import org.jspecify.annotations.Nullable;

/**
 * The lines of an app's output in the Run pane (docs/ade-ide-tools.md, T9): each line's level, read as the log viewer
 * reads it ({@link LogPatterns#levelOf}, a line with none continuing the record before it), whether it belongs to a
 * Java or Python stack trace, and the source location a trace's frame (or a warning) names ({@link StackTraceLinks}).
 * A trace's lines share a number, so Ask the Agent can take the whole trace; they count as errors, so the Errors
 * filter keeps a Python traceback that has no level word on any of its lines. One classifier per file, fed its lines
 * in order. Pure, except {@link #resolve}, which reads the disk.
 */
final class AdeRunLogLines {

    /**
     * One line: its {@code text} as written, its {@code level} (its own, or the record's it continues; null when
     * nothing before it said one), the source location it names ({@code link}, null for none), and the number of the
     * stack trace it belongs to ({@code trace}, 0 for none).
     */
    record Line(String text, @Nullable LogLevel level, StackTraceLinks.@Nullable Link link, int trace) {

        /** Whether the Errors ({@link LogLevel#ERROR}) or Warnings ({@link LogLevel#WARN}) filter keeps it. */
        boolean atLeast(@Nullable LogLevel least) {
            return least == null || (level != null && level.atLeast(least));
        }
    }

    /** Longest line a source location is looked for in: past it, a line is data, not a frame. */
    static final int LINK_SCAN_LIMIT = 2_000;

    /**
     * A Java exception's first line: {@code java.lang.IllegalStateException: boom}, after {@code Exception in thread
     * "main" } when nothing caught it. A qualified name whose last part ends in Exception, Error or Throwable.
     */
    private static final Pattern JAVA_HEAD = Pattern.compile("^(?:Exception in thread \"[^\"]*\" )?"
            + "(?:[\\p{L}_$][\\p{L}\\p{N}_$]*\\.)+[\\p{L}_$][\\p{L}\\p{N}_$]*(?:Exception|Error|Throwable)(?::.*)?$");

    /** A Java trace's other lines: a frame, {@code ... 12 more}, {@code Caused by:} and {@code Suppressed:}. */
    private static final Pattern JAVA_MORE = Pattern.compile(
            "^(?:\\s+at\\s|\\s*\\.\\.\\. \\d+ (?:more|common frames omitted)|\\s*Caused by: |\\s*Suppressed: )");

    private static final Pattern PYTHON_HEAD = Pattern.compile("^Traceback \\(most recent call last\\):\\s*$");

    /** A traceback's last line: the exception, {@code ValueError: bad} or {@code KeyboardInterrupt}. */
    private static final Pattern PYTHON_LAST = Pattern.compile("^[\\p{L}_][\\p{L}\\p{N}_.]*(?::.*)?$");

    /** What Python prints between two tracebacks of one chain. */
    private static final Pattern PYTHON_CHAIN = Pattern.compile("^(?:During handling of the above exception"
            + "|The above exception was the direct cause of the following exception)");

    private enum Mode {
        NONE,
        JAVA,
        PYTHON,
        /** A traceback ended; a blank line, a chain line or the next traceback keep it going. */
        PYTHON_AFTER
    }

    private @Nullable LogLevel last;
    private Mode mode = Mode.NONE;
    private int trace;
    private int traces;

    /** The next line of the file; {@code text} has no line break. */
    Line next(String text) {
        return classify(text, true);
    }

    /**
     * {@code text} as {@link #next} would read it, without moving on: the file's last line while its line break has
     * not been written yet, which is read again with what follows it.
     */
    Line peek(String text) {
        return classify(text, false);
    }

    /** Starts again from the file's first line (it was rotated or truncated). */
    void reset() {
        last = null;
        mode = Mode.NONE;
        trace = 0;
    }

    /** How many traces were read since the classifier was made. */
    int traces() {
        return traces;
    }

    private Line classify(String text, boolean commit) {
        Mode m = mode;
        int t = trace;
        int count = traces;
        @Nullable LogLevel l = last;
        boolean inTrace;
        switch (m) {
            case JAVA -> inTrace = JAVA_MORE.matcher(text).find();
            case PYTHON -> {
                inTrace = true;
                if (text.isEmpty() || !Character.isWhitespace(text.charAt(0))) {
                    // the exception's own line ends it; anything else is not part of it
                    inTrace = PYTHON_LAST.matcher(text).matches();
                    m = inTrace ? Mode.PYTHON_AFTER : Mode.NONE;
                }
            }
            case PYTHON_AFTER -> {
                inTrace = text.isBlank()
                        || PYTHON_CHAIN.matcher(text).find()
                        || PYTHON_HEAD.matcher(text).matches();
                m = !inTrace ? Mode.NONE : PYTHON_HEAD.matcher(text).matches() ? Mode.PYTHON : Mode.PYTHON_AFTER;
            }
            default -> inTrace = false;
        }
        if (!inTrace) {
            if (m != Mode.NONE) {
                l = null; // what follows a trace is not part of the record that threw
            }
            m = Mode.NONE;
            t = 0;
            if (PYTHON_HEAD.matcher(text).matches()) {
                m = Mode.PYTHON;
                inTrace = true;
            } else if (LogPatterns.levelOf(text) == null
                    && JAVA_HEAD.matcher(text).matches()) {
                m = Mode.JAVA;
                inTrace = true;
            }
            if (inTrace) {
                t = ++count; // a second exception straight after the first is a trace of its own
            }
        }
        LogLevel level;
        if (inTrace) {
            level = LogLevel.ERROR;
        } else {
            LogLevel own = LogPatterns.levelOf(text);
            if (own != null) {
                l = own;
            }
            level = l;
        }
        StackTraceLinks.Link link = null;
        if ((inTrace || (level != null && level.atLeast(LogLevel.WARN))) && text.length() <= LINK_SCAN_LIMIT) {
            link = StackTraceLinks.parse(text);
        }
        if (commit) {
            mode = m;
            trace = t;
            traces = count;
            last = l;
        }
        return new Line(text, level, link, t);
    }

    /**
     * The file {@code link} names, found from {@code folder}: an absolute path as it is; a Java frame's class under
     * the folder's source roots ({@code com/foo/Bar.java}); another path relative to the folder, or a CI runner's path
     * shortened until it is one ({@link RunnerPaths}); else a file of that name in the folder. Null when none is a
     * file. Blocking: never the FX thread.
     */
    static @Nullable Path resolve(Path folder, StackTraceLinks.Link link) {
        try {
            Path token = Path.of(link.file());
            if (token.isAbsolute()) {
                if (Files.isRegularFile(token)) {
                    return token.normalize();
                }
            }
            String source = StackTraceLinks.javaSourcePath(link);
            if (source != null) {
                Path found = SourceFileFinder.find(folder, source, () -> false);
                if (found != null) {
                    return found;
                }
            }
            for (String candidate : RunnerPaths.candidates(link.file())) {
                Path c = folder.resolve(candidate).normalize();
                if (c.startsWith(folder) && Files.isRegularFile(c)) {
                    return c;
                }
            }
            Path name = token.getFileName();
            return name == null ? null : SourceFileFinder.find(folder, name.toString(), () -> false);
        } catch (RuntimeException malformed) {
            return null; // not a path on this system
        }
    }

    /**
     * The lines of trace {@code trace} in {@code lines} with up to {@code before} lines ahead of it, as one text; ""
     * when no line is of that trace.
     */
    static String excerpt(List<Line> lines, int trace, int before) {
        int first = -1;
        int end = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trace() == trace) {
                if (first < 0) {
                    first = i;
                }
                end = i + 1;
            } else if (first >= 0) {
                break;
            }
        }
        if (first < 0 || trace == 0) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = Math.max(0, first - before); i < end; i++) {
            out.append(lines.get(i).text()).append('\n');
        }
        return out.toString().stripTrailing();
    }

    /** The exception's own line in trace {@code trace}: a Java trace's first line, a Python traceback's last. */
    static String exceptionLine(List<Line> lines, int trace) {
        String first = null;
        String lastNonBlank = null;
        for (Line line : lines) {
            if (line.trace() != trace) {
                if (first != null) {
                    break;
                }
                continue;
            }
            if (first == null) {
                first = line.text();
            }
            if (!line.text().isBlank() && !Character.isWhitespace(line.text().charAt(0))) {
                lastNonBlank = line.text();
            }
        }
        if (first == null) {
            return "";
        }
        return PYTHON_HEAD.matcher(first).matches() && lastNonBlank != null ? lastNonBlank.strip() : first.strip();
    }
}
