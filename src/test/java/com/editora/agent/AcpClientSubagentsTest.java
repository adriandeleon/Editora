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
 * ACP subagent sessions over the wire (docs/ade-side-sessions.md, A1): the client offers them at {@code initialize}
 * only when asked to, and then passes on each {@code subagent_update}, each child's own updates under the child's
 * id, and a child's permission request with the id of the child that asks.
 */
class AcpClientSubagentsTest {

    @TempDir
    Path dir;

    static final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<AcpJson.PermissionRequest> requests = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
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
            return CompletableFuture.completedFuture("once");
        }

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            requests.add(request);
            return CompletableFuture.completedFuture("once");
        }

        String text(String session) {
            StringBuilder sb = new StringBuilder();
            updates.stream()
                    .filter(u -> u.kind() == AcpJson.UpdateKind.AGENT_MESSAGE && session.equals(u.sessionId()))
                    .forEach(u -> sb.append(u.text()));
            return sb.toString();
        }
    }

    private final Host host = new Host();

    private String turn(boolean offer) throws Exception {
        AcpClient client = new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            assertTrue(client.start());
            client.initialize(offer).get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, "go #subagents").get(30, TimeUnit.SECONDS));
            return sid;
        } finally {
            client.dispose();
        }
    }

    @Test
    void anOfferedClientIsToldOfEachSubagentAndItsOwnUpdates() throws Exception {
        String sid = turn(true);
        List<AcpJson.SubagentPatch> announced = host.updates.stream()
                .filter(u ->
                        u.kind() == AcpJson.UpdateKind.SUBAGENT && u.subagent().title() != null)
                .map(AcpJson.Update::subagent)
                .toList();
        assertEquals(
                List.of(sid + "/a", sid + "/b"),
                announced.stream().map(AcpJson.SubagentPatch::sessionId).toList());
        assertEquals(Boolean.TRUE, announced.get(0).cancellable());
        assertTrue(host.updates.stream().anyMatch(u -> (sid + "/a").equals(u.childSession())), "task-a names a");
        assertEquals("Reading the code.", host.text(sid + "/a"));
        assertEquals("Tests pass.", host.text(sid + "/b"));
        assertEquals(1, host.requests.size());
        assertEquals(sid + "/b", host.requests.get(0).sessionId(), "the request is the child's");
        assertTrue(host.text(sid).endsWith("SUBAGENTS-DONE:once"), host.text(sid));
    }

    @Test
    void aClientThatDoesNotOfferThemIsShownNone() throws Exception {
        String sid = turn(false);
        assertEquals("NO-SUBAGENTS", host.text(sid));
        assertTrue(host.updates.stream().noneMatch(u -> u.kind() == AcpJson.UpdateKind.SUBAGENT));
    }
}
