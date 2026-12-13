package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The one line over an ADE chat's transcript (docs/ade-sessions.md, "The session header"; item 5 of
 * docs/ade-ux-comparison-2026-12.md): the project, then the base branch → the worktree's branch and +N −M against
 * the base, a slot for the pull request's state, Review, and a menu with the ways back and Hand off. On a chat in its
 * project folder it shows the project and the branch checked out there. Clicking the branch copies its name; the
 * Branch menu opens the folder in the IDE.
 *
 * <p>The counts are read off the FX thread through the folder's own Git ({@link Host#changes}): when a chat is shown,
 * when its turn ends ({@link #refresh}), and once after files change ({@link #changedSoon}, which waits for a quiet
 * moment, so a burst of writes reads once). Never per transcript event. A read that answers for a chat no longer
 * shown is dropped. They are the Diff pane's Branch scope's numbers: a file whose text the base already has is left
 * out, so what a squash or cherry-pick took back is not counted again ({@link #countedFrom}).
 *
 * <p>When the header is narrow (a split view's side, a small window) it gives way in {@link #giveWay} order — the
 * merged note, the counts, the base, Review (into the Branch menu), the project — and the branch, its main fact,
 * shrinks last; the Branch menu always stays (docs/ade-sessions.md). FX thread.
 */
final class AdeSessionHeader extends HBox {

    /** How long {@link #changedSoon} waits for more changes before it reads the counts again. */
    static final Duration QUIET = Duration.millis(800);

    /** What the header needs from the window. */
    interface Host {
        /** The changes in {@code folder} against {@code base} (its uncommitted files too); {@code done} on FX. */
        void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done);

        /** The branch checked out at {@code folder}, read off the FX thread; {@code done} on FX ("" for none). */
        void branchOf(Path folder, Consumer<String> done);

        /** Runs the window's command {@code id} (Review, Open in IDE, a way back, Hand off). */
        void run(String id);

        /** Why command {@code id} cannot act now, or null: its row in the Branch menu is grayed with it (KBD-04). */
        default @Nullable String unavailable(String id) {
            return null;
        }

        /**
         * {@code shown}'s family of side sessions (docs/ade-side-sessions.md, "The sidebar"): the chat that started it
         * and the side sessions it started; {@link Family#NONE} for a chat with neither.
         */
        default Family family(SessionRecord shown) {
            return Family.NONE;
        }

        /** Shows chat {@code id}: a side session from the parent's menu, or the parent from a side session's link. */
        default void openChat(String id) {}

        /**
         * The branch link was clicked: {@code branch} goes on the clipboard, and the window says {@code said} (ADE UI/UX
         * review 2026-12-11, W17).
         */
        default void copy(String branch, String said) {
            ClipboardContent content = new ClipboardContent();
            content.putString(branch);
            Clipboard.getSystemClipboard().setContent(content);
        }

        /** Whether a check of the shown chat's pull request failed: the Branch menu then offers Fix Checks (W17). */
        default boolean checksFailing() {
            return false;
        }
    }

    /** A chat's family as its header shows it: its parent (null: a top chat) and its own side sessions. */
    record Family(@Nullable SessionRecord parent, List<SessionRecord> children) {
        static final Family NONE = new Family(null, List.of());
    }

    private final Host host;
    private final Label project = new Label();
    private final Label base = new Label();
    private final Label arrow = new Label("→");
    private final Hyperlink branch = new Hyperlink();
    private final Label counts = new Label();
    private final Label merged = new Label();
    /** A parent's side sessions: "⑂ Side sessions: 2 working, 1 done", a menu of them. */
    private final MenuButton sideSessions = new MenuButton();
    /** A side session's way back to the chat that started it. */
    private final Hyperlink parentLink = new Hyperlink();
    /** Where a compact pull-request state would go; empty while AdePrBanner, under the header, shows it. */
    private final HBox prSlot = new HBox();

    /** The shown transcript's chapters, a menu that jumps to one (docs/ade-transcript.md, "Chapters"). */
    private final AdeChaptersButton chapters = new AdeChaptersButton();

    private final Button review = new Button(tr("ade.header.review"));
    private final MenuButton more = new MenuButton(tr("ade.header.more"));
    /** Review in the Branch menu, shown while the header is too narrow for the button. */
    private final MenuItem reviewRow;
    /** Fix Checks in the Branch menu, shown while a check of the chat's pull request fails. */
    private final MenuItem fixChecksRow;

    /** What the header shows when there is room: set by {@link #show} and the reads, applied by {@link #fit}. */
    private boolean wantBase;

    private boolean wantCounts;
    private boolean wantMerged;
    private boolean wantReview;
    private boolean wantBranch;
    private boolean wantSideSessions;
    private boolean wantParent;
    /** How many of {@link #giveWay}'s groups the width leaves out. */
    private int givenWay;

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
        branch.setMinWidth(Hyperlink.USE_COMPUTED_SIZE); // an ellipsis at the least, never nothing
        // The branch copies its name: it opened an IDE window, which the Branch menu beside it does too (W17).
        branch.setOnAction(e -> {
            String name = branch.getText();
            if (!name.isEmpty()) {
                host.copy(name, tr("ade.header.branch.copied", name));
            }
        });
        counts.getStyleClass().add("ade-header-counts");
        counts.setMinWidth(Label.USE_PREF_SIZE);
        counts.setAccessibleRole(AccessibleRole.TEXT); // the header's accessible text says them too
        merged.getStyleClass().add("ade-header-went-back");
        merged.setMinWidth(Label.USE_PREF_SIZE);
        sideSessions.getStyleClass().addAll("flat", "ade-header-side-sessions");
        sideSessions.setMinWidth(MenuButton.USE_PREF_SIZE);
        parentLink.getStyleClass().add("ade-header-parent");
        parentLink.setMinWidth(Hyperlink.USE_PREF_SIZE);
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
        more.setOnShowing(e -> grayRows());
        reviewRow = item(tr("ade.header.review"), AdeSessions.SESSION_REVIEW);
        fixChecksRow = item(tr("ade.header.fixChecks"), AdeSessions.FIX_CHECKS);
        getChildren()
                .addAll(
                        project,
                        base,
                        arrow,
                        branch,
                        counts,
                        merged,
                        parentLink,
                        sideSessions,
                        grow,
                        prSlot,
                        chapters,
                        review,
                        more);
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 4, 12, 4, 12);
        quiet.setOnFinished(e -> refresh());
        show(null, null);
    }

    /** The Chapters button, which follows the transcript shown under the header. */
    AdeChaptersButton chapters() {
        return chapters;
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
            wantCounts = false;
        }
        if (shown == null) {
            apply();
            return;
        }
        boolean tree = inWorktree(shown);
        String projectName = projectName(shown);
        project.setText(projectName);
        // The extra folders too (G16): the agent works in them as well.
        ControlNames.tip(project, AdeSessionFolders.projectTip(shown));
        String baseName = shown.baseBranch() == null ? "" : shown.baseBranch();
        base.setText(baseName);
        wantBase = tree && !baseName.isEmpty();
        if (tree) {
            branch.setText(shown.branch() == null ? "" : shown.branch());
        } else if (!same) {
            branch.setText(""); // read off the FX thread below
        }
        ControlNames.tip(branch, tr("ade.header.branch.tip"));
        wantBranch = !branch.getText().isEmpty(); // a worktree whose branch is not known shows no empty link (ACC-01)
        SessionRecord.WayBack way = tree ? shown.wayBack() : null;
        merged.setText(
                way == null ? "" : tr("ade.header.merged." + way.name().toLowerCase(java.util.Locale.ROOT), baseName));
        wantMerged = way != null;
        wantReview = tree;
        showFamily(host.family(shown));
        rebuildMenu(shown, tree);
        speak();
        apply();
        if (!same) {
            refresh();
        }
    }

    /**
     * Shows {@code family}: a link back to the parent on a side session, and on a chat that started side sessions a
     * menu of them, its button saying how many work and how many are done.
     */
    private void showFamily(Family family) {
        SessionRecord parent = family.parent();
        wantParent = parent != null;
        if (parent != null) {
            String name = AdeSessionList.titleOf(parent);
            parentLink.setText(tr("ade.header.sideSessionOf", name));
            ControlNames.tip(parentLink, tr("ade.header.openParent", name));
            parentLink.setOnAction(e -> host.openChat(parent.id()));
        }
        List<SessionRecord> children = family.children();
        wantSideSessions = !children.isEmpty();
        sideSessions.getItems().clear();
        if (children.isEmpty()) {
            return;
        }
        String said = summary(children);
        sideSessions.setText(tr("ade.header.sideSessions.button", said));
        sideSessions.setAccessibleText(said);
        ControlNames.tip(sideSessions, said);
        for (SessionRecord child : children) {
            MenuItem row = new MenuItem(AdeSideNoteCard.glyph(child.status()) + "  " + AdeSessionList.titleOf(child));
            row.setOnAction(e -> host.openChat(child.id()));
            sideSessions.getItems().add(row);
        }
    }

    /** "Side sessions: 2 working, 1 done": how many of {@code children} work, wait on you, ended and failed. Pure. */
    static String summary(List<SessionRecord> children) {
        int working = 0;
        int waiting = 0;
        int done = 0;
        int failed = 0;
        for (SessionRecord c : children) {
            switch (c.status()) {
                case WORKING -> working++;
                case NEEDS_YOU -> waiting++;
                case FAILED -> failed++;
                case DONE, IDLE -> done++;
            }
        }
        List<String> parts = new java.util.ArrayList<>();
        if (working > 0) {
            parts.add(tr("ade.header.sideSessions.working", working));
        }
        if (waiting > 0) {
            parts.add(tr("ade.header.sideSessions.waiting", waiting));
        }
        if (done > 0) {
            parts.add(tr("ade.header.sideSessions.done", done));
        }
        if (failed > 0) {
            parts.add(tr("ade.header.sideSessions.failed", failed));
        }
        return tr("ade.header.sideSessions", String.join(", ", parts));
    }

    /**
     * The menu: Commit…, the ways back, Open PR… and (while a check fails) Fix Checks, then Hand off to the project
     * folder, on a worktree chat; Commit… and Hand off to a worktree else.
     */
    private void rebuildMenu(SessionRecord shown, boolean tree) {
        String baseName = shown.baseBranch() == null ? "" : shown.baseBranch();
        String branchName = shown.branch() == null ? "" : shown.branch();
        more.getItems().clear();
        if (tree) {
            more.getItems()
                    .addAll(
                            reviewRow,
                            item(tr("ade.header.commit"), AdeSessions.COMMIT),
                            item(tr("ade.header.merge", baseName), AdeSessions.MERGE),
                            item(tr("ade.header.cherryPick", baseName), AdeSessions.CHERRY_PICK),
                            item(tr("ade.header.push", branchName), AdeSessions.PUSH),
                            item(tr("ade.pr.openPr"), AdeSessions.OPEN_PR),
                            fixChecksRow,
                            new SeparatorMenuItem(),
                            item(tr("ade.header.handOffToProject"), AdeSessions.HAND_OFF_TO_PROJECT),
                            item(tr("ade.header.openWorktree"), AdeSessions.SESSION_OPEN_IN_IDE));
        } else {
            more.getItems()
                    .addAll(
                            item(tr("ade.header.commit"), AdeSessions.COMMIT),
                            new SeparatorMenuItem(),
                            item(tr("ade.header.handOffToWorktree"), AdeSessions.HAND_OFF_TO_WORKTREE),
                            item(tr("ade.header.openProject"), AdeSessions.SESSION_OPEN_IN_IDE));
        }
        // The session's folders and tools (G16, G17), on any session.
        more.getItems()
                .addAll(
                        new SeparatorMenuItem(),
                        item(tr("ade.header.addFolder"), AdeSessionFolders.ADD),
                        item(tr("ade.header.tools"), AdeMcpServers.COMMAND));
    }

    /**
     * Grays the Branch menu's rows that cannot act now, each saying why (KBD-04), and shows Fix Checks only while a
     * check fails: as the menu opens.
     */
    private void grayRows() {
        fixChecksRow.setVisible(host.checksFailing());
        for (MenuItem row : more.getItems()) {
            if (row.getUserData() instanceof String command) {
                RowReasons.set(row, host.unavailable(command));
            }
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
        GitService.ChangesBase from = countedFrom(shown);
        if (from != null) {
            host.changes(at, from, result -> finish.accept(() -> showCounts(result)));
        } else if (!inWorktree(shown)) {
            host.branchOf(
                    at,
                    name -> finish.accept(() -> {
                        branch.setText(name);
                        wantBranch = !name.isEmpty();
                        speak();
                        apply();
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
            wantCounts = false;
            speak();
            apply();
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
        wantCounts = true;
        speak();
        apply();
    }

    /**
     * What {@code r}'s counts are read against, as the Diff pane's Branch scope reads them: the commit where its branch
     * left the base, leaving out a file whose text the base's tip already has. After a squash or a cherry-pick the
     * branch's commits are still not in the base, though their changes are: those are not counted again (M6 smoke
     * S12). Null for a chat in its project folder or with no base. Pure.
     */
    static GitService.@Nullable ChangesBase countedFrom(SessionRecord r) {
        if (!inWorktree(r) || r.baseBranch() == null || r.baseBranch().isBlank()) {
            return null;
        }
        return new GitService.ChangesBase(r.baseBranch(), true, true);
    }

    /** The header's accessible text: where the chat works, and the counts once read (the counts take no focus). */
    private void speak() {
        SessionRecord shown = record;
        if (shown == null) {
            return;
        }
        String where = inWorktree(shown)
                ? tr("ade.header.accessible.worktree", project.getText(), base.getText(), branch.getText())
                : tr("ade.header.accessible.project", project.getText(), branch.getText());
        String said = counts.getAccessibleText();
        setAccessibleText(wantCounts && said != null && !said.isEmpty() ? AdeSessionList.joined(where, said) : where);
    }

    /**
     * What gives way first when the header is narrow, group by group: the merged note, the counts, the base with its
     * arrow, Review (it moves into the Branch menu), the project, then the side sessions' menu or the link to the
     * parent (docs/ade-side-sessions.md). The branch and the Branch menu stay.
     */
    private List<List<Node>> giveWay() { // Review is group REVIEW_GROUP
        return List.of(
                List.of(merged),
                List.of(counts),
                List.of(base, arrow),
                List.of(review),
                List.of(project),
                List.of(sideSessions, parentLink));
    }

    /** Review's place in {@link #giveWay}: once it gives way, its row shows in the Branch menu. */
    private static final int REVIEW_GROUP = 3;

    /** Shows each part the header wants and has room for. */
    private void apply() {
        List<List<Node>> order = giveWay();
        for (int i = 0; i < order.size(); i++) {
            for (Node n : order.get(i)) {
                boolean on = wants(n) && i >= givenWay;
                n.setVisible(on);
                n.setManaged(on);
            }
        }
        branch.setVisible(wantBranch);
        branch.setManaged(wantBranch);
        boolean pr = !prSlot.getChildren().isEmpty();
        prSlot.setVisible(pr);
        prSlot.setManaged(pr); // empty, it would still take a spacing
        reviewRow.setVisible(wantReview && givenWay > REVIEW_GROUP);
    }

    private boolean wants(Node n) {
        if (n == base || n == arrow) {
            return wantBase;
        }
        if (n == counts) {
            return wantCounts;
        }
        if (n == merged) {
            return wantMerged;
        }
        if (n == review) {
            return wantReview;
        }
        if (n == sideSessions) {
            return wantSideSessions;
        }
        if (n == parentLink) {
            return wantParent;
        }
        return n == project;
    }

    /** How many groups of {@link #giveWay} must give way for the rest to fit in {@code width}. */
    private int fit(double width) {
        List<List<Node>> order = giveWay();
        double room = width - snappedLeftInset() - snappedRightInset();
        int drop = 0;
        while (drop < order.size() && needs(order, drop) > room) {
            drop++;
        }
        return drop;
    }

    /** The width the parts the header wants take, all but the first {@code drop} groups of {@code order}. */
    private double needs(List<List<Node>> order, int drop) {
        double sum = 0;
        int parts = 0;
        for (int i = drop; i < order.size(); i++) {
            for (Node n : order.get(i)) {
                if (wants(n)) {
                    sum += n.prefWidth(-1);
                    parts++;
                }
            }
        }
        if (wantBranch) {
            sum += branch.prefWidth(-1);
            parts++;
        }
        sum += more.prefWidth(-1);
        parts += 2; // the Branch menu, and the spacer before it, which takes a spacing too
        if (!prSlot.getChildren().isEmpty()) {
            sum += prSlot.prefWidth(-1);
            parts++;
        }
        return sum + getSpacing() * Math.max(0, parts - 1);
    }

    @Override
    protected void layoutChildren() {
        int drop = fit(getWidth());
        if (drop != givenWay) {
            givenWay = drop;
            apply();
        }
        super.layoutChildren();
    }

    @Override
    protected double computeMinWidth(double height) {
        // The branch at its ellipsis, the spacer and the Branch menu: everything else gives way, so a narrow side
        // never clips.
        return snappedLeftInset()
                + (wantBranch ? branch.minWidth(-1) + getSpacing() : 0)
                + getSpacing()
                + more.prefWidth(-1)
                + snappedRightInset();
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
        return wantBase ? base.getText() : "";
    }

    String branchText() {
        return wantBranch ? branch.getText() : "";
    }

    Hyperlink branchLink() {
        return branch;
    }

    String countsText() {
        return wantCounts ? counts.getText() : "";
    }

    String mergedText() {
        return wantMerged ? merged.getText() : "";
    }

    /** How many groups give way at the header's width now (tests). */
    int givenWay() {
        return givenWay;
    }

    MenuItem reviewRow() {
        return reviewRow;
    }

    Label countsLabel() {
        return counts;
    }

    Button reviewButton() {
        return review;
    }

    MenuButton sideSessionsMenu() {
        return sideSessions;
    }

    Hyperlink parentLink() {
        return parentLink;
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
