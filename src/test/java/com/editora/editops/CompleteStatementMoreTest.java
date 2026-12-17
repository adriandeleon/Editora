package com.editora.editops;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * More of {@link CompleteStatement}: statements continued over lines with comments and literals in them, blocks closed
 * by what opened them, literals left open on earlier lines, and the Kotlin style.
 */
class CompleteStatementMoreTest {

    /** Runs Complete Statement at the {@code |} in {@code marked} and marks the caret afterwards. */
    private static String complete(String marked, CompleteStatement.Style style) {
        int caret = marked.indexOf('|');
        String text = marked.substring(0, caret) + marked.substring(caret + 1);
        Indenter.TabEdit e = CompleteStatement.edit(text, caret, caret, style, "    ", at -> enter(text, at));
        String after = text.substring(0, e.from()) + e.replacement() + text.substring(e.to());
        return after.substring(0, e.selStart()) + "|" + after.substring(e.selStart());
    }

    private static String java(String marked) {
        return complete(marked, CompleteStatement.Style.SEMICOLON);
    }

    private static String kotlin(String marked) {
        return complete(marked, CompleteStatement.Style.NO_SEMICOLON);
    }

    /** Enter as a code buffer would: the line's indentation, one unit more after an opening brace. */
    private static Indenter.EnterEdit enter(String text, int at) {
        int start = LineCommands.lineStart(text, at);
        int i = start;
        while (i < text.length() && text.charAt(i) == ' ') {
            i++;
        }
        String indent = text.substring(start, i) + (at > 0 && text.charAt(at - 1) == '{' ? "    " : "");
        return new Indenter.EnterEdit("\n" + indent, 1 + indent.length());
    }

    // --- statements that go on below the caret's line ---

    @Test
    void anUnfinishedExpressionThatEndsUnfinishedGetsALineAfterItsLastLine() {
        assertEquals("    int x = a +\n        b +\n    |\n", java("    int x = a +|\n        b +\n"));
        assertEquals("    a = b\n        /\n    |", java("    a = b|\n        /"), "a / that ends the text");
    }

    @Test
    void aKotlinStatementThatGoesOnGetsALineAfterIt() {
        assertEquals("val s = a +\n    b\n|\n", kotlin("val s = a +|\n    b\n"));
    }

    @Test
    void commentsBeforeAContinuedLineAreSkipped() {
        assertEquals(
                "    a = b +\n        // note\n        /* c */\n        c;\n    |\n",
                java("    a = b +|\n        // note\n        /* c */\n        c;\n"));
        assertEquals("    a = b\n        / c;\n    |\n", java("    a = b|\n        / c;\n"), "a / that is a division");
    }

    @Test
    void aLineThatStartsAfterACommentIsNotTakenForAContinuation() {
        assertEquals("    int x = a +\n    |\n    /* c */ b;\n", java("    int x = a +|\n    /* c */ b;\n"));
    }

    @Test
    void literalsOnAContinuedLineEndIt() {
        assertEquals("    char c = sep +\n        'b';\n    |\n", java("    char c = sep +|\n        'b';\n"));
        assertEquals("    s = a +\n        `b`;\n    |\n", java("    s = a +|\n        `b`;\n"));
        assertEquals("    s = a +\n        b; // why\n    |\n", java("    s = a +|\n        b; // why\n"));
    }

    @Test
    void aCommentThatSpansTheContinuedLinesIsReadPast() {
        assertEquals(
                "    s = a +\n        b + /* x\n        */ c;\n    |\n",
                java("    s = a +|\n        b + /* x\n        */ c;\n"));
        assertEquals(
                "    s = a +\n        b + /* x\n        */ c;\n    |",
                java("    s = a +|\n        b + /* x\n        */ c;"),
                "on the text's last line");
    }

    @Test
    void bracesInsideAContinuedArgumentAreNotABlock() {
        assertEquals(
                "    foo(a,\n        () -> { return 1; });\n    |\n",
                java("    foo(a,|\n        () -> { return 1; });\n"));
        assertEquals(
                "    x = a +\n        new int[] {1, {2}};\n    |\n",
                java("    x = a +|\n        new int[] {1, {2}};\n"));
    }

    @Test
    void aContinuedLineThatClosesTheBlockAroundIsNotPartOfTheStatement() {
        assertEquals("    x = a +\n    |\n        b }\n", java("    x = a +|\n        b }\n"));
    }

    @Test
    void aStatementOnTheTextsLastLineIsTheNextOne() {
        assertEquals("    int x = a +\n    |\n        return;", java("    int x = a +|\n        return;"));
    }

    // --- classification ---

    @Test
    void aWhileAfterAnIfBlockIsALoopNotADoWhilesEnd() {
        assertEquals("if (a) {\n}\nwhile (x) {\n    |\n}", java("if (a) {\n}\nwhile (x|"));
    }

    @Test
    void staticAndPrivateInterfaceMethodsAndClassMethodsGetABody() {
        assertEquals(
                "interface I {\n    static int f() {\n        |\n    }\n}",
                java("interface I {\n    static int f(|\n}"));
        assertEquals(
                "interface I {\n    private int f() {\n        |\n    }\n}",
                java("interface I {\n    private int f(|\n}"));
        assertEquals("class A {\n    int f() {\n        |\n    }\n}", java("class A {\n    int f(|\n}"));
    }

    @Test
    void aGenericTypesBraceOpensItsBody() {
        assertEquals("class A<T> {\n    |\n}", java("class A<T> {|"));
    }

    @Test
    void aStrayCloserIsKeptAndTheStatementStillEnds() {
        assertEquals("x = a);|", java("x = a)|"));
        assertEquals("{\n    x);|", java("{\n    x)|"), "one inside a block");
        assertEquals("}\nh(2);|", java("}\nh(2|"));
        assertEquals("void f() {\n    g(1\n}\nh(2);|", java("void f() {\n    g(1\n}\nh(2|"));
    }

    // --- blocks that close as what opened them ---

    @Test
    void aBlockInsideAnIndexClosesTheIndexToo() {
        assertEquals("    m[f(() -> {\n        |\n    })];\n", java("    m[f(() -> {|\n"));
    }

    @Test
    void anArrowAndAnAnonymousClassInACallCloseIt() {
        assertEquals("    foo(x => {\n        |\n    });\n", java("    foo(x => {|\n"));
        assertEquals("    run(new Thread() {\n        |\n    });\n", java("    run(new Thread() {|\n"));
    }

    @Test
    void kotlinBlocksCloseWithoutASemicolon() {
        assertEquals("run(() -> {\n    |\n})", kotlin("run(() -> {|"));
        assertEquals("val r = () -> {\n    |\n}", kotlin("val r = () -> {|"));
    }

    @Test
    void arrowsAndYieldsAsTheyEnd() {
        assertEquals("const f = () => {\n    |\n};", java("const f = () => {|"));
        assertEquals("    yield new Object() {\n        |\n    };\n", java("    yield new Object() {|\n"));
        assertEquals("    x -> {\n        |\n    }\n", java("    x -> {|\n"), "a bare lambda is no declaration");
        assertEquals("default -> {\n    |\n}", java("default -> {|"), "a switch arm's block");
    }

    @Test
    void aBraceAlreadyClosedBelowIsNotClosedAgain() {
        String in = "    void f() {\n        if (ready) {|\n            g(\"}\"); // }\n"
                + "            while (x) { y(); }\n        }\n    }\n";
        String out = "    void f() {\n        if (ready) {\n            |\n            g(\"}\"); // }\n"
                + "            while (x) { y(); }\n        }\n    }\n";
        assertEquals(out, java(in));
        assertEquals("if (ready) {\n    |\n    x(); }\n", java("if (ready) {|\n    x(); }\n"), "code before the }");
    }

    @Test
    void aBraceAloneOpensABlock() {
        assertEquals("{\n    |\n}", java("{|"));
    }

    @Test
    void anEmptyBlockFollowedByMoreCodeIsNotOpened() {
        assertEquals("if (x) {} ;\n|", java("if (x) {} ;|"));
    }

    @Test
    void aContinuedLineWithAStatementOfItsOwnAfterTheEndGetsEnterThere() {
        assertEquals("    foo(a,\n        b); bar();\n        |\n", java("    foo(a,|\n        b); bar();\n"));
    }

    @Test
    void anEmptyBlockOnAnEarlierLineIsNotOpened() {
        assertEquals("if (x) {\n}\n|", java("if (x) {\n}|"));
    }

    @Test
    void tabIndentationIsKept() {
        assertEquals("\tif (x) {\n\t    |\n\t}", java("\tif (x|"));
    }

    // --- literals ---

    @Test
    void anEscapedQuoteDoesNotCloseTheString() {
        assertEquals("log(\"a\\\"b\");|", java("log(\"a\\\"b|"));
    }

    @Test
    void aStringLeftOpenOnAnEarlierLineEndsWithItsLine() {
        assertEquals("s = \"abc\nfoo(x);|", java("s = \"abc\nfoo(x|"));
    }

    @Test
    void closedLiteralsBeforeTheCaretAreCode() {
        assertEquals("s = `a\nb` + f(x);|", java("s = `a\nb` + f(x|"), "a template that spans lines");
        assertEquals("c = 'x' + f(a);|", java("c = 'x' + f(a|"));
    }

    @Test
    void aBlockCommentThatClosesBelowTheCaretIsStillOpenThere() {
        assertEquals("/* a\n|\n */ x", java("/* a|\n */ x"));
    }

    @Test
    void anArgumentThatEndsInALiteralOrAnIndexIsAbandonedAtTheNextStatement() {
        assertEquals("    g(a[0]\n    h(2);|", java("    g(a[0]\n    h(2|"));
        assertEquals("    g(\"a\"\n    h(2);|", java("    g(\"a\"\n    h(2|"));
        assertEquals("    g('a'\n    h(2);|", java("    g('a'\n    h(2|"));
    }
    // --- regressions ---

    @Test
    void aMethodAfterAnAnnotationWithArgumentsGetsABody() {
        assertEquals(
                "    @SuppressWarnings(\"x\") void f() {\n        |\n    }",
                java("    @SuppressWarnings(\"x\") void f(|"));
        assertEquals(
                "@SuppressWarnings(value = \"x\") @Deprecated(since = f(\"1\")) public int g(int a) {\n    |\n}",
                java("@SuppressWarnings(value = \"x\") @Deprecated(since = f(\"1\")) public int g(int a|"));
        assertEquals("@Inject Foo(Bar b) {\n    |\n}", java("@Inject Foo(Bar b|"), "an annotated constructor");
        assertEquals("@Test void runs() {\n    |\n}", java("@Test void runs(|"));
        assertEquals("void external() {\n    |\n}", java("void external(|"), "only Kotlin's external has no body");
        assertEquals(
                "    @SuppressWarnings(\"x\")\n    |", java("    @SuppressWarnings(\"x\"|"), "the annotation alone");
    }

    @Test
    void aKotlinMethodWithNoBodyGetsOnlyTheClosers() {
        assertEquals("abstract fun f()|", kotlin("abstract fun f(|"));
        assertEquals("external fun g(a: Int)|", kotlin("external fun g(a: Int|"));
        assertEquals("interface I {\n    fun f()|\n}", kotlin("interface I {\n    fun f(|\n}"));
        assertEquals("abstract fun f()\n|", kotlin("abstract fun f()|"));
        assertEquals("fun f() {\n    |\n}", kotlin("fun f(|"), "a method that can have one still gets a body");
    }

    @Test
    void aThrownAnonymousClassEndsInASemicolon() {
        assertEquals("    throw new Foo() {\n        |\n    };\n", java("    throw new Foo() {|\n"));
    }
}
