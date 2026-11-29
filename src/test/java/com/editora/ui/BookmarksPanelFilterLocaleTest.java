package com.editora.ui;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Bookmarks filter folds case the same way whatever the user's locale (StringCaseLocaleUsage). */
class BookmarksPanelFilterLocaleTest {

    private Locale saved;

    @BeforeEach
    void turkish() {
        saved = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr"));
    }

    @AfterEach
    void restore() {
        Locale.setDefault(saved);
    }

    @Test
    void anUpperCaseIMatchesATypedLowerCaseIInTurkish() {
        // In Turkish "I" lower-cases to a dotless "ı" by default, so "INDEX" never matched a typed "index".
        assertTrue(BookmarksPanel.matches("INDEX.md", "", "index"), "the file name");
        assertTrue(BookmarksPanel.matches("a.md", "12: INIT", "init"), "the label");
    }
}
