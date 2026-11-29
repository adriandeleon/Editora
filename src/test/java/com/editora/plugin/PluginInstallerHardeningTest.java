package com.editora.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;

import com.editora.io.TestArchives;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The installer and registry fixes from the plugin review of 2026-11-28. */
class PluginInstallerHardeningTest {

    @TempDir
    Path pluginsDir;

    private static byte[] zip(String id, String version) {
        return TestArchives.zip(
                "plugin.json", "{\"id\":\"" + id + "\",\"version\":\"" + version + "\"}", "snippets/x.json", "{}");
    }

    private PluginInstaller installer() {
        return new PluginInstaller(new PluginManager(pluginsDir, id -> false));
    }

    /** A fresh launch: a new manager's first discover applies what is waiting. */
    private PluginManager launch() {
        PluginManager next = new PluginManager(pluginsDir, id -> false);
        next.discover();
        return next;
    }

    // --- 1: a body that stalls after its headers ------------------------------------------------------------

    /** A server that sent its headers and one byte, then nothing: read() blocks until the stream is closed. */
    private static final class StalledBody extends InputStream {
        private final CountDownLatch closed = new CountDownLatch(1);
        private boolean sent;

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0];
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (!sent) {
                sent = true;
                b[off] = 'x';
                return 1;
            }
            try {
                closed.await(); // as a socket read does: only a close wakes it
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new IOException("closed");
        }

        @Override
        public void close() {
            closed.countDown();
        }
    }

    @Test
    void aBodyThatStallsIsAbandonedAtItsDeadlineWhileTheReadIsBlocked() {
        StalledBody stalled = new StalledBody();
        IOException e = Assertions.assertTimeoutPreemptively(
                Duration.ofSeconds(10),
                () -> assertThrows(
                        IOException.class,
                        () -> PluginRegistry.readCapped(stalled, Long.MAX_VALUE, Duration.ofMillis(200))),
                "a blocked read must not outlive its deadline");
        assertTrue(e.getMessage().startsWith(PluginProblem.DEADLINE), e.getMessage());
        assertEquals(
                PluginProblem.Kind.TIMED_OUT,
                PluginProblem.network("https://h/x", e).kind(),
                "an ordinary timeout for the user");
    }

    @Test
    void aStreamTheWatchdogEndsQuietlyIsStillATimeoutNotATruncatedBody() {
        // A stream whose close makes a blocked read return the end of the stream instead of throwing.
        InputStream endsOnClose = new InputStream() {
            private final CountDownLatch closed = new CountDownLatch(1);
            private boolean sent;

            @Override
            public int read() {
                return -1;
            }

            @Override
            public int read(byte[] b, int off, int len) {
                if (!sent) {
                    sent = true;
                    b[off] = 'x';
                    return 1;
                }
                try {
                    closed.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return -1;
            }

            @Override
            public void close() {
                closed.countDown();
            }
        };
        IOException e = Assertions.assertTimeoutPreemptively(
                Duration.ofSeconds(10),
                () -> assertThrows(
                        IOException.class,
                        () -> PluginRegistry.readCapped(endsOnClose, Long.MAX_VALUE, Duration.ofMillis(200))));
        assertTrue(e.getMessage().startsWith(PluginProblem.DEADLINE), e.getMessage());
    }

    @Test
    void aBodyThatEndsInTimeIsReadWhole() throws IOException {
        byte[] body = PluginRegistry.readCapped(
                new java.io.ByteArrayInputStream("hello".getBytes()), 100, Duration.ofSeconds(30));
        assertEquals("hello", new String(body));
    }

    // --- 3: a symlinked plugin under development --------------------------------------------------------------

    private Path linkedDevPlugin() throws IOException {
        Path source = Files.createDirectories(pluginsDir.getParent().resolve(pluginsDir.getFileName() + "-src"));
        Files.writeString(source.resolve("plugin.json"), "{\"id\":\"dev\"}");
        try {
            Files.createSymbolicLink(pluginsDir.resolve("dev"), source);
        } catch (UnsupportedOperationException | IOException noLinks) {
            Assumptions.abort("symbolic links are not available here");
        }
        return source;
    }

    @Test
    void aRunningSymlinkedPluginIsNeverMarkedForRemoval() throws Exception {
        Path source = linkedDevPlugin();
        assertFalse(PluginInstaller.markForRemoval(pluginsDir, "dev"));
        assertFalse(Files.exists(pluginsDir.resolve(".remove-dev")));
        launch();
        assertTrue(Files.isRegularFile(source.resolve("plugin.json")), "the source folder is untouched");
    }

    @Test
    void aRemovalMarkerForALinkDeletesOnlyTheLink() throws Exception {
        Path source = linkedDevPlugin();
        Files.createFile(pluginsDir.resolve(".remove-dev")); // as an older build left it
        launch();
        assertFalse(Files.exists(pluginsDir.resolve("dev"), java.nio.file.LinkOption.NOFOLLOW_LINKS));
        assertTrue(Files.isRegularFile(source.resolve("plugin.json")), "the source's manifest must survive");
        assertFalse(Files.exists(pluginsDir.resolve(".remove-dev")));
    }

    // --- 4: an install now supersedes what waits for the next start -----------------------------------------

    @Test
    void anInstallNowDropsAnOlderRemovalMarker() throws Exception {
        PluginInstaller installer = installer();
        assertTrue(installer.installBytes(zip("foo", "1")).ok());
        assertTrue(PluginInstaller.markForRemoval(pluginsDir, "foo"));
        assertTrue(installer.installBytes(zip("foo", "2")).ok()); // not running any more: installed at once
        assertFalse(Files.exists(pluginsDir.resolve(".remove-foo")));

        PluginManager next = launch();
        assertTrue(Files.isRegularFile(pluginsDir.resolve("foo/plugin.json")), "the reinstall is kept");
        assertEquals("2", next.descriptors().getFirst().manifest().version);
        installer.shutdown();
    }

    @Test
    void anInstallNowDropsAnOlderWaitingUpdate() throws Exception {
        PluginInstaller installer = installer();
        PluginInstaller.Staging older = installer.stageBytes(zip("foo", "1"), null);
        assertTrue(installer.commit(older.staged(), true).pending());
        assertTrue(installer.installBytes(zip("foo", "3")).ok());
        assertFalse(Files.exists(pluginsDir.resolve(".pending-foo")));

        PluginManager next = launch();
        assertEquals("3", next.descriptors().getFirst().manifest().version, "not replaced by the older one");
        installer.shutdown();
    }

    // --- 5: the old install a failed update left aside ------------------------------------------------------

    @Test
    void anAsideLeftByAFailedUpdateIsPutBackWithItsData() throws Exception {
        Path aside = Files.createDirectories(pluginsDir.resolve(".installing-foo.old-123456"));
        Files.writeString(aside.resolve("plugin.json"), "{\"id\":\"foo\",\"version\":\"1\"}");
        Files.createDirectories(aside.resolve("data"));
        Files.writeString(aside.resolve("data/notes.txt"), "mine");
        Files.setLastModifiedTime(
                aside, FileTime.from(Instant.now().minus(PluginInstaller.STALE_STAGING.multipliedBy(3))));

        PluginManager next = launch();
        assertFalse(Files.exists(aside), "moved, not swept");
        assertEquals("mine", Files.readString(pluginsDir.resolve("foo/data/notes.txt")));
        assertEquals("foo", next.descriptors().getFirst().id());
    }

    @Test
    void aStaleAsideBesideItsInstalledPluginIsStillSwept() throws Exception {
        assertTrue(installer().installBytes(zip("foo", "2")).ok());
        Path aside = Files.createDirectories(pluginsDir.resolve(".installing-foo.old-99"));
        Files.writeString(aside.resolve("plugin.json"), "{\"id\":\"foo\",\"version\":\"1\"}");
        Files.setLastModifiedTime(
                aside, FileTime.from(Instant.now().minus(PluginInstaller.STALE_STAGING.multipliedBy(3))));
        launch();
        assertFalse(Files.exists(aside));
        assertTrue(Files.isRegularFile(pluginsDir.resolve("foo/plugin.json")));
    }

    @Test
    void asideNamesAreRecognised() {
        assertEquals("foo", PluginInstaller.asideId(".installing-foo.old-123"));
        assertEquals("a.old-b", PluginInstaller.asideId(".installing-a.old-b.old-7"));
        assertEquals(null, PluginInstaller.asideId(".installing-123456"));
        assertEquals(null, PluginInstaller.asideId(".installing-.old-1"));
        assertEquals(null, PluginInstaller.asideId(".pending-foo"));
    }

    // --- 6: a move never merges into a folder already there --------------------------------------------------

    @Test
    void aMoveRefusesAnExistingDestination() throws Exception {
        Path src = Files.createDirectories(pluginsDir.resolve("src"));
        Files.writeString(src.resolve("a.txt"), "new");
        Path dest = Files.createDirectories(pluginsDir.resolve("dest"));
        assertThrows(FileAlreadyExistsException.class, () -> PluginInstaller.moveDir(src, dest), "even empty");
        Files.writeString(dest.resolve("b.txt"), "old");
        assertThrows(FileAlreadyExistsException.class, () -> PluginInstaller.moveDir(src, dest));
        assertFalse(Files.exists(dest.resolve("a.txt")), "nothing merged in");
        assertTrue(Files.exists(src.resolve("a.txt")), "the source is left as it was");

        Path fresh = pluginsDir.resolve("fresh");
        PluginInstaller.moveDir(src, fresh);
        assertEquals("new", Files.readString(fresh.resolve("a.txt")));
    }

    // --- 7: addresses in logs and messages -------------------------------------------------------------------

    @Test
    void credentialsInAnAddressAreNeverLoggedOrShown() {
        assertEquals(
                "https://plugins.example.org/index.json",
                PluginProblem.redactUrl("https://user:secret@plugins.example.org/index.json?token=abc#frag"));
        assertEquals("https://h.example/x.zip", PluginProblem.redactUrl(" https://h.example/x.zip?sig=1 "));
        assertEquals("https://h.example:8443", PluginProblem.redactUrl("https://tok@h.example:8443"));
        assertEquals("https://h.example/a@b", PluginProblem.redactUrl("https://h.example/a@b"), "@ in a path stays");
        assertEquals("not a url", PluginProblem.redactUrl("not a url?x=1"));
        assertEquals("null", PluginProblem.redactUrl(null));

        String url = "https://me:pw@h.example/i.json?token=s3cret";
        PluginProblem p = PluginProblem.network(url, new IOException("bad response from " + url));
        assertFalse(p.detail().contains("s3cret") || p.detail().contains("pw@"), p.detail());
        assertFalse(p.english().contains("s3cret"), p.english());
        assertFalse(PluginProblem.hostOf("::not a uri?token=s3cret").contains("s3cret"));
    }

    // --- 8: versions with very long numbers ------------------------------------------------------------------

    @Test
    void numbersBeyondIntCompareByValue() {
        assertTrue(PluginInstaller.compareVersions("10000000000", "9") > 0);
        assertTrue(PluginInstaller.compareVersions("1.99999999999999999999", "1.100") > 0);
        assertTrue(PluginInstaller.compareVersions("1.0-rc10000000000", "1.0-rc9") > 0);
        assertTrue(PluginInstaller.compareVersions("1.0-rc.10000000000", "1.0-rc.9") > 0);
        assertEquals(0, PluginInstaller.compareVersions("1.007", "1.7"));
        assertTrue(PluginInstaller.compareVersions("1.10", "1.9") > 0);
    }

    // --- 9: plugin ids that are folder names everywhere ------------------------------------------------------

    @Test
    void anIdMustBeAPortableAsciiFolderName() {
        for (String ok : new String[] {"example", "text-tools", "json-tools", "my-plugin_2.0", "a", "9lives", "Foo"}) {
            assertTrue(PluginInstaller.isSafeId(ok), ok);
        }
        for (String bad : new String[] {
            "CON",
            "con",
            "Nul",
            "aux",
            "prn",
            "COM1",
            "com9",
            "lpt1",
            "LPT0",
            "con.x",
            "nul.tar.gz",
            "foo.",
            "foo ",
            " foo",
            "-foo",
            "_foo",
            "fööbar",
            "ｆｏｏ",
            "a b",
            "a:b",
            "a*b"
        }) {
            assertFalse(PluginInstaller.isSafeId(bad), bad);
        }
        assertTrue(PluginInstaller.isSafeId("console"), "only the exact device names");
        assertTrue(PluginInstaller.isSafeId("com10"));
        assertTrue(PluginInstaller.isSafeId("comx"));
    }
}
