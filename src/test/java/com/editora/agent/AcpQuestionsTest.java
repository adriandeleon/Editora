package com.editora.agent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The agent's questions on a permission request, and their answers on the wire (G2). */
class AcpQuestionsTest {

    private final ObjectMapper m = new ObjectMapper();

    @Test
    void questionsAreReadWithinClaudeCodesLimitsAndWrittenBackTheSame() throws Exception {
        JsonNode array = m.readTree("""
                [{"header":"A","question":"One?","multiSelect":true,"options":[
                   {"label":"x","description":"dx","preview":"code"},{"label":"y"},{"label":""},
                   {"label":"z"},{"label":"w"},{"label":"v"}]},
                 {"question":"","options":[{"label":"x"}]},
                 {"question":"No options?","options":[]},
                 {"question":"Two?","options":[{"label":"a","preview":"  "}]},
                 {"question":"Three?","options":[{"label":"a"}]},
                 {"question":"Four?","options":[{"label":"a"}]},
                 {"question":"Five?","options":[{"label":"a"}]}]""");
        List<AcpQuestions.Question> qs = AcpQuestions.parse(array);
        assertEquals(
                List.of("One?", "Two?", "Three?", "Four?"),
                qs.stream().map(AcpQuestions.Question::question).toList());
        AcpQuestions.Question first = qs.getFirst();
        assertTrue(first.multiSelect());
        assertEquals(
                List.of("x", "y", "z", "w"),
                first.options().stream().map(AcpQuestions.Option::label).toList());
        assertEquals("code", first.options().getFirst().preview());
        assertTrue(first.hasPreviews());
        assertFalse(qs.get(1).hasPreviews(), "a blank preview is none");
        assertEquals(qs, AcpQuestions.parse(AcpQuestions.toJson(m, qs)));
        assertTrue(AcpQuestions.parse(m.readTree("{}")).isEmpty());
        assertTrue(AcpQuestions.ofRequest(null).isEmpty());
    }

    @Test
    void anAnswerTravelsAsAnOptionIdAndGoesOnTheWireWithItsAnswersInMeta() {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("Which \"color\"?", "Blue");
        answers.put("Which tests?", "Unit, FX");
        String option = AcpQuestions.answered(answers);
        assertEquals(answers, AcpQuestions.answersOf(option));
        assertNull(AcpQuestions.answersOf(AcpQuestions.DECLINE_OPTION));
        assertNull(AcpQuestions.answersOf("allow_once"));
        assertNull(AcpQuestions.answersOf(AcpQuestions.ANSWER_OPTION + ":not json"));
        assertNull(AcpQuestions.answersOf(null));

        ObjectNode outcome = AcpJson.permissionOutcome(m, option);
        assertEquals("selected", outcome.path("outcome").path("outcome").asText());
        assertEquals(
                AcpQuestions.ANSWER_OPTION,
                outcome.path("outcome").path("optionId").asText());
        assertEquals(
                "Blue",
                outcome.path("outcome")
                        .path("_meta")
                        .path("answers")
                        .path("Which \"color\"?")
                        .asText());
        assertEquals(answers, AcpQuestions.answersOfOutcome(outcome));
        assertNull(AcpQuestions.answersOfOutcome(AcpJson.permissionOutcome(m, AcpQuestions.DECLINE_OPTION)));
        assertEquals(
                "allow_once",
                AcpJson.permissionOutcome(m, "allow_once")
                        .path("outcome")
                        .path("optionId")
                        .asText(),
                "any other answer goes as it was");
    }

    @Test
    void aRequestWithQuestionsIsReadAsOneAndNeverGetsTheScopeMenu() throws Exception {
        JsonNode params = m.readTree("""
                {"sessionId":"s","toolCall":{"toolCallId":"t","title":"Pick?","kind":"think"},
                 "options":[{"optionId":"editora.question.answer","name":"Answer","kind":"allow_once"},
                            {"optionId":"editora.question.decline","name":"Decline","kind":"reject_once"}],
                 "_meta":{"questions":[{"header":"H","question":"Pick?","options":[{"label":"a"},{"label":"b"}]}]}}""");
        AcpJson.PermissionRequest request = AcpJson.parsePermissionRequest(params);
        assertTrue(request.isQuestion());
        assertEquals("H", request.questions().getFirst().header());
        assertTrue(request.titled("Other title").isQuestion(), "a retitled request keeps its questions");
        assertSame(
                request,
                PermissionScopes.withScopes(request, null, true),
                "a question is answered on its card, never with a remembered scope");
        assertFalse(new AcpJson.PermissionRequest("t", List.of(), null).isQuestion());
    }

    @Test
    void theSummaryNamesEachQuestionByItsHeader() {
        List<AcpQuestions.Question> qs = List.of(
                new AcpQuestions.Question(
                        "Color", "Which color?", List.of(new AcpQuestions.Option("Blue", "", null)), false),
                new AcpQuestions.Question("", "Tests?", List.of(new AcpQuestions.Option("Unit", "", null)), true),
                new AcpQuestions.Question(
                        "Skipped", "Not answered?", List.of(new AcpQuestions.Option("x", "", null)), false));
        assertEquals(
                "Color: Blue · Tests?: Unit, FX",
                AcpQuestions.summary(qs, Map.of("Which color?", "Blue", "Tests?", "Unit, FX", "Not answered?", " ")));
    }

    @Test
    void aTypedOrOptionalQuestionKeepsWhatItTakesThroughTheLog() {
        AcpQuestions.Question port = new AcpQuestions.Question(
                "",
                "Port",
                List.of(),
                false,
                false,
                true,
                new AcpQuestions.Input(AcpQuestions.Kind.INTEGER, 1.0, 65535.0, null, null, null, "8080", true));
        AcpQuestions.Question tags = new AcpQuestions.Question(
                "T",
                "Tags",
                List.of(new AcpQuestions.Option("a", "", null), new AcpQuestions.Option("b", "", null)),
                true,
                false,
                false,
                new AcpQuestions.Input(AcpQuestions.Kind.CHOICE, 1.0, 1.0, null, null, null, "", false));
        List<AcpQuestions.Question> qs = List.of(port, tags);
        assertEquals(qs, AcpQuestions.parseKept(AcpQuestions.toJson(m, qs)));
        assertEquals(List.of(tags), AcpQuestions.parse(AcpQuestions.toJson(m, List.of(tags))));
    }

    @Test
    void anAnswerIsCheckedAgainstWhatItsQuestionTakes() {
        AcpQuestions.Question integer = new AcpQuestions.Question(
                "",
                "n",
                List.of(),
                false,
                false,
                false,
                new AcpQuestions.Input(AcpQuestions.Kind.INTEGER, 1.0, 10.0, null, null, null, "", false));
        assertTrue(AcpQuestions.valid(integer, "5", 0));
        assertFalse(AcpQuestions.valid(integer, "5.5", 0), "a whole number");
        assertFalse(AcpQuestions.valid(integer, "11", 0), "above its maximum");
        assertFalse(AcpQuestions.valid(integer, "", 0), "required");

        AcpQuestions.Question number = new AcpQuestions.Question(
                "",
                "x",
                List.of(),
                false,
                false,
                true,
                new AcpQuestions.Input(AcpQuestions.Kind.NUMBER, null, null, null, null, null, "", false));
        assertTrue(AcpQuestions.valid(number, "", 0), "optional");
        assertTrue(AcpQuestions.valid(number, "-0.25", 0));
        assertFalse(AcpQuestions.valid(number, "NaN", 0));
        assertFalse(AcpQuestions.valid(number, "abc", 0));

        AcpQuestions.Question text = new AcpQuestions.Question(
                "",
                "t",
                List.of(),
                false,
                false,
                false,
                new AcpQuestions.Input(AcpQuestions.Kind.TEXT, null, null, 2, 4, "^[a-z]+$", "", false));
        assertTrue(AcpQuestions.valid(text, "abc", 0));
        assertFalse(AcpQuestions.valid(text, "a", 0), "too short");
        assertFalse(AcpQuestions.valid(text, "abcde", 0), "too long");
        assertFalse(AcpQuestions.valid(text, "AB", 0), "does not match");

        AcpQuestions.Question many = new AcpQuestions.Question(
                "",
                "m",
                List.of(new AcpQuestions.Option("a", "", null)),
                true,
                false,
                false,
                new AcpQuestions.Input(AcpQuestions.Kind.CHOICE, 1.0, 2.0, null, null, null, "", false));
        assertTrue(AcpQuestions.valid(many, "a", 1));
        assertFalse(AcpQuestions.valid(many, "a, b, c", 3), "more picks than it allows");

        AcpQuestions.Question claude =
                new AcpQuestions.Question("", "c", List.of(new AcpQuestions.Option("a", "", null)), false);
        assertTrue(claude.other(), "Claude Code's questions offer Other");
        assertTrue(AcpQuestions.valid(claude, "my own", 0));
        assertFalse(AcpQuestions.valid(claude, " ", 0));
    }

    @Test
    void aSecretAnswerIsHiddenInTheSummaryAndKeptOutOfTheLoggedAnswer() {
        AcpQuestions.Question token = new AcpQuestions.Question(
                "",
                "Token",
                List.of(),
                false,
                false,
                false,
                new AcpQuestions.Input(AcpQuestions.Kind.TEXT, null, null, null, null, null, "", true));
        AcpQuestions.Question name = new AcpQuestions.Question(
                "",
                "Name",
                List.of(),
                false,
                false,
                false,
                new AcpQuestions.Input(AcpQuestions.Kind.TEXT, null, null, null, null, null, "", false));
        java.util.Map<String, String> answers = new java.util.LinkedHashMap<>();
        answers.put("Name", "ci");
        answers.put("Token", "sk-123");
        assertEquals("Name: ci · Token: " + AcpQuestions.HIDDEN, AcpQuestions.summary(List.of(name, token), answers));
        String logged = AcpQuestions.withoutSecrets(List.of(name, token), AcpQuestions.answered(answers));
        assertEquals(java.util.Map.of("Name", "ci", "Token", AcpQuestions.HIDDEN), AcpQuestions.answersOf(logged));
        String plain = AcpQuestions.answered(java.util.Map.of("Name", "ci"));
        assertSame(plain, AcpQuestions.withoutSecrets(List.of(name), plain), "nothing secret: as it was");
        assertEquals(
                AcpQuestions.DECLINE_OPTION, AcpQuestions.withoutSecrets(List.of(token), AcpQuestions.DECLINE_OPTION));
    }
}
