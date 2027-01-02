package com.editora.ui;

import java.lang.reflect.Modifier;

import com.editora.ui.standin.PackagePrivateGlass;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ABOUT-01, WIN-15: About and Settings in macOS's application menu: reaching the menu, and the Settings title. */
class MacAppMenuTest {

    @Test
    void settingsDropsItsCategoryTakesAnEllipsisAndShowsTheChord() {
        assertEquals("Settings…   ⌘,", MacAppMenu.settingsTitle("View: Settings", "⌘,"));
        assertEquals("Einstellungen…", MacAppMenu.settingsTitle("Ansicht: Einstellungen", null));
        assertEquals("Settings…", MacAppMenu.settingsTitle("Settings", " "));
    }

    /** Glass's {@code MacApplication} is package-private, which used to refuse the call and leave the menu bare. */
    @Test
    void theMenuIsReachedThroughAPackagePrivateApplicationClass() throws Exception {
        assertEquals("the menu", MacAppMenu.Glass.appleMenu(PackagePrivateGlass.application("the menu")));
    }

    /** The real class, which only macOS's JavaFX has: fails if a JavaFX update renames what the menu needs. */
    @Test
    @EnabledOnOs(OS.MAC)
    void macOsJavaFxStillHandsOutItsApplicationMenu() throws Exception {
        Class<?> glass = Class.forName("com.sun.glass.ui.mac.MacApplication", false, MacAppMenu.class.getClassLoader());
        var getAppleMenu = glass.getMethod("getAppleMenu");
        assertEquals("com.sun.glass.ui.Menu", getAppleMenu.getReturnType().getName());
        assertTrue(!Modifier.isStatic(getAppleMenu.getModifiers()) && getAppleMenu.trySetAccessible());
    }
}
