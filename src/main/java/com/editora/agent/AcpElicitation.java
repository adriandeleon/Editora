package com.editora.agent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A form an agent asks the user to fill in ({@code elicitation/create} in form mode, docs/ade-transcript.md,
 * "Questions"): its fields become the questions of a question card ({@link AcpQuestions}), and the answers go back as
 * the request's {@code content}, each in its field's type. Codex asks its own questions this way (one string field per
 * question, its options as {@code oneOf}), and passes on its MCP servers' forms.
 *
 * <p>A field becomes a question by its type: a string with {@code enum} or {@code oneOf} is a pick among them; a plain
 * string, a number or an integer is typed in a field, within its bounds; a boolean is Yes or No; an array of
 * {@code enum} or {@code anyOf} items is any number of picks. Only listed answers are offered for a pick (no Other). A
 * field the form does not require may be left empty. A form with a required field of a type this does not know is
 * not shown ({@link #parse} answers null): no answer could satisfy it. Pure.
 */
public final class AcpElicitation {

    private AcpElicitation() {}

    /** The request's method. */
    public static final String METHOD = "elicitation/create";

    /** Longest field description shown as the chip over its question; a longer one follows the question. */
    static final int MAX_CHIP = 24;

    /** One field of the form: its key in {@code content}, its JSON type, its question, and each option's value. */
    public record Field(String key, String type, AcpQuestions.Question question, Map<String, String> values) {
        public Field {
            values = Map.copyOf(values);
        }
    }

    /** The form: what the agent says it needs ({@code message}), and its fields in order. */
    public record Form(String message, List<Field> fields) {
        public Form {
            fields = List.copyOf(fields);
        }

        /** The fields' questions, in order: what the card shows. */
        public List<AcpQuestions.Question> questions() {
            return fields.stream().map(Field::question).toList();
        }
    }

    /**
     * The form of an {@code elicitation/create}'s params; null when it is not a form this client fills in: another
     * mode (a URL), no schema, too many fields, or a required field of an unknown type.
     */
    public static @Nullable Form parse(@Nullable JsonNode params) {
        if (params == null || !"form".equals(params.path("mode").asText())) {
            return null;
        }
        JsonNode schema = params.get("requestedSchema");
        if (schema == null || !schema.isObject()) {
            return null;
        }
        Set<String> required = new HashSet<>();
        for (JsonNode r : schema.path("required")) {
            required.add(r.asText());
        }
        List<Field> fields = new ArrayList<>();
        Set<String> texts = new HashSet<>();
        JsonNode properties = schema.path("properties");
        for (Map.Entry<String, JsonNode> e : properties.properties()) {
            boolean optional = !required.contains(e.getKey());
            Field f = field(e.getKey(), e.getValue(), optional, texts);
            if (f == null) {
                if (!optional) {
                    return null;
                }
                continue;
            }
            if (fields.size() == AcpQuestions.MAX_FORM_FIELDS) {
                return null;
            }
            fields.add(f);
        }
        String message = params.path("message").asText("").strip();
        return new Form(message, fields);
    }

    /** Field {@code key} as a question, its text unique among {@code texts}; null for a type this does not know. */
    private static @Nullable Field field(String key, JsonNode p, boolean optional, Set<String> texts) {
        String type = p.path("type").asText("");
        String title = textOr(p.path("title").asText(""), key);
        String description = textOr(p.path("description").asText(""), "");
        // A short description is the chip over the question (Codex puts its question's header there); a longer one
        // goes after the question.
        boolean chip = description.length() <= MAX_CHIP;
        String header = chip ? description : "";
        String text = unique(chip || description.isEmpty() ? title : title + " — " + description, key, texts);
        Map<String, String> values = new LinkedHashMap<>();
        List<AcpQuestions.Option> options = new ArrayList<>();
        AcpQuestions.Input input;
        boolean multi = false;
        switch (type) {
            case "string" -> {
                if (choices(p, options, values)) {
                    String initial = labelOf(values, p.path("default").asText(""));
                    input = choice(null, null, initial);
                } else {
                    input = new AcpQuestions.Input(
                            AcpQuestions.Kind.TEXT,
                            null,
                            null,
                            intOrNull(p.get("minLength")),
                            intOrNull(p.get("maxLength")),
                            p.path("pattern").isTextual() ? p.get("pattern").asText() : null,
                            p.path("default").isTextual() ? p.get("default").asText() : "",
                            secret(p));
                }
            }
            case "number", "integer" ->
                input = new AcpQuestions.Input(
                        type.equals("integer") ? AcpQuestions.Kind.INTEGER : AcpQuestions.Kind.NUMBER,
                        p.path("minimum").isNumber() ? p.get("minimum").asDouble() : null,
                        p.path("maximum").isNumber() ? p.get("maximum").asDouble() : null,
                        null,
                        null,
                        null,
                        p.path("default").isNumber() ? number(p.get("default"), type.equals("integer")) : "",
                        secret(p));
            case "boolean" -> {
                String yes = tr("dialog.yes");
                String no = tr("dialog.no");
                options.add(new AcpQuestions.Option(yes, "", null));
                options.add(new AcpQuestions.Option(no, "", null));
                values.put(yes, "true");
                values.put(no, "false");
                String initial =
                        p.path("default").isBoolean() ? (p.get("default").asBoolean() ? yes : no) : "";
                input = choice(null, null, initial);
            }
            case "array" -> {
                if (!choices(p.path("items"), options, values)) {
                    return null;
                }
                multi = true;
                List<String> picked = new ArrayList<>();
                for (JsonNode d : p.path("default")) {
                    String label = labelOf(values, d.asText());
                    if (!label.isEmpty()) {
                        picked.add(label);
                    }
                }
                input = choice(
                        p.path("minItems").isNumber() ? p.get("minItems").asDouble() : null,
                        p.path("maxItems").isNumber() ? p.get("maxItems").asDouble() : null,
                        String.join(AcpQuestions.JOIN, picked));
            }
            default -> {
                return null;
            }
        }
        if (input.kind() == AcpQuestions.Kind.CHOICE && options.isEmpty()) {
            return null;
        }
        AcpQuestions.Question q = new AcpQuestions.Question(header, text, options, multi, false, optional, input);
        return new Field(key, type, q, values);
    }

    /**
     * Whether field {@code p} is secret: Codex marks such a question {@code _meta.codex.isSecret}, JSON Schema a field
     * {@code writeOnly}.
     */
    private static boolean secret(JsonNode p) {
        return p.path("_meta").path("codex").path("isSecret").asBoolean(false)
                || p.path("writeOnly").asBoolean(false);
    }

    private static AcpQuestions.Input choice(@Nullable Double min, @Nullable Double max, String initial) {
        return new AcpQuestions.Input(AcpQuestions.Kind.CHOICE, min, max, null, null, null, initial, false);
    }

    /**
     * Reads the choices of {@code p} ({@code enum}, or {@code oneOf} / {@code anyOf} of {@code const} and
     * {@code title}) into {@code options} and their values into {@code values}, label to value. False when it has none.
     */
    private static boolean choices(JsonNode p, List<AcpQuestions.Option> options, Map<String, String> values) {
        for (JsonNode v : p.path("enum")) {
            add(v.asText(), v.asText(), "", options, values);
        }
        for (String list : List.of("oneOf", "anyOf")) {
            for (JsonNode o : p.path(list)) {
                if (o.has("const")) {
                    String value = o.get("const").asText();
                    add(
                            textOr(o.path("title").asText(""), value),
                            value,
                            o.path("description").asText(""),
                            options,
                            values);
                }
            }
        }
        return !options.isEmpty();
    }

    private static void add(
            String label,
            String value,
            String description,
            List<AcpQuestions.Option> options,
            Map<String, String> values) {
        String l = label.strip();
        if (l.isEmpty() || values.containsKey(l) || options.size() == AcpQuestions.MAX_FORM_OPTIONS) {
            return;
        }
        options.add(new AcpQuestions.Option(l, description.strip(), null));
        values.put(l, value);
    }

    /** The label of the option whose value is {@code value}; "" for none. */
    private static String labelOf(Map<String, String> values, String value) {
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (e.getValue().equals(value)) {
                return e.getKey();
            }
        }
        return "";
    }

    /** {@code title}, or {@code title (key)} when another field already asks it: answers are keyed by the text. */
    private static String unique(String title, String key, Set<String> texts) {
        String text = title;
        if (!texts.add(text)) {
            text = title + " (" + key + ")";
            texts.add(text);
        }
        return text;
    }

    private static String textOr(String text, String fallback) {
        return text.isBlank() ? fallback : text.strip();
    }

    private static @Nullable Integer intOrNull(@Nullable JsonNode n) {
        return n != null && n.isNumber() && n.canConvertToInt() ? n.asInt() : null;
    }

    private static String number(JsonNode n, boolean integer) {
        return integer ? Long.toString(n.asLong()) : n.asText();
    }

    /**
     * The result of the request: with {@code answers} (question text to answer, as the card gives them), {@code accept}
     * and the content, each value in its field's type, a field left empty left out; {@code decline} when the user
     * declined; {@code cancel} when the card ended unanswered ({@code answers} null and not declined).
     */
    public static ObjectNode result(
            ObjectMapper m, Form form, @Nullable Map<String, String> answers, boolean declined) {
        ObjectNode r = m.createObjectNode();
        if (answers == null) {
            r.put("action", declined ? "decline" : "cancel");
            return r;
        }
        r.put("action", "accept");
        ObjectNode content = r.putObject("content");
        for (Field f : form.fields()) {
            String a = answers.getOrDefault(f.question().question(), "").strip();
            if (a.isEmpty()) {
                continue;
            }
            switch (f.type()) {
                case "integer" -> {
                    try {
                        content.put(f.key(), Long.parseLong(a));
                    } catch (NumberFormatException e) {
                        content.put(f.key(), a);
                    }
                }
                case "number" -> {
                    try {
                        content.put(f.key(), Double.parseDouble(a));
                    } catch (NumberFormatException e) {
                        content.put(f.key(), a);
                    }
                }
                case "boolean" ->
                    content.put(f.key(), Boolean.parseBoolean(f.values().getOrDefault(a, a)));
                case "array" -> {
                    ArrayNode picked = content.putArray(f.key());
                    for (String label : picks(a, f.question().options())) {
                        picked.add(f.values().getOrDefault(label, label));
                    }
                }
                default -> content.put(f.key(), f.values().getOrDefault(a, a));
            }
        }
        return r;
    }

    /** The labels a multi-select's answer picked ({@code answer}: labels joined by {@link AcpQuestions#JOIN}). */
    public static List<String> picks(String answer, List<AcpQuestions.Option> options) {
        Set<String> labels = new HashSet<>();
        options.forEach(o -> labels.add(o.label()));
        List<String> out = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        // A label may hold the separator itself: pieces are joined back until they make a label.
        for (String piece : answer.split(java.util.regex.Pattern.quote(AcpQuestions.JOIN), -1)) {
            if (!run.isEmpty()) {
                run.append(AcpQuestions.JOIN);
            }
            run.append(piece);
            if (labels.contains(run.toString())) {
                out.add(run.toString());
                run.setLength(0);
            }
        }
        return out;
    }
}
