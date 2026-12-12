package com.editora.claudecli;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.base.Os;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Explicit opt-in smoke test of the real {@code claude} program, signed in, through {@link ClaudeCodeAgent}: one short
 * turn that edits a scratch file, so the permission card and the before-write hook are both reached. It uses the
 * caller's Claude plan (a few cents of usage on a small model):
 *
 * <pre>mvn test -Dtest=ClaudeCodeAgentProbeTest -Dgroups=probe -Deditora.claudecli.probe=true</pre>
 */
@Tag("probe")
@EnabledIfSystemProperty(named = "editora.claudecli.probe", matches = "true")
class ClaudeCodeAgentProbeTest {

    @TempDir
    Path dir;

    @Test
    void aRealCliEditsAFileAfterTheHookAndThePermission() throws Exception {
        Files.writeString(dir.resolve("note.txt"), "hello world\n");
        String home = System.getProperty("user.home");
        Path binary = ClaudeCli.locate(
                List.of(),
                ProcessRunner.augmentedPath(),
                System.getenv(),
                home == null ? null : Path.of(home),
                Os.isWindows(),
                Files::isRegularFile);
        assertNotNull(binary, "claude is installed");
        List<Path> copied = new CopyOnWriteArrayList<>();
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> binary,
                List.of(),
                "haiku",
                file -> {
                    copied.add(file);
                    return null;
                },
                file -> {},
                ClaudeCodeAgent::startScrubbed,
                Os.isWindows(),
                null);
        ClaudeCodeAgentTest.Host host = new ClaudeCodeAgentTest.Host();
        AcpClient client = new AcpClient(
                new InProcessAcpTransport(
                        "claude-cli", (in, out, cwd) -> new ClaudeCodeAgent(config).serve(in, out, cwd)),
                dir,
                host);
        try {
            assertTrue(client.start());
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(120, TimeUnit.SECONDS).sessionId();
            assertNotNull(sid);
            String stop = client.prompt(
                            sid,
                            "Use the Edit tool to change the word hello to goodbye in note.txt. "
                                    + "Then reply with exactly: EDITORA_CLAUDE_OK")
                    .get(180, TimeUnit.SECONDS);
            assertEquals("end_turn", stop);
            assertEquals("goodbye world\n", Files.readString(dir.resolve("note.txt")));
            assertEquals(List.of(dir.resolve("note.txt").toAbsolutePath().normalize()), copied);
            assertEquals(1, host.requests.size(), "the edit was asked about");
            assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("EDITORA_CLAUDE_OK"));
        } finally {
            client.dispose();
        }
    }
}
