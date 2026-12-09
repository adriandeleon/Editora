package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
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
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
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
    /** Open PR for the shown chat (docs/ade-side-panes.md, "Open PR"). */
    static final String OPEN_PR = "ade.openPr";
    /** Fix checks: drafts a prompt about the shown chat's failing checks in the composer, never sending it. */
    static final String FIX_CHECKS = "ade.pr.fixChecks";
    /** Reads the shown chat's branch and pull request again. */
    static final String REFRESH_PR = "ade.pr.refresh";

    /** Test seam: builds the window's {@link AdePrHost} instead of the app's (a fake forge). */
    static @Nullable Function<WindowManager, AdePrHost> prHostForTest;
    /** The composer's Send, a command as the IDE's agent panel's is (KBD-01). */
    static final String SEND = "agent.send";

    static final String ALLOW = "agent.permission.allow";
    static final String ALLOW_ALWAYS = "agent.permission.allowAlways";
    static final String REJECT = "agent.permission.reject";

    /** One chat this window shows: run here ({@code session}), or by an IDE window's panel ({@code ide}). */
    static final class Chat {
        final String id;
        final @Nullable AgentSession session;
        final @Nullable AgentCoordinator ide;
        final @Nullable AdeChatPlace place;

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
    private final @Nullable Path project;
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
    /** A chat made before the catalog listed it: selected once the list shows it. */
    private @Nullable String selectWhenListed;

    private final AdeSessionList list;
    private final BorderPane center = new BorderPane();
    private final AdeComposer composer;
    private @Nullable AdeTranscript view;
    /** The side panes: the one on screen follows the chat shown. */
    private final AdePanes panes;
    /** Sessions' worktrees: made as a chat starts, offered for removal as it is archived or deleted. */
    final AdeWorktreeFlow worktrees;

    private final AdePaneServices paneServices;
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
    private boolean disposed;

    /** Test seam: answers the New session dialog instead of showing it. */
    @Nullable
    Function<List<Path>, Optional<AdeNewSessionDialog.Request>> askNewSession;

    AdeSessions(WindowManager windows, SharedConfig shared, KeymapManager keymap, @Nullable Path project) {
        this.windows = windows;
        this.shared = shared;
        this.keymap = keymap;
        this.project = project;
        this.history = new AdeHistoryRecorder(shared, () -> Platform.runLater(windows::localHistoryChangedFromAde));
        this.list = new AdeSessionList(listActions(), keymap.displayChord(NEW_SESSION));
        this.composer = new AdeComposer(this::send, this::stop);
        this.paneServices = new AdePaneServices(windows, shared, this::liveFolders, () -> window);
        this.panes = new AdePanes(keymap, paneServices, diffHost());
        this.worktrees = new AdeWorktreeFlow(shared, () -> echo, () -> window, tree -> windows.broadcastTrustChanged());
        Function<WindowManager, AdePrHost> fake = prHostForTest;
        this.prHost = fake != null ? fake.apply(windows) : new AdePrServices(windows, shared::getSettings);
        this.prWatch = new AdePrWatch(prHost, this::windowFocused, prEvents());
        this.openPr = new AdeOpenPr(prHost, () -> echo, () -> window, keymap, this::update, prWatch::refresh);
        this.prBanner = new AdePrBanner(this::fixChecks, this::showPrPane);
        prBanner.listen(prWatch);
        panes.prParts(prWatch, prHost, snap -> openPr.open(snap.record(), snap.folder()));
        center.getStyleClass().add("ade-center");
        center.setAccessibleRole(AccessibleRole.PARENT);
        center.setAccessibleText(tr("ade.transcript.title"));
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
            owner.focusedProperty().addListener((o, was, now) -> prWatch.focusChanged());
        }
    }

    /** Whether the window has the focus: a pull-request poll that comes due without it waits (AdePrWatch). */
    private boolean windowFocused() {
        Window w = window;
        return w != null && w.isShowing() && w.isFocused();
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
        String pending = selectWhenListed;
        if (pending != null && list.select(pending)) {
            selectWhenListed = null;
        }
        String shown = shownId;
        if (shown != null) {
            record(shown).ifPresent(r -> {
                title.set(titleOf(r));
                prWatch.recordChanged(r);
            });
        }
    }

    // --- Content -------------------------------------------------------------------------------------------------

    @Override
    public Region sidebar() {
        return list;
    }

    @Override
    public Region center() {
        return center;
    }

    @Override
    public ReadOnlyStringProperty title() {
        return title.getReadOnlyProperty();
    }

    @Override
    public void register(CommandRegistry registry, AdeController.Echo echoArea) {
        this.echo = echoArea;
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
        registry.register(Command.of(SEND, composer::submit));
        registry.register(Command.of(ALLOW, () -> answer("allow_once")));
        registry.register(Command.of(ALLOW_ALWAYS, () -> answer("allow_always")));
        registry.register(Command.of(REJECT, () -> answer("reject_once")));
        registry.register(Command.of(OPEN_PR, () -> {
            AdePrWatch.Snapshot s = prWatch.now();
            openPr.open(s.record(), s.folder());
        }));
        registry.register(Command.of(FIX_CHECKS, this::fixChecks));
        registry.register(Command.of(REFRESH_PR, prWatch::refresh));
        this.registry = registry;
    }

    private @Nullable CommandRegistry registry;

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
        rows.add(null);
        rows.add(OPEN_PR);
        rows.add(FIX_CHECKS);
        rows.add(REFRESH_PR);
        rows.add(null);
        rows.add(PREVIOUS_CHAT);
        rows.add(NEXT_CHAT);
        rows.add(FOCUS_CHAT);
        rows.add(STOP);
        return rows;
    }

    @Override
    public boolean mayClose() {
        int working = working();
        if (working == 0) {
            return true;
        }
        return Confirm.ask(
                window,
                tr("ade.close.working.title"),
                tr(working == 1 ? "ade.close.working.message.one" : "ade.close.working.message.many", working),
                tr("ade.close.working.action"));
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
        panes.dispose();
        paneServices.dispose();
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
        };
    }

    // --- showing a chat --------------------------------------------------------------------------------------------

    /**
     * Shows {@code record} in the middle column: its transcript when the chat runs (here or in an IDE window), else
     * what it is with an Open button — selecting a chat never starts an agent.
     */
    void show(SessionRecord record) {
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
            chat = null;
        }
        return chat != null ? chat : ideChat(record);
    }

    /** Whether {@code ide}'s window still runs agent session {@code acpSessionId}, live. */
    private static boolean runsInIde(AgentCoordinator ide, @Nullable String acpSessionId) {
        AgentSession session = ide.session();
        return acpSessionId != null && acpSessionId.equals(session.sessionId()) && session.isLive();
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
        AdeTranscript old = view;
        if (old != null && shownId != null && shownId.equals(chat.id) && center.getCenter() != null) {
            return; // already shown
        }
        if (old != null) {
            old.detach();
        }
        followBusy(chat);
        AdeTranscript transcript = new AdeTranscript(chat.transcript(), loc -> {
            Path file = Path.of(loc.path());
            windows.openInIde(file, loc.line() == null ? 0 : loc.line());
        });
        transcript.setOnOpenLink(windows::openUrlFromAde);
        transcript.attach();
        VBox.setVgrow(transcript, Priority.ALWAYS);
        view = transcript;
        shownId = chat.id;
        composer.setBusy(chat.transcript().busy());
        composer.setAgent(chat.ide != null ? tr("ade.composer.agentInIde", chat.agentName()) : chat.agentName());
        center.setTop(prBanner);
        center.setCenter(transcript);
        center.setBottom(composer);
        AdePane.Context context = contextOf(chat, record);
        panes.followChat(context);
        prWatch.follow(record, context.folder());
        title.set(titleOf(record));
        if (record.unread()) {
            update(record.id(), r -> r.withUnread(false));
        }
    }

    /** What the side panes know of {@code chat}: its transcript, the folder it works in, its session, its record. */
    private static AdePane.Context contextOf(Chat chat, SessionRecord record) {
        AgentSession session = chat.session != null ? chat.session : chat.ide == null ? null : chat.ide.session();
        Path folder = chat.place != null ? chat.place.folder() : folderOf(record);
        return new AdePane.Context(chat.transcript(), folder, session, record);
    }

    private void showClosed(SessionRecord record) {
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
    }

    private void showEmpty() {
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
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("ade-empty");
        UiZoom.padding(box, 24);
        center.setTop(null);
        center.setCenter(box);
        center.setBottom(null);
        title.set("");
    }

    private void detachView() {
        unfollowBusy();
        AdeTranscript old = view;
        if (old != null) {
            old.detach();
            view = null;
        }
        panes.follow(null);
        prWatch.follow(null, null);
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
        TranscriptView follow = event -> {
            if (event instanceof TranscriptEvent.Busy busy && chat.id.equals(shownId)) {
                composer.setBusy(busy.busy());
                if (!busy.busy()) {
                    turnEnded(chat);
                }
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

    /** Opens {@code record}: shown when it runs; else its agent session resumes here (a new one if it never ran). */
    void open(SessionRecord record) {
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
        String acp = record.acpSessionId();
        AgentSession session = java.util.Objects.requireNonNull(made.session);
        if (acp == null) {
            composer.focusInput(); // it never ran: the next prompt starts it
            return;
        }
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            echo.say(tr("status.agent.disabled")); // as send says: no agent process while the agent is off
            return;
        }
        Path folder = made.place == null ? null : made.place.folder();
        if (folder != null && !shared.getTrustStore().isTrusted(folder) && !trust(folder)) {
            session.transcript().add(new TranscriptEvent.Line(tr("status.agent.untrusted", folder.toString())));
            return;
        }
        AgentSessionHistory.Entry entry = new AgentSessionHistory.Entry(
                acp,
                folder == null ? record.projectFolder() : folder.toString(),
                record.title(),
                record.updatedAt() / 1000,
                record.agentId());
        session.resume(entry, failure -> {
            if (failure != null) {
                String message =
                        String.valueOf(AgentCoordinator.rootCause(failure).getMessage());
                session.transcript().add(new TranscriptEvent.Line(tr("ade.session.resumeFailed", message)));
                update(record.id(), r -> r.withStatus(SessionRecord.Status.FAILED));
            }
        });
        composer.focusInput();
    }

    /** A chat run here as {@code id}, in {@code folder}, talking to {@code agent}. */
    private Chat chat(String id, @Nullable Path folder, AcpAgentRegistry.AgentDef agent) {
        AdeChatPlace place = new AdeChatPlace(this, folder);
        AgentSession session = place.bind(new AgentSession(place, AtomicFileWrite.systemFileOperations()));
        session.setAgent(agent);
        Chat chat = new Chat(id, session, place);
        chats.put(id, chat);
        return chat;
    }

    /** The folders the chats this window holds work in, normalized: a side pane's terminal is kept for them. */
    private Set<Path> liveFolders() {
        Set<Path> out = new HashSet<>();
        for (Chat c : chats.values()) {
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
            worktrees.create(
                    folder,
                    request.prompt(),
                    request.branchName(),
                    request.baseBranch(),
                    made -> startIn(request, made),
                    () -> startIn(request, null));
            return;
        }
        startIn(request, null);
    }

    /** {@link #start}, in {@code tree} when it was made for the chat (null: in the request's folder itself). */
    private void startIn(AdeNewSessionDialog.Request request, AdeWorktrees.@Nullable Made tree) {
        Path folder = tree != null ? tree.folder() : request.folder();
        String prompt = request.prompt();
        SessionRecord created = SessionRecord.create(
                request.agent().id(),
                request.folder() == null ? "" : request.folder().toString(),
                prompt.isBlank() ? tr("ade.session.untitled") : AgentCoordinator.sessionLabel(prompt),
                System.currentTimeMillis());
        SessionRecord record =
                tree == null ? created : created.withWorktree(tree.folder().toString(), tree.branch(), tree.base());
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
        if (project != null) {
            out.add(project);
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
        Chat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            composer.setText(text);
            return;
        }
        SessionRecord known = record(chat.id).orElse(null);
        AgentCoordinator ide = chat.ide;
        if (ide != null) {
            if (known == null || !runsInIde(ide, known.acpSessionId())) {
                // The window no longer runs this chat: the prompt is kept, and the chat shown as it now is (H1).
                composer.setText(text);
                chats.remove(chat.id);
                if (known != null) {
                    show(known);
                }
                return;
            }
            ide.sendPrompt(text); // the IDE window's agent runs it; both windows show the turn
            return;
        }
        if (known != null && needsResume(chat, known)) {
            // Its agent session is resumed rather than replaced by a new one; the prompt waits in the composer (H2).
            composer.setText(text);
            open(known);
            return;
        }
        AgentSession session = java.util.Objects.requireNonNull(chat.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            echo.say(tr("status.agent.disabled"));
            composer.setText(text);
            return;
        }
        Path folder = chat.place == null ? null : chat.place.folder();
        if (!session.isLive() && folder != null && !trust(folder)) {
            echo.say(tr("status.agent.untrusted", folder.toString()));
            composer.setText(text);
            return;
        }
        TranscriptModel transcript = session.transcript();
        transcript.add(new TranscriptEvent.UserPrompt(text, null, false));
        String label = AgentCoordinator.sessionLabel(text);
        if (transcript.title().isEmpty()) {
            transcript.add(new TranscriptEvent.Title(label));
        }
        update(chat.id, r -> {
            SessionRecord next = r.withStatus(SessionRecord.Status.WORKING).withUpdatedAt(System.currentTimeMillis());
            return r.title().equals(tr("ade.session.untitled")) ? next.withTitle(label) : next;
        });
        session.beginTurn(); // what the agent writes from here on is this turn's, in this chat's own change sets
        session.busy(true);
        session.send(label, text, List.of())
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
                    boolean seen = chat.id.equals(shownId);
                    update(
                            chat.id,
                            r -> r.withStatus(ended).withUnread(!seen).withUpdatedAt(System.currentTimeMillis()));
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

    private void answer(String kind) {
        AdeTranscript shown = view;
        if (shown == null || !shown.answerPermission(kind)) {
            echo.say(tr("ade.permission.none"));
        }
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
        if (archived) {
            letGo(record);
        }
        shared.sessionCatalog(c -> c.archive(record.id(), archived));
        if (archived) {
            Runnable undo = () -> shared.sessionCatalog(c -> c.archive(record.id(), false));
            echo.sayWithAction(tr("ade.session.archived", titleOf(record)), tr("ade.undo"), undo);
            worktrees.offerRemoval(
                    record,
                    changed -> update(
                            record.id(),
                            r -> r.withWorktree(changed.worktreeFolder(), changed.branch(), changed.baseBranch())),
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
        if (record.id().equals(shownId)) {
            showEmpty();
        }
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
        autoArchived.add(record.id());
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
            if (id == null || !id.equals(shownId)) {
                return; // another chat is shown now: its composer is not this one's
            }
            composer.draft(AdePr.fixChecksPrompt(forge, pr.number(), failing, log));
            composer.focusInput();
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
        if (open == null) {
            return;
        }
        if (!Confirm.ask(
                window,
                tr("ade.session.delete.title"),
                tr("ade.session.delete.message", titleOf(record)),
                tr("ade.session.delete.action"))) {
            return;
        }
        Chat chat = chats.remove(record.id());
        if (chat != null && chat.session != null) {
            chat.session.dispose(); // a live chat's agent ends with it
        }
        if (record.id().equals(shownId)) {
            showEmpty();
        }
        panes.chatsChanged();
        shared.sessionCatalog(c -> c.delete(record.id()));
        // The chat is gone: only its worktree is left to decide.
        worktrees.offerRemoval(record, changed -> {}, kept -> echo.say(kept));
    }

    // --- AdeChatPlace.Owner --------------------------------------------------------------------------------------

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
                    Path folder, String base, java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade:diff");
                lease.services()
                        .git()
                        .workingChanges(folder, new com.editora.git.GitService.ChangesBase(base, true), result -> {
                            lease.close();
                            done.accept(result);
                        });
            }

            @Override
            public AdeController.Echo echo() {
                return echo;
            }
        };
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
        if (ask && chat != null && !chat.id.equals(shownId)) {
            record(chat.id).ifPresent(r -> echo.warn(tr("ade.session.needsYou", titleOf(r))));
        }
    }

    @Override
    public void busyChanged(AgentSession session) {
        Chat chat = chatOf(session);
        if (chat != null && chat.id.equals(shownId)) {
            composer.setBusy(session.transcript().busy());
        }
    }

    @Override
    public void started(AgentSession session) {
        Chat chat = chatOf(session);
        if (chat != null && chat.id.equals(shownId)) {
            composer.setAgent(session.agent().displayName());
        }
    }

    @Override
    public void activity(AgentSession session, @Nullable String text, boolean needsYou) {
        Chat chat = chatOf(session);
        if (chat == null) {
            return;
        }
        if (needsYou) {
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
            if (own != null && acpSessionId.equals(own.sessionId()) && own.isLive()) {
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

    /** Runs {@code then} after every catalog change queued so far is written. */
    void afterWrites(Runnable then) {
        shared.sessionCatalog(c -> then.run());
    }
}
