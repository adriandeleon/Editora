package com.editora.vim;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code :s} with the {@code c} flag: each match in turn, under the caret and selected, with Vim's question
 * {@code replace with … (y/n/a/q/l/^E/^Y)?}. {@code y} replaces it, {@code n} leaves it, {@code a} replaces it and
 * every match after it, {@code l} replaces it and stops, {@code q} and Escape stop, {@code Ctrl-E} / {@code Ctrl-Y}
 * scroll. Each replacement is its own undo step, as in Vim. The engine hands it each key until it is done. Pure.
 */
final class SubstituteConfirm {

    private final VimEngine engine;
    private final Pattern pattern;
    /** The replacement as typed ({@link VimPattern#expand} gives each match's text). */
    private final String vimReplacement;
    /** The replacement as typed, for the question. */
    private final String shown;

    private final boolean global;

    private int line;
    private int last;
    /** Where the next search in {@link #line} starts. */
    private int from;
    /** The match asked about: its line and columns, or -1. */
    private int matchLine = -1;

    private int matchStart;
    private int matchEnd;

    private int substitutions;
    private int changedLines;
    private int lastChanged = -1;
    private boolean done;

    SubstituteConfirm(
            VimEngine engine,
            Pattern pattern,
            String vimReplacement,
            String shown,
            boolean global,
            int first,
            int last) {
        this.engine = engine;
        this.pattern = pattern;
        this.vimReplacement = vimReplacement;
        this.shown = shown;
        this.global = global;
        this.line = first;
        this.last = last;
    }

    /** The replacement, for the question the status line asks. */
    String replacement() {
        return shown;
    }

    boolean done() {
        return done;
    }

    /** Finds the first match and asks about it; false (and done) when there is none. */
    boolean start(VimHost host) {
        if (!find(host)) {
            done = true;
            return false;
        }
        show(host);
        return true;
    }

    /** One answer. */
    void key(VimHost host, String key) {
        switch (key) {
            case "y" -> {
                replace(host);
                nextOrFinish(host);
            }
            case "l" -> {
                replace(host);
                finish(host, false);
            }
            case "n" -> {
                skip(host);
                nextOrFinish(host);
            }
            case "a" -> {
                do {
                    replace(host);
                } while (find(host));
                finish(host, false);
            }
            case "q", VimKeys.ESC -> finish(host, true);
            default -> {
                if (key.equals(VimKeys.ctrl('c'))) {
                    finish(host, true);
                } else if (key.equals(VimKeys.ctrl('e'))) {
                    host.scrollBy(1);
                } else if (key.equals(VimKeys.ctrl('y'))) {
                    host.scrollBy(-1);
                }
                // anything else: Vim beeps and asks again
            }
        }
    }

    private void nextOrFinish(VimHost host) {
        if (find(host)) {
            show(host);
        } else {
            finish(host, false);
        }
    }

    /** The next match from {@link #line} and {@link #from}, within the range; false when there is none. */
    private boolean find(VimHost host) {
        VimBuffer b = host.buffer();
        last = Math.min(last, b.lineCount() - 1);
        while (line <= last) {
            String text = b.line(line);
            if (from <= text.length()) {
                Matcher m = pattern.matcher(text);
                if (m.find(from)) {
                    matchLine = line;
                    matchStart = m.start();
                    matchEnd = m.end();
                    return true;
                }
            }
            line++;
            from = 0;
        }
        matchLine = -1;
        return false;
    }

    /** The match under the caret, selected, so the question is about what can be seen. */
    private void show(VimHost host) {
        VimBuffer b = host.buffer();
        int start = b.lineStart(matchLine) + matchStart;
        host.setSelection(start, b.lineStart(matchLine) + matchEnd, start);
    }

    /** {@code n}: on past this match (past this line without {@code g}). */
    private void skip(VimHost host) {
        if (!global) {
            line = matchLine + 1;
            from = 0;
            return;
        }
        line = matchLine;
        from = matchEnd > matchStart ? matchEnd : matchEnd + 1;
    }

    /** Replaces the match asked about; the next search starts after what replaced it. */
    private void replace(VimHost host) {
        VimBuffer b = host.buffer();
        if (!host.editable() || matchLine < 0 || matchLine >= b.lineCount()) {
            return; // read-only now, or the line is gone
        }
        String text = b.line(matchLine);
        Matcher m = pattern.matcher(text);
        if (!m.find(Math.min(matchStart, text.length()))) {
            return;
        }
        // Where the match is now: the line may have changed under the question (a paste, a format, the other view).
        matchStart = m.start();
        matchEnd = m.end();
        StringBuilder sb = new StringBuilder();
        m.appendReplacement(sb, Matcher.quoteReplacement(VimPattern.expand(vimReplacement, m)));
        String with = sb.substring(m.start());
        int start = b.lineStart(matchLine) + matchStart;
        int end = b.lineStart(matchLine) + matchEnd;
        engine.change(host, () -> b.replace(start, end, with)); // one undo step each, as Vim's
        substitutions++;
        int breaks = (int) with.chars().filter(c -> c == '\n').count();
        if (matchLine != lastChanged) {
            changedLines++;
        }
        lastChanged = matchLine + breaks; // the line the substitution left, as Vim's caret goes to
        last += breaks;
        if (!global) {
            line = matchLine + breaks + 1;
            from = 0;
            return;
        }
        line = matchLine + breaks;
        int tail = breaks == 0 ? matchStart + with.length() : with.length() - with.lastIndexOf('\n') - 1;
        from = matchEnd > matchStart || !with.isEmpty() ? tail : tail + 1;
    }

    /** Done: the caret on the match asked about ({@code q}), else on the last line changed; the count said. */
    private void finish(VimHost host, boolean quit) {
        done = true;
        VimBuffer b = host.buffer();
        if (quit && matchLine >= 0) {
            engine.caretTo(host, b.lineStart(matchLine) + matchStart);
        } else if (lastChanged >= 0) {
            engine.caretTo(host, Motions.firstNonBlank(b, Math.min(lastChanged, b.lineCount() - 1)));
        } else {
            host.setCaret(host.caret()); // the selection goes; the caret stays where it was shown
        }
        if (changedLines > 1 || substitutions > 2) {
            engine.say(host, "info.substitutions", false, substitutions, changedLines);
        }
    }
}
