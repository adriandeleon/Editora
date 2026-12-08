package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import com.editora.collab.Invite;
import com.editora.command.CommandRegistry;
import com.editora.config.CollabKeyStore;
import com.editora.vfs.SshIdentities;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live Collab's dialogs, answered as a person would through {@link Dialogs#answerWith}: Join (the link from the
 * clipboard, the name from Settings, the key chosen there; a bad link, no name, Cancel), the host's Admit prompt (as a
 * viewer, remembered — then let in without asking; refused), and a key file's passphrase (typed, cancelled, three
 * tries at most).
 */
@Tag("fx")
class CollabDialogsFxTest {

    @TempDir
    Path root;

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
        Files.writeString(root.resolve("notes.md"), "# notes\n");
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        Dialogs.answerWith(null);
        CollabCoordinator.admitForTest = null;
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    // ---- helpers ----------------------------------------------------------------------------------------------------

    private static SshIdentities.Identity identity(String comment) throws Exception {
        return new SshIdentities.Identity(
                KeyPairGenerator.getInstance("Ed25519", new org.bouncycastle.jce.provider.BouncyCastleProvider())
                        .generateKeyPair()
                        .getPublic(),
                comment,
                SshIdentities.Source.AGENT,
                null);
    }

    /** The {@code n}-th node of {@code type} in {@code root}, depth first. */
    private static <T extends Node> T nth(Node root, Class<T> type, int n) {
        List<T> found = new java.util.ArrayList<>();
        collect(root, type, found);
        return found.get(n);
    }

    private static <T extends Node> void collect(Node node, Class<T> type, List<T> out) {
        if (type.isInstance(node)) {
            out.add(type.cast(node));
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, type, out);
            }
        }
    }

    private @Nullable Object askJoin(List<SshIdentities.Identity> keys) throws Exception {
        return FxTestSupport.callOnFx(
                () -> FxTestSupport.call(fx.controller.collab, "askJoin", new Class<?>[] {List.class}, keys));
    }

    /** The status line's text; on the FX thread. */
    private String statusHere() throws Exception {
        Object bar = FxTestSupport.field(fx.controller, "statusBar");
        javafx.scene.control.Labeled echo = FxTestSupport.field(bar, "echo");
        return echo.getText();
    }

    private String status() throws Exception {
        return FxTestSupport.callOnFx(this::statusHere);
    }

    private static final String LINK =
            new Invite("192.0.2.4", 4000, "a".repeat(64), "AbCdEfGhIjKlMnOpQrStUv", "Hana").toLink();

    // ---- Join -------------------------------------------------------------------------------------------------------

    @Test
    void joinTakesTheLinkFromTheClipboardTheNameAndKeyFromSettings() throws Exception {
        SshIdentities.Identity work = identity("work");
        SshIdentities.Identity home = identity("home");
        assertFalse(work.fingerprint().equals(home.fingerprint()), "two keys: " + work.fingerprint());
        FxTestSupport.runOnFx(() -> {
            fx.controller.config.getSettings().setCollabName("Ana");
            fx.controller.config.getSettings().setCollabKey(home.fingerprint());
            ClipboardContent c = new ClipboardContent();
            c.putString("  " + LINK + "\n");
            Clipboard.getSystemClipboard().setContent(c);
        });
        String[] seen = new String[2];
        Object[] key = new Object[1];
        Dialogs.answerWith(asked -> {
            Node content = asked.dialog().getDialogPane().getContent();
            seen[0] = nth(content, TextField.class, 0).getText();
            seen[1] = nth(content, TextField.class, 1).getText();
            key[0] = nth(content, ComboBox.class, 0).getValue();
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        Object request = askJoin(List.of(work, home));
        assertEquals(LINK, seen[0], "the invitation on the clipboard, filled in");
        assertEquals("Ana", seen[1], "the name from Settings → Live Collab");
        assertEquals(home, key[0], "the key chosen in Settings, not the first one");
        assertTrue(request instanceof CollabCoordinator.JoinRequest);
        CollabCoordinator.JoinRequest r = (CollabCoordinator.JoinRequest) request;
        assertEquals(Invite.parse(LINK), r.invite());
        assertEquals("Ana", r.name());
        assertEquals(home, r.key());
    }

    /** COLLAB-14: in a narrow Join dialog the labels stay whole (they were cut to "Invit…" and "Your…"). */
    @Test
    void joinsLabelsStayWholeInANarrowDialog() throws Exception {
        SshIdentities.Identity work = identity("a-rather-long-key-comment@workstation.example.com");
        List<String> cut = new java.util.ArrayList<>();
        Dialogs.answerWith(asked -> {
            javafx.scene.control.DialogPane pane = asked.dialog().getDialogPane();
            pane.applyCss();
            pane.resize(360, pane.prefHeight(360));
            pane.layout();
            List<javafx.scene.control.Label> labels = new java.util.ArrayList<>();
            collect(pane.getContent(), javafx.scene.control.Label.class, labels);
            for (javafx.scene.control.Label l : labels) {
                if (l.getWidth() + 0.5 < l.prefWidth(-1)) {
                    cut.add(l.getText() + " " + l.getWidth() + " < " + l.prefWidth(-1));
                }
            }
            return asked.answer(ButtonBar.ButtonData.CANCEL_CLOSE);
        });
        askJoin(List.of(work));
        assertTrue(cut.isEmpty(), "cut labels: " + cut);
    }

    @Test
    void joinRefusesABadLinkAMissingNameAndCancel() throws Exception {
        SshIdentities.Identity work = identity("work");
        FxTestSupport.runOnFx(() -> fx.controller.config.getSettings().setCollabName("Ana"));

        Dialogs.answerWith(asked -> {
            nth(asked.dialog().getDialogPane().getContent(), TextField.class, 0).setText("https://example.com/x");
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        assertNull(askJoin(List.of(work)));
        assertEquals(tr("collab.join.badLink"), status());

        Dialogs.answerWith(asked -> {
            Node content = asked.dialog().getDialogPane().getContent();
            nth(content, TextField.class, 0).setText(LINK);
            nth(content, TextField.class, 1).setText("   ");
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        assertNull(askJoin(List.of(work)));
        assertEquals(tr("collab.join.incomplete"), status());

        Dialogs.answerWith(asked -> asked.answer(ButtonBar.ButtonData.CANCEL_CLOSE));
        assertNull(askJoin(List.of(work)), "Cancel joins nothing");
    }

    // ---- Admit ------------------------------------------------------------------------------------------------------

    private Invite share() throws Exception {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        assertNotNull(h);
        return FxTestSupport.callOnFx(() -> h.session().invite("127.0.0.1"));
    }

    @Test
    void theHostLetsAGuestInAsAViewerRemembersTheKeyAndThenAsksNoMore() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        String[] header = new String[1];
        String[] fingerprint = new String[1];
        Dialogs.answerWith(a -> {
            asked.incrementAndGet();
            header[0] = a.header();
            // COLLAB-14: the fingerprint is shown whole, in a field the host can select and copy.
            List<TextField> fields = new java.util.ArrayList<>();
            collect(a.dialog().getDialogPane().getContent(), TextField.class, fields);
            fingerprint[0] = fields.stream()
                    .filter(f -> !f.isEditable())
                    .map(TextField::getText)
                    .findFirst()
                    .orElse(null);
            nth(a.dialog().getDialogPane().getContent(), CheckBox.class, 0).setSelected(true); // remember
            return a.answer(tr("collab.admit.viewer"));
        });
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        Invite first = share();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(first, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "Ana is let in");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        assertTrue(FxTestSupport.callOnFx(() -> j.share().isViewer()), "as a viewer, as answered");
        assertEquals(1, asked.get());
        assertEquals(tr("collab.admit.header", "Ana"), header[0]);
        assertNotNull(fingerprint[0], "the key's fingerprint, in a read-only field");
        assertTrue(fingerprint[0].startsWith("SHA256:"), fingerprint[0]);
        CollabKeyStore store = FxTestSupport.callOnFx(() -> fx.controller.config.getCollabKeyStore());
        assertEquals(1, store.keys.size());
        CollabKeyStore.Key remembered = store.keys.values().iterator().next();
        assertTrue(remembered.remembered, "remembered, as ticked");
        assertTrue(remembered.viewer);

        // Ana comes again with a new invitation and the same key: let in as before, without asking.
        FxTestSupport.runOnFx(() -> fx.controller.collab.leave(j));
        Invite second = FxTestSupport.callOnFx(
                () -> fx.controller.collab.projectHosting().session().invite("127.0.0.1"));
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(second, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "Ana is let in again");
        assertEquals(1, asked.get(), "a remembered key is not asked about");
        CollabJoined again =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        assertTrue(FxTestSupport.callOnFx(() -> again.share().isViewer()));
    }

    @Test
    void anAdmitPromptWithdrawnBeforeItIsAnsweredRecordsNothing() throws Exception {
        // COLLAB-8: when the guest's wait ran out, the prompt stayed, and Let In afterwards remembered the key.
        Dialogs.answerWith(a -> {
            nth(a.dialog().getDialogPane().getContent(), CheckBox.class, 0).setSelected(true); // remember
            return a.answer(tr("collab.admit.editor"));
        });
        java.util.concurrent.CompletableFuture<?> answer = FxTestSupport.callOnFx(() -> {
            com.editora.collab.net.HostSession.Admitter admitter = (com.editora.collab.net.HostSession.Admitter)
                    FxTestSupport.call(fx.controller.collab, "admitter", new Class<?>[0]);
            var f = admitter.ask(new com.editora.collab.net.HostSession.Request("Ana", "SHA256:late", "key"));
            f.cancel(false); // the server gave up waiting, before the host's click lands
            return f;
        });
        FxTestSupport.runOnFx(() -> {}); // the click lands on a later pulse
        FxTestSupport.runOnFx(() -> {});
        assertTrue(answer.isCancelled());
        CollabKeyStore store = FxTestSupport.callOnFx(() -> fx.controller.config.getCollabKeyStore());
        assertTrue(store.keys.isEmpty(), "a late Let In records no key: " + store.keys.keySet());
    }

    @Test
    void aRefusedGuestIsToldAndNotLetIn() throws Exception {
        Dialogs.answerWith(a -> a.answer(tr("collab.admit.refuse")));
        Invite invite = share();
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Mallory", key));
        OnFx.until(() -> statusHere().startsWith(tr("collab.join.refused.host")), "Mallory is told");
        assertTrue(FxTestSupport.callOnFx(() -> fx.controller.collab.joins().isEmpty()));
        CollabKeyStore store = FxTestSupport.callOnFx(() -> fx.controller.config.getCollabKeyStore());
        assertTrue(store.keys.isEmpty(), "a refused key is not kept");
    }

    // ---- a key file's passphrase -----------------------------------------------------------------------------------

    private @Nullable Object askPassphrase(int attempt) throws Exception {
        // Asked from the joining thread, as the signer does; the dialog is put up on the FX thread.
        return FxTestSupport.call(
                fx.controller.collab,
                "askPassphrase",
                new Class<?>[] {Path.class, int.class},
                root.resolve("id_ed25519"),
                attempt);
    }

    @Test
    void aKeyFilesPassphraseIsAskedForAtMostThreeTimes() throws Exception {
        String[] header = new String[1];
        Dialogs.answerWith(a -> {
            header[0] = a.header();
            nth(a.dialog().getDialogPane().getContent(), PasswordField.class, 0).setText("s3cret");
            return a.answer(ButtonBar.ButtonData.OK_DONE);
        });
        assertEquals("s3cret", askPassphrase(0));
        assertEquals(tr("collab.passphrase.header", "id_ed25519"), header[0]);

        Dialogs.answerWith(a -> a.answer(ButtonBar.ButtonData.CANCEL_CLOSE));
        assertNull(askPassphrase(1), "cancelled");

        AtomicInteger asked = new AtomicInteger();
        Dialogs.answerWith(a -> {
            asked.incrementAndGet();
            return a.answer(ButtonBar.ButtonData.OK_DONE);
        });
        assertNull(askPassphrase(3), "a fourth try is not asked for");
        assertEquals(0, asked.get());
        assertFalse(header[0].isEmpty());
    }
}
