package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import javafx.application.Platform;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.config.SharedConfig;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionContinuity;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

/**
 * Each ADE chat's Decisions, queued prompts and prompt recall, kept beside its log so that neither a compaction nor a
 * restart loses them (H9 of docs/ade-harness-wants.md; docs/ade-sessions.md, "Decisions"). One for the app
 * ({@link #of}), as a chat's file is one: every ADE window reads and changes the same.
 *
 * <p>A chat's file ({@link SessionContinuity}) is read the first time the chat is asked about ({@link #load}), on the
 * catalog's write chain, and written there each time it changes, whole: never on the FX thread, never per keystroke
 * (a decision, a pin, a prompt sent or queued). A change made before the read ends is applied to what was read.
 *
 * <p>What the user decided is heard from the chat's transcript as it happens ({@link #heard}, from its log's writer,
 * so a transcript read back or played again is not heard twice): a question answered, a plan approved or rejected, a
 * permission allowed for good or refused. A message of the user's is pinned from its hover row ({@link #pin}). When the
 * agent compacts its context, the next prompt carries the list once ({@link #takeNote}). FX thread.
 */
final class AdeDecisions {

    /** Where the files are read and written: the catalog's write chain, off the FX thread. */
    interface Store {
        /** Reads chat {@code id}'s file and gives it to {@code then} on the FX thread. */
        void read(String id, Consumer<SessionContinuity> then);

        /** Writes {@code kept} as chat {@code id}'s file (removed when empty), after the reads and writes before it. */
        void write(String id, SessionContinuity kept);
    }

    /** The app's one, its files in {@code shared}'s session catalog folder. */
    static AdeDecisions of(SharedConfig shared) {
        return shared.kept(AdeDecisions.class, s -> new AdeDecisions(catalogStore(SessionCatalogs.of(s))));
    }

    /** A store on {@code catalogs}' write chain. */
    static Store catalogStore(SessionCatalogs catalogs) {
        return new Store() {
            @Override
            public void read(String id, Consumer<SessionContinuity> then) {
                catalogs.run(c -> {
                    SessionContinuity read = SessionRecord.isValidId(id)
                            ? SessionContinuity.read(c.continuityFile(id))
                            : SessionContinuity.EMPTY;
                    Platform.runLater(() -> then.accept(read));
                });
            }

            @Override
            public void write(String id, SessionContinuity kept) {
                catalogs.run(c -> writeTo(c, id, kept));
            }
        };
    }

    /** Writes {@code kept} for chat {@code id}: nothing for a chat the catalog no longer has (deleted meanwhile). */
    static void writeTo(SessionCatalog catalog, String id, SessionContinuity kept) {
        if (!SessionRecord.isValidId(id) || catalog.find(id).isEmpty()) {
            return;
        }
        try {
            kept.write(catalog.continuityFile(id));
        } catch (java.io.IOException e) {
            java.util.logging.Logger.getLogger(AdeDecisions.class.getName())
                    .log(java.util.logging.Level.WARNING, "A session's decisions could not be written", e);
        }
    }

    private final Store store;

    /** What each chat keeps, by catalog id: once read, as it is now; before, the changes made meanwhile on nothing. */
    private final Map<String, SessionContinuity> kept = new HashMap<>();

    /** The chats whose file was read. */
    private final java.util.Set<String> read = new java.util.HashSet<>();

    /** Changes made to a chat before its file was read, applied to what is read, in order. */
    private final Map<String, List<UnaryOperator<SessionContinuity>>> early = new HashMap<>();

    /** What waits for a chat's file to be read. */
    private final Map<String, List<Consumer<SessionContinuity>>> waiting = new HashMap<>();

    /** What each chat's transcript asked and has not had answered: how a later answer reads. */
    private final Map<String, Capture> captures = new HashMap<>();

    /** Told, with the chat's id, each time a chat's decisions change (the Plan pane). */
    private final List<Consumer<String>> listeners = new ArrayList<>();

    AdeDecisions(Store store) {
        this.store = store;
    }

    /**
     * Gives {@code then} what chat {@code id} keeps, once its file was read (at once when it was): the queue to show
     * again and the prompts Up recalls. The first call reads it.
     */
    void load(String id, Consumer<SessionContinuity> then) {
        if (read.contains(id)) {
            then.accept(of(id));
            return;
        }
        List<Consumer<SessionContinuity>> queued = waiting.computeIfAbsent(id, k -> new ArrayList<>());
        queued.add(then);
        if (queued.size() > 1) {
            return; // being read
        }
        store.read(id, fromDisk -> {
            SessionContinuity now = fromDisk;
            List<UnaryOperator<SessionContinuity>> changes = early.remove(id);
            if (changes != null) {
                for (UnaryOperator<SessionContinuity> change : changes) {
                    now = change.apply(now);
                }
            }
            read.add(id);
            kept.put(id, now);
            if (!now.equals(fromDisk)) {
                store.write(id, now);
            }
            if (changes != null) {
                changed(id);
            }
            List<Consumer<SessionContinuity>> told = waiting.remove(id);
            SessionContinuity given = now;
            if (told != null) {
                told.forEach(t -> t.accept(given));
            }
        });
    }

    /** What chat {@code id} keeps as known now: before its file is read, only what changed since. */
    SessionContinuity of(String id) {
        return kept.getOrDefault(id, SessionContinuity.EMPTY);
    }

    /** Whether chat {@code id}'s file was read. */
    boolean isRead(String id) {
        return read.contains(id);
    }

    /**
     * Changes what chat {@code id} keeps by {@code change}: written when it changed anything, once the file was read
     * (before, it is applied to what is read). Returns what it keeps now.
     */
    SessionContinuity update(String id, UnaryOperator<SessionContinuity> change) {
        SessionContinuity was = of(id);
        SessionContinuity now = change.apply(was);
        if (now.equals(was)) {
            return was;
        }
        kept.put(id, now);
        if (read.contains(id)) {
            store.write(id, now);
        } else {
            early.computeIfAbsent(id, k -> new ArrayList<>()).add(change);
            load(id, c -> {}); // the file is read, and what was changed meanwhile goes on it
        }
        if (!now.decisions().equals(was.decisions())) {
            changed(id);
        }
        return now;
    }

    /** Has {@code listener} told, with a chat's id, each time its decisions change; the result stops it. */
    Runnable listen(Consumer<String> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void changed(String id) {
        for (Consumer<String> l : List.copyOf(listeners)) {
            l.accept(id);
        }
    }

    // --- what the chat's transcript says ---------------------------------------------------------------

    /**
     * Chat {@code id}'s transcript showed {@code event} as it happened (not read back from its log, not played again by
     * its agent): a decision it makes is kept, a compaction makes the next prompt carry the list, and a prompt of the
     * user's is one more for Up.
     */
    void heard(String id, TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.Compacted _ -> update(id, SessionContinuity::compacted);
            case TranscriptEvent.UserPrompt p when !p.fromAutofix() -> update(id, c -> c.recalled(p.text()));
            case TranscriptEvent.Cleared _ -> captures.remove(id); // a new session: nothing asked waits
            default -> {
                SessionContinuity.Decision d =
                        captures.computeIfAbsent(id, k -> new Capture()).heard(event, System.currentTimeMillis());
                if (d != null) {
                    update(id, c -> c.withDecision(d));
                }
            }
        }
    }

    /** The chat was let go of (closed for good, deleted): what it asked is forgotten. */
    void forget(String id) {
        captures.remove(id);
    }

    /**
     * Pins {@code text}, a message of the user's in chat {@code id}, into its Decisions (D6). False when it was pinned
     * already, or says nothing.
     */
    boolean pin(String id, String text) {
        if (text.isBlank() || of(id).has(SessionContinuity.Kind.PINNED, text)) {
            return false;
        }
        update(
                id,
                c -> c.withDecision(new SessionContinuity.Decision(
                        SessionContinuity.Kind.PINNED, text, System.currentTimeMillis())));
        return true;
    }

    /** Whether {@code text} is pinned in chat {@code id}'s Decisions. */
    boolean pinned(String id, String text) {
        return of(id).has(SessionContinuity.Kind.PINNED, text);
    }

    /** Takes decision {@code d} out of chat {@code id}'s list (the Plan pane's ×). */
    void remove(String id, SessionContinuity.Decision d) {
        update(id, c -> c.withoutDecision(d));
    }

    /**
     * The note the next prompt of chat {@code id} carries after a compaction, or null when none is due: taken, so the
     * list goes once per compaction.
     */
    @Nullable
    String takeNote(String id) {
        SessionContinuity c = of(id);
        if (!c.notePending()) {
            return null;
        }
        String note = c.note();
        update(id, SessionContinuity::noteSent);
        return note;
    }

    // --- the queue and recall ------------------------------------------------------------------------

    /** Keeps {@code queued} as chat {@code id}'s queue. */
    void queueChanged(String id, List<AgentPanel.Outgoing> queued) {
        List<SessionContinuity.QueuedPrompt> out = new ArrayList<>(queued.size());
        for (AgentPanel.Outgoing o : queued) {
            out.add(queuedOf(o));
        }
        update(id, c -> c.withQueue(out));
    }

    /** {@code prompt} as its file keeps it. Pure. */
    static SessionContinuity.QueuedPrompt queuedOf(AgentPanel.Outgoing prompt) {
        List<SessionContinuity.Attached> attached = new ArrayList<>();
        for (AgentMention m : prompt.mentions()) {
            attached.add(new SessionContinuity.Attached(
                    m.kind().name(),
                    m.label(),
                    m.detail(),
                    m.path() == null ? null : m.path().toString(),
                    m.line(),
                    m.text()));
        }
        return new SessionContinuity.QueuedPrompt(prompt.text(), prompt.context(), attached);
    }

    /** {@code kept} as the prompt it was; an attachment of a kind this build does not know is left out. Pure. */
    static AgentPanel.Outgoing outgoingOf(SessionContinuity.QueuedPrompt kept) {
        List<AgentMention> mentions = new ArrayList<>();
        for (SessionContinuity.Attached a : kept.attached()) {
            AgentMention.Kind kind;
            try {
                kind = AgentMention.Kind.valueOf(a.kind());
            } catch (IllegalArgumentException e) {
                continue;
            }
            java.nio.file.Path path;
            try {
                path = a.path() == null ? null : java.nio.file.Path.of(a.path());
            } catch (RuntimeException e) {
                continue; // a path this system cannot name
            }
            mentions.add(new AgentMention(kind, a.label(), a.detail(), path, a.line(), a.text()));
        }
        return new AgentPanel.Outgoing(kept.text(), mentions, kept.context());
    }

    // --- capture ------------------------------------------------------------------------------------

    /**
     * What one chat's transcript asked and how it was answered, read into decisions. Pure: it keeps the requests not
     * answered yet (at most {@link #MAX_ASKED}) and the turn's last reply (a plan that ended a turn in plan mode is
     * that reply).
     */
    static final class Capture {
        /** The most requests kept waiting for their answer. */
        static final int MAX_ASKED = 32;

        /** The most characters of the turn's reply kept, for a plan that is the reply above. */
        static final int MAX_REPLY = SessionContinuity.MAX_DECISION_CHARS;

        private final Map<Long, AcpJson.PermissionRequest> asked = new LinkedHashMap<>(8, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, AcpJson.PermissionRequest> eldest) {
                return size() > MAX_ASKED;
            }
        };

        /** Plans waiting for approval (a turn that ended in plan mode), by id: their text. */
        private final Map<Long, String> plans = new LinkedHashMap<>(4, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, String> eldest) {
                return size() > MAX_ASKED;
            }
        };

        /** The start of the turn's last reply, at most {@link #MAX_REPLY} characters. */
        private final StringBuilder reply = new StringBuilder();

        private boolean replyEnded = true;

        /** The decision {@code event} makes, made at {@code now}; null for none. */
        SessionContinuity.@Nullable Decision heard(TranscriptEvent event, long now) {
            switch (event) {
                case TranscriptEvent.AgentText t -> {
                    if (replyEnded) {
                        reply.setLength(0);
                        replyEnded = false;
                    }
                    if (reply.length() < MAX_REPLY) {
                        reply.append(t.text(), 0, Math.min(t.text().length(), MAX_REPLY - reply.length()));
                    }
                    return null;
                }
                case TranscriptEvent.ToolCall _, TranscriptEvent.UserPrompt _ -> {
                    replyEnded = true;
                    return null;
                }
                case TranscriptEvent.Permission p -> {
                    replyEnded = true;
                    asked.put(p.id(), p.request());
                    return null;
                }
                case TranscriptEvent.PlanWait w -> {
                    plans.put(w.id(), w.text().isBlank() ? reply.toString() : w.text());
                    return null;
                }
                case TranscriptEvent.PlanAnswered a -> {
                    String plan = plans.remove(a.id());
                    if (plan == null) {
                        return null; // a plan request's: its settled answer said it
                    }
                    return planDecision(plan, a.outcome(), now);
                }
                case TranscriptEvent.PermissionSettled s -> {
                    AcpJson.PermissionRequest request = asked.remove(s.id());
                    String option = s.optionId();
                    return request == null || option == null ? null : settled(request, option, now);
                }
                default -> {
                    return null;
                }
            }
        }

        /** The decision a request answered with {@code option} makes, or null (allowed once: nothing that stands). */
        private static SessionContinuity.@Nullable Decision settled(
                AcpJson.PermissionRequest request, String option, long now) {
            if (request.isQuestion()) {
                java.util.Map<String, String> answers = AcpQuestions.answersOf(option);
                if (answers == null || answers.isEmpty()) {
                    return null; // declined: the user's reply, if any, is a prompt they can pin
                }
                List<AcpQuestions.Question> questions = request.questions();
                String text = answerText(questions, answers);
                return new SessionContinuity.Decision(SessionContinuity.Kind.ANSWER, text, now);
            }
            AcpJson.PermissionOption chosen = null;
            for (AcpJson.PermissionOption o : request.options()) {
                if (o.optionId().equals(option)) {
                    chosen = o;
                }
            }
            if (chosen == null) {
                return null;
            }
            if (AdePlanApproval.isPlanRequest(request)) {
                return planDecision(AdePlanApproval.planText(request), AdePlanApproval.outcomeOf(chosen), now);
            }
            String what = request.title();
            return switch (chosen.kind()) {
                case "allow_always" -> new SessionContinuity.Decision(SessionContinuity.Kind.ALLOWED, what, now);
                case "reject_once", "reject_always" ->
                    new SessionContinuity.Decision(SessionContinuity.Kind.REFUSED, what, now);
                default -> null; // allowed once: it does not stand
            };
        }

        /** "Which database? Postgres · Tests? Unit": each question and what was answered. */
        static String answerText(List<AcpQuestions.Question> questions, java.util.Map<String, String> answers) {
            StringBuilder out = new StringBuilder();
            for (AcpQuestions.Question q : questions) {
                String a = answers.get(q.question());
                if (a == null || a.isBlank()) {
                    continue;
                }
                if (!out.isEmpty()) {
                    out.append(" · ");
                }
                out.append(q.question().strip()).append(" → ").append(a.strip());
            }
            return out.isEmpty() ? AcpQuestions.summary(questions, answers) : out.toString();
        }

        private static SessionContinuity.@Nullable Decision planDecision(
                String plan, TranscriptEvent.PlanOutcome outcome, long now) {
            SessionContinuity.Kind kind = switch (outcome) {
                case IMPLEMENT, APPROVE -> SessionContinuity.Kind.PLAN_APPROVED;
                case REJECT -> SessionContinuity.Kind.PLAN_REJECTED;
                case LEFT -> null;
            };
            return kind == null ? null : new SessionContinuity.Decision(kind, plan, now);
        }
    }
}
