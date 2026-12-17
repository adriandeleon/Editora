package com.editora.text;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The embedded-language scan behind HTML comments, indentation and spell checking. */
class HtmlRegionsTest {

    private static final String PAGE = "<p>x</p>\n" // 0
            + "<style>\n" // 9
            + "body { color: red; }\n"
            + "</style>\n"
            + "<script type=\"module\">\n"
            + "if (a<b) { x = '<span>'; }\n"
            + "</script>\n"
            + "<script type=\"application/ld+json\">{\"a\": 1}</script>\n"
            + "<script type=\"text/x-template\"><p>t</p></script>\n"
            + "<!-- <script> in a comment -->\n"
            + "<p>after</p>\n";

    @Test
    void theLanguageAtAnOffsetFollowsTheElementItIsIn() {
        assertEquals("html", HtmlRegions.languageAt(PAGE, PAGE.indexOf("x</p>"), "html"));
        assertEquals("css", HtmlRegions.languageAt(PAGE, PAGE.indexOf("color"), "html"));
        assertEquals("javascript", HtmlRegions.languageAt(PAGE, PAGE.indexOf("a<b"), "html"));
        assertEquals("javascript", HtmlRegions.languageAt(PAGE, PAGE.indexOf("<span>"), "html"));
        assertEquals("json", HtmlRegions.languageAt(PAGE, PAGE.indexOf("\"a\""), "html"));
        assertEquals("html", HtmlRegions.languageAt(PAGE, PAGE.indexOf("<p>t"), "html"), "a template script");
        assertEquals("html", HtmlRegions.languageAt(PAGE, PAGE.indexOf("in a comment"), "html"));
        assertEquals("html", HtmlRegions.languageAt(PAGE, PAGE.indexOf("after"), "html"));
        assertEquals("java", HtmlRegions.languageAt("int x;", 2, "java"), "not HTML: unchanged");
    }

    @Test
    void phpBlocksAreCodeAndTheRestIsHtml() {
        String php = "<p>hello</p>\n<?php\necho 1;\n?>\n<div><?= $x ?></div>\n<script>var a;</script>";
        assertEquals("html", HtmlRegions.languageAt(php, 3, "php"));
        assertEquals("php", HtmlRegions.languageAt(php, php.indexOf("echo"), "php"));
        assertEquals("php", HtmlRegions.languageAt(php, php.indexOf("$x"), "php"));
        assertEquals("javascript", HtmlRegions.languageAt(php, php.indexOf("var"), "php"));
        assertEquals("html", HtmlRegions.languageAt(php, php.indexOf("<div>"), "php"));
    }

    @Test
    void chosenElementsAndAttributesAreReported() {
        String html = "<p>Use <code>cnst</code> and <img alt=\"a lgo\" src=x.png> <a title='Clik'>x</a>"
                + " <pre><code>raw</code></pre></p>";
        List<HtmlRegions.Region> regions =
                HtmlRegions.scan(html, false, html.length(), Set.of("code", "pre"), Set.of("alt", "title"));
        assertTrue(contains(regions, html, HtmlRegions.Kind.ELEMENT, "cnst"));
        assertTrue(contains(regions, html, HtmlRegions.Kind.ELEMENT, "<code>raw</code>"));
        assertTrue(contains(regions, html, HtmlRegions.Kind.ATTRIBUTE, "a lgo"));
        assertTrue(contains(regions, html, HtmlRegions.Kind.ATTRIBUTE, "Clik"));
        assertFalse(contains(regions, html, HtmlRegions.Kind.ATTRIBUTE, "x.png"), "src is not asked for");
    }

    @Test
    void aTagMentionedInACommentOpensNothing() {
        String html = "<!-- drop the <pre> wrapper -->\n<p>Speling</p>";
        List<HtmlRegions.Region> regions = HtmlRegions.scan(html, false, html.length(), Set.of("pre"), Set.of());
        assertEquals(1, regions.size());
        assertEquals(HtmlRegions.Kind.COMMENT, regions.get(0).kind());
    }

    @Test
    void embeddedBeforeReadsBackToTheNearestScriptOrStyle() {
        String html = "<style>\na {\n</style>\n<script>\nfunction f() {\n";
        int[] start = new int[1];
        assertEquals("javascript", HtmlRegions.embeddedBefore(html, html.length(), start));
        assertEquals(html.indexOf("<script>") + "<script>".length(), start[0]);
        assertEquals("css", HtmlRegions.embeddedBefore(html, html.indexOf("</style>"), null));
        assertNull(HtmlRegions.embeddedBefore(html, html.indexOf("<script>"), null), "after a closed style");
        assertNull(HtmlRegions.embeddedBefore("<!-- <script> -->\nx", 19, null), "in a comment");
        assertNull(HtmlRegions.embeddedBefore("<script type=\"text/x-template\">\n<p>", 34, null));
    }

    @Test
    void theElementTableIsCaseInsensitive() {
        assertTrue(HtmlElements.isVoid("BR"));
        assertTrue(HtmlElements.isRawText("Script"));
        assertTrue(HtmlElements.isVerbatim("pre"));
        assertFalse(HtmlElements.isRawText("pre"), "a <pre> holds markup");
        assertTrue(HtmlElements.hasOptionalEnd("LI"));
        assertEquals(Set.of("li", "p"), HtmlElements.impliedEnds("li"));
        assertNull(HtmlElements.impliedEnds("span"));
        assertTrue(HtmlElements.isHtmlLanguage("html-template"));
        assertTrue(HtmlElements.isHtmlLanguage("handlebars"));
        assertFalse(HtmlElements.isHtmlLanguage("xml"));
    }

    /**
     * The scan of {@code text} as {@code KIND:name:content} strings. The same scan over a {@link StringBuilder} (a
     * document's text as the editor hands it over, not a {@link String}) must find the same regions.
     */
    private static List<String> found(String text, boolean php, Set<String> elements, Set<String> attributes) {
        List<HtmlRegions.Region> regions = HtmlRegions.scan(text, php, text.length(), elements, attributes);
        assertEquals(
                regions,
                HtmlRegions.scan(new StringBuilder(text), php, text.length(), elements, attributes),
                "a CharSequence scans as its String does");
        return regions.stream()
                .map(r -> r.kind() + ":" + r.name() + ":" + text.substring(r.start(), r.end()))
                .toList();
    }

    private static List<String> found(String text) {
        return found(text, false, Set.of(), Set.of());
    }

    @Test
    void whatIsNeverClosedRunsToTheEnd() {
        assertEquals(List.of("COMMENT::<!-- open"), found("<p>a<!-- open"));
        assertEquals(List.of("PHP:php: echo 1;"), found("<p><?php echo 1;", true, Set.of(), Set.of()));
        assertEquals(List.of(), found("<?xml version=\"1.0\"", false, Set.of(), Set.of()), "not PHP: skipped");
        assertEquals(List.of("SCRIPT:script:var a = 1;"), found("<script>var a = 1;"));
        assertEquals(List.of("STYLE:style:a { color: red }"), found("<style>a { color: red }"));
        assertEquals(List.of(), found("<![CDATA[ <code>x</code>", false, Set.of("code"), Set.of()));
        assertEquals(List.of(), found("<!DOCTYPE html", false, Set.of("code"), Set.of()));
    }

    @Test
    void cdataDoctypeAndXmlDeclarationsOpenNothing() {
        assertEquals(
                List.of("ELEMENT:code:y"),
                found(
                        "<?xml version=\"1.0\"?><!DOCTYPE html><![CDATA[<code>x</code>]]><code>y</code>",
                        false,
                        Set.of("code"),
                        Set.of()));
    }

    @Test
    void phpBlocksStartAfterTheirOpener() {
        assertEquals(
                List.of("PHP:php: $a ", "PHP:php: $b ", "PHP:php: $c ", "PHP:php:ph"),
                found("<?= $a ?><?PHP $b ?><? $c ?><?ph", true, Set.of(), Set.of()));
        assertEquals(
                List.of("ATTRIBUTE:title:t"),
                found("<a <?= $u ?> title=\"t\">x</a>", true, Set.of(), Set.of("title")),
                "a PHP block inside a start tag is skipped");
        assertEquals(List.of(), found("<a <?= $u", true, Set.of(), Set.of("title")), "never closed");
    }

    @Test
    void aStrayLessThanIsText() {
        assertEquals(List.of(), found("a < b, a </ b, 1 <2 and a final <"));
        assertEquals(List.of("ELEMENT:code:x"), found("</ <code>x</code>", false, Set.of("code"), Set.of()));
    }

    @Test
    void anEndTagClosesWhatWasLeftOpenInsideIt() {
        assertEquals(
                List.of("ELEMENT:pre:<code>x"),
                found("<pre><code>x</pre> </code>", false, Set.of("pre", "code"), Set.of()));
        assertEquals(
                List.of("ELEMENT:code:a"),
                found("</pre><code>a</code></code>", false, Set.of("pre", "code"), Set.of()),
                "an end tag nothing opened closes nothing");
    }

    @Test
    void selfClosingAndVoidElementsOpenNothing() {
        assertEquals(List.of(), found("<script src=\"a.js\"/><p>not script</p>"));
        assertEquals(List.of(), found("<code/>x</code>", false, Set.of("code"), Set.of()));
        assertEquals(List.of(), found("<br>x</br>", false, Set.of("br"), Set.of()));
        assertEquals(
                List.of("ELEMENT:textarea:a <b> c"),
                found("<textarea>a <b> c</textarea>", false, Set.of("textarea"), Set.of()),
                "a raw-text element asked for");
        assertEquals(List.of(), found("<title>a <b></title>"), "a raw-text element not asked for");
    }

    @Test
    void aRawTextElementEndsOnlyAtItsOwnEndTag() {
        assertEquals(List.of("SCRIPT:script:a </scripts> b </b>"), found("<script>a </scripts> b </b></SCRIPT >after"));
        assertEquals(List.of("STYLE:style:x"), found("<style>x</style"), "an end tag at the very end");
    }

    @Test
    void attributeValuesInEveryShape() {
        String html = "<img alt = \"spaced\" title=bare data-x='q' alt=\"\" =stray / alt=unclosed>";
        assertEquals(
                List.of("ATTRIBUTE:alt:spaced", "ATTRIBUTE:title:bare", "ATTRIBUTE:alt:unclosed"),
                found(html, false, Set.of(), Set.of("alt", "title")));
        assertEquals(List.of("ATTRIBUTE:alt:open>"), found("<img alt=\"open>", false, Set.of(), Set.of("alt")));
        assertEquals(List.of(), found("<img alt=", false, Set.of(), Set.of("alt")), "no value at the end");
        assertEquals(List.of(), found("<img alt =   ", false, Set.of(), Set.of("alt")));
        assertEquals(List.of(), found("<input disabled checked>", false, Set.of(), Set.of("disabled")));
        assertEquals(
                List.of("ELEMENT:my-el_a:b.c:x"),
                found("<my-el_a:b.c>x</my-el_a:b.c>", false, Set.of("my-el_a:b.c"), Set.of()),
                "every name character");
    }

    @Test
    void theScriptTypeDecidesTheKind() {
        for (String js : List.of(
                "",
                " ",
                "module",
                "text/javascript",
                "application/ecmascript",
                "text/jscript",
                "text/babel",
                "TEXT/JSX")) {
            assertEquals(HtmlRegions.Kind.SCRIPT, HtmlRegions.scriptKindOf("<script type=\"" + js + "\">"), js);
        }
        for (String data : List.of("application/json", "application/ld+json", "importmap", "speculationrules")) {
            assertEquals(HtmlRegions.Kind.DATA, HtmlRegions.scriptKindOf("<script type='" + data + "'>"), data);
        }
        assertEquals(HtmlRegions.Kind.OTHER_SCRIPT, HtmlRegions.scriptKindOf("<script type=text/x-template>"));
        assertEquals(HtmlRegions.Kind.SCRIPT, HtmlRegions.scriptKindOf("<script defer>"));
        assertEquals("json", HtmlRegions.languageOf(HtmlRegions.Kind.DATA));
        assertEquals("php", HtmlRegions.languageOf(HtmlRegions.Kind.PHP));
        assertEquals("html", HtmlRegions.languageOf(HtmlRegions.Kind.OTHER_SCRIPT));
    }

    @Test
    void theInnermostRegionHoldsAnOffset() {
        HtmlRegions.Region outer = new HtmlRegions.Region(0, 10, HtmlRegions.Kind.ELEMENT, "pre");
        HtmlRegions.Region inner = new HtmlRegions.Region(2, 5, HtmlRegions.Kind.ELEMENT, "code");
        HtmlRegions.Region late = new HtmlRegions.Region(20, 30, HtmlRegions.Kind.COMMENT, "");
        assertEquals(inner, HtmlRegions.at(List.of(outer, inner, late), 3));
        assertEquals(inner, HtmlRegions.at(List.of(inner, outer), 3), "in either order");
        assertEquals(outer, HtmlRegions.at(List.of(outer, inner), 7));
        assertEquals(outer, HtmlRegions.at(List.of(outer, inner), 0));
        assertNull(HtmlRegions.at(List.of(outer, inner), 10), "the end is outside");
        assertNull(HtmlRegions.at(List.of(), 0));
    }

    @Test
    void embeddedBeforeOverAnyCharSequence() {
        StringBuilder html = new StringBuilder("<p>a < b</p><!-- <style> --><style media=x>\na {");
        assertEquals("css", HtmlRegions.embeddedBefore(html, html.length(), null));
        assertNull(HtmlRegions.embeddedBefore(new StringBuilder("<script type=\"x"), 10, null), "in the start tag");
        assertNull(HtmlRegions.embeddedBefore("<script>a</script>\nb", 20, null), "the script is closed");
        assertNull(HtmlRegions.embeddedBefore("a < b <", 7, null), "no tag, only less-thans");
        assertNull(HtmlRegions.embeddedBefore("", 0, null));
        assertEquals("javascript", HtmlRegions.embeddedBefore("<script type=module>\nx", 22, null));
        assertNull(HtmlRegions.embeddedBefore("<script type=\"application/json\">{", 33, null), "data, not code");
    }

    @Test
    void theOpenScriptOrStyleAtTheEnd() {
        HtmlRegions.RawOpen open =
                HtmlRegions.scriptOrStyleBefore(new StringBuilder("<p>\n<SCRIPT type=module>\nlet a"));
        assertEquals(new HtmlRegions.RawOpen("script", 4, 24, "javascript"), open);
        assertEquals(
                new HtmlRegions.RawOpen("style", 17, 24, "css"),
                HtmlRegions.scriptOrStyleBefore("<script></script><style>\n"),
                "a style after a closed script");
        assertEquals(
                null,
                HtmlRegions.scriptOrStyleBefore("<script type=\"text/x-template\">")
                        .language(),
                "a template is no language");
        assertNull(HtmlRegions.scriptOrStyleBefore("<script src=a.js />"), "self-closing opens nothing");
        assertNull(HtmlRegions.scriptOrStyleBefore("<script type="), "still in the start tag");
        assertNull(HtmlRegions.scriptOrStyleBefore("<style></style>x"));
        assertNull(HtmlRegions.scriptOrStyleBefore("<!-- <script> -->x"), "in a comment");
        assertNull(HtmlRegions.scriptOrStyleBefore("<scripts>x"), "another element");
        assertNull(HtmlRegions.scriptOrStyleBefore("<scr"), "too short to be one");
        assertNull(HtmlRegions.scriptOrStyleBefore("plain"));
    }

    @Test
    void afterTheLastScriptOrStyleTag() {
        assertEquals(0, HtmlRegions.afterScriptsAndStyles("<p>no scripts</p>"));
        String html = "<style>a{}</style><pre>";
        assertEquals(html.indexOf("<pre>"), HtmlRegions.afterScriptsAndStyles(new StringBuilder(html)));
        assertEquals(8, HtmlRegions.afterScriptsAndStyles("<script>'<pre>'"));
        assertEquals(9, HtmlRegions.afterScriptsAndStyles("<script x"), "a tag never closed ends with the text");
    }

    private static boolean contains(List<HtmlRegions.Region> regions, String text, HtmlRegions.Kind kind, String body) {
        return regions.stream()
                .anyMatch(r ->
                        r.kind() == kind && text.substring(r.start(), r.end()).equals(body));
    }
}
