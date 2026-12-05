package com.editora.harness;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.ai.AgentProviders;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelClientTest {

    private static final ObjectMapper M = new ObjectMapper();

    private static ObjectNode request() {
        return ChatRequests.streaming(M, AgentProviders.DEEPSEEK, "m", List.of(new ChatRequests.Message("user", "hi")));
    }

    private static final class Collect implements ChatStream.Listener {
        final StringBuilder text = new StringBuilder();
        final StringBuilder thoughts = new StringBuilder();

        @Override
        public void onText(String delta) {
            text.append(delta);
        }

        @Override
        public void onReasoning(String delta) {
            thoughts.append(delta);
        }
    }

    @Test
    void aStreamedAnswerArrivesWithItsUsageAndTheKeyAsABearerToken() throws Exception {
        try (FakeModelServer server = new FakeModelServer();
                ModelClient client = new ModelClient()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.chunk("{\"reasoning_content\":\"hmm\"}", null)
                    + FakeModelServer.answer("Hello there", 12, 3)));
            Collect c = new Collect();
            ModelClient.Result r = client.stream(server.endpoint(), "sk-FAKE", request(), new ModelClient.Turn(), c);
            assertEquals("Hello there", r.text());
            assertEquals("Hello there", c.text.toString());
            assertEquals("hmm", c.thoughts.toString());
            assertEquals("stop", r.finishReason());
            assertEquals(new Usage(12, 0, 3, null), r.usage());
            assertEquals("Bearer sk-FAKE", server.authorizations.get(0));
            assertEquals("m", server.requests.get(0).path("model").asText());
        }
    }

    @Test
    void anHttpErrorSaysWhatTheProviderSaidAndPointsAtTheKey() throws Exception {
        try (FakeModelServer server = new FakeModelServer();
                ModelClient client = new ModelClient()) {
            server.reply(FakeModelServer.Reply.error(401, "{\"error\":{\"message\":\"Authentication Fails\"}}"));
            ModelClient.ModelException e = assertThrows(
                    ModelClient.ModelException.class,
                    () -> client.stream(server.endpoint(), "bad", request(), new ModelClient.Turn(), new Collect()));
            assertTrue(e.getMessage().startsWith("HTTP 401: Authentication Fails."), e.getMessage());
            assertTrue(e.getMessage().contains("API key"), e.getMessage());
        }
    }

    @Test
    void aReplyThatEndsMidwayIsAnErrorNotAnAnswer() throws Exception {
        try (FakeModelServer server = new FakeModelServer();
                ModelClient client = new ModelClient()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.chunk("{\"content\":\"half\"}", null)));
            ModelClient.ModelException e = assertThrows(
                    ModelClient.ModelException.class,
                    () -> client.stream(server.endpoint(), "", request(), new ModelClient.Turn(), new Collect()));
            assertTrue(e.getMessage().contains("before it was complete"), e.getMessage());
        }
    }

    @Test
    void stopEndsAStreamThatIsStillGoing() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        try (FakeModelServer server = new FakeModelServer();
                ModelClient client = new ModelClient()) {
            server.reply(FakeModelServer.Reply.stalling(
                    FakeModelServer.chunk("{\"content\":\"working\"}", null),
                    FakeModelServer.answer("never", 1, 1),
                    release));
            ModelClient.Turn turn = new ModelClient.Turn();
            Collect c = new Collect();
            CompletableFuture<Throwable> outcome = CompletableFuture.supplyAsync(() -> {
                try {
                    client.stream(server.endpoint(), "", request(), turn, c);
                    return null;
                } catch (Exception e) {
                    return e;
                }
            });
            com.editora.testkit.Await.until(() -> c.text.toString().equals("working"), "the first chunk");
            turn.stop();
            assertTrue(outcome.get(30, TimeUnit.SECONDS) instanceof ModelClient.Stopped);
        } finally {
            release.countDown();
        }
    }

    @Test
    void aStreamThatGoesQuietIsClosedByTheWatchdog() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        try (FakeModelServer server = new FakeModelServer();
                ModelClient client = new ModelClient(Duration.ofSeconds(2))) {
            server.reply(
                    FakeModelServer.Reply.stalling(FakeModelServer.chunk("{\"content\":\"a\"}", null), "", release));
            ModelClient.ModelException e = assertThrows(
                    ModelClient.ModelException.class,
                    () -> client.stream(server.endpoint(), "", request(), new ModelClient.Turn(), new Collect()));
            assertTrue(e.getMessage().contains("sent nothing"), e.getMessage());
        } finally {
            release.countDown();
        }
    }

    @Test
    void aKeyIsNeverSentOverPlainHttpToARemoteHost() {
        try (ModelClient client = new ModelClient()) {
            ModelClient.ModelException e = assertThrows(
                    ModelClient.ModelException.class,
                    () -> client.stream(
                            "http://models.example.com/v1/chat/completions",
                            "sk-FAKE",
                            request(),
                            new ModelClient.Turn(),
                            new Collect()));
            assertTrue(e.getMessage().contains("plain http"), e.getMessage());
        }
    }
}
