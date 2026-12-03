package com.editora.ui;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import com.editora.collab.Handshake;
import com.editora.collab.Invite;
import com.editora.collab.net.CollabConnector;
import com.editora.collab.net.GuestSession;
import com.editora.collab.net.HostSession;
import com.editora.collab.net.KeySigner;
import com.editora.config.CollabKeyStore;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.i18n.Messages;
import com.editora.vfs.SshIdentities;
import org.jspecify.annotations.Nullable;

/**
 * Live collaboration over the network, for one window: Collaborate: Share (the active file, with an invitation link
 * copied to the clipboard), Join (a link, a name and one of the person's SSH keys), Copy Invitation, Stop, the host's
 * Admit prompt, and the status bar's session item. The sessions themselves are app-wide: a buffer shared or joined
 * in one window stays so wherever its tab goes.
 *
 * <p>The host listens on every interface ({@code -Deditora.collab.bind} narrows it) on a free port, and invites to
 * this machine's first site-local IPv4 address ({@code -Deditora.collab.address} overrides it — a VPN or Tailscale
 * address, say) until the settings page of the plan's step 3e exists.
 */
final class CollabCoordinator {

    private static final Logger LOG = Logger.getLogger(CollabCoordinator.class.getName());

    /** The network sessions, by buffer: a host's or a guest's. */
    private static final Map<EditorBuffer, HostSession> HOSTING = Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<EditorBuffer, GuestSession> JOINED = Collections.synchronizedMap(new WeakHashMap<>());

    /** Answers the Admit prompt in tests (null: ask the person). */
    static HostSession.@Nullable Admitter admitForTest;

    private final MainController mc;

    CollabCoordinator(MainController mc) {
        this.mc = mc;
    }

    /** The host session sharing {@code buffer}, if any (tests). */
    static @Nullable HostSession hosting(EditorBuffer buffer) {
        return HOSTING.get(buffer);
    }

    // ---- sharing -------------------------------------------------------------------------------------------------

    /** Collaborate: Share: shares the active file (once) and copies a fresh invitation for one guest. */
    void share() {
        EditorBuffer buffer = mc.activeBuffer();
        if (buffer == null) {
            mc.setStatus(Messages.tr("collab.mirror.noBuffer"));
            return;
        }
        HostSession session = HOSTING.get(buffer);
        if (session == null || session.isStopped()) {
            BufferCollab side = BufferCollab.of(buffer);
            if (side == null) {
                String reason = BufferCollab.cannotShare(buffer);
                if (reason != null) {
                    mc.setStatus(Messages.tr(reason));
                    return;
                }
                side = BufferCollab.host(buffer, docName(buffer), hostName(), System::currentTimeMillis);
            }
            if (side.hostEndpoint() == null) {
                mc.setStatus(Messages.tr("collab.mirror.isGuest"));
                return;
            }
            session = new HostSession(
                    side.hostEndpoint(),
                    side.hostEndpoint().self(),
                    Platform::runLater,
                    (key, algorithm, signature, data) ->
                            SshIdentities.verify(key, algorithm, signature, data) ? fingerprintOf(key) : null,
                    admitter(),
                    System::currentTimeMillis);
            try {
                session.listen(bindAddress(), 0);
            } catch (IOException | GeneralSecurityException e) {
                LOG.log(Level.WARNING, "Could not start sharing", e);
                mc.setStatus(Messages.tr("collab.share.failed", e.getMessage()));
                return;
            }
            HostSession started = session;
            HOSTING.put(buffer, started);
            started.onChange(this::refreshStatus);
            BufferCollab hostSide = side;
            hostSide.onEnded(() -> {
                started.stop();
                HOSTING.remove(buffer);
                refreshStatus();
            });
        }
        copyInvite(buffer, session);
        refreshStatus();
    }

    /** Collaborate: Copy Invitation: another invitation for one more guest to the active shared file. */
    void copyInvite() {
        EditorBuffer buffer = mc.activeBuffer();
        HostSession session = buffer == null ? null : HOSTING.get(buffer);
        if (buffer == null || session == null || session.isStopped()) {
            mc.setStatus(Messages.tr("collab.notSharing"));
            return;
        }
        copyInvite(buffer, session);
    }

    private void copyInvite(EditorBuffer buffer, HostSession session) {
        Invite invite = session.invite(inviteAddress());
        ClipboardContent content = new ClipboardContent();
        content.putString(invite.toLink());
        Clipboard.getSystemClipboard().setContent(content);
        mc.setStatus(Messages.tr("collab.share.copied", buffer.title(), invite.host() + ":" + invite.port()));
    }

    /** Collaborate: Stop: stops sharing the active file, or leaves the session it is a copy of. */
    void stop() {
        EditorBuffer buffer = mc.activeBuffer();
        BufferCollab side = buffer == null ? null : BufferCollab.of(buffer);
        if (buffer == null || side == null) {
            mc.setStatus(Messages.tr("collab.notSharing"));
            return;
        }
        HostSession session = HOSTING.remove(buffer);
        if (session != null) {
            session.stop();
        }
        GuestSession joined = JOINED.remove(buffer);
        if (joined != null) {
            joined.leave();
        }
        side.close();
        mc.setStatus(Messages.tr("collab.stopped", buffer.title()));
        refreshStatus();
    }

    /** The host's answer for a guest knocking: a remembered key at once, else the Admit prompt. */
    private HostSession.Admitter admitter() {
        return request -> {
            HostSession.Admitter test = admitForTest;
            if (test != null) {
                return test.ask(request);
            }
            CollabKeyStore keys = mc.config.getCollabKeyStore();
            CollabKeyStore.Key known = keys.get(request.fingerprint());
            if (known != null && known.remembered) {
                keys.admitted(request.fingerprint(), request.name(), known.viewer, true, System.currentTimeMillis());
                mc.config.saveCollabKeys();
                return CompletableFuture.completedFuture(
                        known.viewer ? HostSession.Answer.VIEWER : HostSession.Answer.EDITOR);
            }
            CompletableFuture<HostSession.Answer> answer = new CompletableFuture<>();
            ButtonType admit = new ButtonType(Messages.tr("collab.admit.editor"), ButtonBar.ButtonData.OK_DONE);
            ButtonType viewer = new ButtonType(Messages.tr("collab.admit.viewer"), ButtonBar.ButtonData.OTHER);
            ButtonType refuse = new ButtonType(Messages.tr("collab.admit.refuse"), ButtonBar.ButtonData.CANCEL_CLOSE);
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", admit, viewer, refuse);
            alert.initOwner(mc.stage);
            alert.setTitle(Messages.tr("collab.admit.title"));
            alert.setHeaderText(Messages.tr("collab.admit.header", request.name()));
            CheckBox remember = new CheckBox(Messages.tr("collab.admit.remember"));
            String seen = known == null
                    ? Messages.tr("collab.admit.newKey")
                    : Messages.tr("collab.admit.knownKey", known.name, known.admitted);
            alert.getDialogPane()
                    .setContent(new VBox(
                            8,
                            new Label(Messages.tr("collab.admit.key", request.fingerprint())),
                            new Label(seen),
                            remember));
            Dialogs.show(alert, chosen -> {
                HostSession.Answer a = chosen == admit
                        ? HostSession.Answer.EDITOR
                        : chosen == viewer ? HostSession.Answer.VIEWER : HostSession.Answer.REFUSE;
                if (a != HostSession.Answer.REFUSE) {
                    keys.admitted(
                            request.fingerprint(),
                            request.name(),
                            a == HostSession.Answer.VIEWER,
                            remember.isSelected(),
                            System.currentTimeMillis());
                    mc.config.saveCollabKeys();
                }
                answer.complete(a);
            });
            return answer;
        };
    }

    // ---- joining -------------------------------------------------------------------------------------------------

    /** What the Join dialog asked for. */
    record JoinRequest(Invite invite, String name, SshIdentities.Identity key) {}

    /** Collaborate: Join: asks for the invitation, a name and a key, then joins. */
    void join() {
        List<SshIdentities.Identity> keys = SshIdentities.available();
        if (keys.isEmpty()) {
            mc.setStatus(Messages.tr("collab.join.noKey"));
            return;
        }
        JoinRequest request = askJoin(keys);
        if (request != null) {
            joinWith(request);
        }
    }

    private @Nullable JoinRequest askJoin(List<SshIdentities.Identity> keys) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(mc.stage);
        dialog.setTitle(Messages.tr("collab.join.title"));
        ButtonType join = new ButtonType(Messages.tr("collab.join.button"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(join, ButtonType.CANCEL);
        TextField link = new TextField();
        String clip = Clipboard.getSystemClipboard().getString();
        if (clip != null && clip.strip().startsWith("editora://collab/")) {
            link.setText(clip.strip());
        }
        link.setPromptText("editora://collab/join?…");
        TextField name = new TextField(mc.config.getSettings().getAuthorName());
        ComboBox<SshIdentities.Identity> key = new ComboBox<>(FXCollections.observableArrayList(keys));
        key.getSelectionModel().selectFirst();
        key.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(SshIdentities.@Nullable Identity id) {
                return id == null ? "" : id.comment() + " — " + id.fingerprint();
            }

            @Override
            public SshIdentities.@Nullable Identity fromString(String s) {
                return null;
            }
        });
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.setPadding(new Insets(8));
        Label linkLabel = new Label(Messages.tr("collab.join.link"));
        Label nameLabel = new Label(Messages.tr("collab.join.name"));
        Label keyLabel = new Label(Messages.tr("collab.join.key"));
        linkLabel.setLabelFor(link);
        nameLabel.setLabelFor(name);
        keyLabel.setLabelFor(key);
        grid.addRow(0, linkLabel, link);
        grid.addRow(1, nameLabel, name);
        grid.addRow(2, keyLabel, key);
        link.setPrefColumnCount(40);
        dialog.getDialogPane().setContent(grid);
        Platform.runLater(link::requestFocus);
        if (Dialogs.showAndWait(dialog).orElse(ButtonType.CANCEL) != join) {
            return null;
        }
        try {
            Invite invite = Invite.parse(link.getText());
            SshIdentities.Identity chosen = key.getValue();
            if (chosen == null || name.getText().isBlank()) {
                mc.setStatus(Messages.tr("collab.join.incomplete"));
                return null;
            }
            return new JoinRequest(invite, name.getText().strip(), chosen);
        } catch (IllegalArgumentException e) {
            mc.setStatus(Messages.tr("collab.join.badLink"));
            return null;
        }
    }

    /** Joins with what the dialog asked for, off the FX thread; the copy opens as a tab of this window. */
    void joinWith(JoinRequest request) {
        joinWith(request.invite(), request.name(), signer(request.key()));
    }

    /** As {@link #joinWith(JoinRequest)}, with any signer (tests). */
    void joinWith(Invite invite, String name, KeySigner signer) {
        mc.setStatus(Messages.tr("collab.join.connecting", invite.hostName()));
        GuestSession session = new GuestSession(invite, name, signer, Platform::runLater);
        Thread.ofVirtual().name("collab-join").start(() -> {
            try {
                CollabConnector.Joined joined = session.join();
                Platform.runLater(() -> opened(session, joined));
            } catch (CollabConnector.Refused r) {
                Platform.runLater(() -> mc.setStatus(Messages.tr("collab.join.refused." + r.reason())));
            } catch (IOException e) {
                LOG.log(Level.INFO, "Could not join", e);
                Platform.runLater(() -> mc.setStatus(Messages.tr("collab.join.failed", e.getMessage())));
            }
        });
    }

    private void opened(GuestSession session, CollabConnector.Joined joined) {
        Handshake.Welcome w = joined.welcome();
        EditorBuffer copy = new EditorBuffer();
        mc.addBuffer(copy);
        copy.setDisplayName(Messages.tr("collab.join.tabTitle", w.doc(), joined.hostName()));
        BufferCollab side = BufferCollab.guest(copy, w.doc(), w.peer(), joined.link(), System::currentTimeMillis, true);
        boolean viewer = Handshake.VIEWER.equals(w.role());
        if (viewer) {
            copy.setViewMode(true, Messages.tr("collab.join.viewer", joined.hostName()));
        }
        JOINED.put(copy, session);
        side.onDisconnected(() -> {
            refreshStatus();
            if (side.guestEndpoint() != null) {
                session.reconnect(side.guestEndpoint(), state -> refreshStatus());
            }
        });
        side.onReconnected(this::refreshStatus);
        side.onEnded(() -> {
            session.leave();
            JOINED.remove(copy);
            if (!copy.isDisposed()) {
                mc.setStatus(Messages.tr("collab.join.ended", joined.hostName()));
            }
            refreshStatus();
        });
        mc.setStatus(
                Messages.tr(viewer ? "collab.join.joinedViewer" : "collab.join.joined", w.doc(), joined.hostName()));
        refreshStatus();
    }

    /** {@code id} as a signer: through the agent, or its key file (asking for the passphrase on the FX thread). */
    private KeySigner signer(SshIdentities.Identity id) {
        return new KeySigner() {
            @Override
            public String publicKey() {
                return id.openSsh();
            }

            @Override
            public Signed sign(byte[] data) throws IOException {
                SshIdentities.Signed s = SshIdentities.sign(id, data, (file, attempt) -> askPassphrase(file, attempt));
                return new Signed(s.algorithm(), s.signature());
            }
        };
    }

    /** Asks for a key file's passphrase on the FX thread, from the joining thread; null if cancelled. */
    private @Nullable String askPassphrase(Path file, int attempt) {
        if (attempt >= 3) {
            return null;
        }
        FutureTask<@Nullable String> ask = new FutureTask<>(() -> {
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.initOwner(mc.stage);
            dialog.setTitle(Messages.tr("collab.passphrase.title"));
            dialog.setHeaderText(
                    Messages.tr("collab.passphrase.header", file.getFileName().toString()));
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            PasswordField field = new PasswordField();
            dialog.getDialogPane().setContent(field);
            Platform.runLater(field::requestFocus);
            return Dialogs.showAndWait(dialog).orElse(ButtonType.CANCEL) == ButtonType.OK ? field.getText() : null;
        });
        Platform.runLater(ask);
        try {
            return ask.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.util.concurrent.ExecutionException e) {
            return null;
        }
    }

    // ---- status --------------------------------------------------------------------------------------------------

    /** Puts the active buffer's session, if any, in the status bar. */
    void refreshStatus() {
        if (mc.statusBar == null) {
            return;
        }
        EditorBuffer buffer = mc.activeBuffer();
        HostSession hosting = buffer == null ? null : HOSTING.get(buffer);
        BufferCollab side = buffer == null ? null : BufferCollab.of(buffer);
        if (hosting != null && !hosting.isStopped()) {
            long connected = hosting.participants().stream()
                    .filter(HostSession.Participant::connected)
                    .count();
            mc.statusBar.setCollab(
                    Messages.tr("collab.status.sharing", connected),
                    Messages.tr("collab.status.sharingTip"),
                    this::copyInvite);
        } else if (buffer != null && side != null && JOINED.containsKey(buffer) && side.guestEndpoint() != null) {
            boolean down = side.guestEndpoint().isDisconnected();
            mc.statusBar.setCollab(
                    Messages.tr(down ? "collab.status.reconnecting" : "collab.status.joined"),
                    Messages.tr("collab.status.joinedTip"),
                    null);
        } else {
            mc.statusBar.setCollab(null, null, null);
        }
    }

    // ---- where -----------------------------------------------------------------------------------------------

    private static String docName(EditorBuffer buffer) {
        Path p = buffer.getPath();
        return p != null && p.getFileName() != null ? p.getFileName().toString() : buffer.title();
    }

    private String hostName() {
        String name = mc.config.getSettings().getAuthorName();
        return name == null || name.isBlank() ? "Host" : name.strip();
    }

    private static @Nullable String fingerprintOf(String key) {
        try {
            return SshIdentities.fingerprint(key);
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return null;
        }
    }

    private static InetAddress bindAddress() throws IOException {
        String bind = System.getProperty("editora.collab.bind");
        return bind == null || bind.isBlank() ? InetAddress.getByName("0.0.0.0") : InetAddress.getByName(bind);
    }

    /** How guests reach this machine: the override, else the first site-local IPv4 address, else loopback. */
    static String inviteAddress() {
        String forced = System.getProperty("editora.collab.address");
        if (forced != null && !forced.isBlank()) {
            return forced.strip();
        }
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (SocketException e) {
            LOG.log(Level.FINE, "No network interfaces: " + e.getMessage());
        }
        return "127.0.0.1";
    }
}
