package com.editora.ade;

import javafx.geometry.Rectangle2D;

import com.editora.config.AdeWindowState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ADE window's pure layout rules: divider positions, fitting the window on its screen, the header's chat title. */
class AdeControllerLayoutTest {

    private static final double EPS = 1e-9;

    /** A state with both side columns shown: the side pane starts closed on a first launch (UI/UX review, V5). */
    private static AdeWindowState shown() {
        AdeWindowState s = new AdeWindowState();
        s.paneVisible = true;
        return s;
    }

    @Test
    void aDividerPositionIsItsCentreSoTheColumnsGetTheirWholeSavedWidths() {
        AdeWindowState s = shown(); // sidebar 260, pane 480, both shown
        double[] at = AdeController.dividers(1000, 4, s);
        // JavaFX puts a divider's centre at its position: the sidebar ends 2 px (half the divider) before it.
        assertArrayEquals(new double[] {262 / 1000.0, 1 - 482 / 1000.0}, at, EPS);
        assertEquals(260, at[0] * 1000 - 2, EPS, "sidebar width");
        assertEquals(480, 1000 - (at[1] * 1000 + 2), EPS, "pane width");
    }

    @Test
    void sidePanesAtTheLeftEdgeGetTheSameWidthsMirrored() {
        AdeWindowState s = shown(); // sidebar 260, pane 480, both shown
        s.panesLeft = true;
        double[] at = AdeController.dividers(1000, 4, s);
        // Pane first, then the middle, then the sidebar: each column keeps its whole saved width.
        assertArrayEquals(new double[] {482 / 1000.0, 1 - 262 / 1000.0}, at, EPS);
        assertEquals(480, at[0] * 1000 - 2, EPS, "pane width");
        assertEquals(260, 1000 - (at[1] * 1000 + 2), EPS, "sidebar width");
        s.sidebarVisible = false;
        assertArrayEquals(new double[] {482 / 1000.0}, AdeController.dividers(1000, 4, s), EPS);
        s.sidebarVisible = true;
        s.paneVisible = false;
        assertArrayEquals(new double[] {1 - 262 / 1000.0}, AdeController.dividers(1000, 4, s), EPS);
    }

    @Test
    void aPaneLaidOverTheTranscriptHasNoDivider() {
        AdeWindowState s = shown(); // the pane open, but laid over: only the sidebar is a column of the split
        assertArrayEquals(new double[] {262 / 1000.0}, AdeController.dividers(1000, 4, s, 0, false), EPS);
        s.panesLeft = true; // the sidebar at the right: its divider, not the pane's
        assertArrayEquals(new double[] {1 - 262 / 1000.0}, AdeController.dividers(1000, 4, s, 0, false), EPS);
    }

    @Test
    void aHiddenColumnHasNoDivider() {
        AdeWindowState s = shown();
        s.sidebarVisible = false;
        assertArrayEquals(new double[] {1 - 482 / 1000.0}, AdeController.dividers(1000, 4, s), EPS);
        s.sidebarVisible = true;
        s.paneVisible = false;
        assertArrayEquals(new double[] {262 / 1000.0}, AdeController.dividers(1000, 4, s), EPS);
        s.sidebarVisible = false;
        assertEquals(0, AdeController.dividers(1000, 4, s).length);
    }

    @Test
    void aNarrowSplitStillLeavesTheTranscriptRoom() {
        double[] at = AdeController.dividers(500, 4, shown());
        assertEquals(0.45, at[0], EPS);
        assertTrue(at[1] >= at[0] + 0.1 - EPS);
    }

    @Test
    void aMiddleColumnThatNeedsRoomNarrowsThePaneThenTheSidebar() {
        AdeWindowState s = shown(); // sidebar 260, pane 480
        // 1280 wide, the split view's 728: the pane gives 200 of its 480, down to 280 (M6 smoke S2).
        double[] at = AdeController.dividers(1280, 4, s, 728);
        assertEquals(260, at[0] * 1280 - 2, 1e-6, "the sidebar keeps its width");
        assertEquals(284, 1280 - (at[1] * 1280 + 2), 1e-6, "the pane gives what the middle needs");
        // 1000 wide: the pane is at its minimum, and the sidebar gives the rest, down to its own.
        at = AdeController.dividers(1000, 4, s, 728);
        assertEquals(AdeWindowState.MIN_PANE_WIDTH, 1000 - (at[1] * 1000 + 2), 1e-6);
        assertEquals(AdeWindowState.MIN_SIDEBAR_WIDTH, at[0] * 1000 - 2, 1e-6);
        // Room enough: nothing moves.
        assertArrayEquals(AdeController.dividers(2000, 4, s), AdeController.dividers(2000, 4, s, 728), EPS);
    }

    @Test
    void aWindowLargerThanItsScreenIsShrunkAndMovedOnto() {
        Rectangle2D screen = new Rectangle2D(0, 0, 1600, 1000);
        // 1100 × 700 at 150 % UI zoom, saved at (50, 40): 1650 × 1050 would spill off the right and bottom.
        assertArrayEquals(new double[] {1600, 1000, 0, 0}, AdeController.fit(1650, 1050, 50.0, 40.0, screen), EPS);
        // It fits: kept where it was.
        assertArrayEquals(new double[] {1280, 800, 50, 40}, AdeController.fit(1280, 800, 50.0, 40.0, screen), EPS);
        // Past the right edge: moved back in.
        assertArrayEquals(new double[] {1280, 800, 320, 40}, AdeController.fit(1280, 800, 900.0, 40.0, screen), EPS);
    }

    @Test
    void aWindowWithNoPlaceIsCentredAtAFittingSize() {
        Rectangle2D screen = new Rectangle2D(0, 0, 1366, 728);
        double[] at = AdeController.fit(1600, 1000, null, null, screen);
        assertEquals(1366, at[0], EPS);
        assertEquals(728, at[1], EPS);
        assertTrue(Double.isNaN(at[2]) && Double.isNaN(at[3]), "centred");
    }
}
