package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A file of a language only the user's server serves opens a session of that server, with its command and root. */
@Tag("fx")
class CustomServerSessionFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<LanguageServerSession> sessions = new CopyOnWriteArrayList<>();
    private final List<FakeLanguageServer> servers = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        CustomServers.install(List.of(new CustomServers.Server(
                "zls",
                "ZLS",
                List.of("zls", "--stdio"),
                Set.of("zig"),
                List.of("build.zig"),
                Map.of("semantic_tokens", "full"),
                null,
                true)));
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            sessions.add(session);
            servers.add(fake);
            session.attachForTest(fake, new ServerCapabilities());
        });
        manager.configure(true, Map.of());
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
        CustomServers.install(List.of());
    }

    @Test
    void aZigFileOpensOnTheUsersServer() throws Exception {
        Files.writeString(root.resolve("build.zig"), "");
        Path file = Files.createDirectories(root.resolve("src")).resolve("main.zig");
        Files.writeString(file, "const x = 1;\n");

        manager.openDocument(file, root, "zig", "const x = 1;\n");

        Await.until(
                () -> !servers.isEmpty() && !servers.getFirst().opened.isEmpty(), "didOpen", Duration.ofSeconds(10));
        assertTrue(manager.hasSessionForTest("zls", root));
        LanguageServerSession session = sessions.getFirst();
        assertEquals("zls", session.serverId());
        assertEquals(List.of("zls", "--stdio"), session.specCommand());
        assertEquals(
                "zig", servers.getFirst().opened.getFirst().getTextDocument().getLanguageId());
    }
}
