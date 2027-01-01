package com.editora.collab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The host and guest endpoints over {@link InMemoryLink}s, each editor a plain string: joining, editing both ways,
 * carets, leaving, ending, a guest that breaks the protocol, and a guest too far behind. Each link delivers through
 * a queue the test drains, in a seeded random order across links.
 */
class EndpointsTest {

    /** An editor that is a string. */
    static class StringPort implements DocumentPort {
        String text;
        Map<String, Selection> peers = Map.of();
        boolean ended;
        boolean outOfStep;
        int remoteEdits;
        String lost;

        StringPort(String text) {
            this.text = text;
        }

        /** A local edit: applies it here and reports it. */
        TextOp edit(Random r) {
            TextOp op = OpFuzz.randomOp(r, text);
            text = op.apply(text);
            return op;
        }

        @Override
        public String text() {
            return text;
        }

        final List<String> events = new ArrayList<>();

        @Override
        public void applyRemote(TextOp op, String peer) {
            text = op.apply(text);
            remoteEdits++;
            events.add("remote " + peer + " " + op);
        }

        @Override
        public void reset(String text) {
            events.add("RESET to " + text.length() + " chars");
            this.text = text;
            outOfStep = false;
        }

        @Override
        public void peers(Map<String, Selection> selections) {
            peers = selections;
            for (Selection s : selections.values()) {
                assertTrue(s.fits(text.length()), "a peer's caret fits the document");
            }
        }

        @Override
        public void ended() {
            ended = true;
        }

        @Override
        public void outOfStep() {
            outOfStep = true;
            events.add("OUT OF STEP");
        }

        @Override
        public void disconnected() {
            events.add("disconnected");
        }

        @Override
        public void reconnected() {
            events.add("reconnected");
        }

        @Override
        public void unsentEditsLost(String yours) {
            lost = yours;
        }

        /** What the host's language server said about the document, in order. */
        final List<String> language = new ArrayList<>();

        @Override
        public void language(String state, GuestEndpoint.Positions positions) {
            language.add(state);
        }
    }

    /** A delivery queue for one link: the test decides when each frame arrives. */
    static final class Queue implements Executor {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(Runnable task) {
            tasks.addLast(task);
        }

        boolean step() {
            Runnable t = tasks.pollFirst();
            if (t != null) {
                t.run();
            }
            return t != null;
        }
    }

    static final class Session {
        final StringPort hostPort;
        final HostEndpoint host;
        final Map<String, StringPort> ports = new LinkedHashMap<>();
        final Map<String, GuestEndpoint> guests = new LinkedHashMap<>();
        final Map<String, Queue> queues = new LinkedHashMap<>();

        Session(String text, int logLimit) {
            hostPort = new StringPort(text);
            host = new HostEndpoint("doc", "host", hostPort, logLimit);
        }

        final Map<String, InMemoryLink.Pair> links = new LinkedHashMap<>();
        boolean resumable;

        GuestEndpoint join(String name) {
            Queue q = new Queue();
            InMemoryLink.Pair link = InMemoryLink.pair(q);
            StringPort port = new StringPort("");
            GuestEndpoint g = new GuestEndpoint("doc", name, port, link.b(), resumable);
            host.join(name, link.a());
            ports.put(name, port);
            guests.put(name, g);
            queues.put(name, q);
            links.put(name, link);
            return g;
        }

        /** The connection drops: whatever was on its way is lost, and both ends see it close. */
        void drop(String name) {
            Queue q = queues.get(name);
            q.tasks.clear();
            InMemoryLink.Pair link = links.get(name);
            link.a().close();
            link.b().close();
            while (q.step()) {
                // the closes
            }
        }

        /** The guest is let back in over a new connection. */
        void resume(String name) {
            Queue q = queues.get(name);
            InMemoryLink.Pair link = InMemoryLink.pair(q);
            links.put(name, link);
            host.rejoin(name, link.a(), false);
            guests.get(name).resume(link.b());
        }

        void drain() {
            boolean moved = true;
            while (moved) {
                moved = false;
                for (Queue q : queues.values()) {
                    while (q.step()) {
                        moved = true;
                    }
                }
            }
        }

        void assertInStep() {
            for (var e : ports.entrySet()) {
                assertEquals(hostPort.text, e.getValue().text, e.getKey());
            }
        }
    }

    @Test
    void aDocumentTooLargeForAFrameEndsTheGuestsCopyRatherThanItsConnection() {
        // COLLAB-10: a snapshot over the frame limit closed the connection, and the guest, reconnecting, was sent it
        // again, for two minutes. 11 million CJK characters are 33 MB of UTF-8, past the 32 MiB frame.
        Session s = new Session("\u4e2d".repeat(Frames.MAX_FRAME / 3 + 1), 100);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        assertTrue(ana.isEnded(), "her copy ends: the host sends no frame it cannot send");
        assertEquals("", s.ports.get("ana").text);
        assertEquals(List.of(), s.host.guests());
    }

    @Test
    void aPasteTooLargeForAFrameEndsTheGuestsCopyRatherThanItsConnection() {
        // COLLAB-10: the same for one huge paste on the host.
        Session s = new Session("small", 100);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        assertEquals("small", s.ports.get("ana").text);
        TextOp paste = TextOp.builder()
                .retain(5)
                .insert("\u4e2d".repeat(Frames.MAX_FRAME / 3 + 1))
                .build();
        s.hostPort.text = paste.apply(s.hostPort.text);
        s.host.localEdit(paste, null);
        s.drain();
        assertTrue(ana.isEnded());
        assertEquals("small", s.ports.get("ana").text, "nothing half-applied");
    }

    private static TextOp hugePasteAfter(String text) {
        return TextOp.builder()
                .retain(text.length())
                .insert("\u4e2d".repeat(Frames.MAX_FRAME / 3 + 1))
                .build();
    }

    @Test
    void aGuestsPasteTooLargeForAFrameIsHandedBackRatherThanSentForEver() {
        // COLLAB-10, the guest's side: the frame closed the connection, and each reconnect sent it again.
        Session s = new Session("small", 100);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        StringPort port = s.ports.get("ana");
        TextOp paste = hugePasteAfter("small");
        String pasted = paste.apply("small");
        port.text = pasted;
        ana.localEdit(paste, null);
        assertTrue(port.outOfStep, "no more edits until the host's document is back");
        s.drain();

        assertTrue(ana.started(), "still in the session");
        assertEquals("small", port.text);
        assertEquals("small", s.hostPort.text);
        assertEquals(pasted, port.lost, "the paste is handed back");
        TextOp more = TextOp.builder().retain(5).insert("!").build();
        port.text = more.apply(port.text);
        ana.localEdit(more, null);
        s.drain();
        assertEquals("small!", s.hostPort.text, "and later edits go through");
    }

    @Test
    void aHugePasteMadeWhileAnotherEditIsOnItsWayOrTheConnectionIsDownIsHandedBackToo() {
        for (boolean down : List.of(false, true)) {
            Session s = new Session("small", 100);
            s.resumable = true;
            GuestEndpoint ana = s.join("ana");
            s.drain();
            StringPort port = s.ports.get("ana");
            if (down) {
                s.drop("ana");
            } else {
                TextOp first = TextOp.builder().retain(5).insert("!").build();
                port.text = first.apply(port.text);
                ana.localEdit(first, null); // on its way: the paste waits for its answer
            }
            TextOp paste = hugePasteAfter(port.text);
            String pasted = paste.apply(port.text);
            port.text = pasted;
            ana.localEdit(paste, null);
            if (down) {
                s.resume("ana");
            }
            s.drain();

            assertTrue(ana.started(), "down: " + down);
            assertEquals(down ? "small" : "small!", s.hostPort.text, "down: " + down);
            s.assertInStep();
            assertEquals(pasted, port.lost, "down: " + down);
        }
    }

    @Test
    void aGuestStartsFromTheHostsTextAndEditsGoBothWays() {
        Session s = new Session("hello world", 100);
        GuestEndpoint ana = s.join("ana");
        assertFalse(ana.started(), "nothing to edit before the snapshot arrives");
        s.drain();
        assertTrue(ana.started());
        assertEquals("hello world", s.ports.get("ana").text);

        // The host types, the guest types, at the same time.
        TextOp hostOp = TextOp.builder().retain(5).insert(",").retain(6).build();
        s.hostPort.text = hostOp.apply(s.hostPort.text);
        s.host.localEdit(hostOp, Selection.caret(6));
        StringPort anaPort = s.ports.get("ana");
        TextOp anaOp = TextOp.builder().retain(11).insert("!").build();
        anaPort.text = anaOp.apply(anaPort.text);
        ana.localEdit(anaOp, Selection.caret(12));
        s.drain();
        s.assertInStep();
        assertEquals("hello, world!", s.hostPort.text);
        assertEquals(Selection.caret(13), s.hostPort.peers.get("ana"), "ana's caret, after the host's comma");
        assertEquals(Selection.caret(6), anaPort.peers.get("host"));
    }

    @Test
    void caretsReachEveryoneAndALeaverIsTakenAway() {
        Session s = new Session("abcdef", 100);
        GuestEndpoint ana = s.join("ana");
        GuestEndpoint ben = s.join("ben");
        s.drain();
        ana.localPresence(Selection.of(1, 3));
        s.host.localPresence(Selection.caret(5));
        s.drain();
        assertEquals(Selection.of(1, 3), s.ports.get("ben").peers.get("ana"));
        assertEquals(Selection.caret(5), s.ports.get("ben").peers.get("host"));
        assertEquals(Selection.of(1, 3), s.hostPort.peers.get("ana"));

        ana.close();
        s.drain();
        assertFalse(s.hostPort.peers.containsKey("ana"));
        assertFalse(s.ports.get("ben").peers.containsKey("ana"), "ben was told ana left");
        assertEquals(List.of("ben"), s.host.guests());
        assertTrue(s.ports.get("ana").ended);
        assertFalse(s.ports.get("ben").ended);
        assertTrue(ben.started());
    }

    @Test
    void aLateJoinerSeesWhereEveryoneIs() {
        Session s = new Session("abcdef", 100);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        ana.localPresence(Selection.caret(2));
        s.host.localPresence(Selection.caret(4));
        s.drain();
        s.join("ben");
        s.drain();
        assertEquals(Selection.caret(2), s.ports.get("ben").peers.get("ana"));
        assertEquals(Selection.caret(4), s.ports.get("ben").peers.get("host"));
    }

    @Test
    void whenTheHostStopsEveryGuestIsEnded() {
        Session s = new Session("x", 100);
        s.join("ana");
        s.join("ben");
        s.drain();
        s.host.close();
        s.drain();
        assertTrue(s.ports.get("ana").ended);
        assertTrue(s.ports.get("ben").ended);
        assertFalse(s.guests.get("ana").started());
    }

    @Test
    void aGuestThatSendsGarbageIsDisconnectedAndTheRestCarryOn() {
        Session s = new Session("abc", 100);
        s.join("ana");
        s.join("ben");
        s.drain();
        // ana's end of the link, as the host sees it: send garbage straight at the host.
        Queue q = new Queue();
        InMemoryLink.Pair rogue = InMemoryLink.pair(q);
        s.host.join("eve", rogue.a());
        rogue.b().onReceive(frame -> {});
        q.step();
        rogue.b().send("{\"t\":\"submit\",\"d\":\"doc\",\"r\":0,\"op\":[99]}"); // does not fit the document
        while (q.step()) {
            // deliver
        }
        assertFalse(rogue.b().isOpen(), "eve is disconnected");
        assertFalse(s.host.guests().contains("eve"));
        TextOp op = TextOp.builder().retain(3).insert("d").build();
        s.hostPort.text = op.apply(s.hostPort.text);
        s.host.localEdit(op, null);
        s.drain();
        s.assertInStep();
    }

    @Test
    void aGuestBehindTheLogIsSentTheDocumentAgain() {
        Session s = new Session("", 2);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        StringPort anaPort = s.ports.get("ana");
        TextOp mine = TextOp.builder().insert("A").build();
        anaPort.text = mine.apply(anaPort.text);
        ana.localEdit(mine, null); // on its way, based on revision 0
        for (int i = 0; i < 5; i++) {
            TextOp op = TextOp.builder()
                    .retain(s.hostPort.text.length())
                    .insert("h")
                    .build();
            s.hostPort.text = op.apply(s.hostPort.text);
            s.host.localEdit(op, null);
        }
        s.drain();
        s.assertInStep();
        assertEquals("hhhhh", s.hostPort.text, "ana's edit, too old for the log, was refused; she starts again");
        assertTrue(ana.started());
        assertTrue(anaPort.lost != null && anaPort.lost.contains("A"), "her edit is offered back: " + anaPort.lost);
    }

    /** The spike-era worry: an edit whose ack is lost with the connection must not be applied twice. */
    @Test
    void anEditWhoseAckWasLostIsAppliedOnceAfterTheReconnect() {
        Session s = new Session("abc", 100);
        s.resumable = true;
        GuestEndpoint ana = s.join("ana");
        s.drain();
        StringPort anaPort = s.ports.get("ana");
        TextOp mine = TextOp.builder().retain(3).insert("X").build();
        anaPort.text = mine.apply(anaPort.text);
        ana.localEdit(mine, null);
        s.queues.get("ana").step(); // the host gets it and applies it ...
        assertEquals("abcX", s.hostPort.text);
        s.drop("ana"); // ... and the ack is lost with the connection
        assertTrue(ana.isDisconnected());
        assertFalse(ana.isEnded(), "a dropped connection is not the end");
        assertTrue(anaPort.outOfStep == false && !anaPort.ended);

        TextOp hostOp = TextOp.builder().insert(">").retain(4).build();
        s.hostPort.text = hostOp.apply(s.hostPort.text);
        s.host.localEdit(hostOp, null); // the host goes on meanwhile
        s.resume("ana");
        s.drain();
        assertEquals(">abcX", s.hostPort.text, "X once, not twice");
        s.assertInStep();
        assertTrue(ana.started() && ana.isSynchronized());
    }

    @Test
    void anEditThatNeverArrivedIsSentAgainAfterTheReconnect() {
        Session s = new Session("abc", 100);
        s.resumable = true;
        GuestEndpoint ana = s.join("ana");
        s.drain();
        StringPort anaPort = s.ports.get("ana");
        TextOp mine = TextOp.builder().insert("Y").retain(3).build();
        anaPort.text = mine.apply(anaPort.text);
        ana.localEdit(mine, null);
        s.drop("ana"); // lost before the host saw it
        assertEquals("abc", s.hostPort.text);
        s.resume("ana");
        s.drain();
        assertEquals("Yabc", s.hostPort.text);
        s.assertInStep();
    }

    @Test
    void theHostEndingTheSessionEndsAResumableGuest() {
        Session s = new Session("abc", 100);
        s.resumable = true;
        GuestEndpoint ana = s.join("ana");
        s.drain();
        s.host.close();
        s.drain();
        assertTrue(ana.isEnded(), "Ended is the end, not a dropped connection");
        assertTrue(s.ports.get("ana").ended);
    }

    /** Random edits with connections dropping at random, and coming back: every document ends the same. */
    @Test
    void randomSessionsWithDroppedConnectionsEndInStep() {
        for (long seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            Session s = new Session(OpFuzz.randomDoc(r), 10_000);
            s.resumable = true;
            List<String> names = List.of("ana", "ben", "cy");
            List<String> trace = new ArrayList<>();
            for (String n : names) {
                s.join(n);
            }
            for (int step = 0; step < 300; step++) {
                String n = names.get(r.nextInt(names.size()));
                GuestEndpoint g = s.guests.get(n);
                int pick = r.nextInt(12);
                if (pick == 0) {
                    TextOp op = s.hostPort.edit(r);
                    s.host.localEdit(op, null);
                    trace.add("host edits " + op);
                } else if (pick <= 3) {
                    if (g.started()) {
                        StringPort p = s.ports.get(n);
                        TextOp op = p.edit(r);
                        g.localEdit(op, null);
                        trace.add(n + " edits " + op);
                    }
                } else if (pick == 4) {
                    if (!g.isDisconnected()) {
                        trace.add(n + " DROPS (" + s.queues.get(n).tasks.size() + " frames lost)");
                        s.drop(n);
                    }
                } else if (pick == 5) {
                    if (g.isDisconnected()) {
                        trace.add(n + " RESUMES");
                        s.resume(n);
                    }
                } else if (!s.queues.get(n).tasks.isEmpty()) {
                    s.queues.get(n).step();
                    trace.add(n + " link delivers one");
                }
            }
            for (String n : names) {
                if (s.guests.get(n).isDisconnected()) {
                    trace.add(n + " RESUMES (end)");
                    s.resume(n);
                }
            }
            s.drain();
            long sd = seed;
            try {
                s.assertInStep();
                for (String n : names) {
                    assertTrue(s.guests.get(n).isSynchronized(), n + " synchronized");
                    assertFalse(s.guests.get(n).isEnded(), n + " not ended");
                    // A reconnect replays: it never needs the fallback of reloading the document, nor loses edits.
                    assertFalse(s.ports.get(n).outOfStep, n + " never out of step");
                    assertEquals(null, s.ports.get(n).lost, n + " lost nothing");
                }
            } catch (AssertionError e) {
                StringBuilder ports = new StringBuilder();
                s.ports.forEach(
                        (n, p) -> ports.append("\n== ").append(n).append(": ").append(String.join(" | ", p.events)));
                throw new AssertionError(
                        "seed " + sd + ": " + e.getMessage() + "\n" + String.join("\n", trace) + ports, e);
            }
        }
    }

    /** Random edits and carets from the host and three guests, delivered in a random order across links. */
    @Test
    void randomSessionsEndInStep() {
        for (long seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            Session s = new Session(OpFuzz.randomDoc(r), 10_000);
            List<String> names = List.of("ana", "ben", "cy");
            for (String n : names) {
                s.join(n);
            }
            List<Queue> queues = new ArrayList<>(s.queues.values());
            for (int step = 0; step < 300; step++) {
                int pick = r.nextInt(8);
                if (pick == 0) {
                    TextOp op = s.hostPort.edit(r);
                    s.host.localEdit(op, Selection.caret(r.nextInt(s.hostPort.text.length() + 1)));
                } else if (pick <= 2) {
                    String n = names.get(r.nextInt(names.size()));
                    GuestEndpoint g = s.guests.get(n);
                    if (g.started()) {
                        StringPort p = s.ports.get(n);
                        TextOp op = p.edit(r);
                        g.localEdit(op, Selection.caret(r.nextInt(p.text.length() + 1)));
                    }
                } else if (pick == 3) {
                    String n = names.get(r.nextInt(names.size()));
                    StringPort p = s.ports.get(n);
                    if (s.guests.get(n).started()) {
                        s.guests.get(n).localPresence(Selection.of(r.nextInt(p.text.length() + 1), 0));
                    }
                } else {
                    queues.get(r.nextInt(queues.size())).step();
                }
            }
            s.drain();
            s.assertInStep();
            for (String n : names) {
                assertTrue(s.guests.get(n).isSynchronized(), "seed " + seed + " " + n);
            }
        }
    }

    /** An editor that, like the text area, does not keep everything an edit puts in: it drops every {@code '~'}. */
    static final class LossyPort extends StringPort {
        LossyPort(String text) {
            super(text);
        }

        @Override
        public void applyRemote(TextOp op, String peer) {
            super.applyRemote(op, peer);
            text = text.replace("~", "");
        }
    }

    /** COLLAB-1: a guest's edit with a carriage return is refused; the guest is dropped and the host carries on. */
    @Test
    void aGuestEditWithACarriageReturnIsRefusedAndTheHostCarriesOn() {
        Session s = new Session("hello\n", 100);
        s.join("ana");
        s.drain();
        Queue q = new Queue();
        InMemoryLink.Pair rogue = InMemoryLink.pair(q);
        s.host.join("eve", rogue.a());
        rogue.b().onReceive(frame -> {});
        q.step();
        TextOp crlf = TextOp.builder().insert("x\r\ny").retain(6).build();
        rogue.b().send(CollabCodec.encode(new CollabMessage.Submit("doc", 0, 1, crlf, null, null)));
        while (q.step()) {
            // deliver
        }
        assertFalse(rogue.b().isOpen(), "eve is disconnected");
        assertEquals("hello\n", s.hostPort.text, "nothing of the edit reached the host's document");
        TextOp op = TextOp.builder().retain(6).insert("!").build();
        s.hostPort.text = op.apply(s.hostPort.text);
        s.host.localEdit(op, null);
        s.drain();
        s.assertInStep();
    }

    /**
     * COLLAB-1: when the host's editor does not keep what a guest's edit put in, the host's next keystroke does not
     * throw, and everyone is sent the host's document again.
     */
    @Test
    void aHostEditorThatChangesAGuestsEditResyncsEveryone() {
        LossyPort lossy = new LossyPort("hello");
        HostEndpoint host = new HostEndpoint("doc", "host", lossy, 100);
        Queue qa = new Queue();
        InMemoryLink.Pair la = InMemoryLink.pair(qa);
        StringPort anaPort = new StringPort("");
        GuestEndpoint ana = new GuestEndpoint("doc", "ana", anaPort, la.b(), false);
        host.join("ana", la.a());
        Queue qb = new Queue();
        InMemoryLink.Pair lb = InMemoryLink.pair(qb);
        StringPort benPort = new StringPort("");
        GuestEndpoint ben = new GuestEndpoint("doc", "ben", benPort, lb.b(), false);
        host.join("ben", lb.a());
        Runnable drain = () -> {
            boolean moved = true;
            while (moved) {
                moved = qa.step() | qb.step();
            }
        };
        drain.run();
        assertEquals("hello", anaPort.text);

        TextOp tilde = TextOp.builder().retain(5).insert("~!").build();
        anaPort.text = tilde.apply(anaPort.text);
        ana.localEdit(tilde, null);
        drain.run();
        assertEquals("hello!", lossy.text);

        TextOp mine = TextOp.builder().retain(6).insert("?").build();
        lossy.text = mine.apply(lossy.text);
        host.localEdit(mine, null); // threw "edit for 6 chars, document has 7" before
        drain.run();
        assertEquals("hello!?", lossy.text);
        assertEquals(lossy.text, anaPort.text, "ana has the host's document again");
        assertEquals(lossy.text, benPort.text, "ben too");
        assertTrue(la.b().isOpen() && lb.b().isOpen(), "nobody was disconnected");

        TextOp more = TextOp.builder().retain(7).insert("b").build();
        benPort.text = more.apply(benPort.text);
        ben.localEdit(more, null);
        drain.run();
        assertEquals("hello!?b", lossy.text, "edits go on after the resync");
        assertEquals(lossy.text, anaPort.text);
        assertTrue(ana.isSynchronized() && ben.isSynchronized());
    }

    /** COLLAB-1, a guest's side: an editor that changes the host's edit asks for the document again. */
    @Test
    void aGuestEditorThatChangesTheHostsEditAsksForTheDocumentAgain() {
        StringPort hostPort = new StringPort("abc");
        HostEndpoint host = new HostEndpoint("doc", "host", hostPort, 100);
        Queue q = new Queue();
        InMemoryLink.Pair link = InMemoryLink.pair(q);
        LossyPort anaPort = new LossyPort("");
        GuestEndpoint ana = new GuestEndpoint("doc", "ana", anaPort, link.b(), false);
        host.join("ana", link.a());
        while (q.step()) {
            // deliver
        }
        TextOp op = TextOp.builder().retain(3).insert("~d").build();
        hostPort.text = op.apply(hostPort.text);
        host.localEdit(op, null);
        while (q.step()) {
            // deliver
        }
        assertTrue(anaPort.events.contains("OUT OF STEP"), String.valueOf(anaPort.events));
        assertEquals("abc~d", anaPort.text, "the host's document, from a fresh snapshot");
        assertTrue(ana.started());
    }
}
