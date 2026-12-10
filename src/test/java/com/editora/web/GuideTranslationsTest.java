package com.editora.web;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which docs links go to a translated guide page on the website, and which stay English. */
class GuideTranslationsTest {

    private static final String SITE = "https://editora-project.dev";
    private static final String BASE = SITE + "/docs/v-1.2.0";
    private static final Map<String, Set<String>> PAGES =
            Map.of("de", Set.of("git", "introduction"), "zh", Set.of("faq"));

    private static String de(String url) {
        String out = GuideTranslations.translatedUrl(url, BASE, SITE, "de", PAGES);
        return out == null ? "(english)" : out;
    }

    @Test
    void aTranslatedPageGoesToItsLanguageOnTheWebsiteKeepingTheAnchor() {
        assertEquals(SITE + "/de/docs/git/", de(BASE + "/git"));
        assertEquals(SITE + "/de/docs/git/", de(BASE + "/git/"));
        assertEquals(SITE + "/de/docs/git/#staging", de(BASE + "/git#staging"));
        assertEquals(SITE + "/de/docs/git/#staging", de(BASE + "/git/#staging"));
        assertEquals(SITE + "/de/docs/git/?q=x", de(BASE + "/git?q=x"));
    }

    @Test
    void theGuideHomeIsTheLanguagesDocsRoot() {
        assertEquals(SITE + "/de/docs/", de(BASE));
        assertEquals(SITE + "/de/docs/", de(BASE + "/"));
        assertEquals(SITE + "/de/docs/#start", de(BASE + "#start"));
        assertEquals(SITE + "/de/docs/", de(BASE + "/introduction"));
    }

    @Test
    void anUntranslatedPageStaysEnglishOnePageAtATime() {
        assertEquals("(english)", de(BASE + "/faq"), "faq is translated into Chinese, not German");
        assertEquals(SITE + "/zh/docs/faq/", GuideTranslations.translatedUrl(BASE + "/faq", BASE, SITE, "zh", PAGES));
        assertNull(GuideTranslations.translatedUrl(BASE + "/git", BASE, SITE, "zh", PAGES));
        assertNull(GuideTranslations.translatedUrl(BASE + "/git", BASE, SITE, "fr", PAGES), "no French pages");
    }

    @Test
    void englishAndNonGuideLinksAreLeftAlone() {
        assertNull(GuideTranslations.translatedUrl(BASE + "/git", BASE, SITE, "en", Map.of("en", Set.of("git"))));
        assertEquals("(english)", de(BASE + "/commands/file.save"), "command pages are not guide pages");
        assertEquals("(english)", de(SITE + "/docs/v-1.1.0/git"), "another version's docs");
        assertEquals("(english)", de(SITE + "/news/"), "not the docs");
        assertEquals("(english)", de(BASE + "1/git"), "v-1.2.01 is another version");
        assertNull(GuideTranslations.translatedUrl(null, BASE, SITE, "de", PAGES));
    }

    @Test
    void theIndexParsesOneLanguagePerLine() {
        Map<String, Set<String>> parsed =
                GuideTranslations.parse("# comment\n\nde: git  faq\nzh:faq\nnot a line\nfr:\n");
        assertEquals(Map.of("de", Set.of("git", "faq"), "zh", Set.of("faq"), "fr", Set.of()), parsed);
    }

    @Test
    void theBundledIndexReadsAndNamesOnlyUiLanguages() {
        Map<String, Set<String>> index = GuideTranslations.index();
        for (String lang : index.keySet()) {
            assertTrue(com.editora.i18n.Messages.available().containsKey(lang), lang);
        }
    }

    @Test
    void untilTheWebsiteServesTranslationsEveryLinkStaysEnglish() {
        if (!GuideTranslations.WEBSITE_SERVES_TRANSLATIONS) {
            assertNull(GuideTranslations.translatedUrl(com.editora.base.AppInfo.docsUrl() + "/git"));
        }
    }
}
