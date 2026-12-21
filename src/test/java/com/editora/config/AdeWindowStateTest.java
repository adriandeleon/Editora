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
        state.paneVisible = true; // not the default (closed on a first launch, V5): a saved choice comes back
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
            assertTrue(read.paneVisible);
            assertTrue(read.sidebarVisible);
            assertEquals(AdeWindowState.SCHEMA_VERSION, read.schemaVersion);
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void theRailLayoutIsWrittenAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        first.load();
        AdeWindowState state = new AdeWindowState();
        state.railOrder = java.util.List.of(
                "git", "diff", "plan", "terminal", "files", "runTest", "problems", "pr", "preview", "history", "debug");
        state.railHidden = java.util.List.of("debug", "history");
        state.railVisible = false;
        state.panesLeft = true;
        first.shared().saveAdeState(state);
        assertTrue(first.shared().shutdown());

        ConfigManager second = new ConfigManager(dir);
        try {
            second.load();
            AdeWindowState read = second.shared().readAdeStateAsync().get();
            assertEquals(state.railOrder, read.railOrder);
            assertEquals(java.util.List.of("history", "debug"), read.railHidden, "kept in the panes' own order");
            assertFalse(read.railVisible);
            assertTrue(read.panesLeft);
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aFileWithoutTheRailGivesTheDefaultRailOnTheRight() throws Exception {
        Files.writeString(dir.resolve("ade-state.json"), """
                {"schemaVersion": 6, "pane": "plan"}
                """);
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            AdeWindowState read = manager.shared().readAdeState();
            assertEquals(AdeWindowState.PANES, read.railOrder);
            assertEquals(java.util.List.of(), read.railHidden);
            assertTrue(read.railVisible);
            assertFalse(read.panesLeft);
            assertEquals(AdeWindowState.SCHEMA_VERSION, read.schemaVersion);
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void aHandEditedRailKeepsEveryPaneOnce() {
        AdeWindowState s = new AdeWindowState();
        // Unknown, repeated and merged panes, and most of them missing.
        s.railOrder = java.util.Arrays.asList("git", "nope", "tasks", "git", null, "files");
        s.railHidden = java.util.Arrays.asList("nope", "files", null, "files");
        s.sanitize();
        // git, plan (was tasks), files kept in that order; each missing pane goes after the one before it by default.
        assertEquals(
                java.util.List.of(
                        "diff",
                        "git",
                        "debug",
                        "plan",
                        "terminal",
                        "files",
                        "runTest",
                        "problems",
                        "pr",
                        "preview",
                        "history"),
                s.railOrder);
        assertEquals(java.util.List.of("files"), s.railHidden);
        s.railOrder = null;
        s.railHidden = null;
        s.sanitize();
        assertEquals(AdeWindowState.PANES, s.railOrder);
        assertEquals(java.util.List.of(), s.railHidden);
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
        assertTrue(written.contains("\"schemaVersion\" : " + AdeWindowState.SCHEMA_VERSION), written);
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

    /** docs/ade-projects.md, section 1: the sidebar's folds outlive the window, and a v3 file has none folded. */
    @Test
    void aVersionThreeFileReadsWithNoHeadingFoldedAndKeepsTheFoldsOnceWritten() throws Exception {
        Files.writeString(dir.resolve("ade-state.json"), """
                {"schemaVersion": 3, "width": 1400, "height": 900, "split": true, "splitChats": ["a", ""]}
                """);
        ConfigManager manager = new ConfigManager(dir);
        try {
            manager.load();
            AdeWindowState read = manager.shared().readAdeState();
            assertEquals(java.util.List.of(), read.collapsedGroups, "absent in a v3 file: every heading open");
            assertFalse(read.allProjectsOpen, "and All projects folded, as it starts");
            assertTrue(read.split, "what v3 kept stays");
            read.collapsedGroups = java.util.List.of("p:editora", "none");
            read.allProjectsOpen = true;
            manager.shared().saveAdeState(read);
        } finally {
            assertTrue(manager.shared().shutdown());
        }
        ConfigManager again = new ConfigManager(dir);
        try {
            again.load();
            AdeWindowState read = again.shared().readAdeState();
            assertEquals(java.util.List.of("p:editora", "none"), read.collapsedGroups);
            assertTrue(read.allProjectsOpen);
        } finally {
            again.shared().shutdown();
        }
    }

    /**
     * ADE UI/UX review 2026-12-11, W19: the Tasks pane is the Plan pane's now; a saved state that names it opens the Plan
     * pane, which shows its lists, not the default pane.
     */
    @Test
    void aSavedTasksPaneOpensThePlanPane() {
        AdeWindowState s = new AdeWindowState();
        s.pane = AdeWindowState.OLD_TASKS_PANE;
        s.paneVisible = true;
        s.sanitize();
        assertEquals("plan", s.pane);
        assertTrue(s.paneVisible);
        assertEquals(
                java.util.List.of(
                        "diff",
                        "plan",
                        "terminal",
                        "files",
                        "runTest",
                        "problems",
                        "pr",
                        "preview",
                        "history",
                        "git",
                        "debug"),
                AdeWindowState.PANES,
                "W20: the stripe's order, which the chords Ctrl+Alt+1…9 and 0 follow (History 9, docs/ade-history.md;"
                        + " Git 0; Debug eleventh with no key, docs/ade-debugger.md)");
    }

    /** An older build's file names a pane this one has no more (or a later build's): the first pane shows. */
    @Test
    void aPaneThisBuildDoesNotKnowOpensTheFirst() {
        AdeWindowState s = new AdeWindowState();
        s.pane = "aPaneFromALaterBuild";
        s.sanitize();
        assertEquals(AdeWindowState.PANES.getFirst(), s.pane);
    }

    @Test
    void handEditedFoldsAreCleanedAndCapped() {
        AdeWindowState s = new AdeWindowState();
        java.util.List<String> keys = new java.util.ArrayList<>(java.util.List.of("p:a", " ", "p:a", "f:/x"));
        s.collapsedGroups = keys;
        s.sanitize();
        assertEquals(java.util.List.of("p:a", "f:/x"), s.collapsedGroups);
        java.util.List<String> many = new java.util.ArrayList<>();
        for (int i = 0; i < AdeWindowState.MAX_COLLAPSED_GROUPS + 20; i++) {
            many.add("p:" + i);
        }
        s.collapsedGroups = many;
        s.sanitize();
        assertEquals(AdeWindowState.MAX_COLLAPSED_GROUPS, s.collapsedGroups.size());
        assertEquals("p:20", s.collapsedGroups.getFirst(), "the oldest are dropped");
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
