package com.editora.vim;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vim's regular expressions translated to Java's: what each pattern finds in a text, as {@code /} and {@code :s}
 * would in Vim 9 with {@code magic} (the default), plus the replacement string's specials.
 */
class VimPatternTest {

    /** The first match of Vim {@code pattern} in {@code text}, or null. */
    private static String find(String pattern, String text) {
        return find(pattern, text, false, false);
    }

    private static String find(String pattern, String text, boolean ignoreCase, boolean smartCase) {
        Pattern p = VimPattern.compile(pattern, ignoreCase, smartCase);
        assertNotNull(p, "compiles: " + pattern);
        Matcher m = p.matcher(text);
        return m.find() ? m.group() : null;
    }

    @Test
    void wordBoundariesAndAnchors() {
        assertEquals("ab", find("\\<ab\\>", "xab ab"));
        assertNull(find("\\<ab\\>", "xab abc"));
        assertEquals("a", find("^a", "ab"));
        assertNull(find("^b", "ab"));
        assertEquals("b", find("b$", "ab"));
        assertEquals("a^b", find("a^b", "xa^b"), "^ not at the start is a literal");
        assertEquals("a$b", find("a$b", "xa$b"), "$ not at the end is a literal");
        assertEquals("b", find("\\(^b\\)", "b"), "^ after \\( is an anchor");
        assertEquals("b", find("x\\|^b", "b"), "and after \\|");
        assertEquals("B", find("\\c^b", "B"), "and after a flag");
        assertEquals("a", find("\\(a$\\)", "ba"), "$ before \\) is an anchor");
        assertEquals("a", find("a$\\|x", "ba"));
        assertEquals("a", find("\\v(^a)", "a"));
        assertEquals("a", find("\\v(a$)", "ba"));
    }

    @Test
    void multisAndBraces() {
        assertEquals("aaa", find("a*", "aaa"));
        assertEquals("aa", find("a\\+", "aab"));
        assertEquals("a", find("ba\\=", "ba").substring(1));
        assertEquals("b", find("ba\\?", "bc"));
        assertEquals("aa", find("a\\{2}", "aaaa"));
        assertEquals("aaa", find("a\\{2,3}", "aaaa"));
        assertEquals("aaaa", find("a\\{2,}", "aaaa"));
        assertEquals("aa", find("a\\{,2}", "aaaa"));
        assertEquals("aa", find("a\\{-2,}", "aaaa"), "\\{- is lazy");
        assertEquals("", find("a\\{-}", "aaaa"));
        assertEquals("a", find("a\\{-1,}", "aaaa"));
        assertEquals("aaaa", find("a\\{}", "aaaa"));
        assertEquals("", find("a\\{-,2}", "aaaa"), "lazy up to two: as few as it can");
    }

    @Test
    void characterClasses() {
        assertEquals("12", find("\\d\\+", "ab12"));
        assertEquals("ab", find("\\D\\+", "ab12"));
        assertEquals("a_1", find("\\w\\+", " a_1 "));
        assertEquals(" ", find("\\W", "a b"));
        assertEquals(" ", find("\\s", "a b"));
        assertEquals("a", find("\\S", " a"));
        assertEquals("ab", find("\\a\\+", "1ab2"));
        assertEquals("1", find("\\A", "a1"));
        assertEquals("ab", find("\\l\\+", "ABab"));
        assertEquals("A", find("\\L", "aA"));
        assertEquals("AB", find("\\u\\+", "abAB"));
        assertEquals("a", find("\\U", "Aa"));
        assertEquals("1f", find("\\x\\+", "z1fz"));
        assertEquals("z", find("\\X", "1z"));
        assertEquals("ab_", find("\\h\\+", "ab_1"));
        assertEquals("1", find("\\H", "a1"));
        assertEquals("a\nb", find("a\\_sb", "a\nb"), "\\_s takes a line break too");
        assertEquals("a\nb", find("a\\_.b", "a\nb"));
    }

    @Test
    void bracketExpressions() {
        assertEquals("abc", find("[[:alpha:]]\\+", "1abc2"));
        assertEquals("12", find("[[:digit:]]\\+", "a12b"));
        assertEquals(" ", find("[[:space:]]", "a b"));
        assertEquals("AB", find("[[:upper:]]\\+", "abAB"));
        assertEquals("ab", find("[[:lower:]]\\+", "ABab"));
        assertEquals("b", find("[^a]", "ab"));
        assertEquals("]", find("[]]", "a]"));
        assertEquals("\t", find("[\\t]", "a\tb"));
        assertEquals("\n", find("[\\n]", "a\nb"));
        assertEquals("[", find("[[]", "a[b"), "[ inside brackets is a literal");
        assertEquals("&", find("[&]", "a&b"));
        assertEquals("-", find("[a-]", "x-"));
    }

    @Test
    void magicnessAndCaseFlags() {
        assertEquals("aab", find("\\v(a|x)+b", "aab"));
        assertEquals("aa", find("\\va{2}", "aaa"));
        assertEquals("ab", find("\\v<ab>", "x ab"));
        assertEquals("a", find("\\va=", "a"));
        assertEquals("a.b", find("\\ma\\.b", "a.b"));
        assertEquals("AB", find("\\cab", "AB"));
        assertNull(find("\\Cab", "AB", true, false));
        assertEquals("AB", find("ab", "AB", true, false));
        assertNull(find("Ab", "ab", true, true), "smartcase: an upper-case letter makes it exact");
        assertEquals("ab", find("ab", "ab", true, true));
    }

    @Test
    void aPatternJavaCannotReadIsNull() {
        assertNull(VimPattern.compile("\\(", false, false));
        assertEquals("[", find("[", "a[b"), "an unclosed [ is a literal, as in Vim");
    }

    @Test
    void replacementSpecials() {
        Matcher m = Pattern.compile("(a)(b)").matcher("ab");
        assertTrue(m.find());
        assertEquals("ba", VimPattern.expand("\\2\\1", m));
        assertEquals("[ab]", VimPattern.expand("[&]", m));
        assertEquals("&", VimPattern.expand("\\&", m));
        assertEquals("ab", VimPattern.expand("\\0", m));
        assertEquals("Ab", VimPattern.expand("\\u&", m));
        assertEquals("AB", VimPattern.expand("\\U&", m));
        assertEquals("ABb", VimPattern.expand("\\U\\1\\2\\E\\2", m));
        assertEquals("ABb", VimPattern.expand("\\U\\1\\2\\e\\2", m));
        Matcher up = Pattern.compile("AB").matcher("AB");
        assertTrue(up.find());
        assertEquals("aB", VimPattern.expand("\\l&", up));
        assertEquals("ab", VimPattern.expand("\\L&", up));
        assertEquals("a\nb", VimPattern.expand("a\\rb", m));
        assertEquals("a\tb", VimPattern.expand("a\\tb", m));
        assertEquals("x\\~y", VimPattern.withPrevious("x\\~y", "P"), "\\~ is a literal tilde, left for expand");
        assertEquals("xPy", VimPattern.withPrevious("x~y", "P"));
    }

    @Test
    void documentPatternsSeeLineBreaksAsVimsDot() {
        Pattern p = VimPattern.compile("a.b", false, false, true);
        assertNotNull(p);
        assertFalse(p.matcher("a\nb").find(), ". never takes a line break");
    }
}
