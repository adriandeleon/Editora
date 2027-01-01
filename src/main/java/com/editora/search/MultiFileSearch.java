package com.editora.search;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.editora.text.SearchMatcher;
import org.jspecify.annotations.Nullable;

/**
 * Pure helpers for multi-file search: find per-line matches in a text, and apply a replacement to every
 * match. Reuses {@link SearchMatcher}. No JavaFX / no IO, so it is unit-tested.
 */
public final class MultiFileSearch {

    /** Outcome of a whole-text replace: the new text and how many matches were replaced. */
    public record ReplaceResult(String text, int count) {}

    private MultiFileSearch() {}

    /** Every match in {@code text}, line by line (1-based line/col), each carrying its line's text. */
    public static List<LineMatch> matchesInText(String text, SearchQuery q) {
        return matchesInText(text, q, Integer.MAX_VALUE);
    }

    /**
     * Passed as {@code unicodeClasses} by Find in Files, so the Java side reads a regex the way ripgrep's
     * Rust engine does: {@code \w}, {@code \d}, {@code \s} and {@code \b} are Unicode-aware there and
     * ASCII-only in {@code java.util.regex} by default. Without it one search disagreed with itself — ripgrep
     * matched {@code \w+} against {@code café} in a closed file while the same file, once open, matched only
     * {@code caf}, and Replace All (always Java) rewrote a different span than the preview showed.
     */
    public static final boolean UNICODE_CLASSES = true;

    /** As {@link #matchesInText(String, SearchQuery)}, stopping once {@code limit} matches are collected. */
    public static List<LineMatch> matchesInText(String text, SearchQuery q, int limit) {
        return matchesInText(text, q, limit, false);
    }

    /** As above; {@code unicodeClasses} selects the ripgrep-compatible regex dialect ({@link #UNICODE_CLASSES}). */
    public static List<LineMatch> matchesInText(String text, SearchQuery q, int limit, boolean unicodeClasses) {
        List<LineMatch> out = new ArrayList<>();
        if (text == null
                || text.isEmpty()
                || q == null
                || q.text() == null
                || q.text().isEmpty()
                || limit <= 0
                || Thread.currentThread().isInterrupted()) {
            return out;
        }
        Pattern unicode = unicodeClasses && q.regex() ? unicodeRegex(q) : null;
        if (unicodeClasses && q.regex() && unicode == null) {
            return out; // bad pattern
        }
        int line = 1;
        int start = 0;
        int n = text.length();
        for (int i = 0; i <= n; i++) {
            if ((i & 0x3FF) == 0 && Thread.currentThread().isInterrupted()) {
                return out;
            }
            if (i == n || text.charAt(i) == '\n') {
                int end = i > start && text.charAt(i - 1) == '\r' ? i - 1 : i; // drop a trailing CR
                String lineText = text.substring(start, end);
                int remaining = Math.max(0, limit - out.size());
                for (int[] m : lineMatches(lineText, q, unicode, remaining)) {
                    out.add(new LineMatch(line, m[0] + 1, m[1] - m[0], lineText));
                    if (out.size() >= limit) {
                        return out;
                    }
                }
                line++;
                start = i + 1;
            }
        }
        return out;
    }

    /**
     * Replaces every match of {@code q} in {@code text}. In regex mode the replacement supports
     * capture-group references ({@code $1}/{@code ${name}}, with {@code \} escapes); in literal mode
     * {@code $}/{@code \} are inserted verbatim. A bad group reference is a graceful no-op (text unchanged).
     *
     * <p><b>Line-oriented</b>, exactly like {@link #matchesInText} — the matcher runs per line (a trailing
     * {@code \r} excluded, EOLs preserved), so what Replace All changes is precisely what the search preview
     * showed. (A whole-text regex replace instead diverged from the per-line preview: {@code ;$} matched every
     * line in the panel but only once at end-of-file, and a cross-line regex like {@code foo\nbar} matched
     * nothing in the panel yet rewrote across the newline.)
     */
    public static ReplaceResult replaceAll(String text, SearchQuery q, String replacement) {
        return replaceAll(text, q, replacement, false);
    }

    /** As above; {@code unicodeClasses} selects the ripgrep-compatible regex dialect ({@link #UNICODE_CLASSES}). */
    public static ReplaceResult replaceAll(String text, SearchQuery q, String replacement, boolean unicodeClasses) {
        return replaceAllBut(text, q, replacement, unicodeClasses, List.of());
    }

    /**
     * As {@link #replaceAll(String, SearchQuery, String, boolean)}, leaving the matches {@code leftOut} as they are.
     * They are places in the text the search saw: when one of them is not a match on the same line any more, nothing
     * is replaced and the count is {@link #MOVED}, since the one to leave alone can no longer be told from the others.
     */
    public static ReplaceResult replaceAllBut(
            String text, SearchQuery q, String replacement, boolean unicodeClasses, List<LineMatch> leftOut) {
        if (text == null) {
            return new ReplaceResult("", 0);
        }
        if (q == null || q.text() == null || q.text().isEmpty()) {
            return new ReplaceResult(text, 0);
        }
        String repl = replacement == null ? "" : replacement;
        String regexRepl = SearchMatcher.regexReplacement(repl); // \n and \t: a newline and a tab
        Pattern regex = !q.regex()
                ? null
                : unicodeClasses
                        ? unicodeRegex(q)
                        : SearchMatcher.compileRegex(q.text(), q.caseSensitive(), q.wholeWord());
        Pattern unicode = unicodeClasses ? regex : null;
        if (q.regex() && regex == null) {
            return new ReplaceResult(text, 0); // bad pattern → leave the text untouched
        }
        Map<Integer, List<LineMatch>> keep = new HashMap<>();
        leftOut.forEach(
                m -> keep.computeIfAbsent(m.line(), l -> new ArrayList<>()).add(m));
        int found = 0;
        int line = 0;
        StringBuilder out = new StringBuilder(text.length());
        int count = 0;
        int n = text.length();
        int i = 0;
        try {
            while (i <= n) {
                int nl = text.indexOf('\n', i);
                int lineEnd = nl < 0 ? n : nl;
                int contentEnd = lineEnd > i && text.charAt(lineEnd - 1) == '\r' ? lineEnd - 1 : lineEnd;
                String content = text.substring(i, contentEnd);
                List<int[]> ms = lineMatches(content, q, unicode, Integer.MAX_VALUE);
                List<LineMatch> kept = keep.isEmpty() ? null : keep.get(++line);
                if (kept != null) {
                    int replaced = replaceOthers(out, content, ms, kept, regex, regex != null ? regexRepl : repl);
                    if (replaced < 0) {
                        return new ReplaceResult(text, MOVED);
                    }
                    found += kept.size();
                    count += replaced;
                } else if (ms.isEmpty()) {
                    out.append(content);
                } else if (regex != null) {
                    out.append(regex.matcher(content).replaceAll(regexRepl)); // honors $1/${name} on this line
                    count += ms.size();
                } else {
                    int last = 0;
                    for (int[] m : ms) {
                        out.append(content, last, m[0]).append(repl);
                        last = m[1];
                    }
                    out.append(content, last, content.length());
                    count += ms.size();
                }
                out.append(text, contentEnd, nl < 0 ? n : nl + 1); // preserve this line's \r?\n terminator
                if (nl < 0) {
                    break;
                }
                i = nl + 1;
            }
        } catch (RuntimeException badReplacementRef) {
            return new ReplaceResult(text, 0); // invalid $-group reference → leave the text untouched
        }
        return found < leftOut.size() ? new ReplaceResult(text, MOVED) : new ReplaceResult(out.toString(), count);
    }

    /** The count of a {@link #replaceAllBut} that replaced nothing because a match to leave alone is gone. */
    public static final int MOVED = -1;

    /**
     * Appends {@code content} to {@code out} with its matches replaced, {@code kept} excepted; returns how many were,
     * or -1 when one of {@code kept} is not a match of this line.
     */
    private static int replaceOthers(
            StringBuilder out,
            String content,
            List<int[]> matches,
            List<LineMatch> kept,
            @Nullable Pattern regex,
            String replacement) {
        Set<Integer> columns = new HashSet<>();
        for (LineMatch m : kept) {
            if (!m.lineText().equals(content)) {
                return -1;
            }
            columns.add(m.col() - 1);
        }
        int replaced = 0;
        int last = 0;
        for (int[] m : matches) {
            if (columns.remove(m[0])) {
                continue;
            }
            out.append(content, last, m[0]).append(expanded(content, m, regex, replacement));
            last = m[1];
            replaced++;
        }
        out.append(content, last, content.length());
        return columns.isEmpty() ? replaced : -1;
    }

    /** What {@code match} of {@code content} becomes: {@code replacement}, its {@code $1} filled in for a regex. */
    private static String expanded(String content, int[] match, @Nullable Pattern regex, String replacement) {
        if (regex == null) {
            return replacement;
        }
        Matcher matcher = regex.matcher(SearchMatcher.budgetedSequence(content));
        if (!matcher.find(match[0]) || matcher.start() != match[0]) {
            throw new IllegalStateException("the match is gone");
        }
        StringBuilder one = new StringBuilder();
        matcher.appendReplacement(one, replacement);
        return one.substring(match[0]); // appendReplacement put the text before the match first
    }

    /**
     * What Replace All would put in place of each match, by the match, for showing beside it. Empty when the
     * replacement cannot be applied; a match that is no longer found in its own line is left out.
     */
    public static Map<LineMatch, String> replacements(List<LineMatch> matches, SearchQuery q, String replacement) {
        Map<LineMatch, String> out = new HashMap<>();
        Pattern regex = q.regex() ? unicodeRegex(q) : null;
        if (q.regex() && (regex == null || replacementError(q, replacement) != null)) {
            return out;
        }
        String with = regex != null ? SearchMatcher.regexReplacement(replacement) : replacement;
        for (LineMatch m : matches) {
            try {
                int start = m.col() - 1;
                out.put(m, expanded(m.lineText(), new int[] {start, start + m.length()}, regex, with));
            } catch (RuntimeException gone) {
                // not shown; Replace All reads the file again
            }
        }
        return out;
    }

    /**
     * Why {@code replacement} cannot be applied to matches of {@code q}, or {@code null} when it can. Only a
     * regex replacement can be wrong: a reference to a group the pattern does not have ({@code $9}), a
     * {@code $} that starts no reference ({@code $cost}), a trailing {@code \} or {@code $}.
     *
     * <p>{@link #replaceAll} answers such a replacement with "nothing replaced", which Replace in Files
     * reported as "Replaced 0 occurrences in 0 files" under a panel full of matches. Checked up front, the
     * user is told instead. The check needs no real match: the pattern is given an empty alternative, which
     * keeps its groups and matches the empty string, and the replacement is expanded against that.
     */
    public static @Nullable String replacementError(SearchQuery q, String replacement) {
        if (q == null || !q.regex() || q.text() == null || q.text().isEmpty() || replacement == null) {
            return null;
        }
        Pattern base = SearchMatcher.compileRegex(q.text(), q.caseSensitive(), q.wholeWord());
        if (base == null) {
            return null; // a bad pattern is reported as such, not as a bad replacement
        }
        Matcher probe;
        try {
            // The line break ends a trailing `#` comment when the pattern was compiled with (?x).
            probe = Pattern.compile("(?:" + base.pattern() + "\n)|", base.flags())
                    .matcher("");
        } catch (PatternSyntaxException e) {
            return null;
        }
        if (!probe.find()) {
            return null;
        }
        try {
            probe.appendReplacement(new StringBuilder(), replacement);
            return null;
        } catch (RuntimeException bad) {
            String message = bad.getMessage();
            return message == null || message.isBlank() ? bad.getClass().getSimpleName() : message;
        }
    }

    /**
     * {@link SearchMatcher}'s own pattern — same whole-word wrapping, same flags — plus
     * {@link Pattern#UNICODE_CHARACTER_CLASS}, or {@code null} for a bad pattern. Derived from the compiled
     * pattern rather than rebuilt, so whatever flags the shared compile uses carry over.
     */
    private static @Nullable Pattern unicodeRegex(SearchQuery q) {
        Pattern base = SearchMatcher.compileRegex(q.text(), q.caseSensitive(), q.wholeWord());
        if (base == null) {
            return null;
        }
        try {
            return Pattern.compile(base.pattern(), base.flags() | Pattern.UNICODE_CHARACTER_CLASS);
        } catch (PatternSyntaxException e) {
            return base;
        }
    }

    /** One line's matches: through {@code unicode} when given, else exactly as the find bar matches. */
    private static List<int[]> lineMatches(String line, SearchQuery q, @Nullable Pattern unicode, int limit) {
        if (unicode == null) {
            return SearchMatcher.matches(line, q.text(), q.caseSensitive(), q.regex(), q.wholeWord(), limit);
        }
        List<int[]> out = new ArrayList<>();
        if (limit <= 0) {
            return out;
        }
        // The same wall-clock guard the shared matcher applies: a valid but pathological pattern must
        // return what it found rather than pin the search thread.
        Matcher matcher = unicode.matcher(SearchMatcher.budgetedSequence(line));
        int from = 0;
        try {
            while (from <= line.length() && matcher.find(from)) {
                int start = matcher.start();
                int end = matcher.end();
                out.add(new int[] {start, end});
                if (out.size() >= limit) {
                    return out;
                }
                from = end > start ? end : end + 1; // advance past a zero-width match
            }
        } catch (SearchMatcher.MatchBudgetExceededException aborted) {
            return out;
        }
        return out;
    }
}
