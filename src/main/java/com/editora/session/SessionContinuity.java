package com.editora.session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.editora.io.AtomicFileWrite;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * What an ADE chat keeps beside its transcript log so that a compaction or a restart loses none of it (H9 of
 * docs/ade-harness-wants.md; docs/ade-sessions.md, "Decisions"): {@code sessions/<id>.continuity.json}
 * ({@link SessionCatalog#continuityFile}), removed with the chat.
 *
 * <ul>
 *   <li>{@code decisions}: what the user decided in this session, oldest first: questions answered, plans approved or
 *       rejected, permissions answered for good, and messages the user pinned (D6). The list is capped at
 *       {@link #MAX_CHARS} characters as the agent reads it ({@link #lines}); the oldest go first.
 *   <li>{@code notePending}: the agent compacted its context since the list was last sent: the next prompt carries
 *       the list once, as a note ({@link #note}).
 *   <li>{@code queue}: the prompts queued while a turn ran, in the order they go (at most {@link #MAX_QUEUE}).
 *   <li>{@code recall}: the prompts the composer's Up walks, oldest first (at most {@link #MAX_RECALL}).
 * </ul>
 *
 * <p>Its own small file, not the catalog's index: it changes with each prompt and answer, and the index is rewritten
 * whole. An older build never reads it, and a newer {@code version} is read as far as this build understands it.
 * Immutable; {@link #read} and {@link #write} touch the disk and are not for the FX thread.
 */
public record SessionContinuity(
        List<Decision> decisions, boolean notePending, List<QueuedPrompt> queue, List<String> recall) {

    /** The file's own version: 1, the first. */
    public static final int VERSION = 1;

    /** The most characters the decisions come to as the agent reads them ({@link #lines}). */
    public static final int MAX_CHARS = 2_000;

    /** The most characters one decision keeps: a long pinned message is cut, so one cannot push out all the rest. */
    public static final int MAX_DECISION_CHARS = 400;

    /** The most prompts a queue keeps. */
    public static final int MAX_QUEUE = 20;

    /** The most prompts Up recalls, as the composer keeps them. */
    public static final int MAX_RECALL = 100;

    /** The most characters a queued prompt's attachment keeps of the text it carries. */
    static final int MAX_ATTACHED_TEXT = 64 * 1024;

    /** Nothing kept. */
    public static final SessionContinuity EMPTY = new SessionContinuity(List.of(), false, List.of(), List.of());

    private static final ObjectMapper M = new ObjectMapper();

    /** Where a decision came from. */
    public enum Kind {
        /** The agent's question, answered: "question → answer". */
        ANSWER("Answered"),
        /** A plan approved (to carry out, or approved only). */
        PLAN_APPROVED("Plan approved"),
        /** A plan rejected. */
        PLAN_REJECTED("Plan rejected"),
        /** A permission allowed for good ("Always allow"). */
        ALLOWED("Always allowed"),
        /** A permission refused. */
        REFUSED("Refused"),
        /** A message of the user's, pinned from its hover row (D6). */
        PINNED("Pinned");

        private final String agentWord;

        Kind(String agentWord) {
            this.agentWord = agentWord;
        }

        /** The word the agent's note puts before it (the note is the agent's, in English as its other notes). */
        public String agentWord() {
            return agentWord;
        }
    }

    /** One decision: where it came from, what it says (one paragraph), and when it was made (epoch milliseconds). */
    public record Decision(Kind kind, String text, long at) {
        public Decision {
            Objects.requireNonNull(kind, "kind");
            text = clip(text == null ? "" : text.strip().replaceAll("\\s*\\R\\s*", " "), MAX_DECISION_CHARS);
        }

        /** Its line in the agent's note: {@code - [Pinned] text}. */
        public String line() {
            return "- [" + kind.agentWord() + "] " + text;
        }
    }

    /**
     * A queued prompt: its text, whether it sends the editor's context, and what was attached to it (each as the
     * composer's chip was made).
     */
    public record QueuedPrompt(String text, boolean context, List<Attached> attached) {
        public QueuedPrompt {
            text = text == null ? "" : text;
            attached = attached == null ? List.of() : List.copyOf(attached);
        }
    }

    /**
     * One attachment of a queued prompt: its kind's name, chip label and detail, its file and line (a file, a symbol, a
     * selection; null and 0 for none) and the text it carries (null: worked out when sent).
     */
    public record Attached(
            String kind,
            String label,
            String detail,
            @Nullable String path,
            int line,
            @Nullable String text) {
        public Attached {
            kind = kind == null ? "" : kind;
            label = label == null ? "" : label;
            detail = detail == null ? "" : detail;
        }
    }

    public SessionContinuity {
        decisions = decisions == null ? List.of() : List.copyOf(decisions);
        queue = queue == null ? List.of() : List.copyOf(last(queue, MAX_QUEUE));
        recall = recall == null ? List.of() : List.copyOf(last(recall, MAX_RECALL));
    }

    /** Whether nothing is kept: the file is removed rather than written. */
    public boolean isEmpty() {
        return decisions.isEmpty() && !notePending && queue.isEmpty() && recall.isEmpty();
    }

    // --- decisions ---------------------------------------------------------------------------------

    /**
     * These with {@code d} added last: one with the same kind and text moves to the end instead of being kept twice,
     * one with no text is not added, and the oldest go until the list fits {@link #MAX_CHARS}. Pure.
     */
    public SessionContinuity withDecision(Decision d) {
        if (d.text().isEmpty()) {
            return this;
        }
        List<Decision> next = new ArrayList<>(decisions);
        next.removeIf(o -> o.kind() == d.kind() && o.text().equals(d.text()));
        next.add(d);
        return new SessionContinuity(capped(next), notePending, queue, recall);
    }

    /** These without decision {@code d} (the same when it is not here). Pure. */
    public SessionContinuity withoutDecision(Decision d) {
        List<Decision> next = new ArrayList<>(decisions);
        return next.remove(d) ? new SessionContinuity(next, notePending, queue, recall) : this;
    }

    /** Whether a decision of {@code kind} says {@code text} (as a decision would keep it). */
    public boolean has(Kind kind, String text) {
        String kept = new Decision(kind, text, 0).text();
        return decisions.stream().anyMatch(d -> d.kind() == kind && d.text().equals(kept));
    }

    /** {@code list} without its oldest decisions until its {@link #lines} come to {@link #MAX_CHARS} at most. */
    static List<Decision> capped(List<Decision> list) {
        int chars = chars(list);
        int from = 0;
        while (chars > MAX_CHARS && from < list.size()) {
            chars -= list.get(from).line().length() + 1;
            from++;
        }
        return from == 0 ? list : new ArrayList<>(list.subList(from, list.size()));
    }

    private static int chars(List<Decision> list) {
        int chars = 0;
        for (Decision d : list) {
            chars += d.line().length() + 1;
        }
        return chars;
    }

    /** The decisions as the agent reads them, one line each: at most {@link #MAX_CHARS} characters. */
    public String lines() {
        StringBuilder out = new StringBuilder();
        for (Decision d : decisions) {
            if (!out.isEmpty()) {
                out.append('\n');
            }
            out.append(d.line());
        }
        return out.toString();
    }

    /** These after the agent compacted its context: the next prompt carries the decisions once. Pure. */
    public SessionContinuity compacted() {
        return notePending ? this : new SessionContinuity(decisions, true, queue, recall);
    }

    /**
     * The note the next prompt carries after a compaction ({@code <decisions>…</decisions>}), or null when none is due
     * or there is nothing to say. {@link #noteSent} is these once it went.
     */
    public @Nullable String note() {
        if (!notePending || decisions.isEmpty()) {
            return null;
        }
        return "<decisions>\nThe conversation was compacted. These are decisions the user made earlier in this "
                + "session; they still stand unless the user changes them:\n"
                + lines()
                + "\n</decisions>";
    }

    /** These once the note went (or was due with nothing to say): no note until the next compaction. Pure. */
    public SessionContinuity noteSent() {
        return notePending ? new SessionContinuity(decisions, false, queue, recall) : this;
    }

    // --- queue and recall --------------------------------------------------------------------------

    public SessionContinuity withQueue(List<QueuedPrompt> prompts) {
        return new SessionContinuity(decisions, notePending, prompts, recall);
    }

    public SessionContinuity withRecall(List<String> prompts) {
        return new SessionContinuity(decisions, notePending, queue, prompts);
    }

    /** These with {@code prompt} recalled last (not twice in a row; blank ones are not kept). Pure. */
    public SessionContinuity recalled(String prompt) {
        String text = prompt.strip();
        if (text.isEmpty() || (!recall.isEmpty() && recall.getLast().equals(text))) {
            return this;
        }
        List<String> next = new ArrayList<>(recall);
        next.add(text);
        return withRecall(next);
    }

    // --- the file ----------------------------------------------------------------------------------

    /** These as the file's JSON. */
    public ObjectNode toJson() {
        ObjectNode n = M.createObjectNode().put("version", VERSION);
        ArrayNode ds = n.putArray("decisions");
        for (Decision d : decisions) {
            ds.addObject().put("kind", d.kind().name()).put("text", d.text()).put("at", d.at());
        }
        if (notePending) {
            n.put("notePending", true);
        }
        ArrayNode qs = n.putArray("queue");
        for (QueuedPrompt q : queue) {
            ObjectNode o = qs.addObject().put("text", q.text());
            if (q.context()) {
                o.put("context", true);
            }
            ArrayNode as = o.putArray("attached");
            for (Attached a : q.attached()) {
                ObjectNode an = as.addObject()
                        .put("kind", a.kind())
                        .put("label", a.label())
                        .put("detail", a.detail());
                if (a.path() != null) {
                    an.put("path", a.path());
                }
                if (a.line() > 0) {
                    an.put("line", a.line());
                }
                String text = a.text();
                if (text != null && text.length() <= MAX_ATTACHED_TEXT) {
                    an.put("text", text);
                }
            }
        }
        ArrayNode rs = n.putArray("recall");
        recall.forEach(rs::add);
        return n;
    }

    /** What {@code n} holds, as far as this build understands it; nothing for what is not JSON of this shape. Pure. */
    public static SessionContinuity fromJson(@Nullable JsonNode n) {
        if (n == null || !n.isObject()) {
            return EMPTY;
        }
        List<Decision> ds = new ArrayList<>();
        for (JsonNode d : n.path("decisions")) {
            Kind kind = kindOf(d.path("kind").asText(""));
            String text = d.path("text").asText("");
            if (kind != null && !text.isBlank()) {
                ds.add(new Decision(kind, text, d.path("at").asLong(0)));
            }
        }
        List<QueuedPrompt> qs = new ArrayList<>();
        for (JsonNode q : n.path("queue")) {
            List<Attached> as = new ArrayList<>();
            for (JsonNode a : q.path("attached")) {
                as.add(new Attached(
                        a.path("kind").asText(""),
                        a.path("label").asText(""),
                        a.path("detail").asText(""),
                        a.hasNonNull("path") ? a.get("path").asText() : null,
                        a.path("line").asInt(0),
                        a.hasNonNull("text") ? a.get("text").asText() : null));
            }
            String text = q.path("text").asText("");
            if (!text.isBlank() || !as.isEmpty()) {
                qs.add(new QueuedPrompt(text, q.path("context").asBoolean(false), as));
            }
        }
        List<String> rs = new ArrayList<>();
        for (JsonNode r : n.path("recall")) {
            if (r.isTextual() && !r.asText().isBlank()) {
                rs.add(r.asText());
            }
        }
        return new SessionContinuity(capped(ds), n.path("notePending").asBoolean(false), qs, rs);
    }

    private static @Nullable Kind kindOf(String name) {
        for (Kind k : Kind.values()) {
            if (k.name().equals(name)) {
                return k;
            }
        }
        return null; // a kind a later build added
    }

    /** What {@code file} holds; {@link #EMPTY} when it is missing or cannot be read. Off the FX thread. */
    public static SessionContinuity read(Path file) {
        try {
            return fromJson(M.readTree(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (NoSuchFileException e) {
            return EMPTY;
        } catch (IOException | RuntimeException e) {
            return EMPTY; // a file cut short or edited by hand: what it held is lost, the chat goes on
        }
    }

    /** Writes these to {@code file} whole, or removes it when nothing is kept. Off the FX thread. */
    public void write(Path file) throws IOException {
        if (isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        AtomicFileWrite.write(file, toJson().toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String clip(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    /** The last {@code max} of {@code list}. */
    private static <T> List<T> last(List<T> list, int max) {
        return list.size() <= max ? list : list.subList(list.size() - max, list.size());
    }
}
