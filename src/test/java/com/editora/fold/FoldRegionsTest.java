package com.editora.fold;

import java.util.HashSet;
import java.util.List;

import com.editora.fold.FoldRegions.Region;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoldRegionsTest {

    private static boolean hasRegion(List<Region> regions, int start, int end) {
        return regions.contains(new Region(start, end));
    }

    @Test
    void emptyTextHasNoRegions() {
        assertTrue(FoldRegions.detect("", "java").isEmpty());
        assertTrue(FoldRegions.detect(null, "java").isEmpty());
    }

    @Test
    void plaintextNeverFolds() {
        assertTrue(FoldRegions.detect("{\n}\n", "plaintext").isEmpty());
    }

    @Test
    void bracesFoldFromOpenToCloseLine() {
        String java = "class A {\n    void m() {\n        x();\n    }\n}\n";
        List<Region> regions = FoldRegions.detect(java, "java");
        assertTrue(hasRegion(regions, 0, 4), "outer class braces");
        assertTrue(hasRegion(regions, 1, 3), "inner method braces");
    }

    @Test
    void aJavaScriptRegexLiteralIsSkippedLikeAString() {
        // A backtick inside a regex used to open a template literal that swallowed every brace below it.
        String js = "function md(s) {\n  return s.split(/`/).join('');\n}\n"
                + "function count(s) {\n  return (s.match(/\\{/g) || []).length;\n}\n"
                + "function later() {\n  if (x) {\n    y();\n  }\n}\n";
        List<Region> regions = FoldRegions.detect(js, "javascript");
        assertTrue(hasRegion(regions, 0, 2), "the function holding /`/ folds");
        assertTrue(hasRegion(regions, 3, 5), "the function holding /\\{/ folds as a whole");
        assertFalse(hasRegion(regions, 4, 5), "the escaped brace opens nothing");
        assertTrue(hasRegion(regions, 6, 10), "everything below still folds");
        assertTrue(hasRegion(regions, 7, 9));

        // A slash after an operand divides; a regex after `return`, `(`, `=` or a line start is skipped.
        String division = "const a = {\n  b: x / 2 / y,\n  c: (a) / `x`.length,\n};\nconst r = /[/{]/;\nif (z) {\n}\n";
        List<Region> d = FoldRegions.detect(division, "typescript");
        assertTrue(hasRegion(d, 0, 3), "divisions do not open regexes");
        assertTrue(hasRegion(d, 5, 6), "a slash inside a regex's [class] does not end it");
        // Not in other languages: Java has no regex literals.
        assertTrue(
                FoldRegions.detect("class A {\n  int x = a /`/ b;\n}\n", "java").contains(new Region(0, 2)));
        // The block-comment pass skips regexes too: /\/*/ is not a comment opener.
        assertTrue(FoldRegions.blockComments("const re = /\\/*/;\nx();\n/* a\n b */\n", "javascript")
                .contains(new Region(2, 3)));
    }

    @Test
    void bracesOnSameLineDoNotFold() {
        List<Region> regions = FoldRegions.detect("int[] a = {1, 2, 3};\n", "java");
        assertTrue(regions.isEmpty());
    }

    @Test
    void markwhenFoldsHeaderSectionsByLevel() {
        //  0: # Outer     1: 2023: a    2: ## Inner   3: 2024: b   4: # Sibling  5: 2025: c
        String mw = "# Outer\n2023: a\n## Inner\n2024: b\n# Sibling\n2025: c\n";
        List<Region> r = FoldRegions.detect(mw, "markwhen");
        assertTrue(hasRegion(r, 0, 3), "Outer spans to just before the next same-level header");
        assertTrue(hasRegion(r, 2, 3), "Inner spans its nested block");
        assertTrue(hasRegion(r, 4, 5), "Sibling spans to EOF");
    }

    @Test
    void markwhenTagDeclIsNotAFoldableHeader() {
        // "#Travel:" (no space after #) is a tag color, not a section — must not fold.
        assertTrue(FoldRegions.detect("#Travel: blue\n2023: a\n", "markwhen").isEmpty());
    }

    @Test
    void bracesInStringsAndCommentsAreIgnored() {
        String java = "String s = \"{\";\n// }\nint x = 1;\n";
        assertTrue(FoldRegions.detect(java, "java").isEmpty());
    }

    @Test
    void jsonBracketsFold() {
        String json = "{\n  \"a\": [\n    1,\n    2\n  ]\n}\n";
        List<Region> regions = FoldRegions.detect(json, "json");
        assertTrue(hasRegion(regions, 0, 5), "object braces");
        assertTrue(hasRegion(regions, 1, 4), "array brackets");
    }

    @Test
    void xmlFoldsMatchingElements() {
        String xml = "<root>\n  <child>\n    text\n  </child>\n</root>\n";
        List<Region> regions = FoldRegions.detect(xml, "xml");
        assertTrue(hasRegion(regions, 0, 4), "root element");
        assertTrue(hasRegion(regions, 1, 3), "child element");
    }

    @Test
    void xmlSelfClosingTagsDoNotFold() {
        String xml = "<root>\n  <item/>\n</root>\n";
        List<Region> regions = FoldRegions.detect(xml, "xml");
        assertTrue(hasRegion(regions, 0, 2));
        assertFalse(hasRegion(regions, 1, 1));
    }

    @Test
    void aLongTagDoesNotOverflowTheStack() {
        // The tag pattern recursed once per character of a tag: some two thousand unquoted characters before the `>`
        // threw StackOverflowError, so the buffer never folded.
        String unquoted = "<root>\n<a " + "x".repeat(200_000) + ">\n</a>\n</root>\n";
        assertTrue(hasRegion(FoldRegions.detect(unquoted, "xml"), 0, 3));
        assertTrue(hasRegion(FoldRegions.detect(unquoted, "html"), 1, 2));
        String attributes = "<root>\n<a " + "b=\"c\" d='e' f=/g ".repeat(50_000) + "/>\n</root>\n";
        List<Region> regions = FoldRegions.detect(attributes, "xml");
        assertTrue(hasRegion(regions, 0, 2), "the many-attribute tag is self-closing: only the root folds");
        assertEquals(1, regions.size());
    }

    @Test
    void aTagEndsAtItsFirstUnquotedCloseAndASlashBeforeItSelfCloses() {
        String xml = "<root>\n<a href=/x/y q=\"/>\" r='>'>\n</a>\n<b//>\n<c/>\n</root>\n";
        List<Region> regions = FoldRegions.detect(xml, "xml");
        assertTrue(hasRegion(regions, 1, 2), "the slashes and quoted > stay inside the tag");
        assertTrue(hasRegion(regions, 0, 5), "<b//> and <c/> close themselves");
        assertEquals(2, regions.size());
    }

    @Test
    void markdownHeadingsFoldTheirSections() {
        String md = "# Title\n\nintro\n\n## Section\n\nbody\n";
        List<Region> regions = FoldRegions.detect(md, "markdown");
        // "# Title" (level 1) encompasses the nested "## Section" down to the last non-blank line (6).
        assertTrue(hasRegion(regions, 0, 6), "top heading section");
        // "## Section" (line 4) folds its own subsection to the last non-blank line (6).
        assertTrue(hasRegion(regions, 4, 6), "subsection");
    }

    @Test
    void markdownFencedCodeBlocksFold() {
        String md = "text\n```\ncode line\nmore code\n```\n";
        List<Region> regions = FoldRegions.detect(md, "markdown");
        assertTrue(hasRegion(regions, 1, 4), "fenced code block");
    }

    // --- Block comments (#727) ---

    @Test
    void multiLineBlockCommentsFold() {
        String java = "int a;\n/*\n * doc\n */\nint b;\n";
        assertTrue(hasRegion(FoldRegions.blockComments(java, "java"), 1, 3), "the /* */ span folds");
    }

    @Test
    void singleLineBlockCommentsDoNotFold() {
        assertTrue(FoldRegions.blockComments("/* one line */\n", "java").isEmpty());
    }

    @Test
    void commentMarkersInsideStringsAreNotComments() {
        String java = "String s = \"/*\";\nint a;\nString e = \"*/\";\n";
        assertTrue(FoldRegions.blockComments(java, "java").isEmpty(), "quoted /* */ is content");
    }

    @Test
    void xmlCommentsFold() {
        String xml = "<a>\n<!-- one\n two -->\n</a>\n";
        assertTrue(hasRegion(FoldRegions.blockComments(xml, "xml"), 1, 2));
        assertTrue(FoldRegions.blockComments("<a><!-- inline --></a>\n", "xml").isEmpty());
    }

    @Test
    void blockCommentsNeedALanguageWithThem() {
        assertTrue(FoldRegions.blockComments("/*\nx\n*/\n", "python").isEmpty());
        assertTrue(FoldRegions.blockComments(null, "java").isEmpty());
        assertTrue(FoldRegions.blockComments("/*\nx\n*/\n", null).isEmpty());
    }

    // --- #region markers (#727) ---

    @Test
    void markerFamiliesPairUp() {
        // Every comment style's spelling, each on its own pair of lines.
        assertTrue(hasRegion(FoldRegions.markers("//#region a\nx\n//#endregion\n", "typescript"), 0, 2), "//#region");
        assertTrue(hasRegion(FoldRegions.markers("//region a\nx\n//endregion\n", "java"), 0, 2), "//region");
        assertTrue(hasRegion(FoldRegions.markers("#region a\nx\n#endregion\n", "csharp"), 0, 2), "#region");
        assertTrue(hasRegion(FoldRegions.markers("# region a\nx\n# endregion\n", "python"), 0, 2), "# region");
        assertTrue(
                hasRegion(FoldRegions.markers("#pragma region a\nx\n#pragma endregion\n", "c"), 0, 2),
                "#pragma region");
        assertTrue(
                hasRegion(FoldRegions.markers("<!-- #region a -->\nx\n<!-- #endregion -->\n", "html"), 0, 2),
                "<!-- #region -->");
        assertTrue(hasRegion(FoldRegions.markers("--region a\nx\n--endregion\n", "sql"), 0, 2), "--region");
    }

    @Test
    void markersNestByStack() {
        String src = "//#region outer\n//#region inner\nx\n//#endregion\n//#endregion\n";
        List<Region> m = FoldRegions.markers(src, "typescript");
        assertTrue(hasRegion(m, 1, 3), "inner pairs with the nearer end");
        assertTrue(hasRegion(m, 0, 4), "outer pairs with the farther end");
    }

    @Test
    void unmatchedMarkersAreIgnored() {
        assertTrue(FoldRegions.markers("//#region only\nx\n", "typescript").isEmpty());
        assertTrue(FoldRegions.markers("x\n//#endregion only\n", "typescript").isEmpty());
    }

    @Test
    void markersAreExcludedWhereTheyCollideOrSurprise() {
        // "# region" is a legal Markdown heading named "region" — the marker reading must lose there.
        assertTrue(FoldRegions.markers("# region\nx\n# endregion\n", "markdown").isEmpty());
        assertTrue(
                FoldRegions.markers("# region\nx\n# endregion\n", "plaintext").isEmpty());
    }

    @Test
    void indentedMarkersStillMatch() {
        assertTrue(hasRegion(FoldRegions.markers("    //#region a\nx\n    //#endregion\n", "java"), 0, 2));
    }

    // --- canonical order (#727: several detectors merge) ---

    @Test
    void canonicalOrderIsInnermostFirstAndDeduped() {
        // Inner closes on the same line as outer → inner (later start) first; duplicates collapse.
        List<Region> merged = List.of(new Region(0, 5), new Region(2, 5), new Region(0, 5), new Region(1, 3));
        assertEquals(List.of(new Region(1, 3), new Region(2, 5), new Region(0, 5)), FoldRegions.canonicalOrder(merged));
    }

    @Test
    void bracesNaturalOrderIsAlreadyCanonical() {
        // The convention canonicalOrder makes explicit is what braces() has always emitted —
        // foldRecursivelyAtCaret depends on it, so the two must agree.
        String java = "class A {\n  void m() {\n    x();\n  }\n}\n";
        List<Region> natural = FoldRegions.detect(java, "java");
        assertEquals(FoldRegions.canonicalOrder(natural), natural);
    }

    // --- Typst: heading sections as well as the brace pairs of its code mode ------------------------

    /**
     * Typst folded on braces only, so a document folded at {@code #align(center)[…]} but not at a single one
     * of its sections — the structure a reader navigates by.
     */
    @Test
    void typstFoldsHeadingSections() {
        String text = "= Introduction\nprose\nmore\n\n== A list\n- one\n- two\n\n= Second\ntail\n";
        List<FoldRegions.Region> regions = FoldRegions.detect(text, "typst");

        // "= Introduction" runs to the line before "= Second", with the blank line before it trimmed off.
        assertTrue(regions.contains(new FoldRegions.Region(0, 6)), "= Introduction should fold to line 7: " + regions);
        // "== A list" nests inside it and ends at the same place.
        assertTrue(regions.contains(new FoldRegions.Region(4, 6)), "== A list should fold: " + regions);
        // The last section runs to the end of the document.
        assertTrue(regions.contains(new FoldRegions.Region(8, 9)), "= Second should fold to EOF: " + regions);
    }

    /** The brace/bracket folding Typst already had must survive alongside the heading sections. */
    @Test
    void typstStillFoldsItsDelimiterPairs() {
        String text = "#align(center)[\n  hello\n]\n\n= Section\nbody\n";
        List<FoldRegions.Region> regions = FoldRegions.detect(text, "typst");
        assertTrue(regions.contains(new FoldRegions.Region(0, 2)), "the #align bracket pair should fold: " + regions);
        assertTrue(regions.contains(new FoldRegions.Region(4, 5)), "the heading should fold too: " + regions);
    }

    /** A one-line section has nothing to hide, so it must not offer a chevron. */
    @Test
    void typstDoesNotFoldASectionWithNoBody() {
        assertTrue(FoldRegions.detect("= One\n= Two\n", "typst").isEmpty());
    }

    /** Folding and the outline share one heading scan, so a raw block cannot fold as a section either. */
    @Test
    void typstIgnoresHeadingsInsideRawBlocks() {
        String text = "```\n= Not a heading\nstill code\n```\n";
        assertTrue(
                FoldRegions.detect(text, "typst").stream().noneMatch(r -> r.startLine() == 1),
                "a heading inside a raw block must not fold");
    }

    /** A multi-line raw block folds like Markdown's fenced code; braces() cannot see one. */
    @Test
    void typstFoldsRawBlocks() {
        List<FoldRegions.Region> regions = FoldRegions.detect("intro\n```\ncode\nmore\n```\n", "typst");
        assertTrue(regions.contains(new FoldRegions.Region(1, 4)), "the raw block should fold: " + regions);
    }

    /** A one-line raw block has nothing to hide. */
    @Test
    void typstDoesNotFoldASingleLineRawBlock() {
        assertTrue(FoldRegions.detect("`x`\n", "typst").isEmpty());
    }

    @Test
    void shellFoldsItsBlocksFunctionsAndHereDocs() {
        // B4: shell had no folding at all (bash-language-server sends none either).
        String sh = """
                #!/usr/bin/env bash
                usage() {
                    cat <<EOF
                Usage: deploy HOST
                EOF
                }
                if [ -n "$1" ]; then
                    for h in "$@"; do
                        echo "$h"
                    done
                fi
                case "$1" in
                    -h)
                        usage
                        ;;
                esac
                """;
        List<Region> regions = FoldRegions.detect(sh, "shell");
        assertTrue(hasRegion(regions, 1, 5), "function " + regions);
        assertTrue(hasRegion(regions, 2, 4), "here-doc " + regions);
        assertTrue(hasRegion(regions, 6, 10), "if … fi " + regions);
        assertTrue(hasRegion(regions, 7, 9), "for … done " + regions);
        assertTrue(hasRegion(regions, 11, 15), "case … esac " + regions);
        assertTrue(hasRegion(regions, 12, 14), "a case item " + regions);
        assertEquals(6, regions.size(), regions.toString());
        assertEquals(FoldRegions.canonicalOrder(regions), regions, "innermost first, like the other detectors");
    }

    @Test
    void shellKeywordsInStringsCommentsAndHereDocsFoldNothing() {
        String sh = "echo \"if x; then\"\n# for a in b; do\ncat <<EOF\nif {\nEOF\n";
        assertEquals(List.of(new Region(2, 4)), FoldRegions.detect(sh, "shell"));
    }

    @Test
    void clojureFoldsEveryMultiLineForm() {
        String clj = "(ns demo.core\n  (:require [a.b :as b]))\n\n(defn f\n  [x]\n  {:a 1\n   :b [2\n       3]})\n";
        List<Region> regions = FoldRegions.detect(clj, "clojure");
        assertTrue(hasRegion(regions, 0, 1), "the ns form");
        assertTrue(hasRegion(regions, 3, 7), "the defn");
        assertTrue(hasRegion(regions, 5, 7), "the map");
        assertTrue(hasRegion(regions, 6, 7), "the vector");
        assertEquals(3 + 1, regions.size(), regions.toString());
    }

    @Test
    void clojureSkipsBracketsInStringsCommentsCharactersAndRegexes() {
        String clj =
                "(defn f\n  \"doc ( with\n  a paren\"\n  [x] ; ( not a form\n  (str \\( \\\" #\"[(]\" x))\n(def y 1)\n";
        List<Region> regions = FoldRegions.detect(clj, "clojure");
        assertEquals(
                List.of(new Region(0, 4)),
                regions,
                "only the defn: the docstring, comment, \\( and regex open nothing");
    }

    @Test
    void scalaFoldsBracesAndBlockComments() {
        String scala = "object A {\n  /* a\n   * b */\n  def f = {\n    1\n  }\n}\n";
        List<Region> regions = FoldRegions.detect(scala, "scala");
        assertTrue(hasRegion(regions, 0, 6), "the object braces");
        assertTrue(hasRegion(regions, 3, 5), "the method braces");
        assertEquals(List.of(new Region(1, 2)), FoldRegions.blockComments(scala, "scala"));
    }

    @Test
    void scalaSymbolLiteralsDoNotSwallowBraces() {
        String scala = "object A {\n  val s = 'sym\n  val c = '}'\n  def f = {\n    1\n  }\n}\n";
        List<Region> regions = FoldRegions.detect(scala, "scala");
        assertTrue(hasRegion(regions, 0, 6), regions.toString());
        assertTrue(hasRegion(regions, 3, 5), regions.toString());
    }

    @Test
    void scala3OptionalBracesFoldByIndentationThroughTheirEndMarker() {
        String scala = "class Shelf:\n  def add(x: Int): Unit =\n    if x > 0 then\n      println(x)\n"
                + "    total += x\n  end add\n\n  def size = 1\nend Shelf\n\nobject B:\n  val x = 1\n";
        List<Region> regions = FoldRegions.detect(scala, "scala");
        assertTrue(hasRegion(regions, 0, 8), "the class through `end Shelf`: " + regions);
        assertTrue(hasRegion(regions, 1, 5), "the method through `end add`: " + regions);
        assertTrue(hasRegion(regions, 2, 3), "the then branch: " + regions);
        assertTrue(hasRegion(regions, 10, 11), "an object with no end marker: " + regions);
        assertTrue(regions.stream().noneMatch(r -> r.startLine() == 7), "a one-line def folds nothing");
    }

    @Test
    void jsxElementsAndParenthesesFoldInJavaScript() {
        String jsx = String.join(
                "\n",
                "function A({ items }) {", // 0
                "  return (", // 1
                "    <section className=\"todos\">", // 2
                "      <ul>", // 3
                "        {items.map((item) => (", // 4
                "          <li key={item.id}>", // 5
                "            {item.text}", // 6
                "          </li>", // 7
                "        ))}", // 8
                "      </ul>", // 9
                "      <p>Don't forget</p>", // 10
                "      <Field", // 11
                "        name=\"a\"", // 12
                "      />", // 13
                "    </section>", // 14
                "  );", // 15
                "}", // 16
                "");
        List<Region> regions = FoldRegions.detect(jsx, "javascriptreact");
        assertTrue(hasRegion(regions, 1, 15), "return ( … ): " + regions);
        assertTrue(hasRegion(regions, 2, 14), "<section> … </section>: " + regions);
        assertTrue(hasRegion(regions, 3, 9), "<ul> … </ul>: " + regions);
        assertTrue(hasRegion(regions, 5, 7), "<li> … </li> inside a callback: " + regions);
        assertTrue(hasRegion(regions, 11, 13), "a self-closing tag written over lines: " + regions);
        assertTrue(hasRegion(regions, 4, 8), "the map call: " + regions);
        assertTrue(hasRegion(regions, 0, 16), "the function: " + regions);
        assertEquals(regions.size(), new HashSet<>(regions).size(), "no region twice: " + regions);
        assertTrue(FoldRegions.detect(jsx, "javascript").containsAll(regions), "a .js file reads JSX the same way");
    }

    @Test
    void aTagOpenedAndClosedOnOneLineOpensNothing() {
        assertEquals("ul", FoldRegions.jsxOpeningTag("<ul>"));
        assertEquals("", FoldRegions.jsxOpeningTag("<>"));
        assertEquals("Foo.Bar", FoldRegions.jsxOpeningTag("<Foo.Bar a={1}"));
        assertNull(FoldRegions.jsxOpeningTag("<li>one</li>"));
        assertNull(FoldRegions.jsxOpeningTag("<br />"));
        assertNull(FoldRegions.jsxOpeningTag("a < b"));
        assertNull(FoldRegions.jsxOpeningTag("</ul>"));
    }
}
