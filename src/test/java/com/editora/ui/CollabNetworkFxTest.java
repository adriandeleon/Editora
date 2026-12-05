package com.editora.ui;

import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Labeled;

import com.editora.collab.Invite;
import com.editora.collab.net.HostSession;
import com.editora.collab.net.KeySigner;
import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.vfs.SshIdentities;
import org.apache.sshd.common.signature.BuiltinSignatures;
import org.apache.sshd.common.signature.Signature;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live collaboration over real TLS on the loopback interface, through the window: Live Collab: Share on a buffer,
 * a guest joining with an invitation and a real SSH key (Ed25519, signed through the same code a key file signs
 * with), edits both ways, the status bar's item, the Admit prompt and its "remember this key", and Live Collab: Stop
 * ending the guest's session.
 */
@Tag("fx")
class CollabNetworkFxTest {

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
    }

    @AfterEach
    void tearDown() throws Exception {
        CollabCoordinator.admitForTest = null;
        Dialogs.answerWith(null);
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            fx.dispose();
        }
    }

    /** A real SSH key, signing the way a key file does (MINA's signer), checked by the host's real verifier. */
    static final class Ed25519Key implements KeySigner {
        final KeyPair pair;

        Ed25519Key() throws Exception {
            pair = KeyPairGenerator.getInstance("Ed25519", new org.bouncycastle.jce.provider.BouncyCastleProvider())
                    .generateKeyPair();
        }

        @Override
        public String publicKey() {
            return SshIdentities.encode(pair.getPublic());
        }

        @Override
        public Signed sign(byte[] data) throws IOException {
            try {
                Signature s = BuiltinSignatures.ed25519.create();
                s.initSigner(null, pair.getPrivate());
                s.update(null, data);
                return new Signed("ssh-ed25519", s.sign(null));
            } catch (Exception e) {
                throw new IOException(e);
            }
        }
    }

    private EditorBuffer hostBuffer(String text) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, b, true);
            b.setContent(text);
            return b;
        });
    }

    /** The guest copy the join opened in this window: the shared buffer that is not {@code source}. */
    private @Nullable EditorBuffer copyOf(EditorBuffer source) {
        EditorArea area = FxTestSupport.field(fx.controller, "editorArea");
        for (var tab : area.tabs()) {
            if (tab.getUserData() instanceof EditorBuffer b && b != source && BufferCollab.of(b) != null) {
                return b;
            }
        }
        return null;
    }

    private String collabStatus() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StatusBar bar = fx.controller.statusBar;
            for (var node : bar.getChildren()) {
                if (node instanceof StatusSegment s
                        && s.isVisible()
                        && s.getStyleClass().contains("status-segment")) {
                    String t = ((Labeled) s).getText();
                    if (t != null && (t.startsWith("Shared") || t.startsWith("Joined") || t.startsWith("Reconnect"))) {
                        return t;
                    }
                }
            }
            return "";
        });
    }

    @Test
    void shareJoinEditBothWaysAndStop() throws Exception {
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        EditorBuffer source = hostBuffer("shared text\n");
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.share"));
        HostSession session = FxTestSupport.callOnFx(() -> CollabCoordinator.hosting(source));
        assertNotNull(session, "sharing started");
        assertEquals("Shared · 0", collabStatus());

        Invite invite = FxTestSupport.callOnFx(() -> session.invite("127.0.0.1"));
        Ed25519Key anasKey = new Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", anasKey));
        OnFx.until(() -> copyOf(source) != null, "the guest's copy opened");
        EditorBuffer copy = FxTestSupport.callOnFx(() -> copyOf(source));
        OnFx.until(() -> "shared text\n".equals(copy.getArea().getText()), "the copy has the text");
        OnFx.until(() -> copy.isEditable(), "and can be edited");

        FxTestSupport.runOnFx(() -> copy.getArea().insertText(0, "Ana: "));
        OnFx.until(() -> "Ana: shared text\n".equals(source.getArea().getText()), "the guest's edit reaches the host");
        FxTestSupport.runOnFx(() -> source.getArea().appendText("host: hi\n"));
        OnFx.until(() -> "Ana: shared text\nhost: hi\n".equals(copy.getArea().getText()), "and back");
        FxTestSupport.runOnFx(() -> {
            for (var tab : fx.controller.editorArea.tabs()) {
                if (tab.getUserData() == source) {
                    fx.controller.editorArea.select(tab); // back to the shared file (the copy opened in front)
                }
            }
            fx.controller.collab.refreshStatus();
        });
        assertEquals("Shared · 1", collabStatus(), "one guest connected");

        FxTestSupport.runOnFx(() -> registry.run("collab.stop")); // the active tab is the source
        OnFx.until(() -> BufferCollab.of(copy) == null, "stopping ends the guest's session");
        assertTrue(FxTestSupport.callOnFx(() -> BufferCollab.of(source) == null));
        assertEquals("", collabStatus());
    }

    @Test
    void theAdmitPromptLetsInAndRemembersTheKey() throws Exception {
        String[] asked = new String[1];
        Dialogs.answerWith(q -> {
            if (q.header() == null || !q.header().contains("Ana")) {
                return null;
            }
            asked[0] = q.content();
            for (var node : q.dialog().getDialogPane().lookupAll(".check-box")) {
                ((CheckBox) node).setSelected(true); // remember this key
            }
            return q.answer(ButtonBar.ButtonData.OK_DONE);
        });
        EditorBuffer source = hostBuffer("x\n");
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.share"));
        HostSession session = FxTestSupport.callOnFx(() -> CollabCoordinator.hosting(source));
        Ed25519Key key = new Ed25519Key();
        Invite invite = FxTestSupport.callOnFx(() -> session.invite("127.0.0.1"));
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> copyOf(source) != null, "let in through the prompt");
        String fingerprint = SshIdentities.fingerprint(key.publicKey());
        assertTrue(asked[0].contains(fingerprint), "the prompt shows the key's fingerprint: " + asked[0]);
        var known = FxTestSupport.callOnFx(
                () -> fx.controller.config.getCollabKeyStore().get(fingerprint));
        assertNotNull(known);
        assertTrue(known.remembered, "remembered, as asked");
        assertEquals(1, known.admitted);

        // Next time: no prompt for that key.
        Dialogs.answerWith(q -> {
            throw new AssertionError("asked again: " + q.header());
        });
        Invite again = FxTestSupport.callOnFx(() -> session.invite("127.0.0.1"));
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(again, "Ana", key));
        OnFx.until(
                () -> fx.controller.config.getCollabKeyStore().get(fingerprint).admitted == 2,
                "let in again without asking");
    }
}
