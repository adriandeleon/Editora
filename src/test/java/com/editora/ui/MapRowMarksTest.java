package com.editora.ui;

import javafx.scene.paint.Color;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** A Project Map row's marks keep their ink on the focused selected row, which is filled with the accent (MAP-3). */
class MapRowMarksTest {

    private static final Color ACCENT = Color.web("#0f8a8a");
    private static final Color ON_ACCENT = Color.WHITE;
    private static final Color GREEN = Color.web("#2da44e");

    @Test
    void theTodoDotIsDrawnInTheAccentElsewhereAndInTheLabelsInkOnTheAccent() {
        assertEquals(ACCENT, MapRowMarks.todoInk(false, ACCENT, ON_ACCENT));
        Color onRow = MapRowMarks.todoInk(true, ACCENT, ON_ACCENT);
        assertNotEquals(ACCENT, onRow, "an accent dot on an accent row cannot be seen");
        assertEquals(ON_ACCENT, onRow);
    }

    @Test
    void theCoverageStripesRanPartIsGreenElsewhereAndTheLabelsInkOnTheAccent() {
        assertEquals(GREEN, MapRowMarks.ranInk(false, GREEN, ON_ACCENT));
        assertEquals(ON_ACCENT, MapRowMarks.ranInk(true, GREEN, ON_ACCENT), "green on teal reads as nothing");
    }
}
