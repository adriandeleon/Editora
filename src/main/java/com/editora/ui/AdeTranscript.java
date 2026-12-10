package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
import javafx.scene.layout.HBox;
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

    private final TranscriptModel model;
    private final Consumer<AcpJson.Location> onOpenLocation;
    private @Nullable Consumer<String> onOpenLink;
    private LongSupplier nanoClock = System::nanoTime;
    private LongSupplier permissionClock = System::nanoTime;

    private final ObservableList<AdeTranscriptEntry> entries = FXCollections.observableArrayList();
    private final VirtualFlow<AdeTranscriptEntry, EntryCell> flow;
    private final VirtualizedScrollPane<VirtualFlow<AdeTranscriptEntry, EntryCell>> scroll;
    private final AdeTurnCards cards;
    private final AdeTranscriptEntry.WrapUp wrapUp;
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
    private final HBox busyRow;
    private final VBox emptyState;

    /** While a view attaches, the entries replayed to it, added to the flow at once when the replay ends. */
    private final List<AdeTranscriptEntry> replay = new ArrayList<>();

    private boolean replaying;
    private boolean attached;

    private final Map<String, AdeTranscriptEntry.Tool> tools = new HashMap<>();
    private final Map<Long, AdeTranscriptEntry.Permission> permissions = new LinkedHashMap<>();
    private final Map<Long, AdeTranscriptEntry.Summary> summaries = new HashMap<>();
    private final Map<Long, AdeTranscriptEntry.PlanWait> planWaits = new HashMap<>();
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

    private int surfaces;
    private int nodesBuilt;
    private int renders;
    private int finalParses;

    private final FxThrottle renderThrottle =
            new FxThrottle(AgentPanel.RENDER_INTERVAL_MILLIS, false, this::renderStreaming);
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

        flow = VirtualFlow.createVertical(entries, EntryCell::new);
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
        Label emptyLead = new Label(tr("agent.empty.lead"));
        emptyLead.getStyleClass().add("ade-empty-lead");
        emptyLead.setWrapText(true);
        emptyState = UiZoom.spacing(new VBox(emptyTitle, emptyLead), 6);
        emptyState.getStyleClass().add("ade-empty");
        emptyState.setAlignment(Pos.CENTER);
        emptyState.setMouseTransparent(true);
        UiZoom.maxWidth(emptyState, 420);
        emptyState.visibleProperty().bind(Bindings.isEmpty(entries));
        StackPane body = new StackPane(scroll, emptyState);
        VBox.setVgrow(body, Priority.ALWAYS);

        ProgressIndicator spinner = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
        spinner.getStyleClass().add("ade-busy-spinner");
        UiZoom.prefSize(spinner, 14, 14);
        spinner.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        Label working = new Label(tr("agent.running"));
        working.getStyleClass().add("ade-busy-text");
        busyRow = UiZoom.spacing(new HBox(spinner, working), 6);
        busyRow.getStyleClass().add("ade-busy");
        busyRow.setAlignment(Pos.CENTER_LEFT);
        showBusy(false);

        cards = new AdeTurnCards(model, () -> planHost, () -> permissionClock.getAsLong(), onOpenLocation);
        cards.setOnLink(link -> {
            Consumer<String> open = onOpenLink;
            if (open != null) {
                open.accept(link);
            }
        });
        wrapUp = new AdeTranscriptEntry.WrapUp(cards);
        cards.setOnWrapUp(this::placeWrapUp);
        cards.setOnChange(this::availabilityChanged);
        getChildren().addAll(cards.taskCard(), body, busyRow);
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

    /** What Rewind to here on a prompt does, or null for none. */
    @Nullable
    IntConsumer onRewind() {
        return onRewind;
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
                if (entries.get(i) instanceof AdeTranscriptEntry.Prompt) {
                    at = i;
                    break;
                }
            }
        }
        if (at < 0) {
            for (int i = entries.size() - 1; i >= 0; i--) {
                if (entries.get(i) instanceof AdeTranscriptEntry.Prompt) {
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
        AdeTranscriptEntry.Prompt prompt = (AdeTranscriptEntry.Prompt) entries.get(at);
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

    /** Sets what a link in a reply, or in a plan, does when clicked. */
    public void setOnOpenLink(Consumer<String> onOpenLink) {
        this.onOpenLink = onOpenLink;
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
        int from = at == null ? -1 : entries.indexOf(at);
        if (from < 0) {
            // From the screen: ↓ starts at its top card, ↑ at its bottom one.
            boolean none = flow.visibleCells().isEmpty();
            from = down
                    ? (none ? -1 : flow.getFirstVisibleIndex() - 1)
                    : (none ? entries.size() : flow.getLastVisibleIndex() + 1);
        }
        for (int i = from + (down ? 1 : -1); i >= 0 && i < entries.size(); i += down ? 1 : -1) {
            AdeTranscriptEntry e = entries.get(i);
            if (e instanceof AdeTranscriptEntry.Prompt || e.copyText() != null) {
                markCursor(e);
                flow.show(i);
                following = false;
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
        int index = at == null ? -1 : entries.indexOf(at);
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
            replaying = false;
            entries.addAll(replay);
            replay.clear();
            trim();
            scrollToEnd();
        }
    }

    /** Stops showing the model; what it shows stays. */
    public void detach() {
        model.detach(this);
        attached = false;
    }

    @Override
    public void apply(TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.UserPrompt p -> {
                closeOpen();
                add(new AdeTranscriptEntry.Prompt(p.text(), p.context(), p.turn()));
                retryable = null;
                cards.turnStarted(); // a plan, and a wrap-up, are their turn's
                following = true;
                scrollToEnd();
            }
            case TranscriptEvent.AgentText t -> {
                if (!t.text().isEmpty()) {
                    appendReply(t.text());
                }
            }
            case TranscriptEvent.Thought t -> {
                if (!t.text().isEmpty()) {
                    appendThought(t.text());
                }
            }
            case TranscriptEvent.ToolCall c -> toolCall(c.call());
            case TranscriptEvent.ToolLine l -> {
                closeOpen();
                add(new AdeTranscriptEntry.Line(l.command(), true));
            }
            case TranscriptEvent.Line l -> {
                closeOpen();
                add(new AdeTranscriptEntry.Line(l.text(), false));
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
                cards.permission(p.id(), p.request()); // first: a plan's entry shows the card made for it
                add(entry);
                scrollToEnd(); // a request is seen
            }
            case TranscriptEvent.PermissionSettled s -> {
                AdeTranscriptEntry.Permission entry = permissions.get(s.id());
                if (entry != null) {
                    entry.settle(s.optionId());
                }
                cards.permissionSettled(s.id(), s.optionId());
            }
            case TranscriptEvent.PlanWait w -> {
                closeOpen();
                cards.planWaited(w); // first: its entry shows the card made for it
                AdeTranscriptEntry.PlanWait entry = new AdeTranscriptEntry.PlanWait(w.id(), w.text());
                planWaits.put(w.id(), entry);
                add(entry);
                scrollToEnd(); // a plan waiting for you is seen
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
            }
            case TranscriptEvent.TurnSummary s -> {
                closeOpen();
                AdeTranscriptEntry.Summary entry = new AdeTranscriptEntry.Summary(s.id(), s.fileCount(), s.actions());
                summaries.put(s.id(), entry);
                add(entry);
                cards.summary(s.id(), s.fileCount(), s.actions());
            }
            case TranscriptEvent.TurnFiles f -> {
                AdeTranscriptEntry.Summary entry = summaries.get(f.summaryId());
                if (entry != null) {
                    entry.files(f.files());
                }
                cards.files(f.summaryId(), f.files());
            }
            case TranscriptEvent.Rewound r -> {
                closeOpen();
                markRewound(r.fromTurn(), r.toTurn());
                add(new AdeTranscriptEntry.Line(r.note(), false));
            }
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

    private void appendReply(String chunk) {
        AdeTranscriptEntry.Reply reply = openReply;
        if (reply == null) {
            closeOpen();
            reply = new AdeTranscriptEntry.Reply("ade-" + (++surfaces) + ":");
            openReply = reply;
            add(reply);
        }
        int before = reply.chars();
        reply.append(chunk);
        chars += reply.chars() - before;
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
        }
        int room = AgentPanel.MAX_ENTRY_CHARS - thought.text.length();
        String kept = chunk.length() > room ? chunk.substring(0, Math.max(0, room)) : chunk;
        thought.text.append(kept);
        chars += kept.length();
        if (thought.node instanceof AgentThoughtBlock block) {
            block.append(kept);
        }
        if (!replaying) {
            trim();
        }
    }

    private void toolCall(AcpJson.ToolCall call) {
        AdeTranscriptEntry.Tool tool = tools.get(call.id());
        if (tool == null) {
            closeOpen();
            tool = new AdeTranscriptEntry.Tool(call.id(), stamp());
            tools.put(call.id(), tool);
            tool.update(call, stamp());
            add(tool);
            return;
        }
        int before = tool.chars();
        tool.update(call, stamp());
        chars += tool.chars() - before;
    }

    private void setBusy(boolean on) {
        busy = on;
        showBusy(on);
        if (!on) {
            closeOpen();
            for (AdeTranscriptEntry.Tool tool : tools.values()) {
                if (tool.live()) {
                    tool.abandon(); // the turn is over: a call it never finished is not running any more
                }
            }
        }
        cards.setBusy(on);
    }

    private void showBusy(boolean on) {
        busyRow.setVisible(on);
        busyRow.setManaged(on);
    }

    /** Ends the reply and the thought still growing: the next chunk starts a new one. */
    private void closeOpen() {
        AdeTranscriptEntry.Reply reply = openReply;
        if (reply != null) {
            openReply = null;
            reply.open = false;
            renderThrottle.cancel();
            streamParse.cancel();
            if (reply.node instanceof VBox wrapper) {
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
        if (entry != wrapUp && !shown.isEmpty() && shown.getLast() == wrapUp) {
            // The wrap-up card ends the transcript: a line that comes after the turn (its summary, a rewind) goes
            // above.
            shown.add(shown.size() - 1, entry);
        } else {
            shown.add(entry);
        }
        if (replaying) {
            return;
        }
        trim();
        if (following) {
            scrollToEnd();
        }
    }

    /** Shows the wrap-up card as the last entry while the turn that ended has one, and takes it away when it goes. */
    private void placeWrapUp() {
        List<AdeTranscriptEntry> shown = replaying ? replay : entries;
        boolean there = shown.contains(wrapUp);
        if (cards.wrapUpShown()) {
            if (!there) {
                add(wrapUp);
            }
        } else if (there) {
            shown.remove(wrapUp);
        }
    }

    /** Drops the oldest entries past the model's own bounds, so the view never holds more than a replay would. */
    private void trim() {
        int drop = 0;
        int size = entries.size();
        long kept = chars;
        while (size - drop > 1 && (size - drop > TranscriptModel.MAX_ENTRIES || kept > TranscriptModel.MAX_CHARS)) {
            kept -= entries.get(drop).chars();
            drop++;
        }
        if (drop == 0) {
            return;
        }
        for (AdeTranscriptEntry gone : entries.subList(0, drop)) {
            forget(gone);
        }
        chars = kept;
        entries.remove(0, drop);
    }

    private void forget(AdeTranscriptEntry gone) {
        built.remove(gone);
        gone.node = null;
        switch (gone) {
            case AdeTranscriptEntry.Tool t -> tools.remove(t.id, t);
            case AdeTranscriptEntry.Permission p -> permissions.remove(p.id, p);
            case AdeTranscriptEntry.Summary s -> summaries.remove(s.id, s);
            case AdeTranscriptEntry.PlanWait w -> planWaits.remove(w.id, w);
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
        tools.clear();
        permissions.clear();
        summaries.clear();
        planWaits.clear();
        cursor = null;
        chars = 0;
        title = "";
        following = true;
        entries.clear();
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

    Consumer<AcpJson.Location> onOpenLocation() {
        return onOpenLocation;
    }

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
                UiZoom.maxWidth(region, AgentPanel.COLUMN_WIDTH);
                region.setMinWidth(0);
            }
            if (entry instanceof AdeTranscriptEntry.Reply reply && node instanceof VBox wrapper) {
                renderReply(reply, wrapper);
            }
        }
        if (fresh && entry == cursor) {
            node.pseudoClassStateChanged(CURSOR, true);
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
     * when the parse lands, if {@code wrapper} still shows the reply. While it streams only the latest parse lands.
     */
    void renderReply(AdeTranscriptEntry.Reply reply, VBox wrapper) {
        String md = reply.markdown();
        boolean math = MathImages.isEnabled();
        if (reply.open) {
            streamParse.submit(() -> parsed(md, math), doc -> land(reply, wrapper, md, doc, true));
            return;
        }
        finalParses++;
        OffFx.then(PARSE_SITE, () -> parsed(md, math), answer -> {
            finalParses--;
            land(reply, wrapper, md, answer.value(), false);
        });
    }

    private void renderStreaming() {
        AdeTranscriptEntry.Reply reply = openReply;
        if (reply != null && reply.node instanceof VBox wrapper) {
            renderReply(reply, wrapper);
        }
    }

    private void land(
            AdeTranscriptEntry.Reply reply,
            VBox wrapper,
            String md,
            org.commonmark.node.@Nullable Node doc,
            boolean streaming) {
        if (reply.node != wrapper || (streaming && !reply.open)) {
            return; // let go meanwhile, or finished: its whole render lands instead
        }
        wrapper.getChildren().setAll(rendered(md, doc, reply.surface, streaming));
        reply.rendered = md;
        renders++;
        if (following) {
            scrollToEnd();
        }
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

    /** The nodes of a parsed reply, as the AI Agent panel builds them; a plain wrapped label if it cannot be. */
    private Node rendered(String md, org.commonmark.node.@Nullable Node doc, String surface, boolean streaming) {
        Node rendered;
        try {
            if (doc == null) {
                throw new IllegalStateException("not parsed");
            }
            rendered = MarkdownRenderer.renderDocument(
                    doc, null, onOpenLink, MarkdownRenderer.ImagePolicy.DATA_ONLY, line -> surface + line, streaming);
        } catch (RuntimeException ex) {
            Label fallback = new Label(md);
            fallback.setWrapText(true);
            rendered = fallback;
        }
        if (rendered instanceof StackPane wrap && wrap.getChildren().size() == 1) {
            StackPane.setAlignment(wrap.getChildren().getFirst(), Pos.TOP_LEFT);
        }
        return rendered;
    }

    // --- scrolling ----------------------------------------------------------------------------------

    private void scrollToEnd() {
        if (!replaying && !entries.isEmpty()) {
            flow.showAsLast(entries.size() - 1);
        }
    }

    /** After the user scrolled: the transcript follows its end again only once they are back at it. */
    private void afterUserScroll() {
        Platform.runLater(() -> following = atEnd());
    }

    /** Whether the end of the transcript shows. */
    boolean atEnd() {
        if (entries.isEmpty() || flow.visibleCells().isEmpty()) {
            return true;
        }
        double bottom = flow.getEstimatedScrollY() + flow.getHeight();
        return flow.getLastVisibleIndex() == entries.size() - 1 && bottom >= flow.getTotalHeightEstimate() - 2;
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
        if (e.getCode() == KeyCode.ESCAPE && cursor != null) {
            markCursor(null);
            e.consume();
            return;
        }
        if (e.getCode() == KeyCode.PAGE_DOWN) {
            flow.scrollYBy(page);
        } else if (e.getCode() == KeyCode.PAGE_UP) {
            flow.scrollYBy(-page);
        } else if (e.getCode() == KeyCode.HOME && e.isShortcutDown() && !entries.isEmpty()) {
            flow.showAsFirst(0);
        } else if (e.getCode() == KeyCode.END && e.isShortcutDown()) {
            following = true;
            scrollToEnd();
            e.consume();
            return;
        } else {
            return;
        }
        e.consume();
        afterUserScroll();
    }

    // --- permissions --------------------------------------------------------------------------------

    /**
     * Answers the oldest request still waiting with its first option of {@code kind} ({@code allow_once},
     * {@code allow_always}, {@code reject_once}): what the permission commands do. False when none waits, it has no
     * such option, or its card was shown too recently for an answer to count.
     */
    public boolean answerPermission(String kind) {
        for (AdeTranscriptEntry.Permission entry : permissions.values()) {
            if (entry.settled) {
                continue;
            }
            if (entry.node instanceof AgentPermissionCard card) {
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

    /** The entries it shows, oldest first (tests). */
    List<AdeTranscriptEntry> entries() {
        return List.copyOf(entries);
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

    /** Whether the wrap-up card is the transcript's last entry (tests). */
    boolean wrapUpLast() {
        return !entries.isEmpty() && entries.getLast() == wrapUp;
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
