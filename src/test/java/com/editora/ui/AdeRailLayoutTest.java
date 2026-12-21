package com.editora.ui;

import java.util.List;
import java.util.Set;

import com.editora.config.AdeWindowState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The side panes' layout (docs/ade-side-panes.md, "Moving and hiding"): order, hidden buttons, rail and edge. */
class AdeRailLayoutTest {

    @Test
    void theDefaultHasEveryPaneInOrderOnTheRightWithTheRailShown() {
        AdeRailLayout d = AdeRailLayout.DEFAULT;
        assertEquals(AdeWindowState.PANES, d.order());
        assertEquals(AdeWindowState.PANES, d.shown());
        assertTrue(d.visible());
        assertFalse(d.left());
        assertTrue(d.isDefault());
        assertTrue(AdeRailLayout.of(new AdeWindowState()).isDefault(), "a new window's state is the default");
    }

    @Test
    void aHiddenButtonLeavesTheRailAndComesBack() {
        AdeRailLayout off = AdeRailLayout.DEFAULT.withButton("plan", false);
        assertFalse(off.onRail("plan"));
        assertFalse(off.shown().contains("plan"));
        assertEquals(AdeWindowState.PANES, off.order(), "its place is kept");
        assertFalse(off.isDefault());
        assertTrue(off.withButton("plan", true).isDefault());
    }

    @Test
    void moveUpAndDownPassTheShownNeighbourAndStopAtTheEnds() {
        AdeRailLayout d = AdeRailLayout.DEFAULT; // diff, plan, terminal, files, …
        assertFalse(d.canMove("diff", -1), "the first cannot go up");
        assertFalse(d.canMove("debug", 1), "the last cannot go down");
        assertSame(d, d.moved("diff", -1));
        assertEquals(
                List.of("plan", "diff", "terminal"), d.moved("diff", 1).order().subList(0, 3));
        // Plan hidden: Diff moving down passes Terminal, the next button shown, not the hidden Plan alone.
        AdeRailLayout hidden = d.withButton("plan", false);
        assertEquals(
                List.of("terminal", "diff"), hidden.moved("diff", 1).shown().subList(0, 2));
        assertFalse(hidden.canMove("plan", 1), "a hidden button does not move");
    }

    @Test
    void aDropPutsTheButtonBeforeOrAfterItsTarget() {
        AdeRailLayout d = AdeRailLayout.DEFAULT;
        assertEquals("git", d.dropped("git", "diff", false).order().get(0));
        assertEquals(
                List.of("diff", "git", "plan"),
                d.dropped("git", "diff", true).order().subList(0, 3));
        assertEquals("diff", d.droppedAtEnd("diff").order().getLast());
        assertEquals(AdeWindowState.PANES.size(), d.droppedAtEnd("diff").order().size(), "every pane once");
    }

    @Test
    void itIsWrittenIntoTheStateAndReadBack() {
        AdeRailLayout l = AdeRailLayout.DEFAULT
                .dropped("git", "diff", false)
                .withButton("debug", false)
                .withVisible(false)
                .withLeft(true);
        AdeWindowState s = new AdeWindowState();
        l.writeTo(s);
        assertEquals("git", s.railOrder.get(0));
        assertEquals(List.of("debug"), s.railHidden);
        assertFalse(s.railVisible);
        assertTrue(s.panesLeft);
        assertEquals(l, AdeRailLayout.of(s));
    }

    @Test
    void anUnknownHiddenPaneIsDropped() {
        AdeRailLayout l = new AdeRailLayout(AdeWindowState.PANES, Set.of("nope", "pr"), true, false);
        assertEquals(Set.of("pr"), l.hidden());
    }
}
