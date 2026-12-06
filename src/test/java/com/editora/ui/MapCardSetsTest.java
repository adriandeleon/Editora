package com.editora.ui;

import java.util.List;
import java.util.Set;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.config.ProjectMapState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The card groups' sums (Map gaps round 4, item 5): outlines, colours, Alt+arrow steps, where a set comes. */
class MapCardSetsTest {

    @Test
    void anOutlineHoldsItsCardsWithPadding() {
        assertNull(MapCardSets.bounds(List.of(), 10));
        assertArrayEquals(
                new double[] {-10, 0, 330, 230},
                MapCardSets.bounds(List.of(new double[] {0, 10, 100, 50}, new double[] {200, 100, 110, 120}), 10),
                0.001);
    }

    @Test
    void thePaletteHasSixDistinctColoursAndWrapsRound() {
        for (int i = 0; i < MapCardSets.COLOURS; i++) {
            for (int j = i + 1; j < MapCardSets.COLOURS; j++) {
                assertNotEquals(MapCardSets.colour(i), MapCardSets.colour(j));
            }
        }
        assertEquals(MapCardSets.colour(1), MapCardSets.colour(MapCardSets.COLOURS + 1));
        assertEquals(MapCardSets.COLOURS, MapCardSets.COLOUR_KEYS.size());
    }

    @Test
    void altWithAnArrowStepsAGroupAndNothingElseDoes() {
        assertArrayEquals(new double[] {1, 0}, MapCardSets.altStep(key(KeyCode.RIGHT, true, false)), 0);
        assertArrayEquals(new double[] {0, -1}, MapCardSets.altStep(key(KeyCode.UP, true, false)), 0);
        assertNull(MapCardSets.altStep(key(KeyCode.RIGHT, false, false)), "no Alt");
        assertNull(MapCardSets.altStep(key(KeyCode.RIGHT, true, true)), "Alt+Shift resizes a card");
        assertNull(MapCardSets.altStep(key(KeyCode.A, true, false)));
    }

    @Test
    void anAddedSetComesBesideTheOpenCardsAsOneBlockWhereThereIsRoom() {
        ProjectMapState.Card a = new ProjectMapState.Card("a", 100, 300, 400, 300, 1, false);
        ProjectMapState.Card b = new ProjectMapState.Card("b", 600, 250, 400, 300, 1, false);
        double margin = ProjectMapPreview.EDGE_MARGIN;
        double gap = 2 * MapCardSets.PAD + 24;
        assertArrayEquals(
                new double[] {margin - 100, margin - 250},
                ProjectMapView.viewsAddShift(List.of(a, b), List.of(), 3000, 2000, 1),
                0.001,
                "nothing open: the map's top left");
        List<double[]> open = List.of(new double[] {40, 60, 500, 400});
        double[] right = ProjectMapView.viewsAddShift(List.of(a, b), open, 3000, 2000, 1);
        assertEquals(540 + gap - 100, right[0], 0.001, "right of what is open");
        assertEquals(60 - 250, right[1], 0.001, "level with its top");
        double[] below = ProjectMapView.viewsAddShift(List.of(a, b), open, 1200, 2000, 1);
        assertEquals(40 - 100, below[0], 0.001, "no room on the right: below, from its left");
        assertEquals(460 + gap - 250, below[1], 0.001);
        assertArrayEquals(
                right,
                ProjectMapView.viewsAddShift(List.of(a, b), open, 1200, 700, 1),
                0.001,
                "no room either way: the right all the same");
        ProjectMapState.Card placed = new ProjectMapState.Card("c", Double.NaN, Double.NaN, 0, 0, 1, false);
        assertArrayEquals(new double[] {0, 0}, ProjectMapView.viewsAddShift(List.of(placed), open, 3000, 2000, 1), 0);
    }

    @Test
    void gatherStartsAGroupOnARowOfItsOwn() {
        List<double[]> cards =
                List.of(new double[] {0, 0, 100, 50}, new double[] {0, 0, 100, 50}, new double[] {0, 0, 100, 50});
        double[][] corners = MapCardArrange.gather(cards, 1000, 10, 5, List.of(), Set.of(0, 2));
        assertEquals(corners[0][1], corners[1][1], 0.001, "one group, one row");
        assertEquals(10 + 50 + 5, corners[2][1], 0.001, "the next group: the next row");
        assertEquals(10, corners[2][0], 0.001);
    }

    private static KeyEvent key(KeyCode code, boolean alt, boolean shift) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, alt, false);
    }
}
