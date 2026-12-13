package com.editora.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ACP's subagent sessions as {@link AcpJson} writes and reads them (docs/ade-side-sessions.md, part A). */
class AcpJsonSubagentTest {

    private final ObjectMapper m = new ObjectMapper();

    @Test
    void theClientOptsInToSubagentsOnlyWhenAsked() {
        assertFalse(AcpJson.initializeParams(m).path("clientCapabilities").has("subagents"));
        ObjectNode p = AcpJson.initializeParams(m, true);
        assertTrue(p.path("clientCapabilities").path("subagents").isObject());
        assertEquals(0, p.path("clientCapabilities").path("subagents").size(), "{}: v1's opt-in");
        assertTrue(p.path("clientCapabilities").path("fs").path("readTextFile").asBoolean());
    }

    @Test
    void aSubagentUpdateNamesTheChildAndPatchesWhatItGives() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"parent","update":{"sessionUpdate":"subagent_update","sessionId":"child-1",
                 "title":"Explore","description":"Explore agent","cwd":"/w",
                 "state":{"state":"running"},"capabilities":{"cancel":{}}}}"""));
        assertEquals(AcpJson.UpdateKind.SUBAGENT, u.kind());
        assertEquals("parent", u.sessionId(), "announced on the parent");
        assertEquals("child-1", u.text());
        AcpJson.SubagentPatch p = u.subagent();
        assertNotNull(p);
        assertEquals("child-1", p.sessionId());
        assertEquals("Explore", p.title());
        assertEquals("Explore agent", p.description());
        assertTrue(p.stateGiven());
        assertEquals("running", p.state());
        assertEquals(Boolean.TRUE, p.cancellable());
        assertEquals("/w", p.cwd());

        AcpJson.SubagentPatch ended = AcpJson.parseSubagent(m.readTree("""
                {"sessionUpdate":"subagent_update","sessionId":"child-1",
                 "state":{"state":"idle","stopReason":"error","error":{"code":-32000,"message":"Auth"}},
                 "capabilities":null}"""));
        assertNotNull(ended);
        assertNull(ended.title(), "left out: unchanged");
        assertEquals("idle", ended.state());
        assertEquals("error", ended.stopReason());
        assertEquals("Auth", ended.error());
        assertEquals(Boolean.FALSE, ended.cancellable(), "null capabilities permit nothing");

        AcpJson.SubagentPatch cleared = AcpJson.parseSubagent(m.readTree("{\"sessionId\":\"c\",\"state\":null}"));
        assertTrue(cleared.stateGiven());
        assertNull(cleared.state());
        AcpJson.SubagentPatch untouched = AcpJson.parseSubagent(m.readTree("{\"sessionId\":\"c\"}"));
        assertFalse(untouched.stateGiven());
        assertNull(untouched.cancellable());
        assertEquals(
                "idle",
                AcpJson.parseSubagent(m.readTree("{\"sessionId\":\"c\",\"state\":\"idle\"}"))
                        .state());
    }

    @Test
    void aSubagentUpdateWithoutAChildIsIgnored() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(
                m.readTree("{\"sessionId\":\"p\",\"update\":{\"sessionUpdate\":\"subagent_update\"}}"));
        assertEquals(AcpJson.UpdateKind.OTHER, u.kind());
        assertNull(AcpJson.parseSubagent(null));
    }

    @Test
    void aToolCallsSessionItemNamesTheChildItStartedAndIsNotItsOutput() throws Exception {
        AcpJson.Update u = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"p","update":{"sessionUpdate":"tool_call_update","toolCallId":"task-1",
                 "content":[{"type":"content","content":{"type":"text","text":"report"}},
                            {"type":"session","sessionId":"p/a"}]}}"""));
        assertEquals("p/a", u.childSession());
        assertEquals("report", u.toolCall().output());
        AcpJson.Update plain = AcpJson.parseUpdate(m.readTree("""
                {"sessionId":"p","update":{"sessionUpdate":"tool_call","toolCallId":"t","title":"Read"}}"""));
        assertNull(plain.childSession());
    }

    @Test
    void aPermissionRequestCarriesTheSessionThatAsks() throws Exception {
        AcpJson.PermissionRequest r = AcpJson.parsePermissionRequest(m.readTree("""
                {"sessionId":"p/b","toolCall":{"toolCallId":"run-1","title":"Run mvn test"},
                 "options":[{"optionId":"once","name":"Allow","kind":"allow_once"}]}"""));
        assertEquals("p/b", r.sessionId());
        AcpJson.PermissionRequest shown = r.titled("Check the tests: Run mvn test");
        assertEquals("Check the tests: Run mvn test", shown.title());
        assertEquals("p/b", shown.sessionId());
        assertEquals(r.options(), shown.options());
        assertNull(new AcpJson.PermissionRequest("t", java.util.List.of(), null).sessionId());
    }

    @Test
    void scopesKeepTheSessionThatAsks() throws Exception {
        AcpJson.PermissionRequest r = AcpJson.parsePermissionRequest(m.readTree("""
                {"sessionId":"p/b","toolCall":{"toolCallId":"run-1","title":"git status","kind":"execute",
                 "rawInput":{"command":"git status"}},
                 "options":[{"optionId":"once","name":"Allow","kind":"allow_once"},
                            {"optionId":"no","name":"Reject","kind":"reject_once"}]}"""));
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(r, null, null);
        AcpJson.PermissionRequest scoped = PermissionScopes.withScopes(r, rule, false);
        assertEquals("p/b", scoped.sessionId());
    }
}
