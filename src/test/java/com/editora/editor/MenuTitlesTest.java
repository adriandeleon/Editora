package com.editora.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Menu rows drop the palette's category prefixes where the rest still reads. */
class MenuTitlesTest {

    @Test
    void aPrefixGoesWhenWhatIsLeftStillSaysWhatTheRowDoes() {
        assertEquals("Complete Statement", MenuTitles.of("Edit: Complete Statement"));
        assertEquals("Go to Line…", MenuTitles.of("Go: Go to Line…"));
        assertEquals("Surround With…", MenuTitles.of("Snippet: Surround With…"));
        assertEquals("Generate…", MenuTitles.of("LSP: Generate…"));
        assertEquals("Extraire une variable", MenuTitles.of("LSP : Extraire une variable"));
        assertEquals("Extraer variable", MenuTitles.of("LSP: extraer variable"));
        assertEquals("Snippet: Insert…", MenuTitles.of("Snippet: Insert…"), "Insert… alone says too little");
        assertEquals("Find File…", MenuTitles.of("Find File…"));
    }

    /**
     * Hindi writes its vowels as combining marks, which a letters-only prefix did not match, so "फ़ाइल: …" stayed on
     * every Hindi menu row; Chinese has no spaces, so every Chinese remainder read as one word and kept its prefix.
     */
    @Test
    void aPrefixGoesInScriptsWithMarksOrWithoutSpaces() {
        assertEquals("इस रूप में सहेजें…", MenuTitles.of("फ़ाइल: इस रूप में सहेजें…"));
        assertEquals("प्रिंट पूर्वावलोकन दिखाएँ", MenuTitles.of("प्रिंट पूर्वावलोकन: प्रिंट पूर्वावलोकन दिखाएँ"));
        assertEquals("另存为…", MenuTitles.of("文件: 另存为…"));
        assertEquals("转到行…", MenuTitles.of("Java 工具链: 转到行…"));
        assertEquals("宏: 录", MenuTitles.of("宏: 录"), "one character alone says too little");
        assertEquals("Сохранить как…", MenuTitles.of("Файл: Сохранить как…"));
    }
}
