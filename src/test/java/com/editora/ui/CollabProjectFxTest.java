package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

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
        FxTestSupport.runOnFx(() -> fx.controller.collab.follow(null, null));
        assertFalse(FxTestSupport.callOnFx(() -> fx.controller.collab.following(j, h.hostName())));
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
