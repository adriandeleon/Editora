package com.editora.agent;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A form an agent asks for over the wire ({@code elicitation/create}): the client offers forms at {@code initialize},
 * asks the host with a question request, and answers with the content in each field's type, a decline, or a cancel.
 */
class AcpClientElicitationTest {

    @TempDir
    Path dir;

    /** A host whose question card is answered by {@code answer} at once. */
    static class Host implements AcpClient.Host {
        final List<AcpJson.PermissionRequest> asked = new CopyOnWriteArrayList<>();
        final StringBuilder text = new StringBuilder();
        final Function<AcpJson.PermissionRequest, @Nullable String> answer;

        Host(Function<AcpJson.PermissionRequest, @Nullable String> answer) {
            this.answer = answer;
        }

        @Override
        public void onUpdate(AcpJson.Update update) {
            if (update.kind() == AcpJson.UpdateKind.AGENT_MESSAGE) {
                synchronized (text) {
                    text.append(update.text());
                }
            }
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) {
            return "";
        }

        @Override
        public void writeTextFile(String path, @Nullable String content) {}

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            throw new AssertionError("a form is asked with its questions");
        }

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            asked.add(request);
            return CompletableFuture.completedFuture(answer.apply(request));
        }
    }

    private String turn(Host host) throws Exception {
        AcpClient client = new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            assertTrue(client.start());
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "#form").get(30, TimeUnit.SECONDS));
            synchronized (host.text) {
                return host.text.toString();
            }
        } finally {
            client.dispose();
        }
    }

    @Test
    void anAnsweredFormGoesBackAsItsContent() throws Exception {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("Which database?", "SQLite");
        answers.put("Port", "5432");
        Host host = new Host(request -> AcpQuestions.answered(answers));
        // Before: the client knew no elicitation/create and refused it.
        assertEquals("ANSWER:{\"action\":\"accept\",\"content\":{\"db\":\"sqlite\",\"port\":5432}}", turn(host));

        AcpJson.PermissionRequest asked = host.asked.getFirst();
        assertTrue(asked.isQuestion(), "no permission rule answers it");
        assertEquals("Codex needs your input to continue.", asked.title());
        assertEquals(
                List.of("Which database?", "Port", "Note"),
                asked.questions().stream().map(AcpQuestions.Question::question).toList());
    }

    @Test
    void aDeclinedFormSaysSoAndAnUnansweredOneIsCancelled() throws Exception {
        assertEquals("ANSWER:{\"action\":\"decline\"}", turn(new Host(request -> AcpQuestions.DECLINE_OPTION)));
        assertEquals("ANSWER:{\"action\":\"cancel\"}", turn(new Host(request -> null)));
    }

    @Test
    void aFormTheAgentWithdrawsIsAnsweredCancelledOnceAndItsCardLetGo() throws Exception {
        List<CompletableFuture<String>> cards = new CopyOnWriteArrayList<>();
        Host host = new Host(request -> null) {
            @Override
            public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
                asked.add(request);
                CompletableFuture<String> card = new CompletableFuture<>(); // never answered: only a withdrawal ends it
                cards.add(card);
                return card;
            }
        };
        AcpClient client = new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            assertTrue(client.start());
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            // Before: a withdrawn form was refused with an error and its card stayed up, its answer still to come.
            assertEquals("end_turn", client.prompt(sid, "#formwithdraw").get(30, TimeUnit.SECONDS));
            synchronized (host.text) {
                assertEquals("ANSWER:{\"action\":\"cancel\"}", host.text.toString());
            }
            for (CompletableFuture<String> card : cards) {
                assertTrue(card.isCancelled(), "the card's answer is no longer waited for");
            }
            assertEquals("end_turn", client.prompt(sid, "hello").get(30, TimeUnit.SECONDS));
            synchronized (host.text) {
                assertEquals(1, host.text.toString().split("ANSWER:", -1).length - 1, "one answer only");
            }
        } finally {
            client.dispose();
        }
    }
}
