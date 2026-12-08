package com.editora.collab;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Writes and reads {@link CollabMessage}s as JSON text, one message per frame. What arrives comes from another
 * machine, so reading is strict: a missing or mistyped field, a negative revision, an empty or oversized id, a
 * malformed operation or selection is refused with {@link MalformedMessageException}, never half-read.
 *
 * <p>An operation is a JSON array in the {@code ot.js} shape: a positive number keeps that many characters, a
 * negative one deletes that many, a string inserts itself — {@code [5, "abc", -2, 10]}. A selection is an array
 * of {@code [anchor, head]} pairs. Built on Jackson's tree model, so nothing is bound by reflection.
 */
public final class CollabCodec {

    /** The version of this message format; a session's handshake compares it. */
    public static final int PROTOCOL = 1;

    /** The most parts one operation may have. */
    public static final int MAX_PARTS = 100_000;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private CollabCodec() {}

    /** A message that could not be read. */
    public static final class MalformedMessageException extends Exception {
        @java.io.Serial
        private static final long serialVersionUID = 1L;

        public MalformedMessageException(String message) {
            super(message);
        }
    }

    public static String encode(CollabMessage message) {
        ObjectNode o = MAPPER.createObjectNode();
        switch (message) {
            case CollabMessage.Submit m -> {
                o.put("t", "submit").put("d", m.doc()).put("r", m.revision()).put("s", m.seq());
                o.set("op", op(m.op()));
                if (m.selection() != null) {
                    o.set("sel", selection(m.selection()));
                }
                if (m.as() != null) {
                    o.put("as", m.as());
                }
            }
            case CollabMessage.Ack m -> o.put("t", "ack").put("d", m.doc()).put("r", m.revision());
            case CollabMessage.Edit m -> {
                o.put("t", "edit").put("d", m.doc()).put("r", m.revision()).put("p", m.peer());
                o.set("op", op(m.op()));
                if (m.selection() != null) {
                    o.set("sel", selection(m.selection()));
                }
            }
            case CollabMessage.Presence m -> {
                o.put("t", "presence").put("d", m.doc()).put("r", m.revision()).put("p", m.peer());
                o.set("sel", selection(m.selection()));
            }
            case CollabMessage.Snapshot m ->
                o.put("t", "snapshot").put("d", m.doc()).put("r", m.revision()).put("text", m.text());
            case CollabMessage.Resync m -> o.put("t", "resync").put("d", m.doc());
            case CollabMessage.Gone m -> o.put("t", "gone").put("d", m.doc()).put("p", m.peer());
            case CollabMessage.Rejoin m ->
                o.put("t", "rejoin").put("d", m.doc()).put("r", m.revision());
            case CollabMessage.Resumed m ->
                o.put("t", "resumed").put("d", m.doc()).put("r", m.revision());
            case CollabMessage.Ended m -> o.put("t", "ended").put("d", m.doc());
            case CollabMessage.Ask m -> {
                o.put("t", "ask").put("d", m.doc()).put("r", m.revision()).put("i", m.id());
                o.put("w", m.what()).put("a", m.args());
                ArrayNode at = o.putArray("at");
                for (int p : m.at()) {
                    at.add(p);
                }
            }
            case CollabMessage.Answer m -> {
                o.put("t", "answer").put("d", m.doc()).put("r", m.revision()).put("i", m.id());
                if (m.result() != null) {
                    o.put("a", m.result());
                }
            }
            case CollabMessage.Language m ->
                o.put("t", "language").put("d", m.doc()).put("r", m.revision()).put("a", m.state());
        }
        try {
            return MAPPER.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("a tree of strings and numbers always writes", e);
        }
    }

    public static CollabMessage decode(String json) throws MalformedMessageException {
        JsonNode o;
        try {
            o = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new MalformedMessageException("not JSON: " + e.getOriginalMessage());
        }
        if (o == null || !o.isObject()) {
            throw new MalformedMessageException("not a JSON object");
        }
        String type = text(o, "t", 32);
        String doc = id(o, "d");
        return switch (type) {
            case "submit" ->
                new CollabMessage.Submit(
                        doc,
                        revision(o),
                        seq(o),
                        readOp(o.get("op")),
                        optionalSelection(o),
                        o.hasNonNull("as") ? AgentNames.clean(text(o, "as", AgentNames.MAX * 4)) : null);
            case "ack" -> new CollabMessage.Ack(doc, revision(o));
            case "edit" ->
                new CollabMessage.Edit(doc, revision(o), id(o, "p"), readOp(o.get("op")), optionalSelection(o));
            case "presence" -> new CollabMessage.Presence(doc, revision(o), id(o, "p"), readSelection(o.get("sel")));
            case "snapshot" -> new CollabMessage.Snapshot(doc, revision(o), snapshotText(o));
            case "resync" -> new CollabMessage.Resync(doc);
            case "gone" -> new CollabMessage.Gone(doc, id(o, "p"));
            case "rejoin" -> new CollabMessage.Rejoin(doc, revision(o));
            case "resumed" -> new CollabMessage.Resumed(doc, revision(o));
            case "ended" -> new CollabMessage.Ended(doc);
            case "ask" ->
                new CollabMessage.Ask(
                        doc,
                        askId(o),
                        revision(o),
                        text(o, "w", CollabMessage.MAX_WHAT),
                        positions(o),
                        text(o, "a", MAX_LANGUAGE));
            case "answer" ->
                new CollabMessage.Answer(
                        doc, askId(o), revision(o), o.hasNonNull("a") ? text(o, "a", MAX_LANGUAGE) : null);
            case "language" -> new CollabMessage.Language(doc, revision(o), text(o, "a", MAX_LANGUAGE));
            default -> throw new MalformedMessageException("unknown message type " + type);
        };
    }

    /** The longest language payload (a question's arguments, an answer, a document's problems) accepted. */
    public static final int MAX_LANGUAGE = 16 * 1024 * 1024;

    private static int askId(JsonNode o) throws MalformedMessageException {
        JsonNode i = o.get("i");
        if (i == null || !i.isInt() || i.intValue() < 0) {
            throw new MalformedMessageException("i is not a question's id");
        }
        return i.intValue();
    }

    private static int[] positions(JsonNode o) throws MalformedMessageException {
        JsonNode at = o.get("at");
        if (at == null || !at.isArray() || at.size() > CollabMessage.MAX_AT) {
            throw new MalformedMessageException("at is not an array of up to " + CollabMessage.MAX_AT + " positions");
        }
        int[] out = new int[at.size()];
        for (int k = 0; k < out.length; k++) {
            JsonNode p = at.get(k);
            if (!p.isInt() || p.intValue() < 0) {
                throw new MalformedMessageException("at holds something that is not a position");
            }
            out[k] = p.intValue();
        }
        return out;
    }

    // ---- the session's messages ----------------------------------------------------------------------------------

    private static final Set<String> SESSION_TYPES =
            Set.of("part", "list", "listing", "changed", "open", "refused", "save", "state", "focus", "people", "bye");

    /**
     * Where {@code frame} goes: the id of the document whose channel it belongs to, or null for a
     * {@link SessionMessage}. Reads only the type and the document id, not the rest (an edit's operation can be
     * long); the frame is read in full, strictly, where it goes.
     */
    public static @Nullable String route(String frame) throws MalformedMessageException {
        String type = null;
        String doc = null;
        try (JsonParser p = MAPPER.getFactory().createParser(frame)) {
            if (p.nextToken() != JsonToken.START_OBJECT) {
                throw new MalformedMessageException("not a JSON object");
            }
            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String field = p.currentName();
                JsonToken value = p.nextToken();
                if ("t".equals(field) && value == JsonToken.VALUE_STRING) {
                    type = p.getText();
                    if (SESSION_TYPES.contains(type)) {
                        return null;
                    }
                } else if ("d".equals(field) && value == JsonToken.VALUE_STRING) {
                    doc = p.getText();
                } else {
                    p.skipChildren();
                }
                if (type != null && doc != null) {
                    break;
                }
            }
        } catch (IOException e) {
            throw new MalformedMessageException("not JSON: " + e.getMessage());
        }
        if (type == null || doc == null || doc.isEmpty() || doc.length() > CollabMessage.MAX_ID) {
            throw new MalformedMessageException("no type or document");
        }
        return doc;
    }

    public static String encode(SessionMessage message) {
        ObjectNode o = MAPPER.createObjectNode();
        switch (message) {
            case SessionMessage.Part m -> o.put("t", "part").put("d", m.doc());
            case SessionMessage.ListDir m -> o.put("t", "list").put("d", m.dir());
            case SessionMessage.Listing m -> {
                o.put("t", "listing").put("d", m.dir());
                ArrayNode a = o.putArray("e");
                for (SessionMessage.Entry e : m.entries()) {
                    a.addArray().add(e.name()).add(e.folder());
                }
                if (m.refused() != null) {
                    o.put("why", m.refused());
                }
            }
            case SessionMessage.Changed m -> o.put("t", "changed").put("d", m.dir());
            case SessionMessage.Open m -> o.put("t", "open").put("d", m.doc());
            case SessionMessage.Refused m ->
                o.put("t", "refused").put("d", m.doc()).put("why", m.reason());
            case SessionMessage.Save m -> o.put("t", "save").put("d", m.doc());
            case SessionMessage.State m -> o.put("t", "state").put("d", m.doc()).put("dirty", m.dirty());
            case SessionMessage.Focus m -> {
                o.put("t", "focus");
                if (m.doc() != null) {
                    o.put("d", m.doc());
                }
            }
            case SessionMessage.Participants m -> {
                o.put("t", "people");
                ArrayNode a = o.putArray("p");
                for (SessionMessage.Who w : m.people()) {
                    ObjectNode who = a.addObject()
                            .put("n", w.name())
                            .put("host", w.host())
                            .put("viewer", w.viewer());
                    if (w.doc() != null) {
                        who.put("d", w.doc());
                    }
                    if (w.agentOf() != null) {
                        who.put("of", w.agentOf());
                    }
                }
            }
            case SessionMessage.Bye m -> o.put("t", "bye");
        }
        try {
            return MAPPER.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("a tree of strings and numbers always writes", e);
        }
    }

    public static SessionMessage decodeSession(String json) throws MalformedMessageException {
        JsonNode o;
        try {
            o = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new MalformedMessageException("not JSON: " + e.getOriginalMessage());
        }
        if (o == null || !o.isObject()) {
            throw new MalformedMessageException("not a JSON object");
        }
        String type = text(o, "t", 32);
        return switch (type) {
            case "part" -> new SessionMessage.Part(path(o, false));
            case "list" -> new SessionMessage.ListDir(path(o, true));
            case "listing" -> {
                JsonNode e = o.get("e");
                if (e == null || !e.isArray() || e.size() > SessionMessage.MAX_ENTRIES) {
                    throw new MalformedMessageException("e is not a list of entries");
                }
                List<SessionMessage.Entry> entries = new ArrayList<>(e.size());
                for (JsonNode entry : e) {
                    if (!entry.isArray()
                            || entry.size() != 2
                            || !entry.get(0).isTextual()
                            || !entry.get(1).isBoolean()
                            || !isName(entry.get(0).textValue())) {
                        throw new MalformedMessageException("an entry is not [name, folder]");
                    }
                    entries.add(new SessionMessage.Entry(
                            entry.get(0).textValue(), entry.get(1).booleanValue()));
                }
                JsonNode why = o.get("why");
                String refused = why == null || why.isNull() ? null : text(o, "why", 32);
                yield new SessionMessage.Listing(path(o, true), List.copyOf(entries), refused);
            }
            case "changed" -> new SessionMessage.Changed(path(o, true));
            case "open" -> new SessionMessage.Open(path(o, false));
            case "refused" -> new SessionMessage.Refused(path(o, false), text(o, "why", 32));
            case "save" -> new SessionMessage.Save(path(o, false));
            case "state" -> {
                JsonNode dirty = o.get("dirty");
                if (dirty == null || !dirty.isBoolean()) {
                    throw new MalformedMessageException("no dirty flag");
                }
                yield new SessionMessage.State(path(o, false), dirty.booleanValue());
            }
            case "focus" -> new SessionMessage.Focus(o.hasNonNull("d") ? path(o, false) : null);
            case "people" -> {
                JsonNode p = o.get("p");
                if (p == null || !p.isArray() || p.size() > SessionMessage.MAX_PARTICIPANTS) {
                    throw new MalformedMessageException("p is not a list of participants");
                }
                List<SessionMessage.Who> people = new ArrayList<>(p.size());
                for (JsonNode who : p) {
                    if (!who.isObject()
                            || !who.path("host").isBoolean()
                            || !who.path("viewer").isBoolean()) {
                        throw new MalformedMessageException("a participant is not {n, host, viewer}");
                    }
                    people.add(new SessionMessage.Who(
                            id(who, "n"),
                            who.get("host").booleanValue(),
                            who.get("viewer").booleanValue(),
                            who.hasNonNull("d") ? path(who, false) : null,
                            who.hasNonNull("of") ? id(who, "of") : null));
                }
                yield new SessionMessage.Participants(List.copyOf(people));
            }
            case "bye" -> new SessionMessage.Bye();
            default -> throw new MalformedMessageException("unknown session message " + type);
        };
    }

    /**
     * A file's or folder's path under the shared root ({@code d}): names joined by {@code /}, none of them empty,
     * {@code .} or {@code ..}, no backslash or NUL, never starting with {@code /}. The root is {@code ""}, allowed
     * only where a folder is meant.
     */
    private static String path(JsonNode o, boolean rootOk) throws MalformedMessageException {
        String s = text(o, "d", CollabMessage.MAX_ID);
        if (s.isEmpty()) {
            if (rootOk) {
                return s;
            }
            throw new MalformedMessageException("d is empty");
        }
        for (String name : s.split("/", -1)) {
            if (!isName(name)) {
                throw new MalformedMessageException("d is not a path under the shared root");
            }
        }
        return s;
    }

    /** Whether {@code name} is one file or folder name: not empty, not {@code .} or {@code ..}, no separators. */
    public static boolean isName(String name) {
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.length() > 255) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || c == 0) {
                return false;
            }
        }
        return true;
    }

    private static ArrayNode op(TextOp op) {
        ArrayNode a = MAPPER.createArrayNode();
        for (TextOp.Part p : op.parts()) {
            switch (p) {
                case TextOp.Retain r -> a.add(r.count());
                case TextOp.Insert s -> a.add(s.text());
                case TextOp.Delete d -> a.add(-d.count());
            }
        }
        return a;
    }

    private static ArrayNode selection(Selection s) {
        ArrayNode a = MAPPER.createArrayNode();
        for (Selection.Range r : s.ranges()) {
            a.addArray().add(r.anchor()).add(r.head());
        }
        return a;
    }

    private static TextOp readOp(@Nullable JsonNode node) throws MalformedMessageException {
        if (node == null || !node.isArray()) {
            throw new MalformedMessageException("op is not an array");
        }
        if (node.size() > MAX_PARTS) {
            throw new MalformedMessageException("op has " + node.size() + " parts");
        }
        TextOp.Builder b = TextOp.builder();
        try {
            for (JsonNode part : node) {
                if (part.isTextual()) {
                    if (part.textValue().isEmpty()) {
                        throw new MalformedMessageException("empty insert");
                    }
                    if (hasLoneSurrogate(part.textValue())) {
                        throw new MalformedMessageException("insert holds half of a surrogate pair");
                    }
                    if (part.textValue().indexOf('\r') >= 0) {
                        // The editor keeps lines with "\n" only and would drop it: the document would no longer
                        // be the length the edit says, and every later edit would fail.
                        throw new MalformedMessageException("insert holds a carriage return");
                    }
                    b.insert(part.textValue());
                } else if (part.isInt()) {
                    int n = part.intValue();
                    if (n == 0 || n == Integer.MIN_VALUE) {
                        throw new MalformedMessageException("op part " + n);
                    }
                    if (n > 0) {
                        b.retain(n);
                    } else {
                        b.delete(-n);
                    }
                } else {
                    throw new MalformedMessageException("op part is neither a whole number nor a string");
                }
            }
        } catch (ArithmeticException e) {
            throw new MalformedMessageException("op longer than a document can be");
        }
        return b.build();
    }

    /** Whether {@code s} has a surrogate without its other half (JSON's {@code \\uD83D} escapes can make one). */
    static boolean hasLoneSurrogate(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1))) {
                    return true;
                }
                i++;
            } else if (Character.isLowSurrogate(c)) {
                return true;
            }
        }
        return false;
    }

    private static @Nullable Selection optionalSelection(JsonNode o) throws MalformedMessageException {
        JsonNode sel = o.get("sel");
        return sel == null || sel.isNull() ? null : readSelection(sel);
    }

    private static Selection readSelection(@Nullable JsonNode node) throws MalformedMessageException {
        if (node == null || !node.isArray() || node.isEmpty() || node.size() > Selection.MAX_RANGES) {
            throw new MalformedMessageException("sel is not an array of 1.." + Selection.MAX_RANGES + " ranges");
        }
        List<Selection.Range> ranges = new ArrayList<>(node.size());
        for (JsonNode r : node) {
            if (!r.isArray() || r.size() != 2 || !r.get(0).isInt() || !r.get(1).isInt()) {
                throw new MalformedMessageException("a range is not [anchor, head]");
            }
            int anchor = r.get(0).intValue();
            int head = r.get(1).intValue();
            if (anchor < 0 || head < 0) {
                throw new MalformedMessageException("negative position");
            }
            ranges.add(new Selection.Range(anchor, head));
        }
        return new Selection(ranges);
    }

    private static long seq(JsonNode o) throws MalformedMessageException {
        JsonNode s = o.get("s");
        if (s == null || !s.canConvertToLong() || !s.isIntegralNumber() || s.longValue() < 1) {
            throw new MalformedMessageException("s is not a sequence number");
        }
        return s.longValue();
    }

    private static int revision(JsonNode o) throws MalformedMessageException {
        JsonNode r = o.get("r");
        if (r == null || !r.isInt() || r.intValue() < 0) {
            throw new MalformedMessageException("r is not a revision");
        }
        return r.intValue();
    }

    private static String id(JsonNode o, String field) throws MalformedMessageException {
        String s = text(o, field, CollabMessage.MAX_ID);
        if (s.isEmpty()) {
            throw new MalformedMessageException(field + " is empty");
        }
        return s;
    }

    /** A snapshot's text: like an insert's, never with a carriage return (the editor would drop it). */
    private static String snapshotText(JsonNode o) throws MalformedMessageException {
        String t = text(o, "text", Integer.MAX_VALUE);
        if (t.indexOf('\r') >= 0) {
            throw new MalformedMessageException("snapshot holds a carriage return");
        }
        return t;
    }

    private static String text(JsonNode o, String field, int max) throws MalformedMessageException {
        JsonNode n = o.get(field);
        if (n == null || !n.isTextual()) {
            throw new MalformedMessageException(field + " is not a string");
        }
        if (n.textValue().length() > max) {
            throw new MalformedMessageException(field + " is longer than " + max);
        }
        return n.textValue();
    }
}
