package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.Tab;

import com.editora.collab.Invite;
import com.editora.collab.SessionMessage;
import com.editora.collab.net.HostSession;
import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sharing a whole project over real TLS on the loopback interface, host and guest in one window: the guest sees the
 * host's folders without its secrets, opens files (the host opens them as background tabs), edits them, sees the
 * host's unsaved marker on its tab, saves through the host, follows the host from file to file, and loses a file
 * the host closes.
 */
@Tag("fx")
class CollabProjectFxTest {

    @TempDir
    Path root;

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        Files.writeString(root.resolve(".gitignore"), "build/\n");
        Files.writeString(root.resolve("README.md"), "# readme\n");
        Files.writeString(root.resolve(".env"), "TOKEN=secret\n");
        Files.createDirectories(root.resolve("src"));
        Files.writeString(root.resolve("src/Main.java"), "class Main {}\n");
        Files.createDirectories(root.resolve("build"));
        Files.writeString(root.resolve("build/out.txt"), "out\n");
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        CollabCoordinator.admitForTest = null;
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                CollabHosting h = fx.controller.collab.projectHosting();
                if (h != null) {
                    h.stop();
                }
            });
            fx.dispose();
        }
    }

    /** Shares the project and joins it as Ana: the guest's session in this window. */
    private CollabJoined shareAndJoin() throws Exception {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        assertNotNull(h, "sharing the project");
        Invite invite = FxTestSupport.callOnFx(() -> h.session().invite("127.0.0.1"));
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        OnFx.until(() -> j.folder("") != null, "the root is listed");
        return j;
    }

    private EditorBuffer opened(CollabJoined j, String doc) throws Exception {
        FxTestSupport.runOnFx(() -> j.open(doc, true));
        OnFx.until(() -> j.copyOf(doc) != null && j.copyOf(doc).isEditable(), doc + " arrived");
        return FxTestSupport.callOnFx(() -> j.copyOf(doc));
    }

    private @Nullable EditorBuffer hostBuffer(String rel) throws Exception {
        return FxTestSupport.callOnFx(() -> fx.controller.openBufferFor(root.resolve(rel)));
    }

    @Test
    void aGuestBrowsesOpensEditsAndSavesThroughTheHost() throws Exception {
        CollabJoined j = shareAndJoin();
        List<String> names = FxTestSupport.callOnFx(
                () -> j.folder("").stream().map(SessionMessage.Entry::name).toList());
        assertEquals(List.of("src", ".gitignore", "README.md"), names, "no .env, nothing ignored");

        EditorBuffer copy = opened(j, "src/Main.java");
        assertEquals(
                "class Main {}\n", FxTestSupport.callOnFx(() -> copy.getArea().getText()));
        EditorBuffer host = hostBuffer("src/Main.java");
        assertNotNull(host, "the host opened it, in a background tab");
        assertEquals("Main.java", FxTestSupport.callOnFx(copy::title));

        FxTestSupport.runOnFx(() -> copy.getArea().insertText(0, "// Ana\n"));
        OnFx.until(() -> host.getArea().getText().startsWith("// Ana\n"), "the guest's edit reaches the host");
        OnFx.until(() -> host.isDirty(), "the host's copy is unsaved");
        OnFx.until(() -> BufferCollab.of(copy).hostDirty(), "and the guest's tab says so");
        assertFalse(FxTestSupport.callOnFx(copy::isDirty), "the guest's copy itself is never unsaved");

        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.save(copy)); // Save on the guest's tab
        OnFx.until(() -> !host.isDirty(), "the host saved it");
        assertEquals("// Ana\nclass Main {}\n", Files.readString(root.resolve("src/Main.java")));
        OnFx.until(() -> !BufferCollab.of(copy).hostDirty(), "and the guest heard");
    }

    @Test
    void aFileThatIsNotSharedIsRefused() throws Exception {
        CollabJoined j = shareAndJoin();
        FxTestSupport.runOnFx(() -> j.share().open(".env"));
        FxTestSupport.runOnFx(() -> j.share().open("build/out.txt"));
        OnFx.until(() -> j.share().documents().isEmpty() && j.copyOf(".env") == null, "refused");
        assertEquals(null, hostBuffer(".env"), "the host never opened it");
        assertEquals(null, hostBuffer("build/out.txt"));
    }

    @Test
    void theHostClosingAFileEndsTheGuestsCopy() throws Exception {
        CollabJoined j = shareAndJoin();
        EditorBuffer copy = opened(j, "README.md");
        EditorBuffer host = hostBuffer("README.md");
        assertNotNull(host);
        FxTestSupport.runOnFx(() -> {
            BufferCollab side = BufferCollab.of(host);
            side.close(); // as closing the host's tab does
        });
        OnFx.until(() -> BufferCollab.of(copy) == null, "the guest's copy no longer follows the file");
        assertTrue(FxTestSupport.callOnFx(() -> j.share().documents().isEmpty()));
    }

    @Test
    void followingTheHostOpensTheFileTheyAreIn() throws Exception {
        CollabJoined j = shareAndJoin();
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        FxTestSupport.runOnFx(() -> fx.controller.collab.follow(j, h.hostName()));
        // The host goes to Main.java: its tab in front is where the others see the host.
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(root.resolve("src/Main.java")));
        OnFx.until(() -> j.copyOf("src/Main.java") != null, "the guest followed the host there");
        OnFx.until(() -> fx.controller.activeBuffer() == j.copyOf("src/Main.java"), "and has it in front");
        assertTrue(FxTestSupport.callOnFx(() -> fx.controller.collab.following(j, h.hostName())));
        // Its copy's tab coming to the front moves the host's focus off Main.java, which re-entered Follow while
        // the copy was being made and opened a second, orphaned copy beside it.
        assertEquals(
                1L,
                FxTestSupport.callOnFx(() -> fx.controller.editorArea.tabs().stream()
                        .map(MainController::bufferOf)
                        .filter(b -> b != null && b.getPath() == null && "Main.java".equals(b.title()))
                        .count()),
                "following the host opens one copy of the file, not two");
        FxTestSupport.runOnFx(() -> fx.controller.collab.follow(null, null));
        assertFalse(FxTestSupport.callOnFx(() -> fx.controller.collab.following(j, h.hostName())));
    }

    /** The host's tab on {@code rel} as {@code openTextBufferAsync} puts it up, with its read held: an empty shell. */
    private record Shell(EditorBuffer buffer, Tab tab) {}

    private Shell hostOpensWithTheReadHeld(String rel) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(root.resolve(rel)); // what openTextBufferAsync's shell is until the read lands
            b.setHeavyFile(true);
            b.setLoading(true);
            fx.controller.fileWorkflows.loadingBuffers.add(b);
            return new Shell(b, fx.controller.addBuffer(b, true, false));
        });
    }

    /** The guest asks for {@code doc}; its copy, made at once and filled when the host's answer comes. */
    private EditorBuffer guestAsksFor(CollabJoined j, String doc) throws Exception {
        EditorBuffer copy = FxTestSupport.callOnFx(() -> {
            j.open(doc, false);
            return j.copyOf(doc);
        });
        assertNotNull(copy, "the guest's copy is made when it asks");
        return copy;
    }

    /**
     * Waits until the host has dealt with the guest's request for a file whose tab is still {@code shell}: it is
     * waiting for the load to land, or (before the fix) refused the empty shell, which ends the guest's copy.
     */
    private void hostAnswersOrWaits(Shell shell, EditorBuffer copy) throws Exception {
        OnFx.until(
                () -> BufferCollab.of(copy) == null
                        || fx.controller.fileWorkflows.afterBufferLoad.containsKey(shell.buffer()),
                "the host has the guest's request");
    }

    /**
     * The race behind the flaky follow test: following the host to a file they just opened asks for it while the
     * host's tab is still the empty, read-only shell of an open whose read has not landed. The host used to refuse
     * it as read-only, ending the guest's copy (and the follow with nothing left to follow). It waits for the text.
     */
    @Test
    void aFileTheHostIsStillOpeningReachesTheGuestOnceItLands() throws Exception {
        CollabJoined j = shareAndJoin();
        Shell shell = hostOpensWithTheReadHeld("src/Main.java");
        EditorBuffer copy = guestAsksFor(j, "src/Main.java");
        hostAnswersOrWaits(shell, copy);
        assertNotNull(
                FxTestSupport.callOnFx(() -> BufferCollab.of(copy)),
                "a file the host is opening is not refused as read-only: the guest's copy waits");

        Path file = root.resolve("src/Main.java");
        FileWorkflowCoordinator.PreparedLoad load =
                fx.controller.fileWorkflows.prepareLoad(file, true).preparedFor(shell.buffer());
        FxTestSupport.runOnFx(() -> fx.controller.finishAsyncOpen(shell.tab(), shell.buffer(), load));
        OnFx.until(() -> copy.isEditable(), "the text reaches the guest once the host's read lands");
        assertEquals(
                "class Main {}\n", FxTestSupport.callOnFx(() -> copy.getArea().getText()));
        assertTrue(
                FxTestSupport.callOnFx(() -> BufferCollab.of(shell.buffer()) != null),
                "the host shares the tab it opened, not a second one");
    }

    /** A file whose open fails on the host while the guest waits for it is refused then, not left waiting. */
    @Test
    void aFileWhoseOpenFailsOnTheHostIsRefusedNotLeftWaiting() throws Exception {
        CollabJoined j = shareAndJoin();
        Shell shell = hostOpensWithTheReadHeld("README.md");
        EditorBuffer copy = guestAsksFor(j, "README.md");
        hostAnswersOrWaits(shell, copy);
        FxTestSupport.runOnFx(() -> fx.controller.failAsyncOpen(
                shell.tab(), shell.buffer(), root.resolve("README.md"), new java.io.IOException("unreadable")));
        OnFx.until(() -> BufferCollab.of(copy) == null, "the guest hears the file cannot be opened");
        assertTrue(FxTestSupport.callOnFx(() -> j.share().documents().isEmpty()));
    }

    @Test
    void theToolWindowShowsWhoIsWhereAndTheTabCarriesTheirDot() throws Exception {
        CollabJoined j = shareAndJoin();
        EditorBuffer copy = opened(j, "README.md");
        EditorBuffer host = hostBuffer("README.md");
        OnFx.until(
                () -> j.share().people().stream().anyMatch(w -> "README.md".equals(w.doc()) && !w.host()),
                "everyone sees Ana is in README.md");
        OnFx.until(() -> !BufferCollab.of(host).present().isEmpty(), "the host's tab has Ana's dot");
        CollabPanel panel = FxTestSupport.callOnFx(() -> fx.controller.collab.panel());
        FxTestSupport.runOnFx(panel::refresh);
        assertTrue(
                FxTestSupport.callOnFx(() -> panel.lookupAll(".collab-person").size()) >= 4,
                "the host's section and the guest's each list both people");
        assertNotNull(FxTestSupport.callOnFx(() -> panel.lookup(".collab-tree")), "the joined project's files");
        assertNotNull(copy);
    }

    @Test
    void closingTheWindowEndsWhatItSharesAndLeavesWhatItJoined() throws Exception {
        CollabJoined j = shareAndJoin();
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        int port = FxTestSupport.callOnFx(() -> h.session().port());
        FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll()); // what closing the window runs
        assertTrue(FxTestSupport.callOnFx(h::isStopped));
        OnFx.until(j::isEnded, "the guest's side is over");
        try (java.net.Socket s = new java.net.Socket()) {
            assertThrows(
                    java.io.IOException.class,
                    () -> s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 2_000),
                    "nothing listens any more");
        }
    }
}
