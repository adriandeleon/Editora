package com.editora.collab;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import com.editora.collab.EndpointsTest.Session;
import com.editora.collab.EndpointsTest.StringPort;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guests asking the host's language server about a shared document: a question waits until the host has the
 * guest's edits, its positions are carried onto the host's document as it is when the question arrives, and the
 * answer's positions are carried into the guest's document as it is when the answer arrives.
 */
class LanguageQuestionsTest {

    /** The host's language server: holds each question until the test answers it. */
    static final class Server implements HostEndpoint.Language {
        record Question(String peer, String what, int[] at, String args, Consumer<@Nullable String> reply) {}

        /** The host's document, for {@link #answerWhere}: null in the tests that do not need it. */
        @Nullable
        StringPort hostPort;

        /** The character after each question's position on the host's document when it was asked. */
        final java.util.Map<Question, Character> before = new java.util.HashMap<>();

        /** Answers {@code q} with where its character is on the host's document now (or where it was asked). */
        void answerWhere(Question q) {
            Character c = before.get(q);
            String text = hostPort == null ? "" : hostPort.text;
            int now = c == null ? -1 : text.indexOf(c);
            q.reply().accept(String.valueOf(now >= 0 ? now : Math.min(q.at()[0], text.length())));
        }

        final List<Question> questions = new ArrayList<>();

        @Nullable
        String state;

        @Override
        public @Nullable String state() {
            return state;
        }

        @Override
        public void ask(String peer, String what, int[] at, String args, Consumer<@Nullable String> reply) {
            Question q = new Question(peer, what, at, args, reply);
            questions.add(q);
            if (hostPort != null && at.length > 0 && at[0] < hostPort.text.length()) {
                before.put(q, hostPort.text.charAt(at[0]));
            }
        }
    }

    @Test
    void aQuestionWaitsForTheGuestsEditsAndItsAnswerIsCarriedPastNewerOnes() {
        Session s = new Session("hello world", 100);
        Server server = new Server();
        s.host.setLanguage(server);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        StringPort port = s.ports.get("ana");

        // Ana types "big " before "world", then asks at the start of "world" before the host has the edit.
        TextOp typed = TextOp.builder().retain(6).insert("big ").retain(5).build();
        port.text = typed.apply(port.text);
        ana.localEdit(typed, Selection.caret(10));
        List<GuestEndpoint.@Nullable Answered> answers = new ArrayList<>();
        int[] local = new int[1];
        ana.ask("where", new int[] {10}, "{}", a -> {
            answers.add(a);
            local[0] = a == null ? -2 : a.positions().local(Integer.parseInt(a.result()), true);
        });
        s.drain();
        assertEquals(1, server.questions.size(), "asked once the host had the edit");
        assertArrayEquals(new int[] {10}, server.questions.getFirst().at(), "where 'world' starts on the host");
        assertEquals("hello big world", s.hostPort.text);

        // Before the host answers, Ana types again; the answer (position 10 on the host) lands past it.
        TextOp more = TextOp.builder().insert(">> ").retain(15).build();
        port.text = more.apply(port.text);
        ana.localEdit(more, Selection.caret(3));
        server.questions.getFirst().reply().accept("10");
        s.drain();
        assertEquals(1, answers.size());
        assertEquals(13, local[0], "past Ana's unacknowledged '>> '");
        assertEquals('w', port.text.charAt(local[0]));
    }

    @Test
    void aDroppedConnectionAnswersWithNothingAndTheStateArrivesWithTheDocument() {
        Session s = new Session("abc", 100);
        s.resumable = true;
        Server server = new Server();
        server.state = "{\"problems\":1}";
        s.host.setLanguage(server);
        StringPort port = new StringPort("");
        List<String> heard = port.language;
        GuestEndpoint ana = join(s, "ana", port);
        s.drain();
        assertEquals(List.of("{\"problems\":1}"), heard, "sent with the document");

        List<GuestEndpoint.@Nullable Answered> answers = new ArrayList<>();
        ana.ask("hover", new int[] {1}, "{}", answers::add);
        s.drain();
        assertEquals(1, server.questions.size());
        s.drop("ana");
        assertEquals(1, answers.size());
        assertNull(answers.getFirst(), "the connection dropped: no answer will come");
        server.questions.getFirst().reply().accept("late"); // the host answers anyway: nobody to send it to
        s.resume("ana");
        s.drain();
        assertEquals(1, answers.size());
        assertEquals(List.of("{\"problems\":1}", "{\"problems\":1}"), heard, "and again after the replay");

        server.state = "{\"problems\":2}";
        s.host.languageChanged();
        s.drain();
        assertEquals("{\"problems\":2}", heard.getLast());
        assertEquals("abc", port.text);
    }

    /** Joins {@code name} to {@code s} with its own {@code port}. */
    static GuestEndpoint join(Session s, String name, StringPort port) {
        EndpointsTest.Queue q = new EndpointsTest.Queue();
        InMemoryLink.Pair link = InMemoryLink.pair(q);
        GuestEndpoint g = new GuestEndpoint("doc", name, port, link.b(), s.resumable);
        s.host.join(name, link.a());
        s.ports.put(name, port);
        s.guests.put(name, g);
        s.queues.put(name, q);
        s.links.put(name, link);
        return g;
    }

    @Test
    void tooManyQuestionsAndPositionsThatDoNotFitAreAnsweredWithNothing() {
        Session s = new Session("abc", 100);
        Server server = new Server();
        s.host.setLanguage(server);
        GuestEndpoint ana = s.join("ana");
        s.drain();
        List<GuestEndpoint.@Nullable Answered> answers = new ArrayList<>();
        for (int i = 0; i < HostEndpoint.MAX_ASKING + 3; i++) {
            ana.ask("hover", new int[] {1}, "{}", answers::add);
        }
        ana.ask("hover", new int[] {99}, "{}", answers::add);
        s.drain();
        assertEquals(HostEndpoint.MAX_ASKING, server.questions.size());
        assertEquals(4, answers.size(), "the rest at once, with nothing");
        answers.forEach(a -> assertNull(a));
        server.questions.forEach(q -> q.reply().accept("ok"));
        s.drain();
        assertEquals(4 + HostEndpoint.MAX_ASKING, answers.size());
        assertTrue(s.guests.get("ana").isSynchronized());
        assertTrue(!s.ports.get("ana").ended, "a host's own limit does not disconnect");
    }

    /** Every character is new: a position before one can be checked by finding that character. */
    private static final class Unique {
        char next = 'A';

        String take(int n) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < n; i++) {
                b.append(next++);
            }
            return b.toString();
        }

        TextOp randomOp(Random r, String doc) {
            int at = r.nextInt(doc.length() + 1);
            if (doc.length() > 2 && r.nextInt(3) == 0) {
                int len = Math.min(doc.length() - at, 1 + r.nextInt(3));
                if (len > 0) {
                    return TextOp.builder()
                            .retain(at)
                            .delete(len)
                            .retain(doc.length() - at - len)
                            .build();
                }
            }
            return TextOp.builder()
                    .retain(at)
                    .insert(take(1 + r.nextInt(3)))
                    .retain(doc.length() - at)
                    .build();
        }
    }

    /**
     * Random edits from the host and two guests, delivered in a random order, with questions asked at random
     * characters and answered after random delays with the position the host was asked about: whenever that
     * character is still there, the answer lands right before it in the asking guest's document.
     */
    @Test
    void randomQuestionsLandBeforeTheCharacterTheyWereAskedAbout() {
        int[] total = new int[1];
        for (long seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            Unique u = new Unique();
            Session s = new Session(u.take(12), 10_000);
            Server server = new Server();
            server.hostPort = s.hostPort;
            s.host.setLanguage(server);
            List<String> names = List.of("ana", "ben");
            for (String n : names) {
                s.join(n);
            }
            List<EndpointsTest.Queue> queues = new ArrayList<>(s.queues.values());
            int[] checked = new int[1];
            for (int step = 0; step < 400; step++) {
                int pick = r.nextInt(10);
                if (pick == 0) {
                    TextOp op = u.randomOp(r, s.hostPort.text);
                    s.hostPort.text = op.apply(s.hostPort.text);
                    s.host.localEdit(op, null);
                } else if (pick <= 2) {
                    String n = names.get(r.nextInt(names.size()));
                    GuestEndpoint g = s.guests.get(n);
                    StringPort p = s.ports.get(n);
                    if (g.started()) {
                        TextOp op = u.randomOp(r, p.text);
                        p.text = op.apply(p.text);
                        g.localEdit(op, null);
                    }
                } else if (pick == 3) {
                    String n = names.get(r.nextInt(names.size()));
                    GuestEndpoint g = s.guests.get(n);
                    StringPort p = s.ports.get(n);
                    if (g.started() && !p.text.isEmpty()) {
                        int at = r.nextInt(p.text.length());
                        char c = p.text.charAt(at);
                        long sd = seed;
                        g.ask("where", new int[] {at}, "{}", a -> {
                            assertNotNull(a, "seed " + sd + ": answered");
                            int local = a.positions().local(Integer.parseInt(a.result()), true);
                            int there = p.text.indexOf(c);
                            if (there >= 0) {
                                assertEquals(there, local, "seed " + sd + ": before '" + c + "' in " + p.text);
                                checked[0]++;
                            }
                        });
                    }
                } else if (pick == 4 && !server.questions.isEmpty()) {
                    // The host answers one question: the position it was asked about, on its document now.
                    server.answerWhere(server.questions.remove(r.nextInt(server.questions.size())));
                } else {
                    queues.get(r.nextInt(queues.size())).step();
                }
            }
            while (!server.questions.isEmpty() || queues.stream().anyMatch(q -> !q.tasks.isEmpty())) {
                List.copyOf(server.questions).forEach(server::answerWhere);
                server.questions.clear();
                s.drain();
            }
            s.assertInStep();
            total[0] += checked[0];
        }
        assertTrue(total[0] > 1000, "answers checked: " + total[0]);
    }

    @Test
    void theQuestionsAndAnswersRoundTripAndMalformedOnesAreRefused() throws Exception {
        var ask = (CollabMessage.Ask) CollabCodec.decode(
                CollabCodec.encode(new CollabMessage.Ask("a.txt", 7, 3, "hover", new int[] {1, 2}, "{\"k\":1}")));
        assertEquals("a.txt", ask.doc());
        assertEquals(7, ask.id());
        assertEquals(3, ask.revision());
        assertEquals("hover", ask.what());
        assertArrayEquals(new int[] {1, 2}, ask.at());
        assertEquals("{\"k\":1}", ask.args());
        assertEquals(
                new CollabMessage.Answer("a.txt", 7, 4, null),
                CollabCodec.decode(CollabCodec.encode(new CollabMessage.Answer("a.txt", 7, 4, null))));
        assertEquals(
                new CollabMessage.Language("a.txt", 4, "{}"),
                CollabCodec.decode(CollabCodec.encode(new CollabMessage.Language("a.txt", 4, "{}"))));
        for (String bad : List.of(
                "{\"t\":\"ask\",\"d\":\"a\",\"r\":0,\"i\":1,\"w\":\"hover\",\"a\":\"{}\",\"at\":[-1]}",
                "{\"t\":\"ask\",\"d\":\"a\",\"r\":0,\"i\":1,\"w\":\"hover\",\"a\":\"{}\",\"at\":["
                        + "1,".repeat(CollabMessage.MAX_AT) + "1]}",
                "{\"t\":\"ask\",\"d\":\"a\",\"r\":0,\"i\":-1,\"w\":\"hover\",\"a\":\"{}\",\"at\":[]}",
                "{\"t\":\"answer\",\"d\":\"a\",\"r\":0}")) {
            org.junit.jupiter.api.Assertions.assertThrows(
                    CollabCodec.MalformedMessageException.class, () -> CollabCodec.decode(bad), bad);
        }
    }
}
