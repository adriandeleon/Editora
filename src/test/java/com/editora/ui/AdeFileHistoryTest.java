package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.history.HistoryRevision;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A file's history by turn (T3 of docs/ade-ide-tools.md), the pure part: the strip's points from the turns, the Local
 * History copies and the file now; which copies are read; what a restore refuses; and the agent's note (D3).
 */
class AdeFileHistoryTest {

    private static final String FILE = "/p/a.txt";

    private static AdeFileHistory.TurnIn turn(
            int n, long start, long end, @Nullable String before, @Nullable String left) {
        return new AdeFileHistory.TurnIn(
                n, start, end, false, before != null, before, left == null ? null : AgentRewindBook.hash(left));
    }

    private static HistoryRevision rev(long at, String reason) {
        return new HistoryRevision(FILE, at, 1, "sha" + at, reason);
    }

    private static AdeFileHistory.Saved saved(long at, String text) {
        return new AdeFileHistory.Saved(rev(at, HistoryRevision.REASON_SAVE), text);
    }

    /** Each point as "KIND turn text" ("-" for a text not kept, "∅" for no file), to compare in one line. */
    private static List<String> shape(List<AdeFileHistory.Point> points) {
        return points.stream()
                .map(p -> p.kind() + " " + p.turn() + " "
                        + (p.text() == null ? "-" : !p.exists() ? "∅" : p.text().strip()))
                .toList();
    }

    @Test
    void oneTurnIsBeforeTheTurnAndNow() {
        var points = AdeFileHistory.points(List.of(turn(1, 100, 200, "v0\n", "v1\n")), List.of(), "v1\n");
        assertEquals(List.of("BEFORE 1 v0", "TURN 1 v1", "NOW 0 v1"), shape(points));
    }

    @Test
    void aFileChangedBetweenTwoTurnsIsChangedOutside() {
        // Turn 1 left v1; the next turn found x before it wrote v2. Nothing kept v1 but turn 1's end checkpoint (H4).
        AdeFileHistory.TurnIn first = turn(1, 100, 200, "v0\n", "v1\n");
        AdeFileHistory.TurnIn kept =
                new AdeFileHistory.TurnIn(1, 100, 200, false, true, "v0\n", AgentRewindBook.hash("v1\n"), "v1\n");
        AdeFileHistory.TurnIn third = turn(3, 300, 400, "x\n", "v2\n");
        assertEquals(
                List.of("BEFORE 1 v0", "TURN 1 v1", "OUTSIDE 1 x", "TURN 3 v2", "NOW 0 v2"),
                shape(AdeFileHistory.points(List.of(kept, third), List.of(), "v2\n")));
        assertEquals(
                List.of("BEFORE 1 v0", "TURN 1 -", "OUTSIDE 1 x", "TURN 3 v2", "NOW 0 v2"),
                shape(AdeFileHistory.points(List.of(first, third), List.of(), "v2\n")),
                "without a checkpoint the turn's own text is not kept");
        // A checkpoint that does not hold what the agent left (written after the turn's end) is not the turn's.
        AdeFileHistory.TurnIn late =
                new AdeFileHistory.TurnIn(1, 100, 200, false, true, "v0\n", AgentRewindBook.hash("v1\n"), "x\n");
        assertEquals(
                "TURN 1 -",
                shape(AdeFileHistory.points(List.of(late, third), List.of(), "v2\n"))
                        .get(1));
    }

    @Test
    void localHistoryCopiesBetweenTurnsAreChangedOutsideAndOnesWhileATurnRanAreNot() {
        var points = AdeFileHistory.points(
                List.of(turn(1, 100, 200, "v0\n", "v1\n"), turn(2, 300, 400, "y\n", "v2\n")),
                List.of(
                        saved(150, "agent's own copy\n"), // while turn 1 ran
                        saved(210, "v1\n"), // the turn's own text, saved after it: no new point
                        saved(250, "x\n"),
                        saved(450, "v2\n"),
                        saved(500, "z\n")), // after the last turn
                "now\n");
        assertEquals(
                List.of(
                        "BEFORE 1 v0",
                        "TURN 1 v1",
                        "OUTSIDE 1 x",
                        "OUTSIDE 1 y",
                        "TURN 2 v2",
                        "OUTSIDE 2 z",
                        "NOW 0 now"),
                shape(points));
    }

    @Test
    void aRestoreBackToTheTurnsTextKeepsTheVersionsItReplaced() {
        // After turn 1, saved x, then the file restored to v1: the copies are still on the strip.
        var points = AdeFileHistory.points(
                List.of(turn(1, 100, 200, "v0\n", "v1\n")), List.of(saved(250, "x\n"), saved(260, "y\n")), "v1\n");
        assertEquals(List.of("BEFORE 1 v0", "TURN 1 v1", "OUTSIDE 1 x", "OUTSIDE 1 y", "NOW 0 v1"), shape(points));
    }

    @Test
    void aTurnsTextNoVersionHoldsIsNotKeptAndOneWithNoHashIsTheFirstAfterIt() {
        var lost = AdeFileHistory.points(List.of(turn(1, 100, 200, "v0\n", "v1\n")), List.of(), "x\n");
        assertEquals(List.of("BEFORE 1 v0", "TURN 1 -", "NOW 0 x"), shape(lost));
        var unknown = AdeFileHistory.points(
                List.of(new AdeFileHistory.TurnIn(1, 100, 200, false, true, "v0\n", null)),
                List.of(saved(250, "v1\n")),
                "x\n");
        assertEquals(List.of("BEFORE 1 v0", "TURN 1 v1", "NOW 0 x"), shape(unknown));
    }

    @Test
    void theTextBeforeATurnComesFromLocalHistoryWhenTheChangeSetsDroppedIt() {
        HistoryRevision during = rev(120, HistoryRevision.REASON_AGENT);
        var points = AdeFileHistory.points(
                List.of(turn(1, 100, 200, null, "v1\n")),
                List.of(new AdeFileHistory.Saved(during, "from history\n")),
                "v1\n");
        assertEquals(List.of("BEFORE 1 from history", "TURN 1 v1", "NOW 0 v1"), shape(points));
        var none = AdeFileHistory.points(List.of(turn(1, 100, 200, null, "v1\n")), List.of(), "v1\n");
        assertEquals("BEFORE 1 -", shape(none).getFirst());
    }

    @Test
    void aFileATurnCreatedDidNotExistBeforeAndAFileGoneIsGoneNow() {
        var points = AdeFileHistory.points(
                List.of(new AdeFileHistory.TurnIn(1, 100, 200, true, true, null, AgentRewindBook.hash("v1\n"))),
                List.of(),
                null);
        // Gone now, and no copy holds what the turn left: its text is not kept.
        assertEquals(List.of("BEFORE 1 ∅", "TURN 1 -", "NOW 0 ∅"), shape(points));
        assertTrue(AdeFileHistory.points(List.of(), List.of(), "x").isEmpty(), "no turn, no strip");
    }

    @Test
    void onlyThePicksAndTheNewestCopiesBetweenTurnsAreRead() {
        HistoryRevision before = rev(50, HistoryRevision.REASON_SAVE);
        HistoryRevision during = rev(150, HistoryRevision.REASON_AGENT);
        HistoryRevision between = rev(250, HistoryRevision.REASON_SAVE);
        HistoryRevision older = rev(10, HistoryRevision.REASON_SAVE);
        List<HistoryRevision> all = List.of(older, before, during, between);
        // The change sets keep the text before: only the copy between turns is read.
        assertEquals(List.of(between), AdeFileHistory.wanted(List.of(turn(1, 100, 200, "v0\n", "v1\n")), all));
        // They dropped it: Local History's version from before the turn (the copy while it ran) is read too.
        assertEquals(List.of(during, between), AdeFileHistory.wanted(List.of(turn(1, 100, 200, null, "v1\n")), all));
        assertTrue(AdeFileHistory.wanted(List.of(), all).isEmpty());
        // At most MAX_SAVED copies between turns, the newest.
        List<HistoryRevision> many = new java.util.ArrayList<>();
        for (int i = 0; i < AdeFileHistory.MAX_SAVED + 5; i++) {
            many.add(rev(1_000 + i, HistoryRevision.REASON_SAVE));
        }
        List<HistoryRevision> read = AdeFileHistory.wanted(List.of(turn(1, 100, 200, "v0\n", "v1\n")), many);
        assertEquals(AdeFileHistory.MAX_SAVED, read.size());
        assertFalse(read.contains(many.getFirst()), "the oldest are left");
    }

    @Test
    void aRestoreIsRefusedForNowANotKeptVersionAFileThatDidNotExistAGoneFileAndTheSameText() {
        var now = new AdeFileHistory.Point(AdeFileHistory.Kind.NOW, 0, 0, "x\n", true);
        var before = new AdeFileHistory.Point(AdeFileHistory.Kind.BEFORE, 1, 100, "v0\n", true);
        assertEquals(tr("ade.fileHistory.restore.isNow"), AdeFileHistory.refusal(now, now, "a.txt"));
        assertEquals(
                tr("ade.fileHistory.restore.notKept"),
                AdeFileHistory.refusal(
                        new AdeFileHistory.Point(AdeFileHistory.Kind.TURN, 1, 200, null, true), now, "a.txt"));
        assertEquals(
                tr("ade.fileHistory.restore.noFile", "a.txt"),
                AdeFileHistory.refusal(
                        new AdeFileHistory.Point(AdeFileHistory.Kind.BEFORE, 1, 100, "", false), now, "a.txt"));
        assertEquals(
                tr("ade.fileHistory.restore.gone", "a.txt"),
                AdeFileHistory.refusal(
                        before, new AdeFileHistory.Point(AdeFileHistory.Kind.NOW, 0, 0, "", false), "a.txt"));
        assertEquals(
                tr("ade.fileHistory.restore.same", "a.txt"),
                AdeFileHistory.refusal(
                        before, new AdeFileHistory.Point(AdeFileHistory.Kind.NOW, 0, 0, "v0\r\n", true), "a.txt"));
        assertNull(AdeFileHistory.refusal(before, now, "a.txt"));
    }

    @Test
    void theAgentIsToldWhichVersionTheFileIsBackToNamedFromTheFolder() {
        // Absolute on every platform: on Windows "/p" has no drive, and a path that is not absolute is named whole.
        Path root = Path.of("/p").toAbsolutePath();
        Path file = root.resolve("src").resolve("a.txt");
        String name = Path.of("src", "a.txt").toString();
        assertEquals(
                tr("ade.fileHistory.agent.before", name, 2),
                AdeFileHistory.agentNote(
                        new AdeFileHistory.Point(AdeFileHistory.Kind.BEFORE, 2, 0, "", true), file, root));
        assertEquals(
                tr("ade.fileHistory.agent.turn", name, 3),
                AdeFileHistory.agentNote(
                        new AdeFileHistory.Point(AdeFileHistory.Kind.TURN, 3, 0, "", true), file, root));
        assertEquals(
                tr("ade.fileHistory.agent.outside", file.toString(), 3),
                AdeFileHistory.agentNote(
                        new AdeFileHistory.Point(AdeFileHistory.Kind.OUTSIDE, 3, 0, "", true), file, null));
        assertTrue(tr("ade.fileHistory.agent.before", "a.txt", 2).contains("before turn 2"));
    }

    @Test
    void thePointsAreNamedOnTheStrip() {
        assertEquals(
                List.of(
                        tr("ade.fileHistory.before"),
                        tr("ade.fileHistory.turn", 3),
                        tr("ade.fileHistory.outside"),
                        tr("ade.fileHistory.now")),
                List.of(
                        AdeFileHistory.label(new AdeFileHistory.Point(AdeFileHistory.Kind.BEFORE, 1, 0, "", true)),
                        AdeFileHistory.label(new AdeFileHistory.Point(AdeFileHistory.Kind.TURN, 3, 0, "", true)),
                        AdeFileHistory.label(new AdeFileHistory.Point(AdeFileHistory.Kind.OUTSIDE, 3, 0, "", true)),
                        AdeFileHistory.label(new AdeFileHistory.Point(AdeFileHistory.Kind.NOW, 0, 0, "", true))));
        assertTrue(AdeFileHistory.tip(new AdeFileHistory.Point(AdeFileHistory.Kind.TURN, 1, 0, null, true))
                .contains(tr("ade.fileHistory.notKept")));
    }
}
