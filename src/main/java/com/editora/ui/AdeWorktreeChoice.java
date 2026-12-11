package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Where a new session runs (decision 3 of docs/ade-plan.md, docs/ade-worktrees.md): in the project folder, or in a
 * worktree of its own on {@code agent/<name>}, cut from a base branch. A switch (on: New worktree), the branch name
 * and the base. Shown only for a folder in a Git repository; set from what the project's last session chose, so the
 * choice is remembered per project with no store of its own. The New session dialog holds one; the composer can hold
 * the same control. FX thread.
 */
final class AdeWorktreeChoice {

    /** What a project's sessions chose last: a worktree or not, and the base it was cut from (null: current). */
    record Remembered(boolean worktree, @Nullable String base) {
        /** A project with no session yet: a worktree, from the current branch. */
        static final Remembered DEFAULT = new Remembered(true, null);
    }

    /** The switch: on for a worktree of its own. */
    final SettingSwitch worktree = new SettingSwitch();

    /** The branch name after {@code agent/}; blank: named from the first prompt. */
    final TextField branch = new TextField();

    /** The branch (or commit) the worktree is cut from; blank: the branch the project has checked out. */
    final TextField base = new TextField();

    /** The control: the switch, the name and the base in one row. */
    final HBox row;

    /**
     * What an empty name and base mean, under the row while the switch is on. Placeholders in the fields were cut to
     * "Optional: named fron…" and "The branc…" at the dialog's width (M6 Windows smoke W2).
     */
    final Label hint = new Label(tr("ade.newSession.worktreeHint"));

    private final Function<Path, Remembered> remembered;
    private @Nullable Path folder;

    /** @param remembered what the sessions of a project chose last ({@link #remembered(List, Path)}) */
    AdeWorktreeChoice(Function<Path, Remembered> remembered) {
        this.remembered = remembered;
        worktree.setSelected(true);
        worktree.setAccessibleText(tr("ade.newSession.worktree"));
        branch.setAccessibleText(tr("ade.newSession.branch"));
        branch.setAccessibleHelp(tr("ade.newSession.worktreeHint"));
        branch.disableProperty().bind(worktree.selectedProperty().not());
        base.setAccessibleText(tr("ade.newSession.base"));
        base.setAccessibleHelp(tr("ade.newSession.worktreeHint"));
        base.disableProperty().bind(worktree.selectedProperty().not());
        UiZoom.prefWidth(base, 120);
        Label prefix = new Label(AgentWorktrees.BRANCH_PREFIX);
        Label from = new Label(tr("ade.newSession.from"));
        from.setLabelFor(base);
        // A narrow row shrinks the text fields, never these two: an HBox takes width from its labels first, which
        // drew "agent/" as "a…" and "from" as "…" at the dialog's own width.
        prefix.setMinWidth(Region.USE_PREF_SIZE);
        from.setMinWidth(Region.USE_PREF_SIZE);
        row = UiZoom.spacing(new HBox(worktree, prefix, branch, from, base), 6);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(branch, Priority.ALWAYS);
        hint.getStyleClass().add("ade-placeholder");
        hint.setWrapText(true);
        hint.visibleProperty().bind(row.visibleProperty().and(worktree.selectedProperty()));
        hint.managedProperty().bind(hint.visibleProperty());
    }

    /**
     * The folder the session would run in changed: the control shows only for a folder in a Git repository, set as
     * that project's last session left it. The same folder again changes nothing (what was typed stays).
     */
    void folder(@Nullable Path next) {
        folder(next, AdeWorktrees.inGitRepo(next));
    }

    /** {@link #folder(Path)} with whether {@code next} is in a Git repository known: read off the FX thread (L9). */
    void folder(@Nullable Path next, boolean git) {
        row.setVisible(git);
        row.setManaged(git);
        if (next == null || next.equals(folder)) {
            return;
        }
        folder = next;
        if (git) {
            Remembered last = remembered.apply(next);
            worktree.setSelected(last.worktree());
            base.setText(last.base() == null ? "" : last.base());
        }
    }

    /** Whether the session gets a worktree: a folder in a Git repository, with the switch on. */
    boolean wanted(@Nullable Path in) {
        return wanted(in, in != null && AdeWorktrees.inGitRepo(in));
    }

    /** {@link #wanted(Path)} with whether {@code in} is in a Git repository known (L9). */
    boolean wanted(@Nullable Path in, boolean git) {
        return in != null && git && worktree.isSelected();
    }

    /** The branch name typed, stripped; "" for one from the first prompt. */
    String branchName() {
        return branch.getText() == null ? "" : branch.getText().strip();
    }

    /** The base typed, stripped; "" for the branch the project has checked out. */
    String baseBranch() {
        return base.getText() == null ? "" : base.getText().strip();
    }

    /**
     * What {@code project}'s sessions chose last: the newest one's worktree (it had one, or its branch was kept) and
     * base; {@link Remembered#DEFAULT} for a project with none. Pure.
     */
    static Remembered remembered(List<SessionRecord> records, Path project) {
        String key = project.toAbsolutePath().normalize().toString();
        SessionRecord newest = null;
        for (SessionRecord r : records) {
            if (!sameFolder(r.projectFolder(), key)) {
                continue;
            }
            if (newest == null || r.createdAt() > newest.createdAt()) {
                newest = r;
            }
        }
        if (newest == null) {
            return Remembered.DEFAULT;
        }
        boolean had = notBlank(newest.worktreeFolder()) || notBlank(newest.branch());
        // Only a base the user typed: a blank one resolved to the branch checked out then, which is not what the
        // next session should be cut from once the project is on another branch (ADE review round 2, W5).
        return new Remembered(
                had, had && newest.baseTyped() && notBlank(newest.baseBranch()) ? newest.baseBranch() : null);
    }

    private static boolean sameFolder(@Nullable String folder, String key) {
        if (folder == null || folder.isBlank()) {
            return false;
        }
        try {
            return Path.of(folder).toAbsolutePath().normalize().toString().equals(key);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean notBlank(@Nullable String s) {
        return s != null && !s.isBlank();
    }
}
