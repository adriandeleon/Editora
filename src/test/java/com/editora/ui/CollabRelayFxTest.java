package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.collab.Invite;
import com.editora.collab.net.HostSession;
import com.editora.editor.EditorBuffer;
import com.editora.vfs.EmbeddedSftpFixture;
import com.editora.vfs.RemoteConnection;
import com.editora.vfs.RemoteFileSystems;
import com.editora.vfs.SftpUri;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Sharing a project through an SSH host (phase 3d), against the in-repo SSH server: the host's login forwards a port
 * there back to its session, which listens on loopback only; the guest's login forwards a port of its own to that
 * one; the session's TLS runs through both. Host and guest in one window, as in {@link CollabProjectFxTest}. When the
 * SSH connection drops, the host forwards the same port again and the guest comes back through a new forward.
 */
@Tag("fx")
class CollabRelayFxTest {

    @TempDir
    Path dir;

    private Path root;
    private FxWindowFixture fx;
    private EmbeddedSftpFixture ssh;
    private RemoteFileSystems guestEngine;

    /** Logs in with {@code engine}, using its live connection when it has one, as a window's own login does. */
    private static CollabRelay.Ssh login(RemoteFileSystems engine) {
        return (conn, onRoot) -> {
            Path live = engine.isConnected(conn.id())
                    ? engine.pathFor(new SftpUri(conn.user(), conn.host(), conn.port(), "/"))
                    : null;
            if (live != null && !RemoteFileSystems.isDisconnected(live)) {
                onRoot.accept(live);
                return;
            }
            engine.connect(conn, "secret".toCharArray(), r -> onRoot.accept(r.ok() ? r.root() : null));
        };
    }

    @BeforeEach
    void setUp() throws Exception {
        assumeFalse(System.getProperty("os.name").startsWith("Windows"), "the SSH test server's shell mode is POSIX");
        FxTestSupport.bootToolkit();
        ssh = EmbeddedSftpFixture.startWithShell(Files.createDirectories(dir.resolve("ssh")));
        root = Files.createDirectories(dir.resolve("proj"));
        Files.writeString(root.resolve("README.md"), "# readme\n");
        fx = FxWindowFixture.create();
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        // Both logins go to the test server as its user, with its password: no prompt, no known_hosts of the user's.
        CollabCoordinator.sshForTest = (conn, onRoot) ->
                ssh.fileSystems().connect(conn, "secret".toCharArray(), r -> onRoot.accept(r.ok() ? r.root() : null));
        // Another person: their own login there (MINA keeps one SFTP connection per host, port and user in a JVM,
        // so the same user here would take over the host's connection, forward and all).
        RemoteConnection host = ssh.connection();
        CollabCoordinator.relayLoginForTest = invite ->
                new RemoteConnection(host.host(), host.port(), "guest", host.auth(), host.keyPath(), null, "/");
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        CollabCoordinator.admitForTest = null;
        CollabCoordinator.sshForTest = null;
        CollabCoordinator.guestSshForTest = null;
        CollabCoordinator.relayLoginForTest = null;
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
        if (guestEngine != null) {
            guestEngine.shutdown().get(30, TimeUnit.SECONDS); // its connections closed before the server stops
        }
        if (ssh != null) {
            ssh.close();
        }
    }

    private CollabHosting shareThroughSsh() throws Exception {
        RemoteConnection login = ssh.connection();
        FxTestSupport.runOnFx(() -> fx.controller.collab.shareProjectThrough(login, "127.0.0.1:" + login.port()));
        OnFx.until(
                () -> fx.controller.collab.projectHosting() != null
                        && fx.controller.collab.projectHosting().relay() != null,
                "forwarded through the SSH host");
        return FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
    }

    @Test
    void aGuestJoinsThroughTheSshHostAndEditsWithTheHost() throws Exception {
        CollabHosting h = shareThroughSsh();
        Invite invite = FxTestSupport.callOnFx(() -> h.invite("192.0.2.1"));
        int local = FxTestSupport.callOnFx(() -> h.session().port());
        assertEquals("127.0.0.1:" + ssh.connection().port(), invite.relay());
        assertEquals("127.0.0.1", invite.host());
        assertNotEquals(local, invite.port(), "the port on the SSH host, not the session's own");
        assertEquals(Invite.parse(invite.toLink()), invite);
        // The session listens on loopback only: nobody reaches it but through the forward.
        java.net.InetAddress bound = FxTestSupport.callOnFx(() -> h.session().boundAddress());
        assertTrue(bound.isLoopbackAddress(), String.valueOf(bound));

        CollabJoined j = join(invite);
        EditorBuffer copy = open(j, "README.md");
        FxTestSupport.runOnFx(() -> copy.getArea().insertText(0, "// Ana\n"));
        EditorBuffer host = FxTestSupport.callOnFx(() -> fx.controller.openBufferFor(root.resolve("README.md")));
        assertNotNull(host);
        OnFx.until(() -> host.getArea().getText().startsWith("// Ana\n"), "the edit reaches the host through SSH");
    }

    @Test
    void aDroppedSshConnectionComesBackOnTheSamePort() throws Exception {
        CollabHosting h = shareThroughSsh();
        Invite invite = FxTestSupport.callOnFx(() -> h.invite("192.0.2.1"));
        CollabJoined j = join(invite);
        EditorBuffer copy = open(j, "README.md");
        EditorBuffer host = FxTestSupport.callOnFx(() -> fx.controller.openBufferFor(root.resolve("README.md")));
        assertNotNull(host);

        ssh.dropConnection(); // as a network does: the host's forward and the guest's both go
        OnFx.until(() -> j.share().isDisconnected() || j.status() != null, "the guest notices");
        OnFx.until(() -> !j.share().isDisconnected() && j.status() == null, "and comes back through a new forward");
        assertEquals(
                invite.port(),
                (int) FxTestSupport.callOnFx(() -> h.relay().remotePort()),
                "the host asked for the same port again: invitations already sent still work");
        FxTestSupport.runOnFx(() -> copy.getArea().insertText(0, "back\n"));
        OnFx.until(() -> host.getArea().getText().startsWith("back\n"), "editing goes on");

        FxTestSupport.runOnFx(() -> h.stop());
        assertNull(FxTestSupport.callOnFx(h::relay), "stopping closes the forward");
    }

    private CollabJoined join(Invite invite) throws Exception {
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined through the SSH host");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        OnFx.until(() -> j.folder("") != null, "the root is listed");
        return j;
    }

    private static EditorBuffer open(CollabJoined j, String doc) throws Exception {
        FxTestSupport.runOnFx(() -> j.open(doc, true));
        OnFx.until(() -> j.copyOf(doc) != null && j.copyOf(doc).isEditable(), doc + " arrived");
        return FxTestSupport.callOnFx(() -> j.copyOf(doc));
    }
}
