package com.editora.agent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A form an agent asks for ({@code elicitation/create}) as the questions of a question card, and the answers back as
 * the form's content, each in its field's type (docs/ade-transcript.md, "Questions").
 */
class AcpElicitationTest {

    private final ObjectMapper m = new ObjectMapper();

    private JsonNode json(String text) throws Exception {
        return m.readTree(text);
    }

    /** What Codex sends for its own questions: one string field per question, options as oneOf, a note field. */
    private static final String CODEX = """
            {"sessionId":"s","mode":"form","message":"Codex needs your input to continue.",
             "requestedSchema":{"type":"object","required":["db","db_note"],"properties":{
               "db":{"type":"string","title":"Which database?","description":"Storage",
                     "oneOf":[{"const":"pg","title":"PostgreSQL","description":"the usual"},
                              {"const":"sqlite","title":"SQLite"},
                              {"const":"Other","title":"Other","description":"Say in the note."}]},
               "db_note":{"type":"string","title":"Additional answer or note"},
               "key":{"type":"string","title":"API key","_meta":{"codex":{"isSecret":true}}}}}}""";

    @Test
    void codexsQuestionsBecomeAPickAndATextField() throws Exception {
        AcpElicitation.Form form = AcpElicitation.parse(json(CODEX));
        assertNotNull(form);
        assertEquals("Codex needs your input to continue.", form.message());
        List<AcpQuestions.Question> qs = form.questions();
        assertEquals(3, qs.size());
        assertTrue(qs.get(2).input().secret(), "Codex's secret question: dots, and kept out of the log");
        assertFalse(qs.get(1).input().secret());
        assertTrue(qs.get(2).optional());

        AcpQuestions.Question db = qs.get(0);
        assertEquals("Storage", db.header(), "a short description is the chip");
        assertEquals("Which database?", db.question());
        assertEquals(
                List.of("PostgreSQL", "SQLite", "Other"),
                db.options().stream().map(AcpQuestions.Option::label).toList());
        assertEquals("the usual", db.options().get(0).description());
        assertFalse(db.other(), "only the listed answers: the form's own Other is one of them");
        assertFalse(db.optional());
        assertFalse(db.typed());

        AcpQuestions.Question note = qs.get(1);
        assertTrue(note.typed());
        assertEquals(AcpQuestions.Kind.TEXT, note.input().kind());
        assertTrue(note.options().isEmpty());

        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("Which database?", "PostgreSQL");
        answers.put("Additional answer or note", "  with PostGIS ");
        assertEquals(
                json("{\"action\":\"accept\",\"content\":{\"db\":\"pg\",\"db_note\":\"with PostGIS\"}}"),
                AcpElicitation.result(m, form, answers, false),
                "a pick goes back as its value, typed text as typed");
    }

    @Test
    void eachTypeGoesBackInItsOwnType() throws Exception {
        AcpElicitation.Form form = AcpElicitation.parse(json("""
                {"mode":"form","message":"Settings","requestedSchema":{"type":"object",
                  "required":["port","ratio","ok","tags"],"properties":{
                  "port":{"type":"integer","minimum":1,"maximum":65535,"default":8080},
                  "ratio":{"type":"number","title":"Ratio"},
                  "ok":{"type":"boolean","title":"Go on?","default":true},
                  "tags":{"type":"array","title":"Tags","minItems":1,
                          "items":{"type":"string","enum":["a, b","c"]},"default":["c"]},
                  "mail":{"type":"string","format":"email","title":"Mail",
                          "description":"Where to send the report when the run ends"}}}}"""));
        assertNotNull(form);
        List<AcpQuestions.Question> qs = form.questions();
        assertEquals(5, qs.size());
        assertEquals("port", qs.get(0).question(), "no title: the key");
        assertEquals(AcpQuestions.Kind.INTEGER, qs.get(0).input().kind());
        assertEquals(1.0, qs.get(0).input().minimum());
        assertEquals("8080", qs.get(0).input().initial());
        assertEquals(
                List.of(tr("dialog.yes"), tr("dialog.no")),
                qs.get(2).options().stream().map(AcpQuestions.Option::label).toList());
        assertEquals(tr("dialog.yes"), qs.get(2).input().initial());
        assertTrue(qs.get(3).multiSelect());
        assertEquals("c", qs.get(3).input().initial());
        assertTrue(qs.get(4).optional(), "not required: may be left empty");
        assertEquals("", qs.get(4).header(), "a long description is no chip");
        assertEquals(
                "Mail — Where to send the report when the run ends", qs.get(4).question());

        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("port", "8443");
        answers.put("Ratio", "0.5");
        answers.put("Go on?", tr("dialog.no"));
        answers.put("Tags", "a, b, c");
        assertEquals(
                "{\"action\":\"accept\",\"content\":{\"port\":8443,\"ratio\":0.5,\"ok\":false,"
                        + "\"tags\":[\"a, b\",\"c\"]}}",
                AcpElicitation.result(m, form, answers, false).toString(),
                "numbers, a boolean and the picks of a multi-select; the empty optional field left out");
    }

    @Test
    void aDeclineAndAnUnansweredCardSayWhichTheyWere() throws Exception {
        AcpElicitation.Form form = AcpElicitation.parse(json(CODEX));
        assertNotNull(form);
        assertEquals(json("{\"action\":\"decline\"}"), AcpElicitation.result(m, form, null, true));
        assertEquals(json("{\"action\":\"cancel\"}"), AcpElicitation.result(m, form, null, false));
    }

    @Test
    void aFormThatCannotBeShownIsNone() throws Exception {
        assertNull(
                AcpElicitation.parse(json(
                        "{\"mode\":\"url\",\"message\":\"Sign in\",\"url\":\"https://x\",\"elicitationId\":\"e\"}")),
                "URL mode is not offered");
        assertNull(AcpElicitation.parse(json("{\"mode\":\"form\",\"message\":\"m\"}")), "no schema");
        assertNull(AcpElicitation.parse(json("""
                {"mode":"form","message":"m","requestedSchema":{"type":"object","required":["x"],
                 "properties":{"x":{"type":"object"}}}}""")), "a required field of a type it cannot ask");

        AcpElicitation.Form skipped = AcpElicitation.parse(json("""
                {"mode":"form","message":"m","requestedSchema":{"type":"object",
                 "properties":{"x":{"type":"object"},"y":{"type":"string"}}}}"""));
        assertNotNull(skipped);
        assertEquals(
                List.of("y"),
                skipped.questions().stream()
                        .map(AcpQuestions.Question::question)
                        .toList(),
                "an optional field of an unknown type is left out");

        AcpElicitation.Form bare = AcpElicitation.parse(json("""
                {"mode":"form","message":"Go ahead?","requestedSchema":{"type":"object","properties":{}}}"""));
        assertNotNull(bare, "a message alone: answered or declined");
        assertTrue(bare.questions().isEmpty());
        assertEquals(json("{\"action\":\"accept\",\"content\":{}}"), AcpElicitation.result(m, bare, Map.of(), false));
    }

    @Test
    void twoFieldsWithOneTitleAreToldApart() throws Exception {
        AcpElicitation.Form form = AcpElicitation.parse(json("""
                {"mode":"form","message":"m","requestedSchema":{"type":"object","properties":{
                  "a":{"type":"string","title":"Name"},"b":{"type":"string","title":"Name"}}}}"""));
        assertNotNull(form);
        assertEquals(
                List.of("Name", "Name (b)"),
                form.questions().stream().map(AcpQuestions.Question::question).toList());
    }

    @Test
    void picksOfLabelsHoldingTheSeparatorAreFoundWhole() {
        List<AcpQuestions.Option> options =
                List.of(new AcpQuestions.Option("a, b", "", null), new AcpQuestions.Option("c", "", null));
        assertEquals(List.of("a, b", "c"), AcpElicitation.picks("a, b, c", options));
        assertEquals(List.of("c"), AcpElicitation.picks("c", options));
        assertEquals(List.of(), AcpElicitation.picks("", options));
    }

    @Test
    void theClientOffersForms() {
        JsonNode caps = AcpJson.initializeParams(m).path("clientCapabilities");
        assertTrue(caps.path("elicitation").path("form").isObject(), caps.toString());
        assertFalse(caps.path("elicitation").has("url"), "not URL mode yet");
    }
}
