package com.editora.snippet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Emmet abbreviations expanded to snippet bodies, which of them Tab expands, and where one starts. */
class EmmetTest {

    private static String x(String abbreviation) {
        String body = Emmet.expand(abbreviation);
        assertTrue(body != null, "no expansion for " + abbreviation);
        return body;
    }

    @Test
    void elementsIdsClassesAttributesAndText() {
        assertEquals("<div>${1}</div>", x("div"));
        assertEquals("<div id=\"main\" class=\"a b\">${1}</div>", x("#main.a.b"));
        assertEquals("<p class=\"lead\">Hi there</p>", x("p.lead{Hi there}"));
        assertEquals("<td colspan=\"2\" title=\"x y\">${1}</td>", x("td[colspan=2 title=\"x y\"]"));
        assertEquals("<button disabled=\"${1}\">${2}</button>", x("button[disabled]"));
    }

    @Test
    void defaultAttributesAndVoidElements() {
        assertEquals("<a href=\"${1}\">${2}</a>", x("a"));
        assertEquals("<img src=\"${1}\" alt=\"${2}\">", x("img"));
        assertEquals("<input type=\"text\">", x("input"));
        assertEquals("<input type=\"email\" name=\"e\">", x("input[type=email name=e]"));
        assertEquals("<link rel=\"stylesheet\" href=\"${1}\">", x("link"));
        assertEquals("<br>", x("br"));
    }

    @Test
    void childrenSiblingsAndClimbingUp() {
        assertEquals("<div>\n\t<p>${1}</p>\n</div>", x("div>p"));
        assertEquals("<h1>${1}</h1>\n<p>${2}</p>", x("h1+p"));
        assertEquals("<div>\n\t<ul>\n\t\t<li>${1}</li>\n\t</ul>\n\t<p>${2}</p>\n</div>", x("div>ul>li^p"));
        assertEquals("<div>\n\t<p>${1}</p>\n</div>\n<footer>${2}</footer>", x("div>p^^footer"));
    }

    @Test
    void inlineChildrenStayOnTheLine() {
        assertEquals("<p><a href=\"${1}\">${2}</a></p>", x("p>a"));
        assertEquals("<span>${1}</span><em>${2}</em>", x("span+em"));
        assertEquals("<p>Read <a href=\"${1}\">more</a></p>", x("p{Read }>a{more}"));
    }

    @Test
    void repetitionNumbersAndImplicitChildren() {
        assertEquals(
                "<ul>\n\t<li class=\"item1\">${1}</li>\n\t<li class=\"item2\">${2}</li>\n\t<li class=\"item3\">${3}</li>\n</ul>",
                x("ul>li.item$*3"));
        assertEquals(
                "<ol>\n\t<li>${1}</li>\n\t<li>${2}</li>\n</ol>", x("ol>.x*2").replace(" class=\"x\"", ""));
        assertEquals("<table>\n\t<tr>\n\t\t<td>${1}</td>\n\t</tr>\n</table>", x("table>tr>td"));
        assertEquals(
                "<table>\n\t<tr>\n\t\t<td>${1}</td>\n\t</tr>\n</table>",
                x("table>.r>.c").replaceAll(" class=\"[rc]\"", ""));
        assertEquals("<select>\n\t<option>${1}</option>\n</select>", x("select>option"));
        assertEquals("<div id=\"s01\">${1}</div>\n<div id=\"s02\">${2}</div>", x("#s$$*2"));
        assertEquals("<p>3</p>\n<p>2</p>\n<p>1</p>", x("p{$@-}*3"));
        assertEquals("<p>5</p>\n<p>6</p>", x("p{$@5}*2"));
        assertEquals("<span><span class=\"x\">${1}</span></span>", x("span>.x"), "inside an inline element: a span");
    }

    @Test
    void groups() {
        // after a group, + stays where the group is: in the div, as Emmet does
        assertEquals(
                "<div>\n\t<header>${1}</header>\n\t<main>${2}</main>\n\t<footer>${3}</footer>\n</div>",
                x("div>(header+main)+footer"));
        assertEquals("<dt>${1}</dt>\n<dd>${2}</dd>\n<dt>${3}</dt>\n<dd>${4}</dd>", x("(dt+dd)*2"));
        assertEquals("<div>${1}</div>\n<p>${2}</p>", x("((div))+p"));
    }

    @Test
    void literalTextIsEscapedForTheSnippetEngine() {
        assertEquals("<a href=\"C:\\\\x\">${1}</a>", x("a[href=C:\\x]"), "a backslash stays a backslash");
        assertEquals("<p>item 1</p>", x("p{item $}"), "a $ in text is the number");
    }

    @Test
    void notAnAbbreviation() {
        assertNull(Emmet.expand(""));
        assertNull(Emmet.expand("3.14"));
        assertNull(Emmet.expand("e.g."));
        assertNull(Emmet.expand("div>"));
        assertNull(Emmet.expand("p{open"));
        assertNull(Emmet.expand("a[href"));
        assertNull(Emmet.expand("li*"));
        assertNull(Emmet.expand("(p"));
    }

    @Test
    void tabExpandsAbbreviationsNotProse() {
        assertTrue(Emmet.expandsOnTab("ul>li*3"));
        assertTrue(Emmet.expandsOnTab(".card"));
        assertTrue(Emmet.expandsOnTab("div"));
        assertTrue(Emmet.expandsOnTab("my-widget>p"), "a custom element");
        assertTrue(Emmet.expandsOnTab("!"));
        assertFalse(Emmet.expandsOnTab("hello"), "a word, not an element");
        assertFalse(Emmet.expandsOnTab("file.txt"), "file is no element");
        assertFalse(Emmet.expandsOnTab("foo>bar"));
        assertFalse(Emmet.expandsOnTab("3.14"));
    }

    /** EDIT-3: a hyphenated word in text is no abbreviation; the guide says Tab leaves {@code my-card} alone. */
    @Test
    void tabLeavesAHyphenatedWordAlone() {
        assertFalse(Emmet.expandsOnTab("self-contained"), "prose, not a custom element");
        assertFalse(Emmet.expandsOnTab("my-card"), "a lone custom element: the command expands it, Tab does not");
        assertFalse(Emmet.expandsOnTab("self-contained."), "the end of a sentence");
        assertTrue(Emmet.expandsOnTab("my-card.big"), "a custom element with an operator is an abbreviation");
        assertTrue(Emmet.expandsOnTab("ul>my-item*2"));
    }

    @Test
    void whereTheAbbreviationStarts() {
        assertEquals(4, Emmet.abbreviationStart("    ul>li*3"));
        assertEquals(3, Emmet.abbreviationStart("<p>ul>li"), "the tag's > is not an operator");
        assertEquals(12, Emmet.abbreviationStart("<a href=\"x\">span"));
        assertEquals(13, Emmet.abbreviationStart("<div class=x>ul>li"));
        assertEquals(0, Emmet.abbreviationStart("p{Hello world}"), "a space inside braces");
        assertEquals(0, Emmet.abbreviationStart("a[title=\"a b\"]"));
        assertEquals(4, Emmet.abbreviationStart("see (div+p)"));
        assertEquals(-1, Emmet.abbreviationStart("text "), "whitespace before the caret");
        assertEquals(2, Emmet.abbreviationStart("p{open"), "only what follows an unclosed brace");
    }

    @Test
    void anHtml5Page() {
        assertTrue(x("!").startsWith("<!DOCTYPE html>\n<html lang=\"${1:en}\">"));
        assertEquals("html", Emmet.snippet("ul>li").language());
    }
}
