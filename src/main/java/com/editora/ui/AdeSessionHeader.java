package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.git.GitChanges;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The one line over an ADE chat's transcript (docs/ade-sessions.md, "The session header"; item 5 of
 * docs/ade-ux-comparison-2026-12.md): the project, then the base branch → the worktree's branch and +N −M against
 * the base, a slot for the pull request's state, Review, and a menu with the ways back and Hand off. On a chat in its
 * project folder it shows the project and the branch checked out there. Clicking the branch opens that folder in the
 * IDE.
 *
 * <p>The counts are read off the FX thread through the folder's own Git ({@link Host#changes}): when a chat is shown,
 * when its turn ends ({@link #refresh}), and once after files change ({@link #changedSoon}, which waits for a quiet
 * moment, so a burst of writes reads once). Never per transcript event. A read that answers for a chat no longer
 * shown is dropped. FX thread.
 */
final class AdeSessionHeader extends HBox {

    /** How long {@link #changedSoon} waits for more changes before it reads the counts again. */
    static final Duration QUIET = Duration.millis(800);

    /** What the header needs from the window. */
    interface Host {
        /** The changes in {@code folder} since it left {@code base} (its uncommitted files too); {@code done} on FX. */
        void changes(Path folder, String base, Consumer<GitChanges.Result> done);

        /** The branch checked out at {@code folder}, read off the FX thread; {@code done} on FX ("" for none). */
        void branchOf(Path folder, Consumer<String> done);

        /** Runs the window's command {@code id} (Review, Open in IDE, a way back, Hand off). */
        void run(String id);
    }

    private final Host host;
    private final Label project = new Label();
    private final Label base = new Label();
    private final Label arrow = new Label("→");
    private final Hyperlink branch = new Hyperlink();
    private final Label counts = new Label();
    private final Label merged = new Label();
    /** Where a compact pull-request state would go; empty while AdePrBanner, under the header, shows it. */
    private final HBox prSlot = new HBox();

    private final Button review = new Button(tr("ade.header.review"));
    private final MenuButton more = new MenuButton(tr("ade.header.more"));

    private @Nullable SessionRecord record;
    private @Nullable Path folder;
    /** Bumped on every {@link #show} and read: an answer for an earlier one is dropped. */
    private int generation;

    private boolean reading;
    private boolean readAgain;
    private final PauseTransition quiet = new PauseTransition(QUIET);
    /** Reads made (tests). */
    private int reads;

    AdeSessionHeader(Host host) {
        this.host = host;
        getStyleClass().add("ade-session-header");
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.header.accessible"));
        project.getStyleClass().add("ade-header-project");
        project.setMinWidth(Label.USE_PREF_SIZE);
        base.getStyleClass().add("ade-header-base");
        base.setMinWidth(0);
        arrow.getStyleClass().add("ade-header-arrow");
        arrow.setMinWidth(Label.USE_PREF_SIZE);
        branch.getStyleClass().add("ade-header-branch");
        branch.setMinWidth(0);
        branch.setOnAction(e -> host.run(AdeSessions.SESSION_OPEN_IN_IDE));
        counts.getStyleClass().add("ade-header-counts");
        counts.setMinWidth(Label.USE_PREF_SIZE);
        counts.setFocusTraversable(true); // read by a screen reader as it is reached
        counts.setAccessibleRole(AccessibleRole.TEXT);
        merged.getStyleClass().add("ade-header-merge-complete");
        merged.setMinWidth(Label.USE_PREF_SIZE);
        prSlot.getStyleClass().add("ade-header-pr");
        prSlot.setAlignment(Pos.CENTER_LEFT);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        review.getStyleClass().add("flat");
        review.setMinWidth(Button.USE_PREF_SIZE); // the names shrink, never the buttons
        ControlNames.tip(review, tr("ade.header.review.tip"));
        review.setOnAction(e -> host.run(AdeSessions.SESSION_REVIEW));
        more.getStyleClass().add("flat");
        more.setMinWidth(MenuButton.USE_PREF_SIZE);
        ControlNames.tip(more, tr("ade.header.more.tip"));
        more.setAccessibleText(tr("ade.header.more.tip"));
        getChildren().addAll(project, base, arrow, branch, counts, merged, grow, prSlot, review, more);
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 4, 12, 4, 12);
        quiet.setOnFinished(e -> refresh());
        show(null, null);
    }

    /**
     * Shows {@code shown}, a chat working in {@code at} (its worktree, else its project folder); null hides the
     * header. The same chat again only updates its names (a record change from the catalog) and reads nothing.
     */
    void show(@Nullable SessionRecord shown, @Nullable Path at) {
        SessionRecord was = record;
        boolean same = shown != null
                && was != null
                && shown.id().equals(was.id())
                && java.util.Objects.equals(at, folder)
                && java.util.Objects.equals(shown.worktreeFolder(), was.worktreeFolder())
                && java.util.Objects.equals(shown.baseBranch(), was.baseBranch());
        record = shown;
        folder = at;
        boolean on = shown != null;
        setVisible(on);
        setManaged(on);
        if (!same) {
            generation++;
            quiet.stop();
            readAgain = false;
            counts.setText("");
            counts.setVisible(false);
            counts.setManaged(false);
        }
        if (shown == null) {
            return;
        }
        boolean tree = inWorktree(shown);
        String projectName = projectName(shown);
        project.setText(projectName);
        ControlNames.tip(
                project, shown.projectFolder().isBlank() ? tr("ade.sessions.noProject") : shown.projectFolder());
        String baseName = shown.baseBranch() == null ? "" : shown.baseBranch();
        base.setText(baseName);
        base.setVisible(tree && !baseName.isEmpty());
        base.setManaged(base.isVisible());
        arrow.setVisible(base.isVisible());
        arrow.setManaged(arrow.isVisible());
        if (tree) {
            branch.setText(shown.branch() == null ? "" : shown.branch());
        } else if (!same) {
            branch.setText(""); // read off the FX thread below
        }
        ControlNames.tip(branch, tr(tree ? "ade.header.branch.tip" : "ade.header.projectBranch.tip"));
        branch.setVisible(!branch.getText().isEmpty() || tree);
        branch.setManaged(branch.isVisible());
        SessionRecord.WayBack way = tree ? shown.wayBack() : null;
        merged.setText(
                way == null ? "" : tr("ade.header.merged." + way.name().toLowerCase(java.util.Locale.ROOT), baseName));
        merged.setVisible(way != null);
        merged.setManaged(way != null);
        review.setVisible(tree);
        review.setManaged(tree);
        rebuildMenu(shown, tree);
        setAccessibleText(
                tree
                        ? tr("ade.header.accessible.worktree", projectName, baseName, branch.getText())
                        : tr("ade.header.accessible.project", projectName, branch.getText()));
        if (!same) {
            refresh();
        }
    }

    /** The menu: the ways back and Hand off to the project folder on a worktree chat; Hand off to a worktree else. */
    private void rebuildMenu(SessionRecord shown, boolean tree) {
        String baseName = shown.baseBranch() == null ? "" : shown.baseBranch();
        String branchName = shown.branch() == null ? "" : shown.branch();
        more.getItems().clear();
        if (tree) {
            more.getItems()
                    .addAll(
                            item(tr("ade.header.merge", baseName), AdeSessions.MERGE),
                            item(tr("ade.header.cherryPick", baseName), AdeSessions.CHERRY_PICK),
                            item(tr("ade.header.push", branchName), AdeSessions.PUSH),
                            new SeparatorMenuItem(),
                            item(tr("ade.header.handOffToProject"), AdeSessions.HAND_OFF_TO_PROJECT),
                            item(tr("ade.header.openWorktree"), AdeSessions.SESSION_OPEN_IN_IDE));
        } else {
            more.getItems()
                    .addAll(
                            item(tr("ade.header.handOffToWorktree"), AdeSessions.HAND_OFF_TO_WORKTREE),
                            item(tr("ade.header.openProject"), AdeSessions.SESSION_OPEN_IN_IDE));
        }
    }

    private MenuItem item(String text, String command) {
        MenuItem item = MenuChords.tag(new MenuItem(text), command);
        item.setUserData(command);
        item.setOnAction(e -> host.run(command));
        return item;
    }

    /**
     * Reads the counts (a worktree chat) or the branch (a chat in its project folder) again, off the FX thread. A read
     * asked while one runs is made once, after it.
     */
    void refresh() {
        quiet.stop();
        SessionRecord shown = record;
        Path at = folder;
        if (shown == null || at == null) {
            return;
        }
        if (reading) {
            readAgain = true;
            return;
        }
        reading = true;
        reads++;
        int asked = ++generation;
        Consumer<Runnable> finish = apply -> {
            reading = false;
            if (asked == generation) {
                apply.run();
            }
            if (readAgain && record != null) {
                readAgain = false;
                refresh();
            }
        };
        if (inWorktree(shown)
                && shown.baseBranch() != null
                && !shown.baseBranch().isBlank()) {
            host.changes(at, shown.baseBranch(), result -> finish.accept(() -> showCounts(result)));
        } else if (!inWorktree(shown)) {
            host.branchOf(
                    at,
                    name -> finish.accept(() -> {
                        branch.setText(name);
                        branch.setVisible(!name.isEmpty());
                        branch.setManaged(branch.isVisible());
                        setAccessibleText(tr("ade.header.accessible.project", project.getText(), name));
                    }));
        } else {
            reading = false;
        }
    }

    /**
     * Files changed: the counts are read again {@link #QUIET} after the first change; changes until then join that
     * read, so a burst reads once and a long run of writes reads at most once per {@code QUIET}.
     */
    void changedSoon() {
        if (record != null && inWorktree(record) && quiet.getStatus() != javafx.animation.Animation.Status.RUNNING) {
            quiet.playFromStart();
        }
    }

    private void showCounts(GitChanges.Result result) {
        if (!result.ok()) {
            counts.setText("");
            counts.setVisible(false);
            counts.setManaged(false);
            return;
        }
        int added = 0;
        int removed = 0;
        for (GitChanges.FileDiff f : result.files()) {
            added += f.added();
            removed += f.removed();
        }
        String text = counts(added, removed, result.truncated());
        counts.setText(text);
        String spoken = tr(
                "ade.header.counts.accessible", added, removed, result.files().size());
        counts.setAccessibleText(spoken);
        ControlNames.tip(counts, spoken);
        counts.setVisible(true);
        counts.setManaged(true);
    }

    /** "+12 −3"; a diff cut short says so with a "+" after each count ("+12+ −3+"). Pure. */
    static String counts(int added, int removed, boolean truncated) {
        String more = truncated ? "+" : "";
        return "+" + added + more + " −" + removed + more;
    }

    /** Whether {@code r} works in a worktree of its own. Pure. */
    static boolean inWorktree(SessionRecord r) {
        return r.worktreeFolder() != null && !r.worktreeFolder().isBlank();
    }

    /** The project's folder name, or "No project". Pure. */
    static String projectName(SessionRecord r) {
        String p = r.projectFolder();
        if (p.isBlank()) {
            return tr("ade.sessions.noProject");
        }
        try {
            Path name = Path.of(p).getFileName();
            return name == null ? p : name.toString();
        } catch (RuntimeException e) {
            return p;
        }
    }

    /** Where a compact pull-request state would go (empty: the banner under the header shows the state). */
    HBox prSlot() {
        return prSlot;
    }

    // --- tests ------------------------------------------------------------------------------------------------------

    String projectText() {
        return project.getText();
    }

    String baseText() {
        return base.isVisible() ? base.getText() : "";
    }

    String branchText() {
        return branch.isVisible() ? branch.getText() : "";
    }

    Hyperlink branchLink() {
        return branch;
    }

    String countsText() {
        return counts.isVisible() ? counts.getText() : "";
    }

    String mergedText() {
        return merged.isVisible() ? merged.getText() : "";
    }

    Button reviewButton() {
        return review;
    }

    MenuButton menu() {
        return more;
    }

    int reads() {
        return reads;
    }

    /** No read running, waiting or asked for again (tests): the reads counted are all there will be. */
    boolean idle() {
        return !reading && !readAgain && quiet.getStatus() != javafx.animation.Animation.Status.RUNNING;
    }
}
