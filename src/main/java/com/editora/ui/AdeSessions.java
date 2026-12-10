package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.config.AgentSessionHistory;
import com.editora.config.HistoryRevision;
import com.editora.config.PathKeys;
import com.editora.config.Project;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import com.editora.project.ProjectServicesRegistry;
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
final class AdeSessions implements AdeController.Content, AdeChatPlace.Owner {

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
    /** Groups the list by status or by project (decision 8). */
    static final String TOGGLE_SORT = "ade.toggleSort";
    /** Opens or closes the split view: two chats side by side (docs/ade-sessions.md); Ctrl+Alt+\ by default. */
    static final String TOGGLE_SPLIT = "ade.toggleSplit";
    /** Rewind to here, for the prompt picked (docs/ade-transcript.md); no default chord. */
    static final String REWIND = "ade.rewind";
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

    /** One chat this window shows: run here ({@code session}), or by an IDE window's panel ({@code ide}). */
    static final class Chat {
        final String id;
        final @Nullable AgentSession session;
        final @Nullable AgentCoordinator ide;
        final @Nullable AdeChatPlace place;
        /** Whether it waits on you now, as far as its notification goes: the first ask posts, the rest do not. */
        boolean waiting;
        /** What the agent is told with the next prompt after a rewind (Rewind to here), or null. */
        @Nullable
        String rewindNote;

        Chat(String id, AgentSession session, AdeChatPlace place) {
            this.id = id;
            this.session = session;
            this.ide = null;
            this.place = place;
        }

        Chat(String id, AgentCoordinator ide) {
            this.id = id;
            this.session = null;
            this.ide = ide;
            this.place = null;
        }

        TranscriptModel transcript() {
            AgentCoordinator window = ide;
            AgentSession own = session;
            return window != null
                    ? window.transcript()
                    : java.util.Objects.requireNonNull(own).transcript();
        }

        /** The agent session the chat runs as, or null before it started. */
        @Nullable
        String acpSessionId() {
            AgentCoordinator window = ide;
            AgentSession own = session;
            return window != null ? window.session().sessionId() : own == null ? null : own.sessionId();
        }

        String agentName() {
            AgentCoordinator window = ide;
            AgentSession own = session;
            return window != null
                    ? window.session().agent().displayName()
                    : java.util.Objects.requireNonNull(own).agent().displayName();
        }
    }

    private final WindowManager windows;
    private final SharedConfig shared;
    private final KeymapManager keymap;
    /** The window's project, as it is now: a refocus on another project moves it (ADE review 2026-12, L7). */
    private final Supplier<@Nullable Path> project;

    private final AdeHistoryRecorder history;
    private final ExecutorService lifecycle = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ade-agent-lifecycle");
        t.setDaemon(true);
        return t;
    });

    private @Nullable SessionCatalog catalog;
    private @Nullable Runnable unobserve;
    private List<SessionRecord> records = List.of();
    private final Map<String, Chat> chats = new LinkedHashMap<>();
    /** The chat the middle column shows, by record id; null for none. */
    private @Nullable String shownId;
    /**
     * The chat object the transcript is shown from, while one is: a chat shown from an IDE window and then made here
     * keeps its id, so "already shown" is this object, not the id (ADE review 2026-12 round 2, A1).
     */
    private @Nullable Chat shownChat;
    /**
     * Plan comments that waited for a turn their chat could no longer take, by record id: put in its composer when it
     * is shown (round 2, A4).
     */
    private final Map<String, String> unsent = new HashMap<>();
    /** A chat made before the catalog listed it: selected once the list shows it. */
    private @Nullable String selectWhenListed;

    private final AdeSessionList list;
    /** The focused side of the middle column (docs/ade-sessions.md, "Split view"); {@link #parked} has the other. */
    private BorderPane center = new BorderPane();

    private AdeComposer composer;
    private @Nullable AdeTranscript view;
    /** The side the focus is not on, with what it shows; on screen only while the split view is open. */
    private final Side parked;
    /** The middle column: the focused side, and the parked one beside it while the split view is open. */
    private final AdeSplitView middle;
    /** The split view {@code ade-state.json} kept, shown once the catalog lists its chats. */
    private com.editora.config.@Nullable AdeWindowState restoreSplit;

    /** Which chats let go of their agent while idle, and over the cap (docs/ade-sessions.md, "Idle release"). */
    private AdeIdleAgents idle = new AdeIdleAgents(System::nanoTime);
    /** Runs {@link #releaseIdle} when the next idle chat's delay runs out. */
    private final javafx.animation.PauseTransition idleTimer = new javafx.animation.PauseTransition();
    /** The chats whose agent was released while idle: they resume keeping their transcript, and send what waits. */
    private final Set<String> released = new HashSet<>();
    /** The side panes: the one on screen follows the chat shown. */
    private final AdePanes panes;
    /** Sessions' worktrees: made as a chat starts, offered for removal as it is archived or deleted. */
    final AdeWorktreeFlow worktrees;

    private final AdePaneServices paneServices;
    /**
     * The line over the focused side's transcript: project, base → branch, +N −M, Review, the ways back. The split
     * view's other side has its own ({@link Side#header}); the two swap with the focus.
     */
    private AdeSessionHeader header;
    /** What sits over the focused side's transcript: its session header, and the pull request's banner under it. */
    private VBox top;
    /** The ways back and Hand off: asked, then run off the FX thread. */
    final AdeWaysBackFlow waysBack;
    /** The chat a hand off is moving, by record id: it takes no prompt until it has moved. */
    private @Nullable String handingOff;

    private final AdePrHost prHost;
    /** The shown chat's branch and pull request: the PR pane's and the banner's. */
    final AdePrWatch prWatch;

    private final AdePrBanner prBanner;
    final AdeOpenPr openPr;
    /** Chats archived here because their pull request merged: an Undo keeps them out for the window's life. */
    private final Set<String> autoArchived = new HashSet<>();
    /** A chat whose pull request merged while a turn ran: archived when the turn ends. */
    private @Nullable String mergedWhileBusy;

    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper("");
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

    /** Test seam: whether the ADE window has the focus (a notification for the session shown waits on it). */
    java.util.function.BooleanSupplier windowFocused = () -> window != null && window.isFocused();

    /** Test seam: answers the New session dialog instead of showing it. */
    @Nullable
    Function<List<Path>, Optional<AdeNewSessionDialog.Request>> askNewSession;

    AdeSessions(WindowManager windows, SharedConfig shared, KeymapManager keymap, Supplier<@Nullable Path> project) {
        this.windows = windows;
        this.shared = shared;
        this.keymap = keymap;
        this.project = project;
        this.history = new AdeHistoryRecorder(shared, () -> Platform.runLater(windows::localHistoryChangedFromAde));
        this.list = new AdeSessionList(listActions(), keymap.displayChord(NEW_SESSION));
        list.setSort(AdeSessionList.Sort.of(shared.getSettings().getAdeSidebarSort()));
        this.readyToMerge = new AdeReadyToMerge(list::setReadyToMerge);
        this.composer = new AdeComposer(this::send, this::stop);
        idleTimer.setOnFinished(e -> releaseIdle());
        this.paneServices = new AdePaneServices(windows, shared, this::liveFolders, () -> window);
        this.reviews = new AdeReviewThreads(shared);
        this.panes = new AdePanes(keymap, paneServices, diffHost());
        panes.setPlanComments(this::commentOnPlan);
        this.worktrees = new AdeWorktreeFlow(shared, () -> echo, () -> window, tree -> windows.broadcastTrustChanged());
        this.waysBack = new AdeWaysBackFlow(waysBackHost());
        this.header = new AdeSessionHeader(headerHost());
        this.top = new VBox(header);
        top.getStyleClass().add("ade-center-top");
        // The split view's other side has its own header; the one PR banner sits under the focused side's.
        AdeSessionHeader otherHeader = new AdeSessionHeader(headerHost());
        VBox otherTop = new VBox(otherHeader);
        otherTop.getStyleClass().add("ade-center-top");
        this.parked = new Side(new BorderPane(), new AdeComposer(this::send, this::stop), otherHeader, otherTop);
        this.middle = new AdeSplitView(center, parked.center, this::focusSide);
        Function<WindowManager, AdePrHost> fake = prHostForTest;
        this.prHost = fake != null ? fake.apply(windows) : new AdePrServices(windows, shared::getSettings);
        this.prWatch = new AdePrWatch(prHost, this::windowFocused, prEvents());
        this.openPr = new AdeOpenPr(prHost, () -> echo, () -> window, keymap, this::update, prWatch::refresh);
        this.prBanner = new AdePrBanner(this::fixChecks, this::showPrPane);
        prBanner.listen(prWatch);
        panes.prParts(prWatch, prHost, snap -> openPr.open(snap.record(), snap.folder()));
        top.getChildren().add(prBanner); // under the header: the pull request and its checks
        this.worktrees.uses = worktreeUses();
        for (BorderPane side : List.of(center, parked.center)) {
            side.getStyleClass().add("ade-center");
            side.setAccessibleRole(AccessibleRole.PARENT);
            side.setAccessibleText(tr("ade.transcript.title"));
        }
        showEmpty();
        shared.sessionCatalog()
                .whenComplete((opened, failure) -> Platform.runLater(() -> {
                    if (failure != null) {
                        LOG.log(Level.WARNING, "The session catalog could not be opened", failure);
                        echo.error(tr("ade.catalog.failed"));
                        return;
                    }
                    adopt(opened);
                }));
    }

    /** The window the dialogs go over; set as the window is built. */
    void setWindow(@Nullable Window owner) {
        this.window = owner;
        if (owner != null) {
            owner.focusedProperty().addListener((o, was, now) -> {
                prWatch.focusChanged();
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

    /** Whether the window has the focus: a pull-request poll that comes due without it waits (AdePrWatch). */
    private boolean windowFocused() {
        Window w = window;
        return w != null && w.isShowing() && w.isFocused();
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
        listed(opened.list());
    }

    /** The catalog's chats changed (here, in an IDE window, or as it opened). FX thread. */
    private void listed(List<SessionRecord> all) {
        if (disposed) {
            return;
        }
        records = List.copyOf(all);
        list.setRecords(records);
        readyToMerge.update(records);
        String pending = selectWhenListed;
        if (pending != null && list.select(pending)) {
            selectWhenListed = null;
        }
        String shown = shownId;
        if (shown != null) {
            record(shown).ifPresent(r -> {
                title.set(titleOf(r));
                Chat chat = chats.get(shown);
                if (chat != null && view != null) {
                    header.show(r, contextOf(chat, r).folder()); // the same chat: its names, and nothing read
                }
                prWatch.recordChanged(r);
            });
        }
        String other = middle.isOpen() ? parked.shownId : null;
        if (other != null) { // the other side's header shows its chat's names too
            record(other).ifPresent(r -> {
                Chat chat = chats.get(other);
                if (chat != null && parked.view != null) {
                    parked.header.show(r, contextOf(chat, r).folder());
                }
            });
        }
        restoreSplitWhenListed();
    }

    // --- Content -------------------------------------------------------------------------------------------------

    @Override
    public Region sidebar() {
        return list;
    }

    @Override
    public Region center() {
        return middle;
    }

    @Override
    public ReadOnlyStringProperty title() {
        return title.getReadOnlyProperty();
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
        registry.register(Command.of(FOCUS_CHAT, this::focusChat));
        registry.register(Command.of(PREVIOUS_CHAT, () -> step(-1)));
        registry.register(Command.of(NEXT_CHAT, () -> step(1)));
        registry.register(Command.of(STOP, this::stop));
        panes.register(registry);
        registry.register(Command.of(AdePanes.TERMINAL_OUT, this::focusChat)); // a terminal pane's way out
        registry.register(Command.of(OPEN_SESSION, () -> onSelected(SessionCatalogActions.OPEN)));
        registry.register(Command.of(RENAME_SESSION, () -> onSelected(SessionCatalogActions.RENAME)));
        registry.register(Command.of(ARCHIVE_SESSION, () -> onSelected(SessionCatalogActions.ARCHIVE)));
        registry.register(Command.of(TOGGLE_PIN, () -> onSelected(SessionCatalogActions.PIN)));
        registry.register(Command.of(TOGGLE_UNREAD, () -> onSelected(SessionCatalogActions.UNREAD)));
        registry.register(Command.of(DELETE_SESSION, () -> onSelected(SessionCatalogActions.DELETE)));
        registry.register(Command.of(SHOW_ARCHIVED, list::toggleArchived));
        registry.register(Command.of(TOGGLE_SORT, this::toggleSort));
        registry.register(Command.of(NEXT_WAITING, this::nextWaiting));
        for (int n = 1; n <= GO_TO_COUNT; n++) {
            int nth = n;
            registry.register(Command.of(GO_TO_SESSION + n, () -> goToSession(nth)));
        }
        registry.register(Command.of(REWIND, this::rewindShown));
        registry.register(Command.of(SEND, () -> composer.submit())); // the focused side's composer
        registry.register(Command.of(TOGGLE_SPLIT, this::toggleSplit));
        registry.register(Command.of(ALLOW, () -> answer("allow_once")));
        registry.register(Command.of(ALLOW_ALWAYS, () -> answer("allow_always")));
        registry.register(Command.of(REJECT, () -> answer("reject_once")));
        registry.register(Command.of(SESSION_REVIEW, this::reviewSession));
        registry.register(Command.of(SESSION_OPEN_IN_IDE, this::openSessionInIde));
        registry.register(Command.of(MERGE, () -> wayBack(AdeWaysBack.Kind.MERGE)));
        registry.register(Command.of(CHERRY_PICK, () -> wayBack(AdeWaysBack.Kind.CHERRY_PICK)));
        registry.register(Command.of(PUSH, () -> wayBack(AdeWaysBack.Kind.PUSH)));
        registry.register(Command.of(HAND_OFF_TO_WORKTREE, () -> handOff(true)));
        registry.register(Command.of(HAND_OFF_TO_PROJECT, () -> handOff(false)));
        registry.register(Command.of(OPEN_PR, () -> {
            AdePrWatch.Snapshot s = prWatch.now();
            openPr.open(s.record(), s.folder());
        }));
        registry.register(Command.of(FIX_CHECKS, this::fixChecks));
        registry.register(Command.of(REFRESH_PR, prWatch::refresh));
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

    /**
     * Registers a card command: {@code run} on the shown chat's transcript while {@link #unavailable} has no reason
     * against it, the reason in the echo area otherwise. {@code run} returns false when it did nothing (a plan that
     * has shown too briefly, or one with no mode to carry it out in).
     */
    private void cardCommand(CommandRegistry registry, String id, Predicate<AdeTranscript> run) {
        registry.register(Command.of(id, () -> {
            AdeTranscript shown = view;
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

    /** The card commands' reasons (a card that does not show), then the session header's ({@link #headerReason}). */
    @Override
    public @Nullable String unavailable(String id) {
        AdeTranscript shown = view;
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
        return key != null ? tr(key) : headerReason(id);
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
        rows.add(TOGGLE_SORT);
        rows.add(null);
        rows.add(SESSION_REVIEW);
        rows.add(MERGE);
        rows.add(CHERRY_PICK);
        rows.add(PUSH);
        rows.add(HAND_OFF_TO_WORKTREE);
        rows.add(HAND_OFF_TO_PROJECT);
        rows.add(SESSION_OPEN_IN_IDE);
        rows.add(null);
        rows.add(IMPLEMENT_PLAN);
        rows.add(APPROVE_PLAN);
        rows.add(REJECT_PLAN);
        rows.add(OPEN_PLAN);
        rows.add(null);
        rows.add(REVIEW_TURN);
        rows.add(UNDO_TURN);
        rows.add(RETRY_TURN);
        rows.add(null);
        rows.add(OPEN_PR);
        rows.add(FIX_CHECKS);
        rows.add(REFRESH_PR);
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
        if (shownFolder != null && !id.equals(shownId)) {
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
        for (Chat c : chats.values()) {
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
        AdeTranscript shown = view;
        if (shown != null) {
            shown.detach();
        }
        clearParked();
        idleTimer.stop();
        panes.dispose();
        paneServices.dispose();
        readyToMerge.dispose();
        prBanner.dispose();
        prWatch.dispose();
        prHost.dispose();
        unfollowBusy();
        // Forgotten before their agents stop: a session's dispose reports its activity, which must not find the chat
        // and mark it working again after the idle below (ADE review 2026-12, M1).
        List<Chat> given = List.copyOf(chats.values());
        chats.clear();
        for (Chat c : given) {
            AgentSession s = c.session;
            if (s != null) {
                KeepAwake.set(s, false); // its turn ends with it
                if (s.transcript().busy()) {
                    update(c.id, r -> r.withStatus(SessionRecord.Status.IDLE));
                }
                s.dispose(); // its agent stops; the catalog keeps the chat
            }
        }
        Runnable stop = unobserve;
        if (stop != null) {
            stop.run();
        }
        lifecycle.shutdown();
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
            public void sortChanged(AdeSessionList.Sort sort) {
                keepSort(sort);
            }
        };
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
        Chat chat = current(record);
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
    private @Nullable Chat current(SessionRecord record) {
        Chat chat = chats.get(record.id());
        if (chat != null && chat.ide != null && !runsInIde(chat.ide, record.acpSessionId())) {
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
                released.remove(record.id());
                idle.forget(record.id());
                chat = null;
            }
        }
        return chat != null ? chat : ideChat(record);
    }

    /** Whether {@code ide}'s window still runs agent session {@code acpSessionId}, live or starting. */
    private static boolean runsInIde(AgentCoordinator ide, @Nullable String acpSessionId) {
        return acpSessionId != null && ide.session().runsOrStarts(acpSessionId);
    }

    /**
     * Whether {@code chat}, made here, has to resume its agent session to go on: it has one ({@code record} names
     * it), but its agent is gone (a resume that failed or was declined, an agent that ended) and nothing is starting.
     * Its next prompt would otherwise open a new agent session in its place (ADE review 2026-12, H2).
     */
    private static boolean needsResume(Chat chat, SessionRecord record) {
        AgentSession session = chat.session;
        return session != null
                && record.acpSessionId() != null
                && !session.isLive()
                && !session.transcript().busy();
    }

    /** The chat an IDE window runs live as {@code record}'s agent session, shown from that window; or null. */
    private @Nullable Chat ideChat(SessionRecord record) {
        String acp = record.acpSessionId();
        AgentCoordinator live = acp == null ? null : windows.liveIdeChat(acp);
        if (live == null) {
            return null;
        }
        Chat chat = new Chat(record.id(), live);
        chats.put(record.id(), chat);
        return chat;
    }

    private void showChat(Chat chat, SessionRecord record) {
        if (shownOnOtherSide(chat.id)) {
            return;
        }
        AdeTranscript old = view;
        if (old != null && shownChat == chat && center.getCenter() != null) {
            return; // already shown
        }
        if (old != null) {
            old.detach();
        }
        keepRefill();
        followBusy(chat);
        AdeTranscript transcript = new AdeTranscript(chat.transcript(), loc -> {
            Path file = Path.of(loc.path());
            windows.openInIde(file, loc.line() == null ? 0 : loc.line());
        });
        transcript.setOnOpenLink(windows::openUrlFromAde);
        transcript.setPlanHost(new ChatPlanHost(chat));
        transcript.setOnRewind(turn -> rewind(chat, turn));
        transcript.turnCards().setAsker(new AdeRecapAsker(new ChatRecapHost(chat)));
        transcript.setOnAvailabilityChanged(() -> {
            if (view == transcript) {
                availabilityChanged.run();
            }
        });
        transcript.attach();
        VBox.setVgrow(transcript, Priority.ALWAYS);
        view = transcript;
        availabilityChanged.run();
        shownId = chat.id;
        shownChat = chat;
        restoreRefill(chat.id);
        composer.setBusy(chat.transcript().busy());
        composer.setAgent(chat.ide != null ? tr("ade.composer.agentInIde", chat.agentName()) : chat.agentName());
        center.setTop(top);
        center.setCenter(transcript);
        center.setBottom(composer);
        AdePane.Context context = contextOf(chat, record);
        header.show(record, context.folder()); // this side's header
        if (!inParked) { // the other side's chat: followFocused points the panes and the watch at the focused side's
            panes.followChat(context);
            prWatch.follow(record, context.folder());
        }
        title.set(titleOf(record));
        if (record.unread()) {
            update(record.id(), r -> r.withUnread(false));
        }
        String waiting = unsent.remove(chat.id);
        if (waiting != null) {
            String typed = composer.text();
            composer.setText(typed.isBlank() ? waiting : typed + "\n\n" + waiting);
            echo.say(tr("ade.plan.notSent"));
        }
        idleChanged();
    }

    /** What the side panes know of {@code chat}: its transcript, the folder it works in, its session, its record. */
    private static AdePane.Context contextOf(Chat chat, SessionRecord record) {
        AgentSession session = chat.session != null ? chat.session : chat.ide == null ? null : chat.ide.session();
        Path folder = chat.place != null ? chat.place.folder() : folderOf(record);
        return new AdePane.Context(chat.transcript(), folder, session, record);
    }

    private void showClosed(SessionRecord record) {
        if (shownOnOtherSide(record.id())) {
            return;
        }
        keepRefill();
        detachView();
        shownId = record.id();
        Label heading = new Label(titleOf(record));
        heading.getStyleClass().add("ade-empty-title");
        heading.setWrapText(true);
        Label what = new Label(AdeSessionList.detail(record, System.currentTimeMillis()));
        what.getStyleClass().add("ade-placeholder");
        Label folder =
                new Label(record.projectFolder().isBlank() ? tr("ade.sessions.noProject") : record.projectFolder());
        folder.getStyleClass().add("ade-placeholder");
        Button open = new Button(tr("ade.session.open"));
        open.getStyleClass().add("accent");
        open.setOnAction(e -> open(record));
        Label hint = new Label(tr("ade.session.openHint"));
        hint.getStyleClass().add("ade-placeholder");
        VBox box = UiZoom.spacing(new VBox(heading, what, folder, open, hint), 8);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("ade-empty");
        UiZoom.padding(box, 24);
        center.setTop(null);
        center.setCenter(box);
        center.setBottom(null);
        title.set(titleOf(record));
        idleChanged();
    }

    private void showEmpty() {
        keepRefill();
        detachView();
        shownId = null;
        Label heading = new Label(tr("ade.empty.title"));
        heading.getStyleClass().add("ade-empty-title");
        Label body = new Label(tr("ade.empty.body"));
        body.getStyleClass().add("ade-placeholder");
        body.setWrapText(true);
        Button add = new Button(tr("ade.session.new.button"));
        add.getStyleClass().add("accent");
        add.setOnAction(e -> newSession());
        String chord = keymap.displayChord(NEW_SESSION);
        Label hint = new Label(chord == null ? "" : tr("ade.empty.chord", chord));
        hint.getStyleClass().add("ade-placeholder");
        VBox box = UiZoom.spacing(new VBox(heading, body, add, hint), 10);
        if (!shared.getSettings().isKeymapChosen()) {
            box.getChildren().add(keymapCard()); // an ADE-only first launch: the IDE's Welcome page never shows
        }
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("ade-empty");
        UiZoom.padding(box, 24);
        center.setTop(null);
        center.setCenter(box);
        center.setBottom(null);
        title.set("");
        idleChanged();
    }

    /**
     * Which keys the user's fingers know, asked once on a first launch, as the IDE's Welcome page asks: a launch that
     * starts with the ADE alone never shows that page, and the default keymap is Emacs (smoke F4). A button per
     * keymap, and a link that keeps the active one. Vim mode is the editor's, so it is offered there only.
     */
    private Region keymapCard() {
        Label heading = new Label(tr("welcome.keymapCard.title"));
        heading.getStyleClass().add("welcome-keymap-title");
        Label caption = new Label(tr("ade.keymapCard.caption"));
        caption.getStyleClass().add("ade-placeholder");
        caption.setWrapText(true);
        FlowPane choices = new FlowPane(UiZoom.px(8), UiZoom.px(8));
        choices.setAlignment(Pos.CENTER);
        for (String id : KeymapManager.AVAILABLE.keySet()) {
            Button choice = new Button(KeymapManager.displayName(id));
            choice.getStyleClass().add("welcome-keymap-choice");
            choice.setUserData(id);
            choice.setOnAction(e -> windows.chooseKeymapFromAde(id));
            choices.getChildren().add(choice);
        }
        Hyperlink keep = new Hyperlink(tr("welcome.keymapCard.keep", KeymapManager.displayName(keymap.activeName())));
        keep.setOnAction(e -> windows.chooseKeymapFromAde(null));
        VBox card = UiZoom.spacing(new VBox(heading, caption, choices, keep), 8);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().addAll("welcome-keymap-card", "ade-keymap-card");
        UiZoom.maxWidth(card, 560);
        card.setMinWidth(0); // the card wraps; it never squeezes the side columns of a narrow window
        return card;
    }

    @Override
    public void settingsApplied() {
        if (!disposed) {
            list.setSort(AdeSessionList.Sort.of(shared.getSettings().getAdeSidebarSort()));
        }
        if (!disposed && shownId == null) {
            showEmpty(); // the New session chord, and the keymap question once it is answered
        }
        if (!disposed && middle.isOpen() && parked.shownId == null) {
            onParked(this::showEmpty);
        }
    }

    private void detachView() {
        shownChat = null;
        unfollowBusy();
        AdeTranscript old = view;
        if (old != null) {
            old.detach();
            view = null;
            availabilityChanged.run();
        }
        header.show(null, null); // this side's header
        if (!inParked) { // the PR watch and the panes follow the focused side only
            panes.follow(null);
            prWatch.follow(null, null);
        }
    }

    /** Stops {@link #followBusy}'s view, if one is attached. */
    private @Nullable Runnable busyUnfollow;

    /**
     * The composer's Send/Stop follows the shown chat's turns from its transcript: a chat an IDE window runs tells
     * the ADE nothing else, so its turns would leave the composer as it was when shown (ADE review 2026-12, M2).
     */
    private void followBusy(Chat chat) {
        unfollowBusy();
        TranscriptModel model = chat.transcript();
        AdeComposer side = composer; // this side's, which stays with it when the focus moves to the other side
        AdeSessionHeader sideHeader = header; // and its header
        TranscriptView follow = event -> {
            if (event instanceof TranscriptEvent.Busy busy) {
                side.setBusy(busy.busy());
                if (!busy.busy()) {
                    sideHeader.refresh(); // the turn ended: its branch may have moved
                    turnEnded(chat); // either side's: a merge seen during its turn archives it now
                }
            } else if (event instanceof TranscriptEvent.PermissionSettled settled && settled.optionId() != null) {
                // After the model's broadcast: moving on detaches this very view.
                Platform.runLater(() -> answered(chat));
            }
        };
        model.attach(follow);
        busyUnfollow = () -> model.detach(follow);
    }

    private void unfollowBusy() {
        Runnable stop = busyUnfollow;
        busyUnfollow = null;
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
        if (current(record) == null && worktreeRemoved(record) && !openedWithoutWorktree.contains(record.id())) {
            Consumer<SessionRecord> restored = back -> {
                update(
                        record.id(),
                        r -> r.withWorktree(back.worktreeFolder(), back.branch(), back.baseBranch())
                                .withWorktreeSnapshot(null));
                records = withRecord(records, back);
                open(back);
            };
            Runnable without = () -> {
                openedWithoutWorktree.add(record.id());
                open(record);
            };
            if (record.worktreeSnapshot() != null) {
                worktrees.restore(record, restored, without);
            } else {
                worktrees.remake(record, restored, without);
            }
            return;
        }
        Chat chat = current(record);
        if (chat != null && !needsResume(chat, record)) {
            showChat(chat, record);
            list.select(record.id());
            composer.focusInput();
            return;
        }
        Chat made = chat != null ? chat : chat(record.id(), folderOf(record), AcpAgentRegistry.from(record.agentId()));
        showChat(made, record);
        list.select(record.id());
        if (record.acpSessionId() == null) {
            composer.focusInput(); // it never ran: the next prompt starts it
            return;
        }
        if (resume(made, record, null)) {
            composer.focusInput();
        }
    }

    /**
     * Resumes {@code made}'s agent session, {@code record}'s, with {@link AgentSession#resume}; then sends {@code
     * thenSend} when given. A chat whose agent was released while idle keeps its transcript on screen and says it is
     * resuming (docs/ade-sessions.md, "Idle release"). False, having said why, when it cannot resume now (the agent
     * is off, or its folder is not trusted). FX thread.
     */
    private boolean resume(Chat made, SessionRecord record, @Nullable String thenSend) {
        String acp = java.util.Objects.requireNonNull(record.acpSessionId());
        AgentSession session = java.util.Objects.requireNonNull(made.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            echo.say(tr("status.agent.disabled")); // as send says: no agent process while the agent is off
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
        boolean wasReleased = released.remove(record.id());
        SessionRecord.Status before = record.status();
        if (wasReleased) {
            resuming(made, true);
            echo.say(tr(thenSend == null ? "ade.session.resuming" : "ade.session.resumingSend", titleOf(record)));
        }
        session.resume(entry, wasReleased, failure -> {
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
                    released.add(record.id()); // tried again, it still keeps what it shows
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
    private void resuming(Chat chat, boolean on) {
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
                Chat chat = chats.get(record.id());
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
                return windows.ideWindowOn(folder);
            }
        };
    }

    /** A chat run here as {@code id}, in {@code folder}, talking to {@code agent}. */
    private Chat chat(String id, @Nullable Path folder, AcpAgentRegistry.AgentDef agent) {
        AdeChatPlace place = new AdeChatPlace(this, folder);
        AgentSession session = place.bind(new AgentSession(place, AtomicFileWrite.systemFileOperations()));
        session.setAgent(agent);
        Chat chat = new Chat(id, session, place);
        chats.put(id, chat);
        // A file the agent wrote: the header reads its counts again once the writes are quiet, never per write.
        AgentChangeSets changes = session.changes();
        if (changes != null) {
            changes.setOnChanged(() -> Platform.runLater(() -> {
                AdeSessionHeader at = headerOf(chat.id); // either side of the split view
                if (at != null && chats.get(chat.id) == chat) {
                    at.changedSoon();
                }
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
        for (Chat c : chats.values()) {
            if (c.id.equals(without)) {
                continue;
            }
            AdeChatPlace place = c.place;
            Path f = place != null
                    ? place.folder()
                    : record(c.id).map(AdeSessions::folderOf).orElse(null);
            if (f != null) {
                out.add(f.toAbsolutePath().normalize());
            }
        }
        return out;
    }

    /** The folder a chat works in: its worktree, else its project; null for a chat with no folder. */
    private static @Nullable Path folderOf(SessionRecord r) {
        String folder =
                r.worktreeFolder() != null && !r.worktreeFolder().isBlank() ? r.worktreeFolder() : r.projectFolder();
        if (folder.isBlank()) {
            return null;
        }
        try {
            return Path.of(folder);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** {@code agent.newSession}: asks for a folder, an agent and a first prompt, then starts the chat. */
    void newSession() {
        if (catalog == null) {
            echo.say(tr("ade.catalog.opening"));
            return;
        }
        List<Path> folders = suggestedFolders();
        Function<List<Path>, Optional<AdeNewSessionDialog.Request>> asked = askNewSession;
        Optional<AdeNewSessionDialog.Request> request = asked != null
                ? asked.apply(folders)
                : AdeNewSessionDialog.ask(
                        window,
                        folders,
                        AcpAgentRegistry.from(shared.getSettings().getAgentClient()),
                        folder -> AdeWorktreeChoice.remembered(records, folder));
        request.ifPresent(this::start);
    }

    /**
     * Starts the chat {@code request} asks for: in a worktree of its own when it asks for one (made first; when it
     * cannot be, nothing starts and the echo area offers to start without one), recorded in the catalog, shown, and
     * sent its first prompt if any.
     */
    void start(AdeNewSessionDialog.Request request) {
        Path folder = request.folder();
        if (request.worktree() && folder != null) {
            Runnable create = () -> worktrees.create(
                    folder,
                    request.prompt(),
                    request.branchName(),
                    request.baseBranch(),
                    made -> startIn(request, made),
                    () -> startIn(request, null));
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
        Path folder = tree != null ? tree.folder() : request.folder();
        String prompt = request.prompt();
        SessionRecord created = SessionRecord.create(
                request.agent().id(),
                request.folder() == null ? "" : request.folder().toString(),
                // Blank, not the current language's "Untitled": shown as untitled in any language, and retitled by
                // the first prompt whatever the language then (ADE review 2026-12, L4).
                prompt.isBlank() ? "" : AgentCoordinator.sessionLabel(prompt),
                System.currentTimeMillis());
        SessionRecord record = tree == null
                ? created
                : created.withWorktree(tree.folder().toString(), tree.branch(), tree.base())
                        .withBaseTyped(!request.baseBranch().isBlank());
        SessionCatalog open = catalog;
        if (open == null) {
            return;
        }
        shared.sessionCatalog(c -> c.add(record));
        records = withRecord(records, record);
        selectWhenListed = record.id();
        Chat chat = chat(record.id(), folder, request.agent());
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
            composer.focusInput();
        }
    }

    private static List<SessionRecord> withRecord(List<SessionRecord> all, SessionRecord added) {
        List<SessionRecord> out = new ArrayList<>(all);
        out.removeIf(r -> r.id().equals(added.id()));
        out.add(added);
        return out;
    }

    /** The folders the New session dialog offers: the window's project, the IDE's open projects, then known ones. */
    List<Path> suggestedFolders() {
        Set<Path> out = new LinkedHashSet<>();
        Path windowProject = project.get();
        if (windowProject != null) {
            out.add(windowProject);
        }
        for (MainController mc : windows.liveControllers()) {
            Path root = mc.windowProjectRoot();
            if (root != null) {
                out.add(root);
            }
        }
        for (Project p : shared.projects().list()) {
            Path root = p.rootPath();
            if (root != null) {
                out.add(root);
            }
        }
        return List.copyOf(out);
    }

    /** Sends {@code text} to the chat shown. FX thread. */
    void send(String text) {
        String id = shownId;
        if (id != null && id.equals(refillOf)) {
            refillOf = null; // sent (or given back as any unsent prompt is): no longer a rewind's
        }
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            composer.setText(text);
            return;
        }
        if (chat.transcript().busy()) {
            // A Retry on an old failure, past the composer's busy guard: never a second prompt on one agent session
            // while a turn runs (ADE review 2026-12, L1).
            echo.say(tr("ade.session.turnRunning"));
            return;
        }
        sendTo(chat, text);
    }

    /**
     * The chat whose rewound prompt the focused side's composer holds, or null (smoke S1 of the M6 checks); the other
     * side's is {@link Side#refillOf}.
     */
    private @Nullable String refillOf;

    /** Rewound prompts kept for their chats while another is shown, by chat id. */
    private final Map<String, String> refills = new HashMap<>();

    /**
     * Before the composer shows another chat (or none): a rewound prompt it holds, as edited, stays with its chat
     * instead of going along, where Send would send it to the wrong chat. Other drafts are left as they are.
     */
    private void keepRefill() {
        String owner = refillOf;
        if (owner == null) {
            return;
        }
        refillOf = null;
        String text = composer.text();
        if (!text.isBlank()) {
            refills.put(owner, text);
        }
        composer.setText("");
    }

    /** After the composer shows {@code id}'s chat: its kept rewound prompt is back, unless the composer holds text. */
    private void restoreRefill(String id) {
        String text = refills.get(id);
        if (text != null && composer.text().isBlank()) {
            refills.remove(id);
            composer.setText(text);
            refillOf = id;
        }
    }

    /** Puts {@code text} back in the composer, when {@code chat} is the one it writes to. */
    private void giveBack(Chat chat, String text) {
        AdeComposer side = composerOf(chat.id); // either side of the split view
        if (side != null) {
            side.setText(text);
        }
    }

    /** Sends {@code text} to {@code chat}, shown or not (a plan comment sent as its turn ends). FX thread. */
    private void sendTo(Chat chat, String text) {
        if (chat.id.equals(handingOff)) {
            // Every prompt comes here, a recap reply and a plan card action too: none reaches the agent a hand off
            // is about to end (merge rehearsal 2026-12-09); the text waits in the composer.
            echo.say(tr("ade.handoff.underWay"));
            giveBack(chat, text);
            return;
        }
        SessionRecord known = record(chat.id).orElse(null);
        AgentCoordinator ide = chat.ide;
        if (ide != null) {
            if (known == null || !runsInIde(ide, known.acpSessionId())) {
                // The window no longer runs this chat: the prompt is kept, and the chat shown as it now is (H1).
                giveBack(chat, text);
                chats.remove(chat.id);
                if (known != null && chat.id.equals(shownId)) {
                    show(known);
                }
                return;
            }
            String note = chat.rewindNote;
            chat.rewindNote = null;
            // The IDE window's agent runs it; both windows show the turn. A rewind's note goes first, as written.
            ide.sendPrompt(note == null ? text : note + "\n\n" + text);
            return;
        }
        if (known != null && needsResume(chat, known) && released.contains(chat.id)) {
            // Its agent was released while idle: it resumes from the agent's log, then the prompt goes.
            if (!resume(chat, known, text)) {
                giveBack(chat, text);
            }
            return;
        }
        if (known != null && needsResume(chat, known)) {
            // Its agent session is resumed rather than replaced by a new one; the prompt waits in the composer (H2).
            giveBack(chat, text);
            if (chat.id.equals(shownId)) {
                open(known);
            }
            return;
        }
        AgentSession session = java.util.Objects.requireNonNull(chat.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            echo.say(tr("status.agent.disabled"));
            giveBack(chat, text);
            return;
        }
        Path folder = chat.place == null ? null : chat.place.folder();
        if (!session.isLive() && folder != null && !trustFor(chat.id, folder)) {
            echo.say(tr("status.agent.untrusted", folder.toString()));
            giveBack(chat, text);
            return;
        }
        TranscriptModel transcript = session.transcript();
        String note = chat.rewindNote; // what a rewind put back: shown under the prompt, sent before it
        chat.rewindNote = null;
        transcript.add(new TranscriptEvent.UserPrompt(text, note, false));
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
        session.send(label, note == null ? text : note + "\n\n" + text, List.of())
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
                        transcript.add(new TranscriptEvent.Failure(message, () -> send(text)));
                        echo.error(tr("status.agent.failed", message));
                        ended = SessionRecord.Status.FAILED;
                    } else if ("cancelled".equals(stopReason)) {
                        transcript.add(new TranscriptEvent.Line(tr("agent.turnCancelled")));
                        ended = SessionRecord.Status.IDLE;
                    } else {
                        ended = SessionRecord.Status.DONE;
                    }
                    boolean seen = showing(chat.id);
                    update(
                            chat.id,
                            r -> r.withStatus(ended).withUnread(!seen).withUpdatedAt(System.currentTimeMillis()));
                    chat.waiting = false;
                    if (ended != SessionRecord.Status.IDLE) {
                        notice(
                                chat,
                                ended == SessionRecord.Status.FAILED
                                        ? AgentAttention.Notice.FAILED
                                        : AgentAttention.Notice.DONE);
                    }
                }));
    }

    /** Stops the turn of the chat shown. */
    void stop() {
        String id = shownId;
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            return;
        }
        if (chat.ide != null) {
            chat.ide.stopTurn();
        } else if (chat.session != null && chat.session.cancel()) {
            echo.say(tr("ade.session.stopping"));
        }
    }

    // --- Rewind to here and the recap's buttons (docs/ade-transcript.md) ------------------------------------------

    /** Test seam: picks the prompt turn the Rewind command rewinds to, from those offered newest first. */
    @Nullable
    Function<List<Integer>, @Nullable Integer> chooseRewind;

    /** The Rewind to here command: rewinds the chat shown to the prompt picked. */
    private void rewindShown() {
        String id = shownId;
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        List<Integer> turns = rewindSession(chat).rewinds().rewindable().stream()
                .filter(turn -> AdeRewind.promptText(chat.transcript(), turn) != null) // this chat's, still shown
                .toList();
        if (turns.isEmpty()) {
            echo.say(tr("ade.rewind.nothing"));
            return;
        }
        Function<List<Integer>, @Nullable Integer> choose = chooseRewind;
        if (choose != null) {
            Integer picked = choose.apply(turns);
            if (picked != null) {
                rewind(chat, picked);
            }
        } else if (turns.size() == 1) {
            rewind(chat, turns.get(0));
        } else {
            pickTurn(chat, turns);
        }
    }

    /** Asks which prompt to rewind to in a picker, the newest first, and rewinds to the one chosen. */
    private void pickTurn(Chat chat, List<Integer> turns) {
        QuickOpen<Integer> picker = new QuickOpen<>(
                tr("ade.rewind.title"),
                tr("ade.rewind.pick"),
                () -> turns,
                turn -> {
                    String text = AdeRewind.promptText(chat.transcript(), turn);
                    return tr("ade.rewind.choice", turn, text == null ? "" : AgentCoordinator.sessionLabel(text));
                },
                turn -> "",
                turn -> {
                    if (turn != null) {
                        rewind(chat, turn);
                    }
                });
        OverlayHost host = overlay;
        Window owner = window;
        if (host == null || owner == null) {
            return; // not built into a window yet: there is nowhere to show the picker
        }
        picker.setOverlayHost(host);
        picker.show(owner);
    }

    /** The session whose change sets {@code chat}'s turns are recorded in: its own, or the IDE window's. */
    private static AgentSession rewindSession(Chat chat) {
        AgentCoordinator ide = chat.ide;
        return ide != null ? ide.session() : java.util.Objects.requireNonNull(chat.session);
    }

    /** Rewinds {@code chat} to before prompt turn {@code turn} (Rewind to here). FX thread. */
    void rewind(Chat chat, int turn) {
        AgentSession session = rewindSession(chat);
        SessionRecord known = record(chat.id).orElse(null);
        Path folder = chat.place != null ? chat.place.folder() : known == null ? null : folderOf(known);
        AdeRewind.rewind(
                new AdeRewind.Host() {
                    @Override
                    public TranscriptModel transcript() {
                        return chat.transcript();
                    }

                    @Override
                    public @Nullable AgentChangeSets changes() {
                        return session.changes();
                    }

                    @Override
                    public AgentRewindBook book() {
                        return session.rewinds();
                    }

                    @Override
                    public @Nullable String textNow(Path file) throws Exception {
                        return session.textNow(file);
                    }

                    @Override
                    public java.util.concurrent.CompletableFuture<@Nullable String> putBack(
                            Path file, String expected, String text) {
                        return session.putBack(file, expected, text);
                    }

                    @Override
                    public AdeRewind.History history() {
                        return localHistory(folder);
                    }

                    @Override
                    public boolean confirm(Confirm.Question question) {
                        return Confirm.ask(window, question, 560);
                    }

                    @Override
                    public void say(String text) {
                        echo.say(text);
                    }

                    @Override
                    public void rewound(@Nullable String prompt, String agentNote) {
                        chat.rewindNote = agentNote;
                        if (prompt != null) {
                            if (chat.id.equals(shownId)) {
                                giveBack(chat, prompt);
                                refillOf = chat.id;
                            } else if (middle.isOpen() && chat.id.equals(parked.shownId)) {
                                giveBack(chat, prompt); // the other side's composer
                                parked.refillOf = chat.id;
                            } else {
                                refills.put(chat.id, prompt); // shown when the chat is
                            }
                        }
                    }
                },
                turn);
    }

    /** Local History's version of a file from before a turn, from {@code folder}'s project bucket. FX thread. */
    private AdeRewind.History localHistory(@Nullable Path folder) {
        return (file, startedAt, endedAt, answer) -> {
            List<HistoryRevision> revisions = shared.historyBucket(history.bucketKey(folder))
                    .getOrDefault(PathKeys.normalizedKey(file), List.of());
            HistoryRevision picked = AdeRewind.pick(revisions, startedAt, endedAt);
            if (picked == null) {
                answer.accept(null);
                return;
            }
            shared.historyService()
                    .content(
                            picked,
                            text -> answer.accept(
                                    text == null ? null : new AdeRewind.Version(text, picked.timestamp())));
        };
    }

    /** What the recap's buttons act on: {@code chat}. */
    private final class ChatRecapHost implements AdeRecapAsker.Host {
        private final Chat chat;

        ChatRecapHost(Chat chat) {
            this.chat = chat;
        }

        @Override
        public @Nullable String lastReply() {
            return chat.transcript().lastReply();
        }

        @Override
        public void reply(String text) {
            sendAfterTurn(chat, text);
        }

        @Override
        public boolean run(String id) {
            CommandRegistry commands = registry;
            if (commands == null || commands.get(id).isEmpty()) {
                echo.say(tr("ade.recap.unavailable", id));
                return false;
            }
            // A pane already shown takes the focus: its command would hide it.
            String pane = AdeWindowState.PANES.stream()
                    .filter(p -> AdeController.paneCommand(p).equals(id))
                    .findFirst()
                    .orElse(null);
            if (pane != null && pane.equals(panes.shown())) {
                panes.focus();
                return true;
            }
            return commands.run(id);
        }
    }

    // --- plan actions (docs/ade-transcript.md, "Plan actions") ----------------------------------------------------

    /** What the task list's plan actions do to {@code chat}'s agent: the one the ADE runs, or the IDE window's. */
    private final class ChatPlanHost implements AdeTurnCards.PlanHost {
        private final Chat chat;

        ChatPlanHost(Chat chat) {
            this.chat = chat;
        }

        private AgentSession session() {
            AgentCoordinator ide = chat.ide;
            return ide != null ? ide.session() : java.util.Objects.requireNonNull(chat.session);
        }

        @Override
        public List<AcpJson.ModeInfo> modes() {
            return session().modes();
        }

        @Override
        public @Nullable String modeId() {
            return session().modeId();
        }

        @Override
        public void switchMode(AcpJson.ModeInfo mode, Runnable then) {
            session().setMode(mode, then);
        }

        @Override
        public void sendAfterTurn(String prompt) {
            AdeSessions.this.sendAfterTurn(chat, prompt);
        }

        @Override
        public void stopTurn() {
            AgentCoordinator ide = chat.ide;
            if (ide != null) {
                ide.stopTurn();
            } else {
                session().cancel();
            }
        }

        @Override
        public void openPlan() {
            showPlanPane();
        }
    }

    /**
     * Sends {@code prompt} to {@code chat} now, or once the turn it runs ends: a comment on a plan written while the
     * agent still works waits for the turn rather than being refused. FX thread.
     */
    void sendAfterTurn(Chat chat, String prompt) {
        TranscriptModel model = chat.transcript();
        if (!model.busy()) {
            sendTo(chat, prompt);
            return;
        }
        // The replay as it attaches says the turn runs (the latest Busy only), so the first Busy(false) is its end.
        TranscriptView once = new TranscriptView() {
            @Override
            public void apply(TranscriptEvent event) {
                if (!(event instanceof TranscriptEvent.Busy busy) || busy.busy()) {
                    return;
                }
                model.detach(this);
                // After the turn's own end is handled (the status, the composer), not inside the model's broadcast.
                Platform.runLater(() -> {
                    if (disposed) {
                        return;
                    }
                    if (chats.get(chat.id) == chat && takesPromptNow(chat)) {
                        sendAfterTurn(chat, prompt); // a turn started meanwhile: it waits for that one too
                    } else {
                        notSent(chat.id, prompt);
                    }
                });
            }
        };
        model.attach(once);
        echo.say(tr("ade.plan.sendsAfterTurn"));
    }

    /**
     * Whether {@code chat} can take a prompt now without a resume or a question: its IDE window still runs it, or
     * its agent here is live. A deferred send never resumes an agent nobody asked for (ADE review 2026-12 round 2,
     * A4).
     */
    private boolean takesPromptNow(Chat chat) {
        AgentCoordinator ide = chat.ide;
        if (ide != null) {
            SessionRecord known = record(chat.id).orElse(null);
            return known != null && runsInIde(ide, known.acpSessionId());
        }
        AgentSession own = chat.session;
        return own != null && own.isLive();
    }

    /**
     * A plan comment that waited for a turn whose chat can no longer take it (its agent ended, its IDE window moved
     * on, it was archived): it goes to that chat's composer, now when the chat is shown, else when it is next
     * shown; and the echo area says so. Never lost, never sent on its own (round 2, A4).
     */
    private void notSent(String id, String prompt) {
        String title = record(id).map(AdeSessions::titleOf).orElse("");
        AdeComposer side = composerOf(id); // either side of the split view
        if (side != null) {
            side.setText(prompt);
            echo.say(tr("ade.plan.notSent"));
            return;
        }
        unsent.put(id, prompt);
        echo.say(tr("ade.plan.notSentHidden", title));
    }

    /** A comment written on the Plan pane: sent to the chat shown, as its turn ends if one runs. */
    private void commentOnPlan(String prompt) {
        String id = shownId;
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        sendAfterTurn(chat, prompt);
    }

    /** Open plan: the Plan pane shows, and takes the focus. */
    private void showPlanPane() {
        if ("plan".equals(panes.shown())) {
            panes.focus();
            return;
        }
        CommandRegistry commands = registry;
        if (commands != null) {
            commands.run(AdeController.paneCommand("plan"));
        }
    }

    @Override
    public @Nullable Region taskCard() {
        AdeTranscript shown = view;
        return shown == null ? null : shown.turnCards().taskCard();
    }

    /** The region cycle enters a side's transcript, not the session header over it. */
    @Override
    public @Nullable Region centerEntry(Region target) {
        if (!middle.isOpen()) {
            return target == middle ? view : null;
        }
        if (target == middle.sideOf(center)) {
            return view;
        }
        return target == middle.sideOf(parked.center) ? parked.view : null;
    }

    private void focusChat() {
        if (center.getBottom() == composer) {
            composer.focusInput();
        } else {
            list.focusList();
        }
    }

    private void step(int direction) {
        list.move(direction);
        list.focusList();
    }

    // --- attention: next waiting, auto-advance, Ctrl+1…9, notifications (docs/ade-sessions.md) -------------------

    /** Flips the list between the status and the project grouping; the choice is kept. */
    void toggleSort() {
        AdeSessionList.Sort next =
                list.sort() == AdeSessionList.Sort.STATUS ? AdeSessionList.Sort.PROJECT : AdeSessionList.Sort.STATUS;
        list.setSort(next);
        keepSort(next);
    }

    /** Keeps the list's grouping in the settings, for every ADE window and the next launch. */
    private void keepSort(AdeSessionList.Sort sort) {
        shared.getSettings().setAdeSidebarSort(sort.id());
        shared.saveSettings();
    }

    /**
     * Shows the next session waiting on you (a permission or a question), after the one selected in the list's order
     * and round to the start; says so when none waits.
     */
    void nextWaiting() {
        SessionRecord selected = list.selected();
        SessionRecord next = nextWaiting(list.shownChats(), selected == null ? null : selected.id(), this::waits);
        if (next == null) {
            echo.say(tr("ade.session.noneWaiting"));
            return;
        }
        bringForward(next);
    }

    /**
     * Whether {@code r} waits on you: listed so, and, for a chat whose transcript this window holds, with a request
     * still unanswered there (the catalog hears an answer a moment after the transcript does).
     */
    private boolean waits(SessionRecord r) {
        if (r.status() != SessionRecord.Status.NEEDS_YOU) {
            return false;
        }
        Chat chat = chats.get(r.id());
        return chat == null || chat.transcript().pendingPermissions() > 0;
    }

    /**
     * Pure: the first chat in {@code shown} (the list's order) after {@code fromId}, round to the start, that
     * {@code waits}; never {@code fromId} itself. Null when none does.
     */
    static @Nullable SessionRecord nextWaiting(
            List<SessionRecord> shown, @Nullable String fromId, java.util.function.Predicate<SessionRecord> waits) {
        int from = -1;
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).id().equals(fromId)) {
                from = i;
                break;
            }
        }
        for (int n = 1; n <= shown.size(); n++) {
            SessionRecord r = shown.get(Math.floorMod(from + n, shown.size()));
            if (!r.id().equals(fromId) && waits.test(r)) {
                return r;
            }
        }
        return null;
    }

    /**
     * The shown chat's permission was answered: when it asks nothing more and auto-advance is on (the setting), the
     * next session waiting on you comes forward. The chat answered is still listed as waiting until the catalog
     * hears it, so it is skipped by id.
     */
    private void answered(Chat chat) {
        if (disposed
                || !chat.id.equals(shownId)
                || chat.transcript().pendingPermissions() > 0
                || !shared.getSettings().isAdeAutoAdvance()) {
            return;
        }
        chat.waiting = false;
        SessionRecord next = nextWaiting(list.shownChats(), chat.id, this::waits);
        if (next != null) {
            bringForward(next);
            echo.say(tr("ade.session.advanced", titleOf(next)));
        }
    }

    /**
     * Selects {@code record} in the list, which shows it, and puts the keyboard in its composer (or the list, for a
     * chat not running). A permission card never takes the focus; its chords answer it from there.
     */
    private void bringForward(SessionRecord record) {
        if (list.select(record.id())) {
            focusChat();
        }
    }

    /** Selects the {@code n}th session in the list as it is shown (1 is the first), and puts the keyboard on it. */
    void goToSession(int n) {
        List<SessionRecord> shown = list.shownChats();
        if (n < 1 || n > shown.size()) {
            echo.say(tr("ade.session.noNth", n));
            return;
        }
        bringForward(shown.get(n - 1));
    }

    /**
     * A desktop notification that {@code chat} waits on you, ended its turn or failed, as Settings say for that kind:
     * off, unless you look at it (the ADE window has the focus and shows it, on either side of the split), or
     * always. Only for chats the ADE runs: an IDE window notifies about its own.
     */
    private void notice(Chat chat, AgentAttention.Notice notice) {
        if (chat.session == null || disposed) {
            return;
        }
        Settings settings = shared.getSettings();
        String mode = switch (notice) {
            case NEEDS_YOU -> settings.getAdeNotifyNeedsYou();
            case DONE -> settings.getAdeNotifyDone();
            case FAILED -> settings.getAdeNotifyFailed();
        };
        boolean viewing = showing(chat.id) && windowFocused.getAsBoolean(); // either side of the split
        if (!AgentAttention.posts(AgentAttention.Mode.of(mode), viewing)) {
            return;
        }
        // The record may not have heard the chat's first title yet (catalog writes land a moment later).
        String title = record(chat.id)
                .map(SessionRecord::title)
                .filter(t -> !t.isBlank())
                .orElse(chat.transcript().title());
        if (title.isBlank()) {
            title = tr("ade.session.untitled");
        }
        String body = switch (notice) {
            case NEEDS_YOU -> tr("agent.notify.needsYou");
            case DONE -> tr("agent.notify.done");
            case FAILED -> tr("ade.notify.failed");
        };
        AgentOpsHost.poster.accept(tr("ade.notify.title", title), body);
    }

    private void answer(String kind) {
        AdeTranscript shown = view;
        if (shown == null || !shown.answerPermission(kind)) {
            echo.say(tr("ade.permission.none"));
        }
    }

    // --- the session header, the ways back, Hand off (docs/ade-worktrees.md) -------------------------------------

    /** The chat shown, or null with the echo area saying none is open. */
    private @Nullable Chat chatToActOn() {
        String id = shownId;
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null || view == null) {
            echo.say(tr("ade.session.noneOpen"));
            return null;
        }
        return chat;
    }

    /** Review: the Diff pane, on the chat's branch when it has a worktree (what the header counts). */
    private void reviewSession() {
        if (chatToActOn() == null) {
            return;
        }
        CommandRegistry commands = registry;
        if (!"diff".equals(panes.shown()) && commands != null) {
            commands.run(AdeController.paneCommand("diff"));
        }
        panes.focus();
    }

    /** The header's branch: the folder the shown chat works in, as a project in an IDE window. */
    private void openSessionInIde() {
        Chat chat = chatToActOn();
        if (chat == null) {
            return;
        }
        Path folder = record(chat.id).map(r -> contextOf(chat, r).folder()).orElse(null);
        if (folder == null) {
            echo.say(tr("ade.header.noFolder"));
            return;
        }
        windows.inIdeOn(folder, c -> {});
    }

    /**
     * Why {@code command}, one of the session header's (Review, Open in IDE, a way back, Hand off), cannot act on the
     * chat shown now, as a sentence; null when it can, or for any other command. The commands say it in the echo area
     * when run, and the menus and palette gray their rows with it ({@link #unavailable}, KBD-04). Cheap: FX state
     * only, no git. FX thread.
     */
    private @Nullable String headerReason(String command) {
        return switch (command) {
            case SESSION_REVIEW,
                    SESSION_OPEN_IN_IDE,
                    MERGE,
                    CHERRY_PICK,
                    PUSH,
                    HAND_OFF_TO_WORKTREE,
                    HAND_OFF_TO_PROJECT -> whyNot(command);
            default -> null;
        };
    }

    private @Nullable String whyNot(String command) {
        String id = shownId;
        Chat chat = id == null ? null : chats.get(id);
        SessionRecord r = chat == null || view == null ? null : record(chat.id).orElse(null);
        if (chat == null || r == null) {
            return tr("ade.session.noneOpen");
        }
        if (command.equals(SESSION_REVIEW) || command.equals(SESSION_OPEN_IN_IDE)) {
            return null;
        }
        boolean inTree = AdeSessionHeader.inWorktree(r);
        boolean handOff = command.equals(HAND_OFF_TO_WORKTREE) || command.equals(HAND_OFF_TO_PROJECT);
        if (!handOff) {
            if (!inTree || r.branch() == null) {
                return tr("ade.back.noWorktree");
            }
            if (!command.equals(PUSH) && chat.transcript().busy()) {
                return tr("ade.back.turnRunning");
            }
            return waysBack.busy() ? tr("ade.back.underWay") : null;
        }
        if (chat.ide != null) {
            return tr("ade.handoff.runsInIde", titleOf(r));
        }
        AgentSession session = chat.session;
        if (session == null) {
            return tr("ade.session.noneOpen");
        }
        boolean toWorktree = command.equals(HAND_OFF_TO_WORKTREE);
        if (toWorktree && inTree) {
            return tr("status.agent.moveAlready", r.branch() == null ? "" : r.branch());
        }
        if (!toWorktree && !inTree) {
            return tr("ade.handoff.notInWorktree");
        }
        if (r.projectFolder().isBlank()) {
            return tr("ade.handoff.noProject");
        }
        if (r.acpSessionId() != null && !session.agent().inProcess()) {
            return tr("status.agent.moveOnlyEditora", session.agent().displayName());
        }
        if (chat.transcript().busy()) {
            return tr("status.agent.moveBusy");
        }
        return waysBack.busy() ? tr("ade.back.underWay") : null;
    }

    /** A way back from the shown chat's worktree: refused on a chat with none; asked, then run off the FX thread. */
    private void wayBack(AdeWaysBack.Kind kind) {
        String why = whyNot(
                switch (kind) {
                    case MERGE -> MERGE;
                    case CHERRY_PICK -> CHERRY_PICK;
                    case PUSH -> PUSH;
                });
        if (why != null) {
            echo.say(why);
            return;
        }
        Chat chat = java.util.Objects.requireNonNull(chats.get(shownId));
        SessionRecord r = record(chat.id).orElseThrow();
        String tree = java.util.Objects.requireNonNull(r.worktreeFolder());
        Path folder = contextOf(chat, r).folder();
        waysBack.wayBack(
                r,
                kind,
                folder == null ? Path.of(tree) : folder,
                AdeWaysBackFlow.remembered(records, r.projectFolder()),
                went -> wentBack(r, went));
    }

    /**
     * A merge or cherry-pick landed: the chat is marked as gone back (so "Ready to merge" no longer applies), and the
     * echo area offers to archive it, which offers its worktree's removal.
     */
    private void wentBack(SessionRecord r, AdeWaysBackFlow.WentBack went) {
        SessionRecord.WayBack way = went.style();
        String head = went.done().branchHead();
        update(r.id(), x -> x.withMerged(way, head));
        AdeWaysBack.Plan plan = went.plan();
        String key = switch (way) {
            case SQUASH -> "ade.back.squashed";
            case CHERRY_PICK -> "ade.back.picked";
            case MERGE -> "ade.back.merged";
        };
        String said = tr(key, plan.branch(), plan.base(), went.done().landed());
        echo.sayWithAction(
                said, tr("ade.back.archiveAndRemove"), () -> record(r.id()).ifPresent(x -> archive(x, true)));
        AdeSessionHeader at = headerOf(r.id()); // either side of the split view
        if (at != null) {
            at.refresh();
        }
    }

    /**
     * Hand off: the shown chat, run here, moves to a new worktree ({@code toWorktree}) or back to its project folder,
     * and goes on there: its agent session resumes in the new folder, with that folder's own services (ADE M2,
     * decision 2). Refused while its turn runs, while an IDE window has unsaved files there, and for an agent that
     * cannot reopen a chat in another folder — as Move Chat to Worktree is.
     */
    void handOff(boolean toWorktree) {
        String why = whyNot(toWorktree ? HAND_OFF_TO_WORKTREE : HAND_OFF_TO_PROJECT);
        if (why != null) {
            echo.say(why);
            return;
        }
        Chat chat = java.util.Objects.requireNonNull(chats.get(shownId));
        SessionRecord r = record(chat.id).orElseThrow();
        Path project = Path.of(r.projectFolder());
        Path here = contextOf(chat, r).folder();
        int unsaved = unsavedUnder(project) + (here == null || here.startsWith(project) ? 0 : unsavedUnder(here));
        if (unsaved > 0) {
            echo.say(tr("status.agent.moveUnsaved", String.valueOf(unsaved)));
            return;
        }
        handingOff = chat.id;
        Runnable over = () -> {
            if (chat.id.equals(handingOff)) {
                handingOff = null;
            }
        };
        if (toWorktree) {
            waysBack.handOffToWorktree(
                    project,
                    titleOf(r),
                    moved -> {
                        AdeWorktrees.Made made = java.util.Objects.requireNonNull(moved.made());
                        if (shared.getTrustStore().isTrusted(project)) {
                            shared.getTrustStore().trust(made.folder());
                            shared.saveTrust();
                            windows.broadcastTrustChanged();
                        }
                        moveChat(
                                chat,
                                made.folder(),
                                x -> x.withWorktree(made.folder().toString(), made.branch(), made.base())
                                        .withMerged(null, null),
                                tr("ade.handoff.movedToWorktree", made.branch(), moved.files()));
                    },
                    over);
            return;
        }
        String branch = java.util.Objects.requireNonNull(r.branch());
        Path tree = here != null ? here : Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        waysBack.handOffToProject(
                tree,
                branch,
                project,
                moved -> {
                    String said = tr("ade.handoff.movedToProject", project.toString(), moved.files());
                    moveChat(
                            chat, project, x -> x.withWorktree(null, null, null).withMerged(null, null), said);
                    // The worktree is left as it was: its removal is offered, through the same path as an archive's.
                    echo.sayWithAction(
                            said,
                            tr("ade.handoff.removeWorktree"),
                            () -> worktrees.offerRemoval(r, changed -> {}, kept -> echo.say(kept)));
                },
                over);
    }

    /**
     * Moves {@code chat} to {@code folder} and goes on there: the record changes as {@code change} says (through the
     * catalog's ordered write chain), the old agent ends and releases its folder's services, and a new place in
     * {@code folder} resumes the same agent session, so the chat continues with what it said. {@code line} is added
     * to the transcript once it has. FX thread.
     */
    private void moveChat(Chat chat, Path folder, UnaryOperator<SessionRecord> change, String line) {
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
        boolean shown = chat.id.equals(shownId);
        // The focus may have moved to the other side of the split view while the hand off ran.
        boolean shownThere = !shown && middle.isOpen() && chat.id.equals(parked.shownId);
        if (shown) {
            detachView();
        } else if (shownThere) {
            onParked(this::detachView);
        }
        old.dispose(); // its agent ends, and its folder's services are released (Place.ended)
        Chat moved = chat(chat.id, folder, agent);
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

    /** How many files IDE windows hold unsaved under {@code folder}. */
    private int unsavedUnder(Path folder) {
        Path root = folder.toAbsolutePath().normalize();
        int n = 0;
        for (MainController mc : windows.liveControllers()) {
            for (javafx.scene.control.Tab tab : mc.editorArea.tabs()) {
                EditorBuffer buffer = MainController.bufferOf(tab);
                Path file = buffer == null ? null : buffer.getPath();
                if (buffer != null
                        && buffer.isDirty()
                        && file != null
                        && file.toAbsolutePath().normalize().startsWith(root)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** What the header asks of the window: a folder's changes and branch, off the FX thread, and its commands. */
    private AdeSessionHeader.Host headerHost() {
        return new AdeSessionHeader.Host() {
            @Override
            public void changes(
                    Path folder,
                    com.editora.git.GitService.ChangesBase base,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                folderChanges(folder, base, done);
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

    /** What the ways back ask of the window: the echo area, the dialogs' owner, and a push with the folder's Git. */
    private AdeWaysBackFlow.Host waysBackHost() {
        return new AdeWaysBackFlow.Host() {
            @Override
            public AdeController.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public void push(
                    Path top,
                    String branch,
                    String upstream,
                    String remote,
                    java.util.function.Consumer<com.editora.process.ProcessRunner.Result> done) {
                ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(top, "ade:push");
                lease.services()
                        .git()
                        .runNetwork(
                                top,
                                r -> {
                                    lease.close();
                                    done.accept(r);
                                },
                                com.editora.git.GitService.pushArgs(branch, upstream, remote));
            }
        };
    }

    /** The changes in {@code folder} since it left {@code base}, with the folder's own Git, off the FX thread. */
    private void folderChanges(
            Path folder,
            com.editora.git.GitService.ChangesBase base,
            java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade:diff");
        lease.services().git().workingChanges(folder, base, result -> {
            lease.close();
            done.accept(result);
        });
    }

    /** The header over the transcript (tests). */
    AdeSessionHeader header() {
        return header;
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
        return r.title().isBlank() ? tr("ade.session.untitled") : r.title();
    }

    void rename(SessionRecord record) {
        promptText(tr("ade.session.rename.title"), tr("ade.session.rename.label"), titleOf(record), name -> {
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
        if (archived
                && !mayEndTerminalsOf(
                        record.id(), tr("ade.terminals.archiveHeader"), tr("ade.terminals.archiveAction"))) {
            return;
        }
        if (archived) {
            letGo(record);
        }
        shared.sessionCatalog(c -> c.archive(record.id(), archived));
        if (archived) {
            Runnable undo = () -> shared.sessionCatalog(c -> c.archive(record.id(), false));
            echo.sayWithAction(tr("ade.session.archived", titleOf(record)), tr("ade.undo"), undo);
            worktrees.offerRemoval(
                    record,
                    this::worktreeChanged,
                    kept -> echo.sayWithAction(kept, tr("ade.undo"), undo)); // the archive's Undo stays offered
        } else {
            echo.say(tr("ade.session.unarchived", titleOf(record)));
        }
    }

    /** The chat is archived: its agent stops, and it leaves the middle column. */
    private void letGo(SessionRecord record) {
        Chat chat = chats.remove(record.id());
        if (chat != null && chat.session != null) {
            chat.session.dispose();
        }
        unshow(record.id()); // whichever side shows it
        panes.chatsChanged();
    }

    // --- the pull request ----------------------------------------------------------------------------------------

    private AdePrWatch.Events prEvents() {
        return new AdePrWatch.Events() {
            @Override
            public void adopt(SessionRecord record, int number, com.editora.github.Forge forge) {
                update(record.id(), r -> r.prNumber() == 0 ? r.withPullRequest(number, forge.id()) : r);
            }

            @Override
            public void merged(SessionRecord record) {
                archiveOnMerge(record);
            }
        };
    }

    /**
     * The chat's pull request merged: the chat is archived, with Undo, as Archive does, but its worktree is left as it
     * is (removing it stays its own action). A chat whose turn still runs is archived when the turn ends. An Undo keeps
     * the chat out of this for the rest of the window's life.
     */
    void archiveOnMerge(SessionRecord record) {
        if (record.archived() || autoArchived.contains(record.id()) || catalog == null) {
            return;
        }
        Chat chat = chats.get(record.id());
        if (chat != null && chat.transcript().busy()) {
            mergedWhileBusy = record.id();
            return;
        }
        autoArchived.add(record.id()); // asked once: a No below keeps it for the window's life too
        if (!mayEndTerminalsOf(record.id(), tr("ade.terminals.archiveHeader"), tr("ade.terminals.archiveAction"))) {
            return; // a program in its Terminal pane still runs (round 2, K1)
        }
        letGo(record);
        shared.sessionCatalog(c -> c.archive(record.id(), true));
        Runnable undo = () -> shared.sessionCatalog(c -> c.archive(record.id(), false));
        String mark = AdePr.mark(prWatch.now().forge(), record.prNumber());
        echo.sayWithAction(tr("ade.pr.archivedOnMerge", titleOf(record), mark), tr("ade.undo"), undo);
    }

    /** The shown chat's turn ended: its branch may have moved, and a merge seen during the turn archives it now. */
    private void turnEnded(Chat chat) {
        if (chat.id.equals(mergedWhileBusy)) {
            mergedWhileBusy = null;
            record(chat.id).ifPresent(this::archiveOnMerge);
            return;
        }
        prWatch.refresh();
    }

    /**
     * Fix checks: the names of the shown chat's failing checks and the end of their log, as the forge gives it, drafted
     * as a prompt in the composer. It is never sent: the user reads it, edits it and sends it.
     */
    void fixChecks() {
        AdePrWatch.Snapshot s = prWatch.now();
        com.editora.github.PrViewParser.PrDetail pr = s.status().pr();
        com.editora.github.Forge forge = s.forge();
        Path folder = s.folder();
        if (pr == null || forge == null || folder == null) {
            echo.say(tr("ade.pr.fix.noPr"));
            return;
        }
        List<com.editora.github.ChecksParser.CheckRun> failing = s.status().failing();
        if (failing.isEmpty()) {
            echo.say(tr("ade.pr.fix.noneFailing"));
            return;
        }
        String id = shownId;
        echo.say(tr("ade.pr.fix.reading"));
        prHost.failedLog(folder, forge, failing, log -> {
            AdeComposer side = id == null ? null : composerOf(id); // the focus may have moved to the other side
            if (side == null) {
                return; // the chat is not shown now: no composer is this one's
            }
            side.draft(AdePr.fixChecksPrompt(forge, pr.number(), failing, log));
            if (side == composer) {
                side.focusInput();
            }
            echo.say(tr("ade.pr.fix.drafted"));
        });
    }

    /** Shows the PR pane through the window's own command. */
    private void showPrPane() {
        CommandRegistry r = registry;
        if (r != null && !"pr".equals(panes.shown())) {
            r.run(AdeController.paneCommand("pr"));
        }
    }

    /** The banner over the transcript (tests). */
    AdePrBanner prBanner() {
        return prBanner;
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
        Chat chat = chats.remove(record.id());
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
        Chat chat = current(record);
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
            Map.Entry<String, Chat> e = it.next();
            if (e.getValue().ide == ide) {
                it.remove();
                dropped = true;
                shownGone |= e.getKey().equals(shownId);
                parkedGone |= e.getKey().equals(parked.shownId);
            }
        }
        String shown = shownId;
        if (shownGone && shown != null) {
            Optional<SessionRecord> r = record(shown);
            if (r.isPresent()) {
                show(r.get());
            } else {
                showEmpty();
            }
        }
        String other = parked.shownId;
        if (parkedGone && other != null) {
            Optional<SessionRecord> r = record(other);
            onParked(() -> r.ifPresentOrElse(this::show, this::showEmpty)); // the other side's, as it now is
        }
        if (dropped) {
            panes.chatsChanged(); // a folder only those chats worked in lets its terminal go now (round 2, K6)
        }
    }

    // --- AdeChatPlace.Owner --------------------------------------------------------------------------------------

    @Override
    public void saveSettings() {
        shared.saveSettings();
    }

    @Override
    public AdeChatPlace.FolderBridge folderBridge(Path folder, String holder) {
        // A lease: nothing is built until a tool asks, and the folder's services outlive the chat for a while.
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, holder);
        WindowlessMcpBridge home = new WindowlessMcpBridge(lease.services(), shared, shared::getSettings);
        return new AdeChatPlace.FolderBridge(windows.sessionBridge(home), () -> {
            home.close();
            lease.close();
        });
    }

    @Override
    public void reviewChanges(AgentSession session, AgentChangeSets.@Nullable Turn turn) {
        Chat chat = chatOf(session);
        if (chat != null && chat.id.equals(shownId)) {
            panes.review(turn == null ? null : turn.number());
        }
    }

    @Override
    public java.util.concurrent.CompletableFuture<Boolean> saveInIde(EditorBuffer buffer) {
        MainController owner = windows.ownerOf(buffer);
        return owner == null
                ? java.util.concurrent.CompletableFuture.completedFuture(false)
                : owner.fileWorkflows.saveReportingOutcome(buffer);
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
                folderChanges(folder, base, done);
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
        String id = shownId;
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            return false;
        }
        if (chat.transcript().busy()) {
            echo.say(tr("ade.diff.sendBusy"));
            return false;
        }
        String draft = composer.text();
        send(prompt);
        if (!composer.text().equals(prompt)) {
            return true;
        }
        // Not sent (the agent is off, the folder untrusted, the chat resuming): send left it in the composer. A draft
        // you were writing comes back; else the prompt waits there for Send.
        if (!draft.isBlank()) {
            composer.setText(draft);
        } else {
            echo.say(tr("ade.diff.sendInComposer"));
        }
        return false;
    }

    @Override
    public Settings settings() {
        return shared.getSettings();
    }

    @Override
    public @Nullable Path configDir() {
        return shared.getConfigDir();
    }

    @Override
    public @Nullable Window window() {
        return window;
    }

    @Override
    public void status(@Nullable String text) {
        echo.say(text);
    }

    @Override
    public ExecutorService lifecycle() {
        return lifecycle;
    }

    @Override
    public AdeHistoryRecorder history() {
        return history;
    }

    @Override
    public @Nullable EditorBuffer openBuffer(Path file) {
        return windows.bufferAnywhere(file);
    }

    @Override
    public void reloadUnmodified(Path file) {
        windows.reloadUnmodifiedAnywhere(file);
    }

    @Override
    public void openInIde(Path file, int line) {
        windows.openInIde(file, line);
    }

    @Override
    public DocumentWriteSequencer.@Nullable Ticket beginDocumentWrite(Path file) {
        return shared.documentWrites().begin(file);
    }

    /**
     * {@link #trust} for chat {@code id}: while the question is open the sidebar lists the chat as waiting on you, not
     * under Done (M6 check S9). The dialog is modal, so the mark lives in the list, never in the catalog.
     */
    private boolean trustFor(String id, Path folder) {
        if (shared.getTrustStore().isTrusted(folder)) {
            return true;
        }
        list.setAsking(Set.of(id));
        try {
            return trust(folder);
        } finally {
            list.setAsking(Set.of());
        }
    }

    @Override
    public boolean trust(Path folder) {
        if (shared.getTrustStore().isTrusted(folder)) {
            return true;
        }
        TrustPrompts.Prompt prompt = TrustPrompts.agentFolder(window, folder);
        if (Dialogs.showAndWait(prompt.alert()).orElse(ButtonType.CANCEL) != prompt.trust()) {
            return false;
        }
        shared.getTrustStore().trust(folder);
        shared.saveTrust();
        windows.broadcastTrustChanged();
        return true;
    }

    @Override
    public void openUrl(String url) {
        windows.openUrlFromAde(url);
    }

    @Override
    public void promptText(String title, String label, String initial, java.util.function.Consumer<String> onAccept) {
        TextInputDialog dialog = Dialogs.styled(new TextInputDialog(initial));
        if (window != null) {
            dialog.initOwner(window);
        }
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(label);
        Dialogs.showAndWait(dialog).ifPresent(onAccept);
    }

    @Override
    public boolean shown(AgentSession session) {
        return !disposed; // every chat the ADE runs keeps its transcript, shown or not
    }

    @Override
    public void show(AgentSession session, boolean ask) {
        Chat chat = chatOf(session);
        if (ask && chat != null && !showing(chat.id)) {
            record(chat.id).ifPresent(r -> echo.warn(tr("ade.session.needsYou", titleOf(r))));
        }
    }

    @Override
    public void busyChanged(AgentSession session) {
        KeepAwake.set(session, session.transcript().busy() && !disposed);
        Chat chat = chatOf(session);
        AdeComposer side = chat == null ? null : composerOf(chat.id);
        if (side != null) {
            side.setBusy(session.transcript().busy());
        }
        if (chat != null) {
            idle.touch(chat.id); // a turn (or a resume) began or ended
            idleChanged();
        }
    }

    @Override
    public void started(AgentSession session) {
        Chat chat = chatOf(session);
        AdeComposer side = chat == null ? null : composerOf(chat.id);
        if (side != null) {
            side.setAgent(session.agent().displayName());
        }
        if (chat != null) {
            released.remove(chat.id); // it runs again, whoever started it
            releaseIdle(); // one more live agent: over the cap, the least recently used idle one goes
        }
    }

    @Override
    public void activity(AgentSession session, @Nullable String text, boolean needsYou) {
        Chat chat = chatOf(session);
        if (chat == null) {
            return;
        }
        if (needsYou && !chat.waiting) {
            chat.waiting = true;
            notice(chat, AgentAttention.Notice.NEEDS_YOU);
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
        Chat chat = chatOf(session);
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
     * Shows the chat this window runs live as agent session {@code acpSessionId} and returns true; false when none
     * does (a chat shown from an IDE window's session is that window's, not this one's). An IDE window asks before it
     * resumes a chat, so one chat is never run by two agents (ADE review 2026-12, O1). FX thread.
     */
    boolean showLive(String acpSessionId) {
        for (Chat c : chats.values()) {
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

    private @Nullable Chat chatOf(AgentSession session) {
        for (Chat c : chats.values()) {
            if (c.session == session) {
                return c;
            }
        }
        return null;
    }

    // --- the split view (docs/ade-sessions.md, "Split view") ----------------------------------------------------

    /**
     * The side of the middle column the focus is not on. The focused side's chat is in this class's own fields
     * ({@code center}, {@code composer}, {@code view}, {@code shownId}, {@code busyUnfollow}), which every command
     * reads; moving the focus swaps the two ({@link #swapSides}).
     */
    private static final class Side {
        BorderPane center;
        AdeComposer composer;

        @Nullable
        AdeTranscript view;

        @Nullable
        String shownId;

        @Nullable
        Chat shownChat;

        @Nullable
        Runnable busyUnfollow;

        /** The chat whose rewound prompt this side's composer holds, or null. */
        @Nullable
        String refillOf;

        /** This side's session header, and the box over its transcript that holds it. */
        AdeSessionHeader header;

        VBox top;

        Side(BorderPane center, AdeComposer composer, AdeSessionHeader header, VBox top) {
            this.center = center;
            this.composer = composer;
            this.header = header;
            this.top = top;
        }
    }

    /** Swaps the focused side's fields with {@link #parked}'s; nothing else changes. */
    private void swapSides() {
        BorderPane c = center;
        center = parked.center;
        parked.center = c;
        AdeComposer k = composer;
        composer = parked.composer;
        parked.composer = k;
        AdeTranscript v = view;
        view = parked.view;
        parked.view = v;
        String id = shownId;
        shownId = parked.shownId;
        parked.shownId = id;
        Chat c2 = shownChat;
        shownChat = parked.shownChat;
        parked.shownChat = c2;
        Runnable b = busyUnfollow;
        busyUnfollow = parked.busyUnfollow;
        parked.busyUnfollow = b;
        String r = refillOf;
        refillOf = parked.refillOf;
        parked.refillOf = r;
        AdeSessionHeader h = header;
        header = parked.header;
        parked.header = h;
        VBox t = top;
        top = parked.top;
        parked.top = t;
    }

    /** Whether {@link #onParked} runs: the fields hold the other side's, so no focus change may swap them. */
    private boolean inParked;

    /** Runs {@code task} on the other side, as though it were focused; the focus stays where it is. */
    private void onParked(Runnable task) {
        swapSides();
        inParked = true;
        try {
            task.run();
        } finally {
            inParked = false;
            swapSides();
            followFocused();
        }
    }

    /**
     * The side panes, the PR banner and watch, and the window's title follow the focused side's chat. The banner is
     * one node: it moves to the focused side when that side shows a chat.
     */
    private void followFocused() {
        String id = shownId;
        SessionRecord r = id == null ? null : record(id).orElse(null);
        Chat chat = id == null ? null : chats.get(id);
        if (prBanner.getParent() != top) { // the one PR banner goes under the focused side's header
            parked.top.getChildren().remove(prBanner);
            top.getChildren().add(prBanner);
        }
        if (chat != null && r != null && view != null) {
            AdePane.Context context = contextOf(chat, r);
            panes.followChat(context);
            prWatch.follow(r, context.folder());
        } else {
            panes.follow(null);
            prWatch.follow(null, null);
        }
        title.set(r == null ? "" : titleOf(r));
        availabilityChanged.run(); // the card commands act on the focused side's cards
    }

    /**
     * The side holding {@code side} takes the focus (a click or the keyboard went into it): the sidebar selects its
     * chat and fills it from now on, and the side panes follow its chat. Nothing when it has the focus already.
     */
    void focusSide(BorderPane side) {
        if (side == center || side != parked.center || disposed || inParked) {
            return;
        }
        swapSides();
        middle.setFocused(center);
        followFocused();
        String id = shownId;
        if (id == null || !list.select(id)) {
            list.clearSelection(); // the sidebar's selection is always the focused side's chat
        }
    }

    /** {@code ade.toggleSplit}: a second side opens beside the chat, focused and empty; or the other side closes. */
    void toggleSplit() {
        if (middle.isOpen()) {
            clearParked();
            middle.close(center);
            idleChanged();
            echo.say(tr("ade.split.closed"));
            return;
        }
        middle.open();
        focusSide(parked.center);
        showEmpty();
        list.focusList();
        echo.say(tr("ade.split.opened"));
        splitHint = true;
    }

    /** Whether the echo area still says {@code ade.split.opened}: cleared once a chat is picked for that side. */
    private boolean splitHint;

    /** Whether the split view is open (tests). */
    boolean splitOpen() {
        return middle.isOpen();
    }

    /** The middle column (tests). */
    AdeSplitView split() {
        return middle;
    }

    /** The chat the side the focus is not on shows, or null (tests). */
    @Nullable
    String otherShownId() {
        return middle.isOpen() ? parked.shownId : null;
    }

    /** The side the focus is not on: what it showed goes, and its views let go of their chats. */
    private void clearParked() {
        AdeTranscript gone = parked.view;
        parked.view = null;
        if (gone != null) {
            gone.detach();
        }
        Runnable stop = parked.busyUnfollow;
        parked.busyUnfollow = null;
        if (stop != null) {
            stop.run();
        }
        parked.shownId = null;
        parked.shownChat = null;
        parked.header.show(null, null);
        parked.center.setTop(null);
        parked.center.setCenter(null);
        parked.center.setBottom(null);
    }

    /**
     * Whether the other side shows chat {@code id}: a chat shows on one side only, so the focus moves there instead,
     * and the echo area says so.
     */
    private boolean shownOnOtherSide(String id) {
        if (!middle.isOpen() || !id.equals(parked.shownId)) {
            return false;
        }
        focusSide(parked.center);
        echo.say(tr("ade.split.otherSide"));
        return true;
    }

    /** Whether a side shows chat {@code id}. */
    private boolean showing(String id) {
        return id.equals(shownId) || middle.isOpen() && id.equals(parked.shownId);
    }

    /** The session header of the side showing chat {@code id}, or null when none does. */
    private @Nullable AdeSessionHeader headerOf(String id) {
        if (id.equals(shownId)) {
            return header;
        }
        return middle.isOpen() && id.equals(parked.shownId) ? parked.header : null;
    }

    /** The composer of the side showing chat {@code id}, or null when none does. */
    private @Nullable AdeComposer composerOf(String id) {
        if (id.equals(shownId)) {
            return composer;
        }
        return middle.isOpen() && id.equals(parked.shownId) ? parked.composer : null;
    }

    /** Chat {@code id} left the window: the side showing it shows the empty state. */
    private void unshow(String id) {
        idle.forget(id);
        released.remove(id);
        if (id.equals(shownId)) {
            showEmpty();
        } else if (middle.isOpen() && id.equals(parked.shownId)) {
            onParked(this::showEmpty);
        }
    }

    @Override
    public List<@Nullable Region> centerRegions() {
        List<@Nullable Region> out = new ArrayList<>();
        if (!middle.isOpen()) {
            out.add(middle);
            out.add(taskCard());
            return out;
        }
        BorderPane left = middle.left();
        for (BorderPane side : List.of(left, left == center ? parked.center : center)) {
            AdeTranscript shown = side == center ? view : parked.view;
            out.add(middle.sideOf(side));
            out.add(shown == null ? null : shown.turnCards().taskCard());
        }
        return out;
    }

    @Override
    public Region focusedCenter() {
        return middle.isOpen() ? middle.sideOf(center) : middle;
    }

    @Override
    public void saveState(com.editora.config.AdeWindowState state) {
        com.editora.config.AdeWindowState pending = restoreSplit;
        if (pending != null) {
            // Not listed yet: what was read is kept as it was.
            state.split = pending.split;
            state.splitDivider = pending.splitDivider;
            state.splitChats = pending.splitChats;
            state.splitFocus = pending.splitFocus;
            return;
        }
        boolean leftFocused = middle.left() == center;
        String focused = shownId == null ? "" : shownId;
        String other = parked.shownId == null ? "" : parked.shownId;
        state.split = middle.isOpen();
        state.splitDivider = middle.divider();
        // With the split closed, the first is the chat shown, so it comes back too (Pauta WIN-08, M6 P7).
        state.splitChats = middle.isOpen()
                ? List.of(leftFocused ? focused : other, leftFocused ? other : focused)
                : List.of(focused, "");
        state.splitFocus = leftFocused ? 0 : 1;
    }

    @Override
    public void restoreState(com.editora.config.AdeWindowState state) {
        middle.setDivider(state.splitDivider);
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
            if (shownId == null && kept.isPresent()) {
                list.select(kept.get().id()); // shows it, as a click does: no agent starts
            }
            return;
        }
        if (!middle.isOpen()) {
            middle.open();
        }
        // The left side is the one the fields hold now: the right is filled on the other.
        record(saved.splitChats.get(0)).ifPresent(this::show);
        Optional<SessionRecord> right = record(saved.splitChats.get(1));
        onParked(() -> right.ifPresentOrElse(this::show, this::showEmpty));
        if (saved.splitFocus == 1) {
            focusSide(parked.center);
        } else {
            String id = shownId;
            if (id != null) {
                list.select(id);
            }
        }
    }

    // --- idle release (docs/ade-sessions.md, "Idle release") ------------------------------------------------------

    /** What the shown chats or a chat's turn changed: the shown ones are used now, and the timer is set again. */
    private void idleChanged() {
        if (disposed) {
            return;
        }
        Set<String> shown = new HashSet<>();
        if (shownId != null) {
            shown.add(shownId);
        }
        if (middle.isOpen() && parked.shownId != null) {
            shown.add(parked.shownId);
        }
        idle.seen(shown);
        armIdle();
    }

    /** Sets the timer for the next idle chat whose delay runs out; stops it when none waits. */
    private void armIdle() {
        long wait = idle.untilNext(idleStates());
        idleTimer.stop();
        if (wait >= 0) {
            idleTimer.setDuration(javafx.util.Duration.millis((double) Math.max(1, wait / 1_000_000)));
            idleTimer.playFromStart();
        }
    }

    /** What each chat run here is now, for {@link AdeIdleAgents}. */
    private List<AdeIdleAgents.ChatState> idleStates() {
        List<AdeIdleAgents.ChatState> out = new ArrayList<>();
        for (Chat c : chats.values()) {
            AgentSession s = c.session;
            if (s != null) {
                TranscriptModel t = s.transcript();
                out.add(new AdeIdleAgents.ChatState(
                        c.id,
                        s.hasClient(),
                        !s.agent().inProcess(),
                        t.busy(),
                        t.pendingPermissions() > 0,
                        showing(c.id)));
            }
        }
        return out;
    }

    /**
     * Releases the agent of each chat idle past the delay, and over the cap of live external agents the least
     * recently used idle ones: the process ends, the transcript and the catalog record stay, and opening the chat or
     * sending it a prompt resumes it from the agent's log. A busy, waiting or shown chat is never released. FX thread.
     */
    void releaseIdle() {
        if (disposed) {
            return;
        }
        for (String id : idle.toRelease(idleStates())) {
            Chat chat = chats.get(id);
            AgentSession s = chat == null ? null : chat.session;
            if (s != null && s.hasClient()) {
                released.add(id);
                s.dispose(); // the record keeps its status: an idle chat is not a failed one
                s.transcript().add(new TranscriptEvent.Line(tr("ade.session.released")));
            }
        }
        armIdle();
    }

    /** Whether chat {@code id}'s agent was released while idle (tests). */
    boolean releasedIdle(String id) {
        return released.contains(id);
    }

    /** Puts {@code clock} (nanoseconds), {@code delay} and {@code cap} into the idle release (tests). */
    void idleForTest(java.util.function.LongSupplier clock, long delayNanos, int cap) {
        idle = new AdeIdleAgents(clock, delayNanos, cap);
        idleChanged();
    }

    // --- for tests -------------------------------------------------------------------------------------------------

    AdeSessionList list() {
        return list;
    }

    AdeComposer composer() {
        return composer;
    }

    @Nullable
    AdeTranscript view() {
        return view;
    }

    /** Whether a side of the middle column shows its transcript from {@code chat}, that very object (tests). */
    boolean showsFrom(@Nullable Chat chat) {
        return chat != null
                && (shownChat == chat && view != null
                        || middle.isOpen() && parked.shownChat == chat && parked.view != null);
    }

    @Nullable
    String shownId() {
        return shownId;
    }

    @Nullable
    Chat chat(String id) {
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
