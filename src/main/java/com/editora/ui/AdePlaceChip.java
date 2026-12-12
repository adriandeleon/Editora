package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Side;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The composer's "where the session runs" chip (ADE vs Claude Code Desktop, G18; docs/ade-worktrees.md, "Where a new
 * session runs, in the composer"): shown only before a session's first prompt, in a Git project. It reads "Project
 * folder" or "New worktree from main"; its menu offers the two, then the project's branches to cut the worktree from,
 * the one checked out first, as the New session dialog's base list. After the first prompt the session's place moves
 * only by Hand off. FX thread.
 */
final class AdePlaceChip extends MenuButton {

    /**
     * Where a session that has not had its first prompt will run: in a new worktree or the project folder, with the
     * name typed in the New session dialog ("" from the first prompt) and the base ("" the branch checked out).
     */
    record Choice(boolean worktree, String name, String base) {
        /** The project folder. */
        static final Choice PROJECT = new Choice(false, "", "");

        /** As a project's sessions left the worktree row ({@link AdeWorktreeChoice#remembered}). */
        static Choice of(AdeWorktreeChoice.Remembered last) {
            return new Choice(last.worktree(), "", last.base() == null ? "" : last.base());
        }

        Choice inWorktreeFrom(String from) {
            return new Choice(true, name, from);
        }

        Choice inProject() {
            return new Choice(false, name, base);
        }
    }

    private final Consumer<Choice> onPick;
    private @Nullable Choice choice;
    private AdeWorktreeChoice.Branches branches = AdeWorktreeChoice.Branches.NONE;

    AdePlaceChip(Consumer<Choice> onPick) {
        this.onPick = onPick;
        getStyleClass().addAll("ade-composer-chip", "ade-composer-place");
        setMinWidth(USE_PREF_SIZE);
        setMaxWidth(UiZoom.px(240));
        setPopupSide(Side.TOP); // over the composer at the window's foot, as the mode and model chips
        setVisible(false);
        setManaged(false);
    }

    /** Shows {@code shown}, the branches known for its project; null hides the chip (the first prompt went). */
    void show(@Nullable Choice shown, AdeWorktreeChoice.Branches known) {
        this.choice = shown;
        this.branches = known;
        setVisible(shown != null);
        setManaged(shown != null);
        if (shown == null) {
            getItems().clear();
            return;
        }
        String text = label(shown, known);
        setText(text);
        ToggleGroup where = new ToggleGroup();
        RadioMenuItem project = new RadioMenuItem(tr("ade.place.project"));
        project.setToggleGroup(where);
        project.setSelected(!shown.worktree());
        project.setOnAction(e -> onPick.accept(shown.inProject()));
        RadioMenuItem tree = new RadioMenuItem(tr("ade.place.worktree"));
        tree.setToggleGroup(where);
        tree.setSelected(shown.worktree());
        tree.setOnAction(e -> onPick.accept(shown.inWorktreeFrom(shown.base())));
        MenuItem heading = com.editora.editor.RowReasons.placeholder(new MenuItem(tr("ade.place.baseHeading")));
        getItems().setAll(project, tree, new SeparatorMenuItem(), heading);
        ToggleGroup bases = new ToggleGroup();
        for (String b : baseRows(known)) {
            RadioMenuItem row = new RadioMenuItem(b.isEmpty() ? checkedOut(known) : b);
            row.setToggleGroup(bases);
            row.setSelected(shown.worktree() && b.equals(shown.base()));
            row.setOnAction(e -> onPick.accept(shown.inWorktreeFrom(b)));
            getItems().add(row);
        }
        String tip = tr("ade.place.tip", text);
        ControlNames.tip(this, tip);
        setAccessibleText(tr("ade.place.accessible", text));
        setAccessibleHelp(tip);
    }

    /** The bases offered: "" (the branch checked out) first, then the project's other local branches. Pure. */
    static List<String> baseRows(AdeWorktreeChoice.Branches known) {
        List<String> rows = new java.util.ArrayList<>();
        rows.add("");
        for (String b : known.local()) {
            if (!b.equals(known.current())) {
                rows.add(b);
            }
        }
        return rows;
    }

    /** What the chip says: "Project folder", or "New worktree from main". Pure but for the catalog. */
    static String label(Choice shown, AdeWorktreeChoice.Branches known) {
        if (!shown.worktree()) {
            return tr("ade.place.project");
        }
        String from = shown.base().isEmpty() ? known.current() : shown.base();
        return from.isEmpty() ? tr("ade.place.worktree") : tr("ade.place.worktreeFrom", from);
    }

    private static String checkedOut(AdeWorktreeChoice.Branches known) {
        return known.current().isEmpty()
                ? tr("ade.newSession.baseCurrent")
                : tr("ade.newSession.baseCheckedOut", known.current());
    }

    /** What the chip shows, or null while hidden (tests). */
    @Nullable
    Choice choice() {
        return choice;
    }

    /** The branches its menu lists (tests). */
    AdeWorktreeChoice.Branches branches() {
        return branches;
    }

    /** The menu's rows as shown (tests). */
    List<String> itemTexts() {
        return getItems().stream().map(MenuItem::getText).filter(t -> t != null).toList();
    }
}
