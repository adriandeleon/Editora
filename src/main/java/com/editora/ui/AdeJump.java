package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import com.editora.perf.BlockingSites;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE window's jump palette lists besides its commands (Ctrl+K; P10 of
 * docs/ade-redesign-proposals-2026-12-12.md, idea 6 of docs/ade-ux-comparison-round2-2026-12-12.md): every session
 * the window lists, the active ones first and the archived ones marked; the projects and folders a new session can start
 * in; and the places in the sessions' transcript logs that hold the words typed ({@link AdeTranscriptSearch}, off the
 * FX thread). Choosing a session shows it, a project starts the New session flow in it, and a place shows its session
 * with the transcript's find bar on the words there.
 *
 * <p>It also lists the shown session's folder (its worktree, else its project; T5 of docs/ade-ide-tools.md, D7): its
 * <b>files</b> whose names match ({@link AdeJumpFolder#files}, the Files pane filter's walk) and, from
 * {@link PaletteJump#MIN_TEXT} characters on, the lines <b>in the code</b> that hold the words, found by a
 * {@link SearchService} of its own with Find in Files' backend (ripgrep when Settings → Search says to use it and it launches,
 * else the Java walker). Each runs off the FX thread once a query is typed and stops at the next character.
 * Choosing one shows the file in the Files pane's viewer, at the line with the words marked; Alt+Enter adds it to the
 * composer as an {@code @} mention. FX thread, but for the searches it hands out.
 */
final class AdeJump implements PaletteJump.Source {

    /** What the jump needs from the window's sessions. FX thread. */
    interface Host {
        /** Every session the window lists, archived ones included. */
        List<SessionRecord> records();

        /** The open objectives, listed before the sessions (O7); none where objectives are off. */
        default List<PaletteJump.Row> objectives() {
            return List.of();
        }

        /** The title a session is listed under. */
        String titleOf(SessionRecord record);

        /** The name of the project or folder heading {@code record} is listed under, or null. */
        @Nullable
        String placeOf(SessionRecord record);

        /** The projects and folders of the sidebar, in its order. */
        List<AdeSessionList.Group> headings();

        /** Session {@code id}'s transcript log, or null while the catalog is not read. */
        @Nullable
        Path logOf(String id);

        /** Shows {@code record} and selects its row. */
        void show(SessionRecord record);

        /** Shows {@code record} with the transcript's find bar on {@code phrase}: the place found. */
        void showAt(SessionRecord record, String phrase);

        /** Starts the New session flow in {@code group}'s project or folder. */
        void newSessionIn(AdeSessionList.Group group);

        /** The shown session's folder: its worktree, else its project; null when none shows or it is not local. */
        @Nullable
        Path folder();

        /**
         * Shows {@code file} in the Files pane's viewer at {@code line} (1-based; 0: its top), with {@code length}
         * characters from {@code column} (1-based) marked.
         */
        void openFile(Path file, int line, int column, int length);

        /** Adds {@code mention} to the shown session's composer, as the {@code @} list does. */
        void mention(AgentMention mention);

        /**
         * The ripgrep command Find in Files uses ({@code Ripgrep.command} of Settings → Search's "ripgrep command") while
         * "Use ripgrep when available" is on; empty while it is off, and the code is searched by the Java walker.
         */
        List<String> ripgrep();
    }

    private final Host host;

    /** The search of the folder's code: made the first time words are looked for, ended with the window. */
    private @Nullable SearchService service;

    private SearchService.@Nullable Channel channel;

    /** Guards {@link #lastSent}: which code search the channel runs, so a stale one never cancels a newer. */
    private final Object sending = new Object();

    /** The number of the code search last sent to the service; each search gets the next from {@link #codeSearches}. */
    private long lastSent;

    private long codeSearches;

    /** Whether each ripgrep command asked for launches, found once per command off the FX thread, as the IDE's probe. */
    private final Map<List<String>, Boolean> ripgrepFound = new java.util.concurrent.ConcurrentHashMap<>();

    AdeJump(Host host) {
        this.host = host;
    }

    /** The sessions in the order they are listed: the active ones most recent first, then the archived ones. */
    private List<SessionRecord> ordered() {
        List<SessionRecord> active = new ArrayList<>();
        List<SessionRecord> archived = new ArrayList<>();
        for (SessionRecord r : host.records()) {
            (r.archived() ? archived : active).add(r);
        }
        active.sort(SessionCatalog.RECENT_FIRST);
        archived.sort(SessionCatalog.RECENT_FIRST);
        active.addAll(archived);
        return active;
    }

    @Override
    public List<PaletteJump.Row> sessions() {
        List<PaletteJump.Row> out = new ArrayList<>(host.objectives());
        for (SessionRecord r : ordered()) {
            String detail = detailOf(r);
            out.add(PaletteJump.Row.of(
                    PaletteJump.Kind.SESSION,
                    "jump.session." + r.id(),
                    host.titleOf(r),
                    detail,
                    r.archived(),
                    () -> host.show(r)));
        }
        return out;
    }

    /** A session's project (or folder) and branch, "editora · agent/fix-login": what its row says after the title. */
    private String detailOf(SessionRecord r) {
        String place = host.placeOf(r);
        String branch = r.branch();
        if (place == null || place.isBlank()) {
            return branch == null ? "" : branch;
        }
        return branch == null || branch.isBlank() ? place : place + " · " + branch;
    }

    @Override
    public List<PaletteJump.Row> projects() {
        List<PaletteJump.Row> out = new ArrayList<>();
        for (AdeSessionList.Group g : host.headings()) {
            out.add(PaletteJump.Row.of(
                    PaletteJump.Kind.PROJECT,
                    "jump.project." + g.key(),
                    g.name(),
                    tr("palette.jump.newSessionIn", shortPath(g.folder())),
                    false,
                    () -> host.newSessionIn(g)));
        }
        return out;
    }

    /** {@code folder} with the user's home as "~". Pure but for the home's property. */
    static String shortPath(String folder) {
        String home = System.getProperty("user.home");
        if (home != null && !home.isEmpty() && folder.startsWith(home)) {
            String rest = folder.substring(home.length());
            if (rest.isEmpty() || rest.startsWith("/") || rest.startsWith("\\")) {
                return "~" + rest;
            }
        }
        return folder;
    }

    @Override
    public PaletteJump.@Nullable TextSearch text(String query) {
        List<AdeTranscriptSearch.Target> targets = new ArrayList<>();
        for (SessionRecord r : ordered()) {
            Path file = host.logOf(r.id());
            if (file != null) {
                targets.add(new AdeTranscriptSearch.Target(r, host.titleOf(r), file));
            }
        }
        if (targets.isEmpty()) {
            return null;
        }
        return emit -> AdeTranscriptSearch.search(targets, query, places -> emit.accept(rowsOf(places)));
    }

    @Override
    public PaletteJump.@Nullable TextSearch files(String query) {
        Path folder = host.folder();
        if (folder == null) {
            return null;
        }
        return emit -> emit.accept(fileRows(
                AdeJumpFolder.files(folder, query, () -> Thread.currentThread().isInterrupted())));
    }

    /** The rows of the files found: each shows its file in the Files pane, Alt+Enter mentions it. Any thread. */
    private List<PaletteJump.Row> fileRows(List<AdeJumpFolder.FileHit> hits) {
        List<PaletteJump.Row> out = new ArrayList<>(hits.size());
        for (AdeJumpFolder.FileHit h : hits) {
            AgentMention mention = new AgentMention(AgentMention.Kind.FILE, h.name(), h.folder(), h.file(), 0, null);
            out.add(new PaletteJump.Row(
                    PaletteJump.Kind.FILE,
                    "jump.file." + h.rel(),
                    h.name(),
                    h.folder(),
                    false,
                    -1,
                    -1,
                    h.rel(),
                    () -> host.openFile(h.file(), 0, 0, 0),
                    () -> host.mention(mention)));
        }
        return out;
    }

    @Override
    public PaletteJump.@Nullable TextSearch code(String query) {
        Path folder = host.folder();
        if (folder == null) {
            return null;
        }
        SearchService made = service;
        SearchService.Channel line = channel;
        if (made == null || line == null) {
            made = new SearchService(); // its backend is set per search, from the setting as it is then
            line = made.newChannel();
            service = made;
            channel = line;
        }
        SearchService searching = made;
        SearchService.Channel on = line;
        long mine = ++codeSearches;
        List<String> rg = List.copyOf(host.ripgrep()); // the setting as it is now, read on the FX thread
        return emit -> {
            // The Find in Files backend: ripgrep when it is on and launches, else the walker (gitignore applied).
            boolean useRg =
                    useRipgrep(rg, cmd -> ripgrepFound.computeIfAbsent(cmd, com.editora.search.Ripgrep::detect));
            searching.setBackend(useRg, rg, true, !rg.isEmpty());
            SearchService.Outcome outcome = searchCode(searching, on, mine, folder, query);
            if (!Thread.currentThread().isInterrupted()) {
                emit.accept(codeRows(AdeJumpFolder.lines(folder, outcome)));
            }
        };
    }

    /**
     * Whether the code is searched with ripgrep: the setting is on ({@code command} not empty) and {@code launches}
     * says the command starts. Pure but for {@code launches}.
     */
    static boolean useRipgrep(List<String> command, java.util.function.Predicate<List<String>> launches) {
        return !command.isEmpty() && launches.test(command);
    }

    /**
     * Searches {@code folder}'s files for {@code query} (case ignored, as typed) on {@code on}, waiting for the answer;
     * a newer search on the channel drops this one. Interrupted (the next character, or the card closed), it cancels
     * its search unless a newer one was sent since. Off the FX thread.
     */
    private SearchService.Outcome searchCode(
            SearchService searching, SearchService.Channel on, long mine, Path folder, String query) {
        BlockingSites.enter(AdeJumpFolder.CODE_SITE);
        SearchService.Outcome none = new SearchService.Outcome(List.of(), 0, 0, false);
        CompletableFuture<SearchService.Outcome> answer = new CompletableFuture<>();
        synchronized (sending) {
            if (Thread.currentThread().isInterrupted()) {
                return none;
            }
            searching.search(
                    on,
                    new SearchQuery(query.strip(), false, false, false),
                    folder,
                    Map.of(),
                    List.of(),
                    List.of(),
                    answer::complete,
                    () -> answer.complete(none));
            lastSent = mine;
        }
        try {
            return answer.get();
        } catch (InterruptedException e) {
            synchronized (sending) {
                if (lastSent == mine) {
                    searching.cancel(on); // the channel still runs this one: nobody reads its answer now
                }
            }
            Thread.currentThread().interrupt();
            return none;
        } catch (ExecutionException e) {
            return none;
        }
    }

    /** The rows of the lines found: each shows its file at the line, the words marked; Alt+Enter mentions it. */
    private List<PaletteJump.Row> codeRows(List<AdeJumpFolder.CodeHit> hits) {
        List<PaletteJump.Row> out = new ArrayList<>(hits.size());
        for (AdeJumpFolder.CodeHit h : hits) {
            AgentMention mention =
                    new AgentMention(AgentMention.Kind.FILE, h.title(), h.folder(), h.file(), h.line(), null);
            out.add(new PaletteJump.Row(
                    PaletteJump.Kind.CODE,
                    "jump.code." + h.rel() + ":" + h.line() + ":" + h.column(),
                    h.title(),
                    h.snippet(),
                    false,
                    h.markFrom(),
                    h.markTo(),
                    "",
                    () -> host.openFile(h.file(), h.line(), h.column(), h.length()),
                    () -> host.mention(mention)));
        }
        return out;
    }

    /** Ends the search of the folder's code: the window closed. */
    void dispose() {
        SearchService made = service;
        if (made != null) {
            made.shutdown();
        }
    }

    /** The rows of the places found; each shows its session at the place. Any thread. */
    private List<PaletteJump.Row> rowsOf(List<AdeTranscriptSearch.Place> places) {
        List<PaletteJump.Row> out = new ArrayList<>(places.size());
        int n = 0;
        for (AdeTranscriptSearch.Place p : places) {
            SessionRecord r = p.target().record();
            out.add(new PaletteJump.Row(
                    PaletteJump.Kind.TEXT,
                    "jump.text." + r.id() + "." + p.markFrom() + "." + (n++) + "."
                            + p.phrase().hashCode(),
                    p.target().title(),
                    p.snippet(),
                    r.archived(),
                    p.markFrom(),
                    p.markTo(),
                    "",
                    () -> host.showAt(r, p.phrase())));
        }
        return out;
    }
}
