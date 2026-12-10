package com.editora.ui;

import com.editora.base.Os;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtendedWindowTest {

    @Test
    void linuxMayUseIt() {
        // The BSDs and any other Unix count as Linux (Os.parse), where the desktop draws the decorations anyway.
        assertTrue(ExtendedWindow.supportedOn(Os.Kind.LINUX));
    }

    @Test
    void macIsExcludedBecauseTheMenuBelongsToTheSystemBar() {
        assertFalse(ExtendedWindow.supportedOn(Os.Kind.MAC));
    }

    @Test
    void windowsMayUseItToo() {
        assertTrue(ExtendedWindow.supportedOn(Os.Kind.WINDOWS));
    }

    @Test
    void theSettingAndThePlatformMustBothAgree() {
        assertTrue(ExtendedWindow.enabled(true, Os.Kind.LINUX));
        assertFalse(ExtendedWindow.enabled(false, Os.Kind.LINUX), "off is off even where it would work");
        assertFalse(ExtendedWindow.enabled(true, Os.Kind.MAC), "and on is not enough where it should not");
        assertTrue(ExtendedWindow.enabled(true, Os.Kind.WINDOWS));
    }
}
