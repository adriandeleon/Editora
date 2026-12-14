package com.editora.agent;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure tests for the ACP JSON layer: envelopes, request params, and incoming-message parsing. */
class AcpJsonTest {

    private final ObjectMapper m = new ObjectMapper();

    @Test
    void sessionConfigOptionsSupersedeLegacyCatalogsAndFlattenGroups() throws Exception {
        var result = m.readTree("""
                {"sessionId":"s1","models":{"currentModelId":"old","availableModels":[]},
                 "modes":{"currentModeId":"old","availableModes":[]},
                 "configOptions":[
                   {"id":"llm-selector","category":"model","type":"select","currentValue":"local/model",
                    "options":[{"group":"local","name":"Local","options":[
                      {"value":"local/model","name":"Local Model","description":"On this machine"}]}]},
                   {"id":"second-model","category":"model","type":"select","currentValue":"ignored","options":[]},
                   {"id":"permission-mode","category":"mode","type":"select","currentValue":"plan",
                    "options":[{"value":"plan","name":"Plan"},{"value":"build","name":"Build"}]}]}
                """);
        var info = AcpJson.parseSessionInfo(result);
        assertEquals("local/model", info.currentModelId());
        assertEquals(List.of(new AcpJson.ModelInfo("local/model", "Local Model", "On this machine")), info.models());
        assertEquals("plan", info.currentModeId());
        assertEquals(2, info.modes().size());
        assertEquals(
                "llm-selector", AcpJson.configOption(result, "model").path("id").asText());
        var params = AcpJson.setConfigOptionParams(m, "s1", "llm-selector", "local/model");
        assertEquals("s1", params.path("sessionId").asText());
        assertEquals("llm-selector", params.path("configId").asText());
        assertEquals("local/model", params.path("value").asText());
    }

    /** ADE review 2026-12-10, U13: an effort or reasoning level the agent offers ({@code thought_level}) is read. */
    @Test
    void aThoughtLevelConfigOptionIsTheSessionsEffort() throws Exception {
        var result = m.readTree("""
                {"sessionId":"s1","configOptions":[
                   {"id":"effort","category":"thought_level","type":"select","currentValue":"high",
                    "options":[{"value":"low","name":"Low","description":"fast"},{"value":"high","name":"High"}]}]}
                """);
        var info = AcpJson.parseSessionInfo(result);
        assertEquals("high", info.currentEffortId());
        assertEquals(
                List.of(new AcpJson.ModeInfo("low", "Low", "fast"), new AcpJson.ModeInfo("high", "High", "")),
                info.efforts());
        assertTrue(info.models().isEmpty(), "an effort is not a model");
        var none = AcpJson.parseSessionInfo(m.readTree("{\"sessionId\":\"s1\"}"));
        assertTrue(none.efforts().isEmpty());
        assertNull(none.currentEffortId());
    }

    @Test
    void unsupportedConfigOptionsDoNotHideLegacyCatalogs() throws Exception {
        var result = m.readTree("""
                {"models":{"currentModelId":"legacy","availableModels":[]},"configOptions":[
                  {"id":"model","category":"model","type":"boolean","currentValue":true},
                  {"id":"","category":"model","type":"select","currentValue":"bad"},
                  {"id":"custom","type":"select","currentValue":"value"}]}
                """);
        assertEquals("legacy", AcpJson.parseSessionInfo(result).currentModelId());
        assertNull(AcpJson.configOption(result, "model"));
        assertNull(AcpJson.configOption(null, "model"));
    }

    @Test
    void requestEnvelopeCarriesIdMethodParams() throws Exception {
        ObjectNode n = AcpJson.request(m, 7, "session/prompt", AcpJson.promptParams(m, "s1", "hi"));
        assertEquals("2.0", n.get("jsonrpc").asText());
        assertEquals(7, n.get("id").asLong());
        assertEquals("session/prompt", n.get("method").asText());
        assertEquals("hi", n.get("params").get("prompt").get(0).get("text").asText());
        // newline-delimited transport: a serialized message must be a single line
        assertFalse(m.writeValueAsString(n).contains("\n"));
    }

    @Test
    void notificationHasNoId() {
        ObjectNode n = AcpJson.notification(m, "session/cancel", AcpJson.cancelParams(m, "s1"));
        assertFalse(n.has("id"));
        assertEquals("s1", n.get("params").get("sessionId").asText());
    }

    @Test
    void initializeDeclaresFsCapabilities() {
        ObjectNode p = AcpJson.initializeParams(m);
        assertEquals(AcpJson.PROTOCOL_VERSION, p.get("protocolVersion").asInt());
        assertTrue(p.get("clientCapabilities").get("fs").get("readTextFile").asBoolean());
        assertTrue(p.get("clientCapabilities").get("fs").get("writeTextFile").asBoolean());
    }

    @Test
    void newSessionCarriesCwdAndEmptyMcpServers() {
        ObjectNode p = AcpJson.newSessionParams(m, "/work/proj");
        assertEquals("/work/proj", p.get("cwd").asText());
        assertTrue(p.get("mcpServers").isArray());
        assertEquals(0, p.get("mcpServers").size());
    }

    @Test
    void errorResponseShape() {
        ObjectNode n = AcpJson.errorResponse(m, m.getNodeFactory().numberNode(3), AcpJson.METHOD_NOT_FOUND, "nope");
        assertEquals(AcpJson.METHOD_NOT_FOUND, n.get("error").get("code").asInt());
        assertEquals("nope", n.get("error").get("message").asText());
    }

    @Test
    void nullResultResponseIsJsonNull() {
        ObjectNode n = AcpJson.response(m, m.getNodeFactory().numberNode(4), null);
        assertTrue(n.get("result").isNull());
    }

    @Test
    void parsesAgentMessageChunk() throws Exception {
        JsonNode params = m.readTree("{\"sessionId\":\"s1\",\"update\":{\"sessionUpdate\":\"agent_message_chunk\","
                + "\"content\":{\"type\":\"text\",\"text\":\"Hello\"}}}");
        AcpJson.Update u = AcpJson.parseUpdate(params);
        assertEquals(AcpJson.UpdateKind.AGENT_MESSAGE, u.kind());
        assertEquals("s1", u.sessionId());
        assertEquals("Hello", u.text());
    }

    @Test
    void parsesToolCallTitleAndUpdateStatus() throws Exception {
        AcpJson.Update call = AcpJson.parseUpdate(m.readTree(
                "{\"sessionId\":\"s\",\"update\":{\"sessionUpdate\":\"tool_call\",\"title\":\"Read main.java\"}}"));
        assertEquals(AcpJson.UpdateKind.TOOL_CALL, call.kind());
        assertEquals("Read main.java", call.text());
        AcpJson.Update upd = AcpJson.parseUpdate(m.readTree(
                "{\"sessionId\":\"s\",\"update\":{\"sessionUpdate\":\"tool_call_update\",\"status\":\"failed\"}}"));
        assertEquals(AcpJson.UpdateKind.TOOL_CALL_UPDATE, upd.kind());
        assertEquals("failed", upd.text());
    }

    @Test
    void aToolCallKeepsItsIdKindStatusFilesOutputAndCommand() throws Exception {
        AcpJson.Update call = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"s","update":{"sessionUpdate":"tool_call","toolCallId":"t1","title":"Run tests",
                 "kind":"execute","status":"in_progress","rawInput":{"command":["mvn","-q","test"]},
                 "locations":[{"path":"/p/A.java","line":12},{"path":"/p/B.java"},{"path":""}],
                 "content":[{"type":"content","content":{"type":"text","text":"one"}},
                            {"type":"diff","path":"/p/C.java","oldText":"a","newText":"b"},
                            {"type":"content","content":{"type":"text","text":"two"}}]}}"""));
        assertEquals("Run tests", call.text(), "the old text stays the title");
        AcpJson.ToolCall t = call.toolCall();
        assertNotNull(t);
        assertEquals("t1", t.id());
        assertEquals("execute", t.kind());
        assertEquals("in_progress", t.status());
        assertEquals("mvn -q test", t.command());
        assertEquals("one\ntwo", t.output());
        assertEquals(
                List.of(
                        new AcpJson.Location("/p/A.java", 12),
                        new AcpJson.Location("/p/B.java", null),
                        new AcpJson.Location("/p/C.java", null)),
                t.locations(),
                "a diff names its file; an empty path is dropped");
    }

    @Test
    void aDiffBlockBecomesAPreviewAndMetaSaysTheProblems() throws Exception {
        AcpJson.Update upd = AcpJson.parseUpdate(m.readTree("""
                {"update":{"sessionUpdate":"tool_call_update","toolCallId":"t","status":"completed",
                 "content":[{"type":"diff","path":"/p/A.java","oldText":"a\\nb\\n","newText":"a\\nc\\n"},
                            {"type":"diff","path":"/p/New.java","newText":"x\\n"},
                            {"type":"diff","path":"/p/NoText.java"}],
                 "_meta":{"editora":{"errors":0,"warnings":2}}}}"""));
        AcpJson.ToolCall t = upd.toolCall();
        assertEquals(2, t.diffs().size(), "a diff with no newText names its file only");
        assertEquals(1, t.diffs().get(0).added());
        assertEquals(1, t.diffs().get(0).removed());
        assertTrue(t.diffs().get(1).created());
        assertEquals(3, t.locations().size());
        assertEquals(new AcpJson.Problems(0, 2), t.problems());
    }

    @Test
    void aPermissionRequestKeepsItsToolCall() throws Exception {
        AcpJson.PermissionRequest r = AcpJson.parsePermissionRequest(m.readTree("""
                {"sessionId":"s","toolCall":{"toolCallId":"ask-1","title":"Edit A.java","kind":"edit",
                 "content":[{"type":"diff","path":"/p/A.java","oldText":"a","newText":"b"}]},
                 "options":[{"optionId":"allow_once","name":"Allow","kind":"allow_once"}]}"""));
        assertEquals("Edit A.java", r.title());
        assertEquals(1, r.options().size());
        assertEquals("ask-1", r.toolCall().id());
        assertEquals(1, r.toolCall().diffs().size());
        assertNull(
                AcpJson.parsePermissionRequest(m.readTree("{\"options\":[]}")).toolCall());
    }

    @Test
    void aToolCallUpdateLeavesWhatItDoesNotSayUnset() throws Exception {
        AcpJson.Update upd = AcpJson.parseUpdate(m.readTree("""
                {"update":{"sessionUpdate":"tool_call_update","toolCallId":"t1","status":"completed"}}"""));
        AcpJson.ToolCall t = upd.toolCall();
        assertNotNull(t);
        assertEquals("completed", t.status());
        assertNull(t.title());
        assertNull(t.kind());
        assertNull(t.command());
        assertEquals(List.of(), t.locations());
        assertEquals("", t.output());
    }

    @Test
    void aToolCallWithoutAnIdHasNoStructuredForm() throws Exception {
        AcpJson.Update call =
                AcpJson.parseUpdate(m.readTree("{\"update\":{\"sessionUpdate\":\"tool_call\",\"title\":\"ls\"}}"));
        assertNull(call.toolCall());
        assertEquals("ls", call.text());
    }

    @Test
    void aToolCallsOutputIsCappedForThePanel() throws Exception {
        String big = "x".repeat(AcpJson.MAX_TOOL_OUTPUT_CHARS * 2);
        AcpJson.Update upd = AcpJson.parseUpdate(
                m.readTree("{\"update\":{\"sessionUpdate\":\"tool_call_update\",\"toolCallId\":\"t\",\"content\":"
                        + "[{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"" + big + "\"}}]}}"));
        assertEquals(AcpJson.MAX_TOOL_OUTPUT_CHARS + 1, upd.toolCall().output().length());
    }

    @Test
    void attachmentsAreLinksOrEmbeddedTextOrTextBlocks() {
        List<AcpJson.Attachment> atts = List.of(
                new AcpJson.Attachment("file:///p/A.java", "A.java", null),
                new AcpJson.Attachment("editora:problems", "Problems", "A.java:3 error: x"));
        JsonNode embedded = AcpJson.promptParams(m, "s", "look", atts, true).get("prompt");
        assertEquals(3, embedded.size());
        assertEquals("look", embedded.get(0).get("text").asText());
        assertEquals("resource_link", embedded.get(1).get("type").asText());
        assertEquals("file:///p/A.java", embedded.get(1).get("uri").asText());
        assertEquals("resource", embedded.get(2).get("type").asText());
        assertEquals(
                "A.java:3 error: x", embedded.get(2).get("resource").get("text").asText());
        JsonNode plain = AcpJson.promptParams(m, "s", "look", atts, false).get("prompt");
        assertEquals("text", plain.get(2).get("type").asText(), "an agent without embeddedContext gets text");
        assertTrue(plain.get(2).get("text").asText().contains("A.java:3 error: x"));
    }

    @Test
    void availableCommandsDropTheirSlashAndKeepTheHint() throws Exception {
        List<AcpJson.AvailableCommand> cmds = AcpJson.parseAvailableCommands(m.readTree("""
                {"sessionUpdate":"available_commands_update","availableCommands":[
                  {"name":"compact","description":"Compact the chat"},
                  {"name":"/review","description":"Review","input":{"hint":"what to review"}},
                  {"description":"no name"}]}"""));
        assertEquals(
                List.of(
                        new AcpJson.AvailableCommand("compact", "Compact the chat", null),
                        new AcpJson.AvailableCommand("review", "Review", "what to review")),
                cmds);
    }

    @Test
    void anImageAttachmentIsAnImageBlock() {
        AcpJson.Attachment shot = AcpJson.Attachment.image("file:///p/shot.png", "shot.png", "image/png", "QUJD");
        assertTrue(shot.isImage());
        assertFalse(new AcpJson.Attachment("file:///p/a.txt", "a.txt", "x").isImage());
        JsonNode block = AcpJson.promptParams(m, "s", "see", List.of(shot), false)
                .get("prompt")
                .get(1);
        assertEquals("image", block.get("type").asText());
        assertEquals("image/png", block.get("mimeType").asText());
        assertEquals("QUJD", block.get("data").asText());
    }

    @Test
    void parsesPlanEntries() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(
                m.readTree("{\"sessionId\":\"s\",\"update\":{\"sessionUpdate\":\"plan\",\"entries\":"
                        + "[{\"content\":\"step one\",\"status\":\"completed\"},"
                        + "{\"content\":\"step two\",\"status\":\"in_progress\"},"
                        + "{\"content\":\"step three\"}]}}"));
        assertEquals(AcpJson.UpdateKind.PLAN, u.kind());
        assertEquals("step one\nstep two\nstep three", u.text());
        assertEquals(3, u.planEntries().size());
        assertEquals(
                new AcpJson.PlanEntry("step one", "completed"), u.planEntries().get(0));
        assertEquals(
                new AcpJson.PlanEntry("step two", "in_progress"),
                u.planEntries().get(1));
        // a missing "status" field defaults to empty string (textOrEmpty semantics), never null
        assertEquals(new AcpJson.PlanEntry("step three", ""), u.planEntries().get(2));
    }

    @Test
    void parsesAPlanEntrysPriorityWhenTheAgentSendsOne() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(
                m.readTree("{\"sessionId\":\"s\",\"update\":{\"sessionUpdate\":\"plan\",\"entries\":"
                        + "[{\"content\":\"fix it\",\"status\":\"pending\",\"priority\":\"high\"},"
                        + "{\"content\":\"tidy\",\"status\":\"pending\"}]}}"));
        assertEquals(
                new AcpJson.PlanEntry("fix it", "pending", "high"),
                u.planEntries().get(0));
        assertEquals("", u.planEntries().get(1).priority(), "none sent: empty, never null");
    }

    @Test
    void nonPlanUpdatesHaveEmptyPlanEntries() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(m.readTree("{\"sessionId\":\"s1\",\"update\":{\"sessionUpdate\":"
                + "\"agent_message_chunk\",\"content\":{\"type\":\"text\",\"text\":\"hi\"}}}"));
        assertEquals(List.of(), u.planEntries());
    }

    @Test
    void parsesModeChangedUpdate() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(
                m.readTree(
                        "{\"sessionId\":\"s\",\"update\":{\"sessionUpdate\":\"current_mode_update\",\"currentModeId\":\"plan\"}}"));
        assertEquals(AcpJson.UpdateKind.MODE_CHANGED, u.kind());
        assertEquals("plan", u.text());
    }

    @Test
    void parsesSessionInfoModelsAndModes() throws Exception {
        JsonNode result = m.readTree("{\"sessionId\":\"s1\","
                + "\"models\":{\"currentModelId\":\"opus\",\"availableModels\":["
                + "{\"modelId\":\"opus\",\"name\":\"Claude Opus\",\"description\":\"Most capable\"},"
                + "{\"modelId\":\"sonnet\",\"name\":\"Claude Sonnet\",\"description\":\"Balanced\"}]},"
                + "\"modes\":{\"currentModeId\":\"default\",\"availableModes\":["
                + "{\"id\":\"default\",\"name\":\"Default\",\"description\":\"Standard behavior\"},"
                + "{\"id\":\"plan\",\"name\":\"Plan Mode\",\"description\":\"Planning, no execution\"}]}}");
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(result);
        assertEquals("s1", info.sessionId());
        assertEquals("opus", info.currentModelId());
        assertEquals(2, info.models().size());
        assertEquals(
                new AcpJson.ModelInfo("opus", "Claude Opus", "Most capable"),
                info.models().get(0));
        assertEquals("default", info.currentModeId());
        assertEquals(2, info.modes().size());
        assertEquals(
                new AcpJson.ModeInfo("plan", "Plan Mode", "Planning, no execution"),
                info.modes().get(1));
    }

    @Test
    void parseSessionInfoIsNullSafe() {
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(null);
        assertNull(info.sessionId());
        assertEquals(List.of(), info.models());
        assertNull(info.currentModelId());
        assertEquals(List.of(), info.modes());
        assertNull(info.currentModeId());
    }

    @Test
    void setModelAndSetModeParamsShape() {
        ObjectNode modelParams = AcpJson.setModelParams(m, "s1", "opus");
        assertEquals("s1", modelParams.get("sessionId").asText());
        assertEquals("opus", modelParams.get("modelId").asText());
        ObjectNode modeParams = AcpJson.setModeParams(m, "s1", "plan");
        assertEquals("s1", modeParams.get("sessionId").asText());
        assertEquals("plan", modeParams.get("modeId").asText());
    }

    @Test
    void resumeSessionParamsShape() {
        ObjectNode p = AcpJson.resumeSessionParams(m, "s1", "/home/u/proj");
        assertEquals("s1", p.get("sessionId").asText());
        assertEquals("/home/u/proj", p.get("cwd").asText());
        assertTrue(p.get("mcpServers").isArray());
        assertEquals(0, p.get("mcpServers").size());
    }

    @Test
    void unknownUpdateKindIsOtherNeverThrows() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(
                m.readTree("{\"sessionId\":\"s\",\"update\":{\"sessionUpdate\":\"something_new\"}}"));
        assertEquals(AcpJson.UpdateKind.OTHER, u.kind());
        assertEquals(AcpJson.UpdateKind.OTHER, AcpJson.parseUpdate(null).kind());
    }

    @Test
    void parsesPermissionOptionsAndTitle() throws Exception {
        JsonNode params = m.readTree("{\"sessionId\":\"s\",\"toolCall\":{\"title\":\"Run npm test\"},\"options\":["
                + "{\"optionId\":\"allow\",\"name\":\"Allow\",\"kind\":\"allow_once\"},"
                + "{\"optionId\":\"reject\",\"name\":\"Reject\",\"kind\":\"reject_once\"}]}");
        List<AcpJson.PermissionOption> options = AcpJson.parsePermissionOptions(params);
        assertEquals(2, options.size());
        assertEquals("allow", options.get(0).optionId());
        assertEquals("Allow", options.get(0).name());
        assertEquals("Run npm test", AcpJson.permissionTitle(params));
    }

    @Test
    void permissionOutcomeSelectedAndCancelled() {
        ObjectNode selected = AcpJson.permissionOutcome(m, "allow");
        assertEquals("selected", selected.get("outcome").get("outcome").asText());
        assertEquals("allow", selected.get("outcome").get("optionId").asText());
        ObjectNode cancelled = AcpJson.permissionOutcome(m, null);
        assertEquals("cancelled", cancelled.get("outcome").get("outcome").asText());
        assertNull(cancelled.get("outcome").get("optionId"));
    }

    @Test
    void aSessionGivesTheAgentEditorasServerToStartOverStdio() {
        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        var server = new AcpJson.McpServer("editora", "/opt/editora/bin/Editora", java.util.List.of("mcp"));
        var p = AcpJson.newSessionParams(m, "/r", java.util.List.of(server));
        org.junit.jupiter.api.Assertions.assertEquals(
                "editora", p.at("/mcpServers/0/name").asText());
        org.junit.jupiter.api.Assertions.assertEquals(
                "/opt/editora/bin/Editora", p.at("/mcpServers/0/command").asText());
        org.junit.jupiter.api.Assertions.assertEquals(
                "mcp", p.at("/mcpServers/0/args/0").asText());
        org.junit.jupiter.api.Assertions.assertTrue(p.at("/mcpServers/0/env").isArray(), "ACP wants env, even empty");
        var r = AcpJson.resumeSessionParams(m, "s1", "/r", java.util.List.of(server));
        org.junit.jupiter.api.Assertions.assertEquals(
                "editora", r.at("/mcpServers/0/name").asText());
        org.junit.jupiter.api.Assertions.assertEquals(
                0, AcpJson.newSessionParams(m, "/r").get("mcpServers").size());
    }

    @Test
    void aPromptsUuidAndAMessagesNameAreRead() throws Exception {
        AcpJson.Update prompt = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"s1","update":{"sessionUpdate":"user_message_chunk",
                 "content":{"type":"text","text":"also"},
                 "_meta":{"editora":{"messageId":"p-1","duringTurn":true}}}}"""));
        assertEquals(AcpJson.UpdateKind.USER_MESSAGE, prompt.kind());
        assertEquals("p-1", prompt.messageId());
        assertTrue(prompt.duringTurn());
        AcpJson.Update mark = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"s1","update":{"sessionUpdate":"_editora_message","messageId":"m-1"}}"""));
        assertEquals(AcpJson.UpdateKind.MESSAGE_MARK, mark.kind());
        assertEquals("m-1", mark.text());
    }

    /** H9: Editora's compaction mark is read with its trigger and size; one that says neither is still a mark. */
    @Test
    void aCompactionMarkIsRead() throws Exception {
        AcpJson.Update mark = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"s1","update":{"sessionUpdate":"_editora_compacted","trigger":"auto","preTokens":154321}}"""));
        assertEquals(AcpJson.UpdateKind.COMPACTED, mark.kind());
        assertEquals(new AcpJson.Compacted("auto", 154_321), AcpJson.Compacted.of(mark.text()));
        AcpJson.Update bare = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"s1","update":{"sessionUpdate":"_editora_compacted"}}"""));
        assertEquals(AcpJson.UpdateKind.COMPACTED, bare.kind());
        assertEquals(new AcpJson.Compacted("", 0), AcpJson.Compacted.of(bare.text()));
        assertEquals(
                new AcpJson.Compacted("auto", 154_321),
                AcpJson.Compacted.of(new AcpJson.Compacted("auto", 154_321).text()),
                "the text goes there and back");
    }

    /** A {@code usage_update} with Editora's {@code _meta.editora.context}: the context's parts; without it, none. */
    @Test
    void aUsageUpdateReadsTheContextsParts() throws Exception {
        AcpJson.Usage usage = AcpJson.parseUsage(m.readTree("""
                {"sessionUpdate":"usage_update","used":44406,"size":1000000,
                 "_meta":{"editora":{"context":[
                   {"id":"system_prompt","name":"System prompt","tokens":3809,"kind":"used"},
                   {"id":"system_tools_deferred","name":"System tools (deferred)","tokens":22136,"kind":"deferred"},
                   {"id":"empty","tokens":0},
                   {"id":"free_space","name":"Free space","tokens":922594,"kind":"free"}]}}}
                """));
        assertEquals(44_406, usage.used());
        assertEquals(1_000_000, usage.size());
        assertEquals(
                List.of(
                        new AcpJson.ContextPart("system_prompt", "System prompt", 3_809, AcpJson.ContextPart.USED),
                        new AcpJson.ContextPart(
                                "system_tools_deferred",
                                "System tools (deferred)",
                                22_136,
                                AcpJson.ContextPart.DEFERRED),
                        new AcpJson.ContextPart("free_space", "Free space", 922_594, AcpJson.ContextPart.FREE)),
                usage.parts());
        assertTrue(AcpJson.parseUsage(m.readTree("{\"used\":5,\"size\":10}"))
                .parts()
                .isEmpty());
    }
}
