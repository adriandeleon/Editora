package com.editora.text;

import java.util.List;
import java.util.Set;

import com.editora.text.HtmlRegions.Kind;
import com.editora.text.HtmlRegions.Region;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The edges of {@link HtmlRegions}' lexical pass: what is never closed runs to the end, what a tag's attributes look
 * like when they are odd, PHP inside a tag, and text that is not a {@code String}.
 */
class HtmlRegionsMoreTest {

    /** The regions of a full scan, each as {@code KIND name "text"}. */
    private static List<String> scan(CharSequence text, boolean php, Set<String> elements, Set<String> attributes) {
        return HtmlRegions.scan(text, php, text.length(), elements, attributes).stream()
                .map(r -> r.kind() + " " + r.name() + " \"" + text.subSequence(r.start(), r.end()) + "\"")
                .toList();
    }

    private static List<String> scan(CharSequence text, boolean php) {
        return scan(text, php, Set.of(), Set.of());
    }

    // --- what is never closed runs to the end of the text ---------------------------------------------------

    @Test
    void anUnclosedCommentRunsToTheEnd() {
        assertEquals(List.of("COMMENT  \"<!-- open <style>\""), scan("<!-- open <style>", false));
    }

    @Test
    void anUnclosedPhpBlockRunsToTheEnd() {
        assertEquals(List.of("PHP php \" echo 1;\""), scan("<?php echo 1;", true));
        assertEquals(List.of("PHP php \" $x\""), scan("<?= $x", true));
        assertEquals(List.of("PHP php \" echo 1 \""), scan("<? echo 1 ?>", true), "a short open tag");
        assertEquals(List.of("PHP php \"p\""), scan("<?p", true), "too short to be <?php");
        assertEquals(List.of("PHP php \"\""), scan("<?", true));
    }

    @Test
    void aProcessingInstructionIsSkippedWhenTheTextIsNotPhp() {
        assertEquals(List.of("ELEMENT p \"x\""), scan("<?xml version=\"1.0\"?><p>x</p>", false, Set.of("p"), Set.of()));
        assertEquals(List.of(), scan("<?xml version=\"1.0\" <style>", false), "never closed: the rest is skipped");
    }

    @Test
    void cdataAndDeclarationsAreSkippedWhole() {
        assertEquals(
                List.of("STYLE style \"a{}\""),
                scan("<![CDATA[<script>x]]><style>a{}</style>", false),
                "a script in CDATA is text");
        assertEquals(List.of(), scan("<![CDATA[<style>a{}</style>", false), "unclosed CDATA hides the rest");
        assertEquals(List.of("STYLE style \"x\""), scan("<!DOCTYPE html><style>x</style>", false));
        assertEquals(List.of(), scan("<!DOCTYPE html", false), "an unclosed declaration");
    }

    @Test
    void anUnclosedScriptOrStyleRunsToTheEnd() {
        assertEquals(List.of("SCRIPT script \"let a\""), scan("<script>let a", false));
        assertEquals(List.of("SCRIPT script \"x</sc\""), scan("<script>x</sc", false), "a partial end tag is content");
        assertEquals(
                List.of("SCRIPT script \"x\""), scan("<script>x</script", false), "an end tag cut off at its name");
        assertEquals(
                List.of("SCRIPT script \"a</scripts>b\""),
                scan("<script>a</scripts>b</script>", false),
                "</scripts> does not end a script");
    }

    // --- stray characters ---------------------------------------------------------------------------------

    @Test
    void aLessThanThatStartsNoTagIsText() {
        assertEquals(List.of(), scan("x <", false));
        assertEquals(List.of(), scan("a</", false));
        assertEquals(List.of("STYLE style \"s\""), scan("</ p></1><style>s</style>", false));
    }

    // --- chosen elements ------------------------------------------------------------------------------------

    @Test
    void closingAnElementClosesWhatWasLeftOpenInsideIt() {
        assertEquals(
                List.of("ELEMENT pre \"<code>x\""),
                scan("<pre><code>x</pre> <code>y", false, Set.of("pre", "code"), Set.of()));
    }

    @Test
    void selfClosingVoidAndUnfinishedTagsOpenNothing() {
        assertEquals(List.of(), scan("<code/>x</code>", false, Set.of("code"), Set.of()));
        assertEquals(List.of(), scan("<br>x</br>", false, Set.of("br"), Set.of()));
        assertEquals(List.of(), scan("<code class", false, Set.of("code"), Set.of()));
        assertEquals(
                List.of("STYLE style \"s\""),
                scan("<script src=\"a.js\"/><style>s</style>", false),
                "a self-closed script holds nothing");
    }

    @Test
    void aRawTextElementIsReportedOnlyWhenAskedFor() {
        assertEquals(
                List.of("ELEMENT textarea \"Speling <b>\""),
                scan("<textarea>Speling <b></textarea>", false, Set.of("textarea"), Set.of()));
        assertEquals(List.of(), scan("<title>Speling <b></title><p>", false), "not asked for");
    }

    @Test
    void elementNamesTakeDashesUnderscoresColonsAndDots() {
        assertEquals(
                List.of("ELEMENT x-a \"1\"", "ELEMENT x_b \"2\"", "ELEMENT x:c \"3\"", "ELEMENT x.d \"4\""),
                scan(
                        "<x-a>1</x-a><x_b>2</x_b><x:c>3</x:c><x.d>4</x.d>",
                        false,
                        Set.of("x-a", "x_b", "x:c", "x.d"),
                        Set.of()));
    }

    // --- attributes -----------------------------------------------------------------------------------------

    @Test
    void attributeValuesQuotedUnquotedAndSpacedAroundTheEquals() {
        assertEquals(
                List.of("ATTRIBUTE a \"x\"", "ATTRIBUTE b \"y\"", "ATTRIBUTE c \"z\""),
                scan("<p a = 'x' b= \"y\" c=z>", false, Set.of(), Set.of("a", "b", "c")));
        assertEquals(List.of(), scan("<img alt=\"\">", false, Set.of(), Set.of("alt")), "an empty value");
        assertEquals(
                List.of("ATTRIBUTE title \"abc\""),
                scan("<p title=\"abc", false, Set.of(), Set.of("title")),
                "an unclosed quote runs to the end");
        assertEquals(List.of("ATTRIBUTE a \"b\""), scan("<p a=b", false, Set.of(), Set.of("a")));
        assertEquals(
                List.of("ATTRIBUTE id \"q\""),
                scan("<br clear/ disabled id=q>", false, Set.of(), Set.of("id")),
                "names without values");
    }

    @Test
    void aTagCutOffInsideAnAttributeEndsTheScan() {
        assertEquals(List.of(), scan("<p a=", false, Set.of(), Set.of("a")));
        assertEquals(List.of(), scan("<p a = ", false, Set.of(), Set.of("a")));
        assertEquals(List.of(), scan("<p a ", false, Set.of(), Set.of("a")));
        assertEquals(List.of(), scan("<p a", false, Set.of(), Set.of("a")));
    }

    @Test
    void aPhpBlockInsideATagIsSkippedOnlyInPhp() {
        String tag = "<div <?php echo $c ?> class=\"x\">t</div><?php y();";
        assertEquals(
                List.of("ATTRIBUTE class \"x\"", "ELEMENT div \"t\"", "PHP php \" y();\""),
                scan(tag, true, Set.of("div"), Set.of("class")));
        assertEquals(List.of(), scan("<div <?php echo", true, Set.of("div"), Set.of()), "never closed");
        assertEquals(
                List.of("ATTRIBUTE class \"x\""),
                scan("<div <b class=x>t", true, Set.of(), Set.of("class")),
                "a '<' that opens no PHP block is an attribute name");
        assertEquals(
                List.of(),
                scan("<div <?x?> id=y>", false, Set.of(), Set.of("id")),
                "not PHP: the tag ends at the '>' of '?>'");
    }

    // --- script kinds ---------------------------------------------------------------------------------------

    @Test
    void aScriptsKindFollowsItsType() {
        for (String js : List.of(
                " ", "module", "text/javascript", "application/ECMAScript", "text/jscript", "text/babel", "text/jsx")) {
            assertEquals(Kind.SCRIPT, HtmlRegions.scriptKind(js), js);
        }
        for (String data : List.of("application/json", "application/ld+json", "importmap", "speculationrules")) {
            assertEquals(Kind.DATA, HtmlRegions.scriptKind(data), data);
        }
        assertEquals(Kind.OTHER_SCRIPT, HtmlRegions.scriptKind("text/x-template"));
        assertEquals(Kind.SCRIPT, HtmlRegions.scriptKind(null));
        assertEquals(Kind.DATA, HtmlRegions.scriptKindOf("<script type=\"importmap\">"));
        assertEquals(Kind.SCRIPT, HtmlRegions.scriptKindOf("<script>"));
    }

    // --- the innermost region -------------------------------------------------------------------------------

    @Test
    void theSmallestRegionHoldingAnOffsetWins() {
        Region big = new Region(0, 10, Kind.ELEMENT, "pre");
        Region small = new Region(2, 5, Kind.ELEMENT, "code");
        assertEquals(small, HtmlRegions.at(List.of(big, small), 3));
        assertEquals(small, HtmlRegions.at(List.of(small, big), 3));
        assertEquals(big, HtmlRegions.at(List.of(small, big), 7));
        assertEquals(big, HtmlRegions.at(List.of(small, big), 0));
        assertNull(HtmlRegions.at(List.of(small, big), 10), "the end is exclusive");
    }

    // --- reading backwards ----------------------------------------------------------------------------------

    @Test
    void embeddedBeforeOnTextThatEndsInALessThan() {
        assertNull(HtmlRegions.embeddedBefore("a<", 2, null));
        assertNull(HtmlRegions.embeddedBefore("a</", 3, null));
        assertNull(HtmlRegions.embeddedBefore("plain", 3, null));
    }

    @Test
    void embeddedBeforeIsNullInsideTheStartTag() {
        assertNull(HtmlRegions.embeddedBefore("<script type=\"module\">", 5, null), "the caret is in the tag");
        assertNull(HtmlRegions.embeddedBefore("<script type='x", 15, null), "the tag never ends");
    }

    @Test
    void embeddedBeforeReadsAStringBuilderToo() {
        int[] start = new int[1];
        StringBuilder afterComment = new StringBuilder("<!-- c --><style>\na {");
        assertEquals("css", HtmlRegions.embeddedBefore(afterComment, afterComment.length(), start));
        assertEquals(17, start[0]);
        StringBuilder inComment = new StringBuilder("<!-- <style> -->\na {");
        assertNull(HtmlRegions.embeddedBefore(inComment, inComment.length(), null));
        StringBuilder openComment = new StringBuilder("<!-- <style>\na {");
        assertNull(HtmlRegions.embeddedBefore(openComment, openComment.length(), null), "a comment never closed");
    }

    @Test
    void scriptOrStyleBeforeEdges() {
        assertEquals(
                new HtmlRegions.RawOpen("script", 0, 8, "javascript"), HtmlRegions.scriptOrStyleBefore("<script>a<"));
        assertNull(HtmlRegions.scriptOrStyleBefore("<script src='a"), "still in the start tag");
        assertNull(HtmlRegions.scriptOrStyleBefore("<script src=a.js />"), "a self-closed script opens nothing");
        assertEquals(
                new HtmlRegions.RawOpen("script", 0, 31, null),
                HtmlRegions.scriptOrStyleBefore("<script type=\"text/x-template\">\n<p>"));
        assertNull(HtmlRegions.scriptOrStyleBefore("<!-- <script> -->x"), "a script in a comment");
        assertNull(HtmlRegions.scriptOrStyleBefore("<scripts>x"), "another element's name");
        assertEquals(
                new HtmlRegions.RawOpen("style", 10, 17, "css"),
                HtmlRegions.scriptOrStyleBefore(new StringBuilder("<!-- c --><style>a {")));
    }

    @Test
    void afterScriptsAndStylesSkipsLookalikes() {
        assertEquals(0, HtmlRegions.afterScriptsAndStyles("<scripts>x"));
        assertEquals(16, HtmlRegions.afterScriptsAndStyles("<style>a</style><p>"));
        assertEquals(0, HtmlRegions.afterScriptsAndStyles("<!-- <style> --><p>"));
    }

    // --- text that is not a String ----------------------------------------------------------------------------

    @Test
    void aStringBuilderScansLikeAString() {
        String page = "<!-- c --><script>x</script><!-- open";
        assertEquals(scan(page, false), scan(new StringBuilder(page), false));
        assertEquals(
                List.of("COMMENT  \"<!-- c -->\"", "SCRIPT script \"x\"", "COMMENT  \"<!-- open\""),
                scan(new StringBuilder(page), false));
    }
}
