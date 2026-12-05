package com.editora.vfs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import org.apache.sshd.client.config.hosts.KnownHostDigest;
import org.apache.sshd.client.config.hosts.KnownHostHashValue;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.mac.Mac;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.auth.password.AcceptAllPasswordAuthenticator;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RemoteFileSystems} driven against a real in-process SFTP server — and against a real impostor: a
 * second server on the same address holding a different host key.
 *
 * <p>This is the wiring test. {@code HostKeyVerificationTest} pins what MINA's verifier does; this pins that
 * Editora actually uses it. Before the fix Editora passed {@code AcceptAllServerKeyVerifier}, so the impostor
 * was accepted in silence and — with password auth — was simply handed the user's password.
 */
@Tag("fx")
@Tag("windows-fx")
class RemoteFileSystemsHostKeyFxTest {

    @BeforeAll
    static void boot() {
        // connect() delivers its Result via Platform.runLater, so the toolkit must be up. (The ui package's
        // FxTestSupport isn't visible from here; this needs nothing but a live FX thread.)
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyRunning) {
            // another FX test booted the toolkit in this JVM
        }
        Platform.setImplicitExit(false);
    }

    private RemoteFileSystems fs;

    @AfterEach
    void tearDown() {
        if (fs != null) {
            fs.shutdown(); // also un-pins the Vfs statics this installs
            fs = null;
        }
    }

    private static SshServer sftpServer(Path hostKey, int port) throws Exception {
        SshServer sshd = SshServer.setUpDefaultServer();
        sshd.setHost("127.0.0.1");
        sshd.setPort(port);
        // Generate the host key now, not on the first key exchange: a P-521 key is slow to make on a loaded
        // runner, and inside the handshake that time would count against a test's auth deadline.
        SimpleGeneratorHostKeyProvider keys = new SimpleGeneratorHostKeyProvider(hostKey);
        keys.loadKeys(null);
        sshd.setKeyPairProvider(keys);
        sshd.setPasswordAuthenticator(AcceptAllPasswordAuthenticator.INSTANCE);
        sshd.setSubsystemFactories(List.of(new SftpSubsystemFactory()));
        sshd.start();
        return sshd;
    }

    private static RemoteConnection connection(int port) {
        return new RemoteConnection("127.0.0.1", port, "tester", RemoteConnection.AuthMethod.PASSWORD, "", "probe", "");
    }

    /** Runs a connect and waits for the Result the FX callback delivers. */
    private RemoteFileSystems.Result connectAndWait(int port) throws Exception {
        return connectAndWait(fs, port);
    }

    private static RemoteFileSystems.Result connectAndWait(RemoteFileSystems engine, int port) throws Exception {
        return connectAndWait(engine, connection(port));
    }

    /**
     * Two windows connecting to different SFTP hosts don't strand each other (#436). Each {@link RemoteFileSystems}
     * registers its own {@link Vfs.RemoteProvider}, so both hosts' {@code sftp://} paths keep resolving — and
     * closing one window's engine leaves the other's paths resolvable.
     */
    @Test
    void twoWindowsToDifferentHostsDoNotStrandEachOther(@TempDir Path dir) throws Exception {
        SshServer serverA = sftpServer(dir.resolve("a.ser"), 0);
        SshServer serverB = sftpServer(dir.resolve("b.ser"), 0);
        RemoteFileSystems fsA = new RemoteFileSystems((h, p, t, f) -> true, dir.resolve("known_hosts"));
        RemoteFileSystems fsB = new RemoteFileSystems((h, p, t, f) -> true, dir.resolve("known_hosts"));
        try {
            // Connect on the test thread (the Result callback fires on the FX thread and releases the latch).
            connectAndWait(fsA, serverA.getPort());
            connectAndWait(fsB, serverB.getPort());
            String uriA = "sftp://tester@127.0.0.1:" + serverA.getPort() + "/srv/app.js";
            String uriB = "sftp://tester@127.0.0.1:" + serverB.getPort() + "/srv/app.js";

            // Both hosts resolve through the shared registry, and a resolved path round-trips back to its URI
            // via the owning engine's storable (Vfs is pure, so this runs on the test thread).
            Path pathA = Vfs.parseStorable(uriA);
            Path pathB = Vfs.parseStorable(uriB);
            assertNotNull(pathA, "window A's host resolves");
            assertNotNull(pathB, "window B's host resolves");
            assertEquals(uriA, Vfs.toStorableString(pathA), "A's path stores back via its own engine");
            assertEquals(uriB, Vfs.toStorableString(pathB), "B's path stores back via its own engine");

            fsB.shutdown(); // window B closes
            assertNotNull(Vfs.parseStorable(uriA), "A still resolves after B closed (the single-slot bug stranded it)");
            assertNull(Vfs.parseStorable(uriB), "B's host no longer resolves once its window is gone");
            assertEquals(
                    uriB,
                    Vfs.toStorableString(pathB),
                    "an open tab must retain its durable URI after disconnect for session persistence");
        } finally {
            fsA.shutdown();
            fsB.shutdown();
            serverA.stop(true);
            serverB.stop(true);
        }
    }

    @Test
    void connectingToAnImpostorIsRefusedWithoutAskingTheUser(@TempDir Path dir) throws Exception {
        Path knownHosts = dir.resolve("known_hosts");
        AtomicInteger asked = new AtomicInteger();
        fs = new RemoteFileSystems(
                (host, port, keyType, fingerprint) -> {
                    asked.incrementAndGet();
                    return true; // the user trusts the genuine server on first connect
                },
                knownHosts);

        SshServer real = sftpServer(dir.resolve("real.ser"), 0);
        int port = real.getPort();
        try {
            RemoteFileSystems.Result first = connectAndWait(port);
            assertTrue(first.ok(), "the genuine server should connect: " + first.error());
            assertNotNull(first.root());
            assertEquals(1, asked.get(), "an unknown host is put to the user once");
            assertTrue(Files.exists(knownHosts), "…and remembered on acceptance");
        } finally {
            real.stop(true);
        }

        // Someone else now answers on that address, holding their own host key.
        SshServer impostor = sftpServer(dir.resolve("impostor.ser"), port);
        try {
            RemoteFileSystems.Result second = connectAndWait(port);
            assertFalse(second.ok(), "a changed host key is a man-in-the-middle — the connection must fail");
            assertEquals(1, asked.get(), "and the user must not be offered a button that waves it through");
        } finally {
            impostor.stop(true);
        }
    }

    @Test
    void reconnectResolvesAnOpenPathsDurableUriToTheNewFilesystem(@TempDir Path dir) throws Exception {
        fs = new RemoteFileSystems((host, port, type, fingerprint) -> true, dir.resolve("known_hosts"));
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        try {
            RemoteFileSystems.Result first = connectAndWait(server.getPort());
            assertTrue(first.ok(), first.error());
            Path old = first.root().resolve("editora-reconnect-probe.txt");
            String stored = Vfs.toStorableString(old);

            fs.disconnect(connection(server.getPort()).id());
            assertEquals(stored, Vfs.toStorableString(old));
            RemoteFileSystems.Result second = connectAndWait(server.getPort());
            assertTrue(second.ok(), second.error());

            Path rebound = Vfs.parseStorable(stored);
            assertNotNull(rebound);
            assertTrue(rebound.getFileSystem() != old.getFileSystem(), "reconnect must use the new live filesystem");
            Files.writeString(rebound, "saved after reconnect");
            assertEquals("saved after reconnect", Files.readString(rebound));
            Files.deleteIfExists(rebound);
        } finally {
            server.stop(true);
        }
    }

    @Test
    void aHostAlreadyTrustedConnectsWithoutAskingAgain(@TempDir Path dir) throws Exception {
        Path knownHosts = dir.resolve("known_hosts");
        AtomicInteger asked = new AtomicInteger();
        fs = new RemoteFileSystems(
                (host, port, keyType, fingerprint) -> {
                    asked.incrementAndGet();
                    return true;
                },
                knownHosts);
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        try {
            assertTrue(connectAndWait(server.getPort()).ok());
            assertTrue(connectAndWait(server.getPort()).ok());
            assertEquals(1, asked.get(), "the trust-on-first-use question is asked once, not every connect");
        } finally {
            server.stop(true);
        }
    }

    @Test
    void decliningTheHostKeyRefusesTheConnection(@TempDir Path dir) throws Exception {
        fs = new RemoteFileSystems((host, port, keyType, fingerprint) -> false, dir.resolve("known_hosts"));
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        try {
            RemoteFileSystems.Result r = connectAndWait(server.getPort());
            assertFalse(r.ok(), "the user said no");
            assertNotNull(r.error());
        } finally {
            server.stop(true);
        }
    }

    /**
     * A user who takes longer than the handshake timeout to compare the fingerprint still connects — the dialog's
     * think-time is excluded from the deadline (#486). The host-key prompt blocks the key exchange that gates
     * authentication, so it lands inside the auth wait: here the prompt blocks for a second longer than the
     * whole auth timeout before accepting; without the exclusion the handshake would time out first.
     *
     * <p>The timeout is generous in real time, because the key exchange around the prompt still counts against
     * it: with 600ms it failed on macOS CI ("Authentication timed out"), and on Linux with every core oversubscribed
     * the exchange took about 700ms before the prompt appeared. The prompt's time passes on the prompt clock
     * instead, past the whole timeout, so only the exclusion lets the handshake through.
     */
    @Test
    void aSlowHostKeyAnswerDoesNotTimeOutTheHandshake(@TempDir Path dir) throws Exception {
        Duration authTimeout = Duration.ofSeconds(20);
        fs = new RemoteFileSystems(
                (host, port, keyType, fingerprint) -> {
                    // The human is reading the fingerprint: longer than the whole auth timeout.
                    PromptClock.passForTest(authTimeout.plusSeconds(5));
                    return true;
                },
                dir.resolve("known_hosts"),
                Duration.ofSeconds(20), // connect: generous (the future fulfils before the prompt)
                authTimeout); // the prompt overlaps this wait
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        try {
            RemoteFileSystems.Result r = connectAndWait(server.getPort());
            assertTrue(r.ok(), "a slow fingerprint comparison must not time the handshake out: " + r.error());
            assertNotNull(r.root());
        } finally {
            server.stop(true);
        }
    }

    /** The prompt is handed the address the user typed and a fingerprint they can compare against the server. */
    @Test
    void thePromptIsToldWhichHostAndWhichKey(@TempDir Path dir) throws Exception {
        AtomicReference<String> shown = new AtomicReference<>("");
        fs = new RemoteFileSystems(
                (host, port, keyType, fingerprint) -> {
                    shown.set(host + ":" + port + " " + keyType + " " + fingerprint);
                    return true;
                },
                dir.resolve("known_hosts"));
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        try {
            assertTrue(connectAndWait(server.getPort()).ok());
        } finally {
            server.stop(true);
        }
        assertTrue(shown.get().startsWith("127.0.0.1:" + server.getPort() + " "), shown.get());
        assertTrue(shown.get().contains("SHA256:"), "an OpenSSH-style fingerprint: " + shown.get());
    }

    /**
     * OpenSSH looks a host up in {@code known_hosts} by its lower-cased name, and Debian and Ubuntu write the entries
     * hashed ({@code HashKnownHosts yes}). A config with {@code HostName Adrians-MacBook-Pro.local} therefore has its
     * key filed under the hash of {@code adrians-macbook-pro.local}. MINA hashes the name exactly as given, so Editora
     * missed the entry and asked the trust-on-first-use question about a host ssh already trusts (seen 2026-12-04 on a
     * real Mac). Here: a hashed entry for {@code [localhost]:port}, reached through {@code HostName LocalHost}.
     */
    @Test
    void aMixedCaseHostNameFindsItsLowerCaseHashedEntry(@TempDir Path dir) throws Exception {
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        int port = server.getPort();
        Path knownHosts = dir.resolve("known_hosts");
        Files.writeString(knownHosts, hashedEntry("[localhost]:" + port, hostKey(dir.resolve("host.ser"))) + "\n");
        Files.writeString(dir.resolve("config"), "Host mac\n  HostName LocalHost\n  Port " + port + "\n");
        AtomicInteger asked = new AtomicInteger();
        fs = new RemoteFileSystems(
                (host, p, keyType, fingerprint) -> {
                    asked.incrementAndGet();
                    return false; // ssh trusts this host already: being asked at all is the bug
                },
                knownHosts);
        try {
            RemoteFileSystems.Result r = connectAndWait(fs, aliasConnection("mac", port));
            assertTrue(r.ok(), "the host ssh already trusts should connect: " + r.error());
            assertEquals(0, asked.get(), "a host whose key is in known_hosts must not be asked about");
        } finally {
            server.stop(true);
        }
    }

    /** And a host trusted here is written as ssh writes it: lower-cased, so ssh finds it whichever way it hashes. */
    @Test
    void anAcceptedMixedCaseHostIsRecordedLowerCased(@TempDir Path dir) throws Exception {
        SshServer server = sftpServer(dir.resolve("host.ser"), 0);
        int port = server.getPort();
        Path knownHosts = dir.resolve("known_hosts");
        Files.writeString(dir.resolve("config"), "Host mac\n  HostName LocalHost\n  Port " + port + "\n");
        fs = new RemoteFileSystems((host, p, keyType, fingerprint) -> true, knownHosts);
        try {
            assertTrue(connectAndWait(fs, aliasConnection("mac", port)).ok());
        } finally {
            server.stop(true);
        }
        String written = Files.readString(knownHosts);
        assertTrue(written.contains("[localhost]:" + port), written);
        assertFalse(written.contains("LocalHost"), written);
    }

    private static RemoteConnection aliasConnection(String alias, int port) {
        return new RemoteConnection(alias, port, "tester", RemoteConnection.AuthMethod.PASSWORD, "", "probe", "");
    }

    private static RemoteFileSystems.Result connectAndWait(RemoteFileSystems engine, RemoteConnection conn)
            throws Exception {
        AtomicReference<RemoteFileSystems.Result> got = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        engine.connect(conn, "pw".toCharArray(), r -> {
            got.set(r);
            done.countDown();
        });
        assertTrue(done.await(30, TimeUnit.SECONDS), "the connect attempt should have reported back");
        return got.get();
    }

    private static PublicKey hostKey(Path hostKeyFile) throws Exception {
        return new SimpleGeneratorHostKeyProvider(hostKeyFile)
                .loadKeys(null)
                .iterator()
                .next()
                .getPublic();
    }

    /** A {@code known_hosts} line as OpenSSH hashes it: {@code |1|salt|HMAC-SHA1(salt, name)} then the key. */
    private static String hashedEntry(String name, PublicKey key) throws Exception {
        Mac mac = KnownHostDigest.SHA1.create();
        byte[] salt = new byte[mac.getDefaultBlockSize()];
        new SecureRandom().nextBytes(salt);
        byte[] digest = KnownHostHashValue.calculateHashValue(name, 22, mac, salt);
        StringBuilder line = KnownHostHashValue.append(new StringBuilder(), KnownHostDigest.SHA1, salt, digest);
        return PublicKeyEntry.appendPublicKeyEntry(line.append(' '), key).toString();
    }
}
