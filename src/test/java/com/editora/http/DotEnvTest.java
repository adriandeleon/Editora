package com.editora.http;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for the {@code .env} reader. */
class DotEnvTest {

    @Test
    void parsesKeyValuePairsStrippingQuotesCommentsAndExport() {
        Map<String, String> env = DotEnv.parse("""
                # a comment
                SECRET=plain
                QUOTED="with spaces"
                SINGLE='single'
                export EXPORTED=yes

                EQUALS=a=b=c
                """);
        assertEquals("plain", env.get("SECRET"));
        assertEquals("with spaces", env.get("QUOTED"));
        assertEquals("single", env.get("SINGLE"));
        assertEquals("yes", env.get("EXPORTED"));
        assertEquals("a=b=c", env.get("EQUALS"));
    }

    @Test
    void blankOrNullYieldsEmpty() {
        assertTrue(DotEnv.parse("").isEmpty());
        assertTrue(DotEnv.parse(null).isEmpty());
    }

    @Test
    void inlineCommentsEndAnUnquotedValueAndDoubleQuotesExpandEscapes() {
        Map<String, String> env = DotEnv.parse("""
                A=1 # the count
                B="x # not a comment"
                C="multi\\nline \\"quoted\\""
                D='raw\\n'
                E=pass#word
                """);
        assertEquals("1", env.get("A"));
        assertEquals("x # not a comment", env.get("B"));
        assertEquals("multi\nline \"quoted\"", env.get("C"));
        assertEquals("raw\\n", env.get("D"));
        assertEquals("pass#word", env.get("E"), "a # inside a word is part of the value");
    }

    @Test
    void exportWithATabAndMultiLineQuotedValues() {
        Map<String, String> env = DotEnv.parse("export\tB=2\nC=\"first\nsecond\"\nD=after\nE=\"never closed\nF=6\n");
        assertEquals("2", env.get("B"));
        assertEquals("first\nsecond", env.get("C"), "a double-quoted value may span lines");
        assertEquals("after", env.get("D"));
        assertEquals("\"never closed", env.get("E"), "an unclosed quote does not swallow the lines below");
        assertEquals("6", env.get("F"));
    }

    @Test
    void aByteOrderMarkIsNotPartOfTheFirstKey() {
        assertEquals(
                List.of("API_KEY", "B"),
                List.copyOf(DotEnv.parse("\uFEFFAPI_KEY=x\nB=y\n").keySet()));
    }

    @Test
    void aMultiLineValueIsReadOnceAndEscapesAcrossLinesHold() {
        assertEquals(
                Map.of("A", "one\\\ntwo \"q\"\nthree", "B", "b"),
                DotEnv.parse("A=\"one\\\\\ntwo \\\"q\\\"\nthree\"\nB=b\n"));
        assertEquals("x\\", DotEnv.parse("A=\"x\\\\\"\n").get("A"), "an escaped backslash before the quote");
    }

    @Test
    void aStrayQuoteAboveManyLinesIsNotQuadratic() {
        StringBuilder big = new StringBuilder("A=\"open\n");
        for (int i = 0; i < 100_000; i++) {
            big.append("LINE").append(i).append("=v\n");
        }
        // It used to rescan the whole tail for every line (2 s for 20,000 lines); now each line is scanned once.
        Map<String, String> m =
                Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10), () -> DotEnv.parse(big.toString()));
        assertEquals("\"open", m.get("A"), "an unclosed quote stays one line");
        assertEquals("v", m.get("LINE99999"));
    }
}
