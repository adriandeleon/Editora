package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code ade-state.json} (docs/ade-launch.md): written and read back, clamped on read (SET-11), the defaults when
 * absent or unreadable, and never read by a config load that does not ask for it.
 */
class AdeWindowStateTest {

    @TempDir
    Path dir;

    @Test
    void itIsWrittenAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        first.load();
        AdeWindowState state = new AdeWindowState();
        state.x = 120.0;
        state.y = 80.0;
        state.width = 1500;
        state.height = 900;
        state.maximized = true;
        state.sidebarWidth = 300;
        state.paneWidth = 520;
        state.pane = "terminal";
        state.paneVisible = false;
        first.shared().saveAdeState(state);
        assertTrue(first.shared().shutdown());
        assertTrue(Files.isRegularFile(dir.resolve("ade-state.json")));

        ConfigManager second = new ConfigManager(dir);
        try {
            second.load();
            AdeWindowState read = second.shared().readAdeStateAsync().get();
            assertEquals(120.0, read.x);
            assertEquals(80.0, read.y);
            assertEquals(1500, read.width);
            assertEquals(900, read.height);
            assertTrue(read.maximized);
            assertEquals(300, read.sidebarWidth);
            assertEquals(520, read.paneWidth);
            assertEquals("terminal", read.pane);
            assertFalse(read.paneVisible);
            assertTrue(read.sidebarVisible);
            assertEquals(AdeWindowState.SCHEMA_VERSION, read.schemaVersion);
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aMissingFileGivesTheDefaultsAndALoadDoesNotReadIt() throws Exception {
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            assertFalse(Files.exists(dir.resolve("ade-state.json")), "an IDE launch neither reads nor writes it");
            AdeWindowState read = manager.shared().readAdeState();
            assertNull(read.x);
            assertEquals(AdeWindowState.DEFAULT_WIDTH, read.width);
            assertEquals(AdeWindowState.DEFAULT_SIDEBAR_WIDTH, read.sidebarWidth);
            assertEquals("diff", read.pane);
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void aHandEditedFileIsClampedIntoValuesTheWindowCanUse() throws Exception {
        Files.writeString(dir.resolve("ade-state.json"), """
                {"schemaVersion": 1, "x": 10, "width": 5, "height": 1e9, "sidebarWidth": -3,
                 "paneWidth": 99999, "pane": "nonsense", "maximized": true}
                """);
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            AdeWindowState read = manager.shared().readAdeState();
            assertNull(read.x, "a corner without its other half is dropped: the window is centred");
            assertNull(read.y);
            assertEquals(AdeWindowState.MIN_WIDTH, read.width);
            assertEquals(AdeWindowState.MAX_SIZE, read.height);
            assertEquals(AdeWindowState.MIN_SIDEBAR_WIDTH, read.sidebarWidth);
            assertEquals(AdeWindowState.MAX_PANE_WIDTH, read.paneWidth);
            assertEquals("diff", read.pane);
            assertTrue(read.maximized, "what was valid is kept");
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void aVersionOneFileReadsWithTheStatusBarShownAndIsWrittenAsTheCurrentVersion() throws Exception {
        Files.writeString(dir.resolve("ade-state.json"), """
                {"schemaVersion": 1, "width": 1400, "height": 900}
                """);
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            AdeWindowState read = manager.shared().readAdeState();
            assertTrue(read.statusBarVisible, "absent in a v1 file means shown, as it always was");
            assertEquals(1400, read.width);
            read.statusBarVisible = false;
            manager.shared().saveAdeState(read);
        } finally {
            assertTrue(manager.shared().shutdown());
        }
        String written = Files.readString(dir.resolve("ade-state.json"));
        assertTrue(written.contains("\"schemaVersion\" : 3"), written);
        assertTrue(written.contains("\"statusBarVisible\" : false"), written);
    }

    @Test
    void aVersionTwoFileReadsAsOneChatAndKeepsTheSplitOnceWritten() throws Exception {
        Files.writeString(dir.resolve("ade-state.json"), """
                {"schemaVersion": 2, "width": 1400, "height": 900, "statusBarVisible": false}
                """);
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            AdeWindowState read = manager.shared().readAdeState();
            assertFalse(read.split, "absent in a v2 file: one chat, as before the split view");
            assertEquals(java.util.List.of("", ""), read.splitChats);
            assertEquals(AdeWindowState.DEFAULT_SPLIT_DIVIDER, read.splitDivider);
            assertFalse(read.statusBarVisible, "what v2 kept stays");
            read.split = true;
            read.splitChats = java.util.List.of("a", "b");
            read.splitFocus = 1;
            read.splitDivider = 0.4;
            manager.shared().saveAdeState(read);
        } finally {
            assertTrue(manager.shared().shutdown());
        }
        ConfigManager again = new ConfigManager(dir);
        try {
            again.load();
            AdeWindowState read = again.shared().readAdeState();
            assertTrue(read.split);
            assertEquals(java.util.List.of("a", "b"), read.splitChats);
            assertEquals(1, read.splitFocus);
            assertEquals(0.4, read.splitDivider, 1e-9);
        } finally {
            again.shared().shutdown();
        }
    }

    @Test
    void aHandEditedSplitIsClamped() {
        AdeWindowState s = new AdeWindowState();
        s.splitDivider = 2;
        s.splitChats = java.util.List.of("same", "same", "extra");
        s.splitFocus = 7;
        s.sanitize();
        assertEquals(AdeWindowState.MAX_SPLIT_DIVIDER, s.splitDivider);
        assertEquals(java.util.List.of("same", ""), s.splitChats, "two sides, one chat on one side only");
        assertEquals(0, s.splitFocus);
        s.splitChats = java.util.List.of();
        s.splitDivider = Double.NaN;
        s.sanitize();
        assertEquals(java.util.List.of("", ""), s.splitChats);
        assertEquals(AdeWindowState.DEFAULT_SPLIT_DIVIDER, s.splitDivider);
    }

    @Test
    void aFileThatIsNotJsonGivesTheDefaults() throws Exception {
        Files.writeString(dir.resolve("ade-state.json"), "not json at all");
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            AdeWindowState read = manager.shared().readAdeState();
            assertEquals(AdeWindowState.DEFAULT_HEIGHT, read.height);
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void aNumberThatIsNotFiniteFallsBackToItsDefault() {
        assertEquals(7, AdeWindowState.clamp(Double.NaN, 1, 10, 7));
        assertEquals(7, AdeWindowState.clamp(Double.POSITIVE_INFINITY, 1, 10, 7));
        assertEquals(1, AdeWindowState.clamp(-5, 1, 10, 7));
    }
}
