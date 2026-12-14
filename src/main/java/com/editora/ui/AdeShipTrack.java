package com.editora.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.HBox;

import com.editora.editor.ControlNames;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ship track in the session header (P8 of docs/ade-redesign-proposals-2026-12-12.md, "Review mode and a ship
 * track"): where a worktree session is on its way to merged — Working · Review · Committed · PR open · Merged. It
 * extends the state pill ({@link AdeStatePill}), which is its first step: the pill says Working, Needs you, Done or
 * Failed, and the four steps after it are small round chips, the ones passed in the accent's tint, the current one in
 * the accent, the ones still to come muted. Each chip is a button: Review and Committed open review mode (where
 * Commit, Push and Open PR are), PR open and Merged the PR pane.
 *
 * <p>The step is derived ({@link #current}), never stored: the turn running, the files changed against the base and
 * how many of them are uncommitted (the header's own reads), the pull request the window's watch read, and whether the
 * branch went back into its base. Narrow, the track gives way as the header's other parts do, to the current step's
 * chip alone ({@link #setCompact}); the header counts both widths ({@link #fullWidth}, {@link #compactWidth}).
 *
 * <p>Between Review and Committed, before Commit, <b>Outside the task</b> (H8 of docs/ade-harness-wants.md) shows only
 * while some of the files the session changed look unrelated to its task ({@link AdeOutsideTask}), with their number.
 * Its menu has a row per file saying why, each with Undo File and Keep; Keep hides the row for this session. It warns
 * only: the step stays where it was and Commit is never stopped. The header gives it the list ({@link #outside}). FX
 * thread.
 */
final class AdeShipTrack extends HBox {

    /** The steps, in order. The first is the state pill's. */
    enum Step {
        WORKING,
        REVIEW,
        COMMITTED,
        PR_OPEN,
        MERGED;

        /** The step's word: "Review", "PR open". */
        String word() {
            return tr("ade.track." + key());
        }

        /** Its key in the catalogs and its style class's tail: {@code review}, {@code pr-open}. */
        String key() {
            return switch (this) {
                case WORKING -> "working";
                case REVIEW -> "review";
                case COMMITTED -> "committed";
                case PR_OPEN -> "prOpen";
                case MERGED -> "merged";
            };
        }
    }

    /**
     * What the step is derived from: the session's {@code status}, whether it works in a worktree of its own, the
     * files changed against its base ({@code files}, -1 before a read) and how many of them are uncommitted
     * ({@code uncommitted}, -1 when not known), its pull request's state ({@code pr}, null for none), and whether its
     * branch went back into the base from the header (a merge, squash or cherry-pick).
     */
    record State(
            SessionRecord.Status status,
            boolean worktree,
            int files,
            int uncommitted,
            AdeRowMarks.@Nullable PrState pr,
            boolean wentBack) {}

    /**
     * Where {@code s} is: Working while a turn runs or waits on you; Merged once its pull request merged, or its branch
     * went back into the base with nothing changed since; PR open while it has an open, draft or not yet read pull
     * request; Review while files are changed and some are uncommitted (or not known to be committed); Committed when
     * every changed file is committed; Working (nothing to ship yet) otherwise. Null for a session in its project
     * folder: there is no branch of its own to ship, and the header shows the state pill alone. Pure.
     */
    static @Nullable Step current(State s) {
        if (!s.worktree()) {
            return null;
        }
        if (s.status() == SessionRecord.Status.WORKING || s.status() == SessionRecord.Status.NEEDS_YOU) {
            return Step.WORKING;
        }
        AdeRowMarks.PrState pr = s.pr();
        if (pr == AdeRowMarks.PrState.MERGED || (s.wentBack() && s.files() <= 0)) {
            return Step.MERGED;
        }
        if (pr == AdeRowMarks.PrState.OPEN || pr == AdeRowMarks.PrState.DRAFT || pr == AdeRowMarks.PrState.UNKNOWN) {
            return Step.PR_OPEN;
        }
        if (s.files() > 0) {
            return s.uncommitted() == 0 ? Step.COMMITTED : Step.REVIEW;
        }
        return Step.WORKING;
    }

    /** What Outside the task's rows do (H8): put a file back as the base has it, or keep it and hide its row. */
    interface OutsideActions {
        /** Undo File: {@code item}'s change put back. */
        void undo(AdeOutsideTask.Item item);

        /** Keep: {@code item} is meant, its row hidden for this session. */
        void keep(AdeOutsideTask.Item item);

        /** Rows that do nothing (a track with no window). */
        OutsideActions NONE = new OutsideActions() {
            @Override
            public void undo(AdeOutsideTask.Item item) {}

            @Override
            public void keep(AdeOutsideTask.Item item) {}
        };
    }

    /** The most files Outside the task's menu lists; the rest are counted. */
    static final int OUTSIDE_ROWS = 20;

    /** The chips, one per step after the state pill's. */
    private final Map<Step, Button> chips = new EnumMap<>(Step.class);

    /** Outside the task: shown before Committed while files the session changed look unrelated to its task (H8). */
    private final Button outsideChip = new Button();

    private final OutsideActions outsideActions;
    private List<AdeOutsideTask.Item> outside = List.of();

    private @Nullable Step current;
    private boolean compact;

    /** @param open runs a step's action: the window's command it names ({@link #command}) */
    AdeShipTrack(Consumer<String> open) {
        this(open, OutsideActions.NONE);
    }

    /**
     * @param open runs a step's action: the window's command it names ({@link #command})
     * @param outsideActions what Outside the task's rows do
     */
    AdeShipTrack(Consumer<String> open, OutsideActions outsideActions) {
        this.outsideActions = outsideActions;
        getStyleClass().add("ade-ship-track");
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 4);
        setAccessibleRole(AccessibleRole.TEXT);
        for (Step step : Step.values()) {
            if (step == Step.WORKING) {
                continue; // the state pill's
            }
            Button chip = new Button(step.word());
            chip.getStyleClass().addAll("ade-track-step", "ade-track-" + style(step));
            chip.setMnemonicParsing(false);
            chip.setFocusTraversable(false); // the header's Review, ⋯ and the commands reach the same (KBD-15)
            chip.setMinWidth(Button.USE_PREF_SIZE);
            chip.setOnAction(e -> open.accept(command(step)));
            ControlNames.tip(chip, tr("ade.track.tip." + step.key()));
            chips.put(step, chip);
            getChildren().add(chip);
            if (step == Step.REVIEW) {
                getChildren().add(outsideChip); // before Committed: what to look at before a commit
            }
        }
        outsideChip.getStyleClass().addAll("ade-track-step", "ade-track-outside", "ade-track-warn");
        outsideChip.setMnemonicParsing(false);
        outsideChip.setFocusTraversable(false); // as the chips: review mode and the Diff pane reach the same files
        outsideChip.setMinWidth(Button.USE_PREF_SIZE);
        outsideChip.setOnAction(e -> outsideMenu().show(outsideChip, Side.BOTTOM, 0, 0));
        ControlNames.tip(outsideChip, tr("ade.track.tip.outside"));
        setMinWidth(USE_PREF_SIZE);
        show(null);
    }

    /** The window's command a click on {@code step} runs: review mode, or the PR pane. Pure. */
    static String command(Step step) {
        return switch (step) {
            case WORKING, REVIEW, COMMITTED -> AdeSessions.SESSION_REVIEW;
            case PR_OPEN, MERGED -> AdeWindow.paneCommand("pr");
        };
    }

    private static String style(Step step) {
        return step.key().replaceAll("([A-Z])", "-$1").toLowerCase(Locale.ROOT);
    }

    /** Shows the track at {@code step} (null: no track, a session in its project folder). */
    void show(@Nullable Step step) {
        current = step;
        for (Map.Entry<Step, Button> e : chips.entrySet()) {
            Button chip = e.getValue();
            chip.getStyleClass().removeAll("ade-track-done", "ade-track-on", "ade-track-todo");
            String where = step == null
                    ? "ade-track-todo"
                    : e.getKey().ordinal() < step.ordinal()
                            ? "ade-track-done"
                            : e.getKey() == step ? "ade-track-on" : "ade-track-todo";
            chip.getStyleClass().add(where);
            chip.setAccessibleText(tr(
                    "ade.track.step." + where.substring("ade-track-".length()),
                    e.getKey().word()));
        }
        String said =
                step == null ? "" : tr("ade.track.accessible", step.word(), step.ordinal() + 1, Step.values().length);
        setAccessibleText(said);
        apply();
    }

    /** Outside the task's list for the session shown: {@code items}, the rows not kept (none hides the chip). */
    void outside(List<AdeOutsideTask.Item> items) {
        outside = List.copyOf(items);
        outsideChip.setText(tr("ade.track.outside", outside.size()));
        outsideChip.setAccessibleText(tr("ade.track.outside.accessible", outside.size()));
        apply();
    }

    /**
     * Outside the task's menu, under its chip: a submenu per file (at most {@link #OUTSIDE_ROWS}), "path · why", whose
     * rows are Undo File and Keep. Undo File says why when it cannot put the file back ({@link
     * AdeOutsideTask#undoRefusal}). Tests read its rows.
     */
    ContextMenu outsideMenu() {
        ContextMenu menu = new ContextMenu();
        List<AdeOutsideTask.Item> items = outside;
        for (int i = 0; i < Math.min(items.size(), OUTSIDE_ROWS); i++) {
            AdeOutsideTask.Item item = items.get(i);
            Menu row = new Menu(tr("ade.outside.row", item.path(), item.why()));
            row.setMnemonicParsing(false);
            MenuItem undo = new MenuItem(tr("ade.outside.undo"));
            undo.setMnemonicParsing(false);
            undo.setOnAction(e -> outsideActions.undo(item));
            RowReasons.because(undo, AdeOutsideTask.undoRefusal(item));
            MenuItem keep = new MenuItem(tr("ade.outside.keep"));
            keep.setMnemonicParsing(false);
            keep.setOnAction(e -> outsideActions.keep(item));
            row.getItems().addAll(undo, keep);
            menu.getItems().add(row);
        }
        if (items.size() > OUTSIDE_ROWS) {
            menu.getItems()
                    .add(RowReasons.placeholder(new MenuItem(tr("ade.outside.more", items.size() - OUTSIDE_ROWS))));
        }
        return menu;
    }

    /**
     * Narrow ({@code true}): only the current step's chip shows (none while it is Working, which the state pill shows);
     * else every chip.
     */
    void setCompact(boolean narrow) {
        if (compact != narrow) {
            compact = narrow;
            apply();
        }
    }

    private void apply() {
        Step at = current;
        boolean any = at != null;
        setVisible(any && (!compact || at != Step.WORKING));
        setManaged(isVisible());
        for (Map.Entry<Step, Button> e : chips.entrySet()) {
            boolean on = any && (!compact || e.getKey() == at);
            e.getValue().setVisible(on);
            e.getValue().setManaged(on);
        }
        boolean warn = any && !compact && !outside.isEmpty();
        outsideChip.setVisible(warn);
        outsideChip.setManaged(warn);
    }

    /** Whether the header shows a track at all (a worktree session). */
    boolean wanted() {
        return current != null;
    }

    /** The track's width with every chip shown; 0 with no track. */
    double fullWidth() {
        if (current == null) {
            return 0;
        }
        List<Node> all = new ArrayList<>(chips.values());
        if (!outside.isEmpty()) {
            all.add(outsideChip);
        }
        return widthOf(all);
    }

    /** The track's width when compact: the current step's chip, or 0 while it is Working (the pill shows that). */
    double compactWidth() {
        Step at = current;
        if (at == null || at == Step.WORKING) {
            return 0;
        }
        return widthOf(List.of(chips.get(at)));
    }

    private double widthOf(List<? extends Node> shown) {
        double sum = snappedLeftInset() + snappedRightInset();
        for (Node n : shown) {
            sum += n.prefWidth(-1);
        }
        return sum + getSpacing() * Math.max(0, shown.size() - 1);
    }

    // --- tests ------------------------------------------------------------------------------------------------------

    /** The step shown, or null. */
    @Nullable
    Step step() {
        return current;
    }

    boolean compact() {
        return compact;
    }

    /** The chips shown now, by their words, in order. */
    List<String> shownWords() {
        List<String> out = new ArrayList<>();
        for (Button chip : chips.values()) {
            if (chip.isVisible() && isVisible()) {
                out.add(chip.getText());
            }
        }
        return out;
    }

    /** Step {@code step}'s chip (not {@link Step#WORKING}). */
    Button chip(Step step) {
        Button chip = chips.get(step);
        if (chip == null) {
            throw new IllegalArgumentException("no chip for " + step);
        }
        return chip;
    }

    /** Outside the task's chip. */
    Button outsideChip() {
        return outsideChip;
    }

    /** Outside the task's rows as last given. */
    List<AdeOutsideTask.Item> outside() {
        return outside;
    }

    /** Where {@code step}'s chip is on the track: done, on or todo. */
    String where(Step step) {
        List<String> classes = chip(step).getStyleClass();
        return classes.contains("ade-track-done") ? "done" : classes.contains("ade-track-on") ? "on" : "todo";
    }
}
