package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import javafx.scene.input.Clipboard;

import com.editora.collab.Invite;
import com.editora.collab.net.HostSession;
import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Live Collab commands from the palette: with nothing shared they say so and do nothing; Share shares the active
 * file alone; Copy Invitation copies a fresh, different link each time; Remove disconnects a guest; Stop ends what
 * the active file is in, and with the joined copy in front, leaves.
 */
@Tag("fx")
class CollabCommandsFxTest {

    @TempDir
    Path root;

    private FxWindowFixture fx;
    private CommandRegistry registry;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
        System.setProperty("editora.collab.address", "127.0.0.1");
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        Files.writeString(root.resolve("notes.md"), "# notes\n");
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
        registry = FxTestSupport.field(fx.controller, "registry");
    }

    @AfterEach
    void tearDown() throws Exception {
        Confirm.answerWith(null);
        CollabCoordinator.admitForTest = null;
        System.clearProperty("editora.collab.bind");
        System.clearProperty("editora.collab.address");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> registry.run(command));
    }

    private String clipboard() throws Exception {
        return FxTestSupport.callOnFx(() -> Clipboard.getSystemClipboard().getString());
    }

    @Test
    void withNothingSharedTheCommandsDoNothing() throws Exception {
        for (String command : new String[] {"collab.copyInvite", "collab.stop", "tool.collaboration"}) {
            run(command);
        }
        assertTrue(FxTestSupport.callOnFx(() -> fx.controller.collab.hostings().isEmpty()));
        assertTrue(FxTestSupport.callOnFx(() -> fx.controller.collab.joins().isEmpty()));
    }

    @Test
    void shareCopyRemoveAndStopAFileAlone() throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(root.resolve("notes.md")));
        OnFx.until(
                () -> fx.controller.activeBuffer() != null
                        && root.resolve("notes.md")
                                .equals(fx.controller.activeBuffer().getPath()),
                "notes.md in front");
        EditorBuffer notes = FxTestSupport.callOnFx(() -> fx.controller.activeBuffer());

        run("collab.share");
        CollabHosting h =
                FxTestSupport.callOnFx(() -> fx.controller.collab.hostings().getFirst());
        assertNull(FxTestSupport.callOnFx(h::root), "the file alone, not the project");
        String first = clipboard();
        assertTrue(first.startsWith("editora://collab/join?"), first);
        run("collab.copyInvite");
        String second = clipboard();
        assertNotEquals(first, second, "a fresh invitation: each is good once");
        run("collab.share"); // already shared: another invitation, not a second session
        assertEquals(1, (int)
                FxTestSupport.callOnFx(() -> fx.controller.collab.hostings().size()));

        // Ana joins, and the host removes her.
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        Invite invite = Invite.parse(clipboard());
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> h.share().people().size() == 2, "Ana is in");
        FxTestSupport.runOnFx(() -> fx.controller.collab.panel().refresh());
        // COLLAB-9: Remove cannot be undone, so it asks first; Cancel keeps her.
        java.util.List<Confirm.Question> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> fx.controller.collab.remove(h, "Ana"));
        assertEquals(java.util.List.of(CollabCoordinator.removeQuestion("Ana")), asked, "asked before removing");
        assertEquals(2, (int) FxTestSupport.callOnFx(() -> h.share().people().size()), "Cancel: Ana stays");
        assertEquals(
                1, (int) FxTestSupport.callOnFx(() -> h.session().participants().size()));
        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> fx.controller.collab.remove(h, "Ana"));
        OnFx.until(() -> h.share().people().size() == 1, "Ana is out");

        // Stop with the shared file in front ends its session. Ana's copy ends on later FX tasks, which can move the
        // selection: wait for it, then bring the file to front and stop in one task, so nothing runs in between.
        OnFx.until(() -> fx.controller.collab.joins().stream().allMatch(CollabJoined::isEnded), "Ana's copy has ended");
        String[] front = new String[1];
        FxTestSupport.runOnFx(() -> {
            fx.controller.editorArea.select(fx.controller.tabFor(notes));
            EditorBuffer active = fx.controller.activeBuffer();
            front[0] = active == null ? "none" : active.title() + (active == notes ? " (notes.md)" : " (not notes.md)");
            registry.run("collab.stop");
        });
        // CI once found the session still running: say what Stop saw in front and what it did instead.
        String why = FxTestSupport.callOnFx(() -> "in front: " + front[0]
                + "; joins: "
                + fx.controller.collab.joins().stream()
                        .map(j -> j.isEnded() ? "ended" : "live")
                        .toList()
                + "; hostings: " + fx.controller.collab.hostings().size());
        assertTrue(FxTestSupport.callOnFx(h::isStopped), () -> why + "; status: " + lastStatus());
        assertFalse(FxTestSupport.callOnFx(() -> fx.controller.collab.hostings().contains(h)));
    }

    private String lastStatus() {
        try {
            return SaveDecisionsFxTest.lastMessage(fx);
        } catch (Exception e) {
            return "(unread: " + e + ")";
        }
    }

    @Test
    void stopWithAJoinedCopyInFrontLeavesThatSession() throws Exception {
        run("collab.shareProject");
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        assertNotNull(h);
        run("tool.collaboration"); // toggles the tool window: something is shared now
        Invite invite = Invite.parse(clipboard());
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        FxTestSupport.runOnFx(() -> j.open("notes.md", true));
        OnFx.until(() -> j.copyOf("notes.md") != null && j.copyOf("notes.md").isEditable(), "the copy");
        OnFx.until(() -> fx.controller.activeBuffer() == j.copyOf("notes.md"), "the copy in front");
        run("collab.stop");
        OnFx.until(j::isEnded, "the guest left");
        assertFalse(FxTestSupport.callOnFx(h::isStopped), "the host's share goes on");
        assertTrue(FxTestSupport.callOnFx(() -> fx.controller.collab.joins().isEmpty()));
    }
}
