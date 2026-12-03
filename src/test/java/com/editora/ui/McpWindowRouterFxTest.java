package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

import com.editora.editor.EditorBuffer;
import com.editora.mcp.McpBridge;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The MCP server against real windows: an agent opens and comments on a file of a Git worktree that no window has
 * open, with no step of the user's. Before, {@code open_file} was refused because the server's window had no
 * project, and opening the folder by hand put it in a new window the server did not reach.
 */
@Tag("fx")
class McpWindowRouterFxTest {

    private static final String TEXT = "int a = 1;\nint b = 2;\nint c = 3;\n";

    @TempDir
    Path work;

    private FxWindowFixture fx;
    private Path repo;
    private Path file;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        work = work.toRealPath();
        repo = Files.createDirectories(work.resolve("perf-content-only-layout"));
        assertEquals(
                0,
                new ProcessBuilder("git", "init", "-q", repo.toString())
                        .inheritIO()
                        .start()
                        .waitFor());
        file = Files.writeString(Files.createDirectories(repo.resolve("src")).resolve("Layout.java"), TEXT);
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

    private List<MainController> windows() {
        return onFx(() -> fx.windowManager.liveControllers());
    }

    /** The live window whose project folder is {@code root}, or null. */
    private @Nullable MainController windowOf(Path root) {
        return onFx(() -> fx.windowManager.liveControllers().stream()
                .filter(c -> root.equals(c.windowProjectRoot()))
                .findFirst()
                .orElse(null));
    }

    @Test
    void anAgentOpensAndCommentsOnAFileOfARepositoryNoWindowHasWithNoUserStep() throws Exception {
        McpBridge mcp = WindowMcpSupport.router(fx.controller);
        assertNull(onFx(() -> fx.controller.windowProjectRoot()), "the server's window has no project");

        assertNull(mcp.openFile(file.toString(), 2, 1));
        MainController opened = windowOf(repo);
        assertNotNull(opened, "the repository opened as a project, in a window of its own");
        assertNotSame(fx.controller, opened);
        assertTrue(onFx(() -> opened.stage != null && opened.stage.isShowing()), "a window the user sees");
        Await.until(
                () -> onFx(() -> {
                    EditorBuffer b = opened.mcpBridge.openBufferForPath(file.toString());
                    return b != null && !b.isLoading() && TEXT.equals(b.getContent());
                }),
                "the file opened in it");

        int count = windows().size();
        assertNull(mcp.openFile(file.toString(), 1, 1), "asked again: the window that shows it");
        assertEquals(count, windows().size(), "no second window");

        McpBridge.ReviewAdded added =
                mcp.addReview(file.toString(), 2, 2, "Off by one.", null, "important", "correctness", "Claude Code");
        assertNull(added.error(), added.error());
        EditorBuffer b = onFx(() -> opened.mcpBridge.openBufferForPath(file.toString()));
        Await.until(
                () -> List.of("◆ IMPORTANT · Off by one.")
                        .equals(onFx(() -> b.reviewLensesOn(1).stream() // 0-based: line 2
                                .map(EditorBuffer.ReviewLens::label)
                                .toList())),
                "shown in the window that has the file");
        assertEquals(
                List.of(added.id()),
                mcp.listReviews(file.toString(), false).stream()
                        .map(McpBridge.ReviewThreadInfo::id)
                        .toList());
        assertTrue(
                mcp.listOpenFiles().stream().anyMatch(f -> file.toString().equals(f.path())),
                "listed with the other windows' files");
    }

    @Test
    void aFileOfAProjectWindowThatIsNotTheServersIsReachedThere() throws Exception {
        McpBridge mcp = WindowMcpSupport.router(fx.controller);
        var project = fx.shared.projects().createOrGet("repo", repo);
        FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(project)); // the user opened the folder
        Await.until(() -> windowOf(repo) != null, "the project's window built");
        MainController other = windowOf(repo);
        assertNotNull(other);
        int count = windows().size();

        assertNull(mcp.addReview(file.toString(), 1, 1, "Name it.", null, null, null, "Claude Code")
                .error());
        assertEquals(count, windows().size(), "no window opened: the project's window has it");
        assertEquals(
                List.of("Name it."),
                mcp.listReviews(file.toString(), false).stream()
                        .map(t -> t.comments().get(0).body())
                        .toList(),
                "kept in the project's repository");
    }

    @Test
    void aFileInNoRepositoryIsRefusedAndOpensNoWindow() throws Exception {
        McpBridge mcp = WindowMcpSupport.router(fx.controller);
        Path loose = Files.writeString(work.resolve("notes.txt"), "x\n");
        int count = windows().size();
        String refusal = mcp.openFile(loose.toString(), 0, 0);
        assertNotNull(refusal);
        assertTrue(refusal.contains("no Git repository"), refusal);
        assertNotNull(mcp.addReview(loose.toString(), 1, 1, "x", null, null, null, "A")
                .error());
        assertEquals(count, windows().size());
        assertTrue(!onFx(() -> fx.controller.mcpBridge.shows(loose)));
    }
}
