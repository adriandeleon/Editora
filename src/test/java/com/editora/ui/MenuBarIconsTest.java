package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps the menu-bar icon map honest against the menu it decorates.
 *
 * <p>A mapping for a command that is not in any menu is dead weight nobody will ever see, and — the reason
 * this test exists — a mapping whose id is a TYPO is indistinguishable from one: the item simply renders
 * with an empty icon column, which is a legitimate state for half the entries.
 */
@Tag("guard")
class MenuBarIconsTest {

    private static List<String> menuCommandIds() {
        List<String> ids = new ArrayList<>();
        for (MenuBarModel.MenuSpec spec : MenuBarModel.menus(false, true)) {
            for (String entry : spec.allEntries()) {
                if (!MenuBarModel.SEPARATOR.equals(entry)) {
                    ids.add(entry);
                }
            }
        }
        return ids;
    }

    @Test
    void everyMappedCommandActuallyAppearsInAMenu() {
        Set<String> inMenus = new LinkedHashSet<>(menuCommandIds());
        List<String> orphans = MenuBarIcons.mappedCommandIds().stream()
                .filter(id ->
                        !inMenus.contains(id) && !MenuBarIcons.adeCommandIds().contains(id))
                .sorted()
                .toList();
        assertTrue(orphans.isEmpty(), "mapped to an icon but in no menu: " + orphans);
    }

    /**
     * The ADE window's rows (its menu bar and the session header's menus share this table): each is a command the ADE
     * window has, so a typo is caught, and none is one the IDE's menus have, so an ADE icon never changes the IDE's
     * menu bar.
     */
    @Test
    void theAdesMappedCommandsAreItsOwnAndNotTheIdes() throws Exception {
        Set<String> ade = new LinkedHashSet<>();
        for (String type : List.of(
                "com.editora.ui.AdeSessions",
                "com.editora.ui.AdeMcpServers",
                "com.editora.ui.AdeSessionFolders",
                "com.editora.ui.AdeSessionCosts",
                "com.editora.ade.AdeController")) {
            for (java.lang.reflect.Field f : Class.forName(type).getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == String.class) {
                    f.setAccessible(true);
                    ade.add((String) f.get(null));
                }
            }
        }
        for (String pane : com.editora.config.AdeWindowState.PANES) {
            ade.add(AdeWindow.paneCommand(pane));
        }
        Set<String> ide = new LinkedHashSet<>(menuCommandIds());
        assertFalse(MenuBarIcons.adeCommandIds().isEmpty());
        for (String id : MenuBarIcons.adeCommandIds()) {
            assertTrue(ade.contains(id), id + " is not a command of the ADE window");
            assertFalse(ide.contains(id), id + " is in the IDE's menus: map it with the IDE's commands");
        }
    }

    @Test
    void aCommandWithNoFittingGlyphGetsNoneRatherThanAnInventedOne() {
        // An icon that does not depict its item has to be read and then discounted, which is worse than
        // the empty column the layout reserves anyway.
        assertFalse(menuCommandIds().isEmpty());
        for (String id : List.of("edit.toggleComment", "view.toggleWhitespace", "nav.goToLine", "lsp.codeActions")) {
            assertTrue(MenuBarIcons.forCommand(id) == null, id + " should not have been given a glyph");
        }
    }

    @Test
    void anUnknownCommandIsSimplyUnmapped() {
        assertTrue(MenuBarIcons.forCommand("no.such.command") == null);
        assertTrue(MenuBarIcons.forCommand("") == null);
    }

    /**
     * Git's history of a file wears the Git Log glyph in the menu bar, as it does in the tab and Project-tree
     * menus; the clock is Local History's. They used to share the clock.
     */
    @Test
    void gitHistoryAndLocalHistoryDoNotShareAnIcon() {
        assertEquals(shape(Icons.gitLog()), shape(MenuBarIcons.forCommand("git.fileHistory")));
        assertEquals(shape(Icons.history()), shape(MenuBarIcons.forCommand("tool.fileHistory")));
        assertFalse(shape(Icons.gitLog()).equals(shape(Icons.history())));
    }

    /** The path data of an icon node, wherever in the node it is kept. */
    private static String shape(Node icon) {
        StringBuilder out = new StringBuilder();
        collect(icon, out);
        assertFalse(out.isEmpty(), "no path data found in " + icon);
        return out.toString();
    }

    private static void collect(Node node, StringBuilder out) {
        if (node instanceof SVGPath path) {
            out.append(path.getContent());
        }
        if (node instanceof Region region && region.getShape() instanceof SVGPath path) {
            out.append(path.getContent());
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }
}
