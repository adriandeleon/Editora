package com.editora.collab;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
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
                new CollabMessage.Submit(doc, revision(o), seq(o), readOp(o.get("op")), optionalSelection(o));
            case "ack" -> new CollabMessage.Ack(doc, revision(o));
            case "edit" ->
                new CollabMessage.Edit(doc, revision(o), id(o, "p"), readOp(o.get("op")), optionalSelection(o));
            case "presence" -> new CollabMessage.Presence(doc, revision(o), id(o, "p"), readSelection(o.get("sel")));
            case "snapshot" -> new CollabMessage.Snapshot(doc, revision(o), text(o, "text", Integer.MAX_VALUE));
            case "resync" -> new CollabMessage.Resync(doc);
            case "gone" -> new CollabMessage.Gone(doc, id(o, "p"));
            case "rejoin" -> new CollabMessage.Rejoin(doc, revision(o));
            case "resumed" -> new CollabMessage.Resumed(doc, revision(o));
            case "ended" -> new CollabMessage.Ended(doc);
            default -> throw new MalformedMessageException("unknown message type " + type);
        };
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
