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
    void everyImplicitChild() {
        assertEquals("<tbody>\n\t<tr class=\"x\">${1}</tr>\n</tbody>", x("tbody>.x"));
        for (String[] pair : new String[][] {
            {"thead", "tr"},
            {"tfoot", "tr"},
            {"optgroup", "option"},
            {"dl", "dt"},
            {"colgroup", "col"},
            {"audio", "source"},
            {"video", "source"},
            {"map", "area"},
            {"ol", "li"},
            {"em", "span"},
            {"section", "div"}
        }) {
            String body = x(pair[0] + ">.c");
            assertTrue(body.contains("<" + pair[1] + " class=\"c\""), pair[0] + " implies " + pair[1] + ": " + body);
        }
        assertEquals("<div class=\"a\">${1}</div>", x("(.a)"), "a group at the top implies nothing");
    }

    @Test
    void numberingVariants() {
        assertEquals("<p>1</p>\n<p>2</p>", x("p{$@}*2"), "@ without a number starts at 1");
        assertEquals("<p>4</p>\n<p>3</p>", x("p{$@-3}*2"), "counting down to 3");
        assertEquals("<p>007</p>", x("p{$$$@7}"));
        assertEquals("<p class=\"a-b_c1\">${1}</p>", x("p.a-b_c$"));
        assertEquals("<p id=\"x:1\">${1}</p>", x("p#x:$"));
        assertEquals("<p id=\"n1\">${1}</p>", x("p#n$@"));
    }

    @Test
    void attributeShapes() {
        assertEquals("<p title=\"a b\" lang=\"en\">${1}</p>", x("p[ title='a b'  lang=en ]"));
        assertEquals("<p>${1}</p>", x("p[]"), "no attributes at all");
        assertEquals("<a href=\"${1}\">${2}</a>", x("a[href=]"), "an empty value is a stop");
        assertEquals("<a href=\"x\">${1}</a>", x("a[href=x]"), "a value replaces the default stop");
        assertEquals("<p title=\"a\\}b\">${1}</p>", x("p[title=a}b]"), "a brace is escaped");
        assertNull(Emmet.expand("p[=x]"), "an attribute without a name");
        assertNull(Emmet.expand("p[title=\"x]"), "an unclosed quote");
        assertNull(Emmet.expand("p[a b"), "an unclosed bracket after a name");
    }

    @Test
    void namesAndOperatorsThatDoNotParse() {
        assertNull(Emmet.expand("div)"), "a ) nothing opened");
        assertNull(Emmet.expand("(a)>b"), "> after a group");
        assertNull(Emmet.expand("p*0"));
        assertNull(Emmet.expand("p*2000"));
        assertNull(Emmet.expand("p."), "a class without a name");
        assertNull(Emmet.expand("p#"), "an id without a name");
        assertNull(Emmet.expand("p.1x"), "a class starting with a digit");
        assertNull(Emmet.expand("(p]"), "a group closed by the wrong bracket");
        assertNull(Emmet.expand("1p"));
        assertNull(Emmet.snippet(""));
        assertEquals("<svg:rect>${1}</svg:rect>", x("svg:rect"));
        assertEquals("<my_el-2>${1}</my_el-2>", x("MY_el-2"), "names are lower-cased");
    }

    @Test
    void climbingPastTheTopStaysAtTheTop() {
        assertEquals("<div>\n\t<p>${1}</p>\n</div>\n<h1>${2}</h1>", x("div>p^^^h1"));
        assertEquals("<p>${1}</p>\n<h1>${2}</h1>", x("p^h1"));
    }

    @Test
    void textNextToElementsAndGroupsInsideInlineOnes() {
        assertEquals("<p><a href=\"${1}\">${2}</a><b>${3}</b></p>", x("p>(a+b)"));
        assertEquals("<p id=\"x\">t</p>", x("p#x{t}"));
        assertEquals("<div id=\"x\">t</div>", x("#x{t}"), "an id with text is an element, not text");
        assertEquals("<div title=\"t\">x</div>", x("[title=t]{x}"));
        assertEquals("hi", x("{hi}"), "bare text");
    }

    @Test
    void tabNeedsEveryElementKnown() {
        assertFalse(Emmet.expandsOnTab("ul>foo"), "an unknown child");
        assertTrue(Emmet.expandsOnTab("(div)"));
        assertTrue(Emmet.expandsOnTab("{text}"));
        assertFalse(Emmet.expandsOnTab("div)"), "does not parse");
    }

    @Test
    void whereTheAbbreviationStartsInEdgeCases() {
        assertEquals(0, Emmet.abbreviationStart("p{a{b}c}"), "nested braces");
        assertEquals(0, Emmet.abbreviationStart("a[x[y]z]"), "nested brackets");
        assertEquals(1, Emmet.abbreviationStart("(div"), "an unclosed ( is not ours");
        assertEquals(-1, Emmet.abbreviationStart("<ul"), "a tag never closed");
        assertEquals(12, Emmet.abbreviationStart("<a href='x'>span"));
        assertEquals(0, Emmet.abbreviationStart(">p"));
        assertEquals(-1, Emmet.abbreviationStart("title]"), "a ] never opened");
        assertEquals(-1, Emmet.abbreviationStart("div+p)"), "a ) never opened");
        assertEquals(-1, Emmet.abbreviationStart("<p class=x>"), "nothing after the tag");
        assertEquals(-1, Emmet.abbreviationStart(""));
    }

    @Test
    void anHtml5Page() {
        assertTrue(x("!").startsWith("<!DOCTYPE html>\n<html lang=\"${1:en}\">"));
        assertEquals("html", Emmet.snippet("ul>li").language());
    }
}
