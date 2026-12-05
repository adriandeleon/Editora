package com.editora.collab;

import java.util.List;

import com.editora.collab.EndpointsTest.Session;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI agents as participants (adl's decision 6): an edit an agent makes through someone's Editora reaches everyone as
 * the agent's, named by the host from its owner's name — never as the agent says — with the agent's caret; a guest's
 * agents leave with it; and the participant list says whose agent each is.
 */
class AgentsTest {

    private static TextOp insert(String doc, int at, String text) {
        return TextOp.builder()
                .retain(at)
                .insert(text)
                .retain(doc.length() - at)
                .build();
    }

    @Test
    void theHostsAgentEditsAsAParticipantOfItsOwn() {
        Session s = new Session("hello", 100);
        s.join("ana");
        s.drain();
        TextOp op = insert(s.hostPort.text, 5, " world");
        s.hostPort.text = op.apply(s.hostPort.text);
        s.host.localEdit(op, Selection.caret(11), "Claude Code");
        s.drain();
        EndpointsTest.StringPort ana = s.ports.get("ana");
        assertEquals("hello world", ana.text);
        assertTrue(ana.events.getLast().startsWith("remote Claude Code · host "), ana.events.getLast());
        assertEquals(Selection.caret(11), ana.peers.get("Claude Code · host"), "the agent's caret, where it typed");
        assertEquals(Selection.caret(11), s.hostPort.peers.get("Claude Code · host"), "the host sees it too");
    }

    @Test
    void aGuestsAgentIsNamedByTheHostFromTheGuestsNameNeverAsItSays() {
        Session s = new Session("abc", 100);
        GuestEndpoint ana = s.join("ana");
        s.join("ben");
        s.drain();
        EndpointsTest.StringPort anaPort = s.ports.get("ana");
        TextOp op = insert(anaPort.text, 3, "!");
        anaPort.text = op.apply(anaPort.text);
        // An agent calling itself the host, with a separator and a control character in its name.
        ana.localEdit(op, Selection.caret(4), "host · \u0007");
        assertEquals(Selection.caret(4), anaPort.peers.get("host · ana"), "ana sees its agent's caret at once");
        s.drain();
        String hostEvent = s.hostPort.events.getLast();
        assertTrue(hostEvent.startsWith("remote host · ana "), hostEvent);
        EndpointsTest.StringPort ben = s.ports.get("ben");
        assertTrue(ben.events.getLast().startsWith("remote host · ana "), ben.events.getLast());
        assertEquals("abc!", ben.text);
        s.assertInStep();
    }

    @Test
    void editsBufferedTogetherAreTheAgentsOnlyWhenTheAgentMadeEachOfThem() {
        CollabClient c = new CollabClient(0);
        String doc = "";
        TextOp a1 = insert(doc, 0, "a");
        CollabClient.Submit first = c.applyLocal(a1, null, "Agent");
        assertEquals("Agent", first.as());
        doc = a1.apply(doc);
        TextOp p = insert(doc, 1, "p");
        assertNull(c.applyLocal(p, null, null), "buffered behind the edit in flight");
        doc = p.apply(doc);
        assertNull(c.applyLocal(insert(doc, 2, "a"), null, "Agent"));
        assertNull(c.ack().as(), "the person typed in between: the person's");

        CollabClient d = new CollabClient(0);
        d.applyLocal(insert("", 0, "x"), null, null);
        d.applyLocal(insert("x", 1, "y"), null, "Agent");
        d.applyLocal(insert("xy", 2, "z"), null, "Agent");
        assertEquals("Agent", d.ack().as(), "all the agent's: the agent's");
        CollabClient.Submit again = d.unacknowledged();
        assertEquals("Agent", again.as(), "sent again after a reconnect, still the agent's");
    }

    @Test
    void aGuestsAgentsLeaveWithIt() {
        Session s = new Session("abc", 100);
        GuestEndpoint ana = s.join("ana");
        s.join("ben");
        s.drain();
        EndpointsTest.StringPort anaPort = s.ports.get("ana");
        TextOp op = insert(anaPort.text, 0, "#");
        anaPort.text = op.apply(anaPort.text);
        ana.localEdit(op, Selection.caret(1), "Codex");
        s.drain();
        EndpointsTest.StringPort ben = s.ports.get("ben");
        assertTrue(ben.peers.containsKey("Codex · ana"));
        s.links.get("ana").a().close();
        s.drain();
        assertFalse(ben.peers.containsKey("Codex · ana"), "gone with ana");
        assertFalse(s.hostPort.peers.containsKey("Codex · ana"));
    }

    @Test
    void namesAreCleanedAndTheMessagesCarryThem() throws Exception {
        assertNull(AgentNames.clean("  \u0000 "));
        assertEquals("ClaudeCode", AgentNames.clean(" Claude·Code "), "no separator inside a name");
        assertEquals(AgentNames.MAX, AgentNames.clean("x".repeat(200)).length());
        assertTrue(AgentNames.isAgentOf("Codex · ana", "ana"));
        assertFalse(AgentNames.isAgentOf("ana", "ana"));
        assertFalse(AgentNames.isAgentOf("Codex · banana", "ana"), "another owner whose name ends the same");

        var submit =
                new CollabMessage.Submit("d", 3, 2, TextOp.builder().insert("x").build(), null, "Claude");
        assertEquals("Claude", ((CollabMessage.Submit) CollabCodec.decode(CollabCodec.encode(submit))).as());
        var people = new SessionMessage.Participants(List.of(
                new SessionMessage.Who("Hana", true, false, null),
                new SessionMessage.Who("Claude · Hana", false, false, "a.txt", "Hana")));
        assertEquals(people, CollabCodec.decodeSession(CollabCodec.encode(people)));
    }
}
