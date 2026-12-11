package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.AgentSessionHistory;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.editor.EditorBuffer;
import com.editora.io.AtomicFileWrite;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The agent chats of one ADE window (docs/ade-sessions.md): the sessions sidebar over the {@link SessionCatalog},
 * and the middle column — the open chat's {@link AdeTranscript} over its {@link AdeComposer}, or the empty state.
 *
 * <p>A chat the ADE starts or resumes runs here, as an {@link AgentSession} in an {@link AdeChatPlace}: no IDE window
 * is needed. A chat an IDE window's AI Agent panel runs live is shown from that window's own session instead, so the
 * two windows show one chat and one agent runs it; a prompt sent from either goes to that agent. Every chat's state —
 * working, waiting on you, done, failed, unread — is kept in the catalog, which the sidebar lists.
 *
 * <p>The catalog is opened, and every change to it written, off the FX thread. FX thread otherwise.
 */
final class AdeSessions implements AdeController.Content, AdeChatOwner.Events {

    private static final Logger LOG = Logger.getLogger(AdeSessions.class.getName());

    /** Command ids of the window's session commands; titles are {@code command.<id>}. */
    static final String NEW_SESSION = "agent.newSession";

    static final String FOCUS_CHAT = "agent.focusChat";
    static final String PREVIOUS_CHAT = "agent.previousChat";
    static final String NEXT_CHAT = "agent.nextChat";
    static final String STOP = "agent.stop";
    static final String OPEN_SESSION = "ade.openSession";
    static final String RENAME_SESSION = "ade.renameSession";
    static final String ARCHIVE_SESSION = "ade.archiveSession";
    static final String TOGGLE_PIN = "ade.togglePin";
    static final String TOGGLE_UNREAD = "ade.toggleUnread";
    static final String DELETE_SESSION = "ade.deleteSession";
    static final String SHOW_ARCHIVED = "ade.showArchived";
    /** Goes to the next session waiting on you (UX item 2). */
    static final String NEXT_WAITING = "ade.nextWaiting";
    /** {@code ade.goToSession1} … {@code 9}: the Nth session in the list (UX item 16). */
    static final String GO_TO_SESSION = "ade.goToSession";
    /** How many {@link #GO_TO_SESSION} commands there are. */
    static final int GO_TO_COUNT = 9;
    /** New session in the project or folder of the sidebar's row (docs/ade-projects.md); no default chord. */
    static final String NEW_SESSION_HERE = "ade.newSessionHere";
    /** Opens the project or folder of the sidebar's row in an IDE window. */
    static final String OPEN_GROUP_IN_IDE = "ade.openGroupInIde";
    /** Folds or unfolds the sidebar's selected heading. */
    static final String TOGGLE_GROUP = "ade.toggleGroup";
    /** Adds the selected Other folders heading's folder to the IDE's projects (decision 2 of docs/ade-projects.md). */
    static final String ADD_AS_PROJECT = "ade.addAsProject";
    /** Opens or closes the split view: two chats side by side (docs/ade-sessions.md); Ctrl+Alt+\ by default. */
    static final String TOGGLE_SPLIT = "ade.toggleSplit";
    /** Rewind to here, for the prompt picked (docs/ade-transcript.md); no default chord. */
    static final String REWIND = "ade.rewind";

    /** Search Sessions: words found in every chat's transcript log (ADE review 2026-12-10, U16). */
    static final String SEARCH_SESSIONS = "ade.searchSessions";

    /** Find in the shown transcript, the IDE's find bar (ADE review 2026-12-10, U16). */
    static final String FIND_IN_TRANSCRIPT = "ade.transcript.find";
    /** Open PR for the shown chat (docs/ade-side-panes.md, "Open PR"). */
    static final String OPEN_PR = "ade.openPr";
    /** Fix checks: drafts a prompt about the shown chat's failing checks in the composer, never sending it. */
    static final String FIX_CHECKS = "ade.pr.fixChecks";
    /** Reads the shown chat's branch and pull request again. */
    static final String REFRESH_PR = "ade.pr.refresh";

    // The task list's and the wrap-up card's buttons, as commands (KBD-01; docs/ade-transcript.md, "Keyboard and
    // access"). No default chords. Each acts only while its card shows, and its menu row and palette line say why not.
    /** Implement, on the plan that waits. */
    static final String IMPLEMENT_PLAN = "ade.plan.implement";
    /** Approve only, on the plan that waits. */
    static final String APPROVE_PLAN = "ade.plan.approveOnly";
    /** Reject, on the plan that waits: the comment field shows, focused. */
    static final String REJECT_PLAN = "ade.plan.reject";
    /** Open plan, on the plan that waits. */
    static final String OPEN_PLAN = "ade.plan.open";
    /** The wrap-up card's Review: the Diff pane on the last turn. */
    static final String REVIEW_TURN = "ade.turn.review";
    /** The wrap-up card's Undo: the last turn's files put back, after asking. */
    static final String UNDO_TURN = "ade.turn.undo";
    /** A failed turn's Retry. */
    static final String RETRY_TURN = "ade.turn.retry";
    /** The wrap-up card's first button, whatever it offers (the agent's own, AdeRecapAsker). */
    static final String RECAP_FIRST = "ade.recap.first";
    /** The wrap-up card's second button. */
    static final String RECAP_SECOND = "ade.recap.second";

    /** Test seam: builds the window's {@link AdePrHost} instead of the app's (a fake forge). */
    static @Nullable Function<WindowManager, AdePrHost> prHostForTest;
    /** The composer's Send, a command as the IDE's agent panel's is (KBD-01). */
    static final String SEND = "agent.send";

    /** The session header's Review: the Diff pane on the shown chat (docs/ade-sessions.md, "The session header"). */
    static final String SESSION_REVIEW = "ade.session.review";
    /** The header's branch: the shown chat's folder (its worktree, else its project) in an IDE window. */
    static final String SESSION_OPEN_IN_IDE = "ade.session.openInIde";
    /** The ways back from the shown chat's worktree (docs/ade-worktrees.md, "Ways back"). */
    static final String MERGE = "ade.session.merge";

    static final String CHERRY_PICK = "ade.session.cherryPick";
    static final String PUSH = "ade.session.push";
    /** Hand off the shown chat between its project folder and a worktree (docs/ade-worktrees.md, "Hand off"). */
    static final String HAND_OFF_TO_WORKTREE = "ade.session.handOffToWorktree";

    static final String HAND_OFF_TO_PROJECT = "ade.session.handOffToProject";

    static final String ALLOW = "agent.permission.allow";
    static final String ALLOW_ALWAYS = "agent.permission.allowAlways";
    static final String REJECT = "agent.permission.reject";
    /** The focused chat's mode and model (docs/ade-sessions.md, "Mode and model"): the IDE's commands, run here. */
    static final String SELECT_MODE = "agent.selectMode";

    static final String SELECT_MODEL = "agent.selectModel";
    /** The focused chat's next mode, as Shift+Tab does in Claude Code (Shift+Tab itself moves the focus here). */
    static final String CYCLE_MODE = "ade.cycleMode";

    private final WindowManager windows;
    private final SharedConfig shared;
    private final KeymapManager keymap;
    /** What every chat asks of the window, and the window's services the flows share (AdeChatOwner). */
    private final AdeChatOwner owner;

    private @Nullable SessionCatalog catalog;
    private @Nullable Runnable unobserve;
    /** Stops listening to the IDE's project list; set while the window is open. */
    private @Nullable Runnable unlistenProjects;

    private List<SessionRecord> records = List.of();
    /**
     * The chats started here whose add is still queued on the catalog's write chain: a listing made by a change queued
     * before it does not have them yet, and is no sign they vanished.
     */
    private final Set<String> unlisted = new HashSet<>();

    private final Map<String, AdeChat> chats = new LinkedHashMap<>();
    /**
     * Plan comments that waited for a turn their chat could no longer take, by record id: put in its composer when it
     * is shown (round 2, A4).
     */
    private final Map<String, String> unsent = new HashMap<>();
    /** A chat made before the catalog listed it: selected once the list shows it. */
    private @Nullable String selectWhenListed;

    private final AdeSessionList list;
    /** The middle column and its two sides, the focused one and the parked one (docs/ade-sessions.md, "Split view"). */
    private final AdeSides sides;
    /** The split view {@code ade-state.json} kept, shown once the catalog lists its chats. */
    private com.editora.config.@Nullable AdeWindowState restoreSplit;

    /** Which chats let go of their agent while idle, and over the cap (docs/ade-sessions.md, "Idle release"). */
    private final AdeIdleRelease idle;
    /** The side panes: the one on screen follows the chat shown. */
    private final AdePanes panes;
    /** Sessions' worktrees: made as a chat starts, offered for removal as it is archived or deleted. */
    final AdeWorktreeFlow worktrees;

    private final AdePaneServices paneServices;
    /** The ways back and Hand off: asked, then run off the FX thread. */
    final AdeWaysBackFlow waysBack;

    /** The shown chat's pull request: the watch, the banner, Open PR, Fix checks, archive on merge. */
    private final AdeSessionPr pr;
    /** The shown chat's branch and pull request: the PR pane's and the banner's ({@code pr.watch}). */
    final AdePrWatch prWatch;

    /** Open PR ({@code pr.open}). */
    final AdeOpenPr openPr;

    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper("");
    /** Where the focused side's chat works, for the window's title and Show IDE window (U12); null for no chat. */
    private final javafx.beans.property.ReadOnlyObjectWrapper<AdeController.@Nullable Place> place =
            new javafx.beans.property.ReadOnlyObjectWrapper<>();

    private AdeController.Echo echo = new AdeController.Echo() {
        @Override
        public void say(@Nullable String text) {}

        @Override
        public void sayWithAction(String text, String action, Runnable run) {}
    };
    private @Nullable Window window;
    private @Nullable OverlayHost overlay;
    private boolean disposed;
    /** The window's commands, for Open plan; set as the window registers them. */
    private @Nullable CommandRegistry registry;

    /** Which chats are ready to merge: worked out off the FX thread, from the catalog's chats. */
    private final AdeReadyToMerge readyToMerge;

    /** The chats' transcript logs: written, shown read-only for a closed chat, searched (docs/ade-sessions.md). */
    final AdeChatLogs logs;

    /** Next waiting, auto-advance, Ctrl+1…9 and the notifications; its {@code windowFocused} is a test seam. */
    final AdeAttention attention;

    /** Rewind, the recap's buttons and the plan actions; its {@code chooseRewind} is a test seam. */
    final AdeChatActions chatActions;

    /** The session header's commands: Review, Open in IDE, the ways back and Hand off. */
    private final AdeHeaderActions headerActions;

    /** The chats' modes and models: the composer's chips, their commands and the start choices. */
    final AdeAgentChoices choices;

    /** Whether AI is on, Turn on AI and the agents found here (ADE review 2026-12-10, U1 and U11). */
    final AdeFirstRun firstRun;

    /** Test seam: answers the New session dialog instead of showing it. */
    @Nullable
    Function<List<Path>, Optional<AdeNewSessionDialog.Request>> askNewSession;

    /** What the New session dialog was last offered, its Project combo's entries and choice (tests). */
    AdeNewSessionDialog.@Nullable Places lastPlaces;

    /** The ADE window's project, from {@code --project} or the IDE window that opened it; null for none. */
    private final Supplier<@Nullable Path> windowProject;

    AdeSessions(WindowManager windows, SharedConfig shared, KeymapManager keymap, Supplier<@Nullable Path> project) {
        this.windowProject = project;
        this.windows = windows;
        this.shared = shared;
        this.keymap = keymap;
        this.owner = new AdeChatOwner(windows, shared, project, () -> window, () -> echo, this);
        this.firstRun = new AdeFirstRun(shared::getSettings, windows::turnOnAiFromAde);
        this.list = new AdeSessionList(listActions(), keymap.displayChord(NEW_SESSION));
        // The IDE's projects are the sidebar's tree: read now, and again whenever the list changes (an add, a remove or
        // a rename, here or in an IDE window). Once per change, never per row (docs/ade-projects.md, section 4).
        projectsChanged();
        this.unlistenProjects = shared.projects().addListener(() -> {
            if (Platform.isFxApplicationThread()) {
                projectsChanged();
            } else {
                Platform.runLater(this::projectsChanged);
            }
        });
        this.readyToMerge = new AdeReadyToMerge(list::setReadyToMerge);
        AdeComposer composer = new AdeComposer(this::send, this::stop);
        this.paneServices = new AdePaneServices(windows, shared, this::liveFolders, () -> window);
        this.reviews = new AdeReviewThreads(shared);
        this.panes = new AdePanes(keymap, paneServices, diffHost());
        this.worktrees = new AdeWorktreeFlow(shared, () -> echo, () -> window, tree -> windows.broadcastTrustChanged());
        this.waysBack = new AdeWaysBackFlow(owner.waysBackHost());
        AdeSessionHeader header = new AdeSessionHeader(headerHost());
        VBox top = new VBox(header);
        top.getStyleClass().add("ade-center-top");
        AdeChatSide focused = new AdeChatSide(new BorderPane(), composer, header, top);
        // The split view's other side has its own header; the one PR banner sits under the focused side's.
        AdeSessionHeader otherHeader = new AdeSessionHeader(headerHost());
        VBox otherTop = new VBox(otherHeader);
        otherTop.getStyleClass().add("ade-center-top");
        AdeChatSide parked =
                new AdeChatSide(new BorderPane(), new AdeComposer(this::send, this::stop), otherHeader, otherTop);
        this.sides = new AdeSides(focused, parked, new AdeSplitView(focused.center, parked.center, this::focusSide));
        this.choices = new AdeAgentChoices(choicesHost());
        for (AdeChatSide side : List.of(focused, parked)) {
            // The side object stays the side; which one is focused swaps (AdeSides).
            side.composer.setOnPick((kind, id) -> {
                AdeChat shown = side.shownChat;
                if (shown != null) {
                    choices.pick(shown, kind, id);
                }
            });
        }
        this.idle = new AdeIdleRelease(chats, sides, () -> disposed);
        this.logs = new AdeChatLogs(logsHost(), shared.getSettings());
        this.attention = new AdeAttention(
                list, chats, sides, shared::getSettings, () -> echo, this::record, () -> window, () -> disposed);
        this.chatActions =
                new AdeChatActions(chats, sides, panes, owner::localHistory, drafts, unsent, chatActionsHost());
        panes.setPlanComments(chatActions::commentOnPlan);
        this.headerActions = new AdeHeaderActions(
                chats, sides, panes, windows, shared, owner, waysBack, worktrees, headerActionsHost());
        Function<WindowManager, AdePrHost> fake = prHostForTest;
        AdePrHost prHost = fake != null ? fake.apply(windows) : new AdePrServices(windows, shared::getSettings);
        this.pr = new AdeSessionPr(
                prHost, shared, keymap, chats, sides, panes, () -> attention.windowFocused.getAsBoolean(), prHost());
        this.prWatch = pr.watch;
        prWatch.listen(list::prSeen); // the sidebar row's pull request icon: what the watch read, no read of its own
        this.openPr = pr.open;
        focused.top.getChildren().add(pr.banner); // under the header: the pull request and its checks
        this.worktrees.uses = worktreeUses();
        for (BorderPane side : List.of(focused.center, parked.center)) {
            side.getStyleClass().add("ade-center");
            side.setAccessibleRole(AccessibleRole.PARENT);
            side.setAccessibleText(tr("ade.transcript.title"));
        }
        showEmpty();
        openCatalog();
    }

    /** Whether the catalog's open failed: New session tries it again rather than wait for good (L8). FX thread. */
    private boolean catalogFailed;

    /** Whether a failed catalog write was said in the echo area: once per window (L8). FX thread. */
    private boolean saveFailureSaid;

    /** Stops the catalog telling this window of its failed writes; null until adopted. */
    private @Nullable Runnable unwatchSaveFailures;

    /** Opens the session catalog (or takes the one open) and lists it; a failure is said and can be retried. */
    private void openCatalog() {
        shared.sessionCatalog()
                .whenComplete((opened, failure) -> Platform.runLater(() -> {
                    if (failure != null) {
                        LOG.log(Level.WARNING, "The session catalog could not be opened", failure);
                        catalogFailed = true;
                        if (!disposed) {
                            echo.error(tr("ade.catalog.failed"));
                        }
                        return;
                    }
                    adopt(opened);
                }));
    }

    /** A write of the catalog failed: the log has it, and the echo area says so once (ADE full review, L8). */
    private void saveFailed(java.io.IOException failure) {
        if (disposed || saveFailureSaid) {
            return;
        }
        saveFailureSaid = true;
        echo.error(tr("ade.catalog.saveFailed", String.valueOf(failure.getMessage())));
    }

    /** The window the dialogs go over; set as the window is built. */
    void setWindow(@Nullable Window owner) {
        this.window = owner;
        if (owner != null) {
            owner.focusedProperty().addListener((o, was, now) -> {
                prWatch.focusChanged();
                if (now && !disposed) {
                    projectsChanged(); // an IDE window opened or closed on a project meanwhile: the order may differ
                }
                // Back in front: a branch merged or committed to elsewhere may have changed what is ready to merge.
                if (now && !disposed) {
                    readyToMerge.refresh();
                }
            });
        }
    }

    /** What works out which chats are ready to merge (tests). */
    AdeReadyToMerge readyToMerge() {
        return readyToMerge;
    }

    /** The window's overlay layer: the Rewind command's picker is a card in it. */
    void setOverlay(@Nullable OverlayHost host) {
        this.overlay = host;
    }

    private void adopt(SessionCatalog opened) {
        if (disposed) {
            return;
        }
        catalog = opened;
        unobserve = opened.observe(all -> Platform.runLater(() -> listed(all)));
        unwatchSaveFailures = opened.watchSaveFailures(e -> Platform.runLater(() -> saveFailed(e)));
        listed(opened.list());
    }

    /** The catalog's chats changed (here, in an IDE window, or as it opened). FX thread. */
    private void listed(List<SessionRecord> all) {
        if (disposed) {
            return;
        }
        listedOnce = true;
        List<SessionRecord> before = records;
        records = List.copyOf(withUnlisted(all, before));
        letGoVanished(before);
        list.setRecords(records);
        readyToMerge.update(records);
        String pending = selectWhenListed;
        if (pending != null && list.select(pending)) {
            selectWhenListed = null;
        }
        String shown = sides.focused.shownId;
        if (shown != null) {
            record(shown).ifPresent(r -> {
                showInTitle(r);
                AdeChat chat = chats.get(shown);
                if (chat != null && sides.focused.view != null) {
                    // The same chat: its names, and nothing read.
                    sides.focused.header.show(r, chat.context(r).folder());
                }
                prWatch.recordChanged(r);
            });
        }
        String other = sides.otherShownId();
        if (other != null) { // the other side's header shows its chat's names too
            record(other).ifPresent(r -> {
                AdeChat chat = chats.get(other);
                if (chat != null && sides.parked.view != null) {
                    sides.parked.header.show(r, chat.context(r).folder());
                }
            });
        }
        restoreSplitWhenListed();
        Path onProject = openOnProjectWhenListed;
        if (onProject != null) {
            openOnProjectWhenListed = null;
            openOnProject(onProject);
        }
    }

    /** Whether the catalog has been listed once: the sidebar has its chats. */
    private boolean listedOnce;

    /** The project an Open ADE asked to show before the catalog was listed. */
    private @Nullable Path openOnProjectWhenListed;

    /**
     * Shows {@code project} in the sidebar (docs/ade-projects.md, section 5): its heading unfolded, and the chat shown
     * if it is one of the project's, else the project's newest chat, else its heading, with the keys. Waits for the
     * catalog's first listing.
     */
    @Override
    public void openOnProject(Path project) {
        if (disposed) {
            return;
        }
        if (!listedOnce) {
            openOnProjectWhenListed = project;
            return;
        }
        projectsChanged(); // the IDE window that asked is open on it
        AdeSessionList.Group heading = list.headingAt(project);
        if (!list.reveal(heading.key())) {
            return;
        }
        String shown = sides.focused.shownId;
        SessionRecord current = shown == null ? null : record(shown).orElse(null);
        if (current != null
                && !current.archived()
                && list.groupOf(current).key().equals(heading.key())) {
            list.select(current.id());
            return;
        }
        SessionRecord newest = list.newestIn(heading.key());
        if (newest != null) {
            list.select(newest.id()); // shows it, as a click does: no agent starts
        } else {
            list.selectGroup(heading.key());
            list.focusList();
        }
    }

    // --- Content -------------------------------------------------------------------------------------------------

    @Override
    public Region sidebar() {
        return list;
    }

    @Override
    public Region center() {
        return sides.middle;
    }

    @Override
    public ReadOnlyStringProperty title() {
        return title.getReadOnlyProperty();
    }

    @Override
    public javafx.beans.property.ReadOnlyObjectProperty<AdeController.@Nullable Place> place() {
        return place.getReadOnlyProperty();
    }

    /**
     * The window's title, its header and Show IDE window follow {@code r}, the focused side's chat (null: none): its
     * title, its folder and its project, not the project the window was opened on (ADE review 2026-12-10, U12).
     */
    private void showInTitle(@Nullable SessionRecord r) {
        place.set(r == null ? null : new AdeController.Place(AdeChat.folderOf(r), projectOf(r)));
        title.set(r == null ? "" : titleOf(r));
    }

    /** {@code r}'s project folder (not its worktree), or null for a chat with none. Pure. */
    static @Nullable Path projectOf(SessionRecord r) {
        if (r.projectFolder().isBlank()) {
            return null;
        }
        try {
            return Path.of(r.projectFolder());
        } catch (RuntimeException e) {
            return null; // a remote project's URI is no local path (#2255 review, P1)
        }
    }

    @Override
    public void register(CommandRegistry registry, AdeController.Echo echoArea) {
        // Anything said here replaces the split view's hint, so it is no longer there to clear (M6 W5).
        this.echo = new AdeController.Echo() {
            @Override
            public void say(@Nullable String text) {
                splitHint = false;
                echoArea.say(text);
            }

            @Override
            public void sayWithAction(String text, String action, Runnable run) {
                splitHint = false;
                echoArea.sayWithAction(text, action, run);
            }

            @Override
            public void error(String text) {
                splitHint = false;
                echoArea.error(text);
            }

            @Override
            public void warn(String text) {
                splitHint = false;
                echoArea.warn(text);
            }
        };
        this.registry = registry;
        registry.register(Command.of(NEW_SESSION, this::newSession));
        registry.register(Command.of(FOCUS_CHAT, attention::focusChat));
        registry.register(Command.of(PREVIOUS_CHAT, () -> step(-1)));
        registry.register(Command.of(NEXT_CHAT, () -> step(1)));
        registry.register(Command.of(STOP, this::stop));
        panes.register(registry);
        registry.register(Command.of(AdePanes.TERMINAL_OUT, attention::focusChat)); // a terminal pane's way out
        registry.register(Command.of(OPEN_SESSION, () -> onSelected(SessionCatalogActions.OPEN)));
        registry.register(Command.of(RENAME_SESSION, () -> onSelected(SessionCatalogActions.RENAME)));
        registry.register(Command.of(ARCHIVE_SESSION, () -> onSelected(SessionCatalogActions.ARCHIVE)));
        registry.register(Command.of(TOGGLE_PIN, () -> onSelected(SessionCatalogActions.PIN)));
        registry.register(Command.of(TOGGLE_UNREAD, () -> onSelected(SessionCatalogActions.UNREAD)));
        registry.register(Command.of(DELETE_SESSION, () -> onSelected(SessionCatalogActions.DELETE)));
        registry.register(Command.of(SHOW_ARCHIVED, list::toggleArchived));
        registry.register(Command.of(SEARCH_SESSIONS, logs::searchSessions));
        registry.register(Command.of(FIND_IN_TRANSCRIPT, this::findInShown));
        registry.register(Command.of(NEW_SESSION_HERE, () -> onGroup(this::newSessionIn)));
        registry.register(Command.of(OPEN_GROUP_IN_IDE, () -> onGroup(this::openGroupInIde)));
        registry.register(Command.of(TOGGLE_GROUP, () -> {
            AdeSessionList.Group g = list.selectedGroup();
            if (g == null || !g.kind().folds) {
                echo.say(tr("ade.sessions.noHeading"));
            } else {
                list.toggle(g);
            }
        }));
        registry.register(Command.of(ADD_AS_PROJECT, () -> onGroup(this::addAsProject)));
        registry.register(Command.of(NEXT_WAITING, attention::nextWaiting));
        for (int n = 1; n <= GO_TO_COUNT; n++) {
            int nth = n;
            registry.register(Command.of(GO_TO_SESSION + n, () -> attention.goToSession(nth)));
        }
        registry.register(Command.of(REWIND, chatActions::rewindShown));
        registry.register(Command.of(SEND, () -> sides.focused.composer.submit())); // the focused side's composer
        registry.register(Command.of(TOGGLE_SPLIT, this::toggleSplit));
        registry.register(Command.of(ALLOW, () -> answer("allow_once")));
        registry.register(Command.of(ALLOW_ALWAYS, () -> answer("allow_always")));
        registry.register(Command.of(REJECT, () -> answer("reject_once")));
        registry.register(Command.of(SESSION_REVIEW, headerActions::reviewSession));
        registry.register(Command.of(SESSION_OPEN_IN_IDE, headerActions::openSessionInIde));
        registry.register(Command.of(MERGE, () -> headerActions.wayBack(AdeWaysBack.Kind.MERGE)));
        registry.register(Command.of(CHERRY_PICK, () -> headerActions.wayBack(AdeWaysBack.Kind.CHERRY_PICK)));
        registry.register(Command.of(PUSH, () -> headerActions.wayBack(AdeWaysBack.Kind.PUSH)));
        registry.register(Command.of(HAND_OFF_TO_WORKTREE, () -> headerActions.handOff(true)));
        registry.register(Command.of(HAND_OFF_TO_PROJECT, () -> headerActions.handOff(false)));
        registry.register(Command.of(OPEN_PR, pr::openShown));
        registry.register(Command.of(FIX_CHECKS, pr::fixChecks));
        registry.register(Command.of(REFRESH_PR, prWatch::refresh));
        registry.register(Command.of(
                SELECT_MODE, () -> onFocusedChat(c -> choices.choose(c, AdeAgentChoices.Kind.MODE))));
        registry.register(Command.of(
                SELECT_MODEL, () -> onFocusedChat(c -> choices.choose(c, AdeAgentChoices.Kind.MODEL))));
        registry.register(Command.of(CYCLE_MODE, () -> onFocusedChat(choices::cycle)));
        cardCommand(registry, IMPLEMENT_PLAN, t -> t.turnCards().implement());
        cardCommand(registry, APPROVE_PLAN, t -> t.turnCards().approveOnly());
        cardCommand(registry, REJECT_PLAN, t -> t.turnCards().rejectFromCommand());
        cardCommand(registry, OPEN_PLAN, t -> {
            t.turnCards().openPlan();
            return true;
        });
        cardCommand(registry, REVIEW_TURN, t -> runTurnAction(t, TranscriptEvent.TurnActions::review));
        cardCommand(registry, UNDO_TURN, t -> runTurnAction(t, TranscriptEvent.TurnActions::undo));
        cardCommand(registry, RETRY_TURN, AdeTranscript::retry);
        cardCommand(registry, RECAP_FIRST, t -> t.turnCards().pressRecapButton(0));
        cardCommand(registry, RECAP_SECOND, t -> t.turnCards().pressRecapButton(1));
    }

    /** Runs {@code action} on the chat the focused side shows, or says none is open. */
    private void onFocusedChat(Consumer<AdeChat> action) {
        AdeChat shown = sides.focused.shownChat;
        if (shown == null || sides.focused.view == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        action.accept(shown);
    }

    /**
     * Registers a card command: {@code run} on the shown chat's transcript while {@link #unavailable} has no reason
     * against it, the reason in the echo area otherwise. {@code run} returns false when it did nothing (a plan that
     * has shown too briefly, or one with no mode to carry it out in).
     */
    private void cardCommand(CommandRegistry registry, String id, Predicate<AdeTranscript> run) {
        registry.register(Command.of(id, () -> {
            AdeTranscript shown = sides.focused.view;
            String why = unavailable(id);
            if (shown == null || why != null) {
                echo.say(why != null ? why : tr("ade.session.noneOpen"));
            } else if (!run.test(shown)) {
                echo.say(tr("ade.cards.notNow"));
            }
        }));
    }

    /** Runs one of the wrap-up card's {@code TurnActions}; false when it shows none. */
    private static boolean runTurnAction(AdeTranscript shown, Function<TranscriptEvent.TurnActions, Runnable> action) {
        TranscriptEvent.TurnActions actions = shown.turnCards().turnActions();
        if (actions == null) {
            return false;
        }
        action.apply(actions).run();
        return true;
    }

    /** The card commands' reasons (a card that does not show), then the header's ({@link AdeHeaderActions#reason}). */
    @Override
    public @Nullable String unavailable(String id) {
        AdeTranscript shown = sides.focused.view;
        AdeTurnCards cards = shown == null ? null : shown.turnCards();
        String key = switch (id) {
            case IMPLEMENT_PLAN, APPROVE_PLAN, REJECT_PLAN, OPEN_PLAN ->
                cards != null && cards.planWaits() ? null : "ade.cards.why.noPlan";
            case REVIEW_TURN, UNDO_TURN ->
                cards != null && cards.turnActions() != null ? null : "ade.cards.why.noFiles";
            case RECAP_FIRST -> cards != null && cards.recapButtons() >= 1 ? null : "ade.cards.why.noButton";
            case RECAP_SECOND -> cards != null && cards.recapButtons() >= 2 ? null : "ade.cards.why.noButton";
            case RETRY_TURN -> shown != null && shown.canRetry() ? null : "ade.cards.why.noRetry";
            default -> null;
        };
        return key != null ? tr(key) : headerActions.reason(id);
    }

    /** Told when what the card commands can act on may have changed: the window's menu bar reads it again. */
    private Runnable availabilityChanged = () -> {};

    @Override
    public void setOnAvailabilityChanged(Runnable changed) {
        this.availabilityChanged = changed;
    }

    @Override
    public AdeController.Panes panes() {
        return panes;
    }

    /** What the transcript logs need from this window. */
    private AdeChatLogs.Host logsHost() {
        return new AdeChatLogs.Host() {
            @Override
            public void onCatalog(Consumer<SessionCatalog> task) {
                shared.sessionCatalog(task);
            }

            @Override
            public @Nullable SessionCatalog catalog() {
                return catalog;
            }

            @Override
            public List<SessionRecord> records() {
                return records;
            }

            @Override
            public String titleOf(SessionRecord record) {
                return AdeSessions.titleOf(record);
            }

            @Override
            public void say(@Nullable String text) {
                echo.say(text);
            }

            @Override
            public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
                owner.promptText(title, label, initial, onAccept);
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public void showFound(SessionRecord record, String query) {
                show(record);
                list.select(record.id());
                findIn(sides.focused.center.getCenter(), query);
            }

            @Override
            public void openLocation(com.editora.agent.AcpJson.Location location) {
                windows.openInIde(Path.of(location.path()), location.line() == null ? 0 : location.line());
            }
        };
    }

    /** {@code ade.transcript.find}: the find bar over the transcript shown, a closed chat's included. */
    private void findInShown() {
        Node shown = sides.focused.center.getCenter();
        AdeTranscript view = shown instanceof AdePastChat past ? past.transcript() : sides.focused.view;
        if (view == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        view.openFind();
    }

    /** Finds {@code query} in {@code shown}: a chat's transcript, or a closed chat's once its log is read. */
    private void findIn(@Nullable Node shown, String query) {
        if (shown instanceof AdePastChat past) {
            past.find(query);
        } else if (shown instanceof AdeTranscript view) {
            view.find(query);
        }
    }

    /** The side panes (tests). */
    AdePanes sidePanes() {
        return panes;
    }

    @Override
    public List<@Nullable String> menuRows() {
        List<@Nullable String> rows = new ArrayList<>();
        rows.add(NEW_SESSION);
        rows.add(OPEN_SESSION);
        rows.add(null);
        rows.add(RENAME_SESSION);
        rows.add(TOGGLE_PIN);
        rows.add(TOGGLE_UNREAD);
        rows.add(ARCHIVE_SESSION);
        rows.add(DELETE_SESSION);
        rows.add(SHOW_ARCHIVED);
        rows.add(SEARCH_SESSIONS);
        rows.add(null);
        rows.add(AdeChrome.submenu(BRANCH_MENU));
        rows.add(AdeChrome.submenu(PR_MENU));
        rows.add(AdeChrome.submenu(CARDS_MENU));
        rows.add(AdeChrome.submenu(AGENT_MENU));
        rows.add(null);
        rows.add(PREVIOUS_CHAT);
        rows.add(NEXT_CHAT);
        rows.add(NEXT_WAITING);
        rows.add(FOCUS_CHAT);
        rows.add(TOGGLE_SPLIT);
        rows.add(STOP);
        rows.add(REWIND);
        return rows;
    }

    /** The Session menu's Branch submenu: the shown session's review and its ways back (smoke S13 of the M6 checks). */
    static final String BRANCH_MENU = "ade.menu.branch";

    /** The Session menu's Pull Request submenu. */
    static final String PR_MENU = "ade.menu.pr";

    /** The Session menu's Plan and Turn submenu: the transcript cards' commands (KBD-01). */
    static final String CARDS_MENU = "ade.menu.cards";

    /** The Session menu's Mode and Model submenu: the focused chat's mode and model (docs/ade-sessions.md). */
    static final String AGENT_MENU = "ade.menu.agent";

    @Override
    public List<AdeChrome.MenuDef> menuSubmenus() {
        List<@Nullable String> branch = new ArrayList<>(List.of(SESSION_REVIEW, MERGE, CHERRY_PICK, PUSH));
        branch.add(null);
        branch.addAll(List.of(HAND_OFF_TO_WORKTREE, HAND_OFF_TO_PROJECT));
        branch.add(null);
        branch.add(SESSION_OPEN_IN_IDE);
        List<@Nullable String> cards = new ArrayList<>(List.of(IMPLEMENT_PLAN, APPROVE_PLAN, REJECT_PLAN, OPEN_PLAN));
        cards.add(null);
        cards.addAll(List.of(REVIEW_TURN, UNDO_TURN, RETRY_TURN));
        cards.add(null);
        cards.add(FIND_IN_TRANSCRIPT);
        return List.of(
                new AdeChrome.MenuDef(BRANCH_MENU, branch),
                new AdeChrome.MenuDef(PR_MENU, new ArrayList<>(List.of(OPEN_PR, FIX_CHECKS, REFRESH_PR))),
                new AdeChrome.MenuDef(CARDS_MENU, cards),
                new AdeChrome.MenuDef(AGENT_MENU, agentRows()));
    }

    private static List<@Nullable String> agentRows() {
        List<@Nullable String> rows = new ArrayList<>(List.of(SELECT_MODE, CYCLE_MODE));
        rows.add(null);
        rows.add(SELECT_MODEL);
        return rows;
    }

    /** Every command row of the Session menu and its submenus, separators and submenu rows left out (tests). */
    List<String> allMenuCommands() {
        List<String> out = new ArrayList<>();
        java.util.function.Consumer<List<@Nullable String>> add = rows -> {
            for (String row : rows) {
                if (row != null
                        && !row.equals(AdeChrome.submenu(BRANCH_MENU))
                        && !row.equals(AdeChrome.submenu(PR_MENU))
                        && !row.equals(AdeChrome.submenu(CARDS_MENU))
                        && !row.equals(AdeChrome.submenu(AGENT_MENU))) {
                    out.add(row);
                }
            }
        };
        add.accept(menuRows());
        for (AdeChrome.MenuDef sub : menuSubmenus()) {
            add.accept(sub.rows());
        }
        return out;
    }

    @Override
    public boolean mayClose() {
        int working = working();
        if (working > 0
                && !Confirm.ask(
                        window,
                        tr("ade.close.working.title"),
                        tr(working == 1 ? "ade.close.working.message.one" : "ade.close.working.message.many", working),
                        tr("ade.close.working.action"))) {
            return false;
        }
        // The side panes' terminals end with the window, as an IDE window's do: asked first (round 2, K1).
        List<String> busy = panes.busyTerminals(null);
        return busy.isEmpty()
                || Confirm.ask(
                        window, TerminalCoordinator.endTerminalsQuestion(busy, tr("terminal.closeWindow.confirm")));
    }

    /** What the side panes' terminals are running, "title (program)" each: for the IDE's quit question (K1). */
    List<String> busyTerminals() {
        return disposed ? List.of() : panes.busyTerminals(null);
    }

    /**
     * Asks before chat {@code id} goes (archive, delete) when the Terminal pane's terminal of a folder no other chat
     * works in runs something, which its going ends; true goes ahead. Nothing is asked when nothing runs, or when
     * Settings does not ask before ending a busy terminal (ADE review 2026-12 round 2, K1).
     */
    private boolean mayEndTerminalsOf(String id, String header, String action) {
        Set<Path> keep = liveFolders(id);
        Path shownFolder = panes.folder(); // the pane keeps the folder it shows; not when that chat is the one going
        if (shownFolder != null && !id.equals(sides.focused.shownId)) {
            keep.add(shownFolder);
        }
        List<String> busy = panes.busyTerminals(keep);
        return busy.isEmpty()
                || Confirm.ask(
                        window,
                        new Confirm.Question(
                                tr("terminal.close.title"), header, "• " + String.join("\n• ", busy), action));
    }

    /** How many of the chats run here have a turn running. */
    int working() {
        int n = 0;
        for (AdeChat c : chats.values()) {
            if (c.session != null && c.session.transcript().busy()) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        // Every step runs even when one throws: else agents and terminals would outlive the window (round 2, K4).
        CloseSteps steps = new CloseSteps();
        steps.run(logs::flushAll); // what the chats showed since the last write reaches their logs
        AdeTranscript shown = sides.focused.view;
        if (shown != null) {
            steps.run(shown::detach);
        }
        steps.run(sides::clearParked);
        steps.run(idle::stop);
        steps.run(panes::dispose);
        steps.run(paneServices::dispose);
        steps.run(readyToMerge::dispose);
        steps.run(pr::dispose);
        steps.run(this::unfollowBusy);
        steps.run(chatActions::disposeQueues); // a queued prompt never goes to an agent the window stops
        // Forgotten before their agents stop: a session's dispose reports its activity, which must not find the chat
        // and mark it working again after the idle below (ADE review 2026-12, M1).
        List<AdeChat> given = List.copyOf(chats.values());
        chats.clear();
        for (AdeChat c : given) {
            AgentSession s = c.session;
            if (s != null) {
                steps.run(() -> {
                    try {
                        KeepAwake.set(s, false); // its turn ends with it
                        if (s.transcript().busy()) {
                            update(c.id, r -> r.withStatus(SessionRecord.Status.IDLE));
                        }
                    } finally {
                        s.dispose(); // its agent stops; the catalog keeps the chat
                    }
                });
            }
        }
        Runnable stop = unobserve;
        if (stop != null) {
            steps.run(stop);
        }
        Runnable unwatch = unwatchSaveFailures;
        if (unwatch != null) {
            steps.run(unwatch);
        }
        Runnable unlisten = unlistenProjects;
        if (unlisten != null) {
            unlistenProjects = null;
            steps.run(unlisten);
        }
        steps.run(owner::shutdown);
        steps.rethrow();
    }

    /**
     * Gives the sidebar the IDE's project list and the projects an IDE window shows now; the list places the chats again
     * only when either changed. FX thread.
     */
    void projectsChanged() {
        if (disposed) {
            return;
        }
        Set<String> open = new HashSet<>();
        for (MainController mc : windows.liveControllers()) {
            if (mc.windowProject != null) {
                open.add(mc.windowProject.id());
            }
        }
        list.setProjects(shared.projects().list(), open);
    }

    // --- the list's actions --------------------------------------------------------------------------------------

    private enum SessionCatalogActions {
        OPEN,
        RENAME,
        ARCHIVE,
        PIN,
        UNREAD,
        DELETE
    }

    private void onSelected(SessionCatalogActions action) {
        SessionRecord r = list.selected();
        if (r == null) {
            echo.say(tr("ade.session.noneSelected"));
            return;
        }
        switch (action) {
            case OPEN -> open(r);
            case RENAME -> rename(r);
            case ARCHIVE -> archive(r, !r.archived());
            case PIN -> update(r.id(), x -> x.withPinned(!x.pinned()));
            case UNREAD -> update(r.id(), x -> x.withUnread(!x.unread()));
            case DELETE -> delete(r);
        }
    }

    private AdeSessionList.Actions listActions() {
        return new AdeSessionList.Actions() {
            @Override
            public void selected(@Nullable SessionRecord record) {
                if (record == null) {
                    showEmpty();
                } else {
                    show(record);
                }
            }

            @Override
            public void open(SessionRecord record) {
                AdeSessions.this.open(record);
            }

            @Override
            public void rename(SessionRecord record) {
                AdeSessions.this.rename(record);
            }

            @Override
            public void archive(SessionRecord record, boolean archived) {
                AdeSessions.this.archive(record, archived);
            }

            @Override
            public void delete(SessionRecord record) {
                AdeSessions.this.delete(record);
            }

            @Override
            public void togglePin(SessionRecord record) {
                update(record.id(), x -> x.withPinned(!x.pinned()));
            }

            @Override
            public void toggleUnread(SessionRecord record) {
                update(record.id(), x -> x.withUnread(!x.unread()));
            }

            @Override
            public void newSession() {
                AdeSessions.this.newSession();
            }

            @Override
            public void newSessionIn(AdeSessionList.Group group) {
                AdeSessions.this.newSessionIn(group);
            }

            @Override
            public void openInIde(AdeSessionList.Group group) {
                openGroupInIde(group);
            }

            @Override
            public void addAsProject(AdeSessionList.Group group) {
                AdeSessions.this.addAsProject(group);
            }

            @Override
            public void showPr(SessionRecord record) {
                // The row was selected, so the chat is shown and the watch follows it: the PR pane shows its pull
                // request.
                CommandRegistry r = registry;
                if (r != null && !"pr".equals(panes.shown())) {
                    r.run(AdeController.paneCommand("pr"));
                }
            }
        };
    }

    /** Runs {@code action} on the project or folder of the sidebar's row; says so when there is none. */
    private void onGroup(Consumer<AdeSessionList.Group> action) {
        AdeSessionList.Group g = list.focusedGroup();
        if (g == null) {
            echo.say(tr("ade.sessions.noHeading"));
            return;
        }
        action.accept(g);
    }

    /**
     * New session in {@code group}'s project or folder, the focus in First prompt: its +, its menu's New Session Here,
     * the command.
     */
    void newSessionIn(AdeSessionList.Group group) {
        newSession(places(group, true));
    }

    /**
     * What the New session dialog's Project combo offers (docs/ade-projects.md, section 3): the IDE's projects and the
     * other folders in the sidebar's order, then the folders an IDE window has open that are neither, then no project.
     * Chosen: {@code from}'s, else the focused sidebar row's, else the shown chat's project or folder, else the window's
     * project, else the first project.
     */
    AdeNewSessionDialog.Places places(AdeSessionList.@Nullable Group from, boolean toPrompt) {
        List<AdeNewSessionDialog.Choice> choices = new ArrayList<>();
        for (AdeSessionList.Group g : list.headings()) {
            Path f = AdeProjects.pathOf(g.folder());
            if (f != null) {
                choices.add(new AdeNewSessionDialog.Choice(g.name(), f, g.kind() == AdeSessionList.Kind.PROJECT));
            }
        }
        List<Path> suggested = suggestedFolders();
        for (Path f : suggested) {
            if (choices.stream().noneMatch(c -> c.is(f))) {
                choices.add(AdeNewSessionDialog.Choice.folder(f));
            }
        }
        AdeNewSessionDialog.Choice none = AdeNewSessionDialog.Choice.none();
        choices.add(none);
        AdeNewSessionDialog.Choice chosen = choiceFor(choices, from);
        if (chosen == null) {
            chosen = choiceFor(choices, list.focusedGroup());
        }
        String shown = sides.focused.shownId;
        if (chosen == null && shown != null) {
            chosen = record(shown).map(r -> choiceFor(choices, list.groupOf(r))).orElse(null);
        }
        Path ours = windowProject.get();
        if (chosen == null && ours != null) {
            chosen = choices.stream().filter(c -> c.is(ours)).findFirst().orElse(null);
        }
        if (chosen == null) {
            chosen = choices.stream()
                    .filter(AdeNewSessionDialog.Choice::project)
                    .findFirst()
                    .orElse(choices.getFirst());
        }
        return new AdeNewSessionDialog.Places(choices, chosen, toPrompt);
    }

    /** The combo's entry for {@code group}'s project or folder; null for none, or a heading that is neither. */
    private static AdeNewSessionDialog.@Nullable Choice choiceFor(
            List<AdeNewSessionDialog.Choice> choices, AdeSessionList.@Nullable Group group) {
        if (group == null) {
            return null;
        }
        return switch (group.kind()) {
            case NO_PROJECT ->
                choices.stream().filter(c -> c.folder() == null).findFirst().orElse(null);
            case PROJECT, FOLDER -> {
                Path f = AdeProjects.pathOf(group.folder());
                yield f == null
                        ? null
                        : choices.stream().filter(c -> c.is(f)).findFirst().orElse(null);
            }
            default -> null;
        };
    }

    /**
     * Adds {@code group}'s folder, an Other folders heading, to the IDE's projects, as the IDE's Open Folder would:
     * named for the folder, saved, and seen at once by every IDE window and this list, where its chats then list under
     * it (decision 2 of docs/ade-projects.md: the ADE never adds one unasked). The new project's heading is selected.
     */
    void addAsProject(AdeSessionList.Group group) {
        if (group.kind() != AdeSessionList.Kind.FOLDER) {
            echo.say(tr("ade.sessions.notAFolderHeading"));
            return;
        }
        Path root = AdeNewSessionDialog.folderOf(group.folder());
        if (root == null) {
            echo.say(tr("ade.sessions.folderGone", group.folder()));
            return;
        }
        String name = root.getFileName() == null
                ? root.toString()
                : root.getFileName().toString();
        com.editora.config.Project p = shared.projects().createOrGet(name, root);
        shared.saveProjectsQueued(); // the listener has refilled the list by now, as it does every IDE window's menus
        list.selectGroup(AdeSessionList.projectKey(p));
        echo.say(tr("ade.sessions.addedAsProject", p.name()));
    }

    /** Opens {@code group}'s project or folder in an IDE window (the window on it, opened when none is). */
    private void openGroupInIde(AdeSessionList.Group group) {
        if (group.folder().isBlank()) {
            echo.say(tr("ade.sessions.noFolder"));
            return;
        }
        com.editora.config.Project p = group.projectId() == null
                ? null
                : list.projects().stream()
                        .filter(x -> x.id().equals(group.projectId()))
                        .findFirst()
                        .orElse(null);
        Path root = p != null ? p.rootPath() : AdeNewSessionDialog.folderOf(group.folder());
        if (root == null) {
            echo.say(tr("ade.sessions.folderGone", group.folder()));
            return;
        }
        windows.showIde(root);
    }

    // --- showing a chat --------------------------------------------------------------------------------------------

    /**
     * Shows {@code record} in the middle column: its transcript when the chat runs (here or in an IDE window), else
     * what it is with an Open button — selecting a chat never starts an agent.
     */
    void show(SessionRecord record) {
        if (splitHint) {
            echo.say(null); // the split's "pick a session" hint is done (M6 smoke W5)
        }
        AdeChat chat = current(record);
        if (chat == null) {
            showClosed(record);
            return;
        }
        showChat(chat, record);
    }

    /**
     * The chat {@code record} is run as now: the one made here, or the IDE window's that runs it live. A chat shown
     * from an IDE window is dropped once that window no longer runs it (a New Session or a resume there replaced it,
     * or the window closed), so it is never sent another chat's prompts (ADE review 2026-12, H1).
     */
    private @Nullable AdeChat current(SessionRecord record) {
        AdeChat chat = chats.get(record.id());
        if (chat != null && chat.ide != null && !AdeChat.runsInIde(chat.ide, record.acpSessionId())) {
            chats.remove(record.id());
            panes.chatsChanged(); // round 2, K6
            chat = null;
        }
        String acp = record.acpSessionId();
        AgentSession own = chat == null ? null : chat.session;
        if (own != null
                && acp != null
                && !own.runsOrStarts(acp)
                && !own.transcript().busy()) {
            // Its agent here is gone (a failed or declined resume, an agent that ended, an idle release) and an IDE
            // window runs the chat now, or is starting it: shown from there, never resumed a second time here, which
            // would put two agents on one session (ADE review 2026-12 round 2, A2).
            AgentCoordinator live = windows.liveIdeChat(acp);
            if (live != null) {
                own.dispose();
                chats.remove(record.id());
                idle.forget(record.id());
                AdeChat fromIde = ideChat(record);
                // As ideWindowClosed does: the panes let go of what only the dropped session held, and a parked side
                // that showed its dead transcript shows the IDE window's (ADE full review 2026-12-10, L10).
                panes.chatsChanged();
                if (fromIde != null && sides.otherShows(record.id()) && !sides.inParked()) {
                    onParked(() -> showChat(fromIde, record));
                }
                return fromIde;
            }
        }
        return chat != null ? chat : ideChat(record);
    }

    /** The chat an IDE window runs live as {@code record}'s agent session, shown from that window; or null. */
    private @Nullable AdeChat ideChat(SessionRecord record) {
        String acp = record.acpSessionId();
        AgentCoordinator live = acp == null ? null : windows.liveIdeChat(acp);
        if (live == null) {
            return null;
        }
        AdeChat chat = new AdeChat(record.id(), live);
        chats.put(record.id(), chat);
        return chat;
    }

    private void showChat(AdeChat chat, SessionRecord record) {
        if (shownOnOtherSide(chat.id)) {
            return;
        }
        AdeTranscript old = sides.focused.view;
        if (old != null && sides.focused.shownChat == chat && sides.focused.center.getCenter() != null) {
            return; // already shown
        }
        if (old != null) {
            old.detach();
        }
        keepDraft();
        followBusy(chat);
        AdeTranscript transcript = new AdeTranscript(chat.transcript(), loc -> {
            Path file = Path.of(loc.path());
            windows.openInIde(file, loc.line() == null ? 0 : loc.line());
        });
        transcript.setOnOpenLink(windows::openUrlFromAde);
        transcript.setPlanHost(chatActions.planHost(chat));
        transcript.setOnRewind(turn -> chatActions.rewind(chat, turn));
        transcript.turnCards().setAsker(new AdeRecapAsker(chatActions.recapHost(chat)));
        transcript.setOnAvailabilityChanged(() -> {
            if (sides.focused.view == transcript) {
                availabilityChanged.run();
            }
        });
        transcript.attach();
        VBox.setVgrow(transcript, Priority.ALWAYS);
        sides.focused.view = transcript;
        availabilityChanged.run();
        sides.focused.shownId = chat.id;
        sides.focused.shownChat = chat;
        restoreDraft(chat.id);
        chatActions.follow(chat, sides.focused.composer); // its @ and / lists, prompts, queue, context and usage
        sides.focused.composer.setBusy(chat.transcript().busy());
        sides.focused.composer.setAgent(
                chat.ide != null ? tr("ade.composer.agentInIde", chat.agentName()) : chat.agentName());
        showChoices(sides.focused.composer, chat);
        sides.focused.center.setTop(sides.focused.top);
        sides.focused.center.setCenter(transcript);
        sides.focused.center.setBottom(sides.focused.composer);
        AdePane.Context context = chat.context(record);
        sides.focused.header.show(record, context.folder()); // this side's header
        // On the other side's chat, followFocused points the panes and the watch at the focused side's.
        if (!sides.inParked()) {
            panes.followChat(context);
            prWatch.follow(record, context.folder());
        }
        showInTitle(record);
        if (record.unread()) {
            update(record.id(), r -> r.withUnread(false));
        }
        String waiting = unsent.remove(chat.id);
        if (waiting != null) {
            String typed = sides.focused.composer.text();
            sides.focused.composer.setText(typed.isBlank() ? waiting : typed + "\n\n" + waiting);
            echo.say(tr("ade.plan.notSent"));
        }
        idle.changed();
    }

    private void showClosed(SessionRecord record) {
        if (shownOnOtherSide(record.id())) {
            return;
        }
        keepDraft();
        detachView();
        if (!sides.inParked()) {
            panes.followChat(previewContext(record)); // the folder panes show the folder the preview names (W4)
        }
        sides.focused.shownId = record.id();
        // Shown read-only from its transcript log; Open, or a first prompt, resumes it (U17).
        AdePastChat past = logs.closedView(record, () -> open(record));
        VBox.setVgrow(past, Priority.ALWAYS);
        sides.focused.center.setTop(null);
        sides.focused.center.setCenter(past);
        restoreDraft(record.id());
        sides.focused.composer.setBusy(false);
        sides.focused.composer.setAgent(AcpAgentRegistry.from(record.agentId()).displayName());
        sides.focused.center.setBottom(sides.focused.composer);
        showInTitle(record);
        idle.changed();
    }

    /** The transcript every unopened chat's preview gives the panes: empty, as nothing of the chat runs here. */
    private final TranscriptModel previewTranscript = new TranscriptModel();

    /**
     * What the side panes follow while an unopened chat's preview shows: its folder and record, no session (M6 Windows
     * smoke W4: Files, Run / Test and Problems said no session was open beside a preview that names the folder).
     */
    private AdePane.Context previewContext(SessionRecord record) {
        return new AdePane.Context(previewTranscript, AdeChat.folderOf(record), null, record);
    }

    private void showEmpty() {
        keepDraft();
        detachView();
        sides.focused.shownId = null;
        Region keymapCard = shared.getSettings().isKeymapChosen()
                ? null
                : AdeEmptyStates.keymapCard(keymap.activeName(), windows::chooseKeymapFromAde);
        VBox box = AdeEmptyStates.empty(
                keymap.displayChord(NEW_SESSION),
                this::newSession,
                keymapCard,
                firstRun.card(() -> echo.say(tr("ade.ai.turnedOn"))),
                firstRun.agentsLine());
        sides.focused.center.setTop(null);
        sides.focused.center.setCenter(box);
        sides.focused.center.setBottom(null);
        showInTitle(null);
        idle.changed();
    }

    @Override
    public void settingsApplied() {
        firstRun.refresh(); // AI turned on or off here or in an IDE window: the empty state's card follows
        if (!disposed) {
            list.setNewSessionChord(keymap.displayChord(NEW_SESSION)); // a keymap switch (P15)
        }
        if (!disposed && sides.focused.shownId == null) {
            showEmpty(); // the New session chord, and the keymap question once it is answered
        }
        if (!disposed && sides.middle.isOpen() && sides.parked.shownId == null) {
            onParked(this::showEmpty);
        }
    }

    private void detachView() {
        sides.focused.shownChat = null;
        sides.focused.composer.unfollow(); // what is attached waits for the chat it was attached for
        unfollowBusy();
        AdeTranscript old = sides.focused.view;
        if (old != null) {
            old.detach();
            sides.focused.view = null;
            availabilityChanged.run();
        }
        sides.focused.header.show(null, null); // this side's header
        if (!sides.inParked()) { // the PR watch and the panes follow the focused side only
            panes.follow(null);
            prWatch.follow(null, null);
        }
    }

    /**
     * The composer's Send/Stop follows the shown chat's turns from its transcript: a chat an IDE window runs tells
     * the ADE nothing else, so its turns would leave the composer as it was when shown (ADE review 2026-12, M2).
     */
    private void followBusy(AdeChat chat) {
        unfollowBusy();
        TranscriptModel model = chat.transcript();
        // This side's, which stays with it when the focus moves to the other side.
        AdeComposer side = sides.focused.composer;
        AdeSessionHeader sideHeader = sides.focused.header; // and its header
        // attach replays what the chat kept (answered requests, the last Busy): showChat sets the composer and the
        // choices itself, so only live events act (ADE full review 2026-12-10, T1: a replayed settle moved on to
        // another waiting chat; T2: a replayed Busy(false) read git and the PR for the chat being left).
        boolean[] replaying = {true};
        TranscriptView follow = event -> {
            if (replaying[0]) {
                return;
            }
            if (event instanceof TranscriptEvent.Busy busy) {
                side.setBusy(busy.busy());
                if (!busy.busy()) {
                    sideHeader.refresh(); // the turn ended: its branch may have moved
                    pr.turnEnded(chat); // either side's: a merge seen during its turn archives it now
                }
            } else if (event instanceof TranscriptEvent.ModeLabel
                    || event instanceof TranscriptEvent.ModelLabel
                    || event instanceof TranscriptEvent.AgentLabel) {
                showChoices(side, chat); // a pick, the agent's own switch, a session that opened or ended
            } else if (event instanceof TranscriptEvent.PermissionSettled settled && settled.optionId() != null) {
                // After the model's broadcast: moving on detaches this very view.
                Platform.runLater(() -> attention.answered(chat));
            }
        };
        try {
            model.attach(follow);
        } finally {
            replaying[0] = false;
        }
        sides.focused.busyUnfollow = () -> model.detach(follow);
    }

    private void unfollowBusy() {
        Runnable stop = sides.focused.busyUnfollow;
        sides.focused.busyUnfollow = null;
        if (stop != null) {
            stop.run();
        }
    }

    // --- opening, starting, sending ------------------------------------------------------------------------------

    /** Sessions opened in their project folder after their worktree could not be made again (this window). */
    private final Set<String> openedWithoutWorktree = new HashSet<>();

    /**
     * Opens {@code record}: shown when it runs; else its agent session resumes here (a new one if it never ran). A
     * session whose worktree was removed gets it made again first: from its snapshot, or, with none, from its branch
     * after asking. It is never resumed in the project folder unless you choose that (docs/ade-worktrees.md, W3).
     */
    void open(SessionRecord record) {
        open(record, null);
    }

    /** As {@link #open(SessionRecord)}, then sends {@code thenSend} to it when given (a prompt to a closed chat). */
    private void open(SessionRecord record, AgentPanel.@Nullable Outgoing thenSend) {
        if (disposed) {
            return; // a restore that ended after the window closed (ADE full review 2026-12-10, L4)
        }
        if (worktrees.working(record.id())) {
            echo.say(tr("ade.worktree.busy")); // its worktree is being removed or made again (W7)
            return;
        }
        if (current(record) == null && worktreeRemoved(record) && !openedWithoutWorktree.contains(record.id())) {
            Consumer<SessionRecord> restored = back -> {
                update(
                        record.id(),
                        r -> r.withWorktree(back.worktreeFolder(), back.branch(), back.baseBranch())
                                .withWorktreeSnapshot(null));
                records = withRecord(records, back);
                open(back, thenSend);
            };
            Runnable without = () -> {
                openedWithoutWorktree.add(record.id());
                open(record, thenSend);
            };
            if (record.worktreeSnapshot() != null) {
                worktrees.restore(record, restored, without);
            } else {
                worktrees.remake(record, restored, without);
            }
            return;
        }
        AdeChat chat = current(record);
        if (chat != null && !chat.needsResume(record)) {
            showChat(chat, record);
            list.select(record.id());
            sides.focused.composer.focusInput();
            if (thenSend != null) {
                sendTo(chat, thenSend);
            }
            return;
        }
        AdeChat made = chat != null
                ? chat
                : chat(
                        record.id(),
                        AdeChat.folderOf(record),
                        AcpAgentRegistry.from(record.agentId()),
                        record.model(),
                        record.mode());
        showChat(made, record);
        list.select(record.id());
        if (record.acpSessionId() == null) {
            sides.focused.composer.focusInput(); // it never ran: the next prompt starts it
            if (thenSend != null) {
                sendTo(made, thenSend);
            }
            return;
        }
        if (resume(made, record, thenSend)) {
            sides.focused.composer.focusInput();
        } else if (thenSend != null) {
            giveBack(made, thenSend);
        }
    }

    /**
     * Resumes {@code made}'s agent session, {@code record}'s, with {@link AgentSession#resume}; then sends {@code
     * thenSend} when given. A chat whose agent was released while idle keeps its transcript on screen and says it is
     * resuming (docs/ade-sessions.md, "Idle release"). False, having said why, when it cannot resume now (the agent
     * is off, or its folder is not trusted). FX thread.
     */
    private boolean resume(AdeChat made, SessionRecord record, AgentPanel.@Nullable Outgoing thenSend) {
        String acp = java.util.Objects.requireNonNull(record.acpSessionId());
        AgentSession session = java.util.Objects.requireNonNull(made.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            aiOff(); // as send says: no agent process while the agent is off
            return false;
        }
        Path folder = made.place == null ? null : made.place.folder();
        if (folder != null && !trustFor(record.id(), folder)) {
            session.transcript().add(new TranscriptEvent.Line(tr("status.agent.untrusted", folder.toString())));
            return false;
        }
        AgentSessionHistory.Entry entry = new AgentSessionHistory.Entry(
                acp,
                folder == null ? record.projectFolder() : folder.toString(),
                record.title(),
                record.updatedAt() / 1000,
                record.agentId());
        boolean wasReleased = idle.unmarkReleased(record.id());
        SessionRecord.Status before = record.status();
        if (wasReleased) {
            resuming(made, true);
            echo.say(tr(thenSend == null ? "ade.session.resuming" : "ade.session.resumingSend", titleOf(record)));
        }
        // A chat shown closed starts with what its log shows; the resume keeps it, or the agent's replay replaces it.
        boolean filled =
                !wasReleased && session.transcript().entries().isEmpty() && logs.fill(record, session.transcript());
        session.resume(entry, wasReleased || filled, failure -> {
            resuming(made, false);
            // A resume is no turn: what the replay reported as working goes back to what the chat was.
            SessionRecord.Status back = before == SessionRecord.Status.WORKING ? SessionRecord.Status.IDLE : before;
            update(record.id(), r -> r.status() == SessionRecord.Status.WORKING ? r.withStatus(back) : r);
            if (failure != null) {
                String message =
                        String.valueOf(AgentCoordinator.rootCause(failure).getMessage());
                session.transcript().add(new TranscriptEvent.Line(tr("ade.session.resumeFailed", message)));
                update(record.id(), r -> r.withStatus(SessionRecord.Status.FAILED));
                if (wasReleased) {
                    idle.markReleased(record.id()); // tried again, it still keeps what it shows
                }
                if (thenSend != null) {
                    giveBack(made, thenSend);
                }
            } else {
                if (wasReleased) {
                    echo.say(tr("ade.session.resumed", titleOf(record))); // not "resuming" for good (M6 S16)
                }
                if (thenSend != null && chats.get(made.id) == made) {
                    sendTo(made, thenSend);
                }
            }
        });
        return true;
    }

    /** Shows on the side showing {@code chat}, if one does, that its agent is resuming ({@code on}) or back. */
    private void resuming(AdeChat chat, boolean on) {
        AdeComposer side = composerOf(chat.id);
        AgentSession session = chat.session;
        if (side != null && session != null) {
            String name = session.agent().displayName();
            side.setAgent(on ? tr("ade.session.resumingAgent", name) : name);
        }
    }

    /** Whether {@code r} worked in a worktree that is gone now: a snapshot, branch or base kept, and no folder. */
    private static boolean worktreeRemoved(SessionRecord r) {
        return !AdeWorktreeCap.hasWorktree(r)
                && (r.worktreeSnapshot() != null
                        || (r.branch() != null && !r.branch().isBlank())
                        || (r.baseBranch() != null && !r.baseBranch().isBlank()));
    }

    /** What this window knows about a session's worktree that git does not (W2, W4). FX thread. */
    private AdeWorktreeFlow.Uses worktreeUses() {
        return new AdeWorktreeFlow.Uses() {
            @Override
            public boolean back(SessionRecord record, Path folder) {
                Path tree = folder.toAbsolutePath().normalize();
                AdeChat chat = chats.get(record.id());
                Path at = chat == null || chat.place == null ? null : chat.place.folder();
                if (chat != null
                        && (at == null || at.toAbsolutePath().normalize().startsWith(tree))) {
                    // Opened again since it was archived, and works there: a chat handed off to its project folder
                    // is live, but not in this worktree (merge rehearsal 2026-12-09, clash 16).
                    return true;
                }
                for (Path live : liveFolders()) {
                    if (live.startsWith(tree) || tree.startsWith(live)) {
                        return true; // another chat works there
                    }
                }
                return false;
            }

            @Override
            public List<Path> unsaved(Path folder) {
                List<Path> out = new ArrayList<>();
                for (EditorBuffer b : windows.buffersAtOrUnder(folder)) {
                    Path path = b.getPath();
                    if (path != null && !b.isDisposed() && b.isDirty()) {
                        out.add(path);
                    }
                }
                return out;
            }

            @Override
            public boolean ideWindowOn(Path folder) {
                return windows.ideWindowIn(folder); // a window on a module inside the worktree too (W13)
            }
        };
    }

    /**
     * A chat run here as {@code id}, in {@code folder}, talking to {@code agent}, which is put in {@code model} and
     * {@code mode} each time it starts (null: its own default; docs/ade-sessions.md, "Mode and model").
     */
    private AdeChat chat(
            String id,
            @Nullable Path folder,
            AcpAgentRegistry.AgentDef agent,
            @Nullable String model,
            @Nullable String mode) {
        AdeChatPlace place = new AdeChatPlace(owner, folder);
        AgentSession session = place.bind(new AgentSession(place, AtomicFileWrite.systemFileOperations()));
        session.setAgent(agent);
        session.startWith(model, mode);
        AdeChat chat = new AdeChat(id, session, place);
        chats.put(id, chat);
        logs.track(id, session.transcript()); // what it shows is written to sessions/<id>.jsonl (U17)
        // A file the agent wrote: the header reads its counts again once the writes are quiet, never per write, and
        // so does the Diff pane when it follows the chat (M6 Windows smoke W3).
        AgentChangeSets changes = session.changes();
        if (changes != null) {
            changes.setOnChanged(() -> Platform.runLater(() -> {
                if (chats.get(chat.id) != chat) {
                    return;
                }
                AdeSessionHeader at = headerOf(chat.id); // either side of the split view
                if (at != null) {
                    at.changedSoon();
                }
                panes.filesChanged(session);
            }));
        }
        return chat;
    }

    /** The folders the chats this window holds work in, normalized: a side pane's terminal is kept for them. */
    private Set<Path> liveFolders() {
        return liveFolders(null);
    }

    /** As {@link #liveFolders()}, leaving chat {@code without} out (null: none). */
    private Set<Path> liveFolders(@Nullable String without) {
        Set<Path> out = new HashSet<>();
        for (AdeChat c : chats.values()) {
            if (c.id.equals(without)) {
                continue;
            }
            AdeChatPlace place = c.place;
            Path f = place != null
                    ? place.folder()
                    : record(c.id).map(AdeChat::folderOf).orElse(null);
            if (f != null) {
                out.add(f.toAbsolutePath().normalize());
            }
        }
        return out;
    }

    /**
     * {@code agent.newSession}: asks for a project, an agent and a first prompt, then starts the chat. From a heading
     * the list has the keys on, the dialog opens on its project with the keys in First prompt.
     */
    void newSession() {
        if (catalog == null) {
            echo.say(tr("ade.catalog.opening"));
            if (catalogFailed) {
                catalogFailed = false;
                openCatalog(); // tried again, not "still loading" for good (L8)
            }
            return;
        }
        newSession(places(null, list.headingFocused()));
    }

    private void newSession(AdeNewSessionDialog.Places places) {
        if (catalog == null) {
            echo.say(tr("ade.catalog.opening"));
            return;
        }
        lastPlaces = places;
        Function<List<Path>, Optional<AdeNewSessionDialog.Request>> asked = askNewSession;
        Optional<AdeNewSessionDialog.Request> request = asked != null
                ? asked.apply(places.folders())
                : AdeNewSessionDialog.ask(
                        window,
                        places,
                        AcpAgentRegistry.from(shared.getSettings().getAgentClient()),
                        folder -> AdeWorktreeChoice.remembered(records, folder),
                        agent -> AdeAgentChoices.offer(shared.getSettings(), agent),
                        firstRun);
        request.ifPresent(this::start);
    }

    /**
     * Starts the chat {@code request} asks for: in a worktree of its own when it asks for one (made first; when it
     * cannot be, nothing starts and the echo area offers to start without one), recorded in the catalog, shown, and
     * sent its first prompt if any.
     */
    void start(AdeNewSessionDialog.Request request) {
        firstRun.refresh();
        if (!firstRun.isOn()) {
            aiOff(); // no chat that cannot run (U1): the dialog's Start waits for AI too
            return;
        }
        rememberStartChoices(request);
        Path folder = request.folder();
        if (request.worktree() && folder != null) {
            Runnable create = () -> {
                if (!disposed) { // the cap's question may outlive the window (L4)
                    worktrees.create(
                            folder,
                            request.prompt(),
                            request.branchName(),
                            request.baseBranch(),
                            made -> startIn(request, made),
                            () -> startIn(request, null));
                }
            };
            AdeWorktreeCap.Over over = AdeWorktreeCap.over(records, folder, liveIds(), AdeWorktreeCap.CAP);
            if (over == null) {
                create.run();
            } else {
                worktrees.makeRoom(over, this::worktreeChanged, create);
            }
            return;
        }
        startIn(request, null);
    }

    /**
     * AI or the AI Agent is off, so no agent runs: says so, with Turn on AI beside it. The ADE has no Settings to send
     * the user to (ADE review 2026-12-10, U1).
     */
    private void aiOff() {
        echo.sayWithAction(tr("ade.ai.off.echo"), tr("ade.ai.turnOn"), () -> {
            firstRun.turnOn();
            echo.say(tr("ade.ai.turnedOn"));
        });
    }

    /** The ids of the chats whose agent runs in a window (here, or an IDE window's): never offered by the cap. */
    private Set<String> liveIds() {
        Set<String> out = new HashSet<>();
        chats.forEach((id, c) -> {
            if (c.ide != null
                    || (c.session != null
                            && (c.session.isLive() || c.session.transcript().busy()))) {
                out.add(id);
            }
        });
        return out;
    }

    /** Records a session's worktree as {@code changed} has it (removed into a snapshot, or gone). */
    private void worktreeChanged(SessionRecord changed) {
        update(
                changed.id(),
                r -> r.withWorktree(changed.worktreeFolder(), changed.branch(), changed.baseBranch())
                        .withWorktreeSnapshot(changed.worktreeSnapshot()));
    }

    /** {@link #start}, in {@code tree} when it was made for the chat (null: in the request's folder itself). */
    private void startIn(AdeNewSessionDialog.Request request, AdeWorktrees.@Nullable Made tree) {
        if (disposed) {
            // The window closed while the worktree was made: no chat starts, as its agent would run with no window
            // and its record stay Working (ADE full review 2026-12-10, L4). The worktree is left, named in the log.
            if (tree != null) {
                LOG.info(() -> "The ADE window closed while a worktree was made; left at " + tree.folder()
                        + " on branch " + tree.branch());
            }
            return;
        }
        Path folder = tree != null ? tree.folder() : request.folder();
        String prompt = request.prompt();
        SessionRecord created = SessionRecord.create(
                request.agent().id(),
                request.folder() == null ? "" : request.folder().toString(),
                // Blank, not the current language's "Untitled": shown as untitled in any language, and retitled by
                // the first prompt whatever the language then (ADE review 2026-12, L4).
                prompt.isBlank() ? "" : AgentCoordinator.sessionLabel(prompt),
                System.currentTimeMillis());
        SessionRecord record = (tree == null
                        ? created
                        : created.withWorktree(tree.folder().toString(), tree.branch(), tree.base())
                                .withBaseTyped(!request.baseBranch().isBlank()))
                .withModelAndMode(request.model(), request.mode());
        SessionCatalog open = catalog;
        if (open == null) {
            return;
        }
        unlisted.add(record.id()); // before the add is queued: its listing comes back on the FX thread, after this
        shared.sessionCatalog(c -> c.add(record))
                .exceptionally(
                        failed -> { // not added: no listing will have it
                            Platform.runLater(() -> unlisted.remove(record.id()));
                            return null;
                        });
        records = withRecord(records, record);
        selectWhenListed = record.id();
        AdeChat chat = chat(record.id(), folder, request.agent(), request.model(), request.mode());
        if (tree != null && tree.baseChanges() > 0 && chat.session != null) {
            // Not a failure: the worktree starts from the base's last commit, without the project's uncommitted work.
            chat.session
                    .transcript()
                    .add(new TranscriptEvent.Line(
                            tr("ade.worktree.baseChanges", tree.baseChanges(), tree.base(), tree.branch())));
        }
        showChat(chat, record);
        list.setRecords(records);
        list.select(record.id());
        if (!prompt.isBlank()) {
            send(prompt);
        } else {
            sides.focused.composer.focusInput();
        }
    }

    /**
     * {@code all}, as the catalog listed it, with the chats started here that a change queued before their add listed
     * without them (kept from {@code before}): a chat being started is never let go as vanished, nor dropped from the
     * sidebar for a moment. Once a listing has one, it is the catalog's.
     */
    private List<SessionRecord> withUnlisted(List<SessionRecord> all, List<SessionRecord> before) {
        if (unlisted.isEmpty()) {
            return all;
        }
        for (SessionRecord r : all) {
            unlisted.remove(r.id());
        }
        List<SessionRecord> out = new ArrayList<>(all);
        for (SessionRecord r : before) {
            if (unlisted.contains(r.id())) {
                out.add(r);
            }
        }
        out.sort(SessionCatalog.RECENT_FIRST);
        return out;
    }

    private static List<SessionRecord> withRecord(List<SessionRecord> all, SessionRecord added) {
        List<SessionRecord> out = new ArrayList<>(all);
        out.removeIf(r -> r.id().equals(added.id()));
        out.add(added);
        return out;
    }

    /** The folders the New session dialog offers: the window's project, the IDE's open projects, then known ones. */
    List<Path> suggestedFolders() {
        return owner.suggestedFolders();
    }

    /** Sends {@code text} to the chat shown. FX thread. */
    void send(String text) {
        send(new AgentPanel.Outgoing(text, List.of(), false));
    }

    /** Sends {@code prompt}, with what it attached, to the chat shown. FX thread. */
    void send(AgentPanel.Outgoing prompt) {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        SessionRecord closed = chat == null && id != null ? record(id).orElse(null) : null;
        if (closed != null) {
            sides.focused.composer.setText("");
            open(closed, prompt); // a closed chat shown from its log: the prompt resumes it (U17)
            return;
        }
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            sides.focused.composer.giveBack(prompt);
            return;
        }
        if (chat.transcript().busy()) {
            // A Retry on an old failure, past the composer's busy guard: never a second prompt on one agent session
            // while a turn runs (ADE review 2026-12, L1).
            echo.say(tr("ade.session.turnRunning"));
            return;
        }
        sendTo(chat, prompt);
    }

    /**
     * Each chat's draft while another is shown, by chat id: what was typed, a rewound prompt as edited, or a rewind's
     * prompt for a chat no side shows. Kept for the window's life, not in the record.
     */
    private final Map<String, String> drafts = new HashMap<>();

    /**
     * Before the composer shows another chat (or none): what it holds stays with the chat it was written for instead
     * of going along, where Send would send it to the wrong chat (smoke S1 of the M6 checks).
     */
    private void keepDraft() {
        String owner = sides.focused.shownId;
        String text = sides.focused.composer.text();
        if (owner != null && !text.isBlank()) {
            drafts.put(owner, text);
        }
        sides.focused.composer.setText("");
    }

    /** After the composer shows {@code id}'s chat: its draft is back. */
    private void restoreDraft(String id) {
        String text = drafts.remove(id);
        if (text != null) {
            sides.focused.composer.setText(text);
        }
    }

    /** Puts {@code text} back in the composer, when {@code chat} is the one it writes to. */
    private void giveBack(AdeChat chat, String text) {
        giveBack(chat, new AgentPanel.Outgoing(text, List.of(), false));
    }

    /** Puts {@code prompt} back in the composer with what it attached, when {@code chat} is the one it writes to. */
    private void giveBack(AdeChat chat, AgentPanel.Outgoing prompt) {
        AdeComposer side = composerOf(chat.id); // either side of the split view
        if (side != null) {
            side.giveBack(prompt);
        }
    }

    /** Sends {@code text} to {@code chat}, shown or not (a plan comment sent as its turn ends). FX thread. */
    private void sendTo(AdeChat chat, String text) {
        sendTo(chat, new AgentPanel.Outgoing(text, List.of(), false));
    }

    /**
     * Sends {@code prompt} to {@code chat} with what it attached (read by its place, {@link AdeChatPlace#attachments}),
     * shown or not. FX thread.
     */
    private void sendTo(AdeChat chat, AgentPanel.Outgoing prompt) {
        String text = prompt.text();
        String held = headerActions.holdsPrompts(chat.id);
        if (held != null) {
            // Every prompt comes here, a recap reply and a plan card action too: none reaches the agent a hand off
            // is about to end (merge rehearsal 2026-12-09), nor one whose worktree a way back is committing (W1);
            // the text waits in the composer.
            echo.say(held);
            giveBack(chat, prompt);
            return;
        }
        SessionRecord known = record(chat.id).orElse(null);
        AgentCoordinator ide = chat.ide;
        if (ide != null) {
            if (known == null || !AdeChat.runsInIde(ide, known.acpSessionId())) {
                // The window no longer runs this chat: the prompt is kept, and the chat shown as it now is (H1).
                giveBack(chat, prompt);
                chats.remove(chat.id);
                if (known != null && chat.id.equals(sides.focused.shownId)) {
                    show(known);
                }
                return;
            }
            String note = chat.rewindNote;
            chat.rewindNote = null;
            // The IDE window's agent runs it; both windows show the turn. A rewind's note goes first, as written.
            ide.sendPrompt(note == null ? text : note + "\n\n" + text, prompt.mentions());
            return;
        }
        if (known != null && chat.needsResume(known) && idle.isReleased(chat.id)) {
            // Its agent was released while idle: it resumes from the agent's log, then the prompt goes.
            if (!resume(chat, known, prompt)) { // what it attached goes too
                giveBack(chat, prompt);
            }
            return;
        }
        if (known != null && chat.needsResume(known)) {
            // Its agent session is resumed rather than replaced by a new one; the prompt waits in the composer (H2).
            giveBack(chat, prompt);
            if (chat.id.equals(sides.focused.shownId)) {
                open(known);
            }
            return;
        }
        AgentSession session = java.util.Objects.requireNonNull(chat.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            aiOff();
            giveBack(chat, prompt);
            return;
        }
        Path folder = chat.place == null ? null : chat.place.folder();
        if (!session.isLive() && folder != null && !trustFor(chat.id, folder)) {
            echo.say(tr("status.agent.untrusted", folder.toString()));
            giveBack(chat, prompt);
            return;
        }
        TranscriptModel transcript = session.transcript();
        String note = chat.rewindNote; // what a rewind put back: shown under the prompt, sent before it
        chat.rewindNote = null;
        String attachedNote = AgentCoordinator.attachedLine(prompt.mentions()).strip(); // "Attached: Foo.java"
        String shownNote = attachedNote.isEmpty() ? note : note == null ? attachedNote : note + "\n" + attachedNote;
        transcript.add(new TranscriptEvent.UserPrompt(text, shownNote, false));
        String label = AgentCoordinator.sessionLabel(text);
        if (transcript.title().isEmpty()) {
            transcript.add(new TranscriptEvent.Title(label));
        }
        update(chat.id, r -> {
            SessionRecord next = r.withStatus(SessionRecord.Status.WORKING).withUpdatedAt(System.currentTimeMillis());
            return r.title().isBlank() ? next.withTitle(label) : next;
        });
        session.beginTurn(); // what the agent writes from here on is this turn's, in this chat's own change sets
        session.busy(true);
        session.send(label, note == null ? text : note + "\n\n" + text, prompt.mentions())
                .whenComplete((stopReason, error) -> Platform.runLater(() -> {
                    session.drainInbox(); // what the agent wrote before the turn ended is shown before its end
                    session.busy(false);
                    session.endTurn(); // the turn's summary, when it changed files
                    boolean givenUp = chats.get(chat.id) != chat
                            || (error != null
                                    && AgentCoordinator.rootCause(error) instanceof AgentCoordinator.Abandoned);
                    if (givenUp) {
                        // Given up on purpose (the window closed, the chat was archived or deleted): its agent was
                        // stopped, which fails the prompt. That is no failure to report (ADE review 2026-12, M1).
                        update(chat.id, r -> r.withStatus(SessionRecord.Status.IDLE));
                        return;
                    }
                    SessionRecord.Status ended;
                    if (error != null) {
                        String message =
                                String.valueOf(AgentCoordinator.rootCause(error).getMessage());
                        transcript.add(new TranscriptEvent.Failure(message, () -> send(prompt)));
                        echo.error(tr("status.agent.failed", message));
                        ended = SessionRecord.Status.FAILED;
                    } else if ("cancelled".equals(stopReason)) {
                        transcript.add(new TranscriptEvent.Line(tr("agent.turnCancelled")));
                        ended = SessionRecord.Status.IDLE;
                    } else {
                        ended = SessionRecord.Status.DONE;
                    }
                    boolean seen = sides.showing(chat.id);
                    update(
                            chat.id,
                            r -> r.withStatus(ended).withUnread(!seen).withUpdatedAt(System.currentTimeMillis()));
                    chat.waiting = false;
                    if (ended != SessionRecord.Status.IDLE) {
                        attention.notice(
                                chat,
                                ended == SessionRecord.Status.FAILED
                                        ? AgentAttention.Notice.FAILED
                                        : AgentAttention.Notice.DONE);
                    }
                }));
    }

    /** Stops the turn of the chat shown. */
    void stop() {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            return;
        }
        if (chat.ide != null) {
            chat.ide.stopTurn();
        } else if (chat.session != null && chat.session.cancel()) {
            echo.say(tr("ade.session.stopping"));
        }
    }

    // --- Rewind, the recap's buttons, the plan actions (docs/ade-transcript.md; AdeChatActions) ------------------

    /** Rewinds {@code chat} to before prompt turn {@code turn} (tests; {@link AdeChatActions#rewind}). */
    void rewind(AdeChat chat, int turn) {
        chatActions.rewind(chat, turn);
    }

    /** Sends {@code prompt} to {@code chat} now or once its turn ends (tests; {@link AdeChatActions#sendAfterTurn}). */
    void sendAfterTurn(AdeChat chat, String prompt) {
        chatActions.sendAfterTurn(chat, prompt);
    }

    /** What Rewind, the recap and the plan actions ask of the window. */
    private AdeChatActions.Host chatActionsHost() {
        return new AdeChatActions.Host() {
            @Override
            public AdeController.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public @Nullable CommandRegistry registry() {
                return registry;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public void sendTo(AdeChat chat, String prompt) {
                AdeSessions.this.sendTo(chat, prompt);
            }

            @Override
            public void sendTo(AdeChat chat, AgentPanel.Outgoing prompt) {
                AdeSessions.this.sendTo(chat, prompt);
            }

            @Override
            public void giveBack(AdeChat chat, String prompt) {
                AdeSessions.this.giveBack(chat, prompt);
            }

            @Override
            public @Nullable AdeComposer composerOf(String id) {
                return AdeSessions.this.composerOf(id);
            }

            @Override
            public boolean disposed() {
                return disposed;
            }
        };
    }

    @Override
    public @Nullable Region taskCard() {
        return sides.taskCard();
    }

    /** The region cycle enters a side's transcript, not the session header over it. */
    @Override
    public @Nullable Region centerEntry(Region target) {
        return sides.centerEntry(target);
    }

    private void step(int direction) {
        list.move(direction);
        list.focusList();
    }

    // --- the list's grouping (attention, Ctrl+1…9 and the notifications: AdeAttention) -----------------------------

    private void answer(String kind) {
        AdeTranscript shown = sides.focused.view;
        if (shown == null || !shown.answerPermission(kind)) {
            echo.say(tr("ade.permission.none"));
        }
    }

    // --- the session header, the ways back, Hand off (docs/ade-worktrees.md; AdeHeaderActions) ---------------------

    /** What the header's commands ask of the window. */
    private AdeHeaderActions.Host headerActionsHost() {
        return new AdeHeaderActions.Host() {
            @Override
            public AdeController.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable CommandRegistry registry() {
                return registry;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public List<SessionRecord> records() {
                return records;
            }

            @Override
            public void update(String id, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(id, change);
            }

            @Override
            public void archive(SessionRecord record, boolean archived) {
                AdeSessions.this.archive(record, archived);
            }

            @Override
            public @Nullable AdeSessionHeader headerOf(String id) {
                return AdeSessions.this.headerOf(id);
            }

            @Override
            public void moveChat(AdeChat chat, Path folder, UnaryOperator<SessionRecord> change, String line) {
                AdeSessions.this.moveChat(chat, folder, change, line);
            }
        };
    }

    /**
     * Moves {@code chat} to {@code folder} and goes on there: the record changes as {@code change} says (through the
     * catalog's ordered write chain), the old agent ends and releases its folder's services, and a new place in
     * {@code folder} resumes the same agent session, so the chat continues with what it said. {@code line} is added
     * to the transcript once it has. FX thread.
     */
    private void moveChat(AdeChat chat, Path folder, UnaryOperator<SessionRecord> change, String line) {
        if (disposed || chats.get(chat.id) != chat || chat.session == null) {
            return;
        }
        SessionRecord before = record(chat.id).orElse(null);
        if (before == null) {
            return;
        }
        SessionRecord after = change.apply(before);
        update(chat.id, change);
        records = withRecord(records, after);
        AgentSession old = chat.session;
        AcpAgentRegistry.AgentDef agent = old.agent();
        chats.remove(chat.id);
        boolean shown = chat.id.equals(sides.focused.shownId);
        // The focus may have moved to the other side of the split view while the hand off ran.
        boolean shownThere = !shown && sides.otherShows(chat.id);
        if (shown) {
            detachView();
        } else if (shownThere) {
            onParked(this::detachView);
        }
        old.dispose(); // its agent ends, and its folder's services are released (Place.ended)
        AdeChat moved = chat(chat.id, folder, agent, old.startModelId(), old.startModeId());
        AgentSession session = java.util.Objects.requireNonNull(moved.session);
        if (shown) {
            showChat(moved, after);
        } else if (shownThere) {
            onParked(() -> showChat(moved, after));
        }
        panes.chatsChanged();
        String acp = after.acpSessionId();
        if (acp == null) {
            session.transcript().add(new TranscriptEvent.Line(line));
            return;
        }
        AgentSessionHistory.Entry entry = new AgentSessionHistory.Entry(
                acp, folder.toString(), after.title(), after.updatedAt() / 1000, after.agentId());
        session.resume(entry, failure -> {
            if (failure != null) {
                String message =
                        String.valueOf(AgentCoordinator.rootCause(failure).getMessage());
                session.transcript().add(new TranscriptEvent.Line(tr("ade.session.resumeFailed", message)));
                update(chat.id, x -> x.withStatus(SessionRecord.Status.FAILED));
                return;
            }
            session.transcript().add(new TranscriptEvent.Line(line));
        });
    }

    /** What the header asks of the window: a folder's changes and branch, off the FX thread, and its commands. */
    private AdeSessionHeader.Host headerHost() {
        return new AdeSessionHeader.Host() {
            @Override
            public void changes(
                    Path folder,
                    com.editora.git.GitService.ChangesBase base,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.folderChanges(folder, base, done);
            }

            @Override
            public @Nullable String unavailable(String id) {
                return AdeSessions.this.unavailable(id);
            }

            @Override
            public void branchOf(Path folder, java.util.function.Consumer<String> done) {
                AdeWorktrees.Git git = waysBack.git;
                com.editora.perf.OffFx.then(
                        AdeWaysBackFlow.SITE,
                        () -> {
                            var r = git.run(folder, false, "symbolic-ref", "--short", "-q", "HEAD");
                            return r.ok() ? r.out().strip() : "";
                        },
                        answer -> done.accept(answer.value() == null ? "" : answer.value()));
            }

            @Override
            public void run(String id) {
                CommandRegistry commands = registry;
                if (commands != null) {
                    commands.run(id);
                }
            }
        };
    }

    /** What every chat this window runs asks of the window (tests: a chat's place built by hand). */
    AdeChatOwner chatOwner() {
        return owner;
    }

    /** The header over the transcript (tests). */
    AdeSessionHeader header() {
        return sides.focused.header;
    }

    // --- the catalog ---------------------------------------------------------------------------------------------

    /** Changes chat {@code id} in the catalog, off the FX thread; the list hears it back. */
    void update(String id, UnaryOperator<SessionRecord> change) {
        SessionCatalog open = catalog;
        if (open == null) {
            return;
        }
        shared.sessionCatalog(c -> c.update(id, change));
    }

    private Optional<SessionRecord> record(String id) {
        return records.stream().filter(r -> r.id().equals(id)).findFirst();
    }

    private static String titleOf(SessionRecord r) {
        return AdeSessionList.titleOf(r);
    }

    void rename(SessionRecord record) {
        owner.promptText(tr("ade.session.rename.title"), tr("ade.session.rename.label"), titleOf(record), name -> {
            String clean = name == null ? "" : name.strip();
            if (!clean.isEmpty()) {
                SessionCatalog open = catalog;
                if (open != null) {
                    shared.sessionCatalog(c -> c.rename(record.id(), clean));
                }
            }
        });
    }

    /** Archives {@code record} (its agent stops), with Undo in the echo area; or brings it back. */
    void archive(SessionRecord record, boolean archived) {
        SessionCatalog open = catalog;
        if (open == null) {
            return;
        }
        if (archived && refusedForIde(record)) {
            return;
        }
        if (archived && !mayStopTurnOf(record)) {
            return;
        }
        if (archived
                && !mayEndTerminalsOf(
                        record.id(), tr("ade.terminals.archiveHeader"), tr("ade.terminals.archiveAction"))) {
            return;
        }
        if (archived) {
            letGo(record);
        } else {
            worktrees.archiveUndone(record.id()); // a removal still to ask is dropped (round 2 W2)
        }
        shared.sessionCatalog(c -> c.archive(record.id(), archived));
        if (archived) {
            Runnable undo = () -> {
                worktrees.archiveUndone(record.id());
                shared.sessionCatalog(c -> c.archive(record.id(), false));
            };
            echo.sayWithAction(tr("ade.session.archived", titleOf(record)), tr("ade.undo"), undo);
            worktrees.offerRemoval(
                    record,
                    this::worktreeChanged,
                    kept -> echo.sayWithAction(kept, tr("ade.undo"), undo)); // the archive's Undo stays offered
        } else {
            echo.say(tr("ade.session.unarchived", titleOf(record)));
        }
    }

    /**
     * Asks before archiving {@code record} while its turn runs here: archiving stops its agent mid-turn, as closing the
     * window does, which asks too (ADE full review 2026-12-10, L6). True goes ahead; nothing is asked when no turn
     * runs.
     */
    private boolean mayStopTurnOf(SessionRecord record) {
        AdeChat chat = chats.get(record.id());
        AgentSession s = chat == null ? null : chat.session;
        return s == null
                || !s.transcript().busy()
                || Confirm.ask(
                        window,
                        tr("ade.session.archiveWorking.title"),
                        tr("ade.session.archiveWorking.message", titleOf(record)),
                        tr("ade.session.archiveWorking.action"));
    }

    /**
     * Lets go of the chats whose record was listed in {@code before} and is gone now: deleted elsewhere (an IDE
     * window's Chats list), so nothing would show their agent while it ran on (ADE full review 2026-12-10, L1). A chat
     * whose record was never listed is left alone, as it may be starting.
     */
    private void letGoVanished(List<SessionRecord> before) {
        if (chats.isEmpty() || before.isEmpty()) {
            return;
        }
        Set<String> now = new HashSet<>();
        for (SessionRecord r : records) {
            now.add(r.id());
        }
        for (SessionRecord r : before) {
            if (!now.contains(r.id()) && chats.containsKey(r.id())) {
                unsent.remove(r.id());
                drafts.remove(r.id());
                letGo(r);
            }
        }
    }

    /** The chat is archived: its agent stops, and it leaves the middle column. */
    private void letGo(SessionRecord record) {
        AdeChat chat = chats.remove(record.id());
        if (chat != null && chat.session != null) {
            chat.session.dispose();
        }
        unshow(record.id()); // whichever side shows it
        panes.chatsChanged();
    }

    // --- the pull request (AdeSessionPr) ---------------------------------------------------------------------------

    /** The chat's pull request merged: archived, with Undo (tests; {@link AdeSessionPr#archiveOnMerge}). */
    void archiveOnMerge(SessionRecord record) {
        pr.archiveOnMerge(record);
    }

    /** The banner over the transcript (tests). */
    AdePrBanner prBanner() {
        return pr.banner;
    }

    /** What the pull request asks of the window. */
    private AdeSessionPr.Host prHost() {
        return new AdeSessionPr.Host() {
            @Override
            public AdeController.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public @Nullable CommandRegistry registry() {
                return registry;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public void update(String id, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(id, change);
            }

            @Override
            public boolean catalogOpen() {
                return catalog != null;
            }

            @Override
            public boolean mayEndTerminalsOf(String id, String header, String action) {
                return AdeSessions.this.mayEndTerminalsOf(id, header, action);
            }

            @Override
            public void letGo(SessionRecord record) {
                AdeSessions.this.letGo(record);
            }

            @Override
            public @Nullable AdeComposer composerOf(String id) {
                return AdeSessions.this.composerOf(id);
            }
        };
    }

    /** Deletes a chat for good, after asking; a live one's agent ends first. */
    void delete(SessionRecord record) {
        SessionCatalog open = catalog;
        if (open == null || refusedForIde(record)) {
            return;
        }
        if (!Confirm.ask(
                window,
                tr("ade.session.delete.title"),
                tr("ade.session.delete.message", titleOf(record)),
                tr("ade.session.delete.action"))) {
            return;
        }
        if (!mayEndTerminalsOf(record.id(), tr("ade.terminals.deleteHeader"), tr("ade.session.delete.action"))) {
            return;
        }
        unsent.remove(record.id());
        drafts.remove(record.id());
        AdeChat chat = chats.remove(record.id());
        if (chat != null && chat.session != null) {
            chat.session.dispose(); // a live chat's agent ends with it
        }
        unshow(record.id());
        panes.chatsChanged();
        shared.sessionCatalog(c -> c.delete(record.id()));
        // The chat is gone: only its worktree is left to decide. Its snapshot stays in the repository, named in the
        // echo area, for work you want back by hand.
        worktrees.offerRemoval(
                record,
                changed -> {
                    String ref = changed.worktreeSnapshot();
                    if (ref != null) {
                        echo.say(tr("ade.worktree.snapshotKept", ref));
                    }
                },
                kept -> echo.say(kept));
    }

    /**
     * Whether {@code record} is refused an archive or a delete here because an IDE window's AI Agent panel runs it:
     * the ADE does not own that agent, so the chat would run on with no record (ADE review 2026-12, L3). Says so.
     */
    private boolean refusedForIde(SessionRecord record) {
        AdeChat chat = current(record);
        if (chat == null || chat.ide == null) {
            return false;
        }
        echo.say(tr("ade.session.runsInIde", titleOf(record)));
        return true;
    }

    /**
     * An IDE window closed: the chats shown from its AI Agent panel are let go now, not at the next show, so the
     * ADE keeps no closed window reachable (ADE review 2026-12, L13). The chat shown is shown again as it now is.
     * FX thread.
     */
    void ideWindowClosed(AgentCoordinator ide) {
        if (disposed) {
            return;
        }
        boolean shownGone = false;
        boolean parkedGone = false;
        boolean dropped = false;
        for (var it = chats.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, AdeChat> e = it.next();
            if (e.getValue().ide == ide) {
                it.remove();
                dropped = true;
                shownGone |= e.getKey().equals(sides.focused.shownId);
                parkedGone |= e.getKey().equals(sides.parked.shownId);
            }
        }
        String shown = sides.focused.shownId;
        if (shownGone && shown != null) {
            Optional<SessionRecord> r = record(shown);
            if (r.isPresent()) {
                show(r.get());
            } else {
                showEmpty();
            }
        }
        String other = sides.parked.shownId;
        if (parkedGone && other != null) {
            Optional<SessionRecord> r = record(other);
            onParked(() -> r.ifPresentOrElse(this::show, this::showEmpty)); // the other side's, as it now is
        }
        if (dropped) {
            panes.chatsChanged(); // a folder only those chats worked in lets its terminal go now (round 2, K6)
        }
    }

    // --- AdeChatOwner.Events: what a chat reports ---------------------------------------------------------------

    @Override
    public void reviewChanges(AgentSession session, AgentChangeSets.@Nullable Turn turn) {
        AdeChat chat = chatOf(session);
        if (chat != null && chat.id.equals(sides.focused.shownId)) {
            panes.review(turn == null ? null : turn.number());
        }
    }

    /** What the Diff pane needs from the window: the IDE, a folder's git, the echo area. */
    private AdeDiffPane.Host diffHost() {
        return new AdeDiffPane.Host() {
            @Override
            public void openInIde(Path file, int line) {
                windows.openInIde(file, line);
            }

            @Override
            public void changes(
                    Path folder,
                    com.editora.git.GitService.ChangesBase base,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.folderChanges(folder, base, done);
            }

            @Override
            public AdeController.Echo echo() {
                return echo;
            }

            @Override
            public void update(String recordId, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(recordId, change);
            }

            @Override
            public void reviewThreads(
                    Path folder,
                    java.util.function.BiConsumer<@Nullable Path, List<com.editora.config.ReviewThread>> done) {
                reviews.threads(folder, done);
            }

            @Override
            public boolean send(String prompt) {
                return sendFromPane(prompt);
            }
        };
    }

    /** The review threads as the IDE keeps them, for the Diff pane's Send comments. */
    private final AdeReviewThreads reviews;

    /**
     * Sends {@code prompt} from a side pane to the chat shown, as the composer's Send does; false, having said why,
     * when it cannot go now: no chat, or a turn running (the agent takes one prompt at a time).
     */
    boolean sendFromPane(String prompt) {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            return false;
        }
        if (chat.transcript().busy()) {
            echo.say(tr("ade.diff.sendBusy"));
            return false;
        }
        String draft = sides.focused.composer.text();
        send(prompt);
        if (!sides.focused.composer.text().equals(prompt)) {
            return true;
        }
        // Not sent (the agent is off, the folder untrusted, the chat resuming): send left it in the composer. A draft
        // you were writing comes back; else the prompt waits there for Send.
        if (!draft.isBlank()) {
            sides.focused.composer.setText(draft);
        } else {
            echo.say(tr("ade.diff.sendInComposer"));
        }
        return false;
    }

    /**
     * {@link AdeChatOwner#trust} for chat {@code id}: while the question is open the sidebar lists the chat as waiting
     * on you, not under Done (M6 check S9). The dialog is modal, so the mark lives in the list, never in the catalog.
     */
    private boolean trustFor(String id, Path folder) {
        if (shared.getTrustStore().isTrusted(folder)) {
            return true;
        }
        list.setAsking(Set.of(id));
        try {
            // A worktree of an untrusted project asks about the project, once (U6).
            return worktrees.trust(record(id).orElse(null), folder, owner::trust);
        } finally {
            list.setAsking(Set.of());
        }
    }

    @Override
    public boolean shown(AgentSession session) {
        return !disposed; // every chat the ADE runs keeps its transcript, shown or not
    }

    @Override
    public void show(AgentSession session, boolean ask) {
        AdeChat chat = chatOf(session);
        if (ask && chat != null && !sides.showing(chat.id)) {
            record(chat.id).ifPresent(r -> echo.warn(tr("ade.session.needsYou", titleOf(r))));
        }
    }

    @Override
    public void busyChanged(AgentSession session) {
        KeepAwake.set(session, session.transcript().busy() && !disposed);
        AdeChat chat = chatOf(session);
        AdeComposer side = chat == null ? null : composerOf(chat.id);
        if (side != null) {
            side.setBusy(session.transcript().busy());
        }
        if (chat != null) {
            idle.touch(chat.id); // a turn (or a resume) began or ended
            idle.changed();
        }
    }

    @Override
    public void started(AgentSession session) {
        AdeChat chat = chatOf(session);
        AdeComposer side = chat == null ? null : composerOf(chat.id);
        if (side != null) {
            side.setAgent(session.agent().displayName());
        }
        if (!disposed && AdeAgentChoices.learn(shared.getSettings(), session)) {
            shared.saveSettings(); // what New session offers for this agent before it runs
        }
        if (side != null && chat != null) {
            showChoices(side, chat);
        }
        if (chat != null) {
            idle.unmarkReleased(chat.id); // it runs again, whoever started it
            idle.release(); // one more live agent: over the cap, the least recently used idle one goes
        }
    }

    @Override
    public void activity(AgentSession session, @Nullable String text, boolean needsYou) {
        AdeChat chat = chatOf(session);
        if (chat == null) {
            return;
        }
        if (needsYou && !chat.waiting) {
            chat.waiting = true;
            attention.notice(chat, AgentAttention.Notice.NEEDS_YOU);
        } else if (!needsYou) {
            chat.waiting = false;
        }
        if (needsYou) {
            idle.touch(chat.id);
            update(chat.id, r -> r.withStatus(SessionRecord.Status.NEEDS_YOU));
        } else if (session.transcript().busy()) {
            update(
                    chat.id,
                    r -> r.status() == SessionRecord.Status.WORKING ? r : r.withStatus(SessionRecord.Status.WORKING));
        }
    }

    @Override
    public void remember(AgentSession session, String acpSessionId, String cwd, String label, String agentId) {
        AdeChat chat = chatOf(session);
        if (chat == null) {
            return;
        }
        long now = System.currentTimeMillis();
        update(chat.id, r -> r.withAcpSessionId(acpSessionId).withUpdatedAt(now));
        // The IDE's Chats list reads the catalog; agent-sessions.json is kept as a mirror for a downgrade.
        shared.agentSessions(
                h -> h.remember(acpSessionId, cwd, label, Instant.now().getEpochSecond(), agentId));
    }

    /**
     * {@code session}'s mode or model changed: its record keeps them, for a relaunch, and its agent is put in them again
     * each time it starts (an idle release, a hand off). The chips follow.
     */
    @Override
    public void choicesChanged(AgentSession session) {
        AdeChat chat = chatOf(session);
        if (chat == null || disposed) {
            return;
        }
        session.startWith(session.modelId(), session.modeId());
        startChoicesChanged(chat);
    }

    /** {@code chat}'s start choices are its record's model and mode now; the side showing it shows them. */
    private void startChoicesChanged(AdeChat chat) {
        AgentSession session = chat.agentSession();
        String model = session.startModelId();
        String mode = session.startModeId();
        update(
                chat.id,
                r -> java.util.Objects.equals(r.model(), model) && java.util.Objects.equals(r.mode(), mode)
                        ? r
                        : r.withModelAndMode(model, mode));
        AdeComposer side = composerOf(chat.id);
        if (side != null) {
            showChoices(side, chat);
        }
    }

    /** Shows {@code chat}'s model and mode in {@code composer}'s chips. */
    private void showChoices(AdeComposer composer, AdeChat chat) {
        composer.setChoices(
                choices.state(AdeAgentChoices.Kind.MODEL, chat), choices.state(AdeAgentChoices.Kind.MODE, chat));
        composer.setEffort(choices.effortState(chat)); // where the agent offers an effort level (U13)
    }

    /**
     * The New session dialog's mode and model become what a new session of that agent starts in next time
     * ({@link Settings#getAdeStartModes}); the agent's default forgets the choice.
     */
    private void rememberStartChoices(AdeNewSessionDialog.Request request) {
        Settings settings = shared.getSettings();
        String agent = request.agent().id();
        boolean changed = keep(settings.getAdeStartModes(), agent, request.mode());
        if (keep(settings.getAdeStartModels(), agent, request.model()) || changed) {
            shared.saveSettings();
        }
    }

    /** Puts {@code value} under {@code key} (null removes it); true when that changed {@code map}. */
    private static boolean keep(Map<String, String> map, String key, @Nullable String value) {
        return value == null ? map.remove(key) != null : !value.equals(map.put(key, value));
    }

    /** What the chats' modes and models ask of the window. */
    private AdeAgentChoices.Host choicesHost() {
        return new AdeAgentChoices.Host() {
            @Override
            public Settings settings() {
                return shared.getSettings();
            }

            @Override
            public void say(String text) {
                echo.say(text);
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public void startChoicesChanged(AdeChat chat) {
                AdeSessions.this.startChoicesChanged(chat);
            }
        };
    }

    /**
     * Shows the chat this window runs live as agent session {@code acpSessionId} and returns true; false when none
     * does (a chat shown from an IDE window's session is that window's, not this one's). An IDE window asks before it
     * resumes a chat, so one chat is never run by two agents (ADE review 2026-12, O1). FX thread.
     */
    boolean showLive(String acpSessionId) {
        for (AdeChat c : chats.values()) {
            AgentSession own = c.session;
            if (own != null && own.runsOrStarts(acpSessionId)) { // starting counts too (A2)
                Optional<SessionRecord> r = record(c.id);
                if (r.isPresent()) {
                    showChat(c, r.get());
                    list.select(c.id);
                }
                return true;
            }
        }
        return false;
    }

    private @Nullable AdeChat chatOf(AgentSession session) {
        for (AdeChat c : chats.values()) {
            if (c.session == session) {
                return c;
            }
        }
        return null;
    }

    // --- the split view (docs/ade-sessions.md, "Split view") ----------------------------------------------------

    /** Runs {@code task} on the other side, as though it were focused; the focus stays where it is. */
    private void onParked(Runnable task) {
        try {
            sides.onParked(task);
        } finally {
            followFocused();
        }
    }

    /**
     * The side panes, the PR banner and watch, and the window's title follow the focused side's chat. The banner is
     * one node: it moves to the focused side when that side shows a chat.
     */
    private void followFocused() {
        String id = sides.focused.shownId;
        SessionRecord r = id == null ? null : record(id).orElse(null);
        AdeChat chat = id == null ? null : chats.get(id);
        if (pr.banner.getParent() != sides.focused.top) { // the one PR banner goes under the focused side's header
            sides.parked.top.getChildren().remove(pr.banner);
            sides.focused.top.getChildren().add(pr.banner);
        }
        if (chat != null && r != null && sides.focused.view != null) {
            AdePane.Context context = chat.context(r);
            panes.followChat(context);
            prWatch.follow(r, context.folder());
        } else if (r != null) {
            panes.followChat(previewContext(r)); // an unopened chat's preview: its folder
            prWatch.follow(null, null);
        } else {
            panes.follow(null);
            prWatch.follow(null, null);
        }
        showInTitle(r);
        availabilityChanged.run(); // the card commands act on the focused side's cards
    }

    /**
     * The side holding {@code side} takes the focus (a click or the keyboard went into it): the sidebar selects its
     * chat and fills it from now on, and the side panes follow its chat. Nothing when it has the focus already.
     */
    void focusSide(BorderPane side) {
        if (disposed || !sides.focus(side)) {
            return;
        }
        followFocused();
        String id = sides.focused.shownId;
        if (id == null || !list.select(id)) {
            list.clearSelection(); // the sidebar's selection is always the focused side's chat
        }
    }

    /** {@code ade.toggleSplit}: a second side opens beside the chat, focused and empty; or the other side closes. */
    void toggleSplit() {
        if (sides.middle.isOpen()) {
            onParked(this::keepDraft); // the closing side's draft stays with its chat
            sides.clearParked();
            sides.middle.close(sides.focused.center);
            idle.changed();
            echo.say(tr("ade.split.closed"));
            return;
        }
        sides.middle.open();
        focusSide(sides.parked.center);
        showEmpty();
        list.focusList();
        echo.say(tr("ade.split.opened"));
        splitHint = true;
    }

    /** Whether the echo area still says {@code ade.split.opened}: cleared once a chat is picked for that side. */
    private boolean splitHint;

    /** Whether the split view is open (tests). */
    boolean splitOpen() {
        return sides.middle.isOpen();
    }

    /** The middle column (tests). */
    AdeSplitView split() {
        return sides.middle;
    }

    /** The chat the side the focus is not on shows, or null (tests). */
    @Nullable
    AdeChat otherShownChat() {
        return sides.middle.isOpen() ? sides.parked.shownChat : null;
    }

    /** The chat the side the focus is not on shows, or null (tests). */
    @Nullable
    String otherShownId() {
        return sides.otherShownId();
    }

    /**
     * Whether the other side shows chat {@code id}: a chat shows on one side only, so the focus moves there instead,
     * and the echo area says so.
     */
    private boolean shownOnOtherSide(String id) {
        if (!sides.otherShows(id)) {
            return false;
        }
        focusSide(sides.parked.center);
        echo.say(tr("ade.split.otherSide"));
        return true;
    }

    /** The session header of the side showing chat {@code id}, or null when none does. */
    private @Nullable AdeSessionHeader headerOf(String id) {
        AdeChatSide side = sides.sideOf(id);
        return side == null ? null : side.header;
    }

    /** The composer of the side showing chat {@code id}, or null when none does. */
    private @Nullable AdeComposer composerOf(String id) {
        AdeChatSide side = sides.sideOf(id);
        return side == null ? null : side.composer;
    }

    /** Chat {@code id} left the window: the side showing it shows the empty state. */
    private void unshow(String id) {
        idle.forget(id);
        if (id.equals(sides.focused.shownId)) {
            showEmpty();
        } else if (sides.otherShows(id)) {
            onParked(this::showEmpty);
        }
    }

    @Override
    public List<@Nullable Region> centerRegions() {
        return sides.centerRegions();
    }

    @Override
    public Region focusedCenter() {
        return sides.focusedCenter();
    }

    @Override
    public void saveState(com.editora.config.AdeWindowState state) {
        state.collapsedGroups = list.collapsedKeys();
        state.allProjectsOpen = list.allProjectsOpen();
        com.editora.config.AdeWindowState pending = restoreSplit;
        if (pending != null) {
            // Not listed yet: what was read is kept as it was.
            state.split = pending.split;
            state.splitDivider = pending.splitDivider;
            state.splitChats = pending.splitChats;
            state.splitFocus = pending.splitFocus;
            return;
        }
        sides.save(state);
    }

    @Override
    public void restoreState(com.editora.config.AdeWindowState state) {
        list.setFolds(state.collapsedGroups, state.allProjectsOpen);
        sides.middle.setDivider(state.splitDivider);
        if (state.split || !state.splitChats.get(0).isEmpty()) {
            restoreSplit = state;
            restoreSplitWhenListed();
        }
    }

    /**
     * Opens the split view {@code ade-state.json} kept, with its chats, once the catalog has listed them; with the
     * split closed, shows the one chat it kept, unless a chat is shown by then.
     */
    private void restoreSplitWhenListed() {
        com.editora.config.AdeWindowState saved = restoreSplit;
        if (saved == null || catalog == null || disposed) {
            return;
        }
        restoreSplit = null;
        if (!saved.split) {
            Optional<SessionRecord> kept = record(saved.splitChats.get(0));
            if (sides.focused.shownId == null && kept.isPresent()) {
                list.select(kept.get().id()); // shows it, as a click does: no agent starts
            }
            return;
        }
        if (!sides.middle.isOpen()) {
            sides.middle.open();
        }
        // The left side is the one the fields hold now: the right is filled on the other.
        record(saved.splitChats.get(0)).ifPresent(this::show);
        Optional<SessionRecord> right = record(saved.splitChats.get(1));
        onParked(() -> right.ifPresentOrElse(this::show, this::showEmpty));
        if (saved.splitFocus == 1) {
            focusSide(sides.parked.center);
        } else {
            String id = sides.focused.shownId;
            if (id != null) {
                list.select(id);
            }
        }
    }

    // --- idle release (docs/ade-sessions.md, "Idle release"; AdeIdleRelease) -------------------------------------

    /** Releases the chats idle past the delay, and those over the cap (tests; {@link AdeIdleRelease#release}). */
    void releaseIdle() {
        idle.release();
    }

    /** Whether chat {@code id}'s agent was released while idle (tests). */
    boolean releasedIdle(String id) {
        return idle.isReleased(id);
    }

    /** Puts {@code clock} (nanoseconds), {@code delay} and {@code cap} into the idle release (tests). */
    void idleForTest(java.util.function.LongSupplier clock, long delayNanos, int cap) {
        idle.forTest(clock, delayNanos, cap);
    }

    // --- for tests -------------------------------------------------------------------------------------------------

    /** Chat {@code id}'s kept draft while it is not shown, or null. */
    @Nullable
    String draftOf(String id) {
        return drafts.get(id);
    }

    AdeSessionList list() {
        return list;
    }

    AdeComposer composer() {
        return sides.focused.composer;
    }

    /** The composer of the side showing chat {@code id}, either side of the split view; null when none does (tests). */
    @Nullable
    AdeComposer composerShowing(String id) {
        return composerOf(id);
    }

    @Nullable
    AdeTranscript view() {
        return sides.focused.view;
    }

    /** Whether a side of the middle column shows its transcript from {@code chat}, that very object (tests). */
    boolean showsFrom(@Nullable AdeChat chat) {
        return chat != null
                && (sides.focused.shownChat == chat && sides.focused.view != null
                        || sides.middle.isOpen() && sides.parked.shownChat == chat && sides.parked.view != null);
    }

    @Nullable
    String shownId() {
        return sides.focused.shownId;
    }

    @Nullable
    AdeChat chat(String id) {
        return chats.get(id);
    }

    @Nullable
    SessionCatalog catalog() {
        return catalog;
    }

    /** The catalog's records as this window last heard them. */
    List<SessionRecord> records() {
        return records;
    }

    /** Runs {@code then} after every catalog change queued so far is written. */
    void afterWrites(Runnable then) {
        shared.sessionCatalog(c -> then.run());
    }
}
