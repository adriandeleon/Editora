package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.AppInfo;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsFrameBitsTest {

    @Test
    void aSettingCoveredByPartOfALongerPageLinksItsSection() {
        String docs = AppInfo.docsUrl();
        assertEquals(docs + "/languages#autocomplete", SettingsFrameBits.helpUrl("COMPLETION"));
        assertEquals(docs + "/languages#spell-checking", SettingsFrameBits.helpUrl("SPELL_CHECK"));
        assertEquals(docs + "/markdown#mermaid-diagrams", SettingsFrameBits.helpUrl("MERMAID"));
    }

    @Test
    void aPageWithItsOwnDocsLinksThatPageAndAnUnknownOneTheDocsHome() {
        assertEquals(AppInfo.docsUrl() + "/settings-sync", SettingsFrameBits.helpUrl("SYNC"));
        assertEquals(AppInfo.docsUrl(), SettingsFrameBits.helpUrl("NO_SUCH_PAGE"));
    }

    @Test
    void debuggingSettingsLinkTheDebuggingPage() {
        assertEquals(AppInfo.docsUrl() + "/debugging", SettingsFrameBits.helpUrl("DEBUG"));
    }

    @Test
    void everyLinkedPageIsInTheUserGuide() throws IOException {
        Path guide = Path.of("user-docs", "guide");
        for (String link : SettingsFrameBits.docsPages()) {
            String page = link.contains("#") ? link.substring(0, link.indexOf('#')) : link;
            Path file = guide.resolve(page + ".md");
            assertTrue(Files.isRegularFile(file), "Settings links docs page " + page + ", which user-docs/guide lacks");
        }
    }

    @Test
    void pluginsIsAlphaAndTheBetaPagesStayBeta() {
        assertEquals(SettingsFrameBits.Stage.ALPHA, SettingsWindow.Category.PLUGINS.stage);
        for (SettingsWindow.Category c : List.of(
                SettingsWindow.Category.AI_GENERAL,
                SettingsWindow.Category.AGENT,
                SettingsWindow.Category.AI,
                SettingsWindow.Category.REMOTE,
                SettingsWindow.Category.SYNC,
                SettingsWindow.Category.MCP)) {
            assertEquals(SettingsFrameBits.Stage.BETA, c.stage, c.name());
        }
        assertEquals(SettingsFrameBits.Stage.STABLE, SettingsWindow.Category.KEYMAPS.stage);
    }

    @Test
    void eachStageHasItsPillTextAndAStablePageNone() {
        assertNull(SettingsFrameBits.Stage.STABLE.pillKey());
        assertEquals("settings.alpha", SettingsFrameBits.Stage.ALPHA.pillKey());
        assertEquals("settings.beta", SettingsFrameBits.Stage.BETA.pillKey());
        Messages.init("en");
        assertEquals("Alpha", Messages.tr("settings.alpha"));
    }
}
