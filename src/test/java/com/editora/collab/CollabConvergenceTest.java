package com.editora.collab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A host and several guests editing one document at once, simulated without threads or sockets: each link is a
 * pair of FIFO queues, and a seeded random schedule decides who edits, undoes, moves, or reads a message next. At
 * the end every queue is drained and every document must equal the host's. Every message goes through
 * {@link CollabCodec} on the way, so the wire format is exercised too.
 */
class CollabConvergenceTest {

    /** One guest: its document, its sync state, its undo, its own caret, its queues. */
    private static final class Guest {
        final String id;
        final CollabClient client;
        final LocalUndo undo = new LocalUndo(50);
        final ArrayDeque<String> toHost = new ArrayDeque<>();
        final ArrayDeque<String> fromHost = new ArrayDeque<>();
        String doc;
        Selection caret = Selection.caret(0);

        Guest(String id, String doc, int revision) {
            this.id = id;
            this.doc = doc;
            this.client = new CollabClient(revision);
        }
    }

    private static final class Sim {
        final Random r;
        final CollabHost host;
        String hostDoc;
        final List<Guest> guests = new ArrayList<>();
        int edits;

        Sim(long seed, int guestCount, int logLimit) {
            r = new Random(seed);
            hostDoc = OpFuzz.randomDoc(r);
            host = new CollabHost(hostDoc.length(), 0, logLimit);
            for (int i = 0; i < guestCount; i++) {
                guests.add(new Guest("g" + i, hostDoc, 0));
            }
        }

        void send(Guest g, CollabMessage m) {
            g.toHost.addLast(CollabCodec.encode(m));
        }

        void broadcast(@Nullable Guest from, CollabHost.Integrated in) {
            for (Guest g : guests) {
                CollabMessage m = g == from
                        ? new CollabMessage.Ack("doc", in.revision())
                        : new CollabMessage.Edit(
                                "doc", in.revision(), from == null ? "host" : from.id, in.op(), in.selection());
                g.fromHost.addLast(CollabCodec.encode(m));
            }
        }

        /** A guest edits (or undoes, or redoes) its own document. */
        void guestEdits(Guest g) {
            TextOp op;
            int kind = r.nextInt(10);
            if (kind == 0) {
                op = g.undo.undo(TextOp.TextSlice.of(g.doc));
            } else if (kind == 1) {
                op = g.undo.redo(TextOp.TextSlice.of(g.doc));
            } else {
                op = OpFuzz.randomOp(r, g.doc);
                g.undo.record(op, TextOp.TextSlice.of(g.doc), r.nextBoolean());
            }
            if (op == null) {
                return;
            }
            g.doc = op.apply(g.doc);
            g.caret = Selection.caret(r.nextInt(g.doc.length() + 1));
            edits++;
            CollabClient.Submit s = g.client.applyLocal(op, g.caret);
            if (s != null) {
                send(g, new CollabMessage.Submit("doc", s.revision(), s.seq(), s.op(), s.selection()));
            }
        }

        void guestMoves(Guest g) {
            g.caret = Selection.of(r.nextInt(g.doc.length() + 1), r.nextInt(g.doc.length() + 1));
            if (g.client.presence(g.caret)) {
                send(g, new CollabMessage.Presence("doc", g.client.revision(), g.id, g.caret));
            }
        }

        void hostEdits() {
            TextOp op = OpFuzz.randomOp(r, hostDoc);
            hostDoc = op.apply(hostDoc);
            edits++;
            broadcast(null, host.applyLocal(op, "host"));
        }

        /** The host reads the next message from {@code g}. */
        void hostReads(Guest g) throws Exception {
            CollabMessage m = CollabCodec.decode(g.toHost.removeFirst());
            switch (m) {
                case CollabMessage.Submit s -> {
                    CollabHost.Integrated in = host.receive(s.revision(), s.op(), s.selection());
                    hostDoc = in.op().apply(hostDoc);
                    if (in.selection() != null) {
                        assertTrue(in.selection().fits(hostDoc.length()), "a carried selection fits");
                    }
                    broadcast(g, in);
                }
                case CollabMessage.Presence p -> {
                    Selection now = host.presence(p.revision(), p.selection());
                    assertNotNull(now, "a guest's own selection always fits");
                    for (Guest other : guests) {
                        if (other != g) {
                            other.fromHost.addLast(
                                    CollabCodec.encode(new CollabMessage.Presence("doc", host.revision(), g.id, now)));
                        }
                    }
                }
                default -> throw new AssertionError("guests send no " + m);
            }
        }

        /** {@code g} reads the next message from the host. */
        void guestReads(Guest g) throws Exception {
            CollabMessage m = CollabCodec.decode(g.fromHost.removeFirst());
            switch (m) {
                case CollabMessage.Ack a -> {
                    CollabClient.Submit next = g.client.ack();
                    assertEquals(a.revision(), g.client.revision(), "the ack's revision is the client's");
                    if (next != null) {
                        send(
                                g,
                                new CollabMessage.Submit(
                                        "doc", next.revision(), next.seq(), next.op(), next.selection()));
                    } else {
                        Selection pending = g.client.takePendingPresence();
                        if (pending != null) {
                            send(g, new CollabMessage.Presence("doc", g.client.revision(), g.id, pending));
                        }
                    }
                }
                case CollabMessage.Edit e -> {
                    TextOp local = g.client.applyRemote(e.op());
                    assertEquals(e.revision(), g.client.revision());
                    g.doc = local.apply(g.doc);
                    g.undo.transform(local);
                    g.caret = g.caret.transform(local);
                    if (e.selection() != null) {
                        assertTrue(g.client.toLocal(e.selection()).fits(g.doc.length()), "a peer's caret fits");
                    }
                }
                case CollabMessage.Presence p ->
                    assertTrue(g.client.toLocal(p.selection()).fits(g.doc.length()), "a peer's caret fits");
                default -> throw new AssertionError("hosts send no " + m);
            }
        }

        void step() throws Exception {
            Guest g = guests.get(r.nextInt(guests.size()));
            switch (r.nextInt(7)) {
                case 0, 1 -> guestEdits(g);
                case 2 -> guestMoves(g);
                case 3 -> hostEdits();
                case 4 -> {
                    if (!g.toHost.isEmpty()) {
                        hostReads(g);
                    }
                }
                default -> {
                    if (!g.fromHost.isEmpty()) {
                        guestReads(g);
                    }
                }
            }
        }

        void drain() throws Exception {
            boolean moved = true;
            while (moved) {
                moved = false;
                for (Guest g : guests) {
                    while (!g.toHost.isEmpty()) {
                        hostReads(g);
                        moved = true;
                    }
                    while (!g.fromHost.isEmpty()) {
                        guestReads(g);
                        moved = true;
                    }
                }
            }
        }
    }

    @Test
    void everyDocumentEndsEqualToTheHosts() throws Exception {
        int totalEdits = 0;
        for (long seed = 0; seed < 400; seed++) {
            Sim sim = new Sim(seed, 2 + (int) (seed % 4), 10_000);
            for (int i = 0; i < 300; i++) {
                sim.step();
            }
            sim.drain();
            for (Guest g : sim.guests) {
                assertEquals(sim.hostDoc, g.doc, "seed " + seed + ", " + g.id);
                assertTrue(g.client.isSynchronized(), "seed " + seed + ", " + g.id + " has nothing in flight");
                assertEquals(sim.host.revision(), g.client.revision(), "seed " + seed);
            }
            assertEquals(sim.hostDoc.length(), sim.host.length());
            assertFalse(OpFuzz.hasLoneSurrogate(sim.hostDoc), "seed " + seed);
            totalEdits += sim.edits;
        }
        assertTrue(totalEdits > 20_000, "the schedule really edits: " + totalEdits);
    }

    /** Once everyone is in step, a fresh presence lands exactly where its owner's caret is. */
    @Test
    void aFreshPresenceLandsOnItsOwnersCaret() throws Exception {
        for (long seed = 0; seed < 100; seed++) {
            Sim sim = new Sim(seed, 3, 10_000);
            for (int i = 0; i < 200; i++) {
                sim.step();
            }
            sim.drain();
            Guest a = sim.guests.get(0);
            Guest b = sim.guests.get(1);
            assertTrue(a.client.presence(a.caret));
            Selection atHost = sim.host.presence(a.client.revision(), a.caret);
            assertNotNull(atHost);
            assertEquals(a.caret, b.client.toLocal(atHost), "seed " + seed);
        }
    }

    @Test
    void aGuestBehindTheLogIsToldToResync() throws Exception {
        CollabHost host = new CollabHost(0, 0, 3);
        String doc = "";
        for (int i = 0; i < 5; i++) {
            TextOp op = TextOp.builder().retain(doc.length()).insert("x").build();
            doc = op.apply(doc);
            host.applyLocal(op, "host");
        }
        assertEquals(2, host.oldestRevision());
        StaleRevisionException e = assertThrows(
                StaleRevisionException.class,
                () -> host.receive(1, TextOp.builder().insert("y").retain(1).build(), null));
        assertEquals(1, e.revision());
        assertEquals(2, e.oldest());
        assertThrows(IllegalArgumentException.class, () -> host.receive(9, TextOp.identity(5), null), "the future");
        assertThrows(IllegalArgumentException.class, () -> host.receive(5, TextOp.identity(4), null), "wrong length");
    }

    @Test
    void anAckWithNothingInFlightIsAProtocolError() {
        assertThrows(IllegalStateException.class, () -> new CollabClient(0).ack());
    }
}
