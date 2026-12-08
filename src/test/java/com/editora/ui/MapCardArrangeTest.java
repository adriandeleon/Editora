package com.editora.ui;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Tidy Cards and Gather Cards: where the open cards go (Map gaps round 4, item 2). */
class MapCardArrangeTest {

    @Test
    void tidyLeavesCardsThatCoverNothingWhereTheyAre() {
        List<double[]> cards = List.of(new double[] {0, 0, 100, 100}, new double[] {200, 0, 100, 100});
        double[][] corners = MapCardArrange.tidy(cards, true, 10);
        assertArrayEquals(new double[] {0, 0}, corners[0]);
        assertArrayEquals(new double[] {200, 0}, corners[1]);
    }

    @Test
    void tidyMovesACoveringCardBelowWhenTheMapFlowsAcrossAndRightWhenItFlowsDown() {
        List<double[]> cards = List.of(new double[] {50, 40, 100, 100}, new double[] {0, 0, 100, 100});
        double[][] across = MapCardArrange.tidy(cards, true, 10);
        assertArrayEquals(new double[] {0, 0}, across[1], "the upper one stays");
        assertArrayEquals(new double[] {50, 110}, across[0], "the lower one moves below it, a gap clear");
        double[][] down = MapCardArrange.tidy(cards, false, 10);
        assertArrayEquals(new double[] {0, 0}, down[1], "the left one stays");
        assertArrayEquals(new double[] {110, 40}, down[0], "the right one moves right of it");
    }

    @Test
    void tidyPushesOnPastEveryCardInTheWayAndLeavesNoneCovered() {
        List<double[]> cards = List.of(
                new double[] {0, 0, 300, 200},
                new double[] {10, 10, 300, 200},
                new double[] {20, 20, 300, 200},
                new double[] {0, 215, 300, 100});
        double[][] corners = MapCardArrange.tidy(cards, true, 10);
        for (int i = 0; i < cards.size(); i++) {
            for (int j = i + 1; j < cards.size(); j++) {
                assertFalse(covers(at(cards.get(i), corners[i]), at(cards.get(j), corners[j])), i + " and " + j);
            }
        }
        assertEquals(0, corners[0][1], "the first stays");
        assertEquals(210, corners[1][1]);
        assertEquals(420, corners[2][1]);
        assertEquals(630, corners[3][1], "a card that covered one pushed down is pushed on too");
    }

    @Test
    void pushAsideKeepsTheCardInPlaceAndMovesTheOneItCoversOnPastIt() {
        List<double[]> cards = List.of(new double[] {0, 0, 100, 100}, new double[] {20, 50, 100, 100});
        double[][] corners = MapCardArrange.pushAside(cards, 0, true, 10);
        assertArrayEquals(new double[] {0, 0}, corners[0], "the opened card stays");
        assertArrayEquals(new double[] {20, 110}, corners[1], "below it, a gap clear, at its own left edge");
        double[][] down = MapCardArrange.pushAside(cards, 0, false, 10);
        assertArrayEquals(new double[] {110, 50}, down[1], "right of it when the map flows down");
    }

    @Test
    void pushAsideMovesACardThatStartsBeforeItBack() {
        List<double[]> cards = List.of(new double[] {0, 200, 100, 100}, new double[] {0, 150, 100, 100});
        double[][] corners = MapCardArrange.pushAside(cards, 0, true, 10);
        assertArrayEquals(new double[] {0, 90}, corners[1], "above it, a gap clear");
    }

    @Test
    void pushAsideNeverPushesACardPastTheMapAreasTopItGoesOnPastInstead() {
        // MAP-8: the card above the one opened would go to y = 30 - 100 - 10 = -80, out of the area, its title bar
        // out of reach: it goes on below the opened card instead.
        List<double[]> cards = List.of(new double[] {0, 80, 100, 100}, new double[] {0, 30, 100, 100});
        double[][] corners = MapCardArrange.pushAside(cards, 0, true, 10, 14);
        assertArrayEquals(new double[] {0, 80}, corners[0], "the opened card stays");
        assertArrayEquals(new double[] {0, 190}, corners[1], "below it, a gap clear");
        double[][] left = MapCardArrange.pushAside(
                List.of(new double[] {80, 0, 100, 100}, new double[] {30, 0, 100, 100}), 0, false, 10, 14);
        assertArrayEquals(new double[] {190, 0}, left[1], "flowing down: right of it, not off the left edge");
        double[][] room = MapCardArrange.pushAside(
                List.of(new double[] {0, 300, 100, 100}, new double[] {0, 250, 100, 100}), 0, true, 10, 14);
        assertArrayEquals(new double[] {0, 190}, room[1], "with room above, still back");
    }

    @Test
    void pushAsideCascadesButLeavesCardsNothingMovedOnto() {
        List<double[]> cards = List.of(
                new double[] {0, 0, 100, 100}, // opened
                new double[] {0, 60, 100, 100}, // covered by it
                new double[] {0, 150, 100, 100}, // covered once the second moves
                new double[] {500, 0, 100, 100}, // far away, covering the next
                new double[] {520, 20, 100, 100});
        double[][] corners = MapCardArrange.pushAside(cards, 0, true, 10);
        assertArrayEquals(new double[] {0, 110}, corners[1]);
        assertArrayEquals(new double[] {0, 220}, corners[2], "pushed on by the one pushed");
        assertArrayEquals(new double[] {500, 0}, corners[3], "nothing moved onto it");
        assertArrayEquals(new double[] {520, 20}, corners[4], "an old overlap is left to Tidy Cards");
    }

    @Test
    void gatherLaysCardsInRowsAcrossTheAreaAndWrapsBelowTheTallest() {
        List<double[]> cards = List.of(
                new double[] {900, 900, 300, 200}, new double[] {-500, 40, 300, 250}, new double[] {5, 5, 300, 100});
        double[][] corners = MapCardArrange.gather(cards, 700, 12, 18, List.of());
        assertArrayEquals(new double[] {12, 12}, corners[0]);
        assertArrayEquals(new double[] {330, 12}, corners[1], "beside it, a gap clear");
        assertArrayEquals(new double[] {12, 12 + 250 + 18}, corners[2], "a new row below the tallest card");
    }

    @Test
    void gatherKeepsClearOfTheZoomBarAndTheOverview() {
        List<double[]> cards = List.of(new double[] {0, 0, 200, 100}, new double[] {0, 0, 200, 100});
        List<double[]> chrome = List.of(new double[] {220, 0, 100, 60});
        double[][] corners = MapCardArrange.gather(cards, 1000, 12, 18, chrome);
        assertArrayEquals(new double[] {12, 12}, corners[0]);
        assertArrayEquals(new double[] {338, 12}, corners[1], "past the chrome on its row");
        double[][] narrow = MapCardArrange.gather(cards, 500, 12, 18, chrome);
        assertArrayEquals(new double[] {12, 130}, narrow[1], "no room past it: the next row");
    }

    @Test
    void gatherPutsACardWiderThanTheAreaAtTheStartOfItsOwnRow() {
        List<double[]> cards = List.of(new double[] {0, 0, 100, 50}, new double[] {0, 0, 900, 80});
        double[][] corners = MapCardArrange.gather(cards, 600, 12, 18, List.of());
        assertArrayEquals(new double[] {12, 80}, corners[1]);
    }

    private static double[] at(double[] box, double[] corner) {
        return new double[] {corner[0], corner[1], box[2], box[3]};
    }

    private static boolean covers(double[] a, double[] b) {
        return Math.min(a[0] + a[2], b[0] + b[2]) - Math.max(a[0], b[0]) > 0.5
                && Math.min(a[1] + a[3], b[1] + b[3]) - Math.max(a[1], b[1]) > 0.5;
    }
}
