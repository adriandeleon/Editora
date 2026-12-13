package com.editora.editor.highlight;

import java.util.List;

import com.editora.editor.highlight.SnippetHighlighter.Lang;
import com.editora.editor.highlight.SnippetHighlighter.Span;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The snippet highlighter's pure parts; its queue and streams are {@code SnippetHighlighterFxTest}'s. */
class SnippetHighlighterTest {

    private static final String JAVA = """
            package com.example.demo.user;

            /** Finds users. */
            public interface UserRepository {
                // Case does not matter.
                String NAME = "users";
                long MAX = 500L;
            }
            """;

    @Test
    void aFileIsKnownByItsNameAsTheEditorKnowsIt() {
        assertNotNull(Lang.ofFile("src/main/java/Foo.java"));
        assertNotNull(Lang.ofFile("C:\\work\\pom.xml"));
        assertNull(Lang.ofFile("notes.unknownext"));
        assertNull(Lang.ofFile(null));
        assertNull(Lang.ofFile(" "));
        Lang guess = Lang.ofGuess("x.json");
        assertNotNull(guess);
        assertNotNull(guess.accepts(), "a JSON guess is checked before it is coloured");
        Lang xml = Lang.ofGuess("x.xml");
        assertNotNull(xml);
        assertNull(xml.accepts());
    }

    @Test
    void toLinesSplitsRunsThatCrossALineBreak() {
        List<List<Span>> lines = SnippetHighlighter.toLines("ab\ncd", 0, null);
        assertEquals(2, lines.size());
        assertEquals("cd", text(lines.get(1)));
    }

    private static IGrammar java() {
        IGrammar g = GrammarRegistry.shared().forFileName("UserRepository.java");
        assertNotNull(g);
        return g;
    }

    private static String text(List<Span> line) {
        StringBuilder sb = new StringBuilder();
        line.forEach(s -> sb.append(s.text()));
        return sb.toString();
    }

    private static List<String> classesOf(List<Span> line, String word) {
        for (Span s : line) {
            if (s.text().strip().equals(word)) {
                return s.classes();
            }
        }
        throw new AssertionError("no run \"" + word + "\" in " + line);
    }

    @Test
    void eachLineKeepsItsTextAndTheTokensFallOnTheirWords() {
        List<List<Span>> lines = SnippetHighlighter.tokenize(JAVA, java());
        String[] source = JAVA.split("\n", -1);
        assertEquals(source.length, lines.size());
        for (int i = 0; i < source.length; i++) {
            assertEquals(source[i], text(lines.get(i)), "line " + i);
        }
        assertEquals(List.of("keyword"), classesOf(lines.get(3), "public"));
        assertEquals(List.of("keyword"), classesOf(lines.get(3), "interface"));
        assertTrue(classesOf(lines.get(4), "// Case does not matter.").contains("comment"));
        assertEquals(List.of("string"), classesOf(lines.get(5), "\"users\""));
    }

    @Test
    void plainLinesSplitAtLineBreaksAndDropCarriageReturns() {
        List<List<Span>> lines = SnippetHighlighter.plainLines("a\r\n\nb");
        assertEquals(3, lines.size());
        assertEquals("a", text(lines.get(0)));
        assertTrue(lines.get(1).isEmpty());
        assertEquals("b", text(lines.get(2)));
    }

    @Test
    void dropCharsCutsTheRunsWhereTheIndentEnds() {
        List<Span> line = List.of(new Span("  ", List.of()), new Span("  return", List.of("keyword")));
        List<Span> cut = SnippetHighlighter.dropChars(line, 3);
        assertEquals(1, cut.size());
        assertEquals(" return", cut.get(0).text());
        assertEquals(List.of("keyword"), cut.get(0).classes());
        assertEquals(line, SnippetHighlighter.dropChars(line, 0));
    }

    @Test
    void fitsHoldsTheCaps() {
        assertFalse(SnippetHighlighter.fits(""));
        assertTrue(SnippetHighlighter.fits("x"));
        assertFalse(SnippetHighlighter.fits("x".repeat(SnippetHighlighter.MAX_CHARS + 1)));
        assertFalse(SnippetHighlighter.fits("x\n".repeat(SnippetHighlighter.MAX_LINES)));
        assertTrue(SnippetHighlighter.fits("x\n".repeat(SnippetHighlighter.MAX_LINES - 1)));
    }

    @Test
    void jsonIsOneObjectOrArrayAndNothingElse() {
        assertTrue(SnippetHighlighter.isJson("{\"a\": [1, 2, {\"b\": null}]}"));
        assertTrue(SnippetHighlighter.isJson("[1, 2]"));
        assertFalse(SnippetHighlighter.isJson("{\"a\": 1} trailing"));
        assertFalse(SnippetHighlighter.isJson("{ status }"));
        assertFalse(SnippetHighlighter.isJson("42"));
        assertFalse(SnippetHighlighter.isJson("[INFO] Building"));
    }
}
