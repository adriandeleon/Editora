package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.Label;

import com.editora.collab.Invite;
import com.editora.collab.SessionMessage;
import com.editora.collab.net.HostSession;
import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An AI agent editing a shared file through the host's Editora (the MCP {@code edit_buffer} path) takes part as a
 * participant of its own (adl's decision 6): the guest sees its text and its caret under "Claude Code · Host", the
 * participant list says it is the host's agent, and the tool window shows it without a Remove button.
 */
@Tag("fx")
class CollabAgentsFxTest {

    @TempDir
    Path root;

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        Files.writeString(root.resolve("README.md"), "# readme\n");
        FxTestSupport.runOnFx(() -> {
            fx.controller.config.getSettings().setCollabName("Host");
            FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root);
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        CollabCoordinator.admitForTest = null;
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    @Test
    void anAgentEditingThroughTheHostIsAParticipantOfItsOwn() throws Exception {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        Invite invite = FxTestSupport.callOnFx(() -> h.session().invite("127.0.0.1"));
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        FxTestSupport.runOnFx(() -> j.open("README.md", true));
        OnFx.until(() -> j.copyOf("README.md") != null && j.copyOf("README.md").isEditable(), "the copy");
        EditorBuffer copy = FxTestSupport.callOnFx(() -> j.copyOf("README.md"));

        // Claude Code edits the host's file over MCP, as edit_buffer does (off the FX thread).
        String error = fx.controller.editBuffer(
                root.resolve("README.md").toString(), "# readme", "# readme, by the agent", false, "Claude Code");
        assertNull(error, error);

        OnFx.until(() -> copy.getArea().getText().equals("# readme, by the agent\n"), "the agent's text reaches Ana");
        OnFx.until(
                () -> BufferCollab.of(copy) != null
                        && BufferCollab.of(copy).peers().containsKey("Claude Code · Host"),
                "Ana sees the agent's caret, under its own name");
        OnFx.until(
                () -> j.share().people().stream()
                        .anyMatch(w -> "Claude Code · Host".equals(w.name()) && "Host".equals(w.agentOf())),
                "the participant list says it is the host's agent");
        SessionMessage.Who agent = FxTestSupport.callOnFx(() -> j.share().people().stream()
                .filter(w -> w.agentOf() != null)
                .findFirst()
                .orElseThrow());
        assertEquals("README.md", agent.doc(), "in the file it edited");

        // The host's tool window lists it as an agent, with Follow and without Remove.
        CollabPanel panel = FxTestSupport.callOnFx(() -> fx.controller.collab.panel());
        FxTestSupport.runOnFx(panel::refresh);
        String role = tr("collab.panel.agent", "Host") + " · README.md";
        assertTrue(
                FxTestSupport.callOnFx(() -> panel.lookupAll(".collab-person-where").stream()
                        .anyMatch(n -> n instanceof Label l && role.equals(l.getText()))),
                "a row for the agent");
        long removes = FxTestSupport.callOnFx(() -> panel.lookupAll(".collab-remove").stream()
                .filter(n -> n instanceof javafx.scene.control.Button b
                        && tr("collab.panel.removeA11y", "Ana").equals(b.getAccessibleText()))
                .count());
        assertEquals(1, removes, "Remove for Ana only: an agent leaves with its owner");
    }
}
