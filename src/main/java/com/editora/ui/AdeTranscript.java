package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.editor.markdown.MathImages;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.session.SessionExtras;
import com.editora.session.SubagentRun;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.fxmisc.flowless.Cell;
import org.fxmisc.flowless.VirtualFlow;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's transcript: a {@link TranscriptView} of one chat's {@link TranscriptModel}, beside the IDE's AI
 * Agent panel ({@link AgentPanelView}) showing the same chat. It shows the user's prompts, the agent's replies as
 * Markdown (rendered by the {@link MarkdownRenderer} the panel uses, parsed off the FX thread), thoughts closed to a
 * line, tool calls as one-line cards with their status, permission cards, a line per turn that changed files,
 * failures with Retry, and whether a turn works. Over it, the turn's {@link AdeTurnCards task list} is pinned: the live
 * plan, or a plan waiting for approval with its actions. The turn that ended last ends the transcript with its wrap-up
 * card: the recap, at most one question and two buttons.
 *
 * <p>It stays fast on a long chat: each event becomes an {@link AdeTranscriptEntry} (data), and a virtual flow builds
 * nodes only for the entries on screen, keeping the last {@link #NODE_CACHE} built so scrolling back does not render
 * them again. A view {@linkplain #attach() attached} part-way through a chat is given what the model kept in one batch.
 *
 * <p>A permission request is the chat's: answered here, it is settled in the model ({@link
 * TranscriptModel#settlePermission}), and the first answer from any view wins. FX thread.
 */
public final class AdeTranscript extends VBox implements TranscriptView {

    /** Name the reply parses are heard by, on their own thread (PERF-01, Pauta 6.2.0). */
    static final String PARSE_SITE = "AdeTranscript.parse";

    /** Entries off screen whose nodes are kept built, most recently shown first. */
    static final int NODE_CACHE = 120;

    /**
     * The transcript's reading column, in logical pixels at 100 % zoom (P2): every entry, the ticker under them, centred
     * in a wider window. Prose reads at this width, and a code block takes all of it.
     */
    static final double COLUMN_WIDTH = 720;

    /**
     * The reading column in force, in logical pixels at 100 % zoom: {@link #COLUMN_WIDTH} unless Settings' "Reading
     * width" says otherwise ({@link #setReadingWidth}, P12); {@link Double#MAX_VALUE} for its Full width. Every entry's
     * node and the ticker are at most its width at the UI zoom now, so the column grows with the zoom.
     */
    private double column = COLUMN_WIDTH;

    private final TranscriptModel model;
    private final Consumer<AcpJson.Location> onOpenLocation;
    private @Nullable Consumer<String> onOpenLink;
    private LongSupplier nanoClock = System::nanoTime;
    private LongSupplier permissionClock = System::nanoTime;

    private final ObservableList<AdeTranscriptEntry> entries = FXCollections.observableArrayList();

    /**
     * What the flow shows of {@link #entries} (docs/ade-transcript.md, "How much shows"): all of them in the Normal and
     * Every step views; in the Summary view each run of tool steps is its "N steps" line, its steps shown only while it
     * is open. A switch filters again in one change and builds nodes only for the entries then on screen.
     */
    private final FilteredList<AdeTranscriptEntry> flowItems;

    /** How much the transcript shows: one of {@link SessionExtras#VIEWS}. */
    private String view = SessionExtras.NORMAL;

    /** Its chapters' dividers, oldest first (docs/ade-transcript.md, "Chapters"). */
    private final List<AdeTranscriptEntry.Chapter> chapters = new ArrayList<>();

    /** Told when {@link #chapters} changed: the session header's Chapters list follows. */
    private Runnable onChapters = () -> {};

    /** The proposal cards, by proposal id: Start and Dismiss fold them in place. */
    private final Map<String, AdeTranscriptEntry.ProposalCard> proposals = new HashMap<>();

    /**
     * The view's own lines in {@link #entries}: the Summary view's "N steps" lines and each turn's work line and footer,
     * which the bound on entries does not count (they are no model entries).
     */
    private int viewLines;

    /** What a proposal card's buttons do (null: none, as in a transcript with no window). */
    private AdeProposalCard.@Nullable Actions proposalActions;

    private final VirtualFlow<AdeTranscriptEntry, EntryCell> flow;
    private final VirtualizedScrollPane<VirtualFlow<AdeTranscriptEntry, EntryCell>> scroll;
    private final AdeTurnCards cards;
    /** The last turn's failure while it offers Retry: what the Retry command runs; the next turn drops it. */
    private AdeTranscriptEntry.@Nullable Failure retryable;
    /** Told when what the card commands can act on changed: the window's menu bar reads it again. */
    private Runnable onAvailability = () -> {};
    /** What the card commands could act on when last told: nothing is told while it stays the same. */
    private @Nullable Availability told;

    /** What the window's card commands can act on now (see {@link #availabilityChanged}). */
    private record Availability(boolean plan, boolean turnActions, int recapButtons, boolean retry) {}

    private AdeTurnCards.PlanHost planHost = AdeTurnCards.PlanHost.NONE;
    private @Nullable IntConsumer onRewind;
    /** What Edit on a prompt's hover row does with its text; null: the prompts offer no Edit. */
    private @Nullable Consumer<String> onEditPrompt;

    private @Nullable Consumer<String> onPinPrompt;

    /**
     * The ticker under the transcript while a turn works (P2): what the agent does now, how long the turn has run and its
     * steps ("Editing README.md · 0:07 · 3 steps"), or "Waiting on you" while a card waits (C9). It is outside the flow,
     * so its words change once a second without laying the transcript out again. A click, Enter or Space opens or folds
     * the turn's work.
     */
    private final com.editora.editor.PressableBox busyRow;
    /** The ticker's turning spinner; under reduced motion {@link #busyStill} shows in its place (P11, ACC-04). */
    private final ProgressIndicator busySpinner;
    /** The working ring that does not turn: the ticker's glyph under reduced motion, as a sidebar row draws it. */
    private final Label busyStill = new Label();
    /**
     * Entries added live while the transcript follows its end: each fades in as its node is first built (P11), never
     * one the user reads further up for. Emptied once they scroll up.
     */
    private final Set<AdeTranscriptEntry> appearing =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** The ticker's words. */
    private final Label working;
    /** The ticker's chevron: ▸ while the turn's work is folded, ▾ while it is open; empty before its first step. */
    private final Label tickerChevron = new Label();
    /** Ticks the working row's time once a second while a turn works and the transcript is attached. */
    private final javafx.animation.Timeline tick;
    /** When the turn that works began, epoch milliseconds; 0: not known. */
    private long turnStartedAt;

    private LongSupplier wallClock = System::currentTimeMillis;
    private final VBox emptyState;

    /**
     * The "↓ Latest" pill over the transcript's bottom right (ADE UI/UX review 2026-12-11, C2): shown while the user
     * reads further up and more arrived; amber, "↓ Waiting on you", while a permission or a plan waits. A click or
     * Enter scrolls to the end, which the transcript follows again.
     */
    private javafx.scene.control.@Nullable Button latest;

    /** The transcript's body: the flow, the empty state, the find bar, and the pill once it was needed. */
    private final StackPane body;
    /** Entries or text arrived below while the transcript did not follow its end. */
    private boolean unseen;

    private static final javafx.css.PseudoClass NEEDS_YOU = javafx.css.PseudoClass.getPseudoClass("needs-you");

    /** The first line while the oldest entries are no longer shown (C11). */
    private final AdeTranscriptEntry.Earlier earlier = new AdeTranscriptEntry.Earlier();

    /** The find bar over the transcript (Ctrl+F in the CUA keymap, or the keymap's find chord). */
    private final ConsoleFindBar findBar;

    /** What the find bar searches: the entries' text. */
    private final FindTarget findTarget = new FindTarget();

    /** The entry holding the match found last, marked while the bar is open; or null. */
    private @Nullable AdeTranscriptEntry findHit;

    /** Told when the transcript's text changed while the find bar watches it; or null. */
    private @Nullable Runnable findTextChanged;

    /** While a view attaches, the entries replayed to it, added to the flow at once when the replay ends. */
    private final List<AdeTranscriptEntry> replay = new ArrayList<>();

    private boolean replaying;
    private boolean attached;

    private final Map<String, AdeTranscriptEntry.Tool> tools = new HashMap<>();
    private final Map<Long, AdeTranscriptEntry.Permission> permissions = new LinkedHashMap<>();
    /**
     * The decisions asked in this transcript, oldest first: permission requests (questions and plan requests too) and
     * plans that waited. The decision dock shows those still waiting ({@link #waitingDecisions}).
     */
    private final List<AdeTranscriptEntry> decisions = new ArrayList<>();
    /** The decision dock over the composer (P3): what blocks the agent, until answered. */
    private final AdeDecisionDock dock;

    private final Map<Long, AdeTranscriptEntry.Summary> summaries = new HashMap<>();
    private final Map<Long, AdeTranscriptEntry.PlanWait> planWaits = new HashMap<>();
    /** The plans the agent wrote in Markdown, by their id: a rewrite updates its card in place. */
    private final Map<String, AdeTranscriptEntry.PlanText> planTexts = new HashMap<>();
    /** The needs-you note of each side session that waits on you, by its id: its next note answers it (C29). */
    private final Map<String, AdeTranscriptEntry.SideNote> waitingNotes = new HashMap<>();
    /** The cards of the side sessions this chat started, kept current by {@link #sideSessionsChanged}. */
    private final List<AdeTranscriptEntry.SideLink> sideLinks = new ArrayList<>();
    /** The subagent cards, by run (child session) id (docs/ade-side-sessions.md, A2). */
    private final Map<String, AdeTranscriptEntry.Run> runs = new HashMap<>();
    /** The subagent cards, by the id of the tool call that started each: that call's updates are the card's. */
    private final Map<String, AdeTranscriptEntry.Run> runsByCall = new HashMap<>();
    /** What Stop on a running subagent card does with its run's id; null: no card offers Stop. */
    private java.util.function.@Nullable Predicate<String> onStopSubagent;
    /**
     * The entry the keyboard is on (T11): Alt+↑ and Alt+↓ move it over the cards that have a menu, and the Menu key
     * opens its menu. Null: the Menu key opens the newest prompt's on screen, as before.
     */
    private @Nullable AdeTranscriptEntry cursor;

    private static final javafx.css.PseudoClass CURSOR = javafx.css.PseudoClass.getPseudoClass("cursor");
    /** Entries with a node built, least recently shown first. */
    private final LinkedHashMap<AdeTranscriptEntry, Boolean> built = new LinkedHashMap<>(64, 0.75f, true);

    private AdeTranscriptEntry.@Nullable Reply openReply;
    private AdeTranscriptEntry.@Nullable Thought openThought;
    private long chars;
    private boolean busy;
    private String title = "";
    /** Whether the transcript keeps its end in view as it grows: false once the user scrolls up to read. */
    private boolean following = true;

    // --- the turn (P2, docs/ade-transcript.md, "Turns") ---------------------------------------------------------

    /** A turn began (a prompt, or the agent at work) and has no footer yet. */
    private boolean turnOpen;
    /** The prompt that began the turn, under which its work line goes; null for a turn the agent began. */
    private AdeTranscriptEntry.@Nullable Prompt turnPrompt;
    /** The turn's number, as its prompt names it (0: not known). */
    private int turnNumber;
    /** The turn's work line, from its first step; null before. The last turn's stays while no other began. */
    private AdeTranscriptEntry.@Nullable Work work;
    /** The turn's replies, for its footer's Copy. */
    private final List<AdeTranscriptEntry.Reply> turnReplies = new ArrayList<>();
    /** A turn's files said before its footer was made (a replay: the turn ends at the next prompt). */
    private AdeTranscriptEntry.@Nullable Summary pendingSummary;
    /** The latest turn's footer, which holds the recap; null before the first turn ended. */
    private AdeTranscriptEntry.@Nullable Footer footer;
    /**
     * The latest turn ended and no other began: what comes now (its files, a failure said after its end, a rewind's
     * line) goes above its footer, which ends the transcript.
     */
    private boolean footerHolds;
    /** What the agent did last in the turn: a call, a thought, a subagent or a reply, for the ticker. */
    private @Nullable AdeTranscriptEntry lastActivity;
    /** Settings' "Always expand the agent's work": a turn's work shows open while it runs and once it ended. */
    private boolean alwaysExpand;
    /** What a footer's file chip does besides Review (the window selects the file in the Diff pane); or null. */
    private @Nullable Consumer<java.nio.file.Path> onSelectChange;

    /**
     * Numbers the replies' diagram surfaces across every transcript, as the AI Agent panel's counter does: a count per
     * transcript gave two chats the same keys, so each evicted the other's drawn Mermaid diagrams (ADE review
     * 2026-12-10, T6).
     */
    private static final java.util.concurrent.atomic.AtomicLong SURFACES = new java.util.concurrent.atomic.AtomicLong();

    private int nodesBuilt;
    private int renders;
    private int finalParses;
    /** Streaming renders that rebuilt only the reply's unsettled tail. */
    private int tailRenders;
    /** Characters parsed by the streaming renders and the finished reply's render (tests: no O(n²) re-parse). */
    private long charsParsed;

    /**
     * Paces the streaming reply's renders. A render due at once is posted, never run inside the chunk that asked for
     * it: a chunk costs the same however long the reply, the chunks queued with it are in the render, and a render of
     * a long reply (a paragraph never settles, so each render builds it whole) is not charged to the agent's event.
     * The interval counts from the end of the render before, so renders never run back to back.
     */
    private final FxThrottle renderThrottle =
            new FxThrottle(AgentPanel.RENDER_INTERVAL_MILLIS, true, this::renderStreaming);
    /** The streaming renders' parses: the latest wins. */
    private final LatestOnly streamParse = new LatestOnly(
            task -> OffFx.then(
                    PARSE_SITE,
                    () -> {
                        task.run();
                        return Boolean.TRUE;
                    },
                    done -> {}),
            OffFx::onFx);

    /**
     * A transcript of {@code model}, shown once {@link #attach() attached}. {@code onOpenLocation} opens a file a tool
     * call or a change names.
     */
    public AdeTranscript(TranscriptModel model, Consumer<AcpJson.Location> onOpenLocation) {
        this.model = model;
        this.onOpenLocation = onOpenLocation;
        // agent-panel: the cells it shares with the AI Agent panel (tool cards, permission cards, the turn summary)
        // keep the panel's look, from the same rules.
        getStyleClass().addAll("agent-panel", "ade-transcript");

        flowItems = new FilteredList<>(entries, this::visible);
        flow = VirtualFlow.createVertical(flowItems, EntryCell::new);
        flow.getStyleClass().add("ade-transcript-flow");
        scroll = new VirtualizedScrollPane<>(flow);
        scroll.getStyleClass().add("ade-transcript-scroll");
        scroll.setFocusTraversable(true);
        scroll.setAccessibleText(tr("ade.transcript.name"));
        scroll.addEventFilter(ScrollEvent.SCROLL, e -> afterUserScroll());
        scroll.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> afterUserScroll());
        scroll.addEventHandler(KeyEvent.KEY_PRESSED, this::onKey);
        // MENU-09: the cards take no focus, so the Menu key and Shift+F10 on the transcript open the menu of the
        // newest prompt on screen, under its card. A right-click on a card is the card's own (consumed there).
        scroll.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> {
            if (e.isKeyboardTrigger() && (showCursorMenu() || showPromptMenuFromKeyboard())) {
                e.consume();
            }
        });

        Label emptyTitle = new Label(tr("agent.empty.title"));
        emptyTitle.getStyleClass().add("ade-empty-title");
        // The ADE's own words (C10): its changes show in the Diff pane, and @ and / work in the composer.
        Label emptyLead = new Label(tr("ade.transcript.empty.lead"));
        emptyLead.getStyleClass().add("ade-empty-lead");
        emptyLead.setWrapText(true);
        Label emptyHint = new Label(tr("ade.transcript.empty.hint"));
        emptyHint.getStyleClass().addAll("ade-empty-lead", "ade-empty-hint");
        emptyHint.setWrapText(true);
        emptyState = UiZoom.spacing(new VBox(emptyTitle, emptyLead, emptyHint), 6);
        emptyState.getStyleClass().add("ade-empty");
        emptyState.setAlignment(Pos.CENTER);
        emptyState.setMouseTransparent(true);
        UiZoom.maxWidth(emptyState, 420);
        emptyState.visibleProperty().bind(Bindings.isEmpty(entries));
        // Find in the transcript: the IDE's find bar over its text, over the transcript's top right (U16).
        findBar = ConsoleFindBar.overTarget(() -> findTarget);
        StackPane.setAlignment(findBar, Pos.TOP_RIGHT);
        scroll.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (ConsoleFindBar.isFindChord(e)) {
                openFind();
                e.consume();
            }
        });
        body = new StackPane(scroll, emptyState, findBar); // the pill joins it the first time it shows
        VBox.setVgrow(body, Priority.ALWAYS);

        ProgressIndicator spinner = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
        spinner.getStyleClass().add("ade-busy-spinner");
        UiZoom.prefSize(spinner, 14, 14);
        spinner.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        busySpinner = spinner;
        busyStill.getStyleClass().addAll("ade-dot", "ade-dot-working", "ade-busy-still");
        busyStill.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        working = new Label(tr("agent.running"));
        working.getStyleClass().add("ade-busy-text");
        working.setMinWidth(0);
        tick = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.seconds(1), e -> showBusyText()));
        tick.setCycleCount(javafx.animation.Animation.INDEFINITE);
        tickerChevron.getStyleClass().addAll("agent-tool-chevron", "ade-ticker-chevron");
        tickerChevron.setMinWidth(Region.USE_PREF_SIZE);
        busyRow = new com.editora.editor.PressableBox(this::toggleRunningWork);
        busyRow.getChildren().addAll(tickerChevron, spinner, busyStill, working);
        UiZoom.spacing(busyRow, 6);
        busyRow.getStyleClass().addAll("ade-busy", "ade-ticker");
        busyRow.setAlignment(Pos.CENTER_LEFT);
        UiZoom.follow(busyRow, "maxWidth", () -> busyRow.setMaxWidth(columnPx()));
        showBusy(false);

        // A file link shows the file's change in the Diff pane when it has one; Shift+click or Shift+Enter opens it in
        // the IDE, as before (ADE UI/UX review 2026-12-11, C4).
        addEventFilter(MouseEvent.MOUSE_CLICKED, e -> ideClick = e.isShiftDown());
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            ideClick = false;
            if (e.getCode() == KeyCode.ENTER
                    && e.isShiftDown()
                    && !e.isShortcutDown()
                    && !e.isAltDown()
                    && e.getTarget() instanceof com.editora.editor.PressableLabel link
                    && link.getStyleClass().contains("agent-tool-location")) {
                ideClick = true;
                link.fire();
                e.consume();
            }
        });
        cards = new AdeTurnCards(model, () -> planHost, () -> permissionClock.getAsLong());
        cards.setOnLink(link -> {
            Consumer<String> open = onOpenLink;
            if (open != null) {
                open.accept(link);
            }
        });
        dock = new AdeDecisionDock(this, cards);
        cards.setOnChange(() -> {
            availabilityChanged();
            if (!replaying) {
                dock.refresh(); // a plan began or stopped waiting (a failed turn drops it), or its task count moved
            }
        });
        getChildren().addAll(cards.taskCard(), body, busyRow);
        setAlignment(Pos.TOP_CENTER); // the ticker in the column, under the entries
    }

    /** What a Paused card's click does: the Debug pane on the stop (§2e); nothing in a transcript with no window. */
    private Runnable openDebug = () -> {};

    /** Gives the Paused cards their click (docs/ade-debugger.md §2e); before they are built. */
    void setOnOpenDebug(Runnable open) {
        this.openDebug = open;
    }

    /** Shows the Debug pane on the stop a Paused card tells of. */
    void openDebug() {
        openDebug.run();
    }

    /** What a side session's note card's buttons do (null: no buttons, as in a transcript with no window). */
    private AdeSideNoteCard.@Nullable Actions sideNotes;

    /** Gives the note cards of side sessions their buttons (docs/ade-side-sessions.md); before they are built. */
    void setSideNoteActions(AdeSideNoteCard.@Nullable Actions actions) {
        this.sideNotes = actions;
    }

    /**
     * The catalog changed: each card of a side session this chat started shows that session's state now. A card not
     * built (scrolled far off) reads it when it is built. FX thread.
     */
    void sideSessionsChanged() {
        for (AdeTranscriptEntry.SideLink link : sideLinks) {
            link.refresh(this);
        }
    }

    /** The cards of the side sessions this chat started, in order (tests). */
    List<AdeTranscriptEntry.SideLink> sideLinks() {
        return List.copyOf(sideLinks);
    }

    AdeSideNoteCard.@Nullable Actions sideNoteActions() {
        return sideNotes;
    }

    /** Sets what the task list's plan actions do to the chat's agent (docs/ade-transcript.md, "Plan actions"). */
    void setPlanHost(AdeTurnCards.PlanHost host) {
        this.planHost = host;
    }

    /**
     * Sets what Rewind to here on a prompt does (docs/ade-transcript.md, "Rewind to here"): it is given the prompt's
     * turn. Until one is set, the prompts offer no Rewind.
     */
    void setOnRewind(@Nullable IntConsumer onRewind) {
        this.onRewind = onRewind;
    }

    /**
     * Sets what Pin to Decisions on a prompt's hover row and menu does (H9, D6 of docs/ade-harness-wants.md): it is
     * given the prompt's text. Until one is set, the prompts offer no Pin.
     */
    void setOnPinPrompt(@Nullable Consumer<String> onPinPrompt) {
        this.onPinPrompt = onPinPrompt;
    }

    /** What Pin to Decisions on a prompt does, or null for none. */
    @Nullable
    Consumer<String> onPinPrompt() {
        return onPinPrompt;
    }

    /**
     * Sets what Edit on a prompt's hover row does: it is given the prompt's text, to put in the composer
     * (docs/agent-message-hover.md). Until one is set, the prompts offer no Edit.
     */
    void setOnEditPrompt(@Nullable Consumer<String> onEditPrompt) {
        this.onEditPrompt = onEditPrompt;
    }

    /** What Edit and rerun and Fork from here do on a prompt (H10, docs/ade-transcript.md). FX thread. */
    interface Steering {
        /** Rewinds to before prompt turn {@code turn}, then sends {@code text} in its place. */
        void rerun(int turn, String text);

        /** The line under the inline editor: what happens to the agent's conversation when it is sent. */
        String rerunHint();

        /** Whether Fork from here is offered on prompt turn {@code turn}. */
        boolean canFork(int turn);

        /** Starts a new session from the end of prompt turn {@code turn}. */
        void fork(int turn);
    }

    /** What Edit and rerun and Fork from here do; null: the prompts offer neither. */
    private @Nullable Steering steering;

    /** Sets what Edit and rerun and Fork from here do on a prompt (H10). Until one is set, the prompts offer neither. */
    void setSteering(@Nullable Steering steering) {
        this.steering = steering;
    }

    /** What Edit and rerun and Fork from here do, or null for neither. */
    @Nullable
    Steering steering() {
        return steering;
    }

    /** What Edit on a prompt does, or null for none. */
    @Nullable
    Consumer<String> onEditPrompt() {
        return onEditPrompt;
    }

    /** What Rewind to here on a prompt does, or null for none. */
    @Nullable
    IntConsumer onRewind() {
        return onRewind;
    }

    /** Which prompt turns the rewind book knows: only those offer ↶ (C7). */
    private java.util.function.IntPredicate rewindable = turn -> true;

    /**
     * Sets which prompt turns can be rewound (C7): those the chat's rewind book knows and has not rewound. A prompt
     * replayed from the log, or one that ran before the session was opened here, offers no ↶.
     */
    void setRewindable(java.util.function.IntPredicate rewindable) {
        this.rewindable = rewindable;
        refreshRewinds();
    }

    /** Whether prompt turn {@code turn} can be rewound: Rewind is set and the book knows the turn. */
    boolean rewindable(int turn) {
        return onRewind != null && turn > 0 && rewindable.test(turn);
    }

    /** The built prompts' ↶ buttons follow the turn (greyed while one runs) and the book. */
    private void refreshRewinds() {
        for (AdeTranscriptEntry e : built.keySet()) {
            if (e instanceof AdeTranscriptEntry.Prompt p) {
                p.showRewind(this);
            }
        }
    }

    /** Marks the prompts of turns {@code from} to {@code to} rewound, newest first, in place. */
    private void markRewound(int from, int to) {
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        for (int i = shown.size() - 1; i >= 0; i--) {
            if (shown.get(i) instanceof AdeTranscriptEntry.Prompt p) {
                if (p.turn < from) {
                    return;
                }
                if (p.turn <= to) {
                    p.markRewound();
                }
            }
        }
    }

    /** The prompt entries' turns marked rewound (tests). */
    List<Integer> rewoundTurns() {
        List<Integer> out = new ArrayList<>();
        for (AdeTranscriptEntry e : entries) {
            if (e instanceof AdeTranscriptEntry.Prompt p && p.rewound) {
                out.add(p.turn);
            }
        }
        return out;
    }

    /**
     * Opens, for the keyboard, the menu of the newest prompt on screen (the newest prompt, scrolled into view, when
     * none shows) under its card, a little in from its left edge. False when the transcript holds no prompt.
     */
    boolean showPromptMenuFromKeyboard() {
        int at = -1;
        if (!flow.visibleCells().isEmpty()) {
            for (int i = flow.getLastVisibleIndex(); i >= flow.getFirstVisibleIndex() && i >= 0; i--) {
                if (flowItems.get(i) instanceof AdeTranscriptEntry.Prompt) {
                    at = i;
                    break;
                }
            }
        }
        if (at < 0) {
            for (int i = flowItems.size() - 1; i >= 0; i--) {
                if (flowItems.get(i) instanceof AdeTranscriptEntry.Prompt) {
                    at = i;
                    break;
                }
            }
            if (at < 0) {
                return false;
            }
            flow.show(at);
            flow.layout();
        }
        AdeTranscriptEntry.Prompt prompt = (AdeTranscriptEntry.Prompt) flowItems.get(at);
        Node card = nodeOf(prompt);
        ContextMenu menu = prompt.menu(this);
        @Nullable Bounds b = card.getScene() == null ? null : card.localToScreen(card.getBoundsInLocal());
        if (b == null) {
            b = scroll.localToScreen(scroll.getBoundsInLocal());
        }
        if (b == null) {
            return false;
        }
        menu.show(
                card.getScene() == null ? scroll : card,
                b.getMinX() + RowContextMenu.anchorX(b.getWidth()),
                b.getMaxY());
        return true;
    }

    /** The context menu of prompt turn {@code turn}'s card, or null when none is shown (tests). */
    javafx.scene.control.@Nullable ContextMenu promptMenu(int turn) {
        for (AdeTranscriptEntry e : entries) {
            if (e instanceof AdeTranscriptEntry.Prompt p && p.turn == turn) {
                return p.menu(this);
            }
        }
        return null;
    }

    /**
     * Sets what Stop on a running subagent card does: it is given the run's id, and answers whether the run was asked
     * to stop ({@code AgentSession.cancelSubagent}).
     */
    void setOnStopSubagent(java.util.function.@Nullable Predicate<String> onStop) {
        this.onStopSubagent = onStop;
    }

    /** Whether a running subagent's card offers Stop (a past chat's do not). */
    boolean stopsSubagents() {
        return onStopSubagent != null;
    }

    /** Sets what a link in a reply, or in a plan, does when clicked. */
    public void setOnOpenLink(Consumer<String> onOpenLink) {
        this.onOpenLink = onOpenLink;
    }

    /** What a link in a reply, a plan or a subagent's report does, or null for nothing. */
    @Nullable
    Consumer<String> linkHandler() {
        return onOpenLink;
    }

    /** The chord the active keymap binds to {@code commandId}, or null when it is unbound. */
    @Nullable
    String chord(String commandId) {
        KeymapManager keymap = TextInputKeymap.sharedKeymap();
        String chord = keymap == null ? null : keymap.displayChord(commandId);
        return chord == null || chord.isBlank() ? null : chord;
    }

    /**
     * A permission was rejected with {@code reason} (U9): it goes to the agent as the next prompt, once the turn that
     * asked has ended.
     */
    void rejectedWithReason(String reason) {
        planHost.sendAfterTurn(tr("ade.permission.reasonPrompt", reason));
    }

    // --- the keyboard's way to the cards' menus (T11) ---------------------------------------------------------

    /**
     * Moves the keyboard's place to the next card with a menu ({@code down}) or the one before, from the place it is
     * on, else from the newest card on screen; scrolls it into view and marks it. False when there is none that way.
     */
    boolean moveCursor(boolean down) {
        AdeTranscriptEntry at = cursor;
        int from = at == null ? -1 : flowItems.indexOf(at);
        if (from < 0) {
            // From the screen: ↓ starts at its top card, ↑ at its bottom one.
            boolean none = flow.visibleCells().isEmpty();
            from = down
                    ? (none ? -1 : flow.getFirstVisibleIndex() - 1)
                    : (none ? flowItems.size() : flow.getLastVisibleIndex() + 1);
        }
        for (int i = from + (down ? 1 : -1); i >= 0 && i < flowItems.size(); i += down ? 1 : -1) {
            AdeTranscriptEntry e = flowItems.get(i);
            if (e instanceof AdeTranscriptEntry.Prompt || e.copyText() != null) {
                markCursor(e);
                flow.show(i);
                following = false;
                if (e instanceof AdeTranscriptEntry.Permission asked && asked.request.isQuestion() && !asked.settled) {
                    // A waiting question: the dock shows it, its first option focused (↑ ↓ Space Enter answer it).
                    dock.show(asked);
                    dock.focusFirst();
                }
                return true;
            }
        }
        return false;
    }

    private void markCursor(@Nullable AdeTranscriptEntry next) {
        AdeTranscriptEntry was = cursor;
        Node wasNode = was == null ? null : was.node;
        if (wasNode != null) {
            wasNode.pseudoClassStateChanged(CURSOR, false);
        }
        cursor = next;
        if (next != null) {
            Node node = nodeOf(next);
            node.pseudoClassStateChanged(CURSOR, true);
            String copy = next.copyText();
            scroll.setAccessibleHelp(copy == null ? null : AgentCoordinator.sessionLabel(copy));
        } else {
            scroll.setAccessibleHelp(null);
        }
    }

    /** Opens the menu of the card the keyboard is on, under it. False when it is on none. */
    boolean showCursorMenu() {
        AdeTranscriptEntry at = cursor;
        int index = at == null ? -1 : flowItems.indexOf(at);
        if (at == null || index < 0) {
            return false;
        }
        flow.show(index);
        flow.layout();
        Node card = nodeOf(at);
        ContextMenu menu = at.menu(this);
        @Nullable Bounds b = card.getScene() == null ? null : card.localToScreen(card.getBoundsInLocal());
        if (b == null) {
            b = scroll.localToScreen(scroll.getBoundsInLocal());
        }
        if (b == null) {
            return false;
        }
        menu.show(
                card.getScene() == null ? scroll : card,
                b.getMinX() + RowContextMenu.anchorX(b.getWidth()),
                b.getMaxY());
        return true;
    }

    /** The entry the keyboard is on, or null (tests). */
    @Nullable
    AdeTranscriptEntry cursor() {
        return cursor;
    }

    /**
     * Shows the model: what it kept so far, in one batch, then every event as it happens. Does nothing when attached
     * already.
     */
    public void attach() {
        if (attached) {
            return;
        }
        attached = true;
        replaying = true;
        try {
            model.attach(this);
        } finally {
            if (!busy && turnOpen && turnHasContent()) {
                closeTurn(); // a log's last turn, or a model with no Busy: it ended (still into the replay)
            }
            replaying = false;
            if (model.droppedEarlier() && !replay.isEmpty()) {
                replay.add(0, earlier); // the model kept only the newest: say so where the transcript starts (C11)
            }
            entries.addAll(replay);
            replay.clear();
            trim();
            scrollToEnd();
            showBusyText();
            onChapters.run();
            dock.refresh();
        }
    }

    /** Stops showing the model; what it shows stays. */
    public void detach() {
        model.detach(this);
        attached = false;
        tick.stop(); // a transcript let go is not kept by its clock
    }

    @Override
    public void apply(TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.UserPrompt p -> {
                closeOpen();
                AdeTranscriptEntry.Prompt prompt = new AdeTranscriptEntry.Prompt(
                        p.text(), p.context(), p.turn(), p.at(), p.images(), p.autofix(), p.duringTurn());
                if (!p.duringTurn()) {
                    // A replay has no turn ends (Busy is state): the turn before ends where this one begins.
                    if (turnOpen && turnHasContent()) {
                        closeTurn();
                    }
                    startTurn(prompt, p.turn());
                }
                add(prompt);
                retryable = null;
                if (!p.duringTurn()) { // one sent during the turn joins it: its plan and clock go on
                    cards.turnStarted(); // a plan, and a wrap-up, are their turn's
                    turnStartedAt = p.at() > 0 ? p.at() : 0;
                }
                setFollowing(true);
                scrollToEnd();
            }
            // The agent's message ended: what it writes next is a reply of its own, as the model keeps it.
            case TranscriptEvent.MessageMark m -> closeOpen();
            case TranscriptEvent.AgentText t -> {
                if (!t.text().isEmpty()) {
                    appendReply(t.text(), t.at());
                }
            }
            case TranscriptEvent.Thought t -> {
                if (!t.text().isEmpty()) {
                    appendThought(t.text());
                }
            }
            case TranscriptEvent.ToolCall c -> toolCall(c.call());
            case TranscriptEvent.PlanText t -> planText(t);
            case TranscriptEvent.PlanRemoved r -> {
                AdeTranscriptEntry.PlanText written = planTexts.get(r.planId());
                if (written != null) {
                    written.remove();
                }
            }
            case TranscriptEvent.ToolLine l -> {
                closeOpen();
                add(new AdeTranscriptEntry.Line(l.command(), true));
            }
            case TranscriptEvent.Line l -> {
                closeOpen();
                add(new AdeTranscriptEntry.Line(l.text(), false));
            }
            case TranscriptEvent.AutofixResult r -> {
                closeOpen();
                add(new AdeTranscriptEntry.AutofixResult(r.text(), r.stopped()));
            }
            case TranscriptEvent.Paused p -> {
                closeOpen();
                add(new AdeTranscriptEntry.Paused(p));
            }
            case TranscriptEvent.SideNote n -> {
                closeOpen();
                // A later note of a side session that waited on you says it moved on: that note is answered (C29).
                AdeTranscriptEntry.SideNote waited = waitingNotes.remove(n.childId());
                if (waited != null) {
                    waited.markAnswered();
                }
                AdeTranscriptEntry.SideNote entry = new AdeTranscriptEntry.SideNote(n);
                if (n.needsYou()) {
                    waitingNotes.put(n.childId(), entry);
                }
                add(entry);
            }
            case TranscriptEvent.Chapter c -> {
                closeOpen();
                AdeTranscriptEntry.Chapter entry = new AdeTranscriptEntry.Chapter(c.title(), c.at());
                chapters.add(entry);
                add(entry);
                if (!replaying) {
                    onChapters.run();
                }
            }
            case TranscriptEvent.Compacted c -> {
                closeOpen();
                add(new AdeTranscriptEntry.Compacted(c)); // H9: a divider where the agent compacted its context
            }
            case TranscriptEvent.Proposal p -> {
                closeOpen();
                AdeTranscriptEntry.ProposalCard entry = new AdeTranscriptEntry.ProposalCard(p);
                proposals.put(p.id(), entry);
                add(entry);
            }
            case TranscriptEvent.SideStarted s -> {
                closeOpen();
                AdeTranscriptEntry.SideLink entry = new AdeTranscriptEntry.SideLink(s);
                sideLinks.add(entry);
                add(entry);
            }
            case TranscriptEvent.Failure f -> {
                closeOpen();
                AdeTranscriptEntry.Failure failure = new AdeTranscriptEntry.Failure(f.message(), f.retry());
                add(failure);
                retryable = failure.canRetry() ? failure : null;
                availabilityChanged();
                cards.failed();
            }
            case TranscriptEvent.Permission p -> {
                closeOpen();
                AdeTranscriptEntry.Permission entry = new AdeTranscriptEntry.Permission(p.id(), p.request());
                entry.seenAt = permissionClock.getAsLong(); // in a replay: as the chat is shown here
                permissions.put(p.id(), entry);
                decisions.add(entry);
                cards.permission(p.id(), p.request()); // first: a plan's entry shows the card made for it
                add(entry); // followed: shown; read further up: the pill turns amber, the view stays (C2)
                waitsChanged();
            }
            case TranscriptEvent.PermissionSettled s -> {
                AdeTranscriptEntry.Permission entry = permissions.get(s.id());
                if (entry != null) {
                    entry.settle(s.optionId(), replaying ? 0 : wallClock.getAsLong()); // a replay: when is not known
                }
                cards.permissionSettled(s.id(), s.optionId());
                waitsChanged();
            }
            case TranscriptEvent.PlanWait w -> {
                closeOpen();
                cards.planWaited(w); // first: its entry shows the card made for it
                AdeTranscriptEntry.PlanWait entry = new AdeTranscriptEntry.PlanWait(w.id(), w.text());
                planWaits.put(w.id(), entry);
                decisions.add(entry);
                add(entry); // a plan waiting for you: shown when followed, else the pill turns amber (C2)
                waitsChanged();
            }
            case TranscriptEvent.PlanAnswered a -> {
                AdeTranscriptEntry.PlanWait wait = planWaits.get(a.id());
                if (wait != null) {
                    wait.answer(a.outcome());
                }
                AdeTranscriptEntry.Permission asked = permissions.get(a.id());
                if (asked != null) {
                    asked.planOutcome = a.outcome();
                }
                cards.planAnswered(a.id(), a.outcome());
                waitsChanged();
            }
            case TranscriptEvent.TurnSummary s -> {
                closeOpen();
                AdeTranscriptEntry.Summary entry = new AdeTranscriptEntry.Summary(s.id(), s.fileCount(), s.actions());
                summaries.put(s.id(), entry);
                add(entry); // data: the turn's footer shows it
                AdeTranscriptEntry.Footer ended = footerHolds ? footer : null;
                if (ended != null && ended.summary == null) {
                    ended.summary = entry; // live: the turn ended just before
                    ended.refresh(this);
                } else {
                    pendingSummary = entry; // its turn's footer is made when the turn ends
                }
                cards.summary(s.id(), s.fileCount(), s.actions());
            }
            case TranscriptEvent.TurnFiles f -> {
                AdeTranscriptEntry.Summary entry = summaries.get(f.summaryId());
                if (entry != null) {
                    entry.files(f.files());
                    AdeTranscriptEntry.Footer shows = footerOf(entry);
                    if (shows != null) {
                        shows.refresh(this);
                    }
                }
                cards.files(f.summaryId(), f.files());
            }
            case TranscriptEvent.Rewound r -> {
                closeOpen();
                markRewound(r.fromTurn(), r.toTurn());
                add(new AdeTranscriptEntry.Line(r.note(), false));
            }
            // A subagent is a card in its call's place; its steps are its own, never the chat's.
            case TranscriptEvent.Subagent a -> subagent(a.run());
            case TranscriptEvent.SubagentStep a -> subagentStep(a.run(), a.step());
            case TranscriptEvent.Cleared _ -> {
                clear();
                retryable = null;
                cards.clear();
            }
            case TranscriptEvent.Title t -> title = t.title();
            case TranscriptEvent.Plan p -> cards.setPlan(p.entries());
            case TranscriptEvent.Busy b -> {
                if (b.busy()) {
                    retryable = null; // a new turn: the failed one is history
                    AdeTranscriptEntry.Work w = work;
                    if (!turnOpen) {
                        startTurn(null, turnNumber); // the agent at work with no prompt of its own
                    } else if (w != null && !w.running) {
                        w.running = true; // a replay: the turn whose steps came before its Busy still works
                        w.millis = -1;
                        w.refresh();
                        reshow(w);
                    }
                    if (!replaying || turnStartedAt <= 0) {
                        turnStartedAt = wallClock.getAsLong(); // live: it begins now; replayed: its prompt's time
                    }
                }
                setBusy(b.busy());
            }
            // The header and the composer show these; they are the ADE window's, not the transcript's.
            case TranscriptEvent.AgentLabel _ -> {}
            case TranscriptEvent.ModelLabel _ -> {}
            // A plan mode left by hand is the model's PlanAnswered(LEFT), so a replay knows it too.
            case TranscriptEvent.ModeLabel _ -> {}
            case TranscriptEvent.Usage _ -> {}
            case TranscriptEvent.ContextUse _ -> {}
        }
    }

    // --- events -------------------------------------------------------------------------------------

    private void appendReply(String chunk, long at) {
        AdeTranscriptEntry.Reply reply = openReply;
        if (reply == null) {
            closeOpen();
            reply = new AdeTranscriptEntry.Reply("ade-" + SURFACES.incrementAndGet() + ":", at);
            openReply = reply;
            add(reply);
            if (turnOpen) {
                turnReplies.add(reply); // its footer's Copy
            }
            activity(reply);
        }
        int before = reply.chars();
        reply.append(chunk);
        chars += reply.chars() - before;
        textChanged();
        arrived();
        if (reply.node != null) {
            renderThrottle.request();
        }
        if (!replaying) {
            trim();
        }
    }

    private void appendThought(String chunk) {
        AdeTranscriptEntry.Thought thought = openThought;
        if (thought == null) {
            closeOpen();
            thought = new AdeTranscriptEntry.Thought(stamp());
            openThought = thought;
            add(thought);
            activity(thought);
        }
        int room = AgentPanel.MAX_ENTRY_CHARS - thought.text.length();
        String kept = chunk.length() > room ? chunk.substring(0, Math.max(0, room)) : chunk;
        thought.text.append(kept);
        chars += kept.length();
        textChanged();
        arrived();
        if (thought.node instanceof AgentThoughtBlock block) {
            block.append(kept);
        }
        if (!replaying) {
            trim();
        }
    }

    /** A plan the agent wrote: its card made where it first comes, then rewritten in place. */
    private void planText(TranscriptEvent.PlanText t) {
        AdeTranscriptEntry.PlanText entry = planTexts.get(t.planId());
        if (entry == null) {
            closeOpen();
            entry = new AdeTranscriptEntry.PlanText(t.planId(), t.markdown(), t.asked());
            planTexts.put(t.planId(), entry);
            add(entry);
            return;
        }
        int before = entry.chars();
        entry.update(t.markdown(), t.asked());
        chars += entry.chars() - before;
        textChanged();
    }

    private void toolCall(AcpJson.ToolCall call) {
        if (runCall(call)) {
            return; // the call that started a subagent: its card's
        }
        AdeTranscriptEntry.Tool tool = tools.get(call.id());
        if (tool == null) {
            closeOpen();
            tool = new AdeTranscriptEntry.Tool(call.id(), stamp());
            tools.put(call.id(), tool);
            tool.update(call, stamp());
            add(tool);
            activity(tool);
            return;
        }
        int before = tool.chars();
        boolean wasLive = tool.live();
        tool.update(call, stamp());
        chars += tool.chars() - before;
        textChanged();
        if (wasLive != tool.live() || call.title() != null) {
            if (tool == lastActivity) {
                showTicker(); // the step the ticker names finished, or was named anew; not per output chunk
            }
            AdeTranscriptEntry.Work w = tool.work;
            if (w != null && !w.running && !wasLive && "failed".equals(call.status())) {
                w.refresh(); // a call said failed after its turn ended
            }
        }
    }

    // --- subagents (docs/ade-side-sessions.md, A2) ------------------------------------------------------------

    /** A subagent announced or changed: its card made, put in its call's place once linked, or shown anew. */
    private void subagent(SubagentRun run) {
        AdeTranscriptEntry.Run entry = runs.get(run.id());
        if (entry == null) {
            closeOpen();
            entry = new AdeTranscriptEntry.Run(run);
            runs.put(run.id(), entry);
            AdeTranscriptEntry.Tool tool = run.toolCallId() == null ? null : tools.get(run.toolCallId());
            if (tool == null || !takePlace(tool, entry)) {
                add(entry);
            }
            activity(entry);
        } else {
            String was = entry.run.toolCallId();
            int before = entry.chars();
            entry.run = run;
            chars += entry.chars() - before;
            AdeTranscriptEntry.Tool tool = was == null && run.toolCallId() != null ? tools.get(run.toolCallId()) : null;
            if (tool != null) {
                takePlace(tool, entry); // linked after it was announced: it moves to its call's place
            }
            entry.refresh();
            syncReport(entry);
        }
        if (run.toolCallId() != null) {
            runsByCall.put(run.toolCallId(), entry);
        }
        textChanged();
    }

    /**
     * Puts {@code entry} where {@code tool} (the call that started it) is, in its place: the call's state becomes the
     * card's, and the call's row goes. False when the call is no longer shown.
     */
    private boolean takePlace(AdeTranscriptEntry.Tool tool, AdeTranscriptEntry.Run entry) {
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        if (shown.lastIndexOf(tool) < 0) {
            return false;
        }
        boolean wasOpen = entry.open;
        if (wasOpen) {
            fold(entry);
        }
        if (shown.remove(entry)) {
            chars -= entry.chars();
        }
        int at = shown.lastIndexOf(tool);
        chars -= tool.chars();
        AdeTranscriptEntry.Work was = entry.work;
        if (was != null) {
            was.members.remove(entry); // announced on its own first: it moves to its call's place in the work
        }
        AdeTranscriptEntry.Work w = tool.work;
        entry.work = w;
        if (w != null) {
            int i = w.members.indexOf(tool);
            if (i >= 0) {
                w.members.set(i, entry);
            } else {
                w.members.add(entry);
            }
        }
        if (lastActivity == tool) {
            lastActivity = entry;
        }
        forget(tool);
        entry.call = tool.state;
        shown.set(at, entry);
        leaveSteps(shown, tool); // a subagent's card is no step: it shows in every view
        chars += entry.chars();
        if (wasOpen) {
            unfold(entry);
        }
        return true;
    }

    /** An update of the call that started a run: the card's report. True when the call is a run's. */
    private boolean runCall(AcpJson.ToolCall call) {
        AdeTranscriptEntry.Run entry = runsByCall.get(call.id());
        if (entry == null) {
            return false;
        }
        int before = entry.chars();
        AcpJson.ToolCall prev = entry.call;
        entry.call = prev == null ? call : TranscriptEvent.ToolCall.merged(prev, call);
        chars += entry.chars() - before;
        entry.refresh();
        syncReport(entry);
        textChanged();
        return true;
    }

    /** One step of a run: its card's line and counts, and, while it is open, its row. */
    private void subagentStep(SubagentRun run, TranscriptEvent step) {
        AdeTranscriptEntry.Run entry = runs.get(run.id());
        if (entry == null) {
            return;
        }
        int before = entry.chars();
        entry.run = run;
        chars += entry.chars() - before;
        entry.refreshSoon(); // its line and counts, once per pulse however fast it streams
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        if (!entry.open || shown.lastIndexOf(entry) < 0) {
            return; // folded, or no longer shown: its line and counts were all there was to change
        }
        if (step instanceof TranscriptEvent.ToolCall c) {
            for (AdeTranscriptEntry row : entry.rows) {
                if (row instanceof AdeTranscriptEntry.RunCall rc
                        && rc.id().equals(c.call().id())) {
                    rc.update(c.call());
                    return;
                }
            }
            // A new call: after the run's other calls, before its messages and report rows.
            AdeTranscriptEntry.RunCall row = new AdeTranscriptEntry.RunCall(c.call());
            row.work = entry.work; // the run's rows show while its work does
            int calls = callRows(entry);
            int at = shown.lastIndexOf(entry) + 1 + calls;
            entry.rows.add(calls, row);
            shown.add(at, row);
        } else {
            List<TranscriptEvent> texts = model.runTexts(entry.id);
            int calls = callRows(entry);
            if (calls < entry.rows.size() && entry.rows.get(calls) instanceof AdeTranscriptEntry.RunMessages m) {
                m.update(texts);
            } else if (!texts.isEmpty()) {
                AdeTranscriptEntry.RunMessages m = new AdeTranscriptEntry.RunMessages(entry, texts);
                m.work = entry.work;
                shown.add(shown.lastIndexOf(entry) + 1 + calls, m);
                entry.rows.add(calls, m);
            }
        }
        textChanged();
        if (following && !replaying) {
            scrollToEnd();
        }
    }

    /** Opens {@code entry}'s card, or folds it (a click on its head, Enter, Space, Right, Left). */
    void toggleRun(AdeTranscriptEntry.Run entry) {
        if (entry.open) {
            fold(entry);
        } else {
            unfold(entry);
        }
        entry.refresh();
        textChanged();
    }

    /** Puts {@code entry}'s steps under it, from what the model keeps of them. */
    private void unfold(AdeTranscriptEntry.Run entry) {
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        int at = shown.lastIndexOf(entry);
        entry.open = true;
        if (at < 0) {
            return;
        }
        entry.rows.clear();
        for (AcpJson.ToolCall call : model.runCalls(entry.id)) {
            entry.rows.add(new AdeTranscriptEntry.RunCall(call));
        }
        List<TranscriptEvent> texts = model.runTexts(entry.id);
        if (!texts.isEmpty()) {
            entry.rows.add(new AdeTranscriptEntry.RunMessages(entry, texts));
        }
        String report = entry.reports() ? entry.report() : null;
        if (report != null) {
            entry.rows.add(new AdeTranscriptEntry.RunReport(entry, report)); // the report ends the card (C3)
        }
        for (AdeTranscriptEntry row : entry.rows) {
            row.work = entry.work; // the run's rows show while its work does
        }
        shown.addAll(at + 1, entry.rows);
    }

    /** How many of {@code entry}'s rows are its calls: the first ones, before its messages and its report. */
    private static int callRows(AdeTranscriptEntry.Run entry) {
        int n = 0;
        while (n < entry.rows.size() && entry.rows.get(n) instanceof AdeTranscriptEntry.RunCall) {
            n++;
        }
        return n;
    }

    /**
     * An open card whose run ended with a report ends with it, kept up to date as the call's result grows (C3); a run
     * still at work shows none.
     */
    private void syncReport(AdeTranscriptEntry.Run entry) {
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        if (!entry.open || entry.rows.isEmpty() && !entry.reports()) {
            return;
        }
        int at = shown.lastIndexOf(entry);
        if (at < 0) {
            return;
        }
        String report = entry.reports() ? entry.report() : null;
        AdeTranscriptEntry.RunReport row =
                !entry.rows.isEmpty() && entry.rows.getLast() instanceof AdeTranscriptEntry.RunReport r ? r : null;
        if (report == null) {
            if (row != null) {
                entry.rows.removeLast();
                shown.remove(row);
                forget(row);
            }
        } else if (row == null) {
            AdeTranscriptEntry.RunReport made = new AdeTranscriptEntry.RunReport(entry, report);
            made.work = entry.work;
            shown.add(at + 1 + entry.rows.size(), made);
            entry.rows.add(made);
        } else {
            row.update(report, this);
        }
    }

    /** Takes {@code entry}'s steps out from under it. */
    private void fold(AdeTranscriptEntry.Run entry) {
        entry.open = false;
        if (entry.rows.isEmpty()) {
            return;
        }
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        int at = shown.lastIndexOf(entry);
        int n = entry.rows.size();
        if (at >= 0 && at + n < shown.size() && shown.get(at + 1) == entry.rows.getFirst()) {
            shown.subList(at + 1, at + 1 + n).clear(); // they follow it: one change to the flow
        } else {
            shown.removeAll(entry.rows);
        }
        for (AdeTranscriptEntry row : entry.rows) {
            forget(row);
        }
        entry.rows.clear();
    }

    /** Stop on a running card: the agent is asked to stop that subagent ({@code session/cancel} on its session). */
    void stopRun(AdeTranscriptEntry.Run entry) {
        java.util.function.Predicate<String> stop = onStopSubagent;
        if (stop != null && stop.test(entry.id) && entry.node instanceof AgentSubagentCard card) {
            card.stopAsked(); // until the agent says it stopped
        }
    }

    private void setBusy(boolean on) {
        boolean was = busy;
        busy = on;
        showBusy(on);
        showBusyText();
        if (was != on && !replaying) {
            refreshRewinds(); // ↶ greyed while a turn runs (C7), and a turn the book began meanwhile offers it
        }
        if (!on) {
            closeOpen();
            for (AdeTranscriptEntry.Tool tool : tools.values()) {
                if (tool.live()) {
                    tool.abandon(); // the turn is over: a call it never finished is not running any more
                }
            }
        }
        cards.setBusy(on);
        if (!on && turnOpen) {
            closeTurn(); // its work folds to its line, and its footer ends it (P2)
        }
    }

    private void showBusy(boolean on) {
        busyRow.setVisible(on);
        busyRow.setManaged(on);
        motionChanged();
    }

    /**
     * Reduced motion turned on or off (Settings, or the system's): the ticker's spinner turns, or a still ring shows in
     * its place (P11; ACC-04, Pauta 6.2.0). FX thread.
     */
    void motionChanged() {
        boolean still = AdeMotion.reduced();
        if (busySpinner.isVisible() == still) {
            busySpinner.setVisible(!still); // hidden, it does not turn
            busySpinner.setManaged(!still);
        }
        if (busyStill.isVisible() != still) {
            busyStill.setVisible(still);
            busyStill.setManaged(still);
        }
    }

    /** Whether the ticker's spinner turns (false: the still ring shows; tests). */
    boolean spinnerTurns() {
        return busySpinner.isVisible();
    }

    /**
     * The working row's words (C9): "Waiting on you" while a permission or a plan waits, else "Working" and how long the
     * turn has run; and its clock, which ticks only while a turn works in an attached view.
     */
    private void showBusyText() {
        boolean waits = waits();
        String text = waits
                ? tr("ade.busy.waiting")
                : tickerText(tickerStep(), turnStartedAt <= 0 ? -1 : wallClock.getAsLong() - turnStartedAt, steps());
        if (!text.equals(working.getText())) {
            working.setText(text); // the ticker is outside the flow: no entry is laid out again for it
        }
        AdeTranscriptEntry.Work w = turnOpen ? work : null;
        String chevron = w == null ? "" : w.open ? "▾" : "▸";
        if (!chevron.equals(tickerChevron.getText())) {
            tickerChevron.setText(chevron);
        }
        boolean folds = w != null;
        if (busyRow.isFocusTraversable() != folds) {
            busyRow.setFocusTraversable(folds);
            busyRow.setAccessibleRole(folds ? javafx.scene.AccessibleRole.BUTTON : javafx.scene.AccessibleRole.TEXT);
        }
        busyRow.setAccessibleText(text);
        busyRow.setAccessibleHelp(w == null ? null : tr(w.open ? "ade.work.help.open" : "ade.work.help.folded"));
        busyRow.pseudoClassStateChanged(NEEDS_YOU, waits);
        if (busy && attached && !replaying) {
            if (tick.getStatus() != javafx.animation.Animation.Status.RUNNING) {
                tick.play();
            }
        } else {
            tick.stop();
        }
    }

    /** The ticker's words: the step, how long the turn has run ({@code millis} below 0: not known), its steps. Pure. */
    static String tickerText(String step, long millis, int steps) {
        StringBuilder sb = new StringBuilder(step);
        if (millis >= 0) {
            sb.append(" · ").append(AdeWorkSummary.clock(millis));
        }
        if (steps > 0) {
            sb.append(" · ").append(tr("ade.work.stepCount", steps));
        }
        return sb.toString();
    }

    /** What the agent does now, for the ticker: the call it runs, its thinking, its answer, or "Working". */
    private String tickerStep() {
        AdeTranscriptEntry last = lastActivity;
        return switch (last) {
            case AdeTranscriptEntry.Tool t when t.live() -> AdeWorkSummary.step(t.state);
            case AdeTranscriptEntry.Thought t when t.live() -> tr("ade.ticker.thinking");
            case AdeTranscriptEntry.Run r when r.live() -> runStep(r);
            case AdeTranscriptEntry.Reply r when r.open -> tr("ade.ticker.writing");
            case null, default -> tr("ade.ticker.working");
        };
    }

    /** The ticker's words for a subagent that runs: "Subagent: its title", or "Running a subagent". */
    private static String runStep(AdeTranscriptEntry.Run r) {
        String title = r.run.title().isBlank() ? r.run.description() : r.run.title();
        return title.isBlank() ? tr("ade.ticker.subagentUnnamed") : tr("ade.ticker.subagent", title);
    }

    /** The running turn's steps so far: its calls, subagents and tool lines. */
    private int steps() {
        AdeTranscriptEntry.Work w = turnOpen ? work : null;
        return w == null ? 0 : w.steps();
    }

    /** The agent did {@code entry} now: the ticker names it. */
    private void activity(AdeTranscriptEntry entry) {
        if (replaying || !turnOpen) {
            return;
        }
        lastActivity = entry;
        showTicker();
    }

    /** The ticker says what the agent does now, while a turn works. */
    private void showTicker() {
        if (busy && !replaying) {
            showBusyText();
        }
    }

    /** "12 s", "1 min 12 s": how long a turn has run, to the second. Pure. */
    static String elapsed(long millis) {
        long s = Math.max(0, millis) / 1000;
        return s < 60 ? s + " s" : (s / 60) + " min " + (s % 60) + " s";
    }

    /** Whether a card waits on the user: a permission, or a plan to approve. */
    private boolean waits() {
        return permissionPending() || cards.planWaits();
    }

    /** A permission or a plan began or stopped waiting: the working row, the pill and the decision dock say so. */
    private void waitsChanged() {
        if (replaying) {
            return; // the dock reads what waits once the replay ends (attach)
        }
        dock.refresh();
        if (busy) {
            showBusyText();
        }
        showLatest();
    }

    // --- the "↓ Latest" pill (C2) -----------------------------------------------------------------------------

    /** Something arrived below: while the user reads further up, the pill shows. */
    private void arrived() {
        if (!following && !replaying && !unseen) {
            unseen = true;
            showLatest();
        }
    }

    /** Whether the transcript follows its end; following again takes the pill away. */
    private void setFollowing(boolean on) {
        following = on;
        if (!on) {
            appearing.clear(); // read further up: what arrives below shows as it is, when scrolled to (P11)
        }
        if (on && unseen) {
            unseen = false;
            showLatest();
        }
    }

    private void showLatest() {
        boolean show = unseen && !following;
        boolean waits = show && waits();
        javafx.scene.control.Button latest = this.latest;
        if (latest == null) {
            if (!show) {
                return;
            }
            latest = makeLatest();
        }
        if (latest.isVisible() != show) {
            latest.setVisible(show);
        }
        if (!show) {
            return;
        }
        String text = tr(waits ? "ade.transcript.latestWaiting" : "ade.transcript.latest");
        if (!text.equals(latest.getText())) {
            latest.setText(text);
            latest.setAccessibleText(text);
            String chord = KeymapManager.isMac() ? "⌘End" : "Ctrl+End";
            com.editora.editor.ControlNames.tip(latest, tr("ade.transcript.latest.help", chord));
        }
        latest.pseudoClassStateChanged(NEEDS_YOU, waits);
    }

    /**
     * Makes the pill, the first time it shows: a transcript that is never read further up while more arrives lays out
     * no hidden button.
     */
    private javafx.scene.control.Button makeLatest() {
        javafx.scene.control.Button b = new javafx.scene.control.Button();
        b.getStyleClass().addAll("small", "ade-latest");
        b.setOnAction(e -> jumpToLatest());
        b.managedProperty().bind(b.visibleProperty()); // hidden: out of the body's layout
        StackPane.setAlignment(b, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(b, new javafx.geometry.Insets(0, UiZoom.px(20), UiZoom.px(10), 0));
        body.getChildren().add(b);
        latest = b;
        return b;
    }

    /** The pill's action: scrolls to the end, which the transcript follows again. */
    void jumpToLatest() {
        javafx.scene.control.Button latest = this.latest;
        boolean hadFocus = latest != null && latest.isFocused();
        setFollowing(true);
        scrollToEnd();
        if (hadFocus) {
            scroll.requestFocus(); // the pill goes: the keyboard stays in the transcript
        }
    }

    /** The pill, or null while it never showed (tests). */
    javafx.scene.control.@Nullable Button latestPill() {
        return latest;
    }

    /** The working row's words (tests). */
    String busyText() {
        return working.getText();
    }

    void setWallClock(LongSupplier clock) {
        this.wallClock = clock;
    }

    /** Ends the reply and the thought still growing: the next chunk starts a new one. */
    private void closeOpen() {
        AdeTranscriptEntry.Reply reply = openReply;
        if (reply != null) {
            openReply = null;
            reply.open = false;
            renderThrottle.cancel();
            streamParse.cancel();
            if (AdeTranscriptEntry.Reply.content(reply.node) instanceof VBox wrapper) {
                renderReply(reply, wrapper);
            }
        }
        AdeTranscriptEntry.Thought thought = openThought;
        if (thought != null) {
            openThought = null;
            thought.end(stamp());
        }
    }

    private void add(AdeTranscriptEntry entry) {
        chars += entry.chars();
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        if (isWork(entry)) {
            joinWork(shown, entry);
        }
        if (isStep(entry)) {
            joinSteps(shown, entry);
        }
        place(shown, entry);
        if (replaying) {
            return;
        }
        textChanged();
        trim();
        if (following) {
            appearing.add(entry); // fades in as it is built at the end (P11); not one built further up
            scrollToEnd();
        } else {
            arrived();
        }
    }

    /** Adds {@code entry} to {@code shown}: last, or above the latest turn's footer while it ends the transcript. */
    private void place(List<AdeTranscriptEntry> shown, AdeTranscriptEntry entry) {
        AdeTranscriptEntry.Footer last = footer;
        if (footerHolds && last != null && entry != last && !shown.isEmpty() && shown.getLast() == last) {
            // The footer ends its turn: what comes after the turn and before the next (its files, a failure, a
            // rewind's line) goes above.
            shown.add(shown.size() - 1, entry);
        } else {
            shown.add(entry);
        }
    }

    // --- turns (P2, docs/ade-transcript.md, "Turns") ----------------------------------------------------------

    /** Whether {@code e} is part of a turn's work: a call, a thought, a subagent card, a tool line. */
    private static boolean isWork(AdeTranscriptEntry e) {
        return e instanceof AdeTranscriptEntry.Tool
                || e instanceof AdeTranscriptEntry.Thought
                || e instanceof AdeTranscriptEntry.Run
                || e instanceof AdeTranscriptEntry.Line l && l.tool;
    }

    /** Whether {@code e} is a line of the view's own, which the bound on entries does not count. */
    private static boolean viewLine(AdeTranscriptEntry e) {
        return e instanceof AdeTranscriptEntry.Steps
                || e instanceof AdeTranscriptEntry.Work
                || e instanceof AdeTranscriptEntry.Footer;
    }

    /** A turn began: with {@code prompt} (null: the agent at work with none), numbered {@code turn}. */
    private void startTurn(AdeTranscriptEntry.@Nullable Prompt prompt, int turn) {
        turnOpen = true;
        footerHolds = false;
        turnPrompt = prompt;
        turnNumber = turn;
        work = null;
        turnReplies.clear();
        pendingSummary = null;
        lastActivity = null;
    }

    /** The turn's last reply that says anything, as Markdown; "" for none. */
    private String lastReply() {
        for (int i = turnReplies.size() - 1; i >= 0; i--) {
            String md = turnReplies.get(i).markdown().strip();
            if (!md.isEmpty()) {
                return md;
            }
        }
        return "";
    }

    /** Whether the turn that is open holds anything a footer would end: a prompt, a step, a reply or its files. */
    private boolean turnHasContent() {
        return turnPrompt != null || work != null || !turnReplies.isEmpty() || pendingSummary != null;
    }

    /**
     * The turn ended (its Busy(false), or, in a replay, the next prompt): its work folds to its summary line (D1)
     * unless Settings' "Always expand the agent's work" is on, the user opened it, or a call of it failed; and its
     * footer ends it, holding the recap.
     */
    private void closeTurn() {
        if (!turnOpen) {
            return;
        }
        turnOpen = false;
        lastActivity = null;
        if (!turnHasContent()) {
            cards.evidence(null);
            return; // the agent was busy, and nothing came: no footer for nothing
        }
        long millis = model.turnMillis(turnNumber);
        AdeTranscriptEntry.Work w = work;
        // H6: once per finished turn, over its calls and its last reply; nothing of it runs per streamed chunk.
        com.editora.session.TurnEvidence.Verdict evidence =
                w == null ? null : AdeTurnEvidence.of(w.members, lastReply());
        if (w != null) {
            w.running = false;
            w.millis = millis;
            boolean was = w.open;
            if (!w.chosen) {
                w.open = alwaysExpand || w.failed(); // a failed call keeps its work open, at the failed card
            }
            w.refresh();
            if (!replaying) {
                if (w.open != was) {
                    refilter(null);
                } else {
                    reshow(w); // its line, hidden while the turn ran folded, shows
                }
            }
        }
        AdeTranscriptEntry.Footer was = footer;
        AdeTranscriptEntry.Footer made = new AdeTranscriptEntry.Footer(turnNumber, turnReplies, millis);
        made.summary = pendingSummary;
        made.evidence = evidence;
        pendingSummary = null;
        cards.evidence(evidence);
        if (was != null) {
            was.latest = false;
            was.refresh(this); // the recap moves to the new footer
        }
        made.latest = true;
        footer = made;
        viewLines++;
        add(made);
        footerHolds = true;
    }

    /**
     * Puts {@code entry}, about to be added, in its turn's work: the turn's line, made at its first step and put under
     * its prompt, or under nothing when the prompt is gone. Plain data; the line shows once the turn ended, or while it
     * is open.
     */
    private void joinWork(List<AdeTranscriptEntry> shown, AdeTranscriptEntry entry) {
        AdeTranscriptEntry.Work w = work;
        if (w == null || w.dropped) {
            w = new AdeTranscriptEntry.Work();
            w.open = alwaysExpand;
            // Running while the agent works: the ticker says what it does. A step with no turn at work (a model that
            // says no Busy) makes a line that shows at once.
            w.running = turnOpen && busy;
            work = w;
            viewLines++;
            int at = -1;
            AdeTranscriptEntry.Prompt prompt = turnPrompt;
            if (prompt != null) {
                for (int i = shown.size() - 1; i >= 0; i--) {
                    if (shown.get(i) == prompt) {
                        at = i + 1;
                        break;
                    }
                }
            }
            if (at >= 0) {
                shown.add(at, w); // under the prompt; hidden while the turn runs folded
            } else {
                place(shown, w);
            }
        }
        entry.work = w;
        w.members.add(entry);
        if (!w.running) {
            w.refresh(); // a step after its turn ended: its line counts it
        } else if (w.open) {
            w.refresh(); // "Working · 3 steps"
        }
    }

    /** {@code e} is filtered again: it shows, or not, as the view says now (one change to the flow). */
    private void reshow(AdeTranscriptEntry e) {
        if (replaying) {
            return;
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i) == e) {
                entries.set(i, e);
                return;
            }
        }
    }

    /** Opens the work of {@code w} under its line, or folds it (its click, Enter or Space; the ticker for the turn). */
    void toggleWork(AdeTranscriptEntry.Work w) {
        w.open = !w.open;
        w.chosen = true;
        w.refresh();
        refilter(w.running && !w.open ? null : w);
        showTicker();
        textChanged();
    }

    /** The ticker's click, Enter or Space: opens or folds the running turn's work. */
    private void toggleRunningWork() {
        AdeTranscriptEntry.Work w = turnOpen ? work : null;
        if (w != null) {
            toggleWork(w);
        }
    }

    /**
     * Settings' "Always expand the agent's work" (P2, D1): on, every turn's work shows open, while it runs and once it
     * ended; off, a finished turn's work folds to its line. A work the user opened or folded stays as it is.
     */
    void setAlwaysExpandWork(boolean on) {
        if (alwaysExpand == on) {
            return;
        }
        alwaysExpand = on;
        boolean changed = false;
        for (AdeTranscriptEntry e : replaying ? replay : entries) {
            if (e instanceof AdeTranscriptEntry.Work w && !w.chosen) {
                boolean open = on || (!w.running && w.failed());
                if (open != w.open) {
                    w.open = open;
                    w.refresh();
                    changed = true;
                }
            }
        }
        if (changed && !replaying) {
            refilter(null);
        }
        showTicker();
    }

    /**
     * Settings' "Reading width" (P12): the reading column at most {@code logical} pixels wide at 100 % zoom (600, 720,
     * 960; {@link Double#MAX_VALUE} for the transcript's whole width). The nodes built take it at once, the ticker too;
     * the others as they are built. The prompt's bubble keeps its share of the column, and a code block and a tool's
     * output stay in it.
     */
    void setReadingWidth(double logical) {
        if (logical <= 0 || column == logical) {
            return;
        }
        column = logical;
        double px = columnPx();
        for (AdeTranscriptEntry e : built.keySet()) {
            if (e.node instanceof Region region) {
                region.setMaxWidth(px);
            }
        }
        busyRow.setMaxWidth(px);
    }

    /** The reading column in force, in logical pixels at 100 % zoom ({@link Double#MAX_VALUE}: the whole width). */
    double readingWidth() {
        return column;
    }

    /** The reading column's width at the UI zoom now: the most an entry's node and the ticker take. */
    private double columnPx() {
        return column == Double.MAX_VALUE ? Double.MAX_VALUE : UiZoom.px(column);
    }

    /** Whether Settings' "Always expand the agent's work" is on here (tests). */
    boolean alwaysExpandWork() {
        return alwaysExpand;
    }

    /**
     * A footer's file chip: the Diff pane on that turn's changes ({@code Review}), with {@code file} selected; a turn
     * read from a closed session's log opens the file, as its links did.
     */
    void showTurnFile(AdeTranscriptEntry.Footer from, java.nio.file.Path file) {
        AdeTranscriptEntry.Summary s = from.summary;
        if (s == null || !s.acts()) {
            openLocation(new AcpJson.Location(file.toString(), null));
            return;
        }
        s.actions.review().run(); // the Diff pane on that turn: the window's own Review, whichever turn it was
        Consumer<java.nio.file.Path> select = onSelectChange;
        if (select != null) {
            select.accept(file);
        }
    }

    /** Sets what a footer's file chip does after Review: the window selects the file in the Diff pane. */
    void setOnSelectChange(@Nullable Consumer<java.nio.file.Path> select) {
        this.onSelectChange = select;
    }

    /** The footer that shows {@code summary}'s files, or null when none is made yet. */
    private AdeTranscriptEntry.@Nullable Footer footerOf(AdeTranscriptEntry.Summary summary) {
        AdeTranscriptEntry.Footer last = footer;
        if (last != null && last.summary == summary) {
            return last;
        }
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        for (int i = shown.size() - 1; i >= 0; i--) {
            if (shown.get(i) instanceof AdeTranscriptEntry.Footer f && f.summary == summary) {
                return f;
            }
        }
        return null;
    }

    /** The latest turn's footer, or null (tests). */
    AdeTranscriptEntry.@Nullable Footer latestFooter() {
        return footer;
    }

    /** The running or last turn's work line, or null (tests). */
    AdeTranscriptEntry.@Nullable Work currentWork() {
        return work;
    }

    /** One second of the ticker's clock, as its timeline runs it (tests). */
    void tick() {
        showBusyText();
    }

    /** The ticker under the transcript (tests). */
    com.editora.editor.PressableBox ticker() {
        return busyRow;
    }

    // --- how much shows (docs/ade-transcript.md, "How much shows") ------------------------------------------

    /** Whether {@code e} is a tool step: a call's row, or a tool line from an agent that names no call. */
    private static boolean isStep(AdeTranscriptEntry e) {
        return e instanceof AdeTranscriptEntry.Tool || e instanceof AdeTranscriptEntry.Line l && l.tool;
    }

    /**
     * Puts step {@code entry}, about to be added, in the run of steps it continues: the last entry's, or a new one whose
     * "N steps" line goes in first. Plain data; the line is shown only in the Summary view.
     */
    private void joinSteps(List<AdeTranscriptEntry> shown, AdeTranscriptEntry entry) {
        AdeTranscriptEntry last = null;
        for (int i = shown.size() - 1; i >= 0; i--) {
            AdeTranscriptEntry e = shown.get(i);
            if (!(footerHolds && e == footer)) {
                last = e;
                break;
            }
        }
        AdeTranscriptEntry.Steps run = last == null ? null : last.steps;
        if (run == null || run.dropped || run.work != entry.work) {
            run = new AdeTranscriptEntry.Steps();
            run.work = entry.work; // the run's line shows while its work does
            viewLines++;
            place(shown, run);
        }
        entry.steps = run;
        run.count++;
        run.refresh();
    }

    /** Takes step {@code entry} out of its run: the run's line counts one fewer, and goes with its last step. */
    private void leaveSteps(List<AdeTranscriptEntry> shown, AdeTranscriptEntry entry) {
        AdeTranscriptEntry.Steps run = entry.steps;
        entry.steps = null;
        if (run == null) {
            return;
        }
        run.count--;
        if (run.count <= 0) {
            shown.remove(run);
            forget(run);
        } else {
            run.refresh();
        }
    }

    /** Whether the flow shows {@code e} in the view the transcript is in. */
    private boolean visible(AdeTranscriptEntry e) {
        if (e instanceof AdeTranscriptEntry.Summary) {
            return false; // data: the turn's footer shows its files
        }
        if (e instanceof AdeTranscriptEntry.Work w) {
            return w.dropped || !w.running || w.open; // while the turn runs folded, the ticker says what it does
        }
        AdeTranscriptEntry.Work w = e.work;
        if (w != null && !w.dropped && !w.open && !everyStep()) {
            return false; // folded under its turn's work line; the Every step view shows every step
        }
        boolean summary = SessionExtras.SUMMARY.equals(view);
        if (e instanceof AdeTranscriptEntry.Steps run) {
            return summary && !run.dropped;
        }
        AdeTranscriptEntry.Steps run = e.steps;
        return !summary || run == null || run.open || run.dropped;
    }

    /** How much the transcript shows: {@link SessionExtras#NORMAL}, {@link SessionExtras#EVERY_STEP} or SUMMARY. */
    String view() {
        return view;
    }

    /** Whether every tool call shows open (the Every step view). */
    boolean everyStep() {
        return SessionExtras.EVERY_STEP.equals(view);
    }

    /**
     * Shows the transcript in {@code next} view, keeping the entry at its top in place: the Every step view opens the
     * calls built now (the others open as they are built), and a switch into or out of Summary filters the flow again,
     * in one change. Nothing is rebuilt for the entries off screen.
     */
    void setView(String next) {
        String v = SessionExtras.view(next);
        if (v.equals(view)) {
            return;
        }
        boolean every = SessionExtras.EVERY_STEP.equals(v);
        boolean wasEvery = everyStep();
        // Summary filters its steps, and Every step shows the work folded under each turn's line.
        boolean refilter = SessionExtras.SUMMARY.equals(view) || SessionExtras.SUMMARY.equals(v) || every != wasEvery;
        view = v;
        if (every != wasEvery) {
            for (AdeTranscriptEntry e : built.keySet()) {
                if (e.node instanceof AgentToolCard card) {
                    card.setDetail(every);
                }
            }
        }
        if (refilter) {
            refilter(null);
        } else if (following && every != wasEvery) {
            scrollToEnd(); // the calls on screen opened or folded: a transcript that follows its end still does
        }
        textChanged();
    }

    /** Opens the steps of {@code run} under its line, or folds them (its click, Enter or Space). */
    void toggleSteps(AdeTranscriptEntry.Steps run) {
        run.open = !run.open;
        run.refresh();
        refilter(run);
    }

    /**
     * Filters the flow again for the view, keeping {@code keep} (null: the entry at the top) where it was on screen;
     * a transcript that follows its end goes on following it.
     */
    private void refilter(@Nullable AdeTranscriptEntry keep) {
        AdeTranscriptEntry anchor = keep;
        double offset = 0;
        if (!flow.visibleCells().isEmpty()) {
            int first = flow.getFirstVisibleIndex();
            if (anchor == null && first >= 0 && first < flowItems.size()) {
                anchor = flowItems.get(first);
            }
            if (anchor != null && anchor.node != null && anchor.node.getParent() != null) {
                javafx.geometry.Bounds b = anchor.node.getParent().getBoundsInParent();
                offset = b.getMinY();
            }
        }
        while (anchor != null && !visible(anchor)) {
            // a step folded away: its run's line takes its place, or its turn's work line
            anchor = anchor.steps != null && anchor.steps != anchor ? anchor.steps : anchor.work;
        }
        flowItems.setPredicate(this::visible);
        if (replaying || flowItems.isEmpty()) {
            return;
        }
        if (following) {
            scrollToEnd();
            return;
        }
        int at = anchor == null ? -1 : flowItems.indexOf(anchor);
        if (at >= 0) {
            flow.showAtOffset(at, offset);
        }
    }

    /** The entries the flow shows in the view it is in, oldest first (tests). */
    List<AdeTranscriptEntry> shownEntries() {
        return List.copyOf(flowItems);
    }

    // --- chapters (docs/ade-transcript.md, "Chapters") -------------------------------------------------------

    /** Its chapters' dividers, oldest first. */
    List<AdeTranscriptEntry.Chapter> chapters() {
        return List.copyOf(chapters);
    }

    /** Sets what runs when its chapters changed (the session header's Chapters list). */
    void setOnChaptersChanged(Runnable changed) {
        this.onChapters = changed;
    }

    /** Scrolls chapter {@code c}'s divider to the top; the transcript stops following its end. */
    void jumpTo(AdeTranscriptEntry.Chapter c) {
        int at = flowItems.indexOf(c);
        if (at < 0) {
            return; // dropped from a long transcript's start meanwhile
        }
        setFollowing(at == flowItems.size() - 1);
        flow.showAsFirst(at);
        flow.layout();
    }

    /**
     * Scrolls turn {@code turn}'s prompt card to the top and marks it as the keyboard's place: the PR pane's link to the
     * turn that made a commit (T10 of docs/ade-ide-tools.md). False when the transcript shows no such prompt (dropped
     * from a long chat's start, or rewound away).
     */
    boolean jumpToTurn(int turn) {
        for (int i = 0; i < flowItems.size(); i++) {
            if (flowItems.get(i) instanceof AdeTranscriptEntry.Prompt p && p.turn == turn && !p.duringTurn) {
                setFollowing(i == flowItems.size() - 1);
                flow.showAsFirst(i);
                flow.layout();
                markCursor(p);
                return true;
            }
        }
        return false;
    }

    // --- prompts (docs/ade-history.md, "Going to a prompt") ----------------------------------------------------

    /** Characters of two prompts' starts compared to say they are the same prompt: a card holds a capped text. */
    static final int SAME_PROMPT_CHARS = 500;

    /**
     * Scrolls the card of a prompt the History pane lists to the top and marks it as the keyboard's place, as Alt+↑
     * does: the one sent at {@code at} (epoch milliseconds; not known when not above 0) with {@code text}, else the one
     * {@code fromEnd} places before the newest prompt when its text is {@code text}, else the first with that text.
     * False when the transcript shows none (dropped from a long chat's start, or a chat its agent played again with
     * other words): the caller finds its words instead.
     */
    boolean jumpToPrompt(String text, long at, int fromEnd) {
        List<Integer> prompts = new ArrayList<>();
        for (int i = 0; i < flowItems.size(); i++) {
            if (flowItems.get(i) instanceof AdeTranscriptEntry.Prompt) {
                prompts.add(i);
            }
        }
        int found = -1;
        if (at > 0) {
            for (int i : prompts) {
                AdeTranscriptEntry.Prompt p = (AdeTranscriptEntry.Prompt) flowItems.get(i);
                if (p.at == at && samePrompt(p.text, text)) {
                    found = i;
                }
            }
        }
        if (found < 0 && fromEnd >= 0 && fromEnd < prompts.size()) {
            int i = prompts.get(prompts.size() - 1 - fromEnd);
            if (samePrompt(((AdeTranscriptEntry.Prompt) flowItems.get(i)).text, text)) {
                found = i;
            }
        }
        for (int k = 0; found < 0 && k < prompts.size(); k++) {
            if (samePrompt(((AdeTranscriptEntry.Prompt) flowItems.get(prompts.get(k))).text, text)) {
                found = prompts.get(k);
            }
        }
        if (found < 0) {
            return false;
        }
        landOnPrompt(found);
        return true;
    }

    /**
     * Previous Prompt and Next Prompt (docs/ade-history.md): scrolls the prompt card before ({@code down} false) or
     * after the keyboard's place, else the top of the screen, to the top and marks it. False when there is none that
     * way.
     */
    boolean stepPrompt(boolean down) {
        AdeTranscriptEntry at = cursor;
        int from = at instanceof AdeTranscriptEntry.Prompt ? flowItems.indexOf(at) : -1;
        if (from < 0) {
            boolean none = flow.visibleCells().isEmpty();
            // ↓ goes to the first prompt under the screen's top card; ↑ to the last above it.
            from = none ? (down ? -1 : flowItems.size()) : flow.getFirstVisibleIndex();
        }
        for (int i = from + (down ? 1 : -1); i >= 0 && i < flowItems.size(); i += down ? 1 : -1) {
            if (flowItems.get(i) instanceof AdeTranscriptEntry.Prompt) {
                landOnPrompt(i);
                return true;
            }
        }
        return false;
    }

    /** Puts prompt card {@code index} at the top, marked as the keyboard's place; the end is no longer followed. */
    private void landOnPrompt(int index) {
        setFollowing(false);
        flow.showAsFirst(index);
        flow.layout();
        markCursor(flowItems.get(index));
    }

    /**
     * Whether a card's text {@code shown} and a listed prompt's {@code text} are the same prompt: equal, or both long
     * and alike in their first {@link #SAME_PROMPT_CHARS} characters (each side may hold a cut text). Pure.
     */
    static boolean samePrompt(String shown, String text) {
        String a = shown.strip();
        String b = text.strip();
        if (a.equals(b)) {
            return true;
        }
        // Not the same length: the same prompt only when both are long, one of them cut (a card's, or the list's).
        return a.length() >= SAME_PROMPT_CHARS
                && b.length() >= SAME_PROMPT_CHARS
                && a.regionMatches(0, b, 0, SAME_PROMPT_CHARS);
    }

    // --- proposals (docs/ade-side-sessions.md, "Proposals") ---------------------------------------------------

    /** Gives the proposal cards their Start and Dismiss; before they are built. */
    void setProposalActions(AdeProposalCard.@Nullable Actions actions) {
        this.proposalActions = actions;
    }

    AdeProposalCard.@Nullable Actions proposalActions() {
        return proposalActions;
    }

    /** Scrolls proposal {@code id}'s card into view; false when this transcript does not show it. */
    boolean jumpToProposal(String id) {
        AdeTranscriptEntry.ProposalCard card = proposals.get(id);
        int at = card == null ? -1 : flowItems.indexOf(card);
        if (at < 0) {
            return false;
        }
        setFollowing(at == flowItems.size() - 1);
        flow.show(at);
        flow.layout();
        return true;
    }

    /** Folds proposal {@code id}'s card to how it ended, when this transcript shows it. */
    void settleProposal(String id, AdeProposalCard.Outcome outcome) {
        AdeTranscriptEntry.ProposalCard card = proposals.get(id);
        if (card != null) {
            card.settle(outcome);
        }
    }

    /**
     * Drops the oldest entries past the model's own bounds, so the view never holds more than a replay would; the first
     * line then says earlier turns are not shown (C11).
     */
    private void trim() {
        int first = !entries.isEmpty() && entries.getFirst() == earlier ? 1 : 0;
        int drop = 0;
        int size = entries.size() - first;
        // The bound counts the model's entries: a run's "N steps" line, a turn's work line and its footer are the
        // view's bookkeeping, not among them.
        int left = size - viewLines;
        long kept = chars;
        while (size - drop > 1 && (left > TranscriptModel.MAX_ENTRIES || kept > TranscriptModel.MAX_CHARS)) {
            AdeTranscriptEntry gone = entries.get(first + drop);
            kept -= gone.chars();
            if (!viewLine(gone)) {
                left--;
            }
            drop++;
        }
        // An open subagent card's rows go with it: never a step under no card.
        while (drop > 0 && drop < size - 1 && entries.get(first + drop) instanceof AdeTranscriptEntry.RunRow) {
            drop++;
        }
        if (drop == 0) {
            return;
        }
        for (AdeTranscriptEntry gone : entries.subList(first, first + drop)) {
            forget(gone);
        }
        chars = kept;
        boolean runDropped = false;
        for (AdeTranscriptEntry gone : entries.subList(first, first + drop)) {
            runDropped |= gone instanceof AdeTranscriptEntry.Steps || gone instanceof AdeTranscriptEntry.Work;
        }
        entries.remove(first, first + drop);
        if (first == 0) {
            entries.add(0, earlier);
        }
        if (runDropped) {
            flowItems.setPredicate(this::visible); // the steps of a line that went show as if it were open
        }
        textChanged();
    }

    /** Whether the first line says earlier turns are not shown (tests). */
    boolean earlierShown() {
        return !entries.isEmpty() && entries.getFirst() == earlier;
    }

    private void forget(AdeTranscriptEntry gone) {
        built.remove(gone);
        gone.node = null;
        appearing.remove(gone);
        switch (gone) {
            case AdeTranscriptEntry.Tool t -> tools.remove(t.id, t);
            case AdeTranscriptEntry.Permission p -> {
                permissions.remove(p.id, p);
                decisions.remove(p);
            }
            case AdeTranscriptEntry.Summary s -> summaries.remove(s.id, s);
            case AdeTranscriptEntry.PlanWait w -> {
                planWaits.remove(w.id, w);
                decisions.remove(w);
            }
            case AdeTranscriptEntry.PlanText t -> planTexts.remove(t.planId, t);
            case AdeTranscriptEntry.SideNote n -> waitingNotes.remove(n.note.childId(), n);
            case AdeTranscriptEntry.Steps run -> {
                run.dropped = true; // its steps left behind show as in other views
                viewLines--;
            }
            case AdeTranscriptEntry.Work w -> {
                w.dropped = true; // its steps left behind show, as if it were open
                viewLines--;
            }
            case AdeTranscriptEntry.Footer f -> {
                viewLines--;
                if (f == footer) {
                    footer = null;
                    footerHolds = false;
                }
            }
            case AdeTranscriptEntry.Chapter c -> {
                if (chapters.remove(c)) {
                    onChapters.run();
                }
            }
            case AdeTranscriptEntry.ProposalCard p -> proposals.remove(p.proposal.id(), p);
            case AdeTranscriptEntry.Run r -> {
                runs.remove(r.id, r);
                String call = r.run.toolCallId();
                if (call != null) {
                    runsByCall.remove(call, r);
                }
                r.open = false;
                r.rows.clear();
            }
            default -> {}
        }
        if (gone == cursor) {
            cursor = null;
        }
    }

    private void clear() {
        renderThrottle.cancel();
        streamParse.cancel();
        openReply = null;
        openThought = null;
        replay.clear();
        for (AdeTranscriptEntry e : built.keySet()) {
            e.node = null;
        }
        built.clear();
        appearing.clear();
        tools.clear();
        permissions.clear();
        decisions.clear();
        summaries.clear();
        planWaits.clear();
        planTexts.clear();
        waitingNotes.clear();
        sideLinks.clear();
        runs.clear();
        runsByCall.clear();
        proposals.clear();
        boolean hadChapters = !chapters.isEmpty();
        chapters.clear();
        viewLines = 0;
        turnOpen = false;
        turnPrompt = null;
        turnNumber = 0;
        work = null;
        turnReplies.clear();
        pendingSummary = null;
        footer = null;
        footerHolds = false;
        lastActivity = null;
        cursor = null;
        chars = 0;
        title = "";
        setFollowing(true);
        turnStartedAt = 0;
        entries.clear();
        findHit = null;
        textChanged();
        if (hadChapters) {
            onChapters.run();
        }
        dock.refresh();
    }

    /** When something happened: now, or 0 for what a replay shows (it took no time this view saw). */
    private long stamp() {
        return replaying ? 0 : nanoClock.getAsLong();
    }

    // --- what entries need ------------------------------------------------------------------------

    long now() {
        return nanoClock.getAsLong();
    }

    LongSupplier permissionClock() {
        return permissionClock;
    }

    /** What a file link in an entry does: {@link #openLocation}. */
    Consumer<AcpJson.Location> onOpenLocation() {
        return this::openLocation;
    }

    /**
     * Opens a file a link names (C4): its change in the Diff pane when {@link #setOnShowChange} takes it, else, and on
     * Shift+click or Shift+Enter, in the IDE.
     */
    void openLocation(AcpJson.Location location) {
        boolean ide = ideClick;
        ideClick = false;
        java.util.function.Predicate<AcpJson.Location> show = onShowChange;
        if (!ide && show != null && show.test(location)) {
            return;
        }
        onOpenLocation.accept(location);
    }

    /**
     * Sets what a file link tries first (C4): show the file's change, answering whether it did (the Diff pane on that
     * file); one it does not take opens in the IDE. Null: every link opens in the IDE (a closed session's preview).
     */
    void setOnShowChange(java.util.function.@Nullable Predicate<AcpJson.Location> show) {
        this.onShowChange = show;
    }

    private java.util.function.@Nullable Predicate<AcpJson.Location> onShowChange;

    /** The last click on the transcript held Shift (or Shift+Enter pressed a link): its file link opens in the IDE. */
    private boolean ideClick;

    /** A permission card shown here was answered: the model settles it, unless another view answered first. */
    void answered(AdeTranscriptEntry.Permission entry, @Nullable String optionId) {
        model.settlePermission(entry.id, optionId);
    }

    /** The node of {@code entry}, built if none is; the oldest built nodes off screen are let go past the cache. */
    private Node nodeOf(AdeTranscriptEntry entry) {
        boolean fresh = entry.node == null;
        Node node = entry.node(this);
        if (fresh) {
            nodesBuilt++;
            if (node instanceof Region region) {
                // The reading column (P2), at the reading width and the UI zoom in force (P12).
                UiZoom.follow(region, "maxWidth", () -> region.setMaxWidth(columnPx()));
                region.setMinWidth(0);
            }
            if (entry instanceof AdeTranscriptEntry.Reply reply
                    && AdeTranscriptEntry.Reply.content(node) instanceof VBox wrapper) {
                renderReply(reply, wrapper);
            }
        }
        if (fresh && entry == cursor) {
            node.pseudoClassStateChanged(CURSOR, true);
        }
        if (appearing.remove(entry) && fresh) {
            AdeMotion.appear(node, false); // new at the end: a short fade, nothing moved (P11)
        }
        if (entry == findHit && !node.getStyleClass().contains(FIND_HIT)) {
            node.getStyleClass().add(FIND_HIT); // rebuilt since it was found
        }
        built.put(entry, Boolean.TRUE);
        evict(entry);
        return node;
    }

    /** Lets go of the nodes of the entries least recently shown past {@link #NODE_CACHE}, but never {@code shown}'s. */
    private void evict(AdeTranscriptEntry shown) {
        int over = built.size() - NODE_CACHE;
        for (Iterator<AdeTranscriptEntry> it = built.keySet().iterator(); over > 0 && it.hasNext(); ) {
            AdeTranscriptEntry e = it.next();
            Node node = e.node;
            if (e == shown || e.live() || (node != null && node.getParent() != null)) {
                continue; // still changing, or on screen
            }
            e.node = null;
            it.remove();
            over--;
        }
    }

    // --- replies ----------------------------------------------------------------------------------

    /**
     * Renders {@code reply}'s Markdown into {@code wrapper}, its node: parsed off the FX thread, the nodes built on it
     * when the parse lands, if {@code wrapper} still shows the reply. While it streams only the latest parse lands, and
     * after its first whole render only the blocks that can still change are parsed and built again: the settled ones
     * are kept, as the AI Agent panel keeps them ({@link AgentStreamSplit}). A finished reply keeps them too and renders
     * only the rest, unless it holds what a split render cannot show the same way (ADE review 2026-12-10, T3).
     */
    void renderReply(AdeTranscriptEntry.Reply reply, VBox wrapper) {
        String md = reply.markdown();
        boolean math = MathImages.isEnabled();
        javafx.scene.layout.Pane blocks = reply.streamBlocks;
        int from = reply.settledChars;
        int fromLine = reply.settledLines;
        if (reply.open) {
            if (blocks == null) {
                charsParsed += md.length();
                streamParse.submit(() -> parsed(md, math), doc -> {
                    if (reply.open) {
                        land(reply, wrapper, md, doc); // else finished meanwhile: its whole render lands instead
                    }
                });
                return;
            }
            charsParsed += md.length() - from;
            streamParse.submit(
                    () -> {
                        int end = AgentStreamSplit.settledEnd(md, from);
                        return new TailParse(
                                end,
                                fromLine + AgentPanel.newlines(md, from, end),
                                end > from ? parsed(md.substring(from, end), math) : null,
                                end < md.length() ? parsed(md.substring(end), math) : null);
                    },
                    tail -> {
                        if (AdeTranscriptEntry.Reply.content(reply.node) == wrapper
                                && reply.open
                                && reply.streamBlocks == blocks
                                && reply.settledChars == from) {
                            landTail(reply, md, from, tail);
                        }
                    });
            return;
        }
        finalParses++;
        boolean tailOnly = blocks != null && reply.renderedChars >= 0;
        int keep = reply.settledBlocks;
        charsParsed += tailOnly ? md.length() - from : md.length();
        OffFx.then(
                PARSE_SITE,
                () -> tailOnly && !AgentStreamSplit.needsWholeRender(md, from)
                        ? new FinalParse(true, parsed(md.substring(from), math))
                        : new FinalParse(false, parsed(md, math)),
                answer -> {
                    finalParses--;
                    FinalParse parse = answer.value();
                    if (AdeTranscriptEntry.Reply.content(reply.node) != wrapper) {
                        return; // let go meanwhile: its node renders again when it is built
                    }
                    List<Node> tail = parse != null && parse.tailOnly() && blocks != null
                            ? renderBlocks(md.substring(from), parse.doc(), reply.surface, fromLine, false)
                            : null;
                    if (parse == null || !parse.tailOnly()) {
                        // Whole: it never streamed here, or it holds what spans the split.
                        land(reply, wrapper, md, parse == null ? null : parse.doc());
                        return;
                    }
                    if (tail == null || blocks == null) {
                        renderWhole(reply, wrapper, md, math); // the rest is not block-shaped
                        return;
                    }
                    List<Node> children = blocks.getChildren();
                    children.subList(Math.min(keep, children.size()), children.size())
                            .clear();
                    children.addAll(tail);
                    reply.streamBlocks = null;
                    reply.renderedChars = md.length();
                    renders++;
                    if (following) {
                        scrollToEnd();
                    }
                });
    }

    /** A finished reply's parse: of the part past its settled blocks when {@code tailOnly}, else of the whole. */
    private record FinalParse(boolean tailOnly, org.commonmark.node.@Nullable Node doc) {}

    /** A streaming tail parsed off the thread: where the settled part ends, on which line, and the parses each side. */
    private record TailParse(
            int end,
            int endLine,
            org.commonmark.node.@Nullable Node settled,
            org.commonmark.node.@Nullable Node tail) {}

    /** Parses a finished reply whole off the FX thread and lands its render: its kept blocks could not take the rest. */
    private void renderWhole(AdeTranscriptEntry.Reply reply, VBox wrapper, String md, boolean math) {
        finalParses++;
        charsParsed += md.length();
        OffFx.then(PARSE_SITE, () -> parsed(md, math), answer -> {
            finalParses--;
            land(reply, wrapper, md, answer.value());
        });
    }

    /** Renders the streaming reply now, as the throttle does every {@link AgentPanel#RENDER_INTERVAL_MILLIS}. */
    void renderStreaming() {
        AdeTranscriptEntry.Reply reply = openReply;
        if (reply != null && AdeTranscriptEntry.Reply.content(reply.node) instanceof VBox wrapper) {
            renderReply(reply, wrapper);
        }
    }

    /** Puts a whole render of {@code md} in {@code wrapper}; a streaming reply keeps its blocks for the tail renders. */
    private void land(AdeTranscriptEntry.Reply reply, VBox wrapper, String md, org.commonmark.node.@Nullable Node doc) {
        if (AdeTranscriptEntry.Reply.content(reply.node) != wrapper) {
            return; // let go meanwhile: its node renders again when it is built
        }
        Node rendered = rendered(md, doc, reply.surface, 0, reply.open, false);
        wrapper.getChildren().setAll(rendered);
        reply.renderedChars = md.length();
        reply.streamBlocks = reply.open ? blocksOf(rendered) : null;
        reply.settledChars = 0;
        reply.settledLines = 0;
        reply.settledBlocks = 0;
        renders++;
        if (following) {
            scrollToEnd();
        }
    }

    /**
     * Brings a streaming reply up to date from {@code parse} (of {@code md} past {@code from}): the newly settled
     * blocks join the kept ones and the tail is built again. A part that is not block-shaped makes the next render
     * whole.
     */
    private void landTail(AdeTranscriptEntry.Reply reply, String md, int from, TailParse parse) {
        javafx.scene.layout.Pane stream = reply.streamBlocks;
        if (stream == null) {
            return;
        }
        int end = parse.end();
        List<Node> settled = end > from
                ? renderBlocks(md.substring(from, end), parse.settled(), reply.surface, reply.settledLines, true)
                : List.of();
        List<Node> tail = end < md.length()
                ? renderBlocks(md.substring(end), parse.tail(), reply.surface, parse.endLine(), true)
                : List.of();
        if (settled == null || tail == null) {
            reply.streamBlocks = null;
            renderThrottle.request();
            return;
        }
        List<Node> blocks = stream.getChildren();
        int keepFrom = Math.min(reply.settledBlocks, blocks.size());
        List<Node> fresh = new ArrayList<>(settled);
        fresh.addAll(tail);
        // The previous tail goes, but a code block still arriving keeps its node where it is shown: moved, it would
        // cost its whole subtree's CSS again at every render (docs/ade-transcript.md).
        MarkdownRenderer.replaceBlocks(blocks, keepFrom, fresh);
        reply.settledChars = end;
        reply.settledLines = parse.endLine();
        reply.settledBlocks = keepFrom + settled.size();
        reply.renderedChars = md.length();
        renders++;
        tailRenders++;
        if (following) {
            scrollToEnd();
        }
    }

    /**
     * The container holding one node per top-level block of a rendered reply, or null when it is not shaped that way
     * (the plain-text fallback), and so cannot be extended block by block.
     */
    private static javafx.scene.layout.@Nullable Pane blocksOf(Node rendered) {
        if (rendered instanceof StackPane wrap
                && wrap.getChildren().size() == 1
                && wrap.getChildren().getFirst() instanceof VBox blocks
                && blocks.getStyleClass().contains("markdown-preview")) {
            return blocks;
        }
        return null;
    }

    /** The top-level block nodes of {@code md}, detached from their own container; null if not block-shaped. */
    private @Nullable List<Node> renderBlocks(
            String md, org.commonmark.node.@Nullable Node doc, String surface, int firstLine, boolean streaming) {
        javafx.scene.layout.Pane rendered = blocksOf(rendered(md, doc, surface, firstLine, streaming, true));
        if (rendered == null) {
            return null;
        }
        List<Node> blocks = new ArrayList<>(rendered.getChildren().size());
        for (Node block : rendered.getChildren()) {
            blocks.add(MarkdownRenderer.shown(block)); // a code block still arriving stays where it is shown
        }
        rendered.getChildren().clear();
        return blocks;
    }

    /** A parse of {@code md}, or null when the parser threw (the render then falls back to plain text). */
    private static org.commonmark.node.@Nullable Node parsed(String md, boolean math) {
        BlockingSites.enter(PARSE_SITE);
        try {
            org.commonmark.node.Node ast = MarkdownRenderer.parseForRender(md, math);
            MarkdownRenderer.warmMath(ast, null); // its formulas drawn here too, not on the FX thread
            return ast;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * The nodes of a parsed reply, as the AI Agent panel builds them; a plain wrapped label if it cannot be. {@code md}
     * starts on line {@code firstLine} of the reply whose diagrams are keyed by {@code surface}.
     */
    private Node rendered(
            String md,
            org.commonmark.node.@Nullable Node doc,
            String surface,
            int firstLine,
            boolean streaming,
            boolean keepShown) {
        Node rendered;
        try {
            if (doc == null) {
                throw new IllegalStateException("not parsed");
            }
            rendered = MarkdownRenderer.renderDocument(
                    doc,
                    null,
                    onOpenLink,
                    MarkdownRenderer.ImagePolicy.DATA_ONLY,
                    line -> surface + (firstLine + line),
                    streaming,
                    keepShown);
        } catch (RuntimeException ex) {
            Label fallback = new Label(md);
            fallback.setWrapText(true);
            rendered = fallback;
        }
        if (rendered instanceof StackPane wrap && wrap.getChildren().size() == 1) {
            Node column = wrap.getChildren().getFirst();
            StackPane.setAlignment(column, Pos.TOP_LEFT);
            if (column instanceof VBox blocks) {
                // The renderer caps its column at the panel's 860 px; here the entry's reading width does (P12).
                blocks.setMaxWidth(Double.MAX_VALUE);
            }
        }
        return rendered;
    }

    // --- scrolling ----------------------------------------------------------------------------------

    private void scrollToEnd() {
        if (!replaying && !flowItems.isEmpty()) {
            flow.showAsLast(flowItems.size() - 1);
        }
    }

    /** After the user scrolled: the transcript follows its end again only once they are back at it. */
    private void afterUserScroll() {
        Platform.runLater(() -> setFollowing(atEnd()));
    }

    /** Whether the end of the transcript shows. */
    boolean atEnd() {
        if (flowItems.isEmpty() || flow.visibleCells().isEmpty()) {
            return true;
        }
        double bottom = flow.getEstimatedScrollY() + flow.getHeight();
        return flow.getLastVisibleIndex() == flowItems.size() - 1 && bottom >= flow.getTotalHeightEstimate() - 2;
    }

    private void onKey(KeyEvent e) {
        double page = Math.max(UiZoom.px(40), flow.getHeight() * 0.9);
        if ((e.getCode() == KeyCode.UP || e.getCode() == KeyCode.DOWN)
                && e.isAltDown()
                && !e.isShortcutDown()
                && !e.isShiftDown()) {
            moveCursor(e.getCode() == KeyCode.DOWN);
            e.consume();
            return;
        }
        // The terminal's prompt keys (Ctrl+Shift+↑/↓, ⌘↑/↓ on macOS) step through the user's prompts here too.
        boolean mac = KeymapManager.isMac();
        if (com.editora.terminal.TerminalKeys.isPreviousPrompt(e, mac)
                || com.editora.terminal.TerminalKeys.isNextPrompt(e, mac)) {
            stepPrompt(e.getCode() == KeyCode.DOWN);
            e.consume();
            return;
        }
        if (cursor instanceof AdeTranscriptEntry.Run run && runKey(run, e)) {
            e.consume();
            return;
        }
        if (cursor instanceof AdeTranscriptEntry.Work w && workKey(w, e)) {
            e.consume();
            return;
        }
        if (e.getCode() == KeyCode.ESCAPE && cursor != null) {
            markCursor(null);
            e.consume();
            return;
        }
        if (e.getCode() == KeyCode.PAGE_DOWN) {
            flow.scrollYBy(page);
        } else if (e.getCode() == KeyCode.PAGE_UP) {
            flow.scrollYBy(-page);
        } else if (e.getCode() == KeyCode.HOME && e.isShortcutDown() && !flowItems.isEmpty()) {
            flow.showAsFirst(0);
        } else if (e.getCode() == KeyCode.END && e.isShortcutDown()) {
            setFollowing(true);
            scrollToEnd();
            e.consume();
            return;
        } else {
            return;
        }
        e.consume();
        afterUserScroll();
    }

    /**
     * Whether a modifier is held. Control and Command both count on every OS: the shortcut key alone left ⌃↩ on macOS
     * (Control is not the shortcut there) and Meta+Enter elsewhere to open a card.
     */
    private static boolean modified(KeyEvent e) {
        return e.isControlDown() || e.isMetaDown() || e.isAltDown() || e.isShiftDown();
    }

    /**
     * A key on the subagent card the keyboard is on (Alt+↑ and Alt+↓ move it there): Enter or Space opens or folds it,
     * Right opens it, Left folds it, as on a sidebar heading. False for any other key.
     */
    private boolean runKey(AdeTranscriptEntry.Run run, KeyEvent e) {
        if (modified(e)) {
            return false;
        }
        boolean toggle = switch (e.getCode()) {
            case ENTER, SPACE -> true;
            case RIGHT -> !run.open;
            case LEFT -> run.open;
            default -> false;
        };
        if (!toggle && e.getCode() != KeyCode.RIGHT && e.getCode() != KeyCode.LEFT) {
            return false;
        }
        if (toggle) {
            toggleRun(run);
        }
        return true;
    }

    /**
     * A key on the work line the keyboard is on (Alt+↑ and Alt+↓ move it there): Enter or Space opens or folds the
     * turn's work, Right opens it, Left folds it, as on a subagent card. False for any other key.
     */
    private boolean workKey(AdeTranscriptEntry.Work w, KeyEvent e) {
        if (modified(e)) {
            return false;
        }
        boolean toggle = switch (e.getCode()) {
            case ENTER, SPACE -> true;
            case RIGHT -> !w.open;
            case LEFT -> w.open;
            default -> false;
        };
        if (!toggle && e.getCode() != KeyCode.RIGHT && e.getCode() != KeyCode.LEFT) {
            return false;
        }
        if (toggle) {
            toggleWork(w);
        }
        return true;
    }

    // --- find ---------------------------------------------------------------------------------------

    /** The style class of the entry holding the match found. */
    static final String FIND_HIT = "ade-find-hit";

    /** Opens the find bar over the transcript, or steps to the next match when it is open. */
    void openFind() {
        findBar.openOrNext(null);
    }

    /** Opens the find bar with {@code query} and finds its first match (Search Sessions chose this chat). */
    void find(String query) {
        if (findBar.isShowing()) {
            findBar.close();
        }
        findBar.open(query);
    }

    /** The transcript it shows. */
    TranscriptModel model() {
        return model;
    }

    /** The find bar (tests). */
    ConsoleFindBar findBar() {
        return findBar;
    }

    /** The entry holding the match found last (tests). */
    @Nullable
    AdeTranscriptEntry findHit() {
        return findHit;
    }

    private void textChanged() {
        Runnable changed = findTextChanged;
        if (changed != null) {
            changed.run();
        }
    }

    /** Marks {@code entry}, the one holding the match found, and takes the mark off the one before. */
    private void markFound(@Nullable AdeTranscriptEntry entry) {
        AdeTranscriptEntry before = findHit;
        if (before != null && before.node != null) {
            before.node.getStyleClass().remove(FIND_HIT);
        }
        findHit = entry;
        if (entry != null && entry.node != null && !entry.node.getStyleClass().contains(FIND_HIT)) {
            entry.node.getStyleClass().add(FIND_HIT);
        }
    }

    /**
     * The transcript's text as the find bar reads it: each entry's text (a prompt, a reply's Markdown, a thought, a
     * tool call's title, a line, a failure), one after another with a blank line between. A match selects its entry:
     * it is scrolled into view and marked.
     */
    private final class FindTarget implements ConsoleFindBar.Target {
        /** The entries {@link #text} read, and where each one's text starts in it. */
        private List<AdeTranscriptEntry> read = List.of();

        private int[] starts = new int[0];
        private int selection;

        @Override
        public String text() {
            StringBuilder sb = new StringBuilder();
            List<AdeTranscriptEntry> shown = new ArrayList<>(entries.size());
            int[] at = new int[entries.size()];
            for (AdeTranscriptEntry e : entries) {
                String t = e.copyText();
                if (t == null || t.isEmpty()) {
                    continue;
                }
                if (!sb.isEmpty()) {
                    sb.append("\n\n");
                }
                at[shown.size()] = sb.length();
                shown.add(e);
                sb.append(t);
            }
            read = shown;
            starts = java.util.Arrays.copyOf(at, shown.size());
            return sb.toString();
        }

        @Override
        public Object source() {
            return AdeTranscript.this;
        }

        @Override
        public int selectionStart() {
            return selection;
        }

        @Override
        public void select(int start, int end) {
            selection = start;
            int i = java.util.Arrays.binarySearch(starts, start);
            int index = i >= 0 ? i : -i - 2;
            if (index < 0 || index >= read.size()) {
                return;
            }
            AdeTranscriptEntry entry = read.get(index);
            AdeTranscriptEntry.Work w = entry.work;
            if (w != null && !w.open && !visible(entry)) {
                toggleWork(w); // a step folded under its turn's work line: the work opens to show it
            }
            AdeTranscriptEntry.Steps run = entry.steps;
            if (run != null && !visible(entry) && entries.contains(run)) {
                toggleSteps(run); // a step folded away in the Summary view: its run opens to show it
            }
            int row = flowItems.indexOf(entry);
            if (row < 0) {
                return; // trimmed meanwhile
            }
            setFollowing(row == flowItems.size() - 1);
            flow.show(row);
            flow.layout();
            markFound(entry);
        }

        @Override
        public void focus() {
            markFound(null);
            scroll.requestFocus();
        }

        @Override
        public Runnable watch(Consumer<int @Nullable []> changed) {
            Runnable told = () -> changed.accept(null);
            findTextChanged = told;
            return () -> {
                if (findTextChanged == told) {
                    findTextChanged = null;
                }
                markFound(null);
            };
        }
    }

    // --- permissions --------------------------------------------------------------------------------

    /**
     * Answers the oldest request still waiting with its first option of {@code kind} ({@code allow_once},
     * {@code allow_always}, {@code reject_once}): what the permission commands do. False when none waits, it has no
     * such option, or its card was shown too recently for an answer to count.
     */
    public boolean answerPermission(String kind) {
        List<AdeTranscriptEntry.Permission> order = new ArrayList<>(permissions.size());
        if (dock.shown() instanceof AdeTranscriptEntry.Permission docked) {
            order.add(docked); // the one the dock shows first: the request the user looks at (P3)
        }
        order.addAll(permissions.values());
        for (AdeTranscriptEntry.Permission entry : order) {
            if (entry.settled || (entry.request.isQuestion() && !"reject_once".equals(kind))) {
                continue; // a question is answered on its card; a reject declines it
            }
            if (entry.card instanceof AgentPermissionCard card) {
                return card.answer(kind);
            }
            if (permissionClock.getAsLong() - entry.seenAt <= AgentCoordinator.PERMISSION_GRACE_NANOS) {
                return false; // no card yet, but the same grace period as a card's (ADE review 2026-12, L6)
            }
            AcpJson.PermissionOption option = AgentPermissionCard.optionOf(entry.request.options(), kind);
            if (option == null && "reject_once".equals(kind)) {
                // never the agent's standing reject: a deny is remembered only when the user picks it
                return model.settlePermission(entry.id, null);
            }
            return option != null && model.settlePermission(entry.id, option.optionId());
        }
        return false;
    }

    /**
     * The decisions still waiting, oldest first (the decision dock's): permission requests, questions and plan requests
     * not answered, and the plan that waits after a turn that ended in plan mode.
     */
    List<AdeTranscriptEntry> waitingDecisions() {
        List<AdeTranscriptEntry> out = new ArrayList<>();
        long planId = cards.waitingId();
        for (AdeTranscriptEntry e : decisions) {
            boolean waits = switch (e) {
                case AdeTranscriptEntry.Permission p -> !p.settled;
                case AdeTranscriptEntry.PlanWait w -> !w.answered && w.id == planId;
                default -> false;
            };
            if (waits) {
                out.add(e);
            }
        }
        return out;
    }

    /** The decision dock over the composer (P3), which the window puts in the side's composer. */
    AdeDecisionDock dock() {
        return dock;
    }

    /** Who asks {@code decision}, when not the chat's own agent: the subagent's title; null for the agent itself. */
    @Nullable
    String askedBy(AdeTranscriptEntry decision) {
        if (decision instanceof AdeTranscriptEntry.Permission p && p.request.sessionId() != null) {
            AdeTranscriptEntry.Run run = runs.get(p.request.sessionId());
            if (run != null) {
                String title = run.run.title().isBlank() ? run.run.description() : run.run.title();
                return title.isBlank() ? null : title;
            }
        }
        return null;
    }

    /**
     * A question was declined with {@code reply} typed in the composer (P3): the reply goes to the agent as the next
     * prompt, once the turn that asked has ended.
     */
    void repliedInsteadOfAnswering(String reply) {
        planHost.sendAfterTurn(tr("ade.dock.questionReplyPrompt", reply));
    }

    /** Whether a request shown here waits for an answer. */
    public boolean permissionPending() {
        return permissions.values().stream().anyMatch(p -> !p.settled);
    }

    // --- state and tests ----------------------------------------------------------------------------

    /** The chat's title, "" for none yet. */
    public String title() {
        return title;
    }

    /** Whether a turn works. */
    public boolean busy() {
        return busy;
    }

    /**
     * The entries it shows, oldest first, without the Summary view's "N steps" lines, which are bookkeeping in the
     * other views (tests; {@link #shownEntries} is what the flow shows).
     */
    List<AdeTranscriptEntry> entries() {
        return entries.stream().filter(e -> !viewLine(e)).toList();
    }

    /** The node showing {@code entry}, built if none is (tests). */
    Node nodeFor(AdeTranscriptEntry entry) {
        return nodeOf(entry);
    }

    /** Characters its entries hold (tests). */
    long chars() {
        return chars;
    }

    /** Nodes built so far (tests: a long transcript builds few). */
    int nodesBuilt() {
        return nodesBuilt;
    }

    /** Entries holding a built node now (tests). */
    int nodesHeld() {
        return built.size();
    }

    /** Markdown renders landed (tests). */
    int renders() {
        return renders;
    }

    /** Streaming renders that rebuilt only a reply's tail (tests). */
    int tailRenders() {
        return tailRenders;
    }

    /** Characters the reply renders have parsed so far (tests: a long stream parses about its length, not n²). */
    long charsParsed() {
        return charsParsed;
    }

    /** Whether a reply's render is still out (tests wait for it). */
    boolean rendering() {
        return finalParses > 0 || streamParse.pending();
    }

    /** Whether it follows its end (tests). */
    boolean following() {
        return following;
    }

    /** The turn's task list and wrap-up card. */
    AdeTurnCards turnCards() {
        return cards;
    }

    /** Sets what runs when what the window's card commands can act on changed (the menu bar's rows, KBD-04). */
    void setOnAvailabilityChanged(Runnable changed) {
        this.onAvailability = changed;
        told = null;
    }

    /** Tells {@link #onAvailability} when what the card commands can act on changed; a few times per turn. */
    private void availabilityChanged() {
        Availability now =
                new Availability(cards.planWaits(), cards.turnActions() != null, cards.recapButtons(), canRetry());
        if (!now.equals(told)) {
            told = now;
            onAvailability.run();
        }
    }

    /** Whether the last turn failed and its Retry can still run: what the Retry command acts on (KBD-01). */
    boolean canRetry() {
        AdeTranscriptEntry.Failure f = retryable;
        return f != null && f.canRetry();
    }

    /** Retries the last turn, as its failure card's Retry does; false when there is nothing to retry. */
    boolean retry() {
        AdeTranscriptEntry.Failure f = retryable;
        boolean ran = f != null && f.retry();
        availabilityChanged();
        return ran;
    }

    /** Whether the latest turn's footer is the transcript's last entry (tests). */
    boolean footerLast() {
        AdeTranscriptEntry.Footer f = footer;
        return f != null && !entries.isEmpty() && entries.getLast() == f;
    }

    /** The focus stop its keys are heard on (tests). */
    javafx.scene.Node scrollPane() {
        return scroll;
    }

    VirtualFlow<AdeTranscriptEntry, EntryCell> flow() {
        return flow;
    }

    boolean busyShown() {
        return busyRow.isVisible();
    }

    void setNanoClock(LongSupplier clock) {
        this.nanoClock = clock;
    }

    void setPermissionClock(LongSupplier clock) {
        this.permissionClock = clock;
    }

    /** A cell of the flow: a holder for its entry's node, which outlives it in the cache. */
    final class EntryCell implements Cell<AdeTranscriptEntry, StackPane> {

        private final StackPane holder = new StackPane();

        EntryCell(AdeTranscriptEntry entry) {
            holder.getStyleClass().add("ade-entry");
            holder.setAlignment(Pos.TOP_CENTER);
            holder.setMinWidth(0); // the flow's width, however wide a card would like to be
            holder.getChildren().add(nodeOf(entry));
        }

        @Override
        public StackPane getNode() {
            return holder;
        }

        @Override
        public void dispose() {
            holder.getChildren().clear(); // the entry keeps its node for a while (the cache)
        }
    }
}
