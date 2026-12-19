package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Who made each hunk (C7): by the files as each turn found and left them, line by line. */
class AdeHunkOriginsTest {

    private static final String BASE = "a\nb\nc\nd\ne\nf\ng\nh\ni\nj\nk\nl\n";

    private static AdeHunkOrigins.Snapshot start(long at, String turn, String text) {
        return new AdeHunkOrigins.Snapshot(at, true, turn, text);
    }

    private static AdeHunkOrigins.Snapshot end(long at, String turn, String text) {
        return new AdeHunkOrigins.Snapshot(at, false, turn, text);
    }

    /** Each hunk as {@code <first line> <turns>}, {@code !} after it when something else had a part. */
    private static List<String> who(String base, String now, AdeHunkOrigins.Snapshot... snapshots) {
        List<String> out = new ArrayList<>();
        for (AdeHunkOrigins.Made m : AdeHunkOrigins.of(base, List.of(snapshots), now)) {
            out.add(m.hunk().firstLine() + " " + new TreeSet<>(m.turns()) + (m.outside() ? "!" : ""));
        }
        return out;
    }

    @Test
    void eachHunkIsTheTurnsThatWroteItsLinesWhereverTheyMovedTo() {
        String one = BASE.replace("j\n", "J\n");
        String two = "top\n" + one;
        assertEquals(
                List.of("1 [t2]", "11 [t1]"),
                who(BASE, two, start(1, "t1", BASE), end(2, "t1", one), start(3, "t2", one), end(4, "t2", two)),
                "turn 2's line above moves turn 1's down, and takes nothing of it");
    }

    @Test
    void aLineWrittenOverAnotherTurnsIsBothsAndSoIsOneTakenAwayAfter() {
        String one = BASE.replace("c\n", "C1\n");
        String two = BASE.replace("c\n", "C2\n");
        assertEquals(
                List.of("3 [t1, t2]"),
                who(BASE, two, start(1, "t1", BASE), end(2, "t1", one), start(3, "t2", one), end(4, "t2", two)));
        String gone = BASE.replace("c\n", "");
        assertEquals(
                List.of("3 [t1, t2]"),
                who(BASE, gone, start(1, "t1", BASE), end(2, "t1", one), start(3, "t2", one), end(4, "t2", gone)),
                "t1 rewrote the line of the base, t2 took that away: the deletion is both's");
    }

    @Test
    void whatChangedWhileNoTurnRanIsNobodysAndSaysSo() {
        String one = BASE.replace("b\n", "B\n");
        String byHand = one.replace("k\n", "K\n");
        assertEquals(
                List.of("2 [t1]", "11 []!"),
                who(BASE, byHand, start(1, "t1", BASE), end(2, "t1", one)),
                "after the last turn");
        String before = BASE.replace("k\n", "K\n");
        String after = before.replace("b\n", "B\n");
        assertEquals(
                List.of("2 [t1]", "11 []!"),
                who(BASE, after, start(1, "t1", before), end(2, "t1", after)),
                "before the first");
        String over = BASE.replace("b\n", "by hand\n");
        assertEquals(
                List.of("2 [t1]!"), who(BASE, over, start(1, "t1", BASE), end(2, "t1", one)), "over a turn's own line");
    }

    @Test
    void turnsThatRanTogetherShareOnlyWhatChangedWhileBothDid() {
        String lead = BASE.replace("a\n", "A\n"); // the lead alone
        String both = lead.replace("f\n", "F\n"); // the tester runs too
        String last = both.replace("l\n", "L\n"); // the lead alone again
        assertEquals(
                List.of("1 [lead]", "6 [lead, test]", "12 [lead]"),
                who(
                        BASE,
                        last,
                        start(1, "lead", BASE),
                        start(2, "test", lead),
                        end(3, "test", both),
                        end(4, "lead", last)));
    }

    @Test
    void aTurnThatBeganAsAnotherEndedDidNotRunWithIt() {
        String one = BASE.replace("a\n", "A\n");
        String two = one.replace("l\n", "L\n");
        assertEquals(
                List.of("1 [t1]", "12 [t2]"),
                who(BASE, two, start(1, "t1", BASE), start(2, "t2", one), end(2, "t1", one), end(3, "t2", two)));
    }

    @Test
    void aNewFileADeletedOneAndAChangeTakenBack() {
        assertEquals(List.of("1 [t1]"), who(null, "x\ny\n", start(1, "t1", ""), end(2, "t1", "x\ny\n")));
        assertEquals(List.of("1 [t1]"), who("x\ny\n", "", start(1, "t1", "x\ny\n"), end(2, "t1", "")));
        String one = BASE.replace("a\n", "A\n");
        assertEquals(
                List.of(),
                who(BASE, BASE, start(1, "t1", BASE), end(2, "t1", one), start(3, "t2", one), end(4, "t2", BASE)));
    }
}
