package com.editora.agent;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure tests for the ACP JSON layer's edges: what it makes of missing, null, mistyped and oversized fields an agent may
 * send (the parsers never throw), and the shapes it builds from partial state.
 */
class AcpJsonMoreTest {

    private final ObjectMapper m = new ObjectMapper();

    private JsonNode json(String text) {
        try {
            return m.readTree(text);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private AcpJson.Update update(String update) {
        return AcpJson.parseUpdate(json("{\"sessionId\":\"s\",\"update\":" + update + "}"));
    }

    private AcpJson.ToolCall toolCall(String update) {
        AcpJson.ToolCall call = AcpJson.toolCall(json(update));
        assertNotNull(call);
        return call;
    }

    // --- envelopes and request params ---

    @Test
    void anErrorWithNoMessageAndANotificationWithNoParams() {
        ObjectNode err = AcpJson.errorResponse(m, m.getNodeFactory().numberNode(4), AcpJson.INTERNAL_ERROR, null);
        assertEquals("", err.path("error").path("message").asText("absent"));
        assertEquals(AcpJson.INTERNAL_ERROR, err.path("error").path("code").asInt());
        ObjectNode note = AcpJson.notification(m, "session/cancel", null);
        assertEquals("session/cancel", note.path("method").asText());
        assertFalse(note.has("params"), "no params, no field");
        assertFalse(note.has("id"));
    }

    @Test
    void editorasMetaReplacesWhatIsNotAnObjectAndKeepsWhatIs() {
        ObjectNode scalarMeta = (ObjectNode) json("{\"_meta\":\"x\"}");
        AcpJson.withEditora(scalarMeta, "fork", m.getNodeFactory().textNode("a"));
        assertEquals("a", scalarMeta.path("_meta").path("editora").path("fork").asText());

        ObjectNode scalarEditora = (ObjectNode) json("{\"_meta\":{\"other\":1,\"editora\":7}}");
        AcpJson.withEditora(scalarEditora, "fork", m.getNodeFactory().textNode("b"));
        assertEquals(
                "b", scalarEditora.path("_meta").path("editora").path("fork").asText());
        assertEquals(1, scalarEditora.path("_meta").path("other").asInt(), "the rest of _meta stays");

        ObjectNode existing = (ObjectNode) json("{\"_meta\":{\"editora\":{\"rewind\":\"u1\"}}}");
        AcpJson.withEditora(existing, "fork", m.getNodeFactory().booleanNode(true));
        assertEquals("u1", existing.path("_meta").path("editora").path("rewind").asText());
        assertTrue(existing.path("_meta").path("editora").path("fork").asBoolean());
    }

    // --- usage and compaction ---

    @Test
    void aUsagePartWithNoIdOrNoTokensIsDroppedAndTheRestDefault() {
        AcpJson.Usage u = AcpJson.parseUsage(json("""
                {"used":10,"_meta":{"editora":{"context":[
                  {"id":"","tokens":5},
                  {"id":"messages","tokens":0},
                  {"id":"system_prompt","tokens":3}]}}}
                """));
        assertEquals(10, u.used());
        assertEquals(0, u.size());
        assertNull(u.costAmount(), "no cost, no amount");
        assertEquals("USD", u.currency());
        assertEquals(
                List.of(new AcpJson.ContextPart("system_prompt", "system_prompt", 3, AcpJson.ContextPart.USED)),
                u.parts());
    }

    @Test
    void aCompactionOfNoKnownKindOrSize() {
        AcpJson.Compacted none = new AcpJson.Compacted(null, -5);
        assertEquals("", none.trigger());
        assertEquals(0, none.preTokens());
        assertEquals(":0", none.text());
        assertEquals(new AcpJson.Compacted("auto", 0), AcpJson.Compacted.of("auto"), "no colon: no size");
        assertEquals(new AcpJson.Compacted("manual", 0), AcpJson.Compacted.of("manual:lots"));
        assertEquals(new AcpJson.Compacted("auto", 1200), AcpJson.Compacted.of(" auto : 1200 "));
        ObjectNode u = new AcpJson.Compacted("manual", 42).toUpdate(m);
        assertEquals(AcpJson.COMPACTED_UPDATE, u.path("sessionUpdate").asText());
        assertEquals("manual", u.path("trigger").asText());
        assertEquals(42, u.path("preTokens").asLong());
    }

    // --- subagents ---

    @Test
    void aSubagentUpdateThatNamesNoChildIsNothing() {
        assertNull(AcpJson.parseSubagent(null));
        assertNull(AcpJson.parseSubagent(json("{\"title\":\"x\"}")));
        assertNull(AcpJson.parseSubagent(json("{\"sessionId\":\"  \"}")));
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                update("{\"sessionUpdate\":\"subagent_update\"}").kind());
    }

    @Test
    void aSubagentsStateErrorAndCancelAreReadLeniently() {
        AcpJson.SubagentPatch withError = AcpJson.parseSubagent(json("""
                {"sessionId":"c1","state":{"state":"idle","stopReason":"error","error":{"message":"boom"}},
                 "capabilities":{"cancel":{}},"title":null,"cwd":"/w"}
                """));
        assertNotNull(withError);
        assertTrue(withError.stateGiven());
        assertEquals("idle", withError.state());
        assertEquals("error", withError.stopReason());
        assertEquals("boom", withError.error());
        assertEquals(Boolean.TRUE, withError.cancellable(), "an object says it can");
        assertEquals("", withError.title(), "a null title given is empty, not unchanged");
        assertNull(withError.description(), "a description left out is unchanged");
        assertEquals("/w", withError.cwd());

        AcpJson.SubagentPatch errorText = AcpJson.parseSubagent(json("""
                {"sessionId":"c1","state":{"state":"idle","error":"boom"},"capabilities":{"cancel":true}}
                """));
        assertNotNull(errorText);
        assertNull(errorText.error(), "an error that is not an object has no message");
        assertEquals(Boolean.TRUE, errorText.cancellable());

        AcpJson.SubagentPatch bare = AcpJson.parseSubagent(json("""
                {"sessionId":"c1","state":"running","capabilities":{"cancel":false},"description":"d"}
                """));
        assertNotNull(bare);
        assertEquals("running", bare.state(), "a bare state is taken as it is");
        assertNull(bare.stopReason());
        assertEquals(Boolean.FALSE, bare.cancellable());
        assertEquals("d", bare.description());

        AcpJson.SubagentPatch odd = AcpJson.parseSubagent(json("""
                {"sessionId":"c1","state":3,"capabilities":{"cancel":"yes"}}
                """));
        assertNotNull(odd);
        assertTrue(odd.stateGiven());
        assertNull(odd.state(), "a number is no state");
        assertEquals(Boolean.FALSE, odd.cancellable(), "a string is no cancel capability");

        AcpJson.SubagentPatch noCaps = AcpJson.parseSubagent(json("{\"sessionId\":\"c1\"}"));
        assertNotNull(noCaps);
        assertFalse(noCaps.stateGiven());
        assertNull(noCaps.cancellable(), "capabilities left out: unknown");
        AcpJson.SubagentPatch noCancel = AcpJson.parseSubagent(json("{\"sessionId\":\"c1\",\"capabilities\":{}}"));
        assertNotNull(noCancel);
        assertEquals(Boolean.FALSE, noCancel.cancellable(), "capabilities with no cancel: it cannot");
    }

    @Test
    void aToolCallsChildSessionIsItsFirstSessionItemWithAnId() {
        assertNull(AcpJson.childSessionOf(null));
        assertNull(AcpJson.childSessionOf(json("{\"content\":{\"type\":\"session\",\"sessionId\":\"c\"}}")));
        assertNull(AcpJson.childSessionOf(json("{}")));
        assertEquals("c2", AcpJson.childSessionOf(json("""
                        {"content":[{"type":"content","content":{"type":"text","text":"hi"}},
                          {"type":"session","sessionId":" "},{"type":"session"},
                          {"type":"session","sessionId":"c2"},{"type":"session","sessionId":"c3"}]}
                        """)));
    }

    // --- permission requests and commands ---

    @Test
    void aRequestOfferingTheAnswerOptionIsAQuestion() {
        var answer = new AcpJson.PermissionOption(AcpQuestions.ANSWER_OPTION, "Answer", "allow_once");
        var allow = new AcpJson.PermissionOption("allow", "Allow", "allow_once");
        assertTrue(new AcpJson.PermissionRequest("q", List.of(allow, answer), null).isQuestion());
        assertFalse(new AcpJson.PermissionRequest("p", List.of(allow), null).isQuestion());
        assertFalse(new AcpJson.PermissionRequest("p", List.of(), null).isQuestion());
        AcpJson.PermissionRequest titled =
                new AcpJson.PermissionRequest("p", List.of(allow), null, "s1").titled("Shown");
        assertEquals("Shown", titled.title());
        assertEquals("s1", titled.sessionId());
        assertEquals(List.of(allow), titled.options());
    }

    @Test
    void aRequestThatCarriesQuestionsIsAQuestion() {
        AcpJson.PermissionRequest asked = AcpJson.parsePermissionRequest(json("""
                {"sessionId":"c1","toolCall":{"title":"Ask"},"options":[{"optionId":"ok","name":"OK"}],
                 "_meta":{"questions":[{"question":"Which?","options":[{"label":"A"},{"label":"B"}]}]}}
                """));
        assertEquals("Ask", asked.title());
        assertEquals("c1", asked.sessionId());
        assertEquals(1, asked.questions().size());
        assertEquals("Which?", asked.questions().get(0).question());
        assertTrue(asked.isQuestion());
        assertNull(asked.toolCall(), "a tool call with no id has no structured form");
    }

    @Test
    void aPermissionRequestWithNothingInItIsEmpty() {
        AcpJson.PermissionRequest none = AcpJson.parsePermissionRequest(null);
        assertEquals("", none.title());
        assertTrue(none.options().isEmpty());
        assertNull(none.toolCall());
        assertNull(none.sessionId());
        assertTrue(none.questions().isEmpty());
        assertEquals("", AcpJson.permissionTitle(null));
        assertEquals("", AcpJson.permissionTitle(json("{\"toolCall\":{}}")));
        assertTrue(AcpJson.parsePermissionOptions(null).isEmpty());
        assertTrue(AcpJson.parsePermissionOptions(json("{\"options\":{\"optionId\":\"a\"}}"))
                .isEmpty());
        assertEquals(
                List.of(new AcpJson.PermissionOption("b", "", "")),
                AcpJson.parsePermissionOptions(json("{\"options\":[{\"name\":\"No id\"},{\"optionId\":\"b\"}]}")),
                "an option with no id is dropped; a missing name or kind is empty");
    }

    @Test
    void commandsWithNoNameAreDroppedAndOtherShapesReadAsNone() {
        assertTrue(AcpJson.parseAvailableCommands(null).isEmpty());
        assertTrue(AcpJson.parseAvailableCommands(json("{}")).isEmpty());
        assertTrue(AcpJson.parseAvailableCommands(json("{\"availableCommands\":{\"name\":\"x\"}}"))
                .isEmpty());
        assertEquals(
                List.of(new AcpJson.AvailableCommand("review", "", null)),
                AcpJson.parseAvailableCommands(json("""
                        {"availableCommands":[{"description":"no name"},{"name":"  "},{"name":"review"}]}
                        """)),
                "a name with no slash is kept as it is; no input, no hint");
    }

    // --- session/update ---

    @Test
    void anUpdateWithNoParamsUpdateOrTypeIsOther() {
        AcpJson.Update none = AcpJson.parseUpdate(null);
        assertEquals(AcpJson.UpdateKind.OTHER, none.kind());
        assertNull(none.sessionId());
        AcpJson.Update noUpdate = AcpJson.parseUpdate(json("{\"sessionId\":\"s\"}"));
        assertEquals(AcpJson.UpdateKind.OTHER, noUpdate.kind());
        assertEquals("s", noUpdate.sessionId());
        assertEquals(AcpJson.UpdateKind.OTHER, update("{\"content\":{}}").kind());
    }

    @Test
    void aMessageMarkWithNoIdIsOther() {
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                update("{\"sessionUpdate\":\"_editora_message\"}").kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                update("{\"sessionUpdate\":\"_editora_message\",\"messageId\":\" \"}")
                        .kind());
        AcpJson.Update mark = update("{\"sessionUpdate\":\"_editora_message\",\"messageId\":\"u9\"}");
        assertEquals(AcpJson.UpdateKind.MESSAGE_MARK, mark.kind());
        assertEquals("u9", mark.text());
    }

    @Test
    void aChunkWithNoTextIsEmpty() {
        assertEquals("", AcpJson.contentText(null));
        assertEquals("", AcpJson.contentText(json("{}")));
        assertEquals("", AcpJson.contentText(json("{\"content\":{\"type\":\"image\"}}")));
        AcpJson.Update thought = update("{\"sessionUpdate\":\"agent_thought_chunk\",\"content\":{\"text\":\"hm\"}}");
        assertEquals(AcpJson.UpdateKind.AGENT_THOUGHT, thought.kind());
        assertEquals("hm", thought.text());
    }

    @Test
    void aToolCallsInputFingerprintIsNullForNoArgumentsAndEqualForEqualOnes() {
        assertNull(AcpJson.inputOf(json("{}")));
        assertNull(AcpJson.inputOf(json("{\"rawInput\":null}")));
        assertNull(AcpJson.inputOf(json("{\"rawInput\":{}}")));
        assertNull(AcpJson.inputOf(json("{\"rawInput\":[]}")));
        String a = AcpJson.inputOf(json("{\"rawInput\":{\"path\":\"a\",\"n\":1}}"));
        assertNotNull(a);
        assertTrue(a.endsWith(":2"), "the field count closes it: " + a);
        assertEquals(a, AcpJson.inputOf(json("{\"rawInput\":{\"path\":\"a\",\"n\":1}}")));
        assertNotEquals(a, AcpJson.inputOf(json("{\"rawInput\":{\"path\":\"b\",\"n\":1}}")));
        String scalar = AcpJson.inputOf(json("{\"rawInput\":\"ls\"}"));
        assertNotNull(scalar, "a scalar is an argument too");
        assertTrue(scalar.endsWith(":0"));
        assertEquals(
                a,
                update("{\"sessionUpdate\":\"tool_call_update\",\"toolCallId\":\"t\","
                                + "\"rawInput\":{\"path\":\"a\",\"n\":1}}")
                        .input());
    }

    @Test
    void aToolCallsLabelIsItsKindWhenItHasNoTitle() {
        assertEquals(
                "read",
                update("{\"sessionUpdate\":\"tool_call\",\"toolCallId\":\"t\",\"title\":\"\",\"kind\":\"read\"}")
                        .text());
        assertEquals(
                "edit",
                update("{\"sessionUpdate\":\"tool_call\",\"toolCallId\":\"t\",\"kind\":\"edit\"}")
                        .text());
        assertEquals(
                "",
                update("{\"sessionUpdate\":\"tool_call\",\"toolCallId\":\"t\"}").text());
    }

    // --- session/new and config state ---

    @Test
    void catalogsThatAreNotListsKeepTheirCurrentIdButOfferNothing() {
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(json("""
                {"sessionId":"s","models":{"currentModelId":"m1","availableModels":{"modelId":"m1"}},
                 "modes":{"currentModeId":"plan"}}
                """));
        assertEquals("m1", info.currentModelId());
        assertTrue(info.models().isEmpty());
        assertEquals("plan", info.currentModeId());
        assertTrue(info.modes().isEmpty());
        assertTrue(info.efforts().isEmpty());
        assertNull(info.currentEffortId());
    }

    @Test
    void aCatalogWithNoListAndAModesListThatIsNotOne() {
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(json("""
                {"models":{"currentModelId":"m1"},"modes":{"currentModeId":"plan","availableModes":{"id":"plan"}},
                 "configOptions":[{"id":"mode","category":"mode","type":"select","currentValue":"ask"}]}
                """));
        assertNull(info.sessionId());
        assertEquals("m1", info.currentModelId());
        assertTrue(info.models().isEmpty());
        assertEquals("ask", info.currentModeId(), "the config option wins");
        assertTrue(info.modes().isEmpty(), "an option with no values offers none");
    }

    @Test
    void configOptionsWithNoUsableIdOrValuesAreSkipped() {
        JsonNode result = json("""
                {"configOptions":[
                  {"id":7,"category":"model","type":"select"},
                  {"id":" ","category":"model","type":"select"},
                  {"id":"pick","category":"model","type":"boolean"},
                  {"id":"m","category":"model","type":"select","currentValue":"a",
                   "options":[{"name":"no value"},{"value":3,"name":"number"},{"value":"a","name":"A"},
                              {"group":"g","options":{"value":"b"}}]},
                  {"id":"e","category":"thought_level","type":"select","options":{"value":"x"}}]}
                """);
        assertEquals("m", AcpJson.configOption(result, "model").path("id").asText());
        assertNull(AcpJson.configOption(null, "model"));
        assertNull(AcpJson.configOption(json("{\"configOptions\":{}}"), "model"));
        assertNull(AcpJson.configOption(result, "mode"));
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(result);
        assertEquals(List.of(new AcpJson.ModelInfo("a", "A", "")), info.models());
        assertEquals("a", info.currentModelId());
        assertTrue(info.efforts().isEmpty(), "options that are not a list offer nothing");
    }

    @Test
    void aConfigAnswerReplacesTheOptionsOnlyWhenItCarriesAList() {
        JsonNode answer = json("{\"configOptions\":[{\"id\":\"m\"}]}");
        ObjectNode fromNothing = AcpJson.withConfigAnswer(null, answer);
        assertEquals("m", fromNothing.path("configOptions").path(0).path("id").asText());

        JsonNode state = json("{\"sessionId\":\"s\",\"configOptions\":[{\"id\":\"old\"}]}");
        ObjectNode kept = AcpJson.withConfigAnswer(state, json("{\"configOptions\":{\"id\":\"x\"}}"));
        assertEquals(state, kept, "an answer with no list leaves the state");
        ObjectNode replaced = AcpJson.withConfigAnswer(state, answer);
        assertEquals("m", replaced.path("configOptions").path(0).path("id").asText());
        assertEquals("s", replaced.path("sessionId").asText());
        assertEquals("old", state.path("configOptions").path(0).path("id").asText(), "state is not changed");
        assertEquals(json("{}"), AcpJson.withConfigAnswer(m.getNodeFactory().textNode("x"), json("{}")));
    }

    @Test
    void theCurrentModelMovesInItsCatalogAndItsFirstMatchingSelectOnly() {
        JsonNode state = json("""
                {"models":{"currentModelId":"old"},"modes":[],
                 "configOptions":["text",
                   {"type":"boolean","category":"model","currentValue":"x"},
                   {"type":"select","category":"mode","currentValue":"plan"},
                   {"type":"select","category":"model","currentValue":"old"},
                   {"type":"select","category":"model","currentValue":"second"}]}
                """);
        ObjectNode model = AcpJson.withCurrent(state, "model", "new");
        assertEquals("new", model.path("models").path("currentModelId").asText());
        JsonNode options = model.path("configOptions");
        assertEquals("x", options.path(1).path("currentValue").asText(), "not a select");
        assertEquals("plan", options.path(2).path("currentValue").asText(), "another category");
        assertEquals("new", options.path(3).path("currentValue").asText());
        assertEquals("second", options.path(4).path("currentValue").asText(), "only the first one moves");
        assertEquals("old", state.path("models").path("currentModelId").asText(), "state is not changed");

        ObjectNode mode = AcpJson.withCurrent(state, "mode", "build");
        assertTrue(mode.path("modes").isArray(), "a catalog that is not an object is left");
        assertEquals(
                "build", mode.path("configOptions").path(2).path("currentValue").asText());

        ObjectNode fromNothing = AcpJson.withCurrent(null, "mode", "build");
        assertEquals(json("{}"), fromNothing);
        ObjectNode noList = AcpJson.withCurrent(json("{\"configOptions\":{}}"), "model", "m");
        assertEquals(json("{\"configOptions\":{}}"), noList);
    }

    // --- tool calls ---

    @Test
    void locationsWithNoPathAreDroppedAndALineThatIsNotANumberIsUnknown() {
        AcpJson.ToolCall call = toolCall("""
                {"toolCallId":"t","locations":[{"path":""},{"line":3},{"path":"/a","line":"x"},{"path":"/b","line":4}]}
                """);
        assertEquals(List.of(new AcpJson.Location("/a", null), new AcpJson.Location("/b", 4)), call.locations());
        assertTrue(toolCall("{\"toolCallId\":\"t\",\"locations\":{\"path\":\"/a\"}}")
                .locations()
                .isEmpty());
        assertEquals(
                "",
                toolCall("{\"toolCallId\":\"t\",\"content\":{\"type\":\"content\"}}")
                        .output());
    }

    @Test
    void diffBlocksWithNoPathAreSkippedAndAKnownPathIsNotListedTwice() {
        AcpJson.ToolCall call = toolCall("""
                {"toolCallId":"t","locations":[{"path":"/a.txt","line":2}],"content":[
                  {"type":"diff","oldText":"x","newText":"y"},
                  {"type":"diff","path":"","newText":"y"},
                  {"type":"diff","path":"/a.txt","oldText":"x","newText":"y"},
                  {"type":"diff","path":"/b.txt","oldText":"x"},
                  {"type":"diff","path":"/c.txt","newText":null}]}
                """);
        assertEquals(
                List.of(
                        new AcpJson.Location("/a.txt", 2),
                        new AcpJson.Location("/b.txt", null),
                        new AcpJson.Location("/c.txt", null)),
                call.locations());
        assertEquals(1, call.diffs().size(), "a diff with no new text has no preview");
        assertEquals("/a.txt", call.diffs().get(0).path());
        assertEquals("", call.output(), "a diff is no output");
    }

    @Test
    void aCallOfManyFilesGetsAtMostTwentyPreviewsAndListsTheRest() {
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < AcpJson.MAX_DIFFS + 3; i++) {
            content.append(i == 0 ? "" : ",")
                    .append("{\"type\":\"diff\",\"path\":\"/f")
                    .append(i)
                    .append("\",\"oldText\":\"a\",\"newText\":\"b\"}");
        }
        AcpJson.ToolCall call = toolCall("{\"toolCallId\":\"t\",\"content\":[" + content + "]}");
        assertEquals(AcpJson.MAX_DIFFS, call.diffs().size());
        assertEquals(AcpJson.MAX_DIFFS + 3, call.locations().size());
        assertEquals("/f22", call.locations().get(22).path());
    }

    @Test
    void aCallKeepsAtMostEightPicturesAndNoTextForTheRest() {
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < AcpJson.MAX_IMAGES + 2; i++) {
            content.append(i == 0 ? "" : ",")
                    .append("{\"type\":\"image\",\"mimeType\":\"image/png\",\"data\":\"QUJD\",\"uri\":\"shot")
                    .append(i)
                    .append(".png\"}");
        }
        AcpJson.ToolCall call = toolCall("{\"toolCallId\":\"t\",\"content\":[" + content + "]}");
        assertEquals(AcpJson.MAX_IMAGES, call.images().size());
        assertEquals("shot0.png", call.images().get(0).name(), "a uri with no slash is its own name");
        assertEquals("", call.output());
    }

    @Test
    void aPictureNeedsAShownTypeAndItsNameIsTheLastPartOfItsUri() {
        assertNull(AcpJson.image(json("{\"type\":\"content\"}")), "content with no block");
        assertNull(AcpJson.image(json("{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"x\"}}")));
        assertNull(AcpJson.image(json("{\"type\":\"image\",\"mimeType\":\"image/svg+xml\",\"data\":\"QUJD\"}")));
        assertNull(AcpJson.image(json("{\"type\":\"image\",\"data\":\"QUJD\"}")), "no type, not shown");
        TranscriptImage wrapped = AcpJson.image(json("""
                {"type":"content","content":{"type":"image","mimeType":"image/png","data":"QUJD",
                 "uri":"file:///tmp/shots/one.png"}}
                """));
        assertNotNull(wrapped);
        assertEquals("one.png", wrapped.name());
        assertEquals("image/png", wrapped.mimeType());
        TranscriptImage blank = AcpJson.image(
                json("{\"type\":\"image\",\"mimeType\":\"image/png\",\"data\":\"QUJD\"," + "\"uri\":\"  \"}"));
        assertNotNull(blank);
        assertEquals("", blank.name(), "a blank uri names nothing");
        TranscriptImage noUri =
                AcpJson.image(json("{\"type\":\"image\",\"mimeType\":\"image/png\",\"data\":\"QUJD\"}"));
        assertNotNull(noUri);
        assertEquals("", noUri.name());
    }

    @Test
    void emptyPiecesAreSkippedAndOutputPastTheCapTakesNoMore() {
        String big = "x".repeat(AcpJson.MAX_TOOL_OUTPUT_CHARS + 5);
        AcpJson.ToolCall call = toolCall("{\"toolCallId\":\"t\",\"content\":["
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"\"}},"
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\"}},"
                + "{\"type\":\"other\",\"text\":\"ignored\"},"
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"" + big + "\"}},"
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"after\"}}]}");
        assertEquals(AcpJson.MAX_TOOL_OUTPUT_CHARS + 1, call.output().length());
        assertTrue(call.output().endsWith("x…"));
        assertFalse(call.output().contains("after"), "nothing past the cap");
    }

    @Test
    void problemsNeedBothCountsAndACommandMayBeAList() {
        assertNull(toolCall("{\"toolCallId\":\"t\",\"_meta\":{\"editora\":{\"errors\":1}}}")
                .problems());
        assertNull(toolCall("{\"toolCallId\":\"t\",\"_meta\":{\"editora\":{\"errors\":\"1\",\"warnings\":2}}}")
                .problems());
        assertEquals(
                new AcpJson.Problems(1, 2),
                toolCall("{\"toolCallId\":\"t\",\"_meta\":{\"editora\":{\"errors\":1,\"warnings\":2}}}")
                        .problems());
        assertEquals(
                "git status --short",
                toolCall("{\"toolCallId\":\"t\",\"rawInput\":{\"command\":[\"git\",\"status\",\"--short\"]}}")
                        .command());
        assertEquals(
                "",
                toolCall("{\"toolCallId\":\"t\",\"rawInput\":{\"command\":[]}}").command());
        assertNull(
                toolCall("{\"toolCallId\":\"t\",\"rawInput\":{\"command\":5}}").command());
    }

    @Test
    void aPlanCarriedOnlyAsInputIsTheOutputOfASwitchModeCall() {
        assertEquals(
                "1. Fix it",
                toolCall("{\"toolCallId\":\"t\",\"kind\":\"switch_mode\",\"rawInput\":{\"plan\":\"1. Fix it\"}}")
                        .output());
        assertEquals(
                "From content",
                toolCall("{\"toolCallId\":\"t\",\"kind\":\"switch_mode\",\"rawInput\":{\"plan\":\"1. Fix it\"},"
                                + "\"content\":[{\"type\":\"content\",\"content\":{\"type\":\"text\","
                                + "\"text\":\"From content\"}}]}")
                        .output(),
                "content wins");
        assertEquals(
                "",
                toolCall("{\"toolCallId\":\"t\",\"kind\":\"execute\",\"rawInput\":{\"plan\":\"1. Fix it\"}}")
                        .output());
        assertEquals(
                "",
                toolCall("{\"toolCallId\":\"t\",\"kind\":\"switch_mode\",\"rawInput\":{\"plan\":{\"steps\":[]}}}")
                        .output());
    }

    // --- plans ---

    @Test
    void aFilePlansLinkIsNamedByItsLastSegment() {
        assertEquals(
                "[plans](file:///home/me/plans/)",
                update("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\","
                                + "\"uri\":\"file:///home/me/plans/\"}}")
                        .text());
        assertEquals(
                "[notes.md](notes.md)",
                update("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\","
                                + "\"uri\":\"notes.md\"}}")
                        .text());
        assertEquals(
                "[/](/)",
                update("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\","
                                + "\"uri\":\"/\"}}")
                        .text(),
                "a uri with no name is shown whole");
        assertEquals(
                "[a\\]b.md](file:///a]b.md)",
                update("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\","
                                + "\"uri\":\"file:///a]b.md\"}}")
                        .text());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                update("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\"}}")
                        .kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                update("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\","
                                + "\"uri\":\" \"}}")
                        .kind());
    }

    @Test
    void planEntriesThatAreNotAListOrHaveNoContent() {
        AcpJson.Update notAList = update("{\"sessionUpdate\":\"plan\",\"entries\":{\"content\":\"x\"}}");
        assertEquals(AcpJson.UpdateKind.PLAN, notAList.kind());
        assertEquals("", notAList.text());
        assertTrue(notAList.planEntries().isEmpty());
        AcpJson.Update noEntries = update("{\"sessionUpdate\":\"plan\"}");
        assertEquals("", noEntries.text());
        assertTrue(noEntries.planEntries().isEmpty());
        AcpJson.Update blanks = update("{\"sessionUpdate\":\"plan\",\"entries\":["
                + "{\"status\":\"pending\"},{\"content\":\"\"},{\"content\":\"Read\"},{\"content\":\"Fix\"}]}");
        assertEquals("Read\nFix", blanks.text(), "an entry with no content adds no line");
        assertEquals(4, blanks.planEntries().size());
        assertEquals(
                new AcpJson.PlanEntry("", "pending", ""), blanks.planEntries().get(0));
    }
}
