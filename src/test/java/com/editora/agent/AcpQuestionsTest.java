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
}
