package com.editora.agent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Multiple-choice questions an agent asks the user (Claude Code's {@code AskUserQuestion}), carried on a
 * {@code session/request_permission}: the request's {@code _meta.questions} holds them, and the answer comes back in the
 * outcome's {@code _meta.answers}, one answer per question, keyed by the question's text (docs/ade-transcript.md,
 * "Questions"). ACP has no request of its own for this; {@code _meta} is its place for what the protocol does not
 * define, and a request that is a question still has the two plain options ({@link #ANSWER_OPTION},
 * {@link #DECLINE_OPTION}), so a client that knows nothing of questions can still decline it.
 *
 * <p>Between the card and the client the answer travels as an option id ({@link #answered}), the only thing a
 * permission's answer carries through the transcript model and its views; {@link AcpJson#permissionOutcome} turns it
 * into the option and its {@code _meta} on the wire. Pure.
 */
public final class AcpQuestions {

    private AcpQuestions() {}

    /** The option a question request is answered with; its answers are in the outcome's {@code _meta.answers}. */
    public static final String ANSWER_OPTION = "editora.question.answer";

    /** The option a question request is declined with (Esc on the card). */
    public static final String DECLINE_OPTION = "editora.question.decline";

    /** The {@code _meta} field of a request that holds its questions, and of an outcome that holds the answers. */
    public static final String QUESTIONS_FIELD = "questions";

    public static final String ANSWERS_FIELD = "answers";

    /** Questions in one request at most, and options per question, as Claude Code's tool allows. */
    public static final int MAX_QUESTIONS = 4;

    public static final int MAX_OPTIONS = 4;

    /**
     * Questions and options per question at most in a form an agent asks for ({@code elicitation/create},
     * {@link AcpElicitation}) and in a log read back, which may hold such a form.
     */
    public static final int MAX_FORM_FIELDS = 32;

    public static final int MAX_FORM_OPTIONS = 64;

    /** The separator of a multi-select question's answers, as Claude Code joins them. */
    public static final String JOIN = ", ";

    private static final ObjectMapper M = new ObjectMapper();

    /** A choice offered for a question: its label, what it means, and a preview to show while it is picked (or null). */
    public record Option(
            String label, String description, @Nullable String preview) {}

    /** What the transcript, its log and a copy show for a secret answer ({@link Input#secret}). */
    public static final String HIDDEN = "••••••";

    /** {@code answer} to {@code q} as the transcript shows it: {@link #HIDDEN} when the question is secret. */
    public static String shown(Question q, String answer) {
        return q.input().secret() && !answer.isEmpty() ? HIDDEN : answer;
    }

    /**
     * {@code optionId} with the answers to the secret questions among {@code questions} put as {@link #HIDDEN}: what
     * the log keeps. Any other id as it is.
     */
    public static @Nullable String withoutSecrets(List<Question> questions, @Nullable String optionId) {
        Map<String, String> answers = answersOf(optionId);
        if (answers == null || questions.stream().noneMatch(q -> q.input().secret())) {
            return optionId;
        }
        Map<String, String> kept = new LinkedHashMap<>(answers);
        for (Question q : questions) {
            kept.computeIfPresent(q.question(), (k, a) -> shown(q, a));
        }
        return answered(kept);
    }

    /** What a question takes for an answer: a pick among its options, or text typed in a field. */
    public enum Kind {
        /** Its options (radio buttons or check boxes), and Other when {@link Question#other}. */
        CHOICE,
        /** Any text, within {@link Input}'s length and pattern. */
        TEXT,
        /** A number, within {@link Input}'s bounds. */
        NUMBER,
        /** A whole number, within {@link Input}'s bounds. */
        INTEGER;

        /** The kind named {@code name} ({@link #name}, any case); {@link #CHOICE} for anything else. */
        public static Kind of(@Nullable String name) {
            for (Kind k : values()) {
                if (k.name().equalsIgnoreCase(name)) {
                    return k;
                }
            }
            return CHOICE;
        }
    }

    /**
     * What a question's answer must be: its {@link Kind}; for a number, its bounds; for text, its length and a
     * pattern it must match; for a multi-select, how many picks ({@code minimum} and {@code maximum}); the answer it
     * starts with ({@code initial}, "" for none); and whether what is typed is secret ({@code secret}: a password, a
     * token), shown as dots and kept out of the transcript and its log ({@link #HIDDEN}).
     */
    public record Input(
            Kind kind,
            @Nullable Double minimum,
            @Nullable Double maximum,
            @Nullable Integer minLength,
            @Nullable Integer maxLength,
            @Nullable String pattern,
            String initial,
            boolean secret) {

        /** A choice among options, with no bounds: every question of Claude Code's tool. */
        public static final Input CHOICE = new Input(Kind.CHOICE, null, null, null, null, null, "", false);

        /** Whether it is {@link #CHOICE}'s plain pick, with nothing to check and nothing to start from. */
        public boolean plain() {
            return equals(CHOICE);
        }
    }

    /**
     * One question: a short {@code header} (the chip over it), the question, its options, whether more than one may be
     * picked, whether an answer of the user's own (Other) is offered, whether it may be left unanswered, and what its
     * answer must be ({@link Input}). Claude Code's questions are choices with Other, all to be answered.
     */
    public record Question(
            String header,
            String question,
            List<Option> options,
            boolean multiSelect,
            boolean other,
            boolean optional,
            Input input) {
        public Question {
            options = List.copyOf(options);
        }

        /** A question of Claude Code's tool: its options and Other, to be answered. */
        public Question(String header, String question, List<Option> options, boolean multiSelect) {
            this(header, question, options, multiSelect, true, false, Input.CHOICE);
        }

        /** Whether any of its options has a preview. */
        public boolean hasPreviews() {
            return options.stream().anyMatch(o -> o.preview() != null);
        }

        /** Whether its answer is typed in a field, not picked among options. */
        public boolean typed() {
            return input.kind() != Kind.CHOICE;
        }

        /** This question with {@code header}, {@code question} and {@code options} in place of its own. */
        public Question with(String header, String question, List<Option> options) {
            return new Question(header, question, options, multiSelect, other, optional, input);
        }
    }

    /**
     * Whether {@code answer} answers {@code q}: empty only when it is optional; for a typed question, within its
     * bounds, length and pattern; for a multi-select, as many picks as it allows ({@code picks}: how many). Pure.
     */
    public static boolean valid(Question q, String answer, int picks) {
        String a = answer.strip();
        if (a.isEmpty()) {
            return q.optional();
        }
        Input in = q.input();
        switch (in.kind()) {
            case NUMBER, INTEGER -> {
                double v;
                try {
                    v = in.kind() == Kind.INTEGER ? Long.parseLong(a) : Double.parseDouble(a);
                } catch (NumberFormatException e) {
                    return false;
                }
                if (Double.isNaN(v) || Double.isInfinite(v)) {
                    return false;
                }
                return (in.minimum() == null || v >= in.minimum()) && (in.maximum() == null || v <= in.maximum());
            }
            case TEXT -> {
                int length = a.codePointCount(0, a.length());
                if ((in.minLength() != null && length < in.minLength())
                        || (in.maxLength() != null && length > in.maxLength())) {
                    return false;
                }
                if (in.pattern() != null && !in.pattern().isEmpty()) {
                    try {
                        return java.util.regex.Pattern.compile(in.pattern())
                                .matcher(a)
                                .find();
                    } catch (RuntimeException e) {
                        return true; // a pattern Java cannot read: not held against the answer
                    }
                }
                return true;
            }
            case CHOICE -> {
                if (q.multiSelect()) {
                    return (in.minimum() == null || picks >= in.minimum())
                            && (in.maximum() == null || picks <= in.maximum());
                }
                return true;
            }
        }
        return true;
    }

    /**
     * The questions of {@code array} (Claude Code's {@code questions} input, or a request's {@code _meta.questions}):
     * at most {@link #MAX_QUESTIONS}, each with at most {@link #MAX_OPTIONS} options; a question with no text or no
     * option is left out. Empty for anything else.
     */
    public static List<Question> parse(@Nullable JsonNode array) {
        return parse(array, MAX_QUESTIONS, MAX_OPTIONS);
    }

    /**
     * The questions of {@code array} as a request's {@code _meta.questions} or a log keeps them, which may hold a form
     * an agent asked for ({@link AcpElicitation}): up to {@link #MAX_FORM_FIELDS} questions of {@link
     * #MAX_FORM_OPTIONS} options, typed ones with no option.
     */
    public static List<Question> parseKept(@Nullable JsonNode array) {
        return parse(array, MAX_FORM_FIELDS, MAX_FORM_OPTIONS);
    }

    private static List<Question> parse(@Nullable JsonNode array, int maxQuestions, int maxOptions) {
        List<Question> out = new ArrayList<>();
        if (array == null || !array.isArray()) {
            return out;
        }
        for (JsonNode q : array) {
            if (out.size() == maxQuestions) {
                break;
            }
            String text = q.path("question").asText("").strip();
            List<Option> options = new ArrayList<>();
            for (JsonNode o : q.path("options")) {
                String label = o.path("label").asText("").strip();
                if (label.isEmpty() || options.size() == maxOptions) {
                    continue;
                }
                JsonNode preview = o.get("preview");
                options.add(new Option(
                        label,
                        o.path("description").asText("").strip(),
                        preview != null
                                        && preview.isTextual()
                                        && !preview.asText().isBlank()
                                ? preview.asText()
                                : null));
            }
            Input input = inputOf(q.get("input"));
            if (!text.isEmpty() && (!options.isEmpty() || input.kind() != Kind.CHOICE)) {
                out.add(new Question(
                        q.path("header").asText("").strip(),
                        text,
                        options,
                        q.path("multiSelect").asBoolean(false),
                        q.path("other").asBoolean(true),
                        q.path("optional").asBoolean(false),
                        input));
            }
        }
        return out;
    }

    /** A question's {@code input} as {@link #toJson} writes it; {@link Input#CHOICE} when there is none. */
    private static Input inputOf(@Nullable JsonNode n) {
        if (n == null || !n.isObject()) {
            return Input.CHOICE;
        }
        return new Input(
                Kind.of(n.path("kind").asText(null)),
                n.path("minimum").isNumber() ? n.get("minimum").asDouble() : null,
                n.path("maximum").isNumber() ? n.get("maximum").asDouble() : null,
                n.path("minLength").canConvertToInt() && n.path("minLength").isNumber()
                        ? n.get("minLength").asInt()
                        : null,
                n.path("maxLength").canConvertToInt() && n.path("maxLength").isNumber()
                        ? n.get("maxLength").asInt()
                        : null,
                n.path("pattern").isTextual() ? n.get("pattern").asText() : null,
                n.path("initial").asText(""),
                n.path("secret").asBoolean(false));
    }

    /** {@code questions} as JSON, the shape {@link #parse} reads. */
    public static ArrayNode toJson(ObjectMapper m, List<Question> questions) {
        ArrayNode array = m.createArrayNode();
        for (Question q : questions) {
            ObjectNode n = array.addObject()
                    .put("header", q.header())
                    .put("question", q.question())
                    .put("multiSelect", q.multiSelect());
            if (!q.other()) {
                n.put("other", false);
            }
            if (q.optional()) {
                n.put("optional", true);
            }
            Input in = q.input();
            if (!in.plain()) {
                ObjectNode i = n.putObject("input").put("kind", in.kind().name().toLowerCase(java.util.Locale.ROOT));
                if (in.minimum() != null) {
                    i.put("minimum", in.minimum());
                }
                if (in.maximum() != null) {
                    i.put("maximum", in.maximum());
                }
                if (in.minLength() != null) {
                    i.put("minLength", in.minLength());
                }
                if (in.maxLength() != null) {
                    i.put("maxLength", in.maxLength());
                }
                if (in.pattern() != null) {
                    i.put("pattern", in.pattern());
                }
                if (!in.initial().isEmpty()) {
                    i.put("initial", in.initial());
                }
                if (in.secret()) {
                    i.put("secret", true);
                }
            }
            ArrayNode options = n.putArray("options");
            for (Option o : q.options()) {
                ObjectNode on = options.addObject().put("label", o.label()).put("description", o.description());
                if (o.preview() != null) {
                    on.put("preview", o.preview());
                }
            }
        }
        return array;
    }

    /** The questions of a {@code session/request_permission}'s params ({@code _meta.questions}); empty for none. */
    public static List<Question> ofRequest(@Nullable JsonNode params) {
        return params == null ? List.of() : parseKept(params.path("_meta").get(QUESTIONS_FIELD));
    }

    /**
     * The option id an answered question card settles with: {@link #ANSWER_OPTION}, then the answers as JSON (question
     * text to answer; a multi-select's picks joined with {@link #JOIN}, as Claude Code joins them).
     */
    public static String answered(Map<String, String> answers) {
        ObjectNode n = M.createObjectNode();
        answers.forEach(n::put);
        return ANSWER_OPTION + ":" + n;
    }

    /**
     * The answers an option id settled by {@link #answered} carries, in order; null for any other id (a decline, an
     * unanswered request, another request's option).
     */
    public static @Nullable Map<String, String> answersOf(@Nullable String optionId) {
        if (optionId == null || !optionId.startsWith(ANSWER_OPTION + ":")) {
            return null;
        }
        JsonNode n;
        try {
            n = M.readTree(optionId.substring(ANSWER_OPTION.length() + 1));
        } catch (JacksonException e) {
            return null;
        }
        if (n == null || !n.isObject()) {
            return null;
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> e : n.properties()) {
            out.put(e.getKey(), e.getValue().asText(""));
        }
        return out;
    }

    /** The answers of a {@code session/request_permission}'s result ({@code outcome._meta.answers}); null for none. */
    public static @Nullable Map<String, String> answersOfOutcome(JsonNode result) {
        JsonNode outcome = result.path("outcome");
        if (!ANSWER_OPTION.equals(outcome.path("optionId").asText())) {
            return null;
        }
        JsonNode answers = outcome.path("_meta").get(ANSWERS_FIELD);
        if (answers == null || !answers.isObject()) {
            return null;
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> e : answers.properties()) {
            out.put(e.getKey(), e.getValue().asText(""));
        }
        return out;
    }

    /**
     * The outcome object for option {@code optionId}: an answered one ({@link #answered}) is {@link #ANSWER_OPTION} with
     * its answers in {@code _meta.answers}; any other id is put as it is.
     */
    static void putOption(ObjectMapper m, ObjectNode outcome, String optionId) {
        Map<String, String> answers = answersOf(optionId);
        if (answers == null) {
            outcome.put("optionId", optionId);
            return;
        }
        outcome.put("optionId", ANSWER_OPTION);
        ObjectNode a = outcome.putObject("_meta").putObject(ANSWERS_FIELD);
        answers.forEach(a::put);
    }

    /**
     * What was answered to {@code request}, as one line ({@link #summary(List, Map)}); its title when nothing was
     * typed or picked (a form of a message alone, or of optional fields left empty).
     */
    public static String summary(AcpJson.PermissionRequest request, Map<String, String> answers) {
        String s = summary(request.questions(), answers);
        return s.isEmpty() ? request.title().strip() : s;
    }

    /**
     * What was answered, as one line: each question's header (or its text, when it has none) and its answer, in the
     * questions' order ("Color: Blue · Tests: Unit, FX"). A question with no answer is left out.
     */
    public static String summary(List<Question> questions, Map<String, String> answers) {
        StringBuilder sb = new StringBuilder();
        for (Question q : questions) {
            String a = answers.get(q.question());
            if (a == null || a.isBlank()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(q.header().isEmpty() ? q.question() : q.header())
                    .append(": ")
                    .append(shown(q, a));
        }
        return sb.toString();
    }
}
