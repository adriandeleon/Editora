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

    /** The separator of a multi-select question's answers, as Claude Code joins them. */
    public static final String JOIN = ", ";

    private static final ObjectMapper M = new ObjectMapper();

    /** A choice offered for a question: its label, what it means, and a preview to show while it is picked (or null). */
    public record Option(
            String label, String description, @Nullable String preview) {}

    /**
     * One question: a short {@code header} (the chip over it), the question, its options, and whether more than one
     * may be picked.
     */
    public record Question(String header, String question, List<Option> options, boolean multiSelect) {
        public Question {
            options = List.copyOf(options);
        }

        /** Whether any of its options has a preview. */
        public boolean hasPreviews() {
            return options.stream().anyMatch(o -> o.preview() != null);
        }
    }

    /**
     * The questions of {@code array} (Claude Code's {@code questions} input, or a request's {@code _meta.questions}):
     * at most {@link #MAX_QUESTIONS}, each with at most {@link #MAX_OPTIONS} options; a question with no text or no
     * option is left out. Empty for anything else.
     */
    public static List<Question> parse(@Nullable JsonNode array) {
        List<Question> out = new ArrayList<>();
        if (array == null || !array.isArray()) {
            return out;
        }
        for (JsonNode q : array) {
            if (out.size() == MAX_QUESTIONS) {
                break;
            }
            String text = q.path("question").asText("").strip();
            List<Option> options = new ArrayList<>();
            for (JsonNode o : q.path("options")) {
                String label = o.path("label").asText("").strip();
                if (label.isEmpty() || options.size() == MAX_OPTIONS) {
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
            if (!text.isEmpty() && !options.isEmpty()) {
                out.add(new Question(
                        q.path("header").asText("").strip(),
                        text,
                        options,
                        q.path("multiSelect").asBoolean(false)));
            }
        }
        return out;
    }

    /** {@code questions} as JSON, the shape {@link #parse} reads. */
    public static ArrayNode toJson(ObjectMapper m, List<Question> questions) {
        ArrayNode array = m.createArrayNode();
        for (Question q : questions) {
            ObjectNode n = array.addObject()
                    .put("header", q.header())
                    .put("question", q.question())
                    .put("multiSelect", q.multiSelect());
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
        return params == null ? List.of() : parse(params.path("_meta").get(QUESTIONS_FIELD));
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
                    .append(a);
        }
        return sb.toString();
    }
}
