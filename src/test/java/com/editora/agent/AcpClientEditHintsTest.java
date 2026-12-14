package com.editora.agent;

import java.nio.file.Files;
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
 * The client tells its host which files a tool call changes before it passes the call on, and before it asks about
 * it (docs/ade-acp-v2.md §2): the host keeps its copy of each file first. A path outside the session folder is left
 * out, as {@code fs/write_text_file} would refuse it.
 */
class AcpClientEditHintsTest {

    @TempDir
    Path dir;

    /** Records what it is told, in order: {@code edits:<status>:<files>}, {@code update:<kind>}, {@code ask}. */
    static final class Host implements AcpClient.Host {
        final List<String> events = new CopyOnWriteArrayList<>();

        @Override
        public void beforeEdits(@Nullable String sessionId, AcpEdits.Hint hint) {
            events.add("edits:" + hint.status() + ":" + hint.files());
        }

        @Override
        public void onUpdate(AcpJson.Update update) {
            if (update.toolCall() != null) {
                events.add("update:" + update.kind());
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
            events.add("ask");
            return CompletableFuture.completedFuture("once");
        }
    }

    private List<String> turn(String prompt) throws Exception {
        Host host = new Host();
        AcpClient client = new AcpClient(new InProcessAcpTransport("fake", FakeAcpAgent.server("ok")), dir, host);
        try {
            assertTrue(client.start());
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            assertEquals("end_turn", client.prompt(sid, prompt).get(30, TimeUnit.SECONDS));
            return host.events;
        } finally {
            client.dispose();
        }
    }

    @Test
    void theFilesOfAnEditAreToldBeforeTheAskAndOutsideOnesAreLeftOut() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "a\n").toRealPath();
        assertEquals(List.of("edits:null:" + List.of(file), "ask"), turn("#diskask " + file));
    }

    @Test
    void theFilesOfAnEditAreToldBeforeTheUpdateThatAnnouncesIt() throws Exception {
        Path file = Files.writeString(dir.resolve("b.txt"), "one\nbefore\n").toRealPath();
        assertEquals(
                List.of("edits:completed:" + List.of(file), "update:" + AcpJson.UpdateKind.TOOL_CALL),
                turn("#diskedit-late " + file));
    }
}
