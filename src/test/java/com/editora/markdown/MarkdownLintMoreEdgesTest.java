package com.editora.markdown;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The rules of {@link MarkdownLintMore} on the shapes the main tests leave out: one rule of a pair turned off, a
 * construct inside a container, emphasis and code spans next to punctuation, and link destinations that are not
 * paths.
 */
class MarkdownLintMoreEdgesTest {

    private static final MarkdownLintOptions DEFAULTS = MarkdownLintOptions.DEFAULT;

    /** The diagnostics of rule {@code code} only, as {@code line:column+length}. */
    private static List<String> of(String code, String md) {
        return of(code, md, DEFAULTS, Set.of());
    }

    private static List<String> of(String code, String md, MarkdownLintOptions options) {
        return of(code, md, options, Set.of());
    }

    private static List<String> of(String code, String md, Set<String> disabled) {
        return of(code, md, DEFAULTS, disabled);
    }

    private static List<String> of(String code, String md, MarkdownLintOptions options, Set<String> disabled) {
        return MarkdownLint.lint(md, disabled, options).stream()
                .filter(d -> d.code().equals(code))
                .map(d -> d.line() + ":" + d.column() + "+" + d.length())
                .toList();
    }

    private static MarkdownLintOptions with(String code, String option, Object value) {
        return DEFAULTS.with(code, option, value);
    }

    /** Fixes rule {@code code} only, with {@code options}. */
    private static String fix(String code, String md, MarkdownLintOptions options) {
        Set<String> off = new HashSet<>(MarkdownLint.CODES);
        off.remove(code);
        return MarkdownLintFix.fix(md, off, 4, MarkdownLintFix.Scope.ALL, options)
                .text();
    }

    private static String fix(String code, String md) {
        return fix(code, md, DEFAULTS);
    }

    // --- MD013 ------------------------------------------------------------------------------------------

    @Test
    void lineLengthWithHeadingsOrTablesExemptStillChecksProse() {
        String prose = "word ".repeat(20).strip() + "\n";
        assertEquals(List.of("1:81+19"), of("MD013", prose, with("MD013", "headings", false)));
        assertEquals(List.of("1:81+19"), of("MD013", prose, with("MD013", "tables", false)));
        String table = "| " + "word ".repeat(20) + "|\n|---|\n";
        assertEquals(List.of("1:81+23"), of("MD013", table));
        assertEquals(List.of(), of("MD013", table, with("MD013", "tables", false)));
    }

    // --- MD024, MD045: the text of a node with inline children ---------------------------------------------

    @Test
    void headingTextIncludesItsEmphasis() {
        assertEquals(List.of("3:1+7"), of("MD024", "# A *b*\n\n# A *b*\n"));
        assertEquals(List.of(), of("MD024", "# A *b*\n\n# A b c\n"));
        assertEquals(List.of("3:1+5"), of("MD024", "# *a*\n\n# *a*\n"));
    }

    @Test
    void anImageWhoseAltTextIsEmphasisedHasAltText() {
        assertEquals(List.of(), of("MD045", "![*alt* text](a.png)\n"));
        assertEquals(List.of("1:1+10"), of("MD045", "![](a.png)\n"));
    }

    // --- lists --------------------------------------------------------------------------------------------

    @Test
    void withEveryListRuleOffAListReportsNothing() {
        Set<String> listRules = Set.of("MD004", "MD005", "MD007", "MD029", "MD030", "MD032");
        String md = "text\n* a\n-  b\n   1. x\n   3. y\n";
        assertEquals(
                List.of(),
                MarkdownLint.lint(md, listRules).stream()
                        .filter(d -> listRules.contains(d.code()))
                        .toList());
        assertEquals(List.of("2:1+3"), of("MD032", md), "the same list with the rules on");
    }

    @Test
    void aFirstNumberThatBreaksTheStyleIsReported() {
        assertEquals(List.of("1:1+2"), of("MD029", "2. a\n1. b\n", with("MD029", "style", "one")));
        assertEquals(List.of("1:1+2"), of("MD029", "1. a\n0. b\n", with("MD029", "style", "zero")));
    }

    @Test
    void orderedMarkersAlignedOnTheLeftOrTheRight() {
        assertEquals(List.of(), of("MD005", " 9. a\n10. b\n"), "right-aligned");
        assertEquals(List.of(), of("MD005", "9. a\n10. b\n"), "left-aligned");
        assertEquals(List.of("2:1+1"), of("MD005", "1. a\n 2. b\n"), "neither");
    }

    @Test
    void aNestedListIndentedWithATabIsNotIndentedByTheOption() {
        assertEquals(List.of("2:1+1"), of("MD007", "- a\n\t- b\n"));
        assertEquals(List.of(), of("MD007", "- a\n  - b\n"));
    }

    @Test
    void aDirectiveLineAboveAListIsNotTextTouchingIt() {
        assertEquals(List.of(), of("MD032", "<!-- markdownlint-disable-next-line MD004 -->\n* a\n"));
        assertEquals(List.of("2:1+3"), of("MD032", "<!-- note -->\n* a\n"));
    }

    @Test
    void aListTouchingAHeadingInsideAQuoteGetsNoFix() {
        String md = "> - a\n> # h\n";
        assertEquals(List.of("1:3+3"), of("MD032", md));
        assertEquals(md, fix("MD032", md), "a blank line would end the quote");
        String table = "> | a |\n> |---|\n> # h\n";
        assertEquals(List.of("2:3+5"), of("MD058", table));
        assertEquals(table, fix("MD058", table));
    }

    // --- one rule of a pair off ---------------------------------------------------------------------------

    @Test
    void ruleOffReportsNothingWhileItsNeighbourStillDoes() {
        assertEquals(List.of("3:1+3"), of("MD035", "***\n\n---\n"));
        assertEquals(List.of(), of("MD035", "***\n\n---\n", Set.of("MD035")));
        String touching = "| a |\n|---|\n# h\n";
        assertEquals(List.of("2:1+5"), of("MD058", touching));
        assertEquals(List.of(), of("MD058", touching, Set.of("MD058")));
        String extra = "| a | b |\n|---|---|\n1 | 2 | 3\n";
        assertEquals(List.of("3:1+9"), of("MD056", extra, Set.of("MD055")));
        assertEquals(List.of("3:1+9"), of("MD055", extra, Set.of("MD056")));
        assertEquals(List.of(), of("MD038", "` x` and `y`\n", Set.of("MD038")));
        assertEquals(List.of("1:1+4"), of("MD038", "` x` and `y`\n"));
    }

    @Test
    void anImageTagWithoutAltIsInlineHtmlEvenWhenAltTextIsNotChecked() {
        String md = "<img src=a>\n";
        assertEquals(List.of("1:1+4"), of("MD033", md, Set.of("MD045")));
        assertEquals(List.of(), of("MD045", md, Set.of("MD045")));
        assertEquals(List.of("1:1+11"), of("MD045", md, Set.of("MD033")));
    }

    // --- emphasis -----------------------------------------------------------------------------------------

    @Test
    void anUnderscoreIsNotOfferedInsideAWord() {
        String glued = "_a_ and x*b*y\n";
        assertEquals(List.of("1:10+3"), of("MD049", glued));
        assertEquals(glued, fix("MD049", glued), "x_b_y would not be emphasis");
        assertEquals("_a_ and _b_\n", fix("MD049", "_a_ and *b*\n"));
        assertEquals("_a_\n\n_b_ x\n", fix("MD049", "_a_\n\n*b* x\n"), "at the start of a line");
    }

    // --- links --------------------------------------------------------------------------------------------

    @Test
    void linkTextOfSpacesOnlyOrOverTwoLinesIsNotTrimmed() {
        assertEquals(List.of(), of("MD039", "[ ](/u)\n"));
        assertEquals(List.of(), of("MD039", "[ a\nb](/u)\n"));
        assertEquals(List.of("1:1+10"), of("MD039", "[ a b](/u)\n"));
    }

    private static MarkdownLint.LinkTargets files(Map<String, Set<String>> files) {
        return new MarkdownLint.LinkTargets() {
            @Override
            public boolean exists(String path) {
                return files.containsKey(path);
            }

            @Override
            public Set<String> anchors(String path) {
                return files.get(path);
            }
        };
    }

    private static List<String> links(String md, MarkdownLint.LinkTargets targets, Set<String> disabled) {
        return MarkdownLint.lint(md, disabled, DEFAULTS, targets).stream()
                .filter(d -> d.code().startsWith("LINK"))
                .map(d -> d.code() + "@" + d.line() + ":" + d.column() + "+" + d.length())
                .toList();
    }

    @Test
    void linkTargetRulesOffCheckNothing() {
        MarkdownLint.LinkTargets none = files(Map.of());
        assertEquals(List.of("LINK001@1:1+12"), links("[g](gone.md)\n", none, Set.of()));
        assertEquals(List.of(), links("[g](gone.md)\n", none, Set.of("LINK001", "LINK002")));
    }

    @Test
    void destinationsThatAreNotRelativePathsAreNotChecked() {
        String md = "[a](\\server\\x.md) [b](x&lt;y.md) [c]($base/x.md)\n";
        assertEquals(List.of(), links(md, files(Map.of()), Set.of()));
    }

    @Test
    void onlyAMarkdownFilesHeadingsAreChecked() {
        MarkdownLint.LinkTargets targets = files(Map.of(
                "img.png", Set.of(),
                "doc.md", Set.of("intro"),
                "doc.markdown", Set.of("intro")));
        assertEquals(List.of(), links("[a](img.png#x)\n", targets, Set.of()), "an image has no headings");
        assertEquals(List.of("LINK002@1:1+22"), links("[a](doc.markdown#nope)\n", targets, Set.of()));
        assertEquals(List.of(), links("[a](doc.md#top) [b](doc.md#L10) [c](doc.md#L1C2-L3)\n", targets, Set.of()));
        assertEquals(List.of("LINK002@1:1+16"), links("[a](doc.md#nope)\n", targets, Set.of()));
        assertEquals(List.of(), links("[a](doc.md#nope)\n", targets, Set.of("LINK002")));
    }

    @Test
    void aWikiLinkIntoANoteWhoseHeadingsAreUnknownIsNotJudged() {
        MarkdownLint.LinkTargets targets = new MarkdownLint.LinkTargets() {
            @Override
            public boolean exists(String path) {
                return true;
            }

            @Override
            public Set<String> anchors(String path) {
                return null;
            }

            @Override
            public String wikiFile(String target) {
                return target.equals("gone") ? null : target + ".md";
            }
        };
        List<String> wiki =
                MarkdownLint.lint("[[note#Anything]] [[#]] [[gone]]\n", Set.of(), DEFAULTS, targets).stream()
                        .filter(d -> d.code().equals("LINK003"))
                        .map(d -> d.line() + ":" + d.column() + "+" + d.length())
                        .toList();
        assertEquals(List.of("1:25+8"), wiki);
    }

    // --- code spans ---------------------------------------------------------------------------------------

    @Test
    void codeSpanPaddingNextToBracketsAndOverTwoLines() {
        assertEquals(List.of("1:2+4"), of("MD038", "(` x`)\n"));
        assertEquals("(`x`)\n", fix("MD038", "(` x`)\n"));
        assertEquals(List.of(), of("MD038", "` x`y\n"), "glued to a word after it");
        assertEquals(List.of(), of("MD038", "a` x` b\n"), "glued to a word before it");
        assertEquals(List.of(), of("MD038", "` a\nb`\n"), "a span over two lines");
        assertEquals(List.of("1:1+9"), of("MD038", "``  x` ``\n"));
        assertEquals("`` x` ``\n", fix("MD038", "``  x` ``\n"), "a backtick at the end keeps one space each side");
    }

    // --- MD011 --------------------------------------------------------------------------------------------

    @Test
    void reversedLinkShapesThatAreNotReversedLinks() {
        assertEquals(List.of(), of("MD011", "(text)[ref]\n\n[ref]: /u\n"), "a defined reference");
        assertEquals(List.of(), of("MD011", "x)(b)[c] and y](d)[e]\n"));
    }

    // --- MD037 --------------------------------------------------------------------------------------------

    @Test
    void spacesInEmphasisNeedARealPairAroundRealText() {
        assertEquals(List.of(), of("MD037", "x **** a **** y\n"), "runs longer than three");
        assertEquals(List.of(), of("MD037", "a ** ** b\n"), "nothing between");
        assertEquals(List.of(), of("MD037", "a **  ** b\n"), "only spaces between");
        assertEquals(List.of("1:2+10"), of("MD037", "(** bold **)\n"));
        assertEquals(List.of(), of("MD037", "x** bold ** y\n"), "glued on the left");
        assertEquals(List.of("1:1+10"), of("MD037", "** bold **, x\n"));
        assertEquals(List.of(), of("MD037", "** bold **.x\n"), "punctuation glued to a word");
        assertEquals(List.of("1:1+10"), of("MD037", "** bold **.\n"), "punctuation ending the line");
        assertEquals(List.of(), of("MD037", "** bold **x\n"), "glued on the right");
    }

    // --- MD053 --------------------------------------------------------------------------------------------

    @Test
    void aDefinitionUsedInHtmlOrAfterTextIsUsed() {
        assertEquals(List.of(), of("MD053", "<div>[ref]</div>\n\n[ref]: /u\n"));
        assertEquals(List.of(), of("MD053", "text [ref]: more\n\n[ref]: /u\n"));
        assertEquals(List.of("4:1+9"), of("MD053", "```\n[ref]\n```\n[ref]: /u\n"), "code is no use");
    }

    @Test
    void anUnusedDefinitionInAQuoteOrListItemIsReported() {
        // Its own line is no use of it: the "> " or "- " before the "[" once made the definition count itself.
        assertEquals(List.of("1:3+9"), of("MD053", "> [ref]: /u\n"));
        assertEquals(List.of("1:3+9"), of("MD053", "- [ref]: /u\n"));
        assertEquals(List.of("3:5+9"), of("MD053", "> text\n>\n> > [ref]: /u\n"));
        assertEquals(List.of(), of("MD053", "> [ref]: /u\n\nsee [ref]\n"), "used elsewhere");
        assertEquals(List.of(), of("MD053", "> see [ref]\n>\n> [ref]: /u\n"), "used in the same quote");
    }

    @Test
    void aDuplicateDefinitionInAQuoteIsReportedButNotDeleted() {
        // Nothing uses [ref], so the first is unused and the second a duplicate, as at the top level.
        String md = "[ref]: /a\n\n> [ref]: /b\n";
        assertEquals(List.of("1:1+9", "3:3+9"), of("MD053", md));
        assertEquals(List.of("1:1+9", "3:1+9"), of("MD053", "[ref]: /a\n\n[ref]: /b\n"));
        String used = "see [ref]\n\n[ref]: /a\n\n> [ref]: /b\n";
        assertEquals(List.of("5:3+9"), of("MD053", used));
        assertEquals(used, fix("MD053", used));
        String twoLines = "[ref]:\n  /u\n";
        assertEquals(List.of("1:1+6"), of("MD053", twoLines));
        assertEquals(twoLines, fix("MD053", twoLines));
    }
}
