package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import com.editora.ade.AdeController;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.editops.LineEndings;
import com.editora.editor.UiZoom;
import com.editora.git.GitChanges;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Diff pane (docs/ade-side-panes.md, "The Diff pane"): what the shown chat changed, file by file and hunk by
 * hunk, with Keep and Undo on each hunk. Its scope box picks what is compared:
 *
 * <ul>
 *   <li><b>Agent changes</b>: what the chat's agent wrote that you have not kept yet, from the chat's own change sets
 *       ({@link AgentChangeSets#sinceReview}). Keep takes the hunk into what you reviewed; Undo puts the file's lines
 *       back.
 *   <li><b>Turn N</b>: the same, for the files turn N wrote (a turn summary's Review opens it).
 *   <li><b>Branch</b>: for a chat in a worktree of its own, the worktree against where its branch left its base
 *       ({@code git merge-base}), committed and uncommitted. Keep folds the hunk as kept (for this window); Undo puts
 *       the base's lines back in the worktree's file.
 * </ul>
 *
 * <p>Undo goes through the chat's put-back ({@link AgentSession#putBack}): an open IDE buffer as one undoable edit, a
 * closed file with a Local History copy first, and only while the file is still as shown. It is offered back in the
 * echo area (CONF-01). Keys in the list: K keeps, U undoes, Alt+↓ / Alt+↑ go to the next / previous hunk, Enter opens
 * the line in the IDE.
 *
 * <p>The pane works only while it shows ({@link AdePanes}): hidden, it is attached to no transcript and reads nothing.
 * Shown, it reads again a moment after the chat's turn or tool calls change something, off the FX thread, and drops a
 * reading a newer one replaced (PERF-03). FX thread.
 */
final class AdeDiffPane implements AdePane, TranscriptView {

    /** The chords the hunk list keeps from the keymap ({@link KeyDispatcher#CLAIMED_KEYS}): next and previous hunk. */
    static final Set<String> CLAIMED_KEYS = Set.of("M-down", "M-up");

    /** What the pane needs from the window. */
    interface Host {
        /** Opens {@code file} in the IDE at {@code line} (1-based). */
        void openInIde(Path file, int line);

        /** The changes of the worktree at {@code folder} since its branch left {@code base}, on the FX thread. */
        void changes(Path folder, String base, Consumer<GitChanges.Result> done);

        /** The window's echo area. */
        AdeController.Echo echo();
    }

    /** Command ids of the pane's actions; titles are {@code command.<id>}. Each acts on the pane while it shows. */
    static final String KEEP_HUNK = "ade.diff.keepHunk";

    static final String UNDO_HUNK = "ade.diff.undoHunk";
    static final String NEXT_HUNK = "ade.diff.nextHunk";
    static final String PREVIOUS_HUNK = "ade.diff.previousHunk";
    static final String OPEN_IN_IDE = "ade.diff.openInIde";
    static final String REFRESH = "ade.diff.refresh";

    /** Where the pane reads files and works out hunks, off the FX thread. */
    static final String READ_SITE = "AdeDiffPane.read";

    /** How long after the last change of the chat the pane reads again. */
    static final Duration SETTLE = Duration.millis(400);

    /** The most lines one hunk's row shows; the rest is counted. */
    static final int MAX_HUNK_LINES = 120;

    /** The most hunks the pane lists; the rest is counted. */
    static final int MAX_HUNKS = 500;

    /** What the scope box offers. */
    enum Kind {
        AGENT,
        TURN,
        BRANCH
    }

    /** One choice of the scope box: all agent changes, one turn's ({@code turn}), or the branch. */
    record Scope(Kind kind, int turn, String label) {}

    /** A row of the list. */
    sealed interface Row permits FileRow, HunkRow, NoteRow {}

    /** A file's head: its name, what changed in it, and which turns wrote it (agent changes). */
    record FileRow(Path file, String name, int added, int removed, String detail) implements Row {}

    /** A hunk of {@code file}; {@code branch} for the branch scope; {@code kept}: folded as kept. */
    record HunkRow(Path file, AdeHunks.Hunk hunk, boolean branch, boolean kept) implements Row {}

    /** A line of text: why there is nothing, or how much was left out. */
    record NoteRow(String text) implements Row {}

    private final Host host;
    private final VBox root;
    private final ComboBox<Scope> scope = new ComboBox<>();
    private final Label summary = new Label();
    private final ListView<Row> list = new ListView<>();
    private final Label placeholder = new Label();
    private final PauseTransition settle = new PauseTransition(SETTLE);

    private @Nullable Context chat;
    private @Nullable TranscriptModel model;
    private boolean replaying;
    /** Bumped by every reading and every change of chat: an older reading's answer is dropped (PERF-03). */
    private long generation;
    /** How many readings ran (tests: a hidden pane reads nothing). */
    private int readings;
    /** Branch hunks you kept, by chat (record id), by {@link #key}. In memory: a fold, not a Git change. */
    private final Map<String, Set<String>> keptBranch = new HashMap<>();

    AdeDiffPane(Host host) {
        this.host = host;
        scope.setConverter(new StringConverter<>() {
            @Override
            public String toString(@Nullable Scope s) {
                return s == null ? "" : s.label();
            }

            @Override
            public @Nullable Scope fromString(String text) {
                return null;
            }
        });
        scope.setAccessibleText(tr("ade.diff.scope"));
        scope.setMaxWidth(Double.MAX_VALUE);
        scope.valueProperty().addListener((o, was, now) -> {
            if (now != null && !Objects.equals(was, now)) {
                load();
            }
        });
        Button refresh = new Button();
        refresh.setGraphic(Icons.refresh());
        refresh.getStyleClass().addAll("flat", "ade-diff-refresh");
        refresh.setFocusTraversable(false);
        Icons.name(refresh, tr("command." + REFRESH));
        refresh.setOnAction(e -> load());
        HBox top = UiZoom.spacing(new HBox(scope, refresh), 6);
        top.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(scope, Priority.ALWAYS);
        summary.getStyleClass().add("ade-diff-summary");
        summary.setWrapText(true);
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        list.getStyleClass().add("ade-diff-list");
        list.setAccessibleText(tr("ade.diff.list"));
        list.setCellFactory(v -> new Cell());
        list.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        // Alt+Down / Alt+Up are the list's: most keymaps bind them to Move Line, which the window's key dispatcher
        // would otherwise take before the list sees them.
        list.getProperties().put(KeyDispatcher.CLAIMED_KEYS, CLAIMED_KEYS);
        RowMenus.install(
                list,
                () -> selectedHunk() != null,
                RowMenus.row(KEEP_HUNK, Icons.check(), this::keepSelected),
                RowMenus.row(UNDO_HUNK, Icons.undo(), this::undoSelected),
                RowMenus.row(OPEN_IN_IDE, Icons.openInTab(), this::openSelected));
        VBox.setVgrow(list, Priority.ALWAYS);
        root = UiZoom.spacing(UiZoom.padding(new VBox(top, summary, list), 0, 12, 12, 12), 8);
        root.getStyleClass().add("ade-diff-pane");
        settle.setOnFinished(e -> load());
        show(List.of(), tr("ade.diff.noSession"), "");
    }

    /** Adds the pane's commands to the window's registry: each acts on {@code shown}, the Diff pane while it shows. */
    static void register(CommandRegistry registry, Supplier<@Nullable AdeDiffPane> shown) {
        registry.register(Command.of(KEEP_HUNK, () -> on(shown, AdeDiffPane::keepSelected)));
        registry.register(Command.of(UNDO_HUNK, () -> on(shown, AdeDiffPane::undoSelected)));
        registry.register(Command.of(NEXT_HUNK, () -> on(shown, p -> p.moveHunk(1))));
        registry.register(Command.of(PREVIOUS_HUNK, () -> on(shown, p -> p.moveHunk(-1))));
        registry.register(Command.of(OPEN_IN_IDE, () -> on(shown, AdeDiffPane::openSelected)));
        registry.register(Command.of(REFRESH, () -> on(shown, AdeDiffPane::load)));
    }

    private static void on(Supplier<@Nullable AdeDiffPane> shown, Consumer<AdeDiffPane> action) {
        AdeDiffPane pane = shown.get();
        if (pane != null) {
            action.accept(pane);
        }
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void focus() {
        list.requestFocus();
    }

    @Override
    public void follow(@Nullable TranscriptModel next) {
        followChat(next == null ? null : Context.of(next));
    }

    @Override
    public void followChat(@Nullable Context next) {
        if (Objects.equals(next, chat)) {
            return;
        }
        TranscriptModel old = model;
        if (old != null) {
            old.detach(this);
        }
        settle.stop();
        generation++; // a reading of the chat left behind is dropped
        chat = next;
        model = next == null ? null : next.transcript();
        TranscriptModel now = model;
        if (now != null) {
            replaying = true; // the replay as it attaches is the past: one reading below covers it
            try {
                now.attach(this);
            } finally {
                replaying = false;
            }
        }
        scopes(null);
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (replaying) {
            return;
        }
        switch (event) {
            case TranscriptEvent.Busy b -> {
                if (!b.busy()) {
                    settle.playFromStart();
                }
            }
            case TranscriptEvent.ToolCall _, TranscriptEvent.TurnSummary _, TranscriptEvent.Cleared _ ->
                settle.playFromStart();
            default -> {} // text, thoughts and labels change no file
        }
    }

    /** Shows the chat's agent changes: turn {@code turn}'s, or every one not kept yet (null). */
    void review(@Nullable Integer turn) {
        scopes(turn == null ? Kind.AGENT : Kind.TURN, turn == null ? 0 : turn);
        list.requestFocus();
    }

    // --- scopes and readings --------------------------------------------------------------------------------------

    /** Fills the scope box for the chat, keeping {@code keep} chosen when it is still offered. */
    private void scopes(@Nullable Scope keep) {
        List<Scope> offered = offered();
        Scope pick = keep != null && offered.contains(keep) ? keep : offered.isEmpty() ? null : offered.get(0);
        scope.getItems().setAll(offered);
        if (pick != null && !Objects.equals(scope.getValue(), pick)) {
            scope.setValue(pick); // its listener reads it
        } else {
            scope.setValue(pick);
            load(); // the listener does not fire for the same value, nor read for none
        }
    }

    private void scopes(Kind kind, int turn) {
        for (Scope s : offered()) {
            if (s.kind() == kind && s.turn() == turn) {
                scopes(s);
                return;
            }
        }
        scopes(null);
    }

    /** What the scope box offers for the chat: the branch first when it has a worktree, then agent changes, turns. */
    private List<Scope> offered() {
        Context c = chat;
        List<Scope> out = new ArrayList<>();
        if (c == null) {
            return out;
        }
        SessionRecord r = c.record();
        if (r != null && worktree(r) != null) {
            out.add(new Scope(Kind.BRANCH, 0, tr("ade.diff.scope.branch", r.branch(), base(r))));
        }
        out.add(new Scope(Kind.AGENT, 0, tr("ade.diff.scope.agent")));
        AgentSession s = c.session();
        AgentChangeSets changes = s == null ? null : s.changes();
        if (changes != null) {
            for (AgentChangeSets.Turn t : changes.turns()) {
                out.add(new Scope(
                        Kind.TURN, t.number(), tr("ade.diff.scope.turn", AgentChangeSets.name(t), t.fileCount())));
            }
        }
        return out;
    }

    /** Reads the chosen scope again, off the FX thread; an older reading still running is dropped. */
    void load() {
        settle.stop();
        long asked = ++generation;
        Context c = chat;
        Scope s = scope.getValue();
        if (c == null) {
            show(List.of(), tr("ade.diff.noSession"), "");
            return;
        }
        if (s == null) {
            show(List.of(), tr("ade.diff.none"), "");
            return;
        }
        readings++;
        if (s.kind() == Kind.BRANCH) {
            SessionRecord r = Objects.requireNonNull(c.record());
            Path folder = Objects.requireNonNull(worktree(r));
            host.changes(folder, base(r), result -> {
                if (asked == generation) {
                    showBranch(folder, r.id(), result);
                }
            });
            return;
        }
        AgentSession session = c.session();
        AgentChangeSets changes = session == null ? null : session.changes();
        if (session == null || changes == null) {
            show(List.of(), tr("ade.diff.noChanges"), "");
            return;
        }
        Map<Path, @Nullable String> since = changes.sinceReview();
        if (s.kind() == Kind.TURN) {
            AgentChangeSets.Turn turn = changes.turn(s.turn());
            Map<Path, @Nullable String> only = new LinkedHashMap<>();
            if (turn != null) {
                since.forEach((file, base) -> {
                    if (turn.before().containsKey(file)) {
                        only.put(file, base);
                    }
                });
            }
            since = only;
        }
        Map<Path, String> turnsOf = turnsByFile(changes.turns());
        Map<Path, @Nullable String> compared = since;
        OffFx.then(READ_SITE, () -> agentRows(session, compared, turnsOf), answer -> {
            if (asked != generation) {
                return;
            }
            List<Row> rows = answer.value();
            if (rows == null) {
                show(List.of(), tr("ade.diff.readFailed"), "");
            } else {
                show(rows, tr("ade.diff.allKept"), summaryOf(rows));
            }
        });
    }

    /** The rows of the agent changes {@code since} (file → the text it is compared with). Off the FX thread. */
    static List<Row> agentRows(AgentSession session, Map<Path, @Nullable String> since, Map<Path, String> turnsOf)
            throws Exception {
        List<Row> rows = new ArrayList<>();
        int hunks = 0;
        int left = 0;
        for (Map.Entry<Path, @Nullable String> e : since.entrySet()) {
            String now = session.textNow(e.getKey());
            String base = e.getValue();
            String nowText = now == null ? "" : now;
            if (base != null && LineEndings.toLf(base).equals(LineEndings.toLf(nowText))) {
                continue; // kept, or put back: nothing left to review
            }
            List<AdeHunks.Hunk> found = AdeHunks.hunks(base, nowText);
            if (found.isEmpty()) {
                continue;
            }
            int added = 0;
            int removed = 0;
            for (AdeHunks.Hunk h : found) {
                added += h.added();
                removed += h.removed();
            }
            String detail = turnsOf.getOrDefault(e.getKey(), "");
            if (base == null) {
                detail = detail.isEmpty() ? tr("agent.diff.new") : tr("agent.diff.new") + " · " + detail;
            }
            rows.add(new FileRow(e.getKey(), String.valueOf(e.getKey().getFileName()), added, removed, detail));
            for (AdeHunks.Hunk h : found) {
                if (hunks == MAX_HUNKS) {
                    left++;
                    continue;
                }
                rows.add(new HunkRow(e.getKey(), h, false, false));
                hunks++;
            }
        }
        if (left > 0) {
            rows.add(new NoteRow(tr("ade.diff.moreHunks", left)));
        }
        return rows;
    }

    /** Which kept turns wrote each file: "Turns 2, 3" (oldest first). Pure. */
    static Map<Path, String> turnsByFile(List<AgentChangeSets.Turn> newestFirst) {
        Map<Path, List<Integer>> by = new LinkedHashMap<>();
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            AgentChangeSets.Turn t = newestFirst.get(i);
            for (Path file : t.before().keySet()) {
                by.computeIfAbsent(file, f -> new ArrayList<>()).add(t.number());
            }
        }
        Map<Path, String> out = new HashMap<>();
        by.forEach((file, turns) -> out.put(
                file,
                tr(
                        turns.size() == 1 ? "ade.diff.turn" : "ade.diff.turns",
                        String.join(", ", turns.stream().map(String::valueOf).toList()))));
        return out;
    }

    private void showBranch(Path folder, String recordId, GitChanges.Result result) {
        if (!result.ok()) {
            show(List.of(), tr("ade.diff.gitFailed", result.error()), "");
            return;
        }
        Set<String> kept = keptBranch.getOrDefault(recordId, Set.of());
        List<Row> rows = new ArrayList<>();
        int hunks = 0;
        int left = 0;
        for (GitChanges.FileDiff f : result.files()) {
            Path file = folder.resolve(f.path());
            rows.add(new FileRow(file, f.path(), f.added(), f.removed(), statusWord(f)));
            if (f.binary() || f.truncated()) {
                rows.add(new NoteRow(tr(f.binary() ? "ade.diff.binary" : "ade.diff.tooLong")));
                continue;
            }
            for (AdeHunks.Hunk h : AdeHunks.hunks(f)) {
                if (hunks == MAX_HUNKS) {
                    left++;
                    continue;
                }
                rows.add(new HunkRow(file, h, true, kept.contains(key(file, h))));
                hunks++;
            }
        }
        if (result.truncated() || left > 0) {
            rows.add(new NoteRow(tr("ade.diff.moreHunks", left)));
        }
        show(rows, tr("ade.diff.branchClean"), summaryOf(rows));
    }

    private static String statusWord(GitChanges.FileDiff f) {
        return switch (f.status()) {
            case 'A', 'U' -> tr("agent.diff.new");
            case 'D' -> tr("ade.diff.deleted");
            default -> "";
        };
    }

    private void show(List<Row> rows, String empty, String head) {
        Row selected = list.getSelectionModel().getSelectedItem();
        int at = list.getSelectionModel().getSelectedIndex();
        list.getItems().setAll(rows);
        placeholder.setText(empty);
        summary.setText(head);
        summary.setVisible(!head.isEmpty());
        summary.setManaged(!head.isEmpty());
        if (rows.isEmpty()) {
            return;
        }
        // The same hunk stays selected after a reading; else the row where the selection was.
        int again = selected == null ? -1 : rows.indexOf(selected);
        if (again < 0 && at >= 0) {
            again = Math.min(at, rows.size() - 1);
        }
        if (again >= 0) {
            list.getSelectionModel().select(again);
        }
    }

    /** "3 files, 5 hunks" over the list; "" when it has no hunk. Pure. */
    static String summaryOf(List<Row> rows) {
        int files = 0;
        int hunks = 0;
        int kept = 0;
        for (Row r : rows) {
            if (r instanceof FileRow) {
                files++;
            } else if (r instanceof HunkRow h) {
                hunks++;
                kept += h.kept() ? 1 : 0;
            }
        }
        if (files == 0 || hunks == 0) {
            return ""; // only binary or too-long files: their rows say so, and no count would read right
        }
        return kept == 0 ? tr("ade.diff.summary", files, hunks) : tr("ade.diff.summaryKept", files, hunks, kept);
    }

    // --- actions ------------------------------------------------------------------------------------------------

    private @Nullable HunkRow selectedHunk() {
        return list.getSelectionModel().getSelectedItem() instanceof HunkRow h ? h : null;
    }

    private void key(KeyEvent e) {
        boolean plain = !e.isControlDown() && !e.isAltDown() && !e.isMetaDown() && !e.isShortcutDown();
        if (plain && e.getCode() == KeyCode.K) {
            keepSelected();
        } else if (plain && e.getCode() == KeyCode.U) {
            undoSelected();
        } else if (e.isAltDown() && e.getCode() == KeyCode.DOWN) {
            moveHunk(1);
        } else if (e.isAltDown() && e.getCode() == KeyCode.UP) {
            moveHunk(-1);
        } else if (plain && e.getCode() == KeyCode.ENTER) {
            openSelected();
        } else {
            return;
        }
        e.consume();
    }

    /** Moves the selection to the next ({@code 1}) or previous ({@code -1}) hunk, wrapping at the ends. */
    void moveHunk(int direction) {
        List<Row> rows = list.getItems();
        int n = rows.size();
        if (n == 0) {
            return;
        }
        int from = list.getSelectionModel().getSelectedIndex();
        for (int step = 1; step <= n; step++) {
            int i = Math.floorMod((from < 0 ? (direction > 0 ? -1 : 0) : from) + direction * step, n);
            if (rows.get(i) instanceof HunkRow) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                return;
            }
        }
    }

    /** K: keeps the selected hunk (a kept branch hunk is unfolded again). */
    void keepSelected() {
        HunkRow row = selectedHunk();
        Context c = chat;
        if (row == null || c == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return;
        }
        if (row.branch()) {
            SessionRecord r = c.record();
            if (r == null) {
                return;
            }
            Set<String> kept = keptBranch.computeIfAbsent(r.id(), id -> new HashSet<>());
            String key = key(row.file(), row.hunk());
            if (!kept.remove(key)) {
                kept.add(key);
            }
            int at = list.getItems().indexOf(row);
            if (at >= 0) {
                list.getItems().set(at, new HunkRow(row.file(), row.hunk(), true, !row.kept()));
                list.getSelectionModel().select(at);
                summary.setText(summaryOf(list.getItems()));
            }
            return;
        }
        AgentSession session = c.session();
        AgentChangeSets changes = session == null ? null : session.changes();
        if (changes == null) {
            return;
        }
        Path file = row.file();
        Map<Path, @Nullable String> since = changes.sinceReview();
        if (!since.containsKey(file)) {
            load();
            return;
        }
        String next = AdeHunks.apply(since.get(file) == null ? null : LineEndings.toLf(since.get(file)), row.hunk());
        if (next == null) {
            host.echo().say(tr("ade.diff.changedSince", String.valueOf(file.getFileName())));
        } else {
            changes.keep(file, next);
            moveAfterAction(row);
        }
        load();
    }

    /** U: puts the selected hunk's lines back, offering that back in the echo area (CONF-01). */
    void undoSelected() {
        HunkRow row = selectedHunk();
        Context c = chat;
        AgentSession session = c == null ? null : c.session();
        if (row == null || session == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return;
        }
        Path file = row.file();
        long asked = generation;
        OffFx.then(READ_SITE, () -> session.textNow(file), answer -> {
            String now = answer.failure() == null ? answer.value() : null;
            String text = now == null ? "" : now;
            String reverted = AdeHunks.revert(text, row.hunk());
            if (reverted == null || answer.failure() != null) {
                host.echo().say(tr("ade.diff.changedSince", String.valueOf(file.getFileName())));
                load();
                return;
            }
            session.putBack(file, text, reverted).thenAccept(failure -> {
                if (failure != null) {
                    host.echo().error(failure);
                } else {
                    host.echo()
                            .sayWithAction(
                                    tr("ade.diff.undone", String.valueOf(file.getFileName())),
                                    tr("ade.undo"),
                                    () -> session.putBack(file, reverted, text).thenAccept(again -> {
                                        if (again != null) {
                                            host.echo().error(again);
                                        }
                                        load();
                                    }));
                }
                if (asked == generation) {
                    moveAfterAction(row);
                }
                load();
            });
        });
    }

    /** Enter: opens the selected hunk's first changed line, or the selected file, in the IDE. */
    void openSelected() {
        Row row = list.getSelectionModel().getSelectedItem();
        if (row instanceof HunkRow h) {
            host.openInIde(h.file(), h.hunk().firstLine());
        } else if (row instanceof FileRow f) {
            host.openInIde(f.file(), 1);
        } else {
            host.echo().say(tr("ade.diff.noHunk"));
        }
    }

    /** After a Keep or Undo the next hunk is selected, so K K K walks the list. */
    private void moveAfterAction(HunkRow done) {
        int at = list.getItems().indexOf(done);
        if (at >= 0) {
            list.getSelectionModel().select(at);
            moveHunk(1);
        }
    }

    /** What tells a branch hunk from another in the kept fold: its file, place and lines. Pure. */
    static String key(Path file, AdeHunks.Hunk h) {
        return file + "\u0000" + h.oldStart() + "\u0000" + h.newStart() + "\u0000"
                + String.join("", h.oldLines()).hashCode() + "\u0000"
                + String.join("", h.newLines()).hashCode();
    }

    /** The worktree a chat works in, or null for a chat in its project itself. */
    private static @Nullable Path worktree(SessionRecord r) {
        String folder = r.worktreeFolder();
        String base = r.baseBranch();
        if (folder == null || folder.isBlank() || base == null || base.isBlank()) {
            return null;
        }
        try {
            return Path.of(folder);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String base(SessionRecord r) {
        return r.baseBranch() == null ? "" : r.baseBranch();
    }

    // --- the list's rows ------------------------------------------------------------------------------------------

    /** A row: a file's head, a hunk (its head with Keep and Undo, then its lines), or a note. */
    private final class Cell extends ListCell<Row> {
        @Override
        protected void updateItem(@Nullable Row row, boolean empty) {
            super.updateItem(row, empty);
            setText(null);
            if (empty || row == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            switch (row) {
                case FileRow f -> {
                    setGraphic(fileHead(f));
                    setAccessibleText(spoken(f));
                }
                case HunkRow h -> {
                    setGraphic(hunk(h));
                    setAccessibleText(spoken(h));
                }
                case NoteRow n -> {
                    Label l = new Label(n.text());
                    l.getStyleClass().add("ade-placeholder");
                    l.setWrapText(true);
                    setGraphic(l);
                    setAccessibleText(n.text());
                }
            }
        }

        private Node fileHead(FileRow f) {
            Label name = new Label(f.name());
            name.getStyleClass().add("ade-diff-file");
            name.setMinWidth(0);
            HBox head = UiZoom.spacing(new HBox(name), 6);
            head.getChildren().addAll(AgentDiffView.counts(f.added(), f.removed()));
            if (!f.detail().isEmpty()) {
                Label detail = new Label(f.detail());
                detail.getStyleClass().add("ade-diff-detail");
                head.getChildren().add(detail);
            }
            head.setAlignment(Pos.CENTER_LEFT);
            return head;
        }

        private Node hunk(HunkRow h) {
            Label where = new Label(tr("agent.diff.hunk", h.hunk().firstLine()));
            where.getStyleClass().add("ade-diff-hunk-line");
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button keep = new Button(tr(h.kept() ? "ade.diff.unkeep" : "ade.diff.keep"));
            keep.getStyleClass().addAll("flat", "small");
            keep.setFocusTraversable(false); // K in the list does it
            keep.setOnAction(e -> {
                list.getSelectionModel().select(h);
                keepSelected();
            });
            Button undo = new Button(tr("ade.diff.undo"));
            undo.getStyleClass().addAll("flat", "small");
            undo.setFocusTraversable(false); // U in the list does it
            undo.setOnAction(e -> {
                list.getSelectionModel().select(h);
                undoSelected();
            });
            HBox head = UiZoom.spacing(new HBox(where, gap), 6);
            if (h.kept()) {
                Label kept = new Label(tr("ade.diff.kept"));
                kept.getStyleClass().add("ade-diff-kept");
                head.getChildren().add(kept);
            }
            head.getChildren().addAll(keep, undo);
            head.setAlignment(Pos.CENTER_LEFT);
            head.getStyleClass().add("ade-diff-hunk-head");
            VBox box = new VBox(head);
            box.getStyleClass().add("agent-diff");
            if (!h.kept()) {
                addLines(box, h.hunk());
            }
            return box;
        }

        private void addLines(VBox box, AdeHunks.Hunk h) {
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
            List<Label> lines = new ArrayList<>();
            for (int i = 0; i < head; i++) {
                lines.add(line(' ', old.get(i)));
            }
            for (int i = head; i < old.size() - tail; i++) {
                lines.add(line('-', old.get(i)));
            }
            for (int i = head; i < next.size() - tail; i++) {
                lines.add(line('+', next.get(i)));
            }
            for (int i = next.size() - tail; i < next.size(); i++) {
                lines.add(line(' ', next.get(i)));
            }
            int shown = Math.min(lines.size(), MAX_HUNK_LINES);
            box.getChildren().addAll(lines.subList(0, shown));
            if (lines.size() > shown) {
                Label more = new Label(tr("agent.diff.more", lines.size() - shown));
                more.getStyleClass().add("agent-diff-more");
                box.getChildren().add(more);
            }
        }

        private Label line(char kind, String text) {
            String body = text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
            Label l = new Label(AgentDiffView.text(new com.editora.agent.DiffPreview.Line(kind, body, 0)));
            l.getStyleClass().addAll("agent-diff-line", kind == '+' ? "added" : kind == '-' ? "removed" : "context");
            l.setMaxWidth(Double.MAX_VALUE);
            return l;
        }
    }

    /** What a screen reader says for a file's head. Pure. */
    static String spoken(FileRow f) {
        return tr("ade.diff.fileSpoken", f.name(), f.added(), f.removed());
    }

    /** What a screen reader says for a hunk: where, how much, whether kept, and the keys. Pure. */
    static String spoken(HunkRow h) {
        return tr(
                h.kept() ? "ade.diff.hunkSpokenKept" : "ade.diff.hunkSpoken",
                String.valueOf(h.file().getFileName()),
                h.hunk().firstLine(),
                h.hunk().added(),
                h.hunk().removed());
    }

    // --- for tests ----------------------------------------------------------------------------------------------

    List<Row> rows() {
        return List.copyOf(list.getItems());
    }

    ListView<Row> list() {
        return list;
    }

    ComboBox<Scope> scopeBox() {
        return scope;
    }

    int readings() {
        return readings;
    }

    String placeholderText() {
        return placeholder.getText();
    }

    /** Whether it listens to a chat's transcript (a hidden pane listens to none). */
    boolean listening() {
        return model != null;
    }

    /** Whether a reading is waiting for the chat to settle. */
    boolean settling() {
        return settle.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }
}
