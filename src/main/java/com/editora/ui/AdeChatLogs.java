package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.stage.Window;

import com.editora.ai.AiProvider;
import com.editora.config.Settings;
import com.editora.harness.SecretRedactor;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The transcript logs of one ADE window's chats (docs/ade-sessions.md, "Transcript log"; ADE review 2026-12-10, U16
 * and U17): every chat made here writes what it shows to {@code sessions/<id>.jsonl} through a {@link
 * AdeTranscriptLog}, secrets hidden ({@link SecretRedactor}); a chat not open here is shown read-only from its log
 * ({@link AdePastChat}); a chat opened again starts with what its log shows; and Search Sessions finds words in every
 * chat's log, off the FX thread. FX thread.
 */
final class AdeChatLogs {

    private static final Logger LOG = Logger.getLogger(AdeChatLogs.class.getName());

    /** The name a log read is heard by, off the FX thread (PERF-01, Pauta 6.2.0). */
    static final String READ_SITE = "AdeChatLogs.read";

    /** Most places one search lists in one chat, and in all. */
    static final int HITS_PER_CHAT = 5;

    static final int MAX_HITS = 200;

    /** Closed chats whose logs are kept read, the most recently shown last. */
    static final int KEPT_READ = 4;

    /** What the logs need from the window. */
    interface Host {
        /** Runs {@code task} on the catalog's write chain, off the FX thread and in order. */
        void onCatalog(Consumer<SessionCatalog> task);

        /** The catalog once it is read, else null. */
        @Nullable
        SessionCatalog catalog();

        /** Every chat the window lists, archived ones included. */
        List<SessionRecord> records();

        String titleOf(SessionRecord record);

        void say(@Nullable String text);

        void promptText(String title, String label, String initial, Consumer<String> onAccept);

        @Nullable
        Window window();

        @Nullable
        OverlayHost overlay();

        /** Shows {@code record} and finds {@code query} in its transcript. */
        void showFound(SessionRecord record, String query);

        /** Opens a file a tool call or a change names. */
        void openLocation(com.editora.agent.AcpJson.Location location);
    }

    private final Host host;
    private final UnaryOperator<String> redact;

    /** Each chat model's writer; weak, so a chat let go takes its writer with it. */
    private final Map<TranscriptModel, AdeTranscriptLog> writers = new WeakHashMap<>();

    /** The logs of the closed chats last shown, by record id, as read: what Open starts the chat with. */
    private final LinkedHashMap<String, List<Object>> read = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Object>> eldest) {
            return size() > KEPT_READ;
        }
    };

    private String lastQuery = "";

    AdeChatLogs(Host host, Settings settings) {
        this(host, redactor(settings));
    }

    AdeChatLogs(Host host, UnaryOperator<String> redact) {
        this.host = host;
        this.redact = redact;
    }

    /**
     * Hides what the Editora Agent hides from its model (the AI keys this editor knows, secret-named environment
     * variables, well-known token formats, {@code password=…}).
     */
    static UnaryOperator<String> redactor(Settings settings) {
        List<String> keys = new ArrayList<>();
        for (AiProvider p : AiProvider.values()) {
            String key = settings.getApiKeyFor(p);
            if (key != null && !key.isBlank()) {
                keys.add(key);
            }
        }
        SecretRedactor redactor = SecretRedactor.of(keys, System.getenv());
        return text -> redactor.redact(text).text();
    }

    // --- writing ------------------------------------------------------------------------------------

    /** Writes what chat {@code id}'s {@code model} shows from now on to its log. */
    void track(String id, TranscriptModel model) {
        if (writers.containsKey(model)) {
            return;
        }
        writers.put(
                model,
                new AdeTranscriptLog(model, redact, (replay, live) -> host.onCatalog(c -> write(c, id, replay, live))));
    }

    /**
     * Adds {@code event} to the end of chat {@code id}'s log, for a chat no window here runs: a side session's note to
     * its parent (docs/ade-side-sessions.md). A copy of the log kept read is dropped, so it is read again when shown.
     */
    void append(String id, TranscriptEvent event) {
        String line = TranscriptLog.line(event, redact);
        if (line == null) {
            return;
        }
        read.remove(id);
        host.onCatalog(c -> write(c, id, List.of(), List.of(line)));
    }

    /** Hands every writer's lines to the chain now (the window closes). */
    void flushAll() {
        for (AdeTranscriptLog w : List.copyOf(writers.values())) {
            w.flush();
        }
    }

    /**
     * Writes {@code live} to chat {@code id}'s log, after {@code replay} when the log is still empty. Nothing for a
     * chat the catalog no longer has: a delete removed its log, and a late write must not bring it back. The catalog's
     * write chain.
     */
    static void write(SessionCatalog catalog, String id, List<String> replay, List<String> live) {
        if (catalog.find(id).isEmpty() || !SessionRecord.isValidId(id)) {
            return;
        }
        Path file = catalog.transcriptFile(id);
        List<String> lines = new ArrayList<>(replay.size() + live.size());
        if (!replay.isEmpty() && !TranscriptLog.hasContent(file)) {
            lines.addAll(replay);
        }
        lines.addAll(live);
        try {
            TranscriptLog.append(file, lines);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "The transcript log " + file + " could not be written", e);
        }
    }

    // --- reading ------------------------------------------------------------------------------------

    /** Chat {@code id}'s log file, or null while the catalog is not read. */
    @Nullable
    Path fileOf(String id) {
        SessionCatalog c = host.catalog();
        return c == null || !SessionRecord.isValidId(id) ? null : c.transcriptFile(id);
    }

    /**
     * Reads chat {@code id}'s log off the FX thread and gives what it shows to {@code then} on it (empty: no log, or
     * one that cannot be read). Kept for {@link #fill}.
     */
    void load(String id, Consumer<List<Object>> then) {
        Path file = fileOf(id);
        if (file == null) {
            then.accept(List.of());
            return;
        }
        OffFx.then(
                READ_SITE,
                () -> {
                    BlockingSites.enter(READ_SITE);
                    return TranscriptLog.read(file);
                },
                answer -> {
                    List<Object> shown = answer.value() == null ? List.of() : answer.value();
                    if (answer.failure() != null) {
                        LOG.log(Level.FINE, "The transcript log " + file + " could not be read", answer.failure());
                    }
                    if (!shown.isEmpty()) {
                        read.put(id, shown);
                    }
                    then.accept(shown);
                });
    }

    /**
     * Gives {@code model}, a chat just made to open {@code record} again, what its log shows, when the log was read
     * (its chat was shown closed): the transcript is on screen at once and the agent's resume keeps it, or replaces it
     * with its own replay. Not written to the log again. True when it was filled.
     */
    boolean fill(SessionRecord record, TranscriptModel model) {
        List<Object> shown = read.remove(record.id());
        if (shown == null || shown.isEmpty()) {
            return false;
        }
        AdeTranscriptLog writer = writers.get(model);
        Runnable feed = () -> feed(model, host.titleOf(record), shown);
        if (writer != null) {
            writer.muted(feed);
        } else {
            feed.run();
        }
        return true;
    }

    /** Puts what a log shows into {@code model}: its events, and a line for each note. FX thread. */
    static void feed(TranscriptModel model, String title, List<Object> shown) {
        model.add(new TranscriptEvent.Title(title));
        String summary = null;
        for (Object o : shown) {
            if (o instanceof TranscriptLog.Note note && note.kind().equals("files") && summary != null) {
                model.add(new TranscriptEvent.Line(summary + " · " + note.text()));
                summary = null;
                continue;
            }
            if (summary != null) {
                model.add(new TranscriptEvent.Line(summary));
                summary = null;
            }
            switch (o) {
                case TranscriptLog.Note note
                when note.kind().equals("summary") -> summary = tr("agent.summary.files", parseCount(note.text()));
                case TranscriptLog.Note note
                when note.kind().equals("permission") ->
                    model.add(new TranscriptEvent.Line(tr("ade.log.asked", note.text())));
                case TranscriptLog.Note note -> model.add(new TranscriptEvent.Line(note.text()));
                case TranscriptEvent e -> model.add(e);
                default -> {}
            }
        }
        if (summary != null) {
            model.add(new TranscriptEvent.Line(summary));
        }
    }

    private static int parseCount(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * A chat not open here, shown read-only from its log once it is read (the title card until then, and for good when
     * it has none); {@code open} resumes it.
     */
    AdePastChat closedView(SessionRecord record, Runnable open) {
        AdePastChat view = new AdePastChat(record, host.titleOf(record), open, host::openLocation);
        load(record.id(), view::show);
        return view;
    }

    // --- searching ----------------------------------------------------------------------------------

    /** One place Search Sessions found the words: its chat and the entry's snippet. */
    record Found(SessionRecord record, TranscriptLog.Hit hit) {}

    /** {@code ade.searchSessions}: asks for words, finds them in every chat's log off the FX thread, lists the places. */
    void searchSessions() {
        host.promptText(tr("ade.search.title"), tr("ade.search.label"), lastQuery, query -> {
            String q = query == null ? "" : query.strip();
            if (!q.isEmpty()) {
                lastQuery = q;
                search(q, found -> showFound(q, found));
            }
        });
    }

    /** Finds {@code query} in every chat's log, off the FX thread; {@code then} gets the places on it. */
    void search(String query, Consumer<List<Found>> then) {
        List<SessionRecord> records = List.copyOf(host.records());
        List<Path> files = new ArrayList<>(records.size());
        for (SessionRecord r : records) {
            files.add(fileOf(r.id()));
        }
        OffFx.then(
                READ_SITE,
                () -> {
                    BlockingSites.enter(READ_SITE);
                    List<Found> out = new ArrayList<>();
                    for (int i = 0; i < records.size() && out.size() < MAX_HITS; i++) {
                        Path file = files.get(i);
                        if (file == null) {
                            continue;
                        }
                        int room = Math.min(HITS_PER_CHAT, MAX_HITS - out.size());
                        for (TranscriptLog.Hit hit : TranscriptLog.search(file, query, room)) {
                            out.add(new Found(records.get(i), hit));
                        }
                    }
                    return out;
                },
                answer -> then.accept(answer.value() == null ? List.of() : answer.value()));
    }

    /** Shows the chat of {@code found}, the place chosen, with {@code query} found in it. */
    void go(Found found, String query) {
        host.showFound(found.record(), query);
    }

    /** Lists the places {@code query} was found in; says so when there are none. The picker shown, or null. */
    @Nullable
    QuickOpen<Found> showFound(String query, List<Found> found) {
        if (found.isEmpty()) {
            host.say(tr("ade.search.none", query));
            return null;
        }
        OverlayHost layer = host.overlay();
        Window owner = host.window();
        if (layer == null || owner == null) {
            return null; // not built into a window yet: nowhere to list them
        }
        QuickOpen<Found> picker = new QuickOpen<>(
                tr("ade.search.results", query),
                tr("ade.search.filter"),
                () -> found,
                f -> host.titleOf(f.record()),
                f -> f.hit().snippet(),
                f -> host.titleOf(f.record()) + " " + f.hit().snippet(),
                f -> {
                    if (f != null) {
                        go(f, query);
                    }
                });
        picker.setOverlayHost(layer);
        picker.show(owner);
        return picker;
    }
}
