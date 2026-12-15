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
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import com.editora.agent.AcpAgentRegistry;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.PressableLabel;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The session header (P9 of docs/ade-redesign-proposals-2026-12-12.md, "One header, not three rows of chrome"): the one
 * place for the session shown, one row over its transcript. From the left: the session's <b>title</b>, which a click,
 * F2 or Enter turns into a field (Enter saves through the window's rename, Esc cancels); a <b>breadcrumb chip</b>,
 * "project · branch ← base", whose menu holds the branch's actions (Copy Branch Name, Commit, the ways back, Open PR,
 * Fix Checks, Hand off, Open in IDE) and whose tooltip says where the session works ("Worktree on agent/x, cut from
 * main."); a note once the branch went back; the side sessions' menu or the link to the parent; the <b>state pill</b>
 * ({@link AdeStatePill}: Working and the turn's time, Needs you, Done, Failed, Idle); the Claude plan's <b>usage
 * ring</b> ({@link AdeUsageRing}) on a session that bills the plan; <b>Review</b> with the number of files changed
 * against the base; and <b>⋯</b>, which holds every action of the header (Rename, Review, the Branch menu, the
 * transcript's Chapters, the side sessions, Add Folder, Tools). On a session in its project folder the chip shows the
 * project and the branch checked out there, and Review does not show.
 *
 * <p>The counts are read off the FX thread through the folder's own Git ({@link Host#changes}): when a session is
 * shown, when its turn ends ({@link #refresh}), and once after files change ({@link #changedSoon}, which waits for a
 * quiet moment, so a burst of writes reads once). Never per transcript event. A read that answers for a session no
 * longer shown is dropped. They are the Diff pane's Branch scope's numbers: a file whose text the base already has is
 * left out, so what a squash or cherry-pick took back is not counted again ({@link #countedFrom}). Review's badge is
 * their number of files; the +N −M are in Review's tooltip and the header's accessible text.
 *
 * <p>The title wins the width: it keeps {@link #TITLE_SHARE} of the row (its whole text, when that is shorter) before
 * the breadcrumb gets any. The breadcrumb shrinks first ({@link #crumbFits}): its branch is cut in the middle, then
 * "← base" goes, then the project. When the header is narrower still it gives way in {@link #giveWay} order — the
 * merged note, the usage ring, the side sessions, Review (still in ⋯); the state pill and ⋯ always stay. FX thread.
 */
final class AdeSessionHeader extends HBox {

    /** How long {@link #changedSoon} waits for more changes before it reads the counts again. */
    static final Duration QUIET = Duration.millis(800);

    /** The share of the row the title keeps (or its whole text, when shorter) before the breadcrumb gets any. */
    static final double TITLE_SHARE = 0.4;

    /** The fewest characters of a branch the breadcrumb keeps when it cuts it in the middle. */
    static final int BRANCH_KEPT = 12;

    /** What the header needs from the window. */
    interface Host {
        /** The changes in {@code folder} against {@code base} (its uncommitted files too); {@code done} on FX. */
        void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done);

        /** The branch checked out at {@code folder}, read off the FX thread; {@code done} on FX ("" for none). */
        void branchOf(Path folder, Consumer<String> done);

        /** Runs the window's command {@code id} (Review, Open in IDE, a way back, Hand off). */
        void run(String id);

        /** Why command {@code id} cannot act now, or null: its row in the header's menus is grayed with it (KBD-04). */
        default @Nullable String unavailable(String id) {
            return null;
        }

        /**
         * {@code shown}'s family of side sessions (docs/ade-side-sessions.md, "The sidebar"): the session that started
         * it and the side sessions it started; {@link Family#NONE} for a session with neither.
         */
        default Family family(SessionRecord shown) {
            return Family.NONE;
        }

        /** Shows session {@code id}: a side session from the parent's menu, or the parent from a side session's link. */
        default void openChat(String id) {}

        /**
         * Copy Branch Name was chosen: {@code branch} goes on the clipboard, and the window says {@code said} (ADE UI/UX
         * review 2026-12-11, W17).
         */
        default void copy(String branch, String said) {
            ClipboardContent content = new ClipboardContent();
            content.putString(branch);
            Clipboard.getSystemClipboard().setContent(content);
        }

        /** Whether a check of the shown session's pull request failed: the Branch menu then offers Fix Checks (W17). */
        default boolean checksFailing() {
            return false;
        }

        /** The title was edited in place: rename {@code shown} {@code title}, as named by hand (the window's rename). */
        default void rename(SessionRecord shown, String title) {}

        /** The Claude plan's usage ring for this header ({@link AdePlanUsage#ring}); a bare one shows nothing. */
        default AdeUsageRing ring() {
            return new AdeUsageRing();
        }

        /**
         * {@code shown}'s pull request as the window last read it (the sidebar row's, {@link AdeSessionList#prOf}), or
         * null for none: the ship track's PR open and Merged steps (P8).
         */
        default AdeRowMarks.@Nullable Pr pr(SessionRecord shown) {
            return null;
        }

        /**
         * Every plan {@code shown}'s chat has had, as one text ({@link AdeOutsideTask#planText}); "" for none or a chat
         * not open. Outside the task (H8) leaves out the files it names.
         */
        default String planText(SessionRecord shown) {
            return "";
        }

        /**
         * Outside the task (H8 of docs/ade-harness-wants.md): which files of {@code branch}, the header's own reading
         * of {@code folder} against the base, look unrelated to the task ({@link AdeOutsideTask#read}), worked out off
         * the FX thread with the folder's risk list; {@code done} on FX. Asked only with a reading that found files
         * changed, while the ship track shows, never on a timer.
         */
        default void outsideTask(
                Path folder, GitChanges.Result branch, String plan, Consumer<List<AdeOutsideTask.Item>> done) {
            com.editora.perf.OffFx.then(
                    AdeOutsideTask.SITE,
                    () -> AdeOutsideTask.read(folder, branch, plan),
                    answer -> done.accept(answer.value() == null ? List.of() : answer.value()));
        }

        /**
         * Outside the task's Undo File: {@code item}'s change to {@code file} put back as the base has it, the Diff
         * pane's way ({@link AdeDiffPane#undoHunks}); {@code done} on FX once it is done or refused.
         */
        default void undoFile(SessionRecord shown, Path file, AdeOutsideTask.Item item, Runnable done) {}

        /**
         * Left behind (T8 of docs/ade-ide-tools.md): the TODO, FIXME, XXX, HACK and NOTE comments and skipped tests that
         * {@code branch}, the header's own reading of {@code folder} against the base, added ({@link
         * AdeLeftBehind#fromDiff}), worked out off the FX thread; {@code done} on FX. Asked only with a reading that
         * found files changed, while the ship track shows, never on a timer.
         */
        default void leftBehind(Path folder, GitChanges.Result branch, Consumer<List<AdeLeftBehind.Item>> done) {
            com.editora.perf.OffFx.then(
                    AdeLeftBehind.SITE,
                    () -> AdeLeftBehind.fromDiff(folder, branch),
                    answer -> done.accept(answer.value() == null ? List.of() : answer.value()));
        }

        /** A Left behind row was chosen: the Diff pane at {@code item}'s hunk. */
        default void showLeftBehind(AdeLeftBehind.Item item) {}

        /** Left behind's Ask the Agent: {@code prompt} into the composer, for the user to read and send. */
        default void askAgent(String prompt) {}
    }

    /** A session's family as its header shows it: its parent (null: a top session) and its own side sessions. */
    record Family(@Nullable SessionRecord parent, List<SessionRecord> children) {
        static final Family NONE = new Family(null, List.of());
    }

    private final Host host;
    /** The session's title: a click, Enter, Space or F2 edits it in place (a button to the keyboard, ACC-02). */
    private final PressableLabel title = new PressableLabel(this::startRename);
    /** The title's field while it is edited. */
    private final TextField titleField = new TextField();
    /** "project · branch ← base": a menu of the branch's actions. */
    private final MenuButton crumb = new MenuButton();

    private final Label merged = new Label();
    /** A parent's side sessions: "⑂ Side sessions: 2 working, 1 done", a menu of them. */
    private final MenuButton sideSessions = new MenuButton();
    /** A side session's way back to the session that started it. */
    private final Hyperlink parentLink = new Hyperlink();
    /** Where a compact pull-request state would go; empty while AdePrBanner, under the header, shows it. */
    private final HBox prSlot = new HBox();
    /** What the session is doing, with the working turn's time. */
    private final AdeStatePill state = new AdeStatePill();
    /** The state pill's glyph, pulsing on the window's motion clock while the session works (P11). */
    private final AdeMotion.Pulse statePulse = new AdeMotion.Pulse(state.glyph());

    /** The window's motion clock; null until the window gives it (a header on its own never pulses). */
    private AdeMotion.@Nullable Clock motion;
    /** The Claude plan's usage, on a session that bills it. */
    private final AdeUsageRing ring;
    /**
     * The ship track after the state pill (P8): Review · Committed · PR open · Merged, on a worktree session. It gives
     * way to the current step's chip alone when the header is narrow.
     */
    private final AdeShipTrack track;

    /**
     * The shown transcript's chapters (docs/ade-transcript.md, "Chapters"): not in the row any more; its rows are the
     * Chapters submenu of ⋯.
     */
    private final AdeChaptersButton chapters = new AdeChaptersButton();

    private final Button review = new Button(tr("ade.header.review"));
    /** Review's badge: the number of files changed against the base. */
    private final Label reviewCount = new Label();
    /** ⋯: every action of the header. */
    private final MenuButton more = new MenuButton();
    /** Review in ⋯, on a worktree session. */
    private final MenuItem reviewRow;
    /** Fix Checks in the Branch menus, shown while a check of the session's pull request fails. */
    private final List<MenuItem> fixChecksRows = new java.util.ArrayList<>();

    /** The project's name, the branch and the base, as the chip shows them. */
    private String projectName = "";

    private String branchName = "";
    private String baseName = "";
    private String countsText = "";
    /** Files changed against the base, as last read; -1 before a read. */
    private int files = -1;
    /** How many of {@link #files} are uncommitted, as last read; -1 when not known (P8's ship track). */
    private int uncommitted = -1;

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
    /** Layout passes of the header itself (tests: the state pill's clock lays out none). */
    private int layouts;
    /** The breadcrumb's text as the last layout pass cut it; null until then. */
    private @Nullable String crumbShown;
    /** Measures a text in the chip's font ({@link #crumbWidth}). */
    private final javafx.scene.text.Text measure = new javafx.scene.text.Text();

    private @Nullable SessionRecord record;
    private @Nullable Path folder;
    /** Bumped on every {@link #show} and read: an answer for an earlier one is dropped. */
    private int generation;

    private boolean reading;
    private boolean readAgain;
    private final PauseTransition quiet = new PauseTransition(QUIET);
    /** Reads made (tests). */
    private int reads;

    /** Outside the task's rows as last read for the session shown, kept ones too (H8). */
    private List<AdeOutsideTask.Item> outsideRead = List.of();

    /** The paths each session's Keep hid from Outside the task, by session id: for this window's life. */
    private final java.util.Map<String, java.util.Set<String>> keptOutside = new java.util.HashMap<>();

    AdeSessionHeader(Host host) {
        this.host = host;
        this.ring = host.ring();
        this.track = new AdeShipTrack(
                host::run,
                new AdeShipTrack.OutsideActions() {
                    @Override
                    public void undo(AdeOutsideTask.Item item) {
                        SessionRecord shown = record;
                        Path at = folder;
                        if (shown != null && at != null) {
                            host.undoFile(shown, at.resolve(item.path()), item, () -> refresh());
                        }
                    }

                    @Override
                    public void keep(AdeOutsideTask.Item item) {
                        SessionRecord shown = record;
                        if (shown != null) {
                            keptOutside
                                    .computeIfAbsent(shown.id(), k -> new java.util.HashSet<>())
                                    .add(item.path());
                            showOutside();
                            apply();
                        }
                    }
                },
                new AdeShipTrack.LeftBehindActions() {
                    @Override
                    public void open(AdeLeftBehind.Item item) {
                        host.showLeftBehind(item);
                    }

                    @Override
                    public void ask(List<AdeLeftBehind.Item> items) {
                        host.askAgent(AdeLeftBehind.prompt(items, folder));
                    }
                });
        getStyleClass().add("ade-session-header");
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.header.accessible"));

        title.getStyleClass().add("ade-header-title");
        title.setMinWidth(0);
        // Asks for its whole text and keeps TITLE_SHARE of the row before the breadcrumb gets any (layoutChildren); a
        // title longer than that ends in "…" (its tooltip and accessible text keep it whole).
        title.setMaxWidth(Double.MAX_VALUE);
        title.setMnemonicParsing(false);
        // A Tab stop: the keyboard's way to rename. Click, Enter and Space press it; F2 too, as in the sessions list.
        ControlNames.tip(title, tr("ade.header.title.tip"));
        title.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.F2 && !e.isShortcutDown() && !e.isAltDown() && !e.isShiftDown()) {
                e.consume();
                startRename();
            }
        });
        HBox.setHgrow(title, Priority.ALWAYS);
        titleField.getStyleClass().add("ade-header-title-field");
        titleField.setAccessibleText(tr("ade.session.rename.label"));
        titleField.setPromptText(tr("ade.session.rename.label"));
        titleField.setVisible(false);
        titleField.setManaged(false);
        HBox.setHgrow(titleField, Priority.ALWAYS);
        titleField.setPrefColumnCount(12);
        titleField.setMaxWidth(Double.MAX_VALUE);
        // A filter: the field's own Enter would fire the default button; Esc must not reach the window's keys.
        titleField.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                endRename(true, true);
            } else if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                endRename(false, true);
            }
        });
        titleField.focusedProperty().addListener((o, was, now) -> {
            if (!now && editing()) {
                endRename(true, false); // a click elsewhere keeps what was typed
            }
        });

        crumb.getStyleClass().addAll("flat", "ade-header-crumb");
        crumb.setMnemonicParsing(false);
        crumb.setMinWidth(MenuButton.USE_COMPUTED_SIZE); // an ellipsis at the least, never nothing
        crumb.setOnShowing(e -> grayRows(crumb.getItems()));
        merged.getStyleClass().add("ade-header-went-back");
        merged.setMinWidth(Label.USE_PREF_SIZE);
        sideSessions.getStyleClass().addAll("flat", "ade-header-side-sessions");
        sideSessions.setMinWidth(MenuButton.USE_PREF_SIZE);
        parentLink.getStyleClass().add("ade-header-parent");
        parentLink.setMinWidth(Hyperlink.USE_PREF_SIZE);
        prSlot.getStyleClass().add("ade-header-pr");
        prSlot.setAlignment(Pos.CENTER_LEFT);

        review.getStyleClass().add("ade-header-review");
        review.setMinWidth(Button.USE_PREF_SIZE); // the names shrink, never the buttons
        reviewCount.getStyleClass().add("ade-header-review-count");
        reviewCount.setVisible(false);
        reviewCount.managedProperty().bind(reviewCount.visibleProperty());
        review.setGraphic(reviewCount);
        review.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        ControlNames.tip(review, tr("ade.header.review.tip"));
        review.setOnAction(e -> host.run(AdeSessions.SESSION_REVIEW));

        more.setGraphic(Icons.more());
        more.getStyleClass().addAll("flat", "button-icon", AdeChrome.ICON_BUTTON, "ade-header-more");
        more.setMinWidth(MenuButton.USE_PREF_SIZE);
        ControlNames.tip(more, tr("ade.header.more.actions"));
        more.setAccessibleText(tr("ade.header.more.actions"));
        more.setOnShowing(e -> {
            fillMore();
            grayRows(more.getItems());
        });
        reviewRow = item(tr("ade.header.review"), AdeSessions.SESSION_REVIEW);

        getChildren()
                .addAll(
                        title,
                        titleField,
                        crumb,
                        merged,
                        parentLink,
                        sideSessions,
                        prSlot,
                        state,
                        track,
                        ring,
                        review,
                        more);
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 8);
        UiZoom.padding(this, 4, 12, 4, 16);
        setMinHeight(UiZoom.px(44));
        quiet.setOnFinished(e -> refresh());
        show(null, null);
    }

    /** The Chapters button, which follows the transcript shown under the header. */
    AdeChaptersButton chapters() {
        return chapters;
    }

    /**
     * Shows {@code shown}, a session working in {@code at} (its worktree, else its project folder); null hides the
     * header. The same session again only updates its names and state (a record change from the catalog) and reads
     * nothing.
     */
    void show(@Nullable SessionRecord shown, @Nullable Path at) {
        SessionRecord was = record;
        boolean sameSession = shown != null && was != null && shown.id().equals(was.id());
        boolean same = shown != null
                && was != null
                && sameSession
                && java.util.Objects.equals(at, folder)
                && java.util.Objects.equals(shown.worktreeFolder(), was.worktreeFolder())
                && java.util.Objects.equals(shown.baseBranch(), was.baseBranch());
        if (!sameSession && editing()) {
            endRename(false, false); // another session: what was typed was for the one before
        }
        record = shown;
        folder = at;
        boolean on = shown != null;
        setVisible(on);
        setManaged(on);
        if (!same) {
            generation++;
            quiet.stop();
            readAgain = false;
            countsText = "";
            files = -1;
            uncommitted = -1;
            wantCounts = false;
            outsideRead = List.of(); // never the last session's list while this one's is read
            track.outside(List.of());
            track.leftBehind(List.of(), at); // never the last session's list while this one's is read
        }
        if (shown == null) {
            state.show(null, 0);
            statePulse.set(motion, false);
            track.show(null);
            ring.setWanted(false);
            apply();
            return;
        }
        boolean tree = inWorktree(shown);
        projectName = projectName(shown);
        baseName = shown.baseBranch() == null ? "" : shown.baseBranch();
        wantBase = tree && !baseName.isEmpty();
        if (tree) {
            branchName = shown.branch() == null ? "" : shown.branch();
        } else if (!same) {
            branchName = ""; // read off the FX thread below
        }
        wantBranch = !branchName.isEmpty(); // a worktree whose branch is not known names none
        String name = AdeSessionList.titleOf(shown);
        if (!editing()) {
            title.setText(name);
        }
        title.setAccessibleText(tr("ade.header.title.accessible", name));
        ControlNames.tip(title, name + "\n" + tr("ade.header.title.tip")); // whole, when the row cuts it
        SessionRecord.WayBack way = tree ? shown.wayBack() : null;
        merged.setText(
                way == null ? "" : tr("ade.header.merged." + way.name().toLowerCase(java.util.Locale.ROOT), baseName));
        wantMerged = way != null;
        wantReview = tree;
        // The working turn's time: kept while the same session goes on working (or waiting and working again), else
        // from the record's last write, which a turn's start makes.
        SessionRecord.Status status = shown.status();
        long since = sameSession && state.status() == SessionRecord.Status.WORKING && state.since() > 0
                ? state.since()
                : shown.updatedAt();
        state.show(status, since);
        statePulse.set(motion, state.status() == SessionRecord.Status.WORKING); // P11: one calm pulse while it works
        showTrack();
        ring.setWanted(AdePlanUsage.billsClaudePlan(AcpAgentRegistry.from(shown.agentId())));
        showFamily(host.family(shown));
        rebuildMenus(shown, tree);
        showCrumb();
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
     * The menus: the chip's Branch menu — Copy Branch Name, Commit…, the ways back, Open PR… and (while a check fails)
     * Fix Checks, then Hand off to the project folder and Open in IDE, on a worktree session; Copy Branch Name,
     * Commit…, Push…, Hand off to a worktree and Open in IDE else — and ⋯, which {@link #fillMore} fills as it opens.
     */
    private void rebuildMenus(SessionRecord shown, boolean tree) {
        fixChecksRows.clear();
        crumb.getItems().setAll(branchRows(shown, tree));
    }

    /** The Branch menu's rows, new each time: the chip's menu and ⋯'s Branch submenu each have their own. */
    private List<MenuItem> branchRows(SessionRecord shown, boolean tree) {
        String base = shown.baseBranch() == null ? "" : shown.baseBranch();
        String branch = shown.branch() == null ? "" : shown.branch();
        MenuItem copy = MenuChords.tag(
                new MenuItem(tr("ade.header.copyBranch"), MenuBarIcons.forCommand(AdeSessions.COPY_BRANCH)),
                AdeSessions.COPY_BRANCH);
        copy.setUserData(AdeSessions.COPY_BRANCH);
        copy.setOnAction(e -> copyBranch()); // this side's branch, whichever side is focused
        List<MenuItem> rows = new java.util.ArrayList<>();
        rows.add(copy);
        rows.add(new SeparatorMenuItem());
        if (tree) {
            MenuItem fix = item(tr("ade.header.fixChecks"), AdeSessions.FIX_CHECKS);
            fixChecksRows.add(fix);
            rows.addAll(List.of(
                    item(tr("ade.header.commit"), AdeSessions.COMMIT),
                    item(tr("ade.header.merge", base), AdeSessions.MERGE),
                    item(tr("ade.header.cherryPick", base), AdeSessions.CHERRY_PICK),
                    item(tr("ade.header.push", branch), AdeSessions.PUSH),
                    item(tr("ade.pr.openPr"), AdeSessions.OPEN_PR),
                    fix,
                    new SeparatorMenuItem(),
                    item(tr("ade.header.handOffToProject"), AdeSessions.HAND_OFF_TO_PROJECT),
                    item(tr("ade.header.openWorktree"), AdeSessions.SESSION_OPEN_IN_IDE)));
        } else {
            rows.addAll(List.of(
                    item(tr("ade.header.commit"), AdeSessions.COMMIT),
                    item(tr("ade.review.push"), AdeSessions.PUSH), // the branch the project folder has checked out
                    new SeparatorMenuItem(),
                    item(tr("ade.header.handOffToWorktree"), AdeSessions.HAND_OFF_TO_WORKTREE),
                    item(tr("ade.header.openProject"), AdeSessions.SESSION_OPEN_IN_IDE)));
        }
        return rows;
    }

    /**
     * ⋯, as it opens: Rename Session, Review (a worktree session), the Branch submenu (the chip's rows), the
     * transcript's Chapters and the side sessions when there are any, then Add Folder…, Tools and MCP Servers… and
     * Activity… (T6) — every action the header has (P9).
     */
    private void fillMore() {
        SessionRecord shown = record;
        more.getItems().clear();
        if (shown == null) {
            return;
        }
        boolean tree = inWorktree(shown);
        // Tagged with the Session menu's Rename (its chord shows); here it edits the title in place.
        MenuItem rename = MenuChords.tag(
                new MenuItem(tr("ade.header.rename"), MenuBarIcons.forCommand(AdeSessions.RENAME_SESSION)),
                AdeSessions.RENAME_SESSION);
        rename.setOnAction(e -> startRename());
        more.getItems().add(rename);
        if (tree) {
            more.getItems().add(reviewRow);
        }
        Menu branch = new Menu(tr("ade.header.more"));
        branch.getItems().setAll(branchRows(shown, tree));
        more.getItems().add(branch);
        if (chapters.isVisible() && !chapters.getItems().isEmpty()) {
            Menu jump = new Menu(tr("ade.chapters.button"));
            for (MenuItem c : chapters.getItems()) {
                MenuItem row = new MenuItem(c.getText());
                row.setMnemonicParsing(false);
                row.setOnAction(c.getOnAction());
                jump.getItems().add(row);
            }
            more.getItems().add(jump);
        }
        Family family = host.family(shown);
        SessionRecord parent = family.parent();
        if (parent != null) {
            MenuItem back = new MenuItem(tr("ade.header.openParent", AdeSessionList.titleOf(parent)), Icons.arrowUp());
            back.setMnemonicParsing(false);
            back.setOnAction(e -> host.openChat(parent.id()));
            more.getItems().add(back);
        }
        if (!family.children().isEmpty()) {
            Menu children = new Menu(summary(family.children()));
            for (SessionRecord child : family.children()) {
                MenuItem row =
                        new MenuItem(AdeSideNoteCard.glyph(child.status()) + "  " + AdeSessionList.titleOf(child));
                row.setMnemonicParsing(false);
                row.setOnAction(e -> host.openChat(child.id()));
                children.getItems().add(row);
            }
            more.getItems().add(children);
        }
        more.getItems()
                .addAll(
                        new SeparatorMenuItem(),
                        item(tr("ade.header.addFolder"), AdeSessionFolders.ADD),
                        item(tr("ade.header.tools"), AdeMcpServers.COMMAND),
                        item(tr("ade.header.activity"), AdeSessionCosts.SESSION)); // T6
    }

    /**
     * Grays the rows of {@code rows} (and their submenus') that cannot act now, each saying why (KBD-04), and shows Fix
     * Checks only while a check fails: as a menu opens.
     */
    private void grayRows(List<MenuItem> rows) {
        boolean failing = host.checksFailing();
        for (MenuItem row : rows) {
            if (fixChecksRows.contains(row) || AdeSessions.FIX_CHECKS.equals(row.getUserData())) {
                row.setVisible(failing);
            }
            if (row instanceof Menu sub) {
                grayRows(sub.getItems());
            } else if (row.getUserData() instanceof String command) {
                RowReasons.set(row, host.unavailable(command));
            }
        }
    }

    private MenuItem item(String text, String command) {
        // The menu bar's glyph for the command, so a row looks the same in ⋯, the Branch chip and the Session menu.
        MenuItem item = MenuChords.tag(new MenuItem(text, MenuBarIcons.forCommand(command)), command);
        item.setMnemonicParsing(false);
        item.setUserData(command);
        item.setOnAction(e -> host.run(command));
        return item;
    }

    /** Copy Branch Name: this header's branch on the clipboard, said in the echo area; nothing without one. */
    void copyBranch() {
        if (!branchName.isEmpty()) {
            host.copy(branchName, tr("ade.header.branch.copied", branchName));
        }
    }

    // --- the title, edited in place -------------------------------------------------------------------------------

    /** Whether the title is being edited. */
    boolean editing() {
        return titleField.isVisible();
    }

    /** Turns the title into a field holding it, all of it selected, with the keys in it. */
    void startRename() {
        SessionRecord shown = record;
        if (shown == null || editing()) {
            return;
        }
        titleField.setText(AdeSessionList.titleOf(shown));
        title.setVisible(false);
        title.setManaged(false);
        titleField.setVisible(true);
        titleField.setManaged(true);
        titleField.requestFocus();
        titleField.selectAll();
    }

    /**
     * Ends the edit: {@code save} renames the session to what was typed (stripped; a blank or unchanged title renames
     * nothing), else it is dropped. {@code refocus}: the keys go back to the title (Enter, Esc), not when the focus
     * left on its own.
     */
    private void endRename(boolean save, boolean refocus) {
        SessionRecord shown = record;
        String typed = titleField.getText() == null ? "" : titleField.getText().strip();
        titleField.setVisible(false);
        titleField.setManaged(false);
        title.setVisible(true);
        title.setManaged(true);
        if (save && shown != null && !typed.isEmpty() && !typed.equals(AdeSessionList.titleOf(shown))) {
            title.setText(typed); // at once; the catalog's record follows
            host.rename(shown, typed);
        }
        if (refocus) {
            title.requestFocus();
        }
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
            host.changes(at, from, result -> {
                if (!result.ok() || result.files().isEmpty()) {
                    finish.accept(() -> {
                        outsideRead = List.of(); // nothing to ship: nothing outside the task
                        showOutside();
                        track.leftBehind(List.of(), at); // nothing to ship: nothing left behind
                        showCounts(result, result.ok() ? 0 : -1);
                    });
                    return;
                }
                // Left behind (T8): from the same reading as the counts, while the track shows, never on a timer.
                host.leftBehind(at, result, items -> {
                    if (asked == generation) { // still the session and the read it was asked for
                        track.leftBehind(items, at);
                        apply();
                    }
                });
                // Outside the task (H8): from the same reading as the counts, while the track shows, never on a timer.
                host.outsideTask(at, result, host.planText(shown), items -> {
                    if (asked == generation) { // still the session and the read it was asked for
                        outsideRead = items;
                        showOutside();
                        apply();
                    }
                });
                // Which of them are uncommitted: Review or Committed on the ship track (P8). Read only when something
                // changed, at the same moments as the counts, off the FX thread.
                host.changes(
                        at,
                        GitService.ChangesBase.HEAD,
                        head -> finish.accept(() ->
                                showCounts(result, head.ok() ? head.files().size() : -1)));
            });
        } else if (!inWorktree(shown)) {
            host.branchOf(
                    at,
                    name -> finish.accept(() -> {
                        branchName = name;
                        wantBranch = !name.isEmpty();
                        showCrumb();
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

    private void showCounts(GitChanges.Result result, int notCommitted) {
        uncommitted = notCommitted;
        if (!result.ok()) {
            countsText = "";
            files = -1;
            wantCounts = false;
            showReviewCount();
            showTrack();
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
        countsText = counts(added, removed, result.truncated());
        files = result.files().size();
        countsSpoken = tr("ade.header.counts.accessible", added, removed, files);
        wantCounts = true;
        showReviewCount();
        showTrack();
        speak();
        apply();
    }

    /**
     * The window's pull request watch read something new for the session shown (its state, a merge): the ship track
     * follows. Reads nothing.
     */
    void prChanged() {
        if (record != null) {
            showTrack();
            apply();
        }
    }

    /** Puts the ship track at the step the session is at now ({@link AdeShipTrack#current}). */
    private void showTrack() {
        SessionRecord shown = record;
        if (shown == null) {
            track.show(null);
            return;
        }
        AdeRowMarks.Pr pr = host.pr(shown);
        track.show(AdeShipTrack.current(new AdeShipTrack.State(
                shown.status(),
                inWorktree(shown),
                files,
                uncommitted,
                pr == null ? null : pr.state(),
                shown.wayBack() != null)));
    }

    /** Outside the task's rows for the session shown: those read, less the ones its Keep hid. */
    private void showOutside() {
        SessionRecord shown = record;
        java.util.Set<String> kept =
                shown == null ? java.util.Set.of() : keptOutside.getOrDefault(shown.id(), java.util.Set.of());
        track.outside(outsideRead.stream().filter(i -> !kept.contains(i.path())).toList());
    }

    /** What a screen reader says for the counts ("12 lines added and 3 removed, in 2 files, against the base"). */
    private String countsSpoken = "";

    /** Review's badge (the files changed) and its tooltip, which says the +N −M too. */
    private void showReviewCount() {
        boolean known = wantCounts && files >= 0;
        reviewCount.setText(known ? String.valueOf(files) : "");
        reviewCount.setVisible(known && files > 0);
        String tip = known
                ? tr("ade.header.review.tip") + "\n" + countsText + " · " + countsSpoken
                : tr("ade.header.review.tip");
        ControlNames.tip(review, tip);
        review.setAccessibleText(known ? tr("ade.header.review.accessible", files) : tr("ade.header.review"));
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

    /** Where the session works, as the chip's tooltip and the header's accessible text say it. */
    private String where() {
        SessionRecord shown = record;
        if (shown == null) {
            return "";
        }
        return inWorktree(shown)
                ? tr("ade.header.accessible.worktree", projectName, baseName, branchName)
                : tr("ade.header.accessible.project", projectName, branchName);
    }

    /** The header's accessible text: where the session works, and the counts once read (the counts take no focus). */
    private void speak() {
        SessionRecord shown = record;
        if (shown == null) {
            return;
        }
        String where = where();
        setAccessibleText(wantCounts && !countsSpoken.isEmpty() ? AdeSessionList.joined(where, countsSpoken) : where);
    }

    /**
     * The breadcrumb chip: "project · branch ← base" for a worktree session, "project · branch" in the project folder
     * (the project alone until its branch is read). Its tooltip says where the session works — "Worktree on agent/x,
     * cut from main." (which the status bar used to say), the project's folders — and what its menu holds.
     */
    private void showCrumb() {
        SessionRecord shown = record;
        if (shown == null) {
            return;
        }
        crumbShown = null; // the next layout pass cuts it to its room again
        crumb.setText(crumbText(projectName, wantBranch ? branchName : "", wantBase ? baseName : ""));
        requestLayout();
        String place;
        if (inWorktree(shown)) {
            place = wantBranch && wantBase
                    ? tr("ade.worktree.made", branchName, baseName)
                    : tr("ade.header.crumb.worktree");
        } else {
            place = wantBranch ? tr("ade.header.crumb.project", branchName) : tr("ade.header.crumb.projectOnly");
        }
        String tip = place + "\n" + AdeSessionFolders.projectTip(shown) + "\n" + tr("ade.header.more.tip");
        ControlNames.tip(crumb, tip);
        crumb.setAccessibleText(AdeSessionList.joined(where(), tr("ade.header.more.tip")));
    }

    /**
     * The breadcrumb's text for {@code room} pixels of text, by {@code width} (a text's width in its font): the whole
     * of it if it fits; else the branch cut in the middle ("agent/fin…bar-wait"), down to {@link #BRANCH_KEPT}
     * characters; then without "← base", the branch whole and then cut; then the branch alone, whole and then cut. If
     * even that does not fit, the shortest, which the chip itself ends in "…". Pure.
     */
    static String crumbFits(
            String project,
            String branch,
            String base,
            double room,
            java.util.function.ToDoubleFunction<String> width) {
        String whole = crumbText(project, branch, base);
        if (branch.isEmpty() || width.applyAsDouble(whole) <= room) {
            return whole;
        }
        List<java.util.function.IntFunction<String>> levels = List.of(
                kept -> crumbText(project, middle(branch, kept), base),
                kept -> crumbText(project, middle(branch, kept), ""),
                kept -> middle(branch, kept));
        String last = whole;
        for (java.util.function.IntFunction<String> level : levels) {
            int most = branch.length();
            int least = Math.min(BRANCH_KEPT, most);
            if (width.applyAsDouble(level.apply(least)) > room) {
                last = level.apply(least);
                continue; // not even at its shortest: the next level
            }
            while (least < most) { // the most characters that fit
                int mid = (least + most + 1) / 2;
                if (width.applyAsDouble(level.apply(mid)) <= room) {
                    least = mid;
                } else {
                    most = mid - 1;
                }
            }
            return level.apply(least);
        }
        return last;
    }

    /** {@code text} cut to {@code kept} characters and an ellipsis in the middle ("agent/fi…ar-wait"). Pure. */
    static String middle(String text, int kept) {
        if (kept >= text.length()) {
            return text;
        }
        int head = (kept + 1) / 2;
        int tail = kept - head;
        return text.substring(0, head) + "…" + text.substring(text.length() - tail);
    }

    /** "project · branch ← base", leaving out what is empty. Pure. */
    static String crumbText(String project, String branch, String base) {
        StringBuilder b = new StringBuilder(project);
        if (!branch.isEmpty()) {
            b.append(" · ").append(branch);
            if (!base.isEmpty()) {
                b.append(" ← ").append(base);
            }
        }
        return b.toString();
    }

    /**
     * What gives way first when the header is narrow, group by group: the merged note, the usage ring, the side
     * sessions' menu or the link to the parent (docs/ade-side-sessions.md), then Review (⋯ still has it). The title,
     * the chip, the state pill and ⋯ stay; the title and the chip shrink.
     */
    private List<List<Node>> giveWay() {
        return List.of(
                List.of(merged), List.of(track), List.of(ring), List.of(sideSessions, parentLink), List.of(review));
    }

    /** Shows each part the header wants and has room for. */
    private void apply() {
        List<List<Node>> order = giveWay();
        for (int i = 0; i < order.size(); i++) {
            for (Node n : order.get(i)) {
                boolean room = i >= givenWay;
                if (n == ring) {
                    ring.setRoom(room);
                    continue;
                }
                if (n == track) {
                    track.setCompact(!room); // the current step's chip alone, never nothing (P8)
                    continue;
                }
                boolean on = wants(n) && room;
                n.setVisible(on);
                n.setManaged(on);
            }
        }
        boolean pr = !prSlot.getChildren().isEmpty();
        prSlot.setVisible(pr);
        prSlot.setManaged(pr); // empty, it would still take a spacing
        reviewRow.setVisible(wantReview);
    }

    private boolean wants(Node n) {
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
        if (n == ring) {
            return ring.wantsRoom();
        }
        return false;
    }

    /** How many groups of {@link #giveWay} must give way for the rest to fit in {@code width}. */
    private int fit(double width) {
        List<List<Node>> order = giveWay();
        double room = width - snappedLeftInset() - snappedRightInset();
        int drop = 0;
        while (drop < order.size() && needs(order, drop, room) > room) {
            drop++;
        }
        return drop;
    }

    /**
     * The width the parts the header wants take, all but the first {@code drop} groups of {@code order}: those, the
     * title's due ({@link #titleDue}), the chip at its shortest (the branch alone, cut), the state pill and ⋯.
     */
    private double needs(List<List<Node>> order, int drop, double room) {
        double sum = 0;
        int parts = 0;
        for (int i = 0; i < order.size(); i++) {
            for (Node n : order.get(i)) {
                if (n == track) {
                    // Given way, the track still shows its current step's chip.
                    double w = !track.wanted() ? 0 : i >= drop ? track.fullWidth() : track.compactWidth();
                    if (w > 0) {
                        sum += w;
                        parts++;
                    }
                } else if (i >= drop && wants(n)) {
                    sum += n.prefWidth(-1);
                    parts++;
                }
            }
        }
        sum += titleDue(room) + crumbShortest() + more.prefWidth(-1);
        parts += 3;
        if (state.isManaged()) {
            sum += state.prefWidth(-1);
            parts++;
        }
        if (!prSlot.getChildren().isEmpty()) {
            sum += prSlot.prefWidth(-1);
            parts++;
        }
        return sum + getSpacing() * Math.max(0, parts - 1);
    }

    @Override
    protected void layoutChildren() {
        layouts++;
        int drop = fit(getWidth());
        if (drop != givenWay) {
            givenWay = drop;
            apply();
        }
        fitCrumb(getWidth() - snappedLeftInset() - snappedRightInset());
        super.layoutChildren();
    }

    /**
     * The title's due in a row of {@code room}: {@link #TITLE_SHARE} of it, or the title's whole text when that is
     * shorter. The breadcrumb gets only what is left after it and the parts beside them.
     */
    private double titleDue(double room) {
        double share = Math.max(0, room) * TITLE_SHARE;
        return editing() ? share : Math.min(share, titleWhole());
    }

    /** The width the title needs for its whole text: the text in its font, and its padding. */
    private double titleWhole() {
        measure.setFont(title.getFont());
        measure.setText(title.getText() == null ? "" : title.getText());
        return Math.ceil(measure.getLayoutBounds().getWidth() + title.snappedLeftInset() + title.snappedRightInset());
    }

    /**
     * Cuts the breadcrumb's text to what the title's due leaves it ({@link #crumbFits}), sizes the chip to that text,
     * and gives the title the rest of the row as its width, so the row's parts add up to its width and nothing is
     * shrunk by the box (which would take from every part alike, the chip to "…" too). Sets a value only when it
     * changes: a pass that changes nothing lays out nothing more.
     */
    private void fitCrumb(double room) {
        double others = 0;
        int parts = 2; // the title and the chip
        for (Node n : getManagedChildren()) {
            if (n != title && n != titleField && n != crumb) {
                others += n.prefWidth(-1);
                parts++;
            }
        }
        double chip = room - others - getSpacing() * (parts - 1) - titleDue(room);
        double chrome = crumbChrome();
        String text = crumbFits(
                projectName, wantBranch ? branchName : "", wantBase ? baseName : "", chip - chrome, this::crumbWidth);
        if (!text.equals(crumbShown) || !text.equals(crumb.getText())) {
            crumbShown = text;
            crumb.setText(text);
        }
        double chipWidth = Math.max(crumb.minWidth(-1), Math.min(chip, chrome + crumbWidth(text)));
        if (Math.abs(crumb.getMaxWidth() - chipWidth) > 0.5) {
            crumb.setMaxWidth(chipWidth);
        }
        double titleWidth = Math.max(0, chip + titleDue(room) - chipWidth);
        Region shownTitle = editing() ? titleField : title;
        if (Math.abs(shownTitle.getPrefWidth() - titleWidth) > 0.5) {
            shownTitle.setPrefWidth(titleWidth);
        }
    }

    /** The chip at its shortest: the branch alone, cut to {@link #BRANCH_KEPT} characters (the project, if no branch). */
    private double crumbShortest() {
        String shortest = wantBranch && !branchName.isEmpty() ? middle(branchName, BRANCH_KEPT) : projectName;
        String full = crumbText(projectName, wantBranch ? branchName : "", wantBase ? baseName : "");
        double chrome = crumbChrome();
        return chrome + Math.min(crumbWidth(full), crumbWidth(shortest));
    }

    /** What the chip takes beside its text: its padding and the room of its hidden arrow. */
    private double crumbChrome() {
        String now = crumb.getText() == null ? "" : crumb.getText();
        return Math.max(0, crumb.prefWidth(-1) - crumbWidth(now));
    }

    /** The width of {@code text} in the chip's font (its label's, when its skin has one). */
    private double crumbWidth(String text) {
        javafx.scene.text.Font font =
                crumb.lookup(".label") instanceof javafx.scene.control.Labeled l ? l.getFont() : crumb.getFont();
        measure.setFont(font);
        measure.setText(text);
        return Math.ceil(measure.getLayoutBounds().getWidth());
    }

    @Override
    protected double computeMinWidth(double height) {
        // The title and the chip at their ellipses, the state pill and ⋯: everything else gives way, so a narrow side
        // never clips.
        Node shownTitle = editing() ? titleField : title;
        return snappedLeftInset()
                + shownTitle.minWidth(-1)
                + crumb.minWidth(-1)
                + (state.isManaged() ? state.prefWidth(-1) + getSpacing() : 0)
                + (track.compactWidth() > 0 ? track.compactWidth() + getSpacing() : 0)
                + more.prefWidth(-1)
                + 2 * getSpacing()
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
        return projectName;
    }

    String baseText() {
        return wantBase ? baseName : "";
    }

    String branchText() {
        return wantBranch ? branchName : "";
    }

    String countsText() {
        return wantCounts ? countsText : "";
    }

    String mergedText() {
        return wantMerged ? merged.getText() : "";
    }

    /** How many groups give way at the header's width now (tests). */
    int givenWay() {
        return givenWay;
    }

    /** Layout passes of the header itself (tests). */
    int layouts() {
        return layouts;
    }

    MenuItem reviewRow() {
        return reviewRow;
    }

    Button reviewButton() {
        return review;
    }

    /** Review's badge: the number of files to review, "" before a read (tests). */
    String reviewCountText() {
        return reviewCount.isVisible() ? reviewCount.getText() : "";
    }

    MenuButton sideSessionsMenu() {
        return sideSessions;
    }

    Hyperlink parentLink() {
        return parentLink;
    }

    /** ⋯, which holds every action of the header. */
    MenuButton menu() {
        return more;
    }

    /** The breadcrumb chip, whose menu holds the branch's actions. */
    MenuButton crumb() {
        return crumb;
    }

    PressableLabel titleLabel() {
        return title;
    }

    TextField titleField() {
        return titleField;
    }

    AdeStatePill statePill() {
        return state;
    }

    /** The ship track after the state pill (P8). */
    AdeShipTrack track() {
        return track;
    }

    AdeUsageRing usageRing() {
        return ring;
    }

    /** Fills ⋯ as opening it does (tests). */
    void fillMoreForTest() {
        fillMore();
        grayRows(more.getItems());
    }

    int reads() {
        return reads;
    }

    /** Gives the header the window's motion clock (P11): the state pill's glyph pulses on it while the session works. */
    void setMotion(AdeMotion.@Nullable Clock clock) {
        statePulse.set(motion, false);
        motion = clock;
        statePulse.set(clock, state.status() == SessionRecord.Status.WORKING);
    }

    /** Whether the state pill's glyph pulses (tests). */
    boolean statePulses() {
        return statePulse.on();
    }

    /** No read running, waiting or asked for again (tests): the reads counted are all there will be. */
    boolean idle() {
        return !reading && !readAgain && quiet.getStatus() != javafx.animation.Animation.Status.RUNNING;
    }

    /** Stops the state pill's clock: the window closed. */
    void dispose() {
        quiet.stop();
        state.dispose();
        statePulse.set(motion, false);
    }
}
