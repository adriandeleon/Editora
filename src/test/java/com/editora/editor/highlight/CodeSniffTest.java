package com.editora.editor.highlight;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A tool's output or an untagged block is coloured only when it plainly is JSON, XML or HTML (docs/ade-transcript.md,
 * "Syntax colours"): a log, a test run or a sentence in brackets is not.
 */
class CodeSniffTest {

    @Test
    void jsonIsAnObjectOrArrayThatStartsAsJsonDoes() {
        assertEquals("x.json", CodeSniff.fileNameFor("  {\"id\": 1}\n"));
        assertEquals("x.json", CodeSniff.fileNameFor("{}"));
        for (String array : List.of("[1, 2]", "[-1]", "[\"a\"]", "[{}]", "[[]]", "[]", "[true]", "[false]", "[null]")) {
            assertEquals("x.json", CodeSniff.fileNameFor(array), array);
        }
        assertNull(CodeSniff.fileNameFor("[INFO] Building [done]"), "a log line");
        assertNull(CodeSniff.fileNameFor("{ status }"), "a sentence in braces");
        assertNull(CodeSniff.fileNameFor("[   ]x"), "does not end as it starts");
        assertNull(CodeSniff.fileNameFor("[ "), "too short once trimmed");
    }

    @Test
    void markupIsHtmlOrXmlByItsHead() {
        assertEquals("x.html", CodeSniff.fileNameFor("<!DOCTYPE html><html></html>"));
        assertEquals("x.html", CodeSniff.fileNameFor("<html><body/></html>"));
        assertEquals("x.xml", CodeSniff.fileNameFor("<?xml version=\"1.0\"?><a/>"));
        assertEquals("x.html", CodeSniff.fileNameFor("<div class=\"a\"><p>x</p></div>"));
        assertEquals("x.html", CodeSniff.fileNameFor("<p>hello</p>"));
        assertEquals("x.xml", CodeSniff.fileNameFor("<project><version>1</version></project>"));
        assertNull(CodeSniff.fileNameFor("<b>"), "a tag that never closes");
        assertNull(CodeSniff.fileNameFor("< 3 and > 2"), "not a tag");
    }

    @Test
    void anythingElseIsNotCode() {
        assertNull(CodeSniff.fileNameFor(null));
        assertNull(CodeSniff.fileNameFor(""));
        assertNull(CodeSniff.fileNameFor("Tests run: 12, Failures: 0"));
    }

    @Test
    void theCacheKeepsAtMostItsCharactersLeastRecentlyUsedFirst() {
        SnippetHighlighter.Cache cache = new SnippetHighlighter.Cache(10);
        cache.put("aaaa", List.of());
        cache.put("bbbb", List.of());
        cache.get("aaaa"); // used: b is now the eldest
        cache.put("cccc", List.of());
        assertEquals(2, cache.size());
        assertNull(cache.get("bbbb"), "the least recently used went");
        cache.put("x".repeat(11), List.of());
        assertNull(cache.get("x".repeat(11)), "longer than the whole cache: not kept");
        cache.clear();
        assertEquals(0, cache.size());
    }
}
