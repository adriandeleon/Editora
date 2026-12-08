package com.editora.ui;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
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
import javafx.geometry.Pos;
import javafx.scene.Node;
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
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.collab.Handshake;
import com.editora.collab.HostEndpoint;
import com.editora.collab.Invite;
import com.editora.collab.Selection;
import com.editora.collab.SessionMessage;
import com.editora.collab.net.CollabConnector;
import com.editora.collab.net.GuestSession;
import com.editora.collab.net.HostSession;
import com.editora.collab.net.KeySigner;
import com.editora.collab.net.KeyVerifier;
import com.editora.config.CollabKeyStore;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.i18n.Messages;
import com.editora.vfs.RemoteConnection;
import com.editora.vfs.SshIdentities;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Live collaboration over the network, for one window: Live Collab: Share Project (the project, browsed by guests),
 * Share (the active file alone), Join (a link, a name and one of the person's SSH keys), Copy Invitation, Stop, the
 * host's Admit prompt, the status bar's session item, the Live Collab tool window, and Follow.
 *
 * <p>The host listens on every interface ({@code -Deditora.collab.bind} narrows it) on a free port, and invites to
 * this machine's first site-local IPv4 address ({@code -Deditora.collab.address} overrides it — a VPN or Tailscale
 * address, say) until the settings page of the plan's step 3e exists.
 */
final class CollabCoordinator implements CollabPanel.Actions {

    private static final Logger LOG = Logger.getLogger(CollabCoordinator.class.getName());

    /** Shared buffers and guests' copies, by buffer, whichever window their tab is in now. */
    private static final Map<EditorBuffer, CollabHosting> HOSTED = Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<EditorBuffer, CollabJoined> COPIES = Collections.synchronizedMap(new WeakHashMap<>());

    /** Answers the Admit prompt in tests (null: ask the person). */
    static HostSession.@Nullable Admitter admitForTest;

    private final MainController mc;
    private final List<CollabHosting> hostings = new ArrayList<>();
    private final List<CollabJoined> joins = new ArrayList<>();
    private @Nullable CollabPanel panel;
    /** Who this window follows: a session ({@link CollabHosting} or {@link CollabJoined}) and a name in it. */
    private @Nullable Object followSession;

    private @Nullable String followPeer;
    private boolean followFilterInstalled;

    CollabCoordinator(MainController mc) {
        this.mc = mc;
    }

    static void hosted(EditorBuffer b, CollabHosting h) {
        HOSTED.put(b, h);
    }

    /** {@code b}'s language server changed what it answers: if it is shared, its guests hear. FX thread. */
    static void languageChanged(EditorBuffer b) {
        if (HOSTED.isEmpty() || !HOSTED.containsKey(b)) {
            return;
        }
        BufferCollab side = BufferCollab.of(b);
        HostEndpoint e = side == null ? null : side.hostEndpoint();
        if (e != null) {
            e.languageChanged();
        }
    }

    /**
     * Opens the shared file {@code path} names — a guest's copy, known to the language features by a made-up path —
     * at a 0-based line and column; false when it names none of this window's.
     */
    boolean openShared(Path path, int line, int column) {
        for (CollabJoined j : joins) {
            String doc = j.docOfLspPath(path);
            if (doc != null && !j.isEnded()) {
                j.openAt(doc, line, column);
                return true;
            }
        }
        return false;
    }

    static void unhosted(EditorBuffer b) {
        HOSTED.remove(b);
    }

    static void joined(EditorBuffer b, CollabJoined j) {
        COPIES.put(b, j);
    }

    /** The host session sharing {@code buffer}, if any (tests). */
    static @Nullable HostSession hosting(EditorBuffer buffer) {
        CollabHosting h = HOSTED.get(buffer);
        return h == null ? null : h.session();
    }

    /** This window's project share, if it shares its project (tests). */
    @Nullable
    CollabHosting projectHosting() {
        for (CollabHosting h : hostings) {
            if (h.root() != null && !h.isStopped()) {
                return h;
            }
        }
        return null;
    }

    @Override
    public List<CollabHosting> hostings() {
        hostings.removeIf(CollabHosting::isStopped);
        return List.copyOf(hostings);
    }

    @Override
    public List<CollabJoined> joins() {
        joins.removeIf(CollabJoined::isEnded);
        return List.copyOf(joins);
    }

    /** The Live Collab tool window's content, built on first use. */
    CollabPanel panel() {
        if (panel == null) {
            panel = new CollabPanel(this);
        }
        return panel;
    }

    /** Something about a session changed: the status item, the tool window, the tabs' dots, Follow. */
    void changed() {
        for (CollabHosting h : hostings()) {
            h.refreshDots();
        }
        for (CollabJoined j : joins()) {
            j.refreshDots();
        }
        if (panel != null) {
            panel.refresh();
        }
        follow();
        refreshStatus();
    }

    /** The active tab changed: the others are told which shared file is in front here; the status item follows. */
    void activeChanged() {
        EditorBuffer active = mc.activeBuffer();
        for (CollabHosting h : hostings()) {
            h.focus(active);
        }
        for (CollabJoined j : joins()) {
            j.focus(active);
        }
        refreshStatus();
    }

    // ---- sharing -------------------------------------------------------------------------------------------------

    /** Logs in to SSH hosts in tests (null: this window's own logins, which ask what they need). */
    static CollabRelay.@Nullable Ssh sshForTest;

    private CollabRelay.Ssh ssh() {
        CollabRelay.Ssh forTest = sshForTest;
        if (forTest != null) {
            return forTest;
        }
        return mc.remoteCoordinator()::holdForCollaboration;
    }

    /**
     * Live Collab: Share Project Through SSH Host: asks for an SSH host this person and the guests can all log in to,
     * then shares the project through it — nothing installed there, no port open to the network (phase 3d).
     */
    void shareProjectThroughSsh() {
        CollabHosting already = projectHosting();
        if (already != null) {
            mc.setStatus(Messages.tr("collab.relay.alreadySharing"));
            return;
        }
        mc.promptText(Messages.tr("collab.relay.title"), Messages.tr("collab.relay.label"), "", spec -> {
            RemoteCoordinator.SshHost host = mc.remoteCoordinator().sshHostFor(spec);
            if (host == null) {
                mc.setStatus(Messages.tr("collab.relay.notHost", spec.strip()));
                return;
            }
            shareProjectThrough(host.login(), host.publicName());
        });
    }

    /** Shares the project through SSH host {@code login}, named {@code publicName} in invitations. */
    void shareProjectThrough(RemoteConnection login, String publicName) {
        Path root = mc.projectRoot();
        if (root == null) {
            mc.setStatus(Messages.tr("collab.share.noProject"));
            return;
        }
        if (!Vfs.isLocal(root)) {
            mc.setStatus(Messages.tr("collab.share.remoteProject"));
            return;
        }
        CollabHosting h;
        try {
            // Loopback only: guests come through the SSH host's forward, never straight to this machine.
            h = CollabHosting.project(
                    mc, root, hostName(), verifier(), admitter(), InetAddress.getLoopbackAddress(), 0, this);
        } catch (IOException | GeneralSecurityException e) {
            LOG.log(Level.WARNING, "Could not start sharing", e);
            mc.setStatus(Messages.tr("collab.share.failed", e.getMessage()));
            return;
        }
        hostings.add(h);
        h.focus(mc.activeBuffer());
        changed();
        mc.setStatus(Messages.tr("collab.relay.connecting", publicName));
        CollabHosting hosting = h;
        int port = h.session().port();
        CollabRelay.Ssh ssh = ssh();
        Thread.ofVirtual().name("collab-relay-open").start(() -> {
            try {
                CollabRelay.Listening l = CollabRelay.Listening.open(ssh, login, publicName, port);
                Platform.runLater(() -> {
                    hosting.throughRelay(l);
                    if (!hosting.isStopped()) {
                        openToolWindow();
                        copyInvite(hosting);
                        changed();
                    }
                });
            } catch (IOException e) {
                LOG.log(Level.INFO, "Could not share through " + publicName, e);
                Platform.runLater(() -> {
                    stop(hosting);
                    mc.setStatus(Messages.tr("collab.relay.failed", publicName, e.getMessage()));
                });
            }
        });
    }

    /** Live Collab: Share Project: shares this window's project and copies a fresh invitation for one guest. */
    @Override
    public void shareProject() {
        CollabHosting h = projectHosting();
        if (h == null) {
            Path root = mc.projectRoot();
            if (root == null) {
                mc.setStatus(Messages.tr("collab.share.noProject"));
                return;
            }
            if (!Vfs.isLocal(root)) {
                mc.setStatus(Messages.tr("collab.share.remoteProject"));
                return;
            }
            try {
                h = CollabHosting.project(
                        mc, root, hostName(), verifier(), admitter(), bindAddress(), listenPort(), this);
            } catch (IOException | GeneralSecurityException e) {
                LOG.log(Level.WARNING, "Could not start sharing", e);
                mc.setStatus(Messages.tr("collab.share.failed", e.getMessage()));
                return;
            }
            hostings.add(h);
            h.focus(mc.activeBuffer());
            openToolWindow();
        }
        copyInvite(h);
        changed();
    }

    /** Live Collab: Share: shares the active file alone (once) and copies a fresh invitation for one guest. */
    void share() {
        EditorBuffer buffer = mc.activeBuffer();
        if (buffer == null) {
            mc.setStatus(Messages.tr("collab.mirror.noBuffer"));
            return;
        }
        CollabHosting h = HOSTED.get(buffer);
        if (h == null || h.isStopped()) {
            BufferCollab side = BufferCollab.of(buffer);
            if (side != null) {
                mc.setStatus(Messages.tr(side.hostEndpoint() == null ? "collab.mirror.isGuest" : "collab.share.busy"));
                return;
            }
            String reason = BufferCollab.cannotShare(buffer);
            if (reason != null) {
                mc.setStatus(Messages.tr(reason));
                return;
            }
            try {
                h = CollabHosting.file(
                        mc,
                        buffer,
                        docName(buffer),
                        hostName(),
                        verifier(),
                        admitter(),
                        bindAddress(),
                        listenPort(),
                        this);
            } catch (IOException | GeneralSecurityException e) {
                LOG.log(Level.WARNING, "Could not start sharing", e);
                mc.setStatus(Messages.tr("collab.share.failed", e.getMessage()));
                return;
            }
            hostings.add(h);
        }
        copyInvite(h);
        changed();
    }

    /** Live Collab: Copy Invitation: another invitation to the active file's share, or to this window's project. */
    void copyInvite() {
        EditorBuffer buffer = mc.activeBuffer();
        CollabHosting h = buffer == null ? null : HOSTED.get(buffer);
        if (h == null || h.isStopped()) {
            h = projectHosting();
        }
        if (h == null) {
            mc.setStatus(Messages.tr("collab.notSharing"));
            return;
        }
        copyInvite(h);
    }

    @Override
    public void copyInvite(CollabHosting h) {
        if (h.isStopped()) {
            return;
        }
        Invite invite = h.invite(inviteAddress());
        ClipboardContent content = new ClipboardContent();
        content.putString(invite.toLink());
        Clipboard.getSystemClipboard().setContent(content);
        String where = invite.relay() != null
                ? Messages.tr("collab.relay.where", invite.relay())
                : invite.host() + ":" + invite.port();
        mc.setStatus(Messages.tr("collab.share.copied", h.title(), where));
    }

    /**
     * Live Collab: Stop: stops the share the active file is in (or this window's project share), or leaves the
     * session the active file is a copy of.
     */
    void stop() {
        EditorBuffer buffer = mc.activeBuffer();
        CollabJoined j = buffer == null ? null : COPIES.get(buffer);
        if (j != null && !j.isEnded()) {
            leave(j);
            return;
        }
        CollabHosting h = buffer == null ? null : HOSTED.get(buffer);
        if (h == null || h.isStopped()) {
            h = projectHosting();
        }
        if (h != null) {
            stop(h);
            return;
        }
        BufferCollab side = buffer == null ? null : BufferCollab.of(buffer);
        if (buffer != null && side != null) { // a mirror
            side.close();
            mc.setStatus(Messages.tr("collab.stopped", buffer.title()));
            changed();
            return;
        }
        if (!joins().isEmpty()) {
            leave(joins().getFirst());
            return;
        }
        mc.setStatus(Messages.tr("collab.notSharing"));
    }

    @Override
    public void stop(CollabHosting h) {
        h.stop();
        hostings.remove(h);
        if (followSession == h) {
            follow(null, null);
        }
        mc.setStatus(Messages.tr("collab.stopped", h.title()));
        changed();
    }

    /** The window is closing: every session it shares stops, every session it joined is left. */
    void closeAll() {
        for (CollabHosting h : List.copyOf(hostings)) {
            h.stop(false); // the window's tabs are being saved for next time: leave them be
        }
        for (CollabJoined j : List.copyOf(joins)) {
            j.leave();
        }
        hostings.clear();
        joins.clear();
        followSession = null;
        followPeer = null;
    }

    /** The question before {@code peer} is removed: it cannot be undone, they need a new invitation to come back. */
    static Confirm.Question removeQuestion(String peer) {
        return new Confirm.Question(
                Messages.tr("collab.remove.title"),
                null,
                Messages.tr("collab.remove.body", peer),
                Messages.tr("confirm.action.remove"));
    }

    @Override
    public void remove(CollabHosting h, String peer) {
        if (!Confirm.ask(mc.stage, removeQuestion(peer))) {
            return;
        }
        h.session().remove(peer);
        mc.setStatus(Messages.tr("collab.removed", peer));
        changed();
    }

    @Override
    public void leave(CollabJoined j) {
        j.leave();
        joins.remove(j);
        if (followSession == j) {
            follow(null, null);
        }
        changed();
    }

    private void openToolWindow() {
        if (mc.collabToolWindow != null && mc.toolWindows != null) {
            mc.toolWindows.setAvailable(mc.collabToolWindow, true);
            mc.toolWindows.open(mc.collabToolWindow);
        }
    }

    /** Tool Window: Live Collab — also with nothing shared or joined, where it offers to share or join. */
    void toggleToolWindow() {
        if (mc.collabToolWindow == null || mc.toolWindows == null) {
            return;
        }
        mc.toolWindows.toggle(mc.collabToolWindow);
    }

    // ---- Follow --------------------------------------------------------------------------------------------------

    @Override
    public void follow(@Nullable Object session, @Nullable String peer) {
        followSession = session;
        followPeer = session == null ? null : peer;
        if (session != null && peer != null) {
            installFollowFilter();
            mc.setStatus(Messages.tr("collab.follow.started", peer));
            follow();
        }
        if (panel != null) {
            panel.refresh();
        }
    }

    @Override
    public boolean following(Object session, String peer) {
        return followSession == session && peer.equals(followPeer);
    }

    /** Goes where the followed person is: their file in front, their caret in view. */
    private void follow() {
        Object session = followSession;
        String peer = followPeer;
        if (session == null || peer == null) {
            return;
        }
        String doc = null;
        boolean present = false;
        List<SessionMessage.Who> people = session instanceof CollabHosting h
                ? h.share().people()
                : session instanceof CollabJoined j ? j.share().people() : List.of();
        for (SessionMessage.Who w : people) {
            if (w.name().equals(peer)) {
                doc = w.doc();
                present = true;
            }
        }
        if (!present
                || session instanceof CollabHosting h0 && h0.isStopped()
                || session instanceof CollabJoined j0 && j0.isEnded()) {
            followSession = null;
            followPeer = null;
            mc.setStatus(Messages.tr("collab.follow.lost", peer));
            return;
        }
        if (doc == null) {
            return;
        }
        EditorBuffer target = null;
        if (session instanceof CollabHosting h) {
            target = h.buffer(doc);
        } else if (session instanceof CollabJoined j) {
            target = j.copyOf(doc);
            if (target == null) {
                j.open(doc, true);
                return;
            }
        }
        if (target != null && target != mc.activeBuffer()) {
            var tab = mc.tabFor(target);
            if (tab != null) {
                mc.editorArea.select(tab);
            }
        }
        if (target != null) {
            reveal(target, peer);
        }
    }

    /** Scrolls {@code buffer} to {@code peer}'s caret if it is out of view; the caret here stays where it is. */
    private void reveal(EditorBuffer buffer, String peer) {
        BufferCollab side = BufferCollab.of(buffer);
        Selection sel = side == null ? null : side.peers().get(peer);
        if (sel == null || sel.ranges().isEmpty()) {
            return;
        }
        var area = buffer.getArea();
        int at = Math.min(sel.ranges().getFirst().head(), area.getLength());
        int par = area.offsetToPosition(at, org.fxmisc.richtext.model.TwoDimensional.Bias.Forward)
                .getMajor();
        area.showParagraphInViewport(par);
    }

    /** Someone's caret moved in {@code buffer}: if it is the person followed, keep it in view. */
    void peersMoved(EditorBuffer buffer, Map<String, Selection> selections) {
        String peer = followPeer;
        if (peer != null && selections.containsKey(peer) && buffer == mc.activeBuffer()) {
            reveal(buffer, peer);
        }
    }

    /** Typing or clicking in the editor stops following: the person has taken over. */
    private void installFollowFilter() {
        if (followFilterInstalled || mc.stage == null || mc.stage.getScene() == null) {
            return;
        }
        followFilterInstalled = true;
        javafx.event.EventHandler<javafx.scene.input.InputEvent> stopper = e -> {
            if (followSession == null) {
                return;
            }
            if (e.getTarget() instanceof javafx.scene.Node n && panel != null && isInside(n, panel)) {
                return;
            }
            if (e instanceof javafx.scene.input.KeyEvent k && k.getCode().isModifierKey()) {
                return;
            }
            String was = followPeer;
            follow(null, null);
            if (was != null) {
                mc.setStatus(Messages.tr("collab.follow.stopped", was));
            }
        };
        mc.stage.getScene().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, stopper::handle);
        mc.stage.getScene().addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, stopper::handle);
    }

    private static boolean isInside(javafx.scene.Node n, javafx.scene.Node parent) {
        for (javafx.scene.Node p = n; p != null; p = p.getParent()) {
            if (p == parent) {
                return true;
            }
        }
        return false;
    }

    private KeyVerifier verifier() {
        return (key, algorithm, signature, data) ->
                SshIdentities.verify(key, algorithm, signature, data) ? fingerprintOf(key) : null;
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
            Alert alert = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION, "", admit, viewer, refuse));
            alert.initOwner(mc.stage);
            alert.setTitle(Messages.tr("collab.admit.title"));
            alert.setHeaderText(Messages.tr("collab.admit.header", request.name()));
            CheckBox remember = new CheckBox(Messages.tr("collab.admit.remember"));
            String seen = known == null
                    ? Messages.tr("collab.admit.newKey")
                    : Messages.tr("collab.admit.knownKey", known.name, known.admitted);
            alert.getDialogPane().setContent(new VBox(8, keyLine(request.fingerprint()), new Label(seen), remember));
            // Withdrawn (the guest gave up waiting, or sharing stopped): the prompt goes, and nothing is recorded.
            answer.whenComplete((a, failure) -> {
                if (answer.isCancelled()) {
                    alert.close();
                }
            });
            Dialogs.show(alert, chosen -> {
                if (answer.isDone()) {
                    return; // answered too late: the guest was told it timed out
                }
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

    /**
     * "Their SSH key:" and the fingerprint whole, in a read-only field that can be selected and copied: the host checks
     * it against what the guest tells them, so it is never cut short.
     */
    static Node keyLine(String fingerprint) {
        Label label = new Label(Messages.tr("collab.admit.key"));
        label.setMinWidth(Region.USE_PREF_SIZE);
        TextField print = new TextField(fingerprint);
        print.setEditable(false);
        print.getStyleClass().add("collab-fingerprint");
        print.setPrefColumnCount(Math.max(20, fingerprint.length()));
        print.setMinWidth(Region.USE_PREF_SIZE);
        label.setLabelFor(print);
        HBox line = new HBox(8, label, print);
        line.setAlignment(Pos.BASELINE_LEFT);
        return line;
    }

    // ---- joining -------------------------------------------------------------------------------------------------

    /** What the Join dialog asked for. */
    record JoinRequest(Invite invite, String name, SshIdentities.Identity key) {}

    /** Live Collab: Join: asks for the invitation, a name and a key, then joins. */
    @Override
    public void join() {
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
        Dialog<ButtonType> dialog = Dialogs.styled(new Dialog<>());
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
        TextField name = new TextField(yourName());
        ComboBox<SshIdentities.Identity> key = new ComboBox<>(FXCollections.observableArrayList(keys));
        String preferred = mc.config.getSettings().getCollabKey();
        key.getSelectionModel()
                .select(keys.stream()
                        .filter(k -> k.fingerprint().equals(preferred))
                        .findFirst()
                        .orElse(keys.getFirst()));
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
        // The labels keep their width (they were cut to "Invit…"); the fields take the rest, and the key's choice
        // shows its whole fingerprint.
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints fields = new ColumnConstraints();
        fields.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().setAll(labels, fields);
        link.setMaxWidth(Double.MAX_VALUE);
        name.setMaxWidth(Double.MAX_VALUE);
        key.setMaxWidth(Double.MAX_VALUE);
        key.setMinWidth(Region.USE_PREF_SIZE);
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
        GuestSession session;
        String relay = invite.relay();
        if (relay != null) {
            // Through an SSH host: the guest's own login there, as its ~/.ssh/config says.
            var forTest = relayLoginForTest;
            RemoteCoordinator.SshHost host =
                    forTest != null ? null : mc.remoteCoordinator().sshHostFor(relay);
            RemoteConnection login = forTest != null ? forTest.apply(invite) : host != null ? host.login() : null;
            if (login == null) {
                mc.setStatus(Messages.tr("collab.relay.notHost", relay));
                return;
            }
            CollabRelay.Ssh guestSsh = guestSshForTest;
            CollabRelay.Route route = new CollabRelay.Route(guestSsh != null ? guestSsh : ssh(), login, invite);
            session = new GuestSession(invite, route, name, signer, Platform::runLater);
        } else {
            session = new GuestSession(invite, name, signer, Platform::runLater);
        }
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

    /** The SSH login tests use for a relay invitation, with {@link #guestSshForTest}. */
    static java.util.function.@Nullable Function<Invite, RemoteConnection> relayLoginForTest;

    /** Logs a joining guest in to the SSH host in tests: another machine's engine, not the host's. */
    static CollabRelay.@Nullable Ssh guestSshForTest;

    private void opened(GuestSession session, CollabConnector.Joined joined) {
        CollabJoined j = new CollabJoined(mc, session, joined, this);
        joins.add(j);
        Handshake.Welcome w = joined.welcome();
        boolean viewer = Handshake.VIEWER.equals(w.role());
        mc.setStatus(
                Messages.tr(viewer ? "collab.join.joinedViewer" : "collab.join.joined", w.doc(), joined.hostName()));
        if (w.project()) {
            openToolWindow();
        }
        j.focus(mc.activeBuffer());
        changed();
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
            Dialog<ButtonType> dialog = Dialogs.styled(new Dialog<>());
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

    /** Puts the session of the active file, or else of this window, in the status bar. */
    void refreshStatus() {
        if (mc.statusBar == null) {
            return;
        }
        EditorBuffer buffer = mc.activeBuffer();
        CollabHosting h = buffer == null ? null : HOSTED.get(buffer);
        if (h == null || h.isStopped()) {
            h = projectHosting();
        }
        CollabJoined j = buffer == null ? null : COPIES.get(buffer);
        if (j == null || j.isEnded()) {
            j = joins().isEmpty() || h != null ? null : joins().getFirst();
        }
        if (h != null && !h.isStopped()) {
            long connected = h.session().participants().stream()
                    .filter(HostSession.Participant::connected)
                    .count();
            CollabHosting shown = h;
            mc.statusBar.setCollab(
                    Messages.tr("collab.status.sharing", connected),
                    Messages.tr("collab.status.sharingTip"),
                    () -> copyInvite(shown));
        } else if (j != null) {
            mc.statusBar.setCollab(
                    j.status() != null ? j.status() : Messages.tr("collab.status.joined"),
                    Messages.tr("collab.status.joinedTip"),
                    this::toggleToolWindow);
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
        String name = yourName();
        return name.isBlank() ? "Host" : name;
    }

    /** Your name in sessions: Settings → Collaboration's, else the author name; blank when neither is set. */
    private String yourName() {
        String own = mc.config.getSettings().getCollabName();
        if (own != null && !own.isBlank()) {
            return own.strip();
        }
        String author = mc.config.getSettings().getAuthorName();
        return author == null ? "" : author.strip();
    }

    private static @Nullable String fingerprintOf(String key) {
        try {
            return SshIdentities.fingerprint(key);
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return null;
        }
    }

    /** Where a shared session listens: {@code -Deditora.collab.bind}, else the setting, else every interface. */
    private InetAddress bindAddress() throws IOException {
        String bind = System.getProperty("editora.collab.bind");
        if (bind == null || bind.isBlank()) {
            bind = mc.config.getSettings().getCollabBindAddress();
        }
        return bind == null || bind.isBlank() ? InetAddress.getByName("0.0.0.0") : InetAddress.getByName(bind.strip());
    }

    /** The port a shared session listens on (Settings → Collaboration); 0: any free one. */
    private int listenPort() {
        return mc.config.getSettings().getCollabPort();
    }

    /**
     * How guests reach this machine: the override, else the address of the interface with the default route, else the
     * first site-local IPv4 address of an interface that is not a container or VM bridge, else loopback.
     */
    String inviteAddress() {
        String forced = System.getProperty("editora.collab.address");
        if (forced == null || forced.isBlank()) {
            forced = mc.config.getSettings().getCollabInviteAddress();
        }
        if (forced != null && !forced.isBlank()) {
            return forced.strip();
        }
        List<Map.Entry<String, InetAddress>> candidates = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    candidates.add(Map.entry(ni.getName(), a));
                }
            }
        } catch (SocketException e) {
            LOG.log(Level.FINE, "No network interfaces: " + e.getMessage());
        }
        return chooseInviteAddress(routedAddress(), candidates);
    }

    /**
     * The local address the system would send from to reach the internet: the interface with the default route.
     * Connecting a UDP socket only picks the route; nothing is sent. Null when there is no such route.
     */
    private static @Nullable InetAddress routedAddress() {
        try (java.net.DatagramSocket probe = new java.net.DatagramSocket()) {
            probe.connect(InetAddress.getByAddress(new byte[] {(byte) 192, 0, 2, 1}), 9); // TEST-NET-1: nobody's
            return probe.getLocalAddress();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Interfaces of container engines and virtual machines: their addresses reach only this machine's guests. */
    private static final List<String> BRIDGE_PREFIXES = List.of(
            "docker",
            "br-",
            "virbr",
            "vboxnet",
            "vmnet",
            "veth",
            "lxcbr",
            "lxdbr",
            "cni",
            "flannel",
            "podman",
            "vEthernet",
            "bridge");

    /**
     * Which address an invitation names: {@code routed} (the default route's) if it is a site-local IPv4 address,
     * else the first site-local IPv4 address among {@code candidates} (interface name, address) whose interface is no
     * container or VM bridge, else the first such address on any interface, else loopback.
     */
    static String chooseInviteAddress(@Nullable InetAddress routed, List<Map.Entry<String, InetAddress>> candidates) {
        if (routed instanceof Inet4Address && routed.isSiteLocalAddress()) {
            return routed.getHostAddress();
        }
        String bridged = null;
        for (Map.Entry<String, InetAddress> c : candidates) {
            if (!(c.getValue() instanceof Inet4Address) || !c.getValue().isSiteLocalAddress()) {
                continue;
            }
            String name = c.getKey();
            if (BRIDGE_PREFIXES.stream().noneMatch(name::startsWith)) {
                return c.getValue().getHostAddress();
            }
            if (bridged == null) {
                bridged = c.getValue().getHostAddress();
            }
        }
        return bridged != null ? bridged : "127.0.0.1";
    }
}
