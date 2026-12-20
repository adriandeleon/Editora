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
 * <p>A subagent's work is a {@link SubagentRun} ({@link #subagent}): one entry where it was announced, which keeps its
 * own tool calls (merged per call, as top-level calls are) and up to {@link #SUBAGENT_TEXT_CHARS} of its text. Its
 * steps reach views as {@link TranscriptEvent.SubagentStep}s, never as the chat's own entries, and count toward the
 * bounds below (docs/ade-side-sessions.md, part A).
 *
 * <p>Confined to one thread (the FX thread in the app), like the views it feeds. Memory is bounded: past
 * {@link #MAX_CHARS} characters or {@link #MAX_ENTRIES} entries (a subagent's steps included) the oldest entries are
 * no longer replayed to a view that attaches later, and past {@link #MAX_PLANS} turns the oldest plan is dropped.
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

    /** Entries kept for replay at most, however short; a subagent's kept calls and messages count as entries. */
    public static final int MAX_ENTRIES = 20_000;

    /**
     * Characters of a subagent's own text kept; the rest is counted, not kept (its report is the result of the call
     * that started it).
     */
    public static final int SUBAGENT_TEXT_CHARS = 8_000;

    /** The subagent runs, by child session id, in the order they were announced. */
    private final Map<String, Run> runs = new LinkedHashMap<>();

    /** Tool calls that named a child session before the child was announced: child id to call id. */
    private final Map<String, String> pendingLinks = new java.util.HashMap<>();

    /** How many dropped runs' ids are kept ({@link #droppedRun}): a chat has far fewer subagents than this. */
    static final int DROPPED_RUNS_KEPT = 1_000;

    /**
     * The ids of runs the bounds dropped, the newest {@link #DROPPED_RUNS_KEPT}: what such a run still sends is
     * neither the chat's nor a new run (review of #2288).
     */
    private final java.util.SequencedSet<String> droppedRuns = new java.util.LinkedHashSet<>();

    /** A subagent's steps kept now (its calls and messages), counted with the entries toward {@link #MAX_ENTRIES}. */
    private int runEntries;

    /** One subagent run: the event that holds its place in the entries, its state now, and its kept steps. */
    private static final class Run {
        final TranscriptEvent.Subagent first;
        SubagentRun now;
        /** Its tool calls, merged per call, oldest first. */
        final Map<String, AcpJson.ToolCall> calls = new LinkedHashMap<>();
        /** Its replies and thoughts, each chunks joined, oldest first, up to {@link #SUBAGENT_TEXT_CHARS}. */
        final List<TranscriptEvent> texts = new ArrayList<>();

        int keptTextChars;
        /** Whether the last step was text, and which kind: the next chunk of that kind joins it. */
        @Nullable
        Class<?> lastText;
        /** Characters of its kept steps, counted in the model's total. */
        long chars;

        Run(TranscriptEvent.Subagent first) {
            this.first = first;
            this.now = first.run();
        }

        int entries() {
            return calls.size() + texts.size();
        }
    }

    private final Deque<TranscriptEvent> entries = new ArrayDeque<>();
    private long entryChars;
    /**
     * Each kept tool call's state, by call id: its updates merged ({@link TranscriptEvent.ToolCall#merged}), kept
     * once rather than as every update in turn, with its output counted toward the bound (ADE review 2026-12-10, T4).
     * The entries hold the call's first event, where it was shown; a replay gives this merged state in its place.
     */
    private final Map<String, Call> calls = new java.util.HashMap<>();

    /**
     * Each kept Markdown plan, by its id ({@link TranscriptEvent.PlanText}): the entries hold its first event, where
     * it was shown, and a replay gives its latest text in that place, as a tool call's.
     */
    private final Map<String, PlanDoc> planTexts = new java.util.HashMap<>();

    /**
     * The plans whose approval the agent asked for in this chat, as {@link #samePlan} compares them, newest last (at
     * most {@link #ASKED_PLANS_KEPT}): a written plan with one of these texts is that request's ({@link #planAsked}).
     */
    private final Deque<String> askedPlans = new ArrayDeque<>();

    static final int ASKED_PLANS_KEPT = 8;

    /** A kept Markdown plan: the event that holds its place in the entries, and its text now. */
    private static final class PlanDoc {
        final TranscriptEvent.PlanText first;
        TranscriptEvent.PlanText now;

        PlanDoc(TranscriptEvent.PlanText first) {
            this.first = first;
            this.now = first;
        }
    }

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
    /** The last {@link TranscriptEvent.ContextUse} with parts, or null. */
    private TranscriptEvent.@Nullable ContextUse contextParts;

    private final List<TranscriptView> views = new ArrayList<>();
    /** Permission requests not answered yet, oldest first, with who waits for the answer. */
    private final Map<Long, Consumer<@Nullable String>> pending = new LinkedHashMap<>();
    /** The session each waiting request came from, when the agent named one (a subagent's child session). */
    private final Map<Long, String> pendingFrom = new java.util.HashMap<>();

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

    /** Turns whose times are kept ({@link #turnMillis}), the newest. */
    public static final int MAX_TURN_TIMES = 1_000;

    /**
     * When each turn began to work and last stopped, epoch milliseconds, by its number: the newest {@link
     * #MAX_TURN_TIMES}. {@link TranscriptEvent.Busy} is state, so a view attached later sees only the last one; this is
     * how it still says how long each turn worked (docs/ade-transcript.md, "Turns").
     */
    private final Map<Integer, long[]> turnTimes = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, long[]> eldest) {
            return size() > MAX_TURN_TIMES;
        }
    };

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
            TranscriptEvent shown = resolved(e);
            view.apply(shown);
            if (shown instanceof TranscriptEvent.Subagent sub) {
                replaySteps(view, sub.run().id());
            }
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
                || event instanceof TranscriptEvent.PlanAnswered
                || event instanceof TranscriptEvent.Subagent
                || event instanceof TranscriptEvent.SubagentStep) {
            throw new IllegalArgumentException(
                    "use the model's own method for " + event.getClass().getSimpleName());
        }
        if (event instanceof TranscriptEvent.MessageMark mark) {
            // Not an entry: only where each prompt's turn would resume is kept (resumePoint), so a long chat's marks
            // take no room from what it shows.
            lastMark = mark.id();
            broadcast(mark);
            return;
        }
        TranscriptEvent shown = stamped(event);
        if (shown instanceof TranscriptEvent.PlanText t && !t.asked() && askedPlans.contains(samePlan(t.markdown()))) {
            // The plan of a request asked already (Claude Code sends the plan it got approved after the request).
            shown = new TranscriptEvent.PlanText(t.planId(), t.markdown(), true);
        }
        if (shown instanceof TranscriptEvent.UserPrompt prompt && prompt.duringTurn() && turn > 0) {
            shown = prompt.numbered(turn); // sent into the turn that runs (G4): that turn's, starting none
        } else if (shown instanceof TranscriptEvent.UserPrompt prompt) {
            // A plan is its turn's: views drop the last one as a prompt starts the next turn, and so does the replay.
            state.remove(TranscriptEvent.Plan.class);
            turn++;
            shown = prompt.numbered(turn); // the turn it starts names it to Rewind to here
            if (lastMark != null) {
                resumePoints.put(turn, lastMark);
            } else if (turn == 1) {
                resumePoints.put(turn, CONVERSATION_START);
            } // else not known: the turns before left no mark (a log from before marks were kept)
            waitingPlan = -1; // a prompt answers a waiting plan in its own words
        } else if (event instanceof TranscriptEvent.Failure) {
            waitingPlan = -1; // a failed turn has no plan to approve (review round 2, A3)
            failedTurn = turn;
        }
        if (shown instanceof TranscriptEvent.Busy busy) {
            timeTurn(busy.busy());
        }
        if (shown.isState()) {
            state.put(shown.getClass(), shown);
            if (shown instanceof TranscriptEvent.ContextUse use && !use.parts().isEmpty()) {
                contextParts = use;
            }
        } else {
            keep(shown);
        }
        if (shown instanceof TranscriptEvent.Plan plan && !plan.entries().isEmpty()) {
            keepPlan(plan.entries());
        }
        broadcast(shown);
    }

    /**
     * {@code event} with its time filled in from the clock when it says {@link TranscriptEvent#NOW}: a prompt, a
     * reply's chunk (the hover row of a message, docs/agent-message-hover.md). Anything else as it is.
     */
    private TranscriptEvent stamped(TranscriptEvent event) {
        return switch (event) {
            case TranscriptEvent.UserPrompt p when p.at() == TranscriptEvent.NOW -> p.stamped(clock.millis());
            case TranscriptEvent.AgentText t when t.at() == TranscriptEvent.NOW -> t.stamped(clock.millis());
            default -> event;
        };
    }

    /**
     * The agent asks for the approval of plan {@code plan} (a plan permission request's text, before it is asked): a
     * written plan ({@link TranscriptEvent.PlanText}) with the same text, kept now or written later, is that request's
     * plan, marked {@code asked}, so the plan shows once, on the approval card. Codex writes its plan, then asks
     * "Implement this plan?"; Claude Code asks first, then sends the plan it got approved.
     */
    public void planAsked(String plan) {
        String same = samePlan(plan);
        if (same.isEmpty()) {
            return;
        }
        askedPlans.remove(same);
        askedPlans.addLast(same);
        while (askedPlans.size() > ASKED_PLANS_KEPT) {
            askedPlans.removeFirst();
        }
        for (PlanDoc d : List.copyOf(planTexts.values())) {
            if (!d.now.asked() && samePlan(d.now.markdown()).equals(same)) {
                add(new TranscriptEvent.PlanText(d.now.planId(), d.now.markdown(), true));
            }
        }
    }

    /** {@code plan} as two plans are compared: line ends made {@code \n}, outer blank space gone. */
    static String samePlan(String plan) {
        return plan.replace("\r\n", "\n").strip();
    }

    /**
     * Shows a permission request in every view; {@code onAnswer} hears the first answer from any of them (the chosen
     * option's id), or null when it ends unanswered. Returns its id.
     */
    public long askPermission(AcpJson.PermissionRequest request, Consumer<@Nullable String> onAnswer) {
        long id = nextId++;
        pending.put(id, onAnswer);
        if (request.sessionId() != null) {
            pendingFrom.put(id, request.sessionId());
            rewait(request.sessionId()); // a subagent that asks waits on the user: not time it worked (V8)
        }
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
        String from = pendingFrom.remove(id);
        if (from != null) {
            rewait(from);
        }
        if (waiting == null) {
            return false;
        }
        TranscriptEvent.PermissionSettled event = new TranscriptEvent.PermissionSettled(id, optionId);
        keep(event);
        waiting.accept(optionId);
        broadcast(event);
        return true;
    }

    /**
     * {@code next} with its waits on the user brought up to now (ADE UI/UX review 2026-12-11, V8), from those of
     * {@code was}: a wait begins as the run asks the user something (a permission, or {@link
     * SubagentRun#REQUIRES_ACTION}) and ends as nothing is asked any more or the run stops.
     */
    private SubagentRun waited(SubagentRun next, SubagentRun was) {
        boolean waiting = next.active()
                && (SubagentRun.REQUIRES_ACTION.equals(next.state()) || pendingFrom.containsValue(next.id()));
        Instant since = was.waitingSince();
        java.time.Duration waited = was.waited();
        if (waiting && since == null) {
            since = clock.instant();
        } else if (!waiting && since != null) {
            Instant now = clock.instant();
            waited = waited.plus(java.time.Duration.between(since, now.isBefore(since) ? since : now));
            since = null;
        }
        return next.withWaits(waited, since);
    }

    /**
     * Run {@code runId}'s waits brought up to now: a wait that began or ended is told to the views, so a card's time
     * stops while the run waits on the user and goes on after.
     */
    private void rewait(String runId) {
        Run r = runs.get(runId);
        if (r != null) {
            SubagentRun next = waited(r.now, r.now);
            if (!java.util.Objects.equals(next.waitingSince(), r.now.waitingSince())
                    || !next.waited().equals(r.now.waited())) {
                changed(r, next);
            }
        }
    }

    /** How many permission requests wait for an answer. */
    public int pendingPermissions() {
        return pending.size();
    }

    /**
     * Ends every run still active, {@code cancelled}: the agent connection they ran on ended (its process exited, or
     * the session was let go), and nothing will report their end. Their own requests are settled with them.
     */
    public void endRuns() {
        for (SubagentRun r : runs()) {
            if (r.active()) {
                subagent(new AcpJson.SubagentPatch(
                        r.id(), null, null, true, SubagentRun.IDLE, "cancelled", null, null, null));
            }
        }
    }

    /**
     * Ends, unanswered, every permission request a turn's end leaves without an asker: the chat's own, and those of a
     * run no longer active. A background subagent still running after its turn keeps waiting for its answer; its own
     * end settles it.
     */
    public void cancelTurnPermissions() {
        for (Long id : List.copyOf(pending.keySet())) {
            String from = pendingFrom.get(id);
            Run r = from == null ? null : runs.get(from);
            if (r == null || !r.now.active()) {
                settlePermission(id, null);
            }
        }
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

    /**
     * How full the context is, 0 to 100, as the agent last said; -1 when it has not said, or did not give the context's
     * size (docs/design/ade/objectives.md, C3: the objective card's glance).
     */
    public int contextPercent() {
        if (state.get(TranscriptEvent.ContextUse.class) instanceof TranscriptEvent.ContextUse c && c.size() > 0) {
            return (int) Math.round(100.0 * Math.min(c.used(), c.size()) / c.size());
        }
        return -1;
    }

    /** How much of the context window is used, as the agent last said; null when it has not said. */
    public TranscriptEvent.@Nullable ContextUse contextUse() {
        return state.get(TranscriptEvent.ContextUse.class) instanceof TranscriptEvent.ContextUse c ? c : null;
    }

    /** The last time the agent said what fills its context; null when it has not: during a turn it says the totals only. */
    public TranscriptEvent.@Nullable ContextUse contextParts() {
        return contextParts;
    }

    /** What the session has cost so far, as its agent last said; null when it has not said. */
    public @Nullable Double cost() {
        return state.get(TranscriptEvent.Usage.class) instanceof TranscriptEvent.Usage u ? u.cost() : null;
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
        resumePoints.clear();
        lastMark = null;
        dropped = false;
        calls.clear();
        planTexts.clear();
        askedPlans.clear();
        runs.clear();
        pendingLinks.clear();
        droppedRuns.clear();
        runEntries = 0;
        plans.clear();
        waitingPlan = -1;
        answeredPlanTurn = -1;
        failedTurn = -1;
        turnTimes.clear();
        busySince = -1;
        tail = null;
        entryChars = 0;
        latestWithImages = null;
        state.put(TranscriptEvent.Title.class, new TranscriptEvent.Title(""));
        broadcast(new TranscriptEvent.Cleared());
    }

    /** When the agent began to work, epoch milliseconds, while it works; -1 while it does not. */
    private long busySince = -1;

    /**
     * Notes when the agent began to work ({@code busy}) or stopped: a stop keeps the span under the turn that runs then,
     * which a prompt sent just after the agent began still names.
     */
    private void timeTurn(boolean busy) {
        long now = clock.millis();
        if (busy) {
            if (busySince < 0) {
                busySince = now;
            }
            return;
        }
        if (busySince < 0) {
            return; // a stop with no start seen: how long it worked is not known
        }
        turnTimes.put(turn, new long[] {busySince, now}); // the turn's last span of work
        busySince = -1;
    }

    /**
     * How long turn {@code turn} worked, from the {@link TranscriptEvent.Busy}(true) that began its work to the
     * Busy(false) that ended it, in milliseconds; -1 while it works, or when that is not known (a turn read from a log,
     * or past the newest {@link #MAX_TURN_TIMES}).
     */
    public long turnMillis(int turn) {
        long[] times = turnTimes.get(turn);
        return times == null ? -1 : Math.max(0, times[1] - times[0]);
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
        resumePoints.clear();
        lastMark = null;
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

    /**
     * A picture of the transcript: {@code toolTitle} the title of the tool that returned it, null for a prompt's;
     * {@code index} its place among the {@code count} pictures of that entry.
     */
    public record Picture(
            com.editora.agent.TranscriptImage image,
            @Nullable String toolTitle,
            int index,
            int count) {}

    /**
     * The newest picture the transcript holds: a tool's result's last, or a prompt's last attachment, whichever came
     * later; null for none. Kept as entries arrive, so asking costs nothing (Open Latest Image, docs/ade-transcript.md
     * "Images").
     */
    public @Nullable Picture lastImage() {
        TranscriptEvent latest = latestWithImages;
        if (latest == null) {
            return null;
        }
        TranscriptEvent e = resolved(latest);
        List<com.editora.agent.TranscriptImage> images = switch (e) {
            case TranscriptEvent.ToolCall c -> c.call().images();
            case TranscriptEvent.UserPrompt p -> p.images();
            default -> List.of();
        };
        if (images.isEmpty()) {
            return null;
        }
        String title = e instanceof TranscriptEvent.ToolCall c
                ? (c.call().title() == null ? "" : c.call().title())
                : null;
        return new Picture(images.getLast(), title, images.size() - 1, images.size());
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

    /** What {@code kept} shows now: a tool call's merged state in place of its first event, a run's likewise. */
    private TranscriptEvent resolved(TranscriptEvent kept) {
        if (kept instanceof TranscriptEvent.ToolCall t) {
            Call c = calls.get(t.call().id());
            if (c != null && c.first == t) {
                return c.now;
            }
        }
        if (kept instanceof TranscriptEvent.Subagent s) {
            Run r = runs.get(s.run().id());
            if (r != null && r.first == s) {
                return new TranscriptEvent.Subagent(r.now);
            }
        }
        if (kept instanceof TranscriptEvent.PlanText t) {
            PlanDoc d = planTexts.get(t.planId());
            if (d != null && d.first == t) {
                return d.now;
            }
        }
        return kept;
    }

    // --- subagent runs ------------------------------------------------------------------------------

    /**
     * Announces subagent run {@code patch.sessionId()} or patches it ({@code subagent_update}): a new run is an entry
     * where it is announced; each field the patch gives replaces the run's. A run that goes idle has its unfinished
     * calls shown failed: nothing will finish them. Returns the run as it is now.
     */
    public SubagentRun subagent(AcpJson.SubagentPatch patch) {
        settleTail();
        Run r = runs.get(patch.sessionId());
        if (r == null) {
            String link = pendingLinks.remove(patch.sessionId());
            Instant now = clock.instant();
            String state = patch.stateGiven() && patch.state() != null ? patch.state() : SubagentRun.RUNNING;
            SubagentRun run = new SubagentRun(
                    patch.sessionId(),
                    link,
                    patch.title() == null ? "" : patch.title(),
                    patch.description() == null ? "" : patch.description(),
                    state,
                    patch.stopReason(),
                    patch.error(),
                    Boolean.TRUE.equals(patch.cancellable()),
                    now,
                    SubagentRun.IDLE.equals(state) ? now : null,
                    0,
                    0,
                    0,
                    null,
                    0,
                    0);
            TranscriptEvent.Subagent event = new TranscriptEvent.Subagent(run);
            Run made = new Run(event);
            runs.put(run.id(), made);
            entries.addLast(event);
            entryChars += event.chars();
            bound();
            broadcast(event);
            return run;
        }
        SubagentRun was = r.now;
        String state = was.state();
        String stop = was.stopReason();
        String error = was.error();
        if (patch.stateGiven()) {
            state = patch.state() == null ? SubagentRun.UNKNOWN : patch.state();
            stop = patch.stopReason();
            error = patch.error();
        }
        Instant ended = was.ended();
        if (SubagentRun.IDLE.equals(state)) {
            ended = ended != null && SubagentRun.IDLE.equals(was.state()) ? ended : clock.instant();
            endCalls(r);
            // A stopped subagent asks nothing more: what it asked ends unanswered (ACP: the cancelled outcome).
            for (Map.Entry<Long, String> e : List.copyOf(pendingFrom.entrySet())) {
                if (e.getValue().equals(was.id())) {
                    settlePermission(e.getKey(), null);
                }
            }
        } else {
            ended = null;
        }
        SubagentRun next = new SubagentRun(
                was.id(),
                was.toolCallId(),
                patch.title() == null ? was.title() : patch.title(),
                patch.description() == null ? was.description() : patch.description(),
                state,
                stop,
                error,
                patch.cancellable() == null ? was.cancellable() : patch.cancellable(),
                was.started(),
                ended,
                was.calls(),
                r.now.running(),
                r.now.failed(),
                was.latestStep(),
                was.messages(),
                was.textChars());
        return changed(r, waited(next, r.now));
    }

    /**
     * Ties run {@code childId} to the parent's tool call {@code toolCallId} (the call's {@code session} content item):
     * the run's card is that call's. A link that comes before the run is kept for it.
     */
    public void linkSubagent(String childId, String toolCallId) {
        if (droppedRuns.contains(childId)) {
            return; // its card went with the bounds
        }
        Run r = runs.get(childId);
        if (r == null) {
            pendingLinks.put(childId, toolCallId);
            return;
        }
        if (toolCallId.equals(r.now.toolCallId())) {
            return;
        }
        SubagentRun was = r.now;
        changed(
                r,
                new SubagentRun(
                                was.id(),
                                toolCallId,
                                was.title(),
                                was.description(),
                                was.state(),
                                was.stopReason(),
                                was.error(),
                                was.cancellable(),
                                was.started(),
                                was.ended(),
                                was.calls(),
                                was.running(),
                                was.failed(),
                                was.latestStep(),
                                was.messages(),
                                was.textChars())
                        .waitsOf(was));
    }

    /**
     * Adds {@code step} to run {@code runId}: one of its tool calls, new or updated ({@link TranscriptEvent.ToolCall}),
     * or a chunk of its reply or thinking ({@link TranscriptEvent.AgentText}, {@link TranscriptEvent.Thought}). False
     * when there is no such run (it was never announced, or the bound has dropped it), or the step is of another kind.
     */
    public boolean subagentStep(String runId, TranscriptEvent step) {
        Run r = runs.get(runId);
        if (r == null) {
            return false;
        }
        SubagentRun was = r.now;
        int calls = was.calls();
        int running = was.running();
        int failed = was.failed();
        String latest = was.latestStep();
        int messages = was.messages();
        int textChars = was.textChars();
        TranscriptEvent shown = step;
        switch (step) {
            case TranscriptEvent.ToolCall t -> {
                r.lastText = null;
                AcpJson.ToolCall before = r.calls.get(t.call().id());
                AcpJson.ToolCall now = before == null ? t.call() : TranscriptEvent.ToolCall.merged(before, t.call());
                r.calls.put(now.id(), now);
                long delta = (long) TranscriptEvent.ToolCall.chars(now)
                        - (before == null ? 0 : TranscriptEvent.ToolCall.chars(before));
                r.chars += delta;
                entryChars += delta;
                if (before == null) {
                    calls++;
                    runEntries++;
                    if (now.title() != null && !now.title().isBlank()) {
                        latest = now.title();
                    }
                }
                running += (unfinished(now) ? 1 : 0) - (before != null && unfinished(before) ? 1 : 0);
                failed += (failed(now) ? 1 : 0) - (before != null && failed(before) ? 1 : 0);
                shown = new TranscriptEvent.ToolCall(now);
            }
            case TranscriptEvent.AgentText t -> {
                textChars += t.text().length();
                if (r.lastText != TranscriptEvent.AgentText.class) {
                    messages++;
                }
                keepText(r, t.text(), false);
            }
            case TranscriptEvent.Thought t -> {
                textChars += t.text().length();
                if (r.lastText != TranscriptEvent.Thought.class) {
                    messages++;
                }
                keepText(r, t.text(), true);
            }
            default -> {
                return false;
            }
        }
        SubagentRun next = new SubagentRun(
                        was.id(),
                        was.toolCallId(),
                        was.title(),
                        was.description(),
                        was.state(),
                        was.stopReason(),
                        was.error(),
                        was.cancellable(),
                        was.started(),
                        was.ended(),
                        calls,
                        Math.max(0, running),
                        Math.max(0, failed),
                        latest,
                        messages,
                        textChars)
                .waitsOf(was);
        r.now = next;
        bound();
        if (runs.get(runId) == r) {
            broadcast(new TranscriptEvent.SubagentStep(next, shown));
        }
        return true;
    }

    /** Whether {@code id} is a subagent run of this chat (a child session whose updates are the run's). */
    public boolean hasRun(String id) {
        return runs.containsKey(id);
    }

    /** Whether run {@code id} was dropped by the bounds: what it still sends is let go. */
    public boolean droppedRun(String id) {
        return droppedRuns.contains(id);
    }

    /** Run {@code id} as it is now, or null for none. */
    public @Nullable SubagentRun run(String id) {
        Run r = runs.get(id);
        return r == null ? null : r.now;
    }

    /** The runs kept, in the order they were announced. */
    public List<SubagentRun> runs() {
        List<SubagentRun> out = new ArrayList<>(runs.size());
        for (Run r : runs.values()) {
            out.add(r.now);
        }
        return List.copyOf(out);
    }

    /** Run {@code id}'s kept tool calls, each in its merged state, oldest first; empty for no such run. */
    public List<AcpJson.ToolCall> runCalls(String id) {
        Run r = runs.get(id);
        return r == null ? List.of() : List.copyOf(r.calls.values());
    }

    /**
     * Run {@code id}'s kept replies and thoughts ({@link TranscriptEvent.AgentText}, {@link TranscriptEvent.Thought}),
     * each its chunks joined, oldest first.
     */
    public List<TranscriptEvent> runTexts(String id) {
        Run r = runs.get(id);
        return r == null ? List.of() : List.copyOf(r.texts);
    }

    /**
     * How many runs are still at work or wait on the user. A run can outlive its turn (a background subagent): while
     * one is active, the chat's agent must not be let go.
     */
    public int activeRuns() {
        int n = 0;
        for (Run r : runs.values()) {
            if (r.now.active()) {
                n++;
            }
        }
        return n;
    }

    private SubagentRun changed(Run r, SubagentRun next) {
        int before = r.now.chars();
        r.now = next;
        entryChars += next.chars() - before;
        bound();
        TranscriptEvent.Subagent event = new TranscriptEvent.Subagent(next);
        if (runs.get(next.id()) == r) {
            broadcast(event);
        }
        return next;
    }

    /** A run that went idle finishes nothing more: its unfinished calls are shown failed, and their views told. */
    private void endCalls(Run r) {
        for (Map.Entry<String, AcpJson.ToolCall> e : r.calls.entrySet()) {
            AcpJson.ToolCall c = e.getValue();
            if (unfinished(c)) {
                AcpJson.ToolCall ended = TranscriptEvent.ToolCall.merged(
                        c, new AcpJson.ToolCall(c.id(), null, null, "failed", List.of(), "", null));
                e.setValue(ended);
                SubagentRun was = r.now;
                r.now = new SubagentRun(
                                was.id(),
                                was.toolCallId(),
                                was.title(),
                                was.description(),
                                was.state(),
                                was.stopReason(),
                                was.error(),
                                was.cancellable(),
                                was.started(),
                                was.ended(),
                                was.calls(),
                                Math.max(0, was.running() - 1),
                                was.failed() + 1,
                                was.latestStep(),
                                was.messages(),
                                was.textChars())
                        .waitsOf(was);
                broadcast(new TranscriptEvent.SubagentStep(r.now, new TranscriptEvent.ToolCall(ended)));
            }
        }
    }

    private static boolean unfinished(AcpJson.ToolCall c) {
        return c.status() == null || c.status().equals("pending") || c.status().equals("in_progress");
    }

    private static boolean failed(AcpJson.ToolCall c) {
        return "failed".equals(c.status());
    }

    /** Keeps a chunk of run {@code r}'s text, joined to the last when it is of the same kind, within the cap. */
    private void keepText(Run r, String text, boolean thought) {
        Class<?> kind = thought ? TranscriptEvent.Thought.class : TranscriptEvent.AgentText.class;
        int room = SUBAGENT_TEXT_CHARS - r.keptTextChars;
        String kept = room <= 0 ? "" : text.length() <= room ? text : text.substring(0, room);
        boolean joins = r.lastText == kind && !r.texts.isEmpty();
        r.lastText = kind;
        if (kept.isEmpty()) {
            return; // counted, not kept
        }
        r.keptTextChars += kept.length();
        r.chars += kept.length();
        entryChars += kept.length();
        if (joins) {
            TranscriptEvent last = r.texts.removeLast();
            String joined =
                    (last instanceof TranscriptEvent.Thought t ? t.text() : ((TranscriptEvent.AgentText) last).text())
                            + kept;
            r.texts.add(
                    last instanceof TranscriptEvent.AgentText first
                            ? new TranscriptEvent.AgentText(joined, first.at())
                            : new TranscriptEvent.Thought(joined));
        } else {
            r.texts.add(thought ? new TranscriptEvent.Thought(kept) : new TranscriptEvent.AgentText(kept));
            runEntries++;
        }
    }

    /** Gives {@code view} run {@code id}'s kept steps, after the run itself: its calls, then its text. */
    private void replaySteps(TranscriptView view, String id) {
        Run r = runs.get(id);
        if (r == null) {
            return;
        }
        for (AcpJson.ToolCall c : r.calls.values()) {
            view.apply(new TranscriptEvent.SubagentStep(r.now, new TranscriptEvent.ToolCall(c)));
        }
        for (TranscriptEvent t : r.texts) {
            view.apply(new TranscriptEvent.SubagentStep(r.now, t));
        }
    }

    /** How many steps the runs keep, counted as entries (tests). */
    int runEntries() {
        return runEntries;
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

    /** The newest entry with a picture (a tool call's first event, or a prompt), or null: {@link #lastImage}. */
    private @Nullable TranscriptEvent latestWithImages;

    private void keep(TranscriptEvent event) {
        if (event instanceof TranscriptEvent.UserPrompt p && !p.images().isEmpty()) {
            latestWithImages = p;
        }
        if (event instanceof TranscriptEvent.ToolCall t) {
            Call kept = calls.get(t.call().id());
            if (!t.call().images().isEmpty()) {
                latestWithImages = kept != null ? kept.first : t;
            }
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
        if (event instanceof TranscriptEvent.PlanText t) {
            PlanDoc kept = planTexts.get(t.planId());
            if (kept != null) {
                // The plan rewritten: its text replaces the one kept, which a replay gives in the plan's place.
                entryChars += t.chars() - kept.now.chars();
                kept.now = t;
                bound();
                return;
            }
            planTexts.put(t.planId(), new PlanDoc(t));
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

    /**
     * Drops the oldest entries past {@link #MAX_ENTRIES} or {@link #MAX_CHARS}, a subagent's kept steps counted with
     * them, the last entry always kept; a run dropped takes its steps with it. When the last entry alone is past
     * them (a run of very many steps), its oldest calls go, then its text.
     */
    private void bound() {
        while (over()) {
            if (entries.size() > 1) {
                dropOldest();
            } else if (!trimRun()) {
                return;
            }
        }
    }

    /** Whether its bounds dropped entries since it was made or last cleared. */
    private boolean dropped;

    /**
     * Whether its bounds ({@link #MAX_ENTRIES}, {@link #MAX_CHARS}) dropped its oldest entries since it was made or last
     * cleared: a view that attaches now does not get the chat from its start (ADE UI/UX review 2026-12-11, C11).
     */
    public boolean droppedEarlier() {
        return dropped;
    }

    private boolean over() {
        return entries.size() + runEntries > MAX_ENTRIES || entryChars > MAX_CHARS;
    }

    private void dropOldest() {
        dropped = true;
        TranscriptEvent gone = entries.pollFirst();
        if (gone instanceof TranscriptEvent.ToolCall t) {
            Call c = calls.get(t.call().id());
            if (c != null && c.first == t) {
                calls.remove(t.call().id());
                entryChars -= c.now.chars();
                return;
            }
        }
        if (gone instanceof TranscriptEvent.PlanText t) {
            PlanDoc d = planTexts.get(t.planId());
            if (d != null && d.first == t) {
                planTexts.remove(t.planId());
                entryChars -= d.now.chars();
                return;
            }
        }
        if (gone instanceof TranscriptEvent.Subagent s) {
            Run r = runs.get(s.run().id());
            if (r != null && r.first == s) {
                runs.remove(s.run().id());
                droppedRuns.add(s.run().id());
                if (droppedRuns.size() > DROPPED_RUNS_KEPT) {
                    droppedRuns.removeFirst();
                }
                entryChars -= r.now.chars() + r.chars;
                runEntries -= r.entries();
                return;
            }
        }
        entryChars -= gone.chars();
    }

    /** Drops the oldest kept step of the oldest run that has one; false when no run has any. */
    private boolean trimRun() {
        for (Run r : runs.values()) {
            if (!r.calls.isEmpty()) {
                var it = r.calls.entrySet().iterator();
                AcpJson.ToolCall c = it.next().getValue();
                it.remove();
                long n = TranscriptEvent.ToolCall.chars(c);
                r.chars -= n;
                entryChars -= n;
                runEntries--;
                return true;
            }
            if (!r.texts.isEmpty()) {
                TranscriptEvent t = r.texts.removeFirst();
                r.chars -= t.chars();
                entryChars -= t.chars();
                runEntries--;
                if (r.texts.isEmpty()) {
                    r.lastText = null;
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Where the agent's conversation resumes for a rewind to prompt turn {@code turn} (docs/ade-sessions.md, "Rewinding
     * the conversation"): the last {@link TranscriptEvent.MessageMark} before that turn's prompt, or {@link
     * #CONVERSATION_START} for the chat's first prompt. Null when it is not known: no such turn, or the turns before it
     * named no message (shown from a log written before marks were kept). Marks are not entries: a view hears them as
     * they come, and the model keeps only these points.
     */
    public @Nullable String resumePoint(int turn) {
        return resumePoints.get(turn);
    }

    /** {@link #resumePoint} by prompt turn: the last message named before each prompt (G6). */
    private final java.util.Map<Integer, String> resumePoints = new java.util.HashMap<>();

    /** The last message the agent named ({@link TranscriptEvent.MessageMark}); null before any. */
    private @Nullable String lastMark;

    /** {@link #resumePoint}'s answer for a rewind to before the conversation's first prompt. */
    public static final String CONVERSATION_START = "";

    /**
     * Where a copy of the agent's conversation ends for Fork from here on prompt turn {@code turn} (H10): the last
     * message named before the next turn's prompt, or the last one named so far for the latest turn once it has ended.
     * Null when it is not known (no message was named, or the turn still runs) or not of this chat's agent.
     */
    public @Nullable String endPoint(int turn) {
        if (turn < 1 || turn > this.turn) {
            return null;
        }
        if (turn < this.turn) {
            String next = resumePoints.get(turn + 1);
            return next == null || next.equals(CONVERSATION_START) ? null : next;
        }
        return busy() ? null : lastMark;
    }

    /** The uuid prompt turn {@code turn} was sent under, or null when it has none or is no longer kept. */
    public @Nullable String promptMessageId(int turn) {
        for (TranscriptEvent e : entries) {
            if (e instanceof TranscriptEvent.UserPrompt p && !p.duringTurn() && p.turn() == turn) {
                return p.messageId();
            }
        }
        return null;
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
                last instanceof TranscriptEvent.AgentText first
                        ? new TranscriptEvent.AgentText(joined.toString(), first.at()) // when the reply began
                        : new TranscriptEvent.Thought(joined.toString()));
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
