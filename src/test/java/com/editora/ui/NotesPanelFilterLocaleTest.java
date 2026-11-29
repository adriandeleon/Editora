package com.editora.ui;

import java.util.List;
import java.util.Locale;

import com.editora.config.PersonalNote;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Notes filter folds case the same way whatever the user's locale (StringCaseLocaleUsage). */
class NotesPanelFilterLocaleTest {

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
        PersonalNote note = new PersonalNote(null, null, null, null, "SEE INDEX", List.of("TIDY"), null, 0, 0);
        assertTrue(NotesPanel.matches("/notes/INDEX.md", note, "index.md"), "the file");
        assertTrue(NotesPanel.matches("/a.md", note, "see index"), "the body");
        assertTrue(NotesPanel.matches("/a.md", note, "tidy"), "a tag");
    }
}
