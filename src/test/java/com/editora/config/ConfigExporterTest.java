package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.editora.secrets.EncryptedFileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ConfigExporterTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 6, 4, 15, 30, 12);

    @Test
    void zipNameDropsLeadingDotAndEmbedsVersionUserTime() {
        assertEquals(
                "editora-config-1.0.0-adriandeleon-2026-06-04_153012.zip",
                ConfigExporter.zipName(Path.of(".editora"), "1.0.0", "adriandeleon", WHEN));
        assertEquals(
                "editora-dev-config-1.0.0-adriandeleon-2026-06-04_153012.zip",
                ConfigExporter.zipName(Path.of(".editora-dev"), "1.0.0", "adriandeleon", WHEN));
        // A custom --config-dir with no leading dot keeps its name.
        assertEquals(
                "myconf-config-2.1-bob-2026-06-04_153012.zip",
                ConfigExporter.zipName(Path.of("/tmp/myconf"), "2.1", "bob", WHEN));
    }

    @Test
    void zipNameSanitizesUnsafeVersionAndUser() {
        // Spaces/slashes in a username collapse to a single underscore; result stays a single segment.
        assertEquals(
                "editora-config-1.0.0_beta-jo_hn_doe-2026-06-04_153012.zip",
                ConfigExporter.zipName(Path.of(".editora"), "1.0.0 beta", "jo/hn doe", WHEN));
    }

    @Test
    void sanitizeHandlesEmptyAndNull() {
        assertEquals("unknown", ConfigExporter.sanitize(null));
        assertEquals("unknown", ConfigExporter.sanitize("   "));
        assertEquals("unknown", ConfigExporter.sanitize("///"));
        assertEquals("a.b-c_d", ConfigExporter.sanitize("a.b-c_d"));
    }

    @Test
    void exportZipsAllFilesWithRelativeEntries(@TempDir Path tmp) throws Exception {
        Path cfg = Files.createDirectories(tmp.resolve(".editora"));
        Files.writeString(cfg.resolve("settings.json"), "{\"fontSize\":14}\n");
        Files.createDirectories(cfg.resolve("projects"));
        Files.writeString(cfg.resolve("projects").resolve("p1.json"), "{}");
        Path dest = Files.createDirectories(tmp.resolve("home"));

        Path zip = ConfigExporter.export(cfg, dest, "1.0.0", "tester", WHEN);

        assertEquals(dest.resolve("editora-config-1.0.0-tester-2026-06-04_153012.zip"), zip);
        assertTrue(Files.exists(zip), "zip created");

        List<String> entries = new ArrayList<>();
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            for (var it = zf.entries(); it.hasMoreElements(); ) {
                ZipEntry e = it.nextElement();
                entries.add(e.getName());
            }
            // forward-slash separated, relative to the config dir
            assertTrue(entries.contains("settings.json"), "settings.json entry: " + entries);
            assertTrue(entries.contains("projects/p1.json"), "nested entry with / separator: " + entries);
            ZipEntry settings = zf.getEntry("settings.json");
            String content = new String(zf.getInputStream(settings).readAllBytes());
            assertEquals("{\"fontSize\":14}\n", content, "file content preserved");
        }
        assertEquals(2, entries.size(), "only regular files, no directory entries");
    }

    @Test
    void exportOfMissingDirYieldsEmptyZip(@TempDir Path tmp) throws Exception {
        Path dest = Files.createDirectories(tmp.resolve("home"));
        Path zip = ConfigExporter.export(tmp.resolve("does-not-exist"), dest, "1.0.0", "tester", WHEN);
        assertTrue(Files.exists(zip), "empty zip still created");
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            assertEquals(0, zf.size(), "no entries");
        }
    }

    @Test
    void theExportedZipIsNotReadableByOtherUsers(@TempDir Path cfg, @TempDir Path home) throws Exception {
        // The export lands in the user's home directory and contains a copy of settings.json — and so of the
        // AI provider's API key — plus the user's private notes. Writing the config dir's own files owner-only
        // while dropping a world-readable archive of them next door would protect nothing.
        assumeTrue(cfg.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Files.writeString(cfg.resolve("settings.json"), "{\"aiApiKey\":\"sk-ant-api03-BILLABLE\"}\n");

        Path zip = ConfigExporter.export(cfg, home, "1.0.0", "someone", WHEN);

        var perms = Files.getPosixFilePermissions(zip);
        assertFalse(perms.contains(PosixFilePermission.OTHERS_READ), "the export must not be world-readable");
        assertEquals("rw-------", PosixFilePermissions.toString(perms));
    }

    /** The keys are never exported (SET-13): blank in any settings file or copy that still has one, keys/ left out. */
    @Test
    void theAiApiKeysAreNeverExported(@TempDir Path cfg, @TempDir Path home) throws Exception {
        String json =
                "{\n  \"aiApiKey\" : \"sk-ant-FAKE\\\"x\",\n  \"aiApiKeyOpenai\" : \"sk-FAKE\",\n  \"fontSize\" : 14\n}\n";
        Files.writeString(cfg.resolve("settings.json"), json);
        Files.writeString(cfg.resolve("settings.json.corrupt.bak"), "{ \"aiApiKeyLmstudio\":\"lm-FAKE\", broken");
        Files.writeString(cfg.resolve("settings.toml.migrated"), "aiApiKey = \"sk-ant-OLD\"\nfontSize = 14\n");
        Files.writeString(cfg.resolve("notes.json"), "{\"aiApiKey\":\"a note is not settings\"}");
        new EncryptedFileStore(cfg).write("ai-api-key.anthropic", "sk-ant-FAKE");

        for (boolean everything : new boolean[] {false, true}) {
            Path zip = ConfigExporter.export(cfg, home, "1.0.0", "someone", WHEN, everything, everything);
            try (ZipFile zf = new ZipFile(zip.toFile())) {
                String settings = new String(
                        zf.getInputStream(zf.getEntry("settings.json")).readAllBytes());
                assertEquals(
                        "{\n  \"aiApiKey\" : \"\",\n  \"aiApiKeyOpenai\" : \"\",\n  \"fontSize\" : 14\n}\n", settings);
                String bak = new String(zf.getInputStream(zf.getEntry("settings.json.corrupt.bak"))
                        .readAllBytes());
                assertFalse(bak.contains("lm-FAKE"), bak);
                String toml = new String(
                        zf.getInputStream(zf.getEntry("settings.toml.migrated")).readAllBytes());
                assertEquals("aiApiKey = \"\"\nfontSize = 14\n", toml);
                String notes =
                        new String(zf.getInputStream(zf.getEntry("notes.json")).readAllBytes());
                assertTrue(notes.contains("a note is not settings"), "only the settings files are touched");
                assertTrue(
                        zf.stream().noneMatch(e -> e.getName().startsWith("keys/")),
                        "the encrypted keys and their key stay home");
            }
            Files.delete(zip);
        }
    }

    /** A sync URL stored with a token before the Sync page refused them is exported without it, always. */
    @Test
    void aTokenInTheStoredSyncUrlNeverReachesTheZip(@TempDir Path cfg, @TempDir Path home) throws Exception {
        Files.writeString(
                cfg.resolve("settings.json"),
                "{\n  \"syncRepoUrl\" : \"https://me:ghp_FAKEFAKE@github.com/me/sync.git\",\n  \"fontSize\" : 14\n}\n");
        Files.writeString(
                cfg.resolve("settings.toml.migrated"),
                "syncRepoUrl = \"https://ghp_FAKEOLD000@github.com/me/s.git\"\n");
        for (boolean pluginData : new boolean[] {false, true}) {
            Path zip = ConfigExporter.export(cfg, home, "1.0.0", "someone", WHEN, false, pluginData);
            try (ZipFile zf = new ZipFile(zip.toFile())) {
                String json = new String(
                        zf.getInputStream(zf.getEntry("settings.json")).readAllBytes());
                assertTrue(json.contains("\"syncRepoUrl\" : \"https://me@github.com/me/sync.git\""), json);
                assertTrue(json.contains("\"fontSize\" : 14"), json);
                String toml = new String(
                        zf.getInputStream(zf.getEntry("settings.toml.migrated")).readAllBytes());
                assertEquals("syncRepoUrl = \"https://github.com/me/s.git\"\n", toml);
            }
            Files.delete(zip);
        }
        assertTrue(
                Files.readString(cfg.resolve("settings.json")).contains("ghp_FAKEFAKE"),
                "the file itself is untouched");
    }

    private static List<String> entryNames(Path zip) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            for (var it = zf.entries(); it.hasMoreElements(); ) {
                names.add(it.nextElement().getName());
            }
        }
        return names;
    }

    @Test
    void downloadedServersCachesAndRuntimeFilesAreNotConfiguration(@TempDir Path cfg, @TempDir Path home)
            throws Exception {
        for (String kept : List.of(
                "settings.json",
                "settings.json.v104.bak",
                "notes.json",
                "projects/app-1.json",
                "search-history.json",
                "plugins/my-plugin/plugin.jar",
                "snippets/java.json")) {
            Files.createDirectories(cfg.resolve(kept).getParent());
            Files.writeString(cfg.resolve(kept), "kept");
        }
        for (String skipped : List.of(
                "plugins/lsp/java/jdtls/plugins/big.jar",
                "plugins/dap/java/java-debug.jar",
                "plugins/typst/typst",
                "jdtls-workspaces/abc/.metadata/index",
                "jdtls-shared-index/1234567890.index",
                // A15: Local History is the user's files, not their configuration.
                "history/index.json",
                "history/index.json.corrupt.bak",
                "history/blobs/ab/cdef.txt.gz",
                "instance.lock",
                "instance.properties",
                "mcp-endpoint.json",
                "spawned-servers.txt",
                "editora-session.log",
                "editora-session.prev.log",
                ".settings.json-1234.tmp")) {
            Files.createDirectories(cfg.resolve(skipped).getParent());
            Files.writeString(cfg.resolve(skipped), "skipped");
        }

        List<String> entries = entryNames(ConfigExporter.export(cfg, home, "1.0.0", "tester", WHEN));

        assertEquals(
                List.of(
                        "notes.json",
                        "plugins/my-plugin/plugin.jar",
                        "projects/app-1.json",
                        "search-history.json",
                        "settings.json",
                        "settings.json.v104.bak",
                        "snippets/java.json"),
                entries.stream().sorted().toList());
    }

    /** Text the user deleted, and text not saved yet: neither is configuration. */
    @Test
    void keptUndoStepsAndRecoveryCopiesAreLeftOut() {
        assertFalse(ConfigExporter.included("undo/0a1b.undo"));
        assertFalse(ConfigExporter.included("recovery/s1/b1.rec"));
    }

    /** The one-click ShellCheck / shfmt install: binaries for this machine's OS, not configuration. */
    @Test
    void installedToolBinariesAreNotExported(@TempDir Path cfg, @TempDir Path home) throws Exception {
        for (String file : List.of(
                "settings.json",
                "plugins/tools/shellcheck/shellcheck",
                "plugins/tools/shfmt/shfmt.exe",
                "plugins/toolsmith/plugin.json")) {
            Files.createDirectories(cfg.resolve(file).getParent());
            Files.writeString(cfg.resolve(file), "x");
        }

        List<String> entries = entryNames(ConfigExporter.export(cfg, home, "1.0.0", "tester", WHEN));

        assertEquals(
                List.of("plugins/toolsmith/plugin.json", "settings.json"),
                entries.stream().sorted().toList());
        assertFalse(ConfigExporter.included("plugins/tools/shellcheck/shellcheck"));
        assertTrue(ConfigExporter.included("plugins/tools.json"), "a file named like the folder is not in it");
    }

    @Test
    void aFailedExportLeavesNoPartialZipBehind(@TempDir Path cfg, @TempDir Path home) throws Exception {
        assumeTrue(cfg.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Files.writeString(cfg.resolve("a-settings.json"), "{}");
        Path secret = Files.writeString(cfg.resolve("notes.json"), "{}");
        Files.setPosixFilePermissions(secret, PosixFilePermissions.fromString("---------"));
        assumeTrue(!Files.isReadable(secret), "running as a user that can read anything");

        assertThrows(IOException.class, () -> ConfigExporter.export(cfg, home, "1.0.0", "tester", WHEN));

        try (var left = Files.list(home)) {
            assertEquals(List.of(), left.toList(), "a truncated archive must not pass for a backup");
        }
    }

    @Test
    void theAsyncExportDoesNotBlockItsCallerAndReportsThroughTheFuture(@TempDir Path cfg, @TempDir Path home)
            throws Exception {
        SharedConfig shared = new SharedConfig(cfg, false);
        shared.load();
        shared.saveSettings();
        // An export first waits for pending config writes. Hold one up: a caller that did the export itself
        // (the FX thread, before) would be stuck here until the wait timed out.
        CountDownLatch release = new CountDownLatch(1);
        shared.writer().enqueue(cfg.resolve("notes.json"), () -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "{}".getBytes();
        });
        try {
            var export = shared.exportConfigAsync(home);
            assertFalse(export.isDone(), "returned while the export is still waiting");
            assertEquals(export, shared.exportConfigAsync(home), "a second request joins the running export");
            release.countDown();

            Path zip = export.get(30, TimeUnit.SECONDS);
            List<String> entries = entryNames(zip);
            assertTrue(entries.contains("settings.json") && entries.contains("notes.json"), "exported: " + entries);

            // A destination that does not exist: the failure arrives through the future, not as a throw.
            var failed = shared.exportConfigAsync(home.resolve("missing"));
            var thrown = assertThrows(ExecutionException.class, () -> failed.get(30, TimeUnit.SECONDS));
            assertTrue(thrown.getCause() instanceof IOException, String.valueOf(thrown.getCause()));
        } finally {
            release.countDown();
            shared.shutdown();
        }
    }

    @Test
    void anExportGoesToTheExportDirectoryWhenOneIsSetAndOtherwiseToTheHomeDirectory(
            @TempDir Path cfg, @TempDir Path dest) throws Exception {
        SharedConfig shared = new SharedConfig(cfg, false);
        shared.load();
        try {
            Path home = Path.of(System.getProperty("user.home"));
            assertEquals(home, shared.exportDirectory(), "by default an export lands in the home directory");

            shared.setExportDirectory(dest);
            assertEquals(dest, shared.exportConfig().getParent());
            assertEquals(
                    dest,
                    shared.exportConfigAsync(false).get(30, TimeUnit.SECONDS).getParent(),
                    "the command's background export follows it too");

            shared.setExportDirectory(null);
            assertEquals(home, shared.exportDirectory());
        } finally {
            shared.shutdown();
        }
    }

    @Test
    void theHttpResponseHistoryIsExportedOnlyWhenAskedFor(@TempDir Path tmp) throws Exception {
        Path cfg = Files.createDirectories(tmp.resolve(".editora"));
        Files.writeString(cfg.resolve("settings.json"), "{}");
        Files.createDirectories(cfg.resolve("http-history"));
        Files.writeString(cfg.resolve("http-history/abc.json"), "{\"responses\":[{\"url\":\"http://h/?key=FAKE\"}]}");
        Files.writeString(cfg.resolve("http-history/abc.json.lock"), "");
        for (boolean include : new boolean[] {false, true}) {
            Path dest = Files.createDirectories(tmp.resolve("home-" + include));
            Path zip = ConfigExporter.export(cfg, dest, "1.0.0", "tester", WHEN, include);
            List<String> entries = new ArrayList<>();
            try (ZipFile zf = new ZipFile(zip.toFile())) {
                zf.stream().forEach(e -> entries.add(e.getName()));
            }
            assertTrue(entries.contains("settings.json"), entries.toString());
            assertEquals(include, entries.contains("http-history/abc.json"), include + ": " + entries);
            assertFalse(entries.contains("http-history/abc.json.lock"), "a save's lock file is never exported");
        }
        Path dest = Files.createDirectories(tmp.resolve("home-default"));
        try (ZipFile zf = new ZipFile(
                ConfigExporter.export(cfg, dest, "1.0.0", "tester", WHEN).toFile())) {
            assertEquals(null, zf.getEntry("http-history/abc.json"), "left out by default");
        }
    }

    /** E10/B12: a plugin's private data goes only when asked for; the installer's own folders never. */
    @Test
    void pluginDataIsAskedForAndInstallerStagingIsNeverExported() {
        assertTrue(ConfigExporter.included("plugins/notes/plugin.json", false, false));
        assertTrue(ConfigExporter.included("plugins/notes/notes.jar", false, false));
        assertFalse(ConfigExporter.included("plugins/notes/data/token.txt", false, false));
        assertTrue(ConfigExporter.included("plugins/notes/data/token.txt", false, true));
        assertTrue(ConfigExporter.included("plugins/notes/database.txt", false, false), "only the data folder");
        for (String staging : List.of(
                "plugins/.installing-123/x.jar", "plugins/.pending-notes/plugin.json", "plugins/.remove-notes")) {
            assertFalse(ConfigExporter.included(staging, true, true), staging);
        }
        assertTrue(ConfigExporter.included("plugins/notes/data/x", false), "the copy before an import keeps it");
    }
}
