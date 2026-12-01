package com.editora.text;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Swatches move with the edits made before the server's next answer. */
class ColorSwatchTest {

    private static ColorSwatch at(int line, int column) {
        return new ColorSwatch(line, column, 1, 0, 0, 1);
    }

    private static List<String> where(List<ColorSwatch> swatches) {
        return swatches.stream().map(s -> s.line() + ":" + s.column()).toList();
    }

    @Test
    void textTypedBeforeASwatchMovesItAlongItsLine() {
        List<ColorSwatch> all = List.of(at(0, 11), at(0, 28), at(1, 11));
        assertEquals(
                List.of("0:35", "0:52", "1:11"), where(ColorSwatch.shifted(all, 0, 4, "", "border-top-color: navy; ")));
        assertEquals(
                List.of("0:12", "0:29", "1:11"), where(ColorSwatch.shifted(all, 0, 11, "", "x")), "typed right before");
        assertEquals(
                List.of("0:11", "0:27", "1:11"), where(ColorSwatch.shifted(all, 0, 20, "x", "")), "deleted between");
        assertSame(all, ColorSwatch.shifted(all, 1, 20, "", "x"), "after every swatch: the same list");
        assertSame(all, ColorSwatch.shifted(all, 0, 4, "", ""), "no edit");
    }

    @Test
    void lineBreaksMoveTheSwatchesBelowAndThoseAfterTheBreakOnItsLine() {
        List<ColorSwatch> all = List.of(at(0, 11), at(0, 28), at(1, 11));
        assertEquals(List.of("0:11", "1:10", "2:11"), where(ColorSwatch.shifted(all, 0, 20, "", "\n  ")));
        assertEquals(List.of("1:11", "1:28", "2:11"), where(ColorSwatch.shifted(all, 0, 0, "", "x {}\n")));
        // Joining line 1 onto line 0 (the break at 0:40 deleted): line 1's swatch lands at column 40 + 11.
        List<ColorSwatch> joined = ColorSwatch.shifted(all, 0, 40, "\n", "");
        assertEquals(List.of("0:11", "0:28", "0:51"), where(joined));
        assertEquals(List.of("0:11", "1:7"), where(ColorSwatch.shifted(all, 0, 20, "lor: x;\nb { co", "\nab")));
    }

    private static ColorSwatch literal(int line, int column, int endColumn) {
        return new ColorSwatch(line, column, 1, 0, 0, 1, line, endColumn);
    }

    private static String span(ColorSwatch s) {
        return s.line() + ":" + s.column() + "-" + s.endLine() + ":" + s.endColumn();
    }

    @Test
    void aLiteralsEndMovesWithEditsInsideAndBeforeIt() {
        List<ColorSwatch> red = List.of(literal(0, 11, 18)); // #ff0000
        assertEquals("0:12-0:19", span(ColorSwatch.shifted(red, 0, 4, "", "x").getFirst()), "typed before");
        assertEquals("0:11-0:19", span(ColorSwatch.shifted(red, 0, 14, "", "f").getFirst()), "typed inside");
        assertEquals(
                "0:11-0:16", span(ColorSwatch.shifted(red, 0, 15, "000", "0").getFirst()), "shortened inside");
        assertSame(red, ColorSwatch.shifted(red, 0, 18, "", ";"), "typed right after: not part of it");
        assertEquals(
                "0:11-0:15",
                span(ColorSwatch.shifted(red, 0, 15, "000; }", "").getFirst()),
                "cut from inside to past it");
        assertEquals(
                "1:0-1:7", span(ColorSwatch.shifted(red, 0, 4, "color: ", "\n").getFirst()));
    }

    @Test
    void aLiteralHoldsBothOfItsEnds() {
        ColorSwatch red = literal(2, 11, 18);
        assertTrue(red.contains(2, 11));
        assertTrue(red.contains(2, 14));
        assertTrue(red.contains(2, 18), "the caret just after it");
        assertFalse(red.contains(2, 10));
        assertFalse(red.contains(2, 19));
        assertFalse(red.contains(1, 14));
        assertEquals("0000ff80", red.withColor(0, 0, 1, 0.5).hex());
        assertEquals(span(red), span(red.withColor(0, 0, 1, 0.5)), "the same literal");
    }

    @Test
    void aSwatchWhoseLiteralWasReplacedIsDropped() {
        List<ColorSwatch> all = List.of(at(0, 11), at(0, 28));
        assertEquals(List.of("0:29"), where(ColorSwatch.shifted(all, 0, 11, "red", "#00f")));
        assertEquals(List.of(), where(ColorSwatch.shifted(all, 0, 0, "a { color: red; background: lime; }", "")));
    }
}
