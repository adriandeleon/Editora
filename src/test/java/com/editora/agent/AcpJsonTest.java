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

    @Test
    void anErrorWithNoMessageAndANotificationWithNoParamsStillHaveTheirShape() {
        ObjectNode err = AcpJson.errorResponse(m, m.getNodeFactory().numberNode(4), -1, null);
        assertEquals("", err.path("error").path("message").asText("missing"));
        ObjectNode n = AcpJson.notification(m, "x/y", null);
        assertEquals("x/y", n.path("method").asText());
        assertFalse(n.has("params"));
    }

    @Test
    void editorasMetaIsAddedBesideWhatParamsAlreadyCarry() throws Exception {
        ObjectNode fresh = AcpJson.withEditora(
                m.createObjectNode(), "k", m.getNodeFactory().textNode("v"));
        assertEquals("v", fresh.path("_meta").path("editora").path("k").asText());
        ObjectNode kept = (ObjectNode) m.readTree("{\"_meta\":{\"other\":1,\"editora\":{\"a\":2}}}");
        AcpJson.withEditora(kept, "k", m.getNodeFactory().textNode("v"));
        assertEquals(1, kept.path("_meta").path("other").asInt());
        assertEquals(2, kept.path("_meta").path("editora").path("a").asInt());
        assertEquals("v", kept.path("_meta").path("editora").path("k").asText());
        ObjectNode odd = (ObjectNode) m.readTree("{\"_meta\":\"text\"}");
        AcpJson.withEditora(odd, "k", m.getNodeFactory().textNode("v"));
        assertEquals("v", odd.path("_meta").path("editora").path("k").asText());
        ObjectNode oddEditora = (ObjectNode) m.readTree("{\"_meta\":{\"editora\":7}}");
        AcpJson.withEditora(oddEditora, "k", m.getNodeFactory().textNode("v"));
        assertEquals("v", oddEditora.path("_meta").path("editora").path("k").asText());
    }

    @Test
    void contextPartsWithNoIdOrNoTokensAreLeftOut() throws Exception {
        AcpJson.Usage usage = AcpJson.parseUsage(m.readTree("""
                {"used":5,"size":10,"_meta":{"editora":{"context":[
                  {"id":"","tokens":3},{"id":"tools","tokens":0},{"id":"files","tokens":4}]}}}
                """));
        assertEquals(1, usage.parts().size());
        assertEquals("files", usage.parts().getFirst().id());
        assertEquals("files", usage.parts().getFirst().name(), "no name: the id names it");
    }

    @Test
    void aCompactionOfNoKnownTriggerOrSize() {
        assertEquals(":0", new AcpJson.Compacted(null, -5).text());
        assertEquals(new AcpJson.Compacted("auto", 0), AcpJson.Compacted.of("auto"));
    }

    @Test
    void aSubagentPatchReadsEveryShapeOfItsState() throws Exception {
        assertNull(AcpJson.parseSubagent(null));
        assertNull(AcpJson.parseSubagent(m.readTree("{\"sessionId\":\" \"}")));
        assertNull(AcpJson.parseSubagent(m.readTree("{\"title\":\"x\"}")));
        AcpJson.SubagentPatch failed = AcpJson.parseSubagent(m.readTree("""
                {"sessionId":"c1","state":{"state":"failed","stopReason":"error","error":{"message":"boom"}},
                 "capabilities":{"cancel":true}}
                """));
        assertEquals("failed", failed.state());
        assertEquals("error", failed.stopReason());
        assertEquals("boom", failed.error());
        assertEquals(Boolean.TRUE, failed.cancellable());
        assertNull(failed.title(), "not said: not changed");
        AcpJson.SubagentPatch bare = AcpJson.parseSubagent(m.readTree("""
                {"sessionId":"c1","state":"idle","title":null,"capabilities":{"cancel":false},
                 "description":"d","cwd":"/w"}
                """));
        assertTrue(bare.stateGiven());
        assertEquals("idle", bare.state());
        assertEquals(Boolean.FALSE, bare.cancellable());
        assertEquals("", bare.title(), "said as null: emptied");
        assertEquals("d", bare.description());
        assertEquals("/w", bare.cwd());
        AcpJson.SubagentPatch noError = AcpJson.parseSubagent(m.readTree("""
                {"sessionId":"c1","state":{"state":"failed","error":"text"},"capabilities":{"cancel":{}}}
                """));
        assertNull(noError.error());
        assertEquals(Boolean.TRUE, noError.cancellable());
        AcpJson.SubagentPatch numberState =
                AcpJson.parseSubagent(m.readTree("{\"sessionId\":\"c1\",\"state\":3,\"capabilities\":{}}"));
        assertNull(numberState.state());
        assertEquals(Boolean.FALSE, numberState.cancellable());
    }

    @Test
    void theChildSessionIsTheFirstSessionItemThatNamesOne() throws Exception {
        assertNull(AcpJson.childSessionOf(null));
        assertNull(AcpJson.childSessionOf(m.readTree("{\"content\":{\"type\":\"session\"}}")));
        assertEquals("c2", AcpJson.childSessionOf(m.readTree("""
                {"content":[{"type":"text"},{"type":"session","sessionId":" "},{"type":"session"},
                 {"type":"session","sessionId":"c2"}]}
                """)));
    }

    @Test
    void oddShapesOfAnUpdateAreOtherAndNeverThrow() throws Exception {
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                AcpJson.parseUpdate(m.readTree("{\"update\":{}}")).kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                AcpJson.parseUpdate(m.readTree("{\"update\":{\"sessionUpdate\":\"plan_removed\"}}"))
                        .kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                AcpJson.parseUpdate(m.readTree("{\"update\":{\"sessionUpdate\":\"subagent_update\"}}"))
                        .kind());
        AcpJson.Update noText = AcpJson.parseUpdate(
                m.readTree("{\"update\":{\"sessionUpdate\":\"agent_message_chunk\",\"content\":{}}}"));
        assertEquals("", noText.text());
        AcpJson.Update noContent =
                AcpJson.parseUpdate(m.readTree("{\"update\":{\"sessionUpdate\":\"agent_thought_chunk\"}}"));
        assertEquals(AcpJson.UpdateKind.AGENT_THOUGHT, noContent.kind());
        assertEquals("", noContent.text());
        assertEquals("", AcpJson.contentText(null));
        // A tool call with no title is labelled by its kind.
        AcpJson.Update untitled = AcpJson.parseUpdate(
                m.readTree(
                        "{\"update\":{\"sessionUpdate\":\"tool_call\",\"toolCallId\":\"t\",\"title\":\"\",\"kind\":\"read\"}}"));
        assertEquals("read", untitled.text());
    }

    @Test
    void aToolCallsInputIsAFingerprintOnlyWhenItSaysSomething() throws Exception {
        assertNull(AcpJson.inputOf(m.readTree("{}")));
        assertNull(AcpJson.inputOf(m.readTree("{\"rawInput\":null}")));
        assertNull(AcpJson.inputOf(m.readTree("{\"rawInput\":{}}")));
        assertNull(AcpJson.inputOf(m.readTree("{\"rawInput\":[]}")));
        String a = AcpJson.inputOf(m.readTree("{\"rawInput\":{\"path\":\"/a\"}}"));
        assertEquals(a, AcpJson.inputOf(m.readTree("{\"rawInput\":{\"path\":\"/a\"}}")));
        assertFalse(a.equals(AcpJson.inputOf(m.readTree("{\"rawInput\":{\"path\":\"/b\"}}"))));
        assertNotNull(AcpJson.inputOf(m.readTree("{\"rawInput\":\"ls\"}")), "a scalar input");
    }

    @Test
    void permissionsAndCommandsSkipEntriesWithNoId() throws Exception {
        assertEquals(List.of(), AcpJson.parsePermissionOptions(null));
        assertEquals(List.of(), AcpJson.parsePermissionOptions(m.readTree("{\"options\":{}}")));
        assertEquals(
                List.of(new AcpJson.PermissionOption("ok", "", "")),
                AcpJson.parsePermissionOptions(m.readTree("{\"options\":[{\"name\":\"x\"},{\"optionId\":\"ok\"}]}")));
        assertEquals("", AcpJson.permissionTitle(null));
        assertEquals(List.of(), AcpJson.parseAvailableCommands(null));
        assertEquals(List.of(), AcpJson.parseAvailableCommands(m.readTree("{\"availableCommands\":{}}")));
        assertEquals(
                List.of(new AcpJson.AvailableCommand("review", "", null)),
                AcpJson.parseAvailableCommands(m.readTree(
                        "{\"availableCommands\":[{\"name\":\" \"},{\"description\":\"d\"},{\"name\":\"review\"}]}")));
    }

    @Test
    void catalogsThatAreNotListsAreEmpty() throws Exception {
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(m.readTree("""
                {"sessionId":"s","models":{"currentModelId":"a","availableModels":{}},
                 "modes":{"currentModeId":"b","availableModes":"x"},
                 "configOptions":{}}
                """));
        assertEquals("a", info.currentModelId());
        assertEquals(List.of(), info.models());
        assertEquals("b", info.currentModeId());
        assertEquals(List.of(), info.modes());
    }

    @Test
    void aConfigOptionWithABlankIdIsNotOffered() throws Exception {
        JsonNode result = m.readTree("""
                {"configOptions":[
                  {"id":" ","category":"model","type":"select"},
                  {"id":7,"category":"model","type":"select"},
                  {"id":"m","category":"model","type":"boolean"},
                  {"id":"m2","category":"model","type":"select","currentValue":"x",
                   "options":[{"name":"no value"},{"value":"x","name":"X"},{"group":"g","options":{}}]}]}
                """);
        assertEquals("m2", AcpJson.configOption(result, "model").path("id").asText());
        AcpJson.SessionInfo info = AcpJson.parseSessionInfo(result);
        assertEquals(List.of(new AcpJson.ModelInfo("x", "X", "")), info.models());
    }

    @Test
    void aConfigAnswerReplacesTheOptionsAndKeepsTheRest() throws Exception {
        JsonNode state = m.readTree("{\"models\":{\"currentModelId\":\"a\"},\"configOptions\":[{\"id\":\"old\"}]}");
        ObjectNode after = AcpJson.withConfigAnswer(state, m.readTree("{\"configOptions\":[{\"id\":\"new\"}]}"));
        assertEquals("new", after.path("configOptions").path(0).path("id").asText());
        assertEquals("a", after.path("models").path("currentModelId").asText());
        assertEquals("old", state.path("configOptions").path(0).path("id").asText(), "the state is not changed");
        assertEquals(state, AcpJson.withConfigAnswer(state, m.readTree("{\"configOptions\":{}}")));
        assertEquals(m.createObjectNode(), AcpJson.withConfigAnswer(null, m.readTree("{}")));
    }

    @Test
    void theCurrentModeOrModelMovesInItsCatalogAndItsOption() throws Exception {
        JsonNode state = m.readTree("""
                {"modes":{"currentModeId":"plan"},"models":{"currentModelId":"a"},
                 "configOptions":[
                   {"id":"e","type":"select","category":"thought_level","currentValue":"low"},
                   {"id":"t","type":"boolean","category":"mode","currentValue":"x"},
                   {"id":"pm","type":"select","category":"mode","currentValue":"plan"},
                   {"id":"pm2","type":"select","category":"mode","currentValue":"plan"}]}
                """);
        ObjectNode mode = AcpJson.withCurrent(state, "mode", "build");
        assertEquals("build", mode.path("modes").path("currentModeId").asText());
        assertEquals("a", mode.path("models").path("currentModelId").asText());
        assertEquals(
                "low", mode.path("configOptions").path(0).path("currentValue").asText());
        assertEquals(
                "x", mode.path("configOptions").path(1).path("currentValue").asText());
        assertEquals(
                "build", mode.path("configOptions").path(2).path("currentValue").asText());
        assertEquals(
                "plan", mode.path("configOptions").path(3).path("currentValue").asText(), "the first only");
        ObjectNode model = AcpJson.withCurrent(state, "model", "b");
        assertEquals("b", model.path("models").path("currentModelId").asText());
        ObjectNode none = AcpJson.withCurrent(null, "model", "b");
        assertFalse(none.has("models"), "no catalog to move");
        ObjectNode noOptions = AcpJson.withCurrent(m.readTree("{\"configOptions\":5}"), "mode", "b");
        assertEquals(5, noOptions.path("configOptions").asInt());
    }

    private static final String PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

    @Test
    void aToolCallReadsItsFilesDiffsPicturesAndOutputDefensively() throws Exception {
        StringBuilder content = new StringBuilder("[");
        content.append("{\"type\":\"diff\",\"newText\":\"x\"},"); // no path: skipped
        content.append("{\"type\":\"diff\",\"path\":\"/p/A.java\",\"newText\":\"x\"},"); // known
        content.append("{\"type\":\"diff\",\"path\":\"/p/B.java\"},"); // no new text: no preview
        for (int i = 0; i < AcpJson.MAX_DIFFS + 1; i++) {
            content.append("{\"type\":\"diff\",\"path\":\"/p/D").append(i).append(".java\",\"newText\":\"y\"},");
        }
        content.append("{\"type\":\"content\",\"content\":{\"type\":\"image\",\"mimeType\":\"image/png\",")
                .append("\"data\":\"")
                .append(PNG)
                .append("\",\"uri\":\"file:///p/shot.png\"}},");
        content.append("{\"type\":\"image\",\"mimeType\":\"image/png\",\"data\":\"")
                .append(PNG)
                .append("\",\"uri\":\"bare.png\"},");
        content.append("{\"type\":\"image\",\"mimeType\":\"image/png\",\"data\":\"")
                .append(PNG)
                .append("\"},");
        content.append("{\"type\":\"image\",\"mimeType\":\"image/tiff\",\"data\":\"")
                .append(PNG)
                .append("\"},");
        content.append("{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"\"}},");
        content.append("{\"type\":\"terminal\",\"terminalId\":\"t\"},");
        content.append("{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"one\"}},");
        content.append("{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"two\"}}]");
        AcpJson.ToolCall call = AcpJson.toolCall(m.readTree("{\"toolCallId\":\"t\",\"locations\":["
                + "{\"path\":\"/p/A.java\",\"line\":\"x\"},{\"path\":\"\"},{\"line\":3},{\"path\":\"/p/C.java\",\"line\":9}],"
                + "\"_meta\":{\"editora\":{\"errors\":2}},"
                + "\"rawInput\":{\"command\":[\"git\",\"status\"]},\"content\":" + content + "}"));
        assertNotNull(call);
        assertEquals(new AcpJson.Location("/p/A.java", null), call.locations().get(0), "a line that is no number");
        assertEquals(new AcpJson.Location("/p/C.java", 9), call.locations().get(1));
        assertEquals(new AcpJson.Location("/p/B.java", null), call.locations().get(2), "a diff's file is a location");
        assertEquals(3 + AcpJson.MAX_DIFFS + 1, call.locations().size(), "each file once");
        assertEquals(AcpJson.MAX_DIFFS, call.diffs().size());
        assertEquals("/p/A.java", call.diffs().getFirst().path());
        assertEquals(
                List.of("shot.png", "bare.png", ""),
                call.images().stream().map(TranscriptImage::name).toList());
        assertEquals("one\ntwo", call.output());
        assertNull(call.problems(), "errors without warnings is no count");
        assertEquals("git status", call.command());
    }

    @Test
    void aToolCallsOutputStopsAtItsCapAcrossBlocks() throws Exception {
        String big = "x".repeat(AcpJson.MAX_TOOL_OUTPUT_CHARS - 2);
        AcpJson.ToolCall call = AcpJson.toolCall(m.readTree("{\"toolCallId\":\"t\",\"locations\":{},\"content\":["
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"" + big + "\"}},"
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"abcdef\"}},"
                + "{\"type\":\"content\",\"content\":{\"type\":\"text\",\"text\":\"more\"}}]}"));
        assertEquals(AcpJson.MAX_TOOL_OUTPUT_CHARS + 1, call.output().length());
        assertTrue(call.output().endsWith("\na…"), "cut at the cap");
        // A switch_mode call's plan input shows only when it has no output of its own.
        AcpJson.ToolCall withOutput = AcpJson.toolCall(m.readTree("""
                {"toolCallId":"t","kind":"switch_mode","rawInput":{"plan":"the plan"},
                 "content":[{"type":"content","content":{"type":"text","text":"own"}}]}
                """));
        assertEquals("own", withOutput.output());
        AcpJson.ToolCall notText = AcpJson.toolCall(
                m.readTree("{\"toolCallId\":\"t\",\"kind\":\"switch_mode\",\"rawInput\":{\"plan\":{}}}"));
        assertEquals("", notText.output());
        AcpJson.ToolCall otherKind = AcpJson.toolCall(
                m.readTree("{\"toolCallId\":\"t\",\"kind\":\"edit\",\"rawInput\":{\"plan\":\"p\",\"command\":5}}"));
        assertEquals("", otherKind.output());
        assertNull(otherKind.command(), "a command that is no text or list");
    }

    @Test
    void aFilePlanIsNamedByTheLastPartOfItsPath() throws Exception {
        assertEquals("[plan.md](file:///p/plan.md)", planText("file:///p/plan.md"));
        assertEquals("[docs](file:///p/docs/)", planText("file:///p/docs/"));
        assertEquals("[plan](plan)", planText("plan"));
        assertEquals("[/](/)", planText("/"));
        assertEquals("[a\\]b.md](a]b.md)", planText("a]b.md"));
        AcpJson.Update blank = AcpJson.parseUpdate(
                m.readTree(
                        "{\"update\":{\"sessionUpdate\":\"plan_update\",\"plan\":{\"planId\":\"p\",\"type\":\"file\",\"uri\":\" \"}}}"));
        assertEquals(AcpJson.UpdateKind.OTHER, blank.kind());
    }

    private String planText(String uri) throws Exception {
        ObjectNode params = m.createObjectNode();
        ObjectNode update = params.putObject("update");
        update.put("sessionUpdate", "plan_update");
        update.putObject("plan").put("planId", "p").put("type", "file").put("uri", uri);
        AcpJson.Update u = AcpJson.parseUpdate(params);
        assertEquals(AcpJson.UpdateKind.PLAN_TEXT, u.kind());
        return u.text();
    }

    @Test
    void aTaskListKeepsOnlyEntriesWithText() throws Exception {
        AcpJson.Update items = AcpJson.parseUpdate(m.readTree("""
                {"update":{"sessionUpdate":"plan_update","plan":{"planId":"p","type":"items","entries":[
                  {"content":"","status":"pending"},{"status":"pending"},{"content":"one","status":"pending"},
                  {"content":"two","status":"completed"}]}}}
                """));
        assertEquals("one\ntwo", items.text());
        assertEquals(4, items.planEntries().size(), "the task list keeps every entry");
        AcpJson.Update none =
                AcpJson.parseUpdate(m.readTree("{\"update\":{\"sessionUpdate\":\"plan\",\"entries\":{}}}"));
        assertEquals("", none.text());
        assertEquals(List.of(), none.planEntries());
    }

    /** Editora's background mark: what an agent runs with no prompt's turn, read from its update and back. */
    @Test
    void aBackgroundUpdateSaysTheCommandsRunningAndAnOwnTurn() throws Exception {
        ObjectMapper m = new ObjectMapper();
        AcpJson.Background sent = new AcpJson.Background(2, true);
        ObjectNode params = m.createObjectNode().put("sessionId", "s1");
        params.set("update", sent.toUpdate(m));

        AcpJson.Update u = AcpJson.parseUpdate(params);

        assertEquals(AcpJson.UpdateKind.BACKGROUND, u.kind());
        assertEquals(sent, AcpJson.Background.of(u.text()));
        assertTrue(sent.active());
        assertFalse(AcpJson.Background.NONE.active());
        assertTrue(new AcpJson.Background(1, false).active(), "a command alone");
        assertEquals(AcpJson.Background.NONE, AcpJson.Background.of("garbled"));
        assertEquals(0, new AcpJson.Background(-3, false).shells(), "never below none");
    }
}
