package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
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
 * and the base, a list of the project's branches; under them, the name the branch will get. Shown only for a folder in a Git repository; set from what the project's last session chose, so the
 * choice is remembered per project with no store of its own. The New session dialog holds one; the composer can hold
 * the same control. FX thread.
 */
final class AdeWorktreeChoice {

    /**
     * What a project's sessions chose last: a worktree or not, and the base it was cut from (null: current); with the
     * branch prefix a new worktree gets now (the ADE's setting, G14), which the row shows before the name.
     */
    record Remembered(boolean worktree, @Nullable String base, String prefix) {
        /** A project with no session yet: a worktree, from the current branch. */
        static final Remembered DEFAULT = new Remembered(true, null);

        /** On the default prefix, {@code agent/}. */
        Remembered(boolean worktree, @Nullable String base) {
            this(worktree, base, AgentWorktrees.BRANCH_PREFIX);
        }

        /** The same, on the branch prefix {@code next}. */
        Remembered withPrefix(String next) {
            return new Remembered(worktree, base, next);
        }
    }

    /**
     * A project's branches, read off the FX thread for the base's list: the one checked out ("" when HEAD is detached
     * or not known) and the local ones, sorted; {@code commits} false for a repository with no commit yet ({@code git
     * init} and nothing committed), which no worktree can be cut from. Not known: true, as the worktree's own check
     * says so when it is made.
     */
    record Branches(String current, List<String> local, boolean commits) {
        static final Branches NONE = new Branches("", List.of());

        Branches(String current, List<String> local) {
            this(current, local, true);
        }
    }

    /** Reads a project's branches (tests: answers at once, or never). Any thread; blocking. */
    static volatile Function<Path, Branches> readBranches = AdeWorktreeChoice::branchesOf;

    /** The switch: on for a worktree of its own. */
    final SettingSwitch worktree = new SettingSwitch();

    /** The branch name after the prefix ({@code agent/}); blank: named from the first prompt. */
    final TextField branch = new TextField();

    /**
     * The branch (or commit) the worktree is cut from: an editable list of the project's local branches, the one
     * checked out first, named "main (checked out)" (ADE UI/UX review 2026-12-11, W18). Its text blank (that first
     * row): the branch the project has checked out when the session starts.
     */
    final ComboBox<String> base = new ComboBox<>();

    /** The control: the switch, the name and the base in one row. */
    final HBox row;

    /**
     * The name the branch will get, under the row while the switch is on: what was typed, else the one made from the
     * first prompt (W11). Placeholders in the fields were cut to "Optional: named fron…" at the dialog's width (M6
     * Windows smoke W2), so the name is said here in full.
     */
    final Label hint = new Label();

    private final Function<Path, Remembered> remembered;
    /** The label before the name: the branch prefix a new worktree gets. */
    private final Label prefix = new Label(AgentWorktrees.BRANCH_PREFIX);
    /** The branch prefix in force, as {@link #remembered} last said it. */
    private String prefixText = AgentWorktrees.BRANCH_PREFIX;

    private @Nullable Path folder;
    /** The first prompt, as typed so far: what an empty name is made from. */
    private String task = "";
    /** The project's branches, once read: the base's list, and the names a new branch must not take. */
    private Branches branches = Branches.NONE;
    /** The branch reads asked so far; a late answer for an earlier folder is dropped. FX thread. */
    private int reads;

    /** @param remembered what the sessions of a project chose last ({@link #remembered(List, Path)}) */
    AdeWorktreeChoice(Function<Path, Remembered> remembered) {
        this.remembered = remembered;
        worktree.setSelected(true);
        worktree.setAccessibleText(tr("ade.newSession.worktree"));
        branch.setAccessibleText(tr("ade.newSession.branch"));
        branch.disableProperty().bind(worktree.selectedProperty().not());
        branch.textProperty().addListener((o, was, now) -> named());
        base.setEditable(true);
        // A row picked is the text: the skin does this once shown, and the request reads the text, never the value.
        base.valueProperty().addListener((o, was, now) -> base.getEditor().setText(now == null ? "" : now));
        base.setAccessibleText(tr("ade.newSession.base"));
        base.disableProperty().bind(worktree.selectedProperty().not());
        base.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(@Nullable String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : baseLabel(item));
            }
        });
        UiZoom.prefWidth(base, 170);
        prefix.managedProperty().bind(prefix.textProperty().isNotEmpty()); // an empty prefix leaves no gap
        prefix.visibleProperty().bind(prefix.managedProperty());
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
        showBranches(Branches.NONE);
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
            prefixText = last.prefix();
            prefix.setText(prefixText);
            worktree.setSelected(last.worktree());
            base.getEditor().setText(last.base() == null ? "" : last.base());
            showBranches(Branches.NONE);
            readBranchesOf(next);
        }
    }

    /** The first prompt changed: the name the branch will get, when none is typed, follows it. */
    void task(@Nullable String prompt) {
        task = prompt == null ? "" : prompt.strip();
        named();
    }

    /**
     * Reads {@code at}'s branches off the FX thread, then lists them in the base's box and names the branch checked out.
     * A read for a folder no longer chosen is dropped.
     */
    private void readBranchesOf(Path at) {
        int asked = ++reads;
        Function<Path, Branches> how = readBranches;
        java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> how.apply(at), com.editora.process.BlockingTasks.named("ade-new-session-branches"))
                .exceptionally(failure -> Branches.NONE)
                .thenAccept(found -> javafx.application.Platform.runLater(() -> {
                    if (asked == reads && at.equals(folder)) {
                        showBranches(found == null ? Branches.NONE : found);
                    }
                }));
    }

    /** Lists {@code found} in the base's box: "" (the branch checked out) first, then the others. FX thread. */
    void showBranches(Branches found) {
        branches = found;
        String typed = base.getEditor().getText();
        List<String> items = new java.util.ArrayList<>();
        items.add("");
        for (String b : found.local()) {
            if (!b.equals(found.current())) {
                items.add(b);
            }
        }
        base.getItems().setAll(items);
        base.getEditor().setText(typed); // a new list must not take what was typed
        base.setPromptText(checkedOut());
        base.setAccessibleHelp(tr("ade.newSession.baseHelp", checkedOut()));
        named();
    }

    /** How the base's box names {@code item}: the branch checked out for "", else the branch. */
    private String baseLabel(String item) {
        return item.isEmpty() ? checkedOut() : item;
    }

    /** "main (checked out)"; "The branch checked out" while it is not known (or HEAD is detached). */
    private String checkedOut() {
        String current = branches.current();
        return current.isEmpty() ? tr("ade.newSession.baseCurrent") : tr("ade.newSession.baseCheckedOut", current);
    }

    /** Says the name the branch will get: the one typed, else the first free one made from the first prompt. */
    private void named() {
        String typed = branchName();
        String name;
        if (!typed.isEmpty()) {
            name = prefixText + AgentWorktrees.typed(typed);
            hint.setText(tr("ade.newSession.branchTyped", name));
        } else {
            java.util.Set<String> taken = new java.util.HashSet<>(branches.local());
            name = AgentWorktrees.placeNamed(
                            Path.of("repo"), AgentWorktrees.name(task), prefixText, p -> taken.contains(p.branch()))
                    .branch();
            // No first prompt yet: the worktree waits for the one sent from the composer, and is named from it (G18).
            hint.setText(
                    task.isEmpty() ? tr("ade.newSession.branchLater") : tr("ade.newSession.branchFromPrompt", name));
        }
        branch.setPromptText(name.substring(prefixText.length()));
        branch.setAccessibleHelp(hint.getText());
    }

    /** {@code at}'s branch checked out and its local branches, sorted; {@link Branches#NONE} when git cannot say. */
    static Branches branchesOf(Path at) {
        AdeWorktrees.Git git = AdeWorktrees.SYSTEM;
        com.editora.process.ProcessRunner.Result head = git.run(at, false, "symbolic-ref", "--short", "-q", "HEAD");
        List<String> local = new java.util.ArrayList<>(AdeWorktrees.localBranches(git, at));
        java.util.Collections.sort(local);
        // An unborn HEAD names its branch ("master") but has no commit: a worktree cut from it fails (unborn repo).
        boolean commits = !head.ok()
                || git.run(at, false, "rev-parse", "--verify", "--quiet", "HEAD^{commit}")
                        .ok();
        return new Branches(head.ok() ? head.out().strip() : "", List.copyOf(local), commits);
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

    /** The base typed or picked, stripped; "" for the branch the project has checked out. */
    String baseBranch() {
        String text = base.getEditor().getText();
        return text == null ? "" : text.strip();
    }

    /** The name the branch will get, as said under the row (tests). */
    String hintText() {
        return hint.getText();
    }

    /**
     * What {@code project}'s sessions chose last: the newest one's worktree (it had one, or its branch was kept) and
     * base; {@link Remembered#DEFAULT} for a project with none. A session that never had a first prompt does not count
     * ({@link #neverPrompted}). Pure.
     */
    static Remembered remembered(List<SessionRecord> records, Path project) {
        String key = project.toAbsolutePath().normalize().toString();
        SessionRecord newest = null;
        for (SessionRecord r : records) {
            if (!sameFolder(r.projectFolder(), key) || neverPrompted(r)) {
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

    /**
     * Whether {@code r} never had a first prompt: no title, no agent session, no worktree or branch. Where such a
     * session runs is still a choice in its composer (G18), so it says nothing of what the project's sessions chose.
     */
    static boolean neverPrompted(SessionRecord r) {
        return r.title().isBlank()
                && r.acpSessionId() == null
                && !notBlank(r.worktreeFolder())
                && !notBlank(r.branch());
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
