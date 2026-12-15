package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.history.HistoryRevision;
import com.editora.perf.OffFx;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A file's History in the Diff pane (T3 of docs/ade-ide-tools.md): a strip of the session's turns that changed the file
 * with the versions changed outside between them ({@link AdeFileHistory}), the diff between the two points chosen last,
 * and <b>Restore This File to Here</b>, which puts that one file back to the point chosen last, with a Local History
 * copy first, without rewinding the chat; the agent's next prompt carries one line saying so (decision D3).
 *
 * <p>It reads only when it opens, after a restore and after a turn ends while it is open: the rewind book's marks and
 * the change sets on the FX thread, the hashes the agent left, the file, the turns' checkpoints (H4) and the Local
 * History copies off it ({@link #READ_SITE}). Closed, it holds nothing and listens to nothing. FX thread.
 */
final class AdeFileHistoryPanel {

    /** The name the file and its Local History copies are read under, off the FX thread. */
    static final String READ_SITE = "AdeFileHistory.read";

    /** How long a Local History copy's text is waited for. */
    static final long TEXT_WAIT_MILLIS = 5_000;

    /** The most diff lines shown; the rest is counted. */
    static final int MAX_LINES = 400;

    /** What the panel asks of the Diff pane. FX thread. */
    interface Host {
        AdeFileHistory.Store store();

        /** Tells the user (the echo area). */
        void say(String text);

        /** {@code note} goes with the next prompt of the chat {@code session} runs (D3). */
        void tellAgent(AgentSession session, String note);

        /** The panel closed: the pane shows its list again. */
        void closed();

        /** A restore put the file back: the pane reads its changes again. */
        void restored();

        /** The turn checkpoints of the chat {@code session} runs (H4), or null when it keeps none. */
        default @Nullable AdeTurnCheckpoints checkpoints(AgentSession session) {
            return null;
        }
    }

    private final Host host;
    private final VBox root;
    private final Label title = new Label();
    private final HBox strip = new HBox();
    private final Label summary = new Label();
    private final VBox lines = new VBox();
    private final Button restore = new Button(tr("ade.fileHistory.restore"));

    private @Nullable Path file;
    private @Nullable Path folder;
    private @Nullable AgentSession session;
    private @Nullable TranscriptModel transcript;
    /** Bumped by every reading and by close: an older reading's answer is dropped. */
    private long generation;

    private List<AdeFileHistory.Point> points = List.of();
    /** The point chosen before the last one, and the last one (the restore's "here"): indices into {@link #points}. */
    private int other = -1;

    private int here = -1;

    private int readings;

    /** Set by {@link #open}: the point chosen last takes the focus once the strip shows. */
    private boolean wantFocus;

    AdeFileHistoryPanel(Host host) {
        this.host = host;
        title.getStyleClass().add("ade-diff-file");
        title.setMinWidth(0);
        title.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        restore.getStyleClass().addAll("flat", "small", "ade-history-restore");
        restore.setFocusTraversable(false); // its tooltip names the way in: the points take Tab
        restore.setMinWidth(Button.USE_PREF_SIZE);
        ControlNames.tip(restore, tr("ade.fileHistory.restore.tip"));
        restore.setOnAction(e -> restore());
        Button close = Icons.button(Icons.closeSmall(), tr("ade.fileHistory.close"), this::close, "flat");
        close.setFocusTraversable(false);
        ControlNames.tip(close, tr("ade.fileHistory.close"));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox head = UiZoom.spacing(new HBox(title, gap, restore, close), 6);
        head.setAlignment(Pos.CENTER_LEFT);
        strip.getStyleClass().add("ade-history-strip");
        strip.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(strip, 4);
        strip.setAccessibleText(tr("ade.fileHistory.strip"));
        ScrollPane stripScroll = new ScrollPane(strip);
        stripScroll.getStyleClass().add("ade-history-strip-scroll");
        stripScroll.setFitToHeight(true);
        stripScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        stripScroll.setFocusTraversable(false);
        summary.getStyleClass().add("ade-diff-summary");
        summary.setWrapText(true);
        lines.getStyleClass().add("agent-diff");
        ScrollPane diff = new ScrollPane(lines);
        diff.setFitToWidth(true);
        diff.getStyleClass().add("ade-history-diff");
        VBox.setVgrow(diff, Priority.ALWAYS);
        root = UiZoom.spacing(new VBox(head, stripScroll, summary, diff), 6);
        root.getStyleClass().add("ade-history");
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                close();
            }
        });
    }

    Region view() {
        return root;
    }

    boolean isOpen() {
        return file != null;
    }

    /** The file shown, or null when closed. */
    @Nullable
    Path file() {
        return file;
    }

    /**
     * Opens the History of {@code file}, changed by the chat that {@code session} runs in {@code folder}, and reads it.
     */
    void open(Path file, @Nullable Path folder, AgentSession session, TranscriptModel transcript) {
        this.file = file;
        this.folder = folder;
        this.session = session;
        this.transcript = transcript;
        title.setText(tr("ade.fileHistory.title", AdeRewind.shown(file, folder)));
        ControlNames.tip(title, file.toString());
        points = List.of();
        other = -1;
        here = -1;
        strip.getChildren().clear();
        lines.getChildren().clear();
        summary.setText(tr("ade.fileHistory.reading"));
        wantFocus = true;
        root.requestFocus(); // Esc closes it while it reads
        reload();
    }

    /** Closes the panel: it forgets the file and drops a reading under way. */
    void close() {
        if (file == null) {
            return;
        }
        file = null;
        session = null;
        transcript = null;
        generation++;
        points = List.of();
        strip.getChildren().clear();
        lines.getChildren().clear();
        host.closed();
    }

    /** Reads the file's history again, keeping the points chosen when they are still there. */
    void reload() {
        Path f = file;
        AgentSession s = session;
        if (f == null || s == null) {
            return;
        }
        long mine = ++generation;
        readings++;
        List<AgentRewindBook.Mark> marks = s.rewinds().touching(f);
        AgentChangeSets sets = s.changes();
        List<Prepared> prepared = new ArrayList<>();
        for (AgentRewindBook.Mark m : marks) {
            Path key = keyIn(m.files(), f);
            AgentChangeSets.Turn kept = sets == null ? null : sets.turn(m.changeTurn);
            boolean beforeKnown = false;
            String before = null;
            if (kept != null && key != null && kept.before().containsKey(key)) {
                beforeKnown = true;
                before = kept.before().get(key);
            }
            prepared.add(new Prepared(m, key == null ? f : key, AgentRewindBook.created(m, f), beforeKnown, before));
        }
        List<HistoryRevision> revisions = List.copyOf(host.store().revisions(folder, f));
        AdeFileHistory.Store store = host.store();
        AdeTurnCheckpoints checkpoints = host.checkpoints(s);
        OffFx.then(READ_SITE, () -> read(s, f, prepared, revisions, store, checkpoints), answer -> {
            if (mine != generation) {
                return; // closed, or read again since
            }
            List<AdeFileHistory.Point> read = answer.value();
            if (read == null) {
                summary.setText(tr("ade.fileHistory.readFailed"));
                return;
            }
            show(read);
        });
    }

    /** A turn as read on the FX thread, before its hash and the file are read off it. */
    private record Prepared(
            AgentRewindBook.Mark mark,
            Path key,
            boolean created,
            boolean beforeKnown,
            @Nullable String before) {}

    /** The points, from what was read on the FX thread and the hashes, file and copies read here. Off the FX thread. */
    private static List<AdeFileHistory.Point> read(
            AgentSession session,
            Path file,
            List<Prepared> prepared,
            List<HistoryRevision> revisions,
            AdeFileHistory.Store store,
            @Nullable AdeTurnCheckpoints checkpoints)
            throws Exception {
        List<AdeFileHistory.TurnIn> turns = new ArrayList<>();
        if (checkpoints != null) {
            try {
                checkpoints.settled().get(TEXT_WAIT_MILLIS, TimeUnit.MILLISECONDS); // a turn's end still being kept
            } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
                // read what is kept
            }
        }
        for (Prepared p : prepared) {
            // The turn's checkpoints (H4): the text it left, and its text before it when the change sets dropped it.
            String atEnd = null;
            boolean beforeKnown = p.beforeKnown();
            String before = p.before();
            if (checkpoints != null) {
                String end = checkpoints.tree(p.mark().promptTurn, true);
                atEnd = end == null ? null : checkpoints.text(end, file);
                String start = beforeKnown || p.created() ? null : checkpoints.tree(p.mark().promptTurn, false);
                String was = start == null ? null : checkpoints.text(start, file);
                if (was != null) {
                    beforeKnown = true;
                    before = was;
                }
            }
            Long after;
            try {
                after = p.mark()
                        .after
                        .get(AdeRewind.AFTER_WAIT_MILLIS, TimeUnit.MILLISECONDS)
                        .get(p.key());
            } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
                after = null; // unknown: the next version is taken as the turn's
            }
            turns.add(new AdeFileHistory.TurnIn(
                    p.mark().promptTurn,
                    p.mark().startedAt,
                    p.mark().endedAt(),
                    p.created(),
                    beforeKnown,
                    before,
                    after,
                    atEnd));
        }
        String now = session.textNow(file);
        List<AdeFileHistory.Saved> saved = new ArrayList<>();
        for (HistoryRevision r : AdeFileHistory.wanted(turns, revisions)) {
            String text;
            try {
                text = store.text(r).get(TEXT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
                text = null;
            }
            if (text != null) {
                saved.add(new AdeFileHistory.Saved(r, text));
            }
        }
        return AdeFileHistory.points(turns, saved, now);
    }

    /** The key {@code files} holds {@code file} under (compared absolute and normalized), or null. */
    private static @Nullable Path keyIn(Map<Path, Boolean> files, Path file) {
        Path wanted = file.toAbsolutePath().normalize();
        for (Path p : files.keySet()) {
            if (p.toAbsolutePath().normalize().equals(wanted)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Shows {@code read}: the points chosen before stay chosen while the strip has as many points; else the first
     * point ("before the session") is the one chosen last and the file now the other, so the diff shows all the
     * session did to the file.
     */
    private void show(List<AdeFileHistory.Point> read) {
        boolean keep = read.size() == points.size() && here >= 0 && other >= 0;
        points = read;
        if (read.isEmpty()) {
            strip.getChildren().clear();
            lines.getChildren().clear();
            summary.setText(tr("ade.fileHistory.none"));
            restore.setDisable(true);
            return;
        }
        if (!keep) {
            here = 0;
            other = read.size() - 1;
        }
        strip.getChildren().clear();
        for (int i = 0; i < read.size(); i++) {
            AdeFileHistory.Point p = read.get(i);
            ToggleButton chip = new ToggleButton(AdeFileHistory.label(p));
            chip.getStyleClass().addAll("small", "ade-history-point");
            if (p.text() == null) {
                chip.getStyleClass().add("ade-history-missing");
            }
            String tip = AdeFileHistory.tip(p);
            ControlNames.tip(chip, tip);
            chip.setAccessibleText(AdeFileHistory.label(p) + ". " + tip);
            int at = i;
            chip.setOnAction(e -> choose(at));
            strip.getChildren().add(chip);
        }
        render();
        if (wantFocus) {
            wantFocus = false;
            strip.getChildren().get(here).requestFocus();
        }
    }

    /** Chooses point {@code at}: it becomes the one chosen last, the one before it the other. */
    void choose(int at) {
        if (at < 0 || at >= points.size()) {
            return;
        }
        if (at != here) {
            other = here;
            here = at;
        }
        render();
    }

    /** Marks the two points chosen, says what the diff compares, and shows it. */
    private void render() {
        for (int i = 0; i < strip.getChildren().size(); i++) {
            ToggleButton chip = (ToggleButton) strip.getChildren().get(i);
            chip.setSelected(i == here || i == other);
            chip.getStyleClass().remove("ade-history-here");
            if (i == here) {
                chip.getStyleClass().add("ade-history-here");
            }
        }
        AdeFileHistory.Point chosen = points.get(here);
        restore.setDisable(chosen.kind() == AdeFileHistory.Kind.NOW);
        restore.setText(tr("ade.fileHistory.restore"));
        lines.getChildren().clear();
        if (other < 0 || other == here) {
            summary.setText(tr("ade.fileHistory.pickTwo"));
            return;
        }
        AdeFileHistory.Point from = points.get(Math.min(here, other));
        AdeFileHistory.Point to = points.get(Math.max(here, other));
        String compared = tr("ade.fileHistory.compare", AdeFileHistory.label(from), AdeFileHistory.label(to));
        if (from.text() == null || to.text() == null) {
            summary.setText(compared + " " + tr("ade.fileHistory.diff.notKept"));
            return;
        }
        if (AdeFileHistory.same(from, to)) {
            summary.setText(compared + " " + tr("ade.fileHistory.diff.same"));
            return;
        }
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(from.exists() ? from.text() : null, to.exists() ? to.text() : "");
        int added = 0;
        int removed = 0;
        for (AdeHunks.Hunk h : hunks) {
            added += h.added();
            removed += h.removed();
        }
        summary.setText(tr("ade.fileHistory.counts", compared, added, removed));
        List<CodeSnippets.Row> rows = new ArrayList<>();
        int shown = 0;
        int total = 0;
        for (AdeHunks.Hunk h : hunks) {
            total += 1 + h.oldLines().size() + h.newLines().size() - common(h);
            if (shown >= MAX_LINES) {
                continue; // counted, not shown
            }
            Label where = new Label(tr("agent.diff.hunk", h.firstLine()));
            where.getStyleClass().add("ade-diff-hunk-line");
            lines.getChildren().add(where);
            shown++;
            List<String> old = h.oldLines();
            List<String> next = h.newLines();
            int head = 0;
            while (head < old.size() && head < next.size() && old.get(head).equals(next.get(head))) {
                head++;
            }
            int tail = 0;
            while (tail < old.size() - head
                    && tail < next.size() - head
                    && old.get(old.size() - 1 - tail).equals(next.get(next.size() - 1 - tail))) {
                tail++;
            }
            List<Character> kinds = new ArrayList<>();
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < head; i++) {
                kinds.add(' ');
                texts.add(old.get(i));
            }
            for (int i = head; i < old.size() - tail; i++) {
                kinds.add('-');
                texts.add(old.get(i));
            }
            for (int i = head; i < next.size() - tail; i++) {
                kinds.add('+');
                texts.add(next.get(i));
            }
            for (int i = next.size() - tail; i < next.size(); i++) {
                kinds.add(' ');
                texts.add(next.get(i));
            }
            for (int i = 0; i < texts.size() && shown < MAX_LINES; i++) {
                rows.add(row(kinds.get(i), texts.get(i)));
                shown++;
            }
        }
        if (total > shown) {
            Label more = new Label(tr("agent.diff.more", total - shown));
            more.getStyleClass().add("agent-diff-more");
            lines.getChildren().add(more);
        }
        Path f = file;
        CodeSnippets.colour(f == null ? null : f.toString(), List.copyOf(rows));
    }

    /** The lines a hunk shows once, though both its sides hold them: its unchanged head and tail. */
    private static int common(AdeHunks.Hunk h) {
        return h.oldLines().size() - h.removed();
    }

    /** One diff line, added to the panel's lines. */
    private CodeSnippets.Row row(char kind, String text) {
        String body = text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
        CodeSnippets.CodeLine node = AgentDiffView.codeLine(kind, body, false);
        lines.getChildren().add(node);
        return new CodeSnippets.Row(kind, body, 0, node);
    }

    /**
     * Restore This File to Here: puts the file back to the point chosen last, while it still holds the text read as
     * now, with a Local History copy of that text first; the chat is not rewound, and its agent's next prompt says so
     * (D3). Refused while a turn runs.
     */
    void restore() {
        Path f = file;
        AgentSession s = session;
        TranscriptModel t = transcript;
        if (f == null || s == null || t == null || here < 0 || points.isEmpty()) {
            return;
        }
        AdeFileHistory.Point target = points.get(here);
        AdeFileHistory.Point now = points.getLast();
        String name = String.valueOf(f.getFileName());
        String refused = AdeFileHistory.refusal(target, now, name);
        if (refused != null) {
            host.say(refused);
            return;
        }
        if (t.busy()) {
            host.say(tr("ade.fileHistory.restore.busy"));
            return;
        }
        String expected = java.util.Objects.requireNonNull(now.text());
        String text = java.util.Objects.requireNonNull(target.text());
        Path where = folder;
        long mine = generation;
        host.store().copy(where, f, expected, kept -> {
            if (!Boolean.TRUE.equals(kept)) {
                host.say(tr("ade.fileHistory.restore.noCopy", name));
                return;
            }
            if (t.busy()) { // a turn began while the copy was filed
                host.say(tr("ade.fileHistory.restore.busy"));
                return;
            }
            s.putBack(f, expected, text).thenAccept(failure -> {
                if (failure != null) {
                    host.say(tr("ade.fileHistory.restore.failed", failure));
                    if (mine == generation) {
                        reload();
                    }
                    return;
                }
                host.tellAgent(s, AdeFileHistory.agentNote(target, f, where));
                host.say(tr("ade.fileHistory.restored", name, AdeFileHistory.label(target)));
                host.restored();
                if (f.equals(file)) {
                    reload();
                }
            });
        });
    }

    // --- tests ------------------------------------------------------------------------------------------------------

    List<AdeFileHistory.Point> points() {
        return points;
    }

    int here() {
        return here;
    }

    int other() {
        return other;
    }

    List<String> labels() {
        return strip.getChildren().stream()
                .map(n -> ((ToggleButton) n).getText())
                .toList();
    }

    String summaryText() {
        return summary.getText();
    }

    List<String> diffLines() {
        return lines.getChildren().stream()
                .filter(n -> n instanceof CodeSnippets.CodeLine)
                .map(Node::getAccessibleText)
                .toList();
    }

    Button restoreButton() {
        return restore;
    }

    int readings() {
        return readings;
    }
}
