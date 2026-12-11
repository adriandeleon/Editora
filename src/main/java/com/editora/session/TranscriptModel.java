package com.editora.session;

import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.editora.agent.AcpJson;
import org.jspecify.annotations.Nullable;

/**
 * What one chat has shown, apart from any window: its entries in order and its current state (see
 * {@link TranscriptEvent}). Views attach to it; each is given what was shown before it came, then every event as it
 * happens. So one chat can be open in two places (the IDE's AI Agent panel and the ADE window) and both stay in step.
 *
 * <p>A permission request is the session's, not a view's: every view shows it, the first answer from any of them
 * settles it ({@link #settlePermission}), and the others are told it was answered.
 *
 * <p>The plan is state (only the latest matters to a view), but the model also keeps each turn's last plan, oldest
 * first ({@link #plans()}), for the ADE's Tasks pane (docs/ade-side-panes.md).
 *
 * <p>Confined to one thread (the FX thread in the app), like the views it feeds. Memory is bounded: past
 * {@link #MAX_CHARS} characters the oldest entries are no longer replayed to a view that attaches later, and past
 * {@link #MAX_PLANS} turns the oldest plan is dropped.
 */
public final class TranscriptModel {

    /**
     * One turn's task list: the plan as the agent last sent it in turn {@code turn}, when its first version arrived and
     * when it last changed.
     */
    public record PlanRun(int turn, Instant arrived, Instant updated, List<AcpJson.PlanEntry> entries) {
        public PlanRun {
            entries = List.copyOf(entries);
        }

        /** Tasks done. */
        public int done() {
            int n = 0;
            for (AcpJson.PlanEntry e : entries) {
                if ("completed".equals(e.status())) {
                    n++;
                }
            }
            return n;
        }
    }

    /** Turns whose plans are kept, newest; older ones are dropped. */
    public static final int MAX_PLANS = 100;

    /** Characters of entries kept for replay; the AI Agent panel keeps as many on screen. */
    public static final int MAX_CHARS = 1_000_000;

    /** Entries kept for replay at most, however short. */
    public static final int MAX_ENTRIES = 20_000;

    private final Deque<TranscriptEvent> entries = new ArrayDeque<>();
    private long entryChars;
    /**
     * Each kept tool call's state, by call id: its updates merged ({@link TranscriptEvent.ToolCall#merged}), kept
     * once rather than as every update in turn, with its output counted toward the bound (ADE review 2026-12-10, T4).
     * The entries hold the call's first event, where it was shown; a replay gives this merged state in its place.
     */
    private final Map<String, Call> calls = new java.util.HashMap<>();

    /** A kept tool call: the event that holds its place in the entries, and its state now. */
    private static final class Call {
        final TranscriptEvent.ToolCall first;
        TranscriptEvent.ToolCall now;

        Call(TranscriptEvent.ToolCall first) {
            this.first = first;
            this.now = first;
        }
    }

    private final Map<Class<? extends TranscriptEvent>, TranscriptEvent> state = new LinkedHashMap<>();
    private final List<TranscriptView> views = new ArrayList<>();
    /** Permission requests not answered yet, oldest first, with who waits for the answer. */
    private final Map<Long, Consumer<@Nullable String>> pending = new LinkedHashMap<>();

    private long nextId = 1;

    private final InstantSource clock;
    /** Each turn's last plan, oldest first; at most {@link #MAX_PLANS}. */
    private final Deque<PlanRun> plans = new ArrayDeque<>();
    /** Prompts seen: the turn a plan belongs to. */
    private int turn;

    /** The {@link TranscriptEvent.PlanWait} not answered yet, by its id; -1 for none. */
    private long waitingPlan = -1;
    /** The last plan answered, by its id: the first answer wins. */
    private long answeredPlan = -1;
    /** The turn whose plan was answered last: a turn with an answered plan waits for no other. */
    private int answeredPlanTurn = -1;
    /** The turn that failed last: it has no plan to approve. */
    private int failedTurn = -1;

    /** A model whose plans are timed by the system clock. */
    public TranscriptModel() {
        this(InstantSource.system());
    }

    /** A model whose plans are timed by {@code clock} (tests). */
    public TranscriptModel(InstantSource clock) {
        this.clock = clock;
    }

    /**
     * The whole text of the last entry while reply or thought chunks are still joining it (null otherwise): appended
     * to, not copied per chunk, and written back into the entry when something reads the entries or another entry
     * follows.
     */
    private @Nullable StringBuilder tail;

    /**
     * Adds {@code view}: it is given the entries kept so far, then the current state, then every event from now on.
     */
    public void attach(TranscriptView view) {
        settleTail();
        for (TranscriptEvent e : entries) {
            view.apply(resolved(e));
        }
        for (TranscriptEvent e : state.values()) {
            view.apply(e);
        }
        views.add(view);
    }

    /** Removes {@code view}; it is told nothing more. */
    public void detach(TranscriptView view) {
        views.remove(view);
    }

    /** The views attached now (tests). */
    public int viewCount() {
        return views.size();
    }

    /**
     * Shows {@code event}: an entry is added to the transcript (a reply or thought chunk joins the one before it),
     * state replaces what was shown. Use {@link #askPermission}, {@link #settlePermission}, {@link #turnSummary}
     * and {@link #clear} for those; they keep the model's own books.
     */
    public void add(TranscriptEvent event) {
        if (event instanceof TranscriptEvent.Cleared) {
            clear();
            return;
        }
        if (event instanceof TranscriptEvent.Permission
                || event instanceof TranscriptEvent.PermissionSettled
                || event instanceof TranscriptEvent.TurnSummary
                || event instanceof TranscriptEvent.PlanWait
                || event instanceof TranscriptEvent.PlanAnswered) {
            throw new IllegalArgumentException(
                    "use the model's own method for " + event.getClass().getSimpleName());
        }
        TranscriptEvent shown = event;
        if (event instanceof TranscriptEvent.UserPrompt prompt) {
            // A plan is its turn's: views drop the last one as a prompt starts the next turn, and so does the replay.
            state.remove(TranscriptEvent.Plan.class);
            turn++;
            shown = prompt.numbered(turn); // the turn it starts names it to Rewind to here
            waitingPlan = -1; // a prompt answers a waiting plan in its own words
        } else if (event instanceof TranscriptEvent.Failure) {
            waitingPlan = -1; // a failed turn has no plan to approve (review round 2, A3)
            failedTurn = turn;
        }
        if (shown.isState()) {
            state.put(shown.getClass(), shown);
        } else {
            keep(shown);
        }
        if (shown instanceof TranscriptEvent.Plan plan && !plan.entries().isEmpty()) {
            keepPlan(plan.entries());
        }
        broadcast(shown);
    }

    /**
     * Shows a permission request in every view; {@code onAnswer} hears the first answer from any of them (the chosen
     * option's id), or null when it ends unanswered. Returns its id.
     */
    public long askPermission(AcpJson.PermissionRequest request, Consumer<@Nullable String> onAnswer) {
        long id = nextId++;
        pending.put(id, onAnswer);
        TranscriptEvent.Permission event = new TranscriptEvent.Permission(id, request);
        keep(event);
        broadcast(event);
        return id;
    }

    /**
     * Answers permission request {@code id} with {@code optionId} (null: unanswered). The first answer wins: false
     * when it was already settled. Every view hears it settled.
     */
    public boolean settlePermission(long id, @Nullable String optionId) {
        Consumer<@Nullable String> waiting = pending.remove(id);
        if (waiting == null) {
            return false;
        }
        TranscriptEvent.PermissionSettled event = new TranscriptEvent.PermissionSettled(id, optionId);
        keep(event);
        waiting.accept(optionId);
        broadcast(event);
        return true;
    }

    /** How many permission requests wait for an answer. */
    public int pendingPermissions() {
        return pending.size();
    }

    /** Ends every permission request still waiting, unanswered. */
    public void cancelPermissions() {
        for (Long id : List.copyOf(pending.keySet())) {
            settlePermission(id, null);
        }
    }

    /** Ends a turn with its summary of {@code fileCount} changed files. Returns its id, for {@link #turnFiles}. */
    public long turnSummary(int fileCount, TranscriptEvent.TurnActions actions) {
        long id = nextId++;
        TranscriptEvent.TurnSummary event = new TranscriptEvent.TurnSummary(id, fileCount, actions);
        keep(event);
        broadcast(event);
        return id;
    }

    /**
     * The turn ended in plan mode {@code planMode}: its plan waits for the user ({@link TranscriptEvent.PlanWait}).
     * Returns its id, or -1 when nothing new waits: a plan waits already, this turn failed, or this turn's plan was
     * answered (a plan rejected in a permission request leaves the agent in plan mode, and is not offered again).
     */
    public long planWait(AcpJson.ModeInfo planMode, AcpJson.@Nullable ModeInfo implement, String text) {
        if (waitingPlan >= 0 || answeredPlanTurn == turn || failedTurn == turn) {
            return -1;
        }
        long id = nextId++;
        waitingPlan = id;
        TranscriptEvent.PlanWait event = new TranscriptEvent.PlanWait(id, planMode, implement, text);
        keep(event);
        broadcast(event);
        return id;
    }

    /**
     * Answers plan {@code id} (a {@link TranscriptEvent.PlanWait}'s, or a plan permission request's) with
     * {@code outcome}. The first answer wins: false when it was answered already.
     */
    public boolean answerPlan(long id, TranscriptEvent.PlanOutcome outcome) {
        if (id <= 0 || id == answeredPlan) {
            return false;
        }
        answeredPlan = id;
        answeredPlanTurn = turn;
        if (id == waitingPlan) {
            waitingPlan = -1;
        }
        TranscriptEvent.PlanAnswered event = new TranscriptEvent.PlanAnswered(id, outcome);
        keep(event);
        broadcast(event);
        return true;
    }

    /** Whether a plan the turn ended with waits for the user: the agent must not be released meanwhile. */
    public boolean planWaits() {
        return waitingPlan >= 0;
    }

    /** The id of the plan that waits, or -1 for none. */
    public long waitingPlan() {
        return waitingPlan;
    }

    /** Fills in turn summary {@code summaryId}'s per-file line counts. */
    public void turnFiles(long summaryId, List<TranscriptEvent.FileChange> files) {
        add(new TranscriptEvent.TurnFiles(summaryId, files));
    }

    /**
     * Empties the transcript (a new chat): requests still waiting end unanswered, the title and the kept plans go,
     * and every view clears. The agent, model, mode, usage and current plan stay as they are.
     */
    public void clear() {
        cancelPermissions();
        entries.clear();
        calls.clear();
        plans.clear();
        waitingPlan = -1;
        answeredPlanTurn = -1;
        failedTurn = -1;
        tail = null;
        entryChars = 0;
        state.put(TranscriptEvent.Title.class, new TranscriptEvent.Title(""));
        broadcast(new TranscriptEvent.Cleared());
    }

    /** The chat's title, "" for none yet. */
    public String title() {
        return state.get(TranscriptEvent.Title.class) instanceof TranscriptEvent.Title t ? t.title() : "";
    }

    /** Whether a turn runs. */
    public boolean busy() {
        return state.get(TranscriptEvent.Busy.class) instanceof TranscriptEvent.Busy b && b.busy();
    }

    /** Each turn's last plan, oldest first: the task lists this chat's agent has sent, at most {@link #MAX_PLANS}. */
    public List<PlanRun> plans() {
        return List.copyOf(plans);
    }

    /** The turn running or last run: how many prompts this chat has had. */
    public int turn() {
        return turn;
    }

    /**
     * The chat is played again from its first prompt into this model, after a {@link #clear} (an ADE chat whose agent
     * was released while idle, resumed by an agent that replays it): its prompts are numbered from 1 again, as they
     * were, so Rewind to here still finds what each one changed (merge rehearsal 2026-12-09). Not for a clear that
     * starts another chat: the count survives that, so turns never repeat within one session's rewind book.
     */
    public void restartTurns() {
        turn = 0;
    }

    /**
     * The agent's last reply of the newest turn: the last reply entry after the newest prompt, or null when it has
     * none. Walks back from the end, so it reads only the newest turn's entries.
     */
    public @Nullable String lastReply() {
        settleTail();
        for (java.util.Iterator<TranscriptEvent> it = entries.descendingIterator(); it.hasNext(); ) {
            TranscriptEvent e = it.next();
            if (e instanceof TranscriptEvent.AgentText t) {
                return t.text();
            }
            if (e instanceof TranscriptEvent.UserPrompt) {
                return null;
            }
        }
        return null;
    }

    /** The newest turn's plan, or null when no plan was sent (or the chat was cleared since). */
    public @Nullable PlanRun lastPlan() {
        return plans.peekLast();
    }

    /** The entries kept for replay, oldest first (tests). */
    public List<TranscriptEvent> entries() {
        settleTail();
        List<TranscriptEvent> out = new ArrayList<>(entries.size());
        for (TranscriptEvent e : entries) {
            out.add(resolved(e));
        }
        return List.copyOf(out);
    }

    /** What {@code kept} shows now: a tool call's merged state in place of its first event. */
    private TranscriptEvent resolved(TranscriptEvent kept) {
        if (kept instanceof TranscriptEvent.ToolCall t) {
            Call c = calls.get(t.call().id());
            if (c != null && c.first == t) {
                return c.now;
            }
        }
        return kept;
    }

    /** The current state, one event per kind (tests). */
    public List<TranscriptEvent> state() {
        return List.copyOf(state.values());
    }

    /** Keeps {@code entries} as this turn's plan: a new run for a new turn, else the turn's run, updated. */
    private void keepPlan(List<AcpJson.PlanEntry> entries) {
        Instant now = clock.instant();
        PlanRun last = plans.peekLast();
        if (last != null && last.turn() == turn) {
            plans.pollLast();
            plans.addLast(new PlanRun(turn, last.arrived(), now, entries));
            return;
        }
        plans.addLast(new PlanRun(turn, now, now, entries));
        while (plans.size() > MAX_PLANS) {
            plans.pollFirst();
        }
    }

    private void keep(TranscriptEvent event) {
        if (event instanceof TranscriptEvent.ToolCall t) {
            Call kept = calls.get(t.call().id());
            if (kept != null) {
                // An update of a kept call: merged into its state, which a replay gives in the call's place.
                int before = kept.now.chars();
                kept.now = new TranscriptEvent.ToolCall(TranscriptEvent.ToolCall.merged(kept.now.call(), t.call()));
                entryChars += kept.now.chars() - before;
                bound();
                return;
            }
            calls.put(t.call().id(), new Call(t));
        }
        TranscriptEvent last = entries.peekLast();
        String chunk = textOf(event);
        if (chunk != null && last != null && last.getClass() == event.getClass()) {
            if (tail == null) {
                tail = new StringBuilder(String.valueOf(textOf(last)));
            }
            tail.append(chunk);
        } else {
            settleTail();
            entries.addLast(event);
        }
        entryChars += event.chars();
        bound();
    }

    /** Drops the oldest entries past {@link #MAX_ENTRIES} or {@link #MAX_CHARS}, the last one always kept. */
    private void bound() {
        while (entries.size() > 1 && (entries.size() > MAX_ENTRIES || entryChars > MAX_CHARS)) {
            TranscriptEvent gone = entries.pollFirst();
            if (gone instanceof TranscriptEvent.ToolCall t) {
                Call c = calls.get(t.call().id());
                if (c != null && c.first == t) {
                    calls.remove(t.call().id());
                    entryChars -= c.now.chars();
                    continue;
                }
            }
            entryChars -= gone.chars();
        }
    }

    /** Characters the kept entries hold, as the bound counts them (tests). */
    long entryChars() {
        return entryChars;
    }

    /** Writes the joined text back into the last entry. */
    private void settleTail() {
        StringBuilder joined = tail;
        if (joined == null) {
            return;
        }
        tail = null;
        TranscriptEvent last = entries.pollLast();
        entries.addLast(
                last instanceof TranscriptEvent.Thought
                        ? new TranscriptEvent.Thought(joined.toString())
                        : new TranscriptEvent.AgentText(joined.toString()));
    }

    /** The text of a reply or thought chunk; null for any other event. */
    private static @Nullable String textOf(TranscriptEvent event) {
        return switch (event) {
            case TranscriptEvent.AgentText t -> t.text();
            case TranscriptEvent.Thought t -> t.text();
            default -> null;
        };
    }

    private void broadcast(TranscriptEvent event) {
        for (TranscriptView view : List.copyOf(views)) {
            view.apply(event);
        }
    }
}
