package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which window an MCP call goes to, and what is opened for a file no window has: against fake windows and a real
 * directory tree (a Git repository is a folder with a {@code .git}).
 */
class McpWindowRouterTest {

    @TempDir
    Path dir;

    private Path repo;
    private Path inRepo;
    private Path loose;

    @BeforeEach
    void layOut() throws IOException {
        dir = dir.toRealPath();
        repo = Files.createDirectories(dir.resolve("worktree"));
        Files.writeString(repo.resolve(".git"), "gitdir: /somewhere/.git/worktrees/worktree\n"); // a worktree's
        inRepo = Files.writeString(Files.createDirectories(repo.resolve("src")).resolve("Main.java"), "class M {}\n");
        loose = Files.writeString(dir.resolve("loose.txt"), "x\n");
    }

    /** A window: records the calls it got, and opens what it is asked to. */
    private static final class Window implements McpBridge {
        final String name;
        final List<String> calls = new ArrayList<>();

        @Nullable
        String replyAnswer = "No review thread t in this repository.";

        Window(String name) {
            this.name = name;
        }

        @Override
        public List<OpenFile> listOpenFiles() {
            return List.of(new OpenFile("/" + name + "/a.txt", "a.txt", "text", false, true));
        }

        @Override
        public Map<String, Long> bufferStamps() {
            return Map.of("/" + name + "/a.txt", 1L);
        }

        @Override
        public @Nullable BufferContent readBuffer(@Nullable String path) {
            calls.add("read " + path);
            return null;
        }

        @Override
        public List<Diagnostic> getDiagnostics(@Nullable String path) {
            return List.of();
        }

        @Override
        public List<SearchMatch> findInFiles(String q, boolean cs, boolean rx, boolean ww) {
            calls.add("find");
            return List.of();
        }

        @Override
        public List<CommandInfo> listCommands() {
            return List.of();
        }

        @Override
        public boolean executeCommand(String id) {
            return false;
        }

        @Override
        public @Nullable String openFile(String path, int line, int col) {
            calls.add("open " + path);
            return null;
        }

        @Override
        public @Nullable String editBuffer(@Nullable String path, String o, String n, boolean all) {
            calls.add("edit " + path);
            return null;
        }

        @Override
        public @Nullable String replaceBuffer(@Nullable String path, String newText) {
            return null;
        }

        @Override
        public @Nullable String saveBuffer(@Nullable String path) {
            return null;
        }

        @Override
        public @Nullable Selection getSelection() {
            calls.add("selection");
            return null;
        }

        @Override
        public List<Symbol> documentSymbols(@Nullable String path) {
            return List.of();
        }

        @Override
        public GitState gitStatus() {
            calls.add("git");
            return new GitState(false, null, null, null, 0, 0, List.of());
        }

        @Override
        public GitState gitStatus(@Nullable String root) {
            calls.add("git " + root);
            return new GitState(false, null, null, null, 0, 0, List.of());
        }

        @Override
        public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all, @Nullable String root) {
            calls.add("reviews " + path + " " + root);
            return List.of();
        }

        @Override
        public List<SearchMatch> findInFiles(String q, boolean cs, boolean rx, boolean ww, @Nullable String root) {
            calls.add("find " + root);
            return List.of();
        }

        @Override
        public List<TodoItem> todoScan(@Nullable String root) {
            calls.add("todo " + root);
            return List.of();
        }

        @Override
        public List<TabInfo> listTabs() {
            return List.of();
        }

        @Override
        public List<TodoItem> todoScan() {
            calls.add("todo");
            return List.of();
        }

        @Override
        public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all) {
            calls.add("reviews " + path);
            return List.of();
        }

        @Override
        public ReviewAdded addReview(
                String path,
                int startLine,
                int endLine,
                String body,
                @Nullable String suggestion,
                @Nullable String severity,
                @Nullable String category,
                String agent) {
            calls.add("review " + path);
            return new ReviewAdded("t1", null, startLine, endLine);
        }

        @Override
        public @Nullable String replyReview(String threadId, String body, @Nullable String suggestion, String agent) {
            calls.add("reply " + threadId);
            return replyAnswer;
        }
    }

    /** The app's windows, made up: each with its project folder and the files it shows. */
    private final class Windows implements McpWindowRouter.Windows {
        record Live(Window window, @Nullable Path root, List<Path> shows) {}

        final List<Live> live = new ArrayList<>();
        final List<Path> projectsOpened = new ArrayList<>();
        final List<Path> looseOpened = new ArrayList<>();
        boolean projectsOn = true;

        @Nullable
        Window focused;

        Window add(String name, @Nullable Path root, Path... shows) {
            Window w = new Window(name);
            live.add(new Live(w, root, List.of(shows)));
            return w;
        }

        @Override
        public McpBridge home() {
            return live.get(0).window();
        }

        @Override
        public McpBridge focused() {
            return focused == null ? home() : focused;
        }

        @Override
        public List<McpWindowRouter.Route> routes(@Nullable Path file) {
            List<McpWindowRouter.Route> out = new ArrayList<>();
            for (int i = 0; i < live.size(); i++) {
                Live l = live.get(i);
                out.add(new McpWindowRouter.Route(
                        l.window(), l.root(), file != null && l.shows().contains(file), i == 0));
            }
            return out;
        }

        @Override
        public @Nullable Path configDirectory() {
            return dir.resolve("config");
        }

        @Override
        public @Nullable McpBridge openProject(Path root) {
            if (!projectsOn) {
                return null;
            }
            projectsOpened.add(root);
            return add("opened", root);
        }

        @Override
        public @Nullable String openLoose(Path file, int line, int col) {
            looseOpened.add(file);
            return null;
        }
    }

    private final Windows windows = new Windows();
    private final McpWindowRouter router = new McpWindowRouter(windows);

    @Test
    void aCallGoesToTheWindowThatShowsTheFileElseTheDeepestProjectThatHoldsIt() throws IOException {
        Window home = windows.add("home", null);
        Window outer = windows.add("outer", dir);
        Window inner = windows.add("inner", repo);
        router.readBuffer(inRepo.toString());
        assertEquals(List.of("read " + inRepo), inner.calls, "the deepest project folder that holds it");

        Window showing = windows.add("showing", null, loose);
        router.editBuffer(loose.toString(), "x", "y", false);
        assertEquals(List.of("edit " + loose), showing.calls, "the window that shows it, though another holds it");
        assertTrue(outer.calls.isEmpty() && home.calls.isEmpty());
    }

    @Test
    void theHomeWindowWinsATieAndTakesTheCallsThatNameNoFile() {
        Window home = windows.add("home", repo, inRepo);
        Window other = windows.add("other", repo, inRepo);
        router.readBuffer(inRepo.toString());
        router.readBuffer(null);
        router.findInFiles("q", false, false, false);
        assertEquals(List.of("read " + inRepo, "read null", "find"), home.calls);
        assertTrue(other.calls.isEmpty());
    }

    /** The reported case: the file is in a worktree no window has open, and the agent needs no user step. */
    @Test
    void aFileOfARepositoryNoWindowHasOpensItsRepositoryAsAProjectAndIsCommentedThere() {
        Window home = windows.add("home", null);
        assertNull(router.openFile(inRepo.toString(), 3, 1));
        assertEquals(List.of(repo), windows.projectsOpened, "its repository, opened as a project");
        Window opened = windows.live.get(1).window();
        assertEquals(List.of("open " + inRepo), opened.calls, "and the file opened in that window");
        assertTrue(home.calls.isEmpty());

        windows.live.set(1, new Windows.Live(opened, repo, List.of(inRepo))); // it shows the file now
        McpBridge.ReviewAdded added = router.addReview(inRepo.toString(), 1, 1, "x", null, null, null, "A");
        assertNull(added.error(), added.error());
        assertEquals(List.of("open " + inRepo, "review " + inRepo), opened.calls);
        assertEquals(1, windows.projectsOpened.size(), "nothing opened twice");
    }

    @Test
    void aCommentOnAFileNoWindowHasOpensItFirstSoTheUserSeesIt() {
        windows.add("home", null);
        assertNull(router.addReview(inRepo.toString(), 1, 1, "x", null, null, null, "A")
                .error());
        assertEquals(List.of(repo), windows.projectsOpened);
        assertEquals(
                List.of("open " + inRepo, "review " + inRepo),
                windows.live.get(1).window().calls);
    }

    @Test
    void withProjectsOffTheFileOpensInTheHomeWindow() {
        Window home = windows.add("home", null);
        windows.projectsOn = false;
        assertNull(router.addReview(inRepo.toString(), 1, 1, "x", null, null, null, "A")
                .error());
        assertEquals(List.of(inRepo), windows.looseOpened);
        assertEquals(List.of("review " + inRepo), home.calls);
    }

    @Test
    void aFileInNoRepositoryIsNotOpenedAndNothingIsCommented() {
        Window home = windows.add("home", null);
        String refusal = router.openFile(loose.toString(), 0, 0);
        assertNotNull(refusal);
        assertTrue(refusal.contains("no Git repository"), refusal);
        McpBridge.ReviewAdded added = router.addReview(loose.toString(), 1, 1, "x", null, null, null, "A");
        assertNull(added.id());
        assertTrue(windows.projectsOpened.isEmpty() && windows.looseOpened.isEmpty() && home.calls.isEmpty());
    }

    @Test
    void aMissingFileOrAFolderIsNotOpened() {
        windows.add("home", null);
        assertTrue(router.openFile(repo.resolve("Gone.java").toString(), 0, 0).startsWith("No such file"));
        assertTrue(router.openFile(repo.resolve("src").toString(), 0, 0).contains("is a folder"));
        assertTrue(windows.projectsOpened.isEmpty());
    }

    @Test
    void theOpenFilesOfEveryWindowAreListedOnceWithOnlyTheHomeOnesActive() {
        windows.add("home", null);
        windows.add("other", null);
        List<McpBridge.OpenFile> files = router.listOpenFiles();
        assertEquals(
                List.of("/home/a.txt", "/other/a.txt"),
                files.stream().map(McpBridge.OpenFile::path).toList());
        assertEquals(
                List.of(true, false),
                files.stream().map(McpBridge.OpenFile::active).toList());
        assertEquals(Map.of("/home/a.txt", 1L, "/other/a.txt", 1L), router.bufferStamps());
    }

    @Test
    void aReplyGoesToTheWindowWhoseRepositoryHasTheThread() {
        Window home = windows.add("home", null);
        Window other = windows.add("other", repo);
        other.replyAnswer = null;
        assertNull(router.replyReview("t", "ok", null, "A"));
        assertEquals(List.of("reply t"), home.calls, "asked first, and refused: nothing changed");
        assertEquals(List.of("reply t"), other.calls);

        other.replyAnswer = "No review thread t in this repository.";
        assertSame(home.replyAnswer, router.replyReview("t", "ok", null, "A"), "none has it: home's answer");
    }

    // --- calls about a repository the client names (root) ---------------------------------------------------------

    /** The reported case: an agent reviewing a worktree got the home window's Git status and review list. */
    @Test
    void aCallWithARootGoesToTheWindowWhoseProjectHoldsItNotHome() {
        Window home = windows.add("home", null);
        Window other = windows.add("other", repo);
        String root = repo.toString();
        router.gitStatus(root);
        router.listReviews(null, true, root);
        router.findInFiles("q", false, false, false, root);
        router.todoScan(root);
        assertEquals(
                List.of("git " + root, "reviews null " + root, "find " + root, "todo " + root),
                other.calls,
                "each told the root, so it answers for that repository");
        assertTrue(home.calls.isEmpty());
        assertTrue(windows.projectsOpened.isEmpty());
    }

    /** A worktree inside the main checkout (Claude Code's .claude/worktrees/): the checkout's window, told the root. */
    @Test
    void aRootInsideAnotherProjectGoesToThatWindowWithTheRootPassedOn() {
        Window home = windows.add("home", null);
        Window outer = windows.add("outer", dir);
        String sub = repo.resolve("src").toString();
        router.gitStatus(sub);
        assertEquals(List.of("git " + sub), outer.calls);
        assertTrue(home.calls.isEmpty() && windows.projectsOpened.isEmpty());
    }

    @Test
    void aRootNoWindowHasOpensItsRepositoryOnceAndTheCallGoesThere() {
        Window home = windows.add("home", null);
        String root = repo.resolve("src").toString();
        router.gitStatus(root);
        assertEquals(List.of(repo), windows.projectsOpened, "its repository, opened as a project");
        Window opened = windows.live.get(1).window();
        assertEquals(List.of("git " + root), opened.calls);

        router.listReviews(null, false, repo.toString());
        assertEquals(1, windows.projectsOpened.size(), "the window it opened has it now");
        assertEquals(List.of("git " + root, "reviews null " + repo), opened.calls);
        assertTrue(home.calls.isEmpty());
    }

    @Test
    void aRootThatCannotBeReachedIsRefusedNeverAnsweredByHome() {
        Window home = windows.add("home", null);
        IllegalStateException noRepo =
                assertThrows(IllegalStateException.class, () -> router.gitStatus(dir.toString()));
        assertTrue(noRepo.getMessage().contains("no Git repository"), noRepo.getMessage());
        IllegalStateException relative = assertThrows(IllegalStateException.class, () -> router.todoScan("worktree"));
        assertTrue(relative.getMessage().contains("absolute"), relative.getMessage());
        assertThrows(
                IllegalStateException.class,
                () -> router.listReviews(null, false, dir.resolve("gone").toString()));
        windows.projectsOn = false;
        IllegalStateException off = assertThrows(IllegalStateException.class, () -> router.gitStatus(repo.toString()));
        assertTrue(off.getMessage().contains("Projects are switched off"), off.getMessage());
        assertTrue(home.calls.isEmpty(), "home never answers for a root it does not hold");
        assertTrue(windows.projectsOpened.isEmpty());
    }

    @Test
    void withoutARootTheCallsStillGoHomeAndAPathWinsOverARoot() {
        Window home = windows.add("home", null);
        Window other = windows.add("other", repo);
        router.gitStatus(null);
        router.todoScan(null);
        router.listReviews(null, false, null);
        assertEquals(List.of("git", "todo", "reviews null"), home.calls, "the window's own, as before");
        router.listReviews(inRepo.toString(), false, dir.toString());
        assertEquals(List.of("reviews " + inRepo), other.calls, "the file's window, by its path");
    }

    @Test
    void theSelectionIsReadInTheWindowTheUserWasInLast() {
        Window home = windows.add("home", null);
        Window other = windows.add("other", repo);
        windows.focused = other;
        router.getSelection();
        assertEquals(List.of("selection"), other.calls);
        assertTrue(home.calls.isEmpty());
    }

    /**
     * An agent session's relay ({@code editora mcp --root}): the calls that name no file go to the route that holds its
     * folder, the deepest, not home; one about another folder still goes by its path; a folder nothing holds is refused
     * rather than answered by another project's window. Before, every such call went home.
     */
    @Test
    void aClientsRootTakesTheCallsThatNameNoFileToTheRouteThatHoldsIt() throws IOException {
        Path a = Files.createDirectories(dir.resolve("a"));
        Path aFile = Files.writeString(a.resolve("f.txt"), "f\n");
        Window home = windows.add("home", a);
        Window session = windows.add("session", repo);
        McpBridge scoped = router.scopedTo(repo.resolve("src"));
        scoped.readBuffer(null);
        scoped.findInFiles("q", false, false, false);
        scoped.gitStatus(null);
        scoped.todoScan();
        assertEquals(List.of("read null", "find", "git", "todo"), session.calls, "the folder's, not home's");
        scoped.readBuffer(aFile.toString());
        assertEquals(List.of("read " + aFile), home.calls, "a file goes by its path, as before");
        windows.focused = home;
        scoped.getSelection();
        assertEquals(List.of("read " + aFile, "selection"), home.calls, "the selection is the user's, where it is");
        router.readBuffer(null);
        assertEquals(List.of("read " + aFile, "selection", "read null"), home.calls, "the router itself is unscoped");

        McpBridge nowhere = router.scopedTo(Files.createDirectories(dir.resolve("b")));
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> nowhere.readBuffer(null));
        assertTrue(refused.getMessage().contains(dir.resolve("b").toString()), refused.getMessage());
        assertTrue(!nowhere.hasWindow(), "no window answers it");
        assertEquals(4, session.calls.size(), "never another project's answer in its place");
    }

    /** Scoped to a client's folder, a file no window has still opens on demand, as the router opens it. */
    @Test
    void aScopedRouterOpensAFileNoWindowHasAsTheRouterDoes() {
        Window home = windows.add("home", null);
        McpBridge scoped = router.scopedTo(dir.resolve("elsewhere"));
        assertNull(scoped.openFile(inRepo.toString(), 3, 1));
        assertEquals(List.of(repo), windows.projectsOpened, "its repository, opened as a project");

        windows.live.remove(1);
        windows.projectsOn = false;
        assertNull(scoped.addReview(inRepo.toString(), 1, 1, "x", null, null, null, "A")
                .error());
        assertEquals(List.of(inRepo), windows.looseOpened, "with Projects off, loose");
        // Commented in the window it opened in, though no route holds the client's folder (it used to throw).
        assertEquals(List.of("review " + inRepo), home.calls);
    }

    @Test
    void aBridgeOfOneWindowKeepsOnlyTheMatchesUnderTheRoot() {
        java.util.function.Predicate<String> under = McpBridge.under(repo.toString());
        assertTrue(under.test(inRepo.toString()));
        assertTrue(!under.test(loose.toString()));
        assertTrue(!under.test(dir.resolve("worktree-other/a").toString()), "a sibling with the same prefix");
        assertTrue(McpBridge.under(null).test(loose.toString()));
    }
}
