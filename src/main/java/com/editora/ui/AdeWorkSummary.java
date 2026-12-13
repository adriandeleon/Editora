package com.editora.ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.editora.agent.AcpJson;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The words of a turn's work line in the ADE transcript (P2 of docs/ade-redesign-proposals-2026-12-12.md; see
 * docs/ade-transcript.md, "Turns"): the summary of a finished turn ("Worked 41 s · read 3 files · ran {@code mvn test}
 * · edited 1 file"), counted by tool kind, and the live ticker's step ("Editing README.md"). Pure: the counts come
 * from the calls as the transcript keeps them.
 */
final class AdeWorkSummary {

    private AdeWorkSummary() {}

    /** A command longer than this is cut, with "…", where the summary names it. */
    static final int COMMAND_CHARS = 40;

    /**
     * One piece of the line: plain words, or a command shown as code; {@code glued} to the piece before it (the words
     * around a command), else parted from it by " · ".
     */
    record Part(String text, boolean code, boolean glued) {
        static Part plain(String text) {
            return new Part(text, false, false);
        }
    }

    /** What a turn's work did, counted: the calls by kind, its subagents, its other steps, and its failed calls. */
    static final class Counts {
        final Set<String> read = new HashSet<>();
        int reads;
        final Set<String> edited = new HashSet<>();
        int edits;
        final Set<String> deleted = new HashSet<>();
        int deletes;
        final Set<String> moved = new HashSet<>();
        int moves;
        int searches;
        int fetches;
        final Set<String> commands = new HashSet<>();
        int runs;

        @Nullable
        String command;

        int subagents;
        int other;
        int failed;

        /** Counts one tool call as it is now. */
        void call(AcpJson.@Nullable ToolCall call) {
            if (call == null) {
                other++;
                return;
            }
            if ("failed".equals(call.status())) {
                failed++;
            }
            String kind = call.kind() == null ? "" : call.kind().toLowerCase(Locale.ROOT);
            String file = file(call);
            switch (kind) {
                case "read" -> {
                    reads++;
                    if (file != null) {
                        read.add(file);
                    }
                }
                case "edit" -> {
                    edits++;
                    if (file != null) {
                        edited.add(file);
                    }
                }
                case "delete" -> {
                    deletes++;
                    if (file != null) {
                        deleted.add(file);
                    }
                }
                case "move" -> {
                    moves++;
                    if (file != null) {
                        moved.add(file);
                    }
                }
                case "search" -> searches++;
                case "fetch" -> fetches++;
                case "execute" -> {
                    runs++;
                    String c = commandOf(call);
                    commands.add(c);
                    if (command == null) {
                        command = c;
                    }
                }
                default -> {
                    if (!call.diffs().isEmpty()) { // a call that changed a file, whatever its kind says
                        edits++;
                        if (file != null) {
                            edited.add(file);
                        }
                    } else {
                        other++;
                    }
                }
            }
        }

        /** Counts a subagent the turn ran. */
        void subagent() {
            subagents++;
        }

        /** Counts a step that names no call (an agent's tool line). */
        void line() {
            other++;
        }

        /** How many steps: every call, subagent and line. */
        int steps() {
            return reads + edits + deletes + moves + searches + fetches + runs + subagents + other;
        }
    }

    /**
     * The line of a finished turn: "Worked 41 s" ({@code millis} below 0: "Worked"), then what it did, by kind, and how
     * many of its calls failed.
     */
    static List<Part> summary(Counts c, long millis) {
        List<Part> parts = new ArrayList<>();
        parts.add(Part.plain(millis < 0 ? tr("ade.work.workedUnknown") : tr("ade.work.worked", elapsed(millis))));
        if (c.reads > 0) {
            parts.add(Part.plain(tr("ade.work.read", files(c.read, c.reads))));
        }
        if (c.searches > 0) {
            parts.add(Part.plain(tr("ade.work.searched", c.searches)));
        }
        if (c.fetches > 0) {
            parts.add(Part.plain(tr("ade.work.fetched", c.fetches)));
        }
        if (c.runs > 0) {
            String one = c.command;
            if (c.commands.size() == 1 && one != null && !one.isBlank()) {
                // "ran {0}", with the command as code wherever the language puts it
                String words = tr("ade.work.ranOne", "\u0000");
                int at = words.indexOf('\u0000');
                String before = at < 0 ? words + " " : words.substring(0, at);
                String after = at < 0 ? "" : words.substring(at + 1);
                parts.add(new Part(before, false, false));
                parts.add(new Part(one, true, true));
                if (!after.isEmpty()) {
                    parts.add(new Part(after, false, true));
                }
            } else {
                parts.add(Part.plain(tr("ade.work.ran", c.runs)));
            }
        }
        if (c.edits > 0) {
            parts.add(Part.plain(tr("ade.work.edited", files(c.edited, c.edits))));
        }
        if (c.deletes > 0) {
            parts.add(Part.plain(tr("ade.work.deleted", files(c.deleted, c.deletes))));
        }
        if (c.moves > 0) {
            parts.add(Part.plain(tr("ade.work.moved", files(c.moved, c.moves))));
        }
        if (c.subagents > 0) {
            parts.add(Part.plain(tr("ade.work.subagents", c.subagents)));
        }
        if (c.other > 0) {
            parts.add(Part.plain(tr(c.steps() == c.other ? "ade.work.steps" : "ade.work.other", c.other)));
        }
        if (c.failed > 0) {
            parts.add(Part.plain(tr("ade.work.failed", c.failed)));
        }
        return parts;
    }

    /** The parts as one line of text, " · " between them (a command follows its "ran" with a space). */
    static String text(List<Part> parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            if (i > 0 && !p.glued()) {
                sb.append(" · ");
            }
            sb.append(p.text());
        }
        return sb.toString().strip();
    }

    /** The files a kind touched: how many it named, else how many calls it made. */
    private static int files(Set<String> named, int calls) {
        return named.isEmpty() ? calls : named.size();
    }

    /** The first file {@code call} names, or null. */
    static @Nullable String file(AcpJson.ToolCall call) {
        if (!call.locations().isEmpty()) {
            return call.locations().getFirst().path();
        }
        if (!call.diffs().isEmpty()) {
            return call.diffs().getFirst().path();
        }
        return null;
    }

    /** A command as the line names it: its first line, cut to {@link #COMMAND_CHARS}. */
    static String commandOf(AcpJson.ToolCall call) {
        String c = call.command();
        if (c == null || c.isBlank()) {
            c = call.title() == null ? "" : call.title();
        }
        c = c.strip();
        int nl = c.indexOf('\n');
        if (nl >= 0) {
            c = c.substring(0, nl).strip() + " …";
        }
        return c.length() > COMMAND_CHARS ? c.substring(0, COMMAND_CHARS - 1).strip() + "…" : c;
    }

    /**
     * The ticker's words for a call still running: "Editing README.md", "Running {@code mvn test}", "Searching"; its
     * title for a kind with no verb.
     */
    static String step(AcpJson.@Nullable ToolCall call) {
        if (call == null) {
            return tr("ade.ticker.working");
        }
        String kind = call.kind() == null ? "" : call.kind().toLowerCase(Locale.ROOT);
        String file = file(call);
        String name = file == null ? null : fileName(file);
        String title = call.title() == null || call.title().isBlank() ? tr("ade.ticker.working") : call.title();
        return switch (kind) {
            case "read" -> name == null ? title : tr("ade.ticker.reading", name);
            case "edit" -> name == null ? title : tr("ade.ticker.editing", name);
            case "delete" -> name == null ? title : tr("ade.ticker.deleting", name);
            case "move" -> name == null ? title : tr("ade.ticker.moving", name);
            case "search" -> tr("ade.ticker.searching");
            case "fetch" -> tr("ade.ticker.fetching");
            case "execute" -> tr("ade.ticker.running", commandOf(call));
            case "think" -> tr("ade.ticker.thinking");
            default -> title;
        };
    }

    private static String fileName(String path) {
        String p = path.replace('\\', '/');
        int slash = p.lastIndexOf('/');
        return slash >= 0 && slash < p.length() - 1 ? p.substring(slash + 1) : p;
    }

    /** "0:07", "12:05", "1:02:03": how long a turn has run, for the ticker. Pure. */
    static String clock(long millis) {
        long s = Math.max(0, millis) / 1000;
        long h = s / 3600;
        long m = (s / 60) % 60;
        long sec = s % 60;
        return h > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    /** "41 s", "1 min 12 s": how long a turn worked. Pure. */
    static String elapsed(long millis) {
        return AdeTranscript.elapsed(millis);
    }
}
