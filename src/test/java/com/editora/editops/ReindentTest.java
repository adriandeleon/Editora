package com.editora.editops;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Re-indenting lines as typing them would have (Vim's {@code =}), language by language. */
class ReindentTest {

    private static String re(String language, String text) {
        return Reindent.lines("", Arrays.asList(text.split("\n", -1)), List.of(), language, "    ", 4);
    }

    @Test
    void braceLanguagesFollowBlocksLabelsCommentsAndWrappedArguments() {
        assertEquals("""
                class A {
                    void f() {
                        if (x) {
                            y();
                        }
                        switch (k) {
                            case 1:
                                z();
                                break;
                            default:
                                w();
                        }
                        /**
                         * doc
                         */
                        return foo(a,
                            b);
                    }

                }""", re("java", """
                        class A {
                        void f() {
                          if (x) {
                        y();
                              }
                        switch (k) {
                        case 1:
                        z();
                        break;
                        default:
                        w();
                        }
                        /**
                        * doc
                        */
                        return foo(a,
                        b);
                        }
                           \s
                        }"""));
    }

    @Test
    void aClosingBracketFollowedByMoreAlignsToItsOpener() {
        assertEquals(
                "const o = {\n    a: [\n        2,\n    ],\n};\nf(() => {\n    g();\n});",
                re("javascript", "const o = {\na: [\n2,\n],\n};\nf(() => {\ng();\n});"));
    }

    @Test
    void keywordAndTagLanguagesCloseTheirBlocks() {
        assertEquals(
                "if [ x ]; then\n    for i in 1; do\n        echo $i\n    done\nfi",
                re("shell", "if [ x ]; then\nfor i in 1; do\necho $i\ndone\nfi"));
        assertEquals("def f\n    if x\n        y\n    end\nend", re("ruby", "def f\nif x\ny\nend\nend"));
        assertEquals("function f()\n    y()\nend", re("lua", "function f()\ny()\nend"));
        assertEquals("<a>\n    <b>\n        <c/>\n    </b>\n</a>", re("xml", "<a>\n<b>\n<c/>\n</b>\n</a>"));
    }

    @Test
    void theLinesAboveSetTheStartAndBlankLinesEmpty() {
        assertEquals(
                "        x();\n\n        y();",
                Reindent.lines(
                        "class A {\n    void f() {\n",
                        List.of("x();", "   ", "  y();"),
                        List.of("}"),
                        "java",
                        "    ",
                        4));
    }

    @Test
    void pythonAndPlainTextAreLeftToTheirAuthors() {
        assertFalse(Reindent.supports("python"));
        assertFalse(Reindent.supports("text"));
        assertFalse(Reindent.supports(null));
        assertTrue(Reindent.supports("java"));
        assertTrue(Reindent.supports("shell"));
    }
}
