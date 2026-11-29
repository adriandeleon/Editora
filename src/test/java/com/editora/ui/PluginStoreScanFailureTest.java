package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import com.editora.config.SharedConfig;
import com.editora.plugin.PluginDescriptor;
import com.editora.plugin.PluginManager;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The launch's plugin scan and what it may forget; removing a linked-in plugin. */
class PluginStoreScanFailureTest {

    @TempDir
    Path dir;

    @Test
    void anUnreadablePluginsFolderForgetsNoConsent() throws Exception {
        Assumptions.assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"), "needs POSIX permissions");
        SharedConfig shared = new SharedConfig(dir, false);
        shared.load();
        Path plugins = Files.createDirectories(shared.getPluginsDir());
        Path greeter = Files.createDirectories(plugins.resolve("greeter"));
        Files.writeString(greeter.resolve("plugin.json"), "{\"id\":\"greeter\",\"version\":\"1\"}");
        shared.getPluginStore().enable("greeter", "digest-1");
        shared.savePlugins();

        Files.setPosixFilePermissions(plugins, PosixFilePermissions.fromString("---------"));
        try {
            boolean unreadable;
            try (var s = Files.list(plugins)) {
                unreadable = false; // root reads it anyway: nothing to test
            } catch (IOException denied) {
                unreadable = true;
            }
            Assumptions.assumeTrue(unreadable, "the folder stays readable here (running as root?)");

            PluginManager manager = WindowManager.discoverPlugins(shared);
            assertTrue(manager.lastScanFailed());
            assertTrue(shared.getPluginStore().isEnabled("greeter"), "still enabled");
            assertEquals("digest-1", shared.getPluginStore().consent.get("greeter"), "consent kept");
        } finally {
            Files.setPosixFilePermissions(plugins, PosixFilePermissions.fromString("rwx------"));
            shared.shutdown();
        }

        SharedConfig again = new SharedConfig(dir, false);
        again.load();
        try {
            assertTrue(again.getPluginStore().isEnabled("greeter"), "nothing forgotten on disk either");
        } finally {
            again.shutdown();
        }
    }

    @Test
    void aReadablePluginsFolderStillForgetsWhatIsGone() throws Exception {
        SharedConfig shared = new SharedConfig(dir, false);
        shared.load();
        try {
            Files.createDirectories(shared.getPluginsDir());
            shared.getPluginStore().enable("gone", "d");
            PluginManager manager = WindowManager.discoverPlugins(shared);
            assertFalse(manager.lastScanFailed());
            assertFalse(shared.getPluginStore().isEnabled("gone"));
        } finally {
            shared.shutdown();
        }
    }

    /** A running plugin linked in from its source folder is not Editora's to remove, now or at the next start. */
    @Test
    void aRunningSymlinkedPluginIsNotRemovable() throws Exception {
        Path plugins = Files.createDirectories(dir.resolve("plugins"));
        Path source = Files.createDirectories(dir.resolve("dev-src"));
        Files.writeString(source.resolve("plugin.json"), "{\"id\":\"dev\",\"version\":\"1\"}");
        try {
            Files.createSymbolicLink(plugins.resolve("dev"), source);
        } catch (UnsupportedOperationException | IOException noLinks) {
            Assumptions.abort("symbolic links are not available here");
        }
        PluginManager manager = new PluginManager(plugins, id -> false);
        manager.discover();
        PluginDescriptor dev = PluginCoordinator.descriptorFor(manager.descriptors(), "dev");
        assertTrue(dev != null);
        assertEquals(PluginCoordinator.Removal.NOT_REMOVABLE, PluginCoordinator.remove(plugins, dev, true));
        assertFalse(Files.exists(plugins.resolve(".remove-dev")));
        assertTrue(Files.isSymbolicLink(plugins.resolve("dev")));
        assertTrue(Files.isRegularFile(source.resolve("plugin.json"), LinkOption.NOFOLLOW_LINKS));
    }
}
