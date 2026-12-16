package com.editora.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The button a mouse event tells the browser of: a move names the button it holds, or Chromium takes a drag for a
 * hover (the preview's scrollbar could not be dragged); a press, a release and a plain move are as given.
 */
class CdpTabMouseButtonTest {

    private static BrowserTab.MouseEvent move(int buttons) {
        return new BrowserTab.MouseEvent(BrowserTab.MouseAction.MOVED, 1, 2, BrowserTab.Button.NONE, buttons, 0, 0);
    }

    @Test
    void aMoveWithAButtonHeldNamesIt() {
        assertEquals(BrowserTab.Button.LEFT, CdpTab.button(move(BrowserTab.Button.LEFT.bit)));
        assertEquals(BrowserTab.Button.RIGHT, CdpTab.button(move(BrowserTab.Button.RIGHT.bit)));
        assertEquals(BrowserTab.Button.MIDDLE, CdpTab.button(move(BrowserTab.Button.MIDDLE.bit)));
        assertEquals(
                BrowserTab.Button.LEFT,
                CdpTab.button(move(BrowserTab.Button.LEFT.bit | BrowserTab.Button.RIGHT.bit)),
                "left first");
        assertEquals(
                BrowserTab.Button.MIDDLE,
                CdpTab.button(move(BrowserTab.Button.MIDDLE.bit | BrowserTab.Button.RIGHT.bit)),
                "then middle");
    }

    @Test
    void aMoveWithNoButtonHeldNamesNone() {
        assertEquals(BrowserTab.Button.NONE, CdpTab.button(move(0)));
    }

    @Test
    void aPressOrReleaseKeepsItsButton() {
        assertEquals(
                BrowserTab.Button.RIGHT,
                CdpTab.button(new BrowserTab.MouseEvent(
                        BrowserTab.MouseAction.PRESSED, 1, 2, BrowserTab.Button.RIGHT, 3, 1, 0)));
        assertEquals(
                BrowserTab.Button.LEFT,
                CdpTab.button(new BrowserTab.MouseEvent(
                        BrowserTab.MouseAction.RELEASED, 1, 2, BrowserTab.Button.LEFT, 0, 1, 0)));
    }
}
