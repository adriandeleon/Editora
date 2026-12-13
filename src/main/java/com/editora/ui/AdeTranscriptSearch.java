package com.editora.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.editora.perf.BlockingSites;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import org.jspecify.annotations.Nullable;

/**
 * The search of every session's transcript log behind the ADE's jump palette (P10 of
 * docs/ade-redesign-proposals-2026-12-12.md): a bounded scan, off the FX thread, that hands each session's places to
 * its caller as soon as that session's log is read, newest session first, and stops when its thread is interrupted (a
 * newer query).
 *
 * <p>No index is kept. A line is matched as written first — the query JSON-escaped, compared without case and without
 * a copy of the line — and only a line that holds it is parsed, so a log of tool output costs a read and a compare per
 * line. The scan stops at {@link #PER_SESSION} places in a session and {@link #MAX_PLACES} in all. What is searched is
 * what the transcript's find bar reads: prompts, replies, thoughts, tool calls' titles, lines and failures; never a
 * tool's output. docs/ade-sessions.md ("Jump") has the numbers for 300 sessions and 50 MB of logs.
 */
final class AdeTranscriptSearch {

    private AdeTranscriptSearch() {}

    /** The name the scan is heard by, off the FX thread (PERF-01, Pauta 6.2.0). */
    static final String SITE = "AdeTranscriptSearch.scan";

    /** Most places listed from one session. */
    static final int PER_SESSION = 3;

    /** Most places listed in all. */
    static final int MAX_PLACES = 60;

    /** Characters of a snippet shown before the words found, and after them. */
    static final int BEFORE = 18;

    static final int AFTER = 90;

    /** Characters either side of the words found that the find bar looks for, on their line (see {@link #phrase}). */
    static final int PHRASE_SIDE = 24;

    /** One session's log to search. */
    record Target(SessionRecord record, String title, Path file) {}

    /**
     * One place found: in {@code target}'s log, an entry of {@code kind} whose text holds the words. {@code snippet} is
     * the one line shown, the words at {@code [markFrom, markTo)}; {@code phrase} is the piece of the entry's line around
     * them that the transcript's find bar is given, so it lands on this entry rather than the first that holds the words.
     */
    record Place(Target target, String kind, String snippet, int markFrom, int markTo, String phrase) {}

    /**
     * Searches {@code targets}' logs, in order, for {@code query} (case ignored), handing {@code emit} each session's
     * places once its log is read. Returns early, emitting nothing more, when the thread is interrupted. Off the FX
     * thread.
     */
    static void search(List<Target> targets, String query, Consumer<List<Place>> emit) {
        BlockingSites.enter(SITE);
        String needle = query.strip();
        if (needle.length() < PaletteJump.MIN_TEXT) {
            return;
        }
        String raw = jsonEscaped(needle);
        int total = 0;
        for (Target t : targets) {
            if (total >= MAX_PLACES || Thread.currentThread().isInterrupted()) {
                return;
            }
            List<Place> found = new ArrayList<>();
            try {
                scan(t, needle, raw, Math.min(PER_SESSION, MAX_PLACES - total), found);
            } catch (NoSuchFileException e) {
                continue; // a session that never wrote a log
            } catch (IOException e) {
                if (Thread.currentThread().isInterrupted()) {
                    return; // a read cut short by the interrupt (ClosedByInterruptException)
                }
                continue; // an unreadable log: the others are still searched
            }
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            if (!found.isEmpty()) {
                total += found.size();
                emit.accept(found);
            }
        }
    }

    /** Reads {@code t}'s log line by line into {@code found}, at most {@code room} places. */
    private static void scan(Target t, String needle, String raw, int room, List<Place> found) throws IOException {
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(Files.newInputStream(t.file()), StandardCharsets.UTF_8), 1 << 16)) {
            for (String line; (line = r.readLine()) != null; ) {
                if (Thread.currentThread().isInterrupted()) {
                    return;
                }
                if (PaletteJump.indexOfIgnoreCase(line, raw) < 0) {
                    continue; // the words are not on the line as written: no parse
                }
                Object shown = TranscriptLog.parse(line);
                Searched s = shown == null ? null : searched(shown);
                if (s == null) {
                    continue;
                }
                int at = PaletteJump.indexOfIgnoreCase(s.text(), needle);
                if (at < 0) {
                    continue; // the words were in another field of the line (a path, the kind)
                }
                found.add(place(t, s, at, needle.length()));
                if (found.size() >= room) {
                    return;
                }
            }
        }
    }

    /** An entry's kind and the text the find bar reads in it. */
    private record Searched(String kind, String text) {}

    /** What the transcript's find bar reads in {@code shown}, or null for an entry it reads nothing of. */
    private static @Nullable Searched searched(Object shown) {
        return switch (shown) {
            case TranscriptEvent.UserPrompt p -> new Searched("prompt", p.text());
            case TranscriptEvent.AgentText t -> new Searched("reply", t.text());
            case TranscriptEvent.Thought t -> new Searched("thought", t.text());
            case TranscriptEvent.ToolCall c -> {
                String title = c.call().title();
                yield title == null ? null : new Searched("tool", title);
            }
            case TranscriptEvent.ToolLine l -> new Searched("tool", l.command());
            case TranscriptEvent.Line l -> new Searched("line", l.text());
            case TranscriptEvent.Failure f -> new Searched("line", f.message());
            default -> null;
        };
    }

    private static Place place(Target t, Searched s, int at, int length) {
        String text = s.text();
        int from = Math.max(0, at - BEFORE);
        int to = Math.min(text.length(), at + length + AFTER);
        String before =
                (from > 0 ? "…" : "") + oneLine(text.substring(from, at)).stripLeading();
        String words = oneLine(text.substring(at, at + length));
        String after = oneLine(text.substring(at + length, to)).stripTrailing() + (to < text.length() ? "…" : "");
        String snippet = before + words + after;
        return new Place(
                t, s.kind(), snippet, before.length(), before.length() + words.length(), phrase(text, at, length));
    }

    /** {@code text} with every run of white space one space. Pure. */
    static String oneLine(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c)) {
                if (!space) {
                    sb.append(' ');
                }
                space = true;
            } else {
                sb.append(c);
                space = false;
            }
        }
        return sb.toString();
    }

    /**
     * The piece of {@code text} the find bar is given to land on this entry: the words found and up to
     * {@link #PHRASE_SIDE} characters either side, on their own line, without white space at its ends. Pure.
     */
    static String phrase(String text, int at, int length) {
        int lineStart = text.lastIndexOf('\n', at) + 1;
        int lineEnd = text.indexOf('\n', at + length);
        if (lineEnd < 0) {
            lineEnd = text.length();
        }
        int from = Math.max(lineStart, at - PHRASE_SIDE);
        int to = Math.min(lineEnd, at + length + PHRASE_SIDE);
        return text.substring(from, to).strip();
    }

    /** {@code text} as a JSON string holds it, without its quotes: what a log line has where an entry holds it. Pure. */
    static String jsonEscaped(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04X", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
