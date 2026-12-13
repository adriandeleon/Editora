package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

import com.editora.editor.EditorBuffer;
import com.editora.mcp.McpBridge;
import com.editora.project.ProjectServicesRegistry;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 §2a against real windows: a folder an agent session works in is answered from its windowless bridge, by the
 * app's MCP server (no window opened for it) and by the session's own router (where a window that shows a file still
 * gets the call, and a worktree under a window's project is the session's).
 */
@Tag("fx")
class McpWindowlessRoutingFxTest {

    @TempDir
    Path work;

    private FxWindowFixture fx;
    private Path repo;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        work = work.toRealPath();
        repo = Files.createDirectories(work.resolve("repo"));
        assertEquals(
                0,
                new ProcessBuilder("git", "init", "-q", repo.toString()).start().waitFor());
        fx = FxWindowFixture.create(Files.createTempDirectory(work, "cfg"), shared -> {});
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    private static <T> T onFx(Callable<T> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int windowCount() {
        return onFx(() -> fx.windowManager.liveControllers().size());
    }

    private @Nullable MainController windowOf(Path root) {
        return onFx(() -> fx.windowManager.liveControllers().stream()
                .filter(c -> root.equals(c.windowProjectRoot()))
                .findFirst()
                .orElse(null));
    }

    @Test
    void anExternalCallAboutASessionsFolderOpensNoWindowAndWithoutOneOpensAWindowAsBefore() throws Exception {
        Path file = Files.writeString(repo.resolve("a.txt"), "from disk\n");
        McpBridge mcp = WindowMcpSupport.router(fx.controller);
        ProjectServicesRegistry.Lease lease = fx.windowManager.projectServices().acquire(repo, "ade:test");
        int count = windowCount();

        McpBridge.GitState git = mcp.gitStatus(repo.toString());
        assertTrue(git.repo(), "answered for the folder");
        McpBridge.BufferContent read = mcp.readBuffer(file.toString());
        assertNotNull(read, "read from the session folder's disk");
        assertEquals("from disk\n", read.text());
        assertEquals(count, windowCount(), "no window opened for it");

        lease.close();
        assertTrue(mcp.gitStatus(repo.toString()).repo());
        Await.until(() -> windowOf(repo) != null, "with no session there, a window opens as before");
    }

    @Test
    void aSessionsRouterSendsAShownFileToItsWindowAndAWorktreeUnderTheProjectToTheSession() throws Exception {
        Path worktree = Files.createDirectories(repo.resolve(".claude/worktrees/w"));
        Path inWorktree = Files.writeString(worktree.resolve("w.txt"), "worktree\n");
        Path inRepo = Files.writeString(repo.resolve("r.txt"), "repo\n");
        var project = fx.shared.projects().createOrGet("repo", repo);
        FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(project)); // the user has the project open
        Await.until(() -> windowOf(repo) != null, "the project's window");
        MainController window = windowOf(repo);
        assertNotNull(window);

        ProjectServicesRegistry.Lease lease = fx.windowManager.projectServices().acquire(worktree, "ade:session");
        WindowlessMcpBridge home = new WindowlessMcpBridge(lease.services(), fx.shared, fx.shared::getSettings);
        McpBridge mcp = fx.windowManager.sessionBridge(home);
        int count = windowCount();
        try {
            assertFalse(mcp.hasWindow(), "the session's calls with no file have no window");

            McpBridge.BufferContent w = mcp.readBuffer(inWorktree.toString());
            assertNotNull(w, "the worktree is the session's, though the window's project holds it");
            assertEquals("worktree\n", w.text());
            assertNull(mcp.readBuffer(inRepo.toString()), "the rest of the project is the window's (not open there)");

            // A file the window shows goes to its buffer: the text there, not the disk's.
            assertNull(window.mcpBridge.openFile(inWorktree.toString(), 1, 1));
            Await.until(
                    () -> onFx(() -> {
                        EditorBuffer b = window.mcpBridge.openBufferForPath(inWorktree.toString());
                        return b != null && !b.isLoading();
                    }),
                    "opened in the window");
            FxTestSupport.runOnFx(() ->
                    window.mcpBridge.openBufferForPath(inWorktree.toString()).setContent("typed\n"));
            McpBridge.BufferContent shown = mcp.readBuffer(inWorktree.toString());
            assertNotNull(shown);
            assertEquals("typed\n", shown.text(), "the buffer's text, which is not on disk");

            String refused = mcp.openFile(work.resolve("elsewhere.txt").toString(), 1, 1);
            assertNotNull(refused, "a session never opens a window");
            assertEquals(count, windowCount());
            assertEquals(List.of(), mcp.listCommands(), "commands are a window's");
        } finally {
            home.close();
            lease.close();
        }
    }
}
