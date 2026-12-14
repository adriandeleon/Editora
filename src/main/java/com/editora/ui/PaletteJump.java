package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.command.Command;
import com.editora.perf.OffFx;
import com.editora.search.FuzzyMatch;
import org.jspecify.annotations.Nullable;

/**
 * What a {@link CommandPalette} lists besides its commands when it opens to jump: the ADE window's Ctrl+K (P10 of
 * docs/ade-redesign-proposals-2026-12-12.md). Sessions, projects and commands are ranked together as the user types;
 * the words of every session's transcript are searched off the FX thread once the query has {@link #MIN_TEXT} characters,
 * and their places stream in under them. The ADE also lists the shown session's files and the lines of its code that hold
 * the words (T5 of docs/ade-ide-tools.md), searched off the FX thread in the same way, each in its own section. A
 * leading sigil narrows the list to one kind, or {@code /} to the shown session's files and code ({@link #scopeOf}), as
 * Search Everywhere's do.
 *
 * <p>A window that never calls {@link CommandPalette#setJumpSource} lists commands only, as before.
 */
public final class PaletteJump {

    private PaletteJump() {}

    private static final Logger LOG = Logger.getLogger(PaletteJump.class.getName());

    /** What a row is. */
    public enum Kind {
        /** A session: choosing it shows it. */
        SESSION,
        /** A project or folder: choosing it starts a new session in it. */
        PROJECT,
        /** One of the window's commands. */
        COMMAND,
        /** A file in the shown session's folder: choosing it shows it in the Files pane's viewer. */
        FILE,
        /** A line of code in the shown session's folder holding the words: choosing it shows the file at the line. */
        CODE,
        /** A place in a session's transcript: choosing it shows the session there. */
        TEXT
    }

    /**
     * A row the palette lists beside the commands. It is a {@link Command} so the palette's one list holds both; its
     * {@link #run} opens what it names, on the FX thread.
     *
     * @param id unique among the rows ({@code jump.session.<id>}, …), never a registered command's id
     * @param title what the row reads: a session's title, a project's name
     * @param detail the muted text after the title: a session's project and branch, a project's folder, a place's
     *     snippet
     * @param archived whether it is an archived session (the row says so)
     * @param markFrom where in {@code detail} the words found start, or -1 (a place's snippet)
     * @param markTo where they end
     * @param match what a query is matched against besides the title (a session's project and branch)
     * @param mention what Alt+Enter does with it: adds it to the composer as an {@code @} mention (a file, a line of
     *     code); null for a row that cannot be mentioned
     */
    public record Row(
            Kind kind,
            String id,
            String title,
            String detail,
            boolean archived,
            int markFrom,
            int markTo,
            String match,
            Runnable open,
            @Nullable Runnable mention)
            implements Command {

        /** A row Alt+Enter does nothing to. */
        public Row(
                Kind kind,
                String id,
                String title,
                String detail,
                boolean archived,
                int markFrom,
                int markTo,
                String match,
                Runnable open) {
            this(kind, id, title, detail, archived, markFrom, markTo, match, open, null);
        }

        /** A session, project or command row: no snippet to mark. */
        public static Row of(Kind kind, String id, String title, String detail, boolean archived, Runnable open) {
            return new Row(kind, id, title, detail, archived, -1, -1, detail, open);
        }

        @Override
        public void run() {
            open.run();
        }

        @Override
        public String description() {
            return detail;
        }

        @Override
        public String keywords() {
            return "";
        }
    }

    /** Where the rows come from. Asked on the FX thread, each time the palette opens to jump and as the query changes. */
    public interface Source {
        /** The sessions to list: the active ones first, most recent first, then the archived ones. Cheap: no disk. */
        List<Row> sessions();

        /** The projects and folders a new session can start in. Cheap: no disk. */
        List<Row> projects();

        /**
         * A search of every session's transcript for {@code query} (at least {@link #MIN_TEXT} characters), its
         * sessions and files taken now; run off the FX thread. Null when there is nothing to search.
         */
        @Nullable
        TextSearch text(String query);

        /**
         * A search of the file names in the shown session's folder for {@code query} (not empty), run off the FX
         * thread. Null when there is no folder to search (and for a source that lists no files).
         */
        default @Nullable TextSearch files(String query) {
            return null;
        }

        /**
         * A search of the text of the files in the shown session's folder for {@code query} (at least {@link #MIN_TEXT}
         * characters), run off the FX thread. Null when there is no folder to search.
         */
        default @Nullable TextSearch code(String query) {
            return null;
        }
    }

    /** A search of the transcripts, safe to run on another thread. */
    @FunctionalInterface
    public interface TextSearch {
        /**
         * Searches, handing each batch of places found to {@code emit} as it goes. Stops early, emitting nothing more,
         * when its thread is interrupted (a newer query). Never on the FX thread.
         */
        void run(Consumer<List<Row>> emit);
    }

    /** Characters a query needs before the transcripts are searched: fewer would match nearly every line. */
    public static final int MIN_TEXT = 3;

    /**
     * A query's scope: the kinds it is narrowed to (empty: all) and the query without its sigil. Every sigil narrows to
     * one kind but {@code /}, which keeps the shown session's folder: its files and its code (T5).
     */
    public record Scope(Set<Kind> kinds, String query) {
        public Scope {
            kinds = Set.copyOf(kinds);
        }

        /** The scope narrowed to {@code only} ({@code null}: all). */
        public Scope(@Nullable Kind only, String query) {
            this(only == null ? Set.of() : Set.of(only), query);
        }

        /** The one kind this scope is narrowed to, or {@code null}: all of them, or the folder's two. */
        public @Nullable Kind only() {
            return kinds.size() == 1 ? kinds.iterator().next() : null;
        }

        /** Whether rows of {@code kind} are listed. */
        public boolean lists(Kind kind) {
            return kinds.isEmpty() || kinds.contains(kind);
        }

        /** Whether the transcripts are searched for this query. */
        public boolean searchesText() {
            return lists(Kind.TEXT) && query.length() >= MIN_TEXT;
        }

        /** Whether the file names of the shown session's folder are searched for this query: any query typed. */
        public boolean searchesFiles() {
            return lists(Kind.FILE) && !query.isEmpty();
        }

        /** Whether the text of the shown session's files is searched for this query: as the transcripts are. */
        public boolean searchesCode() {
            return lists(Kind.CODE) && query.length() >= MIN_TEXT;
        }
    }

    /** What {@code /} narrows the list to: the shown session's folder, its file names and its code. */
    static final Set<Kind> FOLDER = Set.of(Kind.FILE, Kind.CODE);

    /**
     * Reads a leading sigil off {@code raw}: {@code >} commands (as in Search Everywhere and VS Code), {@code #}
     * sessions, {@code @} projects, {@code "} transcript text (a closing quote is dropped too), {@code /} the shown
     * session's files and code. No sigil: everything. Pure.
     */
    public static Scope scopeOf(String raw) {
        String q = raw == null ? "" : raw.strip();
        if (q.isEmpty()) {
            return new Scope(Set.of(), "");
        }
        Set<Kind> kinds = switch (q.charAt(0)) {
            case '>' -> Set.of(Kind.COMMAND);
            case '#' -> Set.of(Kind.SESSION);
            case '@' -> Set.of(Kind.PROJECT);
            case '"' -> Set.of(Kind.TEXT);
            case '/' -> FOLDER;
            default -> Set.of();
        };
        if (kinds.isEmpty()) {
            return new Scope(kinds, q);
        }
        String rest = q.substring(1).strip();
        if (kinds.contains(Kind.TEXT) && rest.endsWith("\"")) {
            rest = rest.substring(0, rest.length() - 1).strip();
        }
        return new Scope(kinds, rest);
    }

    /** What a session or project whose title holds the query gains: it leads like a command whose title is the query. */
    static final int PHRASE_BONUS = 2 * CommandPalette.KEYWORD_PENALTY;

    /** What an archived session loses against an active one that matched as well. */
    static final int ARCHIVED_PENALTY = 1_000;

    /**
     * The rows for {@code scope}, best first: with no query the sessions (as given: active, then archived), the projects
     * and the commands (registry order); with one, every match ranked together by score. A session or project whose
     * title holds the query leads, as a command whose title is the query does; a match through its detail (a session's
     * project or branch) ranks below every title match; at an equal score a session comes before a project, and a
     * project before a command. Pure; run off the FX thread.
     */
    static List<Command> rank(List<Row> sessions, List<Row> projects, List<Command> commands, Scope scope) {
        String q = scope.query();
        List<Command> out = new ArrayList<>();
        if (q.isEmpty()) {
            if (scope.lists(Kind.SESSION)) {
                out.addAll(sessions);
            }
            if (scope.lists(Kind.PROJECT)) {
                out.addAll(projects);
            }
            if (scope.lists(Kind.COMMAND)) {
                out.addAll(commands);
            }
            return out;
        }
        record Scored(Command row, int score, int kind, int order) {}
        List<Scored> scored = new ArrayList<>();
        if (scope.lists(Kind.SESSION)) {
            for (int i = 0; i < sessions.size(); i++) {
                Row r = sessions.get(i);
                int s = rowScore(r, q);
                if (s != FuzzyMatch.NO_SCORE) {
                    scored.add(new Scored(r, r.archived() ? s - ARCHIVED_PENALTY : s, 0, i));
                }
            }
        }
        if (scope.lists(Kind.PROJECT)) {
            for (int i = 0; i < projects.size(); i++) {
                Row r = projects.get(i);
                int s = rowScore(r, q);
                if (s != FuzzyMatch.NO_SCORE) {
                    scored.add(new Scored(r, s, 1, i));
                }
            }
        }
        if (scope.lists(Kind.COMMAND)) {
            for (int i = 0; i < commands.size(); i++) {
                Command c = commands.get(i);
                int s = CommandPalette.scoreOf(c, q);
                if (s != FuzzyMatch.NO_SCORE) {
                    scored.add(new Scored(c, s, 2, i));
                }
            }
        }
        scored.sort(Comparator.comparingInt(Scored::score)
                .reversed()
                .thenComparingInt(Scored::kind)
                .thenComparingInt(s -> s.kind() == 2 ? s.row().title().length() : 0)
                .thenComparingInt(Scored::order));
        for (Scored s : scored) {
            out.add(s.row());
        }
        return out;
    }

    /**
     * The score of a session or project row for query {@code q}: its title's fuzzy score, raised by
     * {@link #PHRASE_BONUS} when the title holds the query whole; else its {@link Row#match} text's, below every title
     * match. {@link FuzzyMatch#NO_SCORE} when neither matches. Pure.
     */
    static int rowScore(Row row, String q) {
        int score = FuzzyMatch.scoreOf(row.title(), q);
        if (score != FuzzyMatch.NO_SCORE) {
            return indexOfIgnoreCase(row.title(), q) >= 0 ? score + PHRASE_BONUS : score;
        }
        if (row.match().isEmpty()) {
            return FuzzyMatch.NO_SCORE;
        }
        score = FuzzyMatch.scoreOf(row.match(), q);
        return score == FuzzyMatch.NO_SCORE ? score : score - CommandPalette.KEYWORD_PENALTY;
    }

    /**
     * Where {@code needle} first occurs in {@code hay}, ignoring case char by char (no copy of either), or -1. Pure.
     */
    public static int indexOfIgnoreCase(String hay, String needle) {
        int n = needle.length();
        if (n == 0) {
            return 0;
        }
        char first = Character.toLowerCase(needle.charAt(0));
        int last = hay.length() - n;
        outer:
        for (int i = 0; i <= last; i++) {
            if (Character.toLowerCase(hay.charAt(i)) != first) {
                continue;
            }
            for (int j = 1; j < n; j++) {
                if (Character.toLowerCase(hay.charAt(i + j)) != Character.toLowerCase(needle.charAt(j))) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    /** {@code text} lowered for a match by {@link #indexOfIgnoreCase} (tests, and the snippet mark). */
    static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }

    /** The name of the threads the transcripts are searched on. */
    static final String TEXT_THREAD = "jump-text";

    /** The name of the threads the shown session's file names are searched on. */
    static final String FILES_THREAD = "jump-files";

    /** The name of the threads the shown session's code is searched on. */
    static final String CODE_THREAD = "jump-code";

    /**
     * Runs one {@link TextSearch} at a time off the FX thread and hands its batches back on it: a newer search, or
     * {@link #cancel}, interrupts the one running, and none of its batches arrives after that. FX thread.
     */
    static final class Streamer {
        private final String thread;
        private long generation;
        private @Nullable FutureTask<Void> running;

        /** A streamer of the transcripts' places. */
        Streamer() {
            this(TEXT_THREAD);
        }

        /** A streamer whose searches run on threads named {@code thread}. */
        Streamer(String thread) {
            this.thread = thread;
        }

        /** Starts {@code search}; {@code onBatch} gets each batch on the FX thread, {@code onDone} once at its end. */
        void start(TextSearch search, Consumer<List<Row>> onBatch, Runnable onDone) {
            cancel();
            long mine = generation;
            FutureTask<Void> task = new FutureTask<>(
                    () -> {
                        try {
                            search.run(batch -> {
                                if (!batch.isEmpty() && !Thread.currentThread().isInterrupted()) {
                                    List<Row> copy = List.copyOf(batch);
                                    OffFx.onFx(() -> {
                                        if (mine == generation) {
                                            onBatch.accept(copy);
                                        }
                                    });
                                }
                            });
                        } catch (RuntimeException e) {
                            // A log that cannot be searched must not end the palette's work silently.
                            LOG.log(Level.WARNING, "The jump's search failed (" + thread + ")", e);
                        } finally {
                            OffFx.onFx(() -> {
                                if (mine == generation) {
                                    running = null;
                                    onDone.run();
                                }
                            });
                        }
                    },
                    null);
            running = task;
            OffFx.start(thread, task);
        }

        /** Stops the search running, if any: it is interrupted and nothing more of it arrives. */
        void cancel() {
            generation++;
            FutureTask<Void> was = running;
            if (was != null) {
                was.cancel(true);
                running = null;
            }
        }

        /** Whether a search is still running. */
        boolean pending() {
            return running != null;
        }
    }
}
