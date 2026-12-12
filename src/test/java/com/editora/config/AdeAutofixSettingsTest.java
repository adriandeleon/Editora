package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Auto-fix's settings (docs/ade-autofix.md, AF4): the defaults are what Auto-fix did before them, a v215 file reads
 * with every other choice kept, the numbers stay in their ranges and a hand edit's typo falls back to the default.
 */
class AdeAutofixSettingsTest {

    @TempDir
    Path dir;

    @Test
    void theDefaultsAreWhatAutofixDidBefore() {
        Settings s = new Settings();
        assertEquals(3, s.getAdeAutofixPerHour());
        assertEquals(3, s.getAdeAutofixStopAfter());
        assertTrue(s.isAdeAutofixConflicts());
        assertEquals(Settings.ADE_AUTOFIX_COMMENTS_WRITE, s.getAdeAutofixComments());
        assertEquals("", s.getAdeAutofixIgnoredChecks());
        assertFalse(s.isAdeAutofixNewPrs(), "off for a new pull request (D11)");
        assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, s.getAdeNotifyAutofix());
        assertEquals(Settings.ADE_NOTIFY_OFF, s.getAdeNotifyAutofixStarted());
    }

    @Test
    void numbersStayInTheirRangesAndTyposFallBack() {
        Settings s = new Settings();
        s.setAdeAutofixPerHour(0);
        assertEquals(1, s.getAdeAutofixPerHour());
        s.setAdeAutofixPerHour(99);
        assertEquals(10, s.getAdeAutofixPerHour());
        s.setAdeAutofixStopAfter(1);
        assertEquals(2, s.getAdeAutofixStopAfter());
        s.setAdeAutofixComments("everyone");
        assertEquals(Settings.ADE_AUTOFIX_COMMENTS_WRITE, s.getAdeAutofixComments());
        s.setAdeAutofixComments(null);
        assertEquals(Settings.ADE_AUTOFIX_COMMENTS_WRITE, s.getAdeAutofixComments());
        s.setAdeNotifyAutofixStarted("loudly");
        assertEquals(Settings.ADE_NOTIFY_OFF, s.getAdeNotifyAutofixStarted());
        s.setAdeAutofixIgnoredChecks(null);
        assertEquals("", s.getAdeAutofixIgnoredChecks());
        assertEquals(List.of("Risk review", "codecov/*"), Settings.globsOf(" Risk review, ,codecov/* ,"));
    }

    @Test
    void theyAreSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        s.setAdeAutofixPerHour(5);
        s.setAdeAutofixStopAfter(4);
        s.setAdeAutofixConflicts(false);
        s.setAdeAutofixComments(Settings.ADE_AUTOFIX_COMMENTS_APPS);
        s.setAdeAutofixIgnoredChecks("  Risk review, docs*  ");
        s.setAdeAutofixNewPrs(true);
        s.setAdeNotifyAutofix(Settings.ADE_NOTIFY_ALWAYS);
        s.setAdeNotifyAutofixStarted(Settings.ADE_NOTIFY_NOT_VIEWING);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            Settings read = second.load();
            assertEquals(5, read.getAdeAutofixPerHour());
            assertEquals(4, read.getAdeAutofixStopAfter());
            assertFalse(read.isAdeAutofixConflicts());
            assertEquals(Settings.ADE_AUTOFIX_COMMENTS_APPS, read.getAdeAutofixComments());
            assertEquals("Risk review, docs*", read.getAdeAutofixIgnoredChecks());
            assertTrue(read.isAdeAutofixNewPrs());
            assertEquals(Settings.ADE_NOTIFY_ALWAYS, read.getAdeNotifyAutofix());
            assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, read.getAdeNotifyAutofixStarted());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeThemGetsTheDefaultsAndKeepsEverythingElse() throws Exception {
        // A v215 file: none of the Auto-fix keys. The v215→216 step is additive.
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 215, \"keymap\": \"emacs\", \"adeNotifyDone\": \"always\"}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals(3, read.getAdeAutofixPerHour());
            assertTrue(read.isAdeAutofixConflicts());
            assertFalse(read.isAdeAutofixNewPrs());
            assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, read.getAdeNotifyAutofix());
            assertEquals("emacs", read.getKeymap(), "the user's other choices are kept");
            assertEquals(Settings.ADE_NOTIFY_ALWAYS, read.getAdeNotifyDone());
            assertEquals(
                    Settings.SCHEMA_VERSION,
                    new ObjectMapper().valueToTree(read).get("schemaVersion").asInt());
        } finally {
            manager.shared().shutdown();
        }
    }
}
