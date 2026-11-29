package com.editora.i18n;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * {@link EnglishCatalog}: a plain test reads English without loading the catalog itself. Run on its own (the fork
 * has booted no toolkit, so nothing else loaded it), the first test read the bare key before the extension.
 */
class EnglishCatalogTest {

    @Test
    void aTestThatLoadsNoCatalogStillReadsEnglish() {
        assertEquals("multipart file not found: ./a.txt", Messages.tr("http.multipart.notFound", "./a.txt"));
    }

    @Test
    void aLanguageATestChoseIsLeftAsItIs() {
        String before = Messages.current();
        try {
            Messages.init("de");
            assertFalse(EnglishCatalog.ensureLoaded());
            assertEquals("de", Messages.current());
        } finally {
            Messages.init(before);
        }
    }
}
