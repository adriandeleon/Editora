package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

/**
 * Writes what one ADE chat's transcript shows to its log, {@code sessions/<id>.jsonl} ({@link TranscriptLog}; ADE
 * review 2026-12-10, U17). It is a view of the chat's {@link TranscriptModel}: what the model was given before it
 * attached is not written again, and neither is what it is {@linkplain #muted() muted} for (the log itself, shown
 * again when a closed chat is opened).
 *
 * <p>Entries are kept here as they come, a reply's chunks joined and a tool call's updates merged, and handed to the
 * {@link Sink} when the turn ends ({@code Busy(false)}), every {@link #FLUSH_MILLIS} while it runs, and when it is
 * {@linkplain #close() closed}; the sink keeps their pictures and writes their lines on the catalog's write chain, off
 * the FX thread.
 *
 * <p>A clear starts a replay (a resumed chat whose agent plays it again): what follows, up to the end of the resume,
 * is handed over as the replay, which the sink writes only when the chat has no log yet. So a chat resumed after a
 * relaunch is not written twice, and one that never had a log gets one from its agent's replay. FX thread.
 */
final class AdeTranscriptLog implements TranscriptView {

    /**
     * Where the entries go: {@code replay} only when the log is still empty, then {@code live}. Each batch makes its
     * lines ({@link Batch#replayLines()}, {@link Batch#liveLines()}) where it is written, off the FX thread: a
     * picture's content hash may need its file read first (docs/ade-transcript.md, "Images").
     */
    @FunctionalInterface
    interface Sink {
        void write(Batch batch);
    }

    /** Entries handed over at once, as the transcript showed them, with the redaction their lines go through. */
    record Batch(List<TranscriptEvent> replay, List<TranscriptEvent> live, UnaryOperator<String> redact) {
        Batch {
            replay = List.copyOf(replay);
            live = List.copyOf(live);
        }

        /** The pictures its entries hold, in order: what is kept beside the log before its lines are made. */
        List<com.editora.agent.TranscriptImage> images() {
            List<com.editora.agent.TranscriptImage> out = new ArrayList<>();
            for (List<TranscriptEvent> list : List.of(replay, live)) {
                for (TranscriptEvent e : list) {
                    switch (e) {
                        case TranscriptEvent.UserPrompt p -> out.addAll(p.images());
                        case TranscriptEvent.ToolCall c -> out.addAll(c.call().images());
                        default -> {}
                    }
                }
            }
            return out;
        }

        List<String> replayLines() {
            return lines(replay, redact);
        }

        List<String> liveLines() {
            return lines(live, redact);
        }

        private static List<String> lines(List<TranscriptEvent> events, UnaryOperator<String> redact) {
            List<String> out = new ArrayList<>(events.size());
            for (TranscriptEvent e : events) {
                String line = TranscriptLog.line(e, redact);
                if (line != null) {
                    out.add(line);
                }
            }
            return out;
        }
    }

    /** How often lines are handed over while a turn runs: a crash mid-turn loses no more than this. */
    static final int FLUSH_MILLIS = 5_000;

    /**
     * The model it writes, held weakly: {@link AdeChatLogs} keys its writers by model in a {@code WeakHashMap}, whose
     * values must not hold their keys, or a chat let go would never be collected. The model holds this view.
     */
    private final java.lang.ref.WeakReference<TranscriptModel> model;

    private final UnaryOperator<String> redact;
    private final Sink sink;
    private final FxThrottle flushSoon;

    /** One entry kept until it is handed over: mutable, so chunks join and a call's updates merge in place. */
    private static final class Pending {
        @Nullable
        TranscriptEvent event;

        final @Nullable StringBuilder text; // a reply's or thought's chunks
        final boolean thought;
        /** When a reply began (its first chunk's time). */
        final long at;

        Pending(TranscriptEvent event) {
            this.event = event;
            this.text = null;
            this.thought = false;
            this.at = TranscriptEvent.UNKNOWN_TIME;
        }

        Pending(String chunk, boolean thought, long at) {
            this.event = null;
            this.text = new StringBuilder(chunk);
            this.thought = thought;
            this.at = at;
        }

        TranscriptEvent resolved() {
            StringBuilder t = text;
            if (t != null) {
                return thought
                        ? new TranscriptEvent.Thought(t.toString())
                        : new TranscriptEvent.AgentText(t.toString(), at);
            }
            return java.util.Objects.requireNonNull(event);
        }
    }

    private final List<Pending> live = new ArrayList<>();
    private final List<Pending> replay = new ArrayList<>();
    /** Tool calls not handed over yet, by id: an update merges into its entry. */
    private final Map<String, Pending> calls = new HashMap<>();
    /**
     * Plans the agent wrote not handed over yet, by id: a rewrite replaces its text, so a plan streamed in many
     * snapshots is one line per hand-over, not one per snapshot.
     */
    private final Map<String, Pending> planTexts = new HashMap<>();

    private boolean attaching;
    private boolean muted;
    /** Between a clear and the end of the resume that made it: what comes is the chat played again. */
    private boolean replaying;

    private boolean closed;

    /** Plan requests not answered yet, by id: their answer is written as how the plan was answered (C12). */
    private final Map<Long, AcpJson.PermissionRequest> plans = new HashMap<>();
    /** Question requests not answered yet, by id: their answer is written once, as what was picked. */
    private final java.util.Map<Long, java.util.List<com.editora.agent.AcpQuestions.Question>> questions =
            new java.util.HashMap<>();
    /** Plans whose answer was written, the last few: a settled request then writes nothing more. */
    private final java.util.Set<Long> answered = java.util.Collections.newSetFromMap(new java.util.LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > 32;
        }
    });

    /** How a plan request answered with {@code optionId} was answered; null when it ended unanswered. */
    private static TranscriptEvent.@Nullable PlanOutcome outcomeOf(
            AcpJson.PermissionRequest plan, @Nullable String optionId) {
        for (AcpJson.PermissionOption o : plan.options()) {
            if (o.optionId().equals(optionId)) {
                return AdePlanApproval.outcomeOf(o);
            }
        }
        return null;
    }

    AdeTranscriptLog(TranscriptModel model, UnaryOperator<String> redact, Sink sink) {
        this.model = new java.lang.ref.WeakReference<>(model);
        this.redact = redact;
        this.sink = sink;
        this.flushSoon = new FxThrottle(FLUSH_MILLIS, true, this::flush);
        attaching = true;
        try {
            model.attach(this); // what it held already is not this view's to write
        } finally {
            attaching = false;
        }
    }

    /**
     * Hears what the chat shows as it happens, before the log takes what it keeps of it: not what the log is filled
     * with ({@link #muted(Runnable)}), not a replay, not what the model held as this view attached (the Decisions, H9).
     */
    private @Nullable Consumer<TranscriptEvent> onLive;

    /** Sets what hears what the chat shows as it happens ({@link #onLive}); null for nothing. */
    void setOnLive(@Nullable Consumer<TranscriptEvent> onLive) {
        this.onLive = onLive;
    }

    /** Whether what the model is given now is left out of the log. */
    boolean muted() {
        return muted;
    }

    /** Leaves what the model is given while {@code fill} runs out of the log: the log shown again, not new. */
    void muted(Runnable fill) {
        boolean was = muted;
        muted = true;
        try {
            fill.run();
        } finally {
            muted = was;
        }
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (attaching || muted || closed) {
            return;
        }
        switch (event) {
            case TranscriptEvent.Cleared _ -> {
                // What was kept before the clear is still to be written; what follows is a replay.
                keepMark();
                handOver();
                replaying = true;
                return;
            }
            case TranscriptEvent.Busy b -> {
                if (!b.busy()) {
                    keepMark();
                    replaying = false;
                    flush();
                }
                return;
            }
            case TranscriptEvent.MessageMark mark -> {
                // Only the last before a prompt is where a rewind resumes: one line a turn, not one a message.
                pendingMark = mark;
                return;
            }
            case TranscriptEvent.UserPrompt _ -> keepMark();
            default -> {}
        }
        Consumer<TranscriptEvent> hears = onLive;
        if (hears != null && !replaying) {
            hears.accept(event);
        }
        List<Pending> into = replaying ? replay : live;
        Pending last = into.isEmpty() ? null : into.getLast();
        switch (event) {
            case TranscriptEvent.AgentText t -> {
                if (last != null && last.text != null && !last.thought) {
                    last.text.append(t.text());
                } else if (!t.text().isEmpty()) {
                    into.add(new Pending(t.text(), false, t.at()));
                }
            }
            case TranscriptEvent.Thought t -> {
                if (last != null && last.text != null && last.thought) {
                    last.text.append(t.text());
                } else if (!t.text().isEmpty()) {
                    into.add(new Pending(t.text(), true, TranscriptEvent.UNKNOWN_TIME));
                }
            }
            case TranscriptEvent.ToolCall c -> {
                Pending kept = calls.get(c.call().id());
                if (kept != null && kept.event instanceof TranscriptEvent.ToolCall before) {
                    AcpJson.ToolCall merged = TranscriptEvent.ToolCall.merged(before.call(), c.call());
                    kept.event = new TranscriptEvent.ToolCall(merged);
                } else {
                    Pending p = new Pending(c);
                    calls.put(c.call().id(), p);
                    into.add(p);
                }
            }
            case TranscriptEvent.PlanText t -> {
                Pending kept = planTexts.get(t.planId());
                if (kept != null) {
                    kept.event = t;
                } else if (TranscriptLog.keeps(t)) {
                    Pending p = new Pending(t);
                    planTexts.put(t.planId(), p);
                    into.add(p);
                }
            }
            case TranscriptEvent.PermissionSettled settled
            when questions.containsKey(settled.id()) -> {
                // A question answered or declined: what was picked, so its card shows answered again. A secret
                // answer (a password a form asks for) is not kept.
                java.util.List<com.editora.agent.AcpQuestions.Question> asked = questions.remove(settled.id());
                if (TranscriptLog.line(settled, s -> s) == null) {
                    return; // ended unanswered: the reader shows it so
                }
                into.add(new Pending(new TranscriptEvent.PermissionSettled(
                        settled.id(),
                        com.editora.agent.AcpQuestions.withoutSecrets(
                                asked == null ? java.util.List.of() : asked, settled.optionId()))));
            }
            case TranscriptEvent.PermissionSettled settled -> {
                // A plan request answered: how, as a line of its own, so its card shows answered again (C12).
                AcpJson.PermissionRequest plan = plans.remove(settled.id());
                TranscriptEvent.PlanOutcome outcome = plan == null ? null : outcomeOf(plan, settled.optionId());
                if (outcome == null || !answered.add(settled.id())) {
                    return; // not a plan, ended unanswered, or its answer was written already
                }
                into.add(new Pending(new TranscriptEvent.PlanAnswered(settled.id(), outcome)));
            }
            default -> {
                if (!TranscriptLog.keeps(event)) {
                    return; // state and settled requests: not the log's
                }
                if (event instanceof TranscriptEvent.Permission p && p.request().isQuestion()) {
                    questions.put(p.id(), p.request().questions());
                } else if (event instanceof TranscriptEvent.Permission p
                        && AdePlanApproval.isPlanRequest(p.request())) {
                    plans.put(p.id(), p.request());
                } else if (event instanceof TranscriptEvent.PlanAnswered a) {
                    answered.add(a.id()); // said exactly (Approve only, Implement): later than one read from an option
                }
                into.add(new Pending(event));
            }
        }
        flushSoon.request();
    }

    /** The agent's last message named since the last kept: written before the next prompt, or as the turn ends. */
    private TranscriptEvent.@Nullable MessageMark pendingMark;

    /** Keeps {@link #pendingMark}, if any, as the next line. */
    private void keepMark() {
        TranscriptEvent.MessageMark mark = pendingMark;
        if (mark != null) {
            pendingMark = null;
            (replaying ? replay : live).add(new Pending(mark));
        }
    }

    /** Hands what is kept to the sink now. */
    void flush() {
        flushSoon.cancel();
        handOver();
    }

    private void handOver() {
        if (live.isEmpty() && replay.isEmpty()) {
            return;
        }
        List<TranscriptEvent> replayEntries = resolved(replay);
        List<TranscriptEvent> liveEntries = resolved(live);
        replay.clear();
        live.clear();
        calls.clear();
        planTexts.clear();
        if (!replayEntries.isEmpty() || !liveEntries.isEmpty()) {
            sink.write(new Batch(replayEntries, liveEntries, redact));
        }
    }

    private static List<TranscriptEvent> resolved(List<Pending> entries) {
        List<TranscriptEvent> out = new ArrayList<>(entries.size());
        for (Pending p : entries) {
            TranscriptEvent e = p.resolved();
            if (TranscriptLog.keeps(e)) {
                out.add(e);
            }
        }
        return out;
    }

    /** Hands over what is kept and stops: the model is told nothing more. */
    void close() {
        if (closed) {
            return;
        }
        flush();
        closed = true;
        TranscriptModel m = model.get();
        if (m != null) {
            m.detach(this);
        }
    }

    /** The model it writes, or null once it was collected (tests). */
    @Nullable
    TranscriptModel model() {
        return model.get();
    }
}
