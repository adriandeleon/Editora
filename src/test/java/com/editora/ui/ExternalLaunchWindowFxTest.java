package com.editora.ui;

import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.config.Project;
import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A file-manager launch handed to a running Editora gets a <b>window of its own</b>, and does not take over
 * the one already in use.
 *
 * <p>Before the single-instance handoff, such a click started its own process and therefore its own window.
 * The handoff was meant to stop duplicating the <em>process</em>, not to change what the click does — but it
 * landed the file as a tab in whatever window was in front, taking over work in progress and, for the "Expert
 * Mode" launcher entry, restyling that window's chrome too.
 *
 * <p>The exception pinned here is just as important: if the file is <em>already</em> open, the window holding
 * it is reused rather than a second one opened. Two independent buffers over one file loses edits — save one
 * and the other is silently stale — and re-clicking a file you already have open is an ordinary thing to do.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ExternalLaunchWindowFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aForwardedLaunchOpensItsOwnWindowInsteadOfTakingOverTheCurrentOne() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        Path working = Files.writeString(dir.resolve("working-on.txt"), "in progress\n");
        Path clicked = Files.writeString(dir.resolve("clicked.txt"), "from the file manager\n");

        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(working, 0, 0)), true, c -> {});
        try {
            assertEquals(1, windowCount(fx), "precondition: one window");

            deliver(fx, clicked);

            assertEquals(2, windowCount(fx), "the launch should have opened a window of its own");
            assertTrue(hasFileOpen(fx, clicked), "the clicked file should be open somewhere");
        } finally {
            fx.dispose();
        }
    }

    @Test
    void relaunchingAFileThatIsAlreadyOpenReusesItsWindowRatherThanDuplicatingTheBuffer() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        Path clicked = Files.writeString(dir.resolve("clicked.txt"), "from the file manager\n");

        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(clicked, 0, 0)), true, c -> {});
        try {
            assertEquals(1, windowCount(fx));
            assertTrue(hasFileOpen(fx, clicked), "precondition: the file is already open");

            deliver(fx, clicked);

            assertEquals(1, windowCount(fx), "a file already open must not get a second window and buffer");
        } finally {
            fx.dispose();
        }
    }

    @Test
    void aForwardedNewFileAndAForwardedDiffEachOpenInAWindowOfThisEditor() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        Path working = Files.writeString(dir.resolve("working-on.txt"), "in progress\n");
        Path left = Files.writeString(dir.resolve("left.txt"), "one\n");
        Path right = Files.writeString(dir.resolve("right.txt"), "two\n");

        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(working, 0, 0)), true, c -> {});
        try {
            assertEquals(1, windowCount(fx), "precondition: one window");

            // editora --new-file=notes.md, handed over: a new buffer of that name, in a window of its own.
            FxTestSupport.runOnFx(
                    () -> fx.windowManager.openExternalLaunchInNewWindow(List.of(), false, false, false, "notes.md"));
            assertEquals(2, windowCount(fx), "the new buffer has a window");
            assertTrue(
                    FxTestSupport.callOnFx(() -> {
                        MainController c = lastController(fx);
                        EditorBuffer buffer = c.activeBuffer();
                        return buffer != null && "notes.md".equals(buffer.getTitle()) && buffer.getPath() == null;
                    }),
                    "a new, unsaved buffer called notes.md is in front");

            // editora --diff-ui left right, handed over: the diff, in a window of its own.
            FxTestSupport.runOnFx(
                    () -> fx.windowManager.openExternalDiffUi(new WindowManager.DiffUiRequest(left, right)));
            assertEquals(3, windowCount(fx), "the diff has a window");
            assertTrue(
                    FxTestSupport.callOnFx(() -> lastController(fx).chrome.diffUiActive()),
                    "and that window is the diff's");
            assertTrue(hasFileOpen(fx, working), "the window in use still has its file");
        } finally {
            fx.dispose();
        }
    }

    /**
     * {@code editora src/App.java} from a terminal in a project that is open: the file joins that project's window,
     * as {@code code FILE} and {@code idea FILE} do, instead of a "No Project" window that asks to trust the folder
     * again (the r/java review, 2026-11-28). A file outside it still gets a window of its own.
     */
    @Test
    void aForwardedFileInsideAnOpenProjectJoinsThatProjectsWindow() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        Path root = Files.createDirectories(dir.resolve("proj"));
        Path inside =
                Files.writeString(Files.createDirectories(root.resolve("src")).resolve("App.java"), "class App {}\n");
        Path outside = Files.writeString(dir.resolve("elsewhere.txt"), "x\n");

        FxWindowFixture fx = FxWindowFixture.create(dir, false, false, false, List.of(), true, c -> {});
        try {
            Project project = fx.shared.projects().createOrGet("proj", root);
            FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(project));
            FxTestSupport.drainFx();
            int before = windowCount(fx);

            deliver(fx, inside);
            FxTestSupport.drainFx();

            assertEquals(before, windowCount(fx), "no new window for a file of an open project");
            assertTrue(
                    FxTestSupport.callOnFx(() -> controllerFor(fx, project.id()).hasFileOpen(inside)),
                    "the file is open in the project's window");

            deliver(fx, outside);
            assertEquals(before + 1, windowCount(fx), "a file outside every project still gets its own window");
        } finally {
            fx.dispose();
        }
    }

    /** {@code editora --wait FILE}: answered when the tab is closed, not before, and no empty window is left. */
    @Test
    void aWaitEndsWhenItsFileIsClosedAndItsEmptyWindowGoes() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        Path working = Files.writeString(dir.resolve("working-on.txt"), "in progress\n");
        Path message = Files.writeString(dir.resolve("COMMIT_EDITMSG"), "\n");
        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(working, 0, 0)), true, c -> {});
        try {
            List<Boolean> answers = new CopyOnWriteArrayList<>();
            List<MainController.OpenTarget> files = List.of(new MainController.OpenTarget(message, 0, 0));
            FxTestSupport.runOnFx(() -> {
                fx.windowManager.whenClosed(files, answers::add);
                fx.windowManager.openExternalLaunchInNewWindow(files, false, false, false);
            });
            FxTestSupport.drainFx();
            assertTrue(hasFileOpen(fx, message));
            assertEquals(List.of(), answers, "the file is open: the terminal waits");

            FxTestSupport.runOnFx(() -> {
                MainController c = lastController(fx);
                c.editorArea.remove(c.tabForPath(message));
            });
            await(() -> !answers.isEmpty() && windowCount(fx) == 1, "the answer, and the empty window gone");
            assertEquals(List.of(true), answers);
            assertTrue(hasFileOpen(fx, working), "the window in use stays");
        } finally {
            fx.dispose();
        }
    }

    @Test
    void aQuitAnswersWhoeverStillWaits() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        Path file = Files.writeString(dir.resolve("a.txt"), "x\n");
        List<Boolean> answers = new CopyOnWriteArrayList<>();
        List<MainController.OpenTarget> files = List.of(new MainController.OpenTarget(file, 0, 0));
        FxWindowFixture fx = FxWindowFixture.create(dir, false, false, false, files, true, c -> {});
        try {
            FxTestSupport.runOnFx(() -> fx.windowManager.whenClosed(files, answers::add));
            FxTestSupport.drainFx();
            assertEquals(List.of(), answers);
            FxTestSupport.runOnFx(fx.windowManager.launchWaits::releaseAll);
            assertEquals(List.of(true), answers);
        } finally {
            fx.dispose();
        }
    }

    /** {@code git diff | editora -}: text to edit, unsaved, so closing it asks. */
    @Test
    void pipedTextOpensAsAnUnsavedBufferAndARunningCommandAsALog() throws Exception {
        Path dir = Files.createTempDirectory("editora-external-window");
        FxWindowFixture fx = FxWindowFixture.create(dir, false, false, false, List.of(), true, c -> {});
        try {
            List<Boolean> answers = new CopyOnWriteArrayList<>();
            FxTestSupport.runOnFx(
                    () -> fx.windowManager.openExternalInput(new PipedInput("one\ntwo\n", null), false, answers::add));
            assertEquals(List.of(true), answers, "all of it was read: the command is over");
            assertTrue(FxTestSupport.callOnFx(() -> {
                EditorBuffer b = lastController(fx).activeBuffer();
                return b.isDirty() && b.getPath() == null && "one\ntwo\n".equals(b.getContent());
            }));

            PipedOutputStream command = new PipedOutputStream();
            PipedInputStream output = new PipedInputStream(command);
            command.write("first\n".getBytes(StandardCharsets.UTF_8));
            command.flush();
            List<Boolean> followed = new CopyOnWriteArrayList<>();
            FxTestSupport.runOnFx(
                    () -> fx.windowManager.openExternalInput(new PipedInput(null, output), false, followed::add));
            EditorBuffer log = FxTestSupport.callOnFx(() -> lastController(fx).activeBuffer());
            await(() -> FxTestSupport.callOnFx(() -> log.getContent().contains("first")), "the first line");
            assertTrue(FxTestSupport.callOnFx(() -> log.isLog() && log.isReadOnly()));
            assertEquals(List.of(), followed, "the command is still running");
            command.write("last\n".getBytes(StandardCharsets.UTF_8));
            command.close();
            await(() -> !followed.isEmpty(), "the end of the input");
            assertEquals(List.of(true), followed);
            assertTrue(FxTestSupport.callOnFx(() -> log.getContent().contains("last")));

            // Closed while the command runs: answered, over a connection the closing tab has not dropped.
            AtomicBoolean closed = new AtomicBoolean();
            PipedInputStream running = new PipedInputStream(new PipedOutputStream()) {
                @Override
                public void close() throws IOException {
                    closed.set(true);
                    super.close();
                }
            };
            List<Boolean> connected = new CopyOnWriteArrayList<>();
            FxTestSupport.runOnFx(() -> {
                fx.windowManager.openExternalInput(
                        new PipedInput(null, running), false, ok -> connected.add(ok && !closed.get()));
            });
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(() -> {
                MainController c = lastController(fx);
                c.editorArea.remove(c.tabForBuffer(c.activeBuffer()));
            });
            await(() -> !connected.isEmpty(), "the answer to a closed tab");
            assertEquals(List.of(true), connected);
        } finally {
            fx.dispose();
        }
    }

    private static void await(Callable<Boolean> condition, String what) throws InterruptedException {
        Await.until(
                () -> {
                    try {
                        return condition.call();
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                },
                what);
    }

    private static MainController controllerFor(FxWindowFixture fx, String key) {
        List<?> windows = FxTestSupport.field(fx.windowManager, "windows");
        for (Object h : windows) {
            if (key.equals(FxTestSupport.call(h, "key", new Class<?>[] {}))) {
                return FxTestSupport.field(h, "controller");
            }
        }
        throw new AssertionError("no window " + key);
    }

    private static MainController lastController(FxWindowFixture fx) {
        List<?> windows = FxTestSupport.field(fx.windowManager, "windows");
        return FxTestSupport.field(windows.get(windows.size() - 1), "controller");
    }

    /** Applies an external launch the way {@code App.openForwardedLaunch} does. */
    private static void deliver(FxWindowFixture fx, Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openExternalLaunchInNewWindow(
                List.of(new MainController.OpenTarget(file, 0, 0)), false, true, false));
    }

    private static int windowCount(FxWindowFixture fx) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<?> windows = FxTestSupport.field(fx.windowManager, "windows");
            return windows.size();
        });
    }

    private static boolean hasFileOpen(FxWindowFixture fx, Path file) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<?> windows = FxTestSupport.field(fx.windowManager, "windows");
            for (Object holder : windows) {
                MainController c = FxTestSupport.field(holder, "controller");
                if (c != null && c.hasFileOpen(file)) {
                    return true;
                }
            }
            return false;
        });
    }
}
