package com.editora.agent;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The agent withdraws a request it made with {@code $/cancel_request} (docs/ade-acp-v2.md §4): the client answers it
 * at once, a permission request with the {@code cancelled} outcome, and cancels what the answer waited on (the card).
 */
class AcpClientCancelRequestTest {

    @TempDir
    Path dir;

    /** A host that never answers a permission request itself: only a withdrawal ends one. */
    static final class Host implements AcpClient.Host {
        final List<CompletableFuture<String>> asked = new CopyOnWriteArrayList<>();
        final StringBuilder text = new StringBuilder();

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
            CompletableFuture<String> f = new CompletableFuture<>();
            asked.add(f);
            return f;
        }
    }

    @Test
    void aWithdrawnPermissionRequestIsAnsweredCancelledOnceAndItsCardLetGo() throws Exception {
        Host host = new Host();
        AcpClient client = new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            assertTrue(client.start());
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            // Without the withdrawal handled, nothing answers the request and the turn never ends.
            assertEquals("end_turn", client.prompt(sid, "#withdraw").get(30, TimeUnit.SECONDS));
            synchronized (host.text) {
                assertEquals("ANSWER:{\"outcome\":{\"outcome\":\"cancelled\"}}", host.text.toString());
            }
            // Asked or not, depending on which came first: a card that was asked for is let go.
            for (CompletableFuture<String> f : host.asked) {
                assertTrue(f.isCancelled(), "the card's answer is no longer waited for");
            }
            // A second turn: a second answer to the first request would have been reported before it ended.
            assertEquals("end_turn", client.prompt(sid, "hello").get(30, TimeUnit.SECONDS));
            synchronized (host.text) {
                assertEquals(1, host.text.toString().split("ANSWER:", -1).length - 1, "one answer only");
            }
        } finally {
            client.dispose();
        }
    }
}
