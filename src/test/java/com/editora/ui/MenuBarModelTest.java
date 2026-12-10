package com.editora.ui;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.editor.MenuTitles;
import com.editora.i18n.Catalogs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the menu-bar table. A mistyped command id would compile, and the menu would simply render an item
 * that does nothing when clicked — silent, and only findable by clicking every entry by hand. Checking the
 * ids against the i18n catalog catches it at build time without needing a toolkit or a live registry, since
 * every registered command is required to have a {@code command.<id>} title there anyway.
 */
class MenuBarModelTest {

    private static Properties messages() throws Exception {
        Properties p = new Properties();
        try (InputStream in = MenuBarModelTest.class.getResourceAsStream("/com/editora/i18n/messages.properties")) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @Test
    void everyReferencedCommandExists() throws Exception {
        Properties messages = messages();
        List<String> unknown = new ArrayList<>();
        for (String id : MenuBarModel.allCommandIds()) {
            if (!messages.containsKey("command." + id)) {
                unknown.add(id);
            }
        }
        assertTrue(unknown.isEmpty(), "menu entries naming commands that do not exist: " + unknown);
    }

    /** The AI menu is on the bar while AI's master switch is on, after Tools, and never in Simple UI mode. */
    @Test
    void theAiMenuIsThereOnlyWhileAiIsOn() {
        assertFalse(titles(MenuBarModel.menus(false, false)).contains("menubar.ai"), "AI off: no AI menu");
        assertFalse(titles(MenuBarModel.menus(true, true)).contains("menubar.ai"), "Simple UI mode: no AI menu");
        List<String> on = titles(MenuBarModel.menus(false, true));
        assertEquals(on.indexOf("menubar.tools") + 1, on.indexOf("menubar.ai"), "AI comes right after Tools: " + on);
        assertEquals(MenuBarModel.menus(false, false).size() + 1, on.size(), "and is the only menu it adds");
    }

    /**
     * Every AI Action and AI Agent command is in the AI menu, so a new one is not left reachable from the palette
     * only. Sending the prompt is the composer's own key, and a Settings-window button is not a command a menu
     * can run.
     */
    @Test
    void theAiMenuReachesEveryAiCommand() throws Exception {
        List<String> ai = MenuBarModel.menus(false, true).stream()
                .filter(m -> "menubar.ai".equals(m.titleKey()))
                .findFirst()
                .orElseThrow()
                .allEntries();
        List<String> missing = new ArrayList<>();
        for (String key : messages().stringPropertyNames()) {
            Matcher m = AI_COMMAND.matcher(key);
            if (!m.matches()) {
                continue;
            }
            String id = m.group(1);
            // Settings-window buttons (New Endpoint Token) run on their page, not from the registry.
            if (!"agent.send".equals(id) && !PanelCommands.SETTINGS.contains(id) && !ai.contains(id)) {
                missing.add(id);
            }
        }
        assertTrue(missing.isEmpty(), "AI commands the AI menu does not reach: " + missing);
    }

    /**
     * Agent: Fix Problem at Caret (#2047) is with the agent's other rows at the top of the AI menu, after Add
     * Selection: it landed beside the AI menu (#2046) and was missing from it, which turned master red.
     */
    @Test
    void theAiMenuAsksTheAgentToFixTheProblemAtTheCaret() {
        List<String> top = MenuBarModel.menus(false, true).stream()
                .filter(m -> "menubar.ai".equals(m.titleKey()))
                .findFirst()
                .orElseThrow()
                .entries();
        assertEquals(top.indexOf("agent.addSelection") + 1, top.indexOf("agent.fixProblemAtCaret"), "AI menu: " + top);
    }

    /**
     * The AI menu's top level stays short: it had grown to some fifty rows, taller than a laptop screen, so
     * everything past the daily rows is one level down. A submenu counts as one row, a separator as none.
     */
    @Test
    void theAiMenusTopLevelFitsALaptopScreen() {
        MenuBarModel.MenuSpec ai = MenuBarModel.menus(false, true).stream()
                .filter(m -> "menubar.ai".equals(m.titleKey()))
                .findFirst()
                .orElseThrow();
        long inline = ai.entries().stream()
                .filter(e -> !MenuBarModel.SEPARATOR.equals(e))
                .count();
        long trailing = ai.submenus().stream()
                .filter(s -> !ai.entries().contains(MenuBarModel.submenu(s.titleKey())))
                .count();
        long rows = inline + trailing;
        assertTrue(rows <= 24, "AI menu top level has " + rows + " rows: " + ai.entries());
    }

    private static final Pattern AI_COMMAND = Pattern.compile("command\\.((?:ai|agent|mcp|claudeIde)\\.[A-Za-z]+)");

    private static List<String> titles(List<MenuBarModel.MenuSpec> menus) {
        return menus.stream().map(MenuBarModel.MenuSpec::titleKey).toList();
    }

    /** Finished Git features that were reachable from a context menu or the palette only. */
    @Test
    void theVcsMenuReachesEveryFinishedGitFeature() {
        List<String> all = MenuBarModel.allCommandIds();
        for (String id : List.of(
                "git.stageAll",
                "diff.vsBranch",
                "diff.vsTag",
                "diff.vsCommit",
                "merge.resolve",
                "git.toggleBlame",
                "git.stashDrop",
                "git.addToGitignore",
                "git.init")) {
            assertTrue(all.contains(id), id + " is missing from the menu bar");
        }
    }

    /**
     * The Spring Boot tool window is in Window with the other tool windows, and Add Starters and the two conversions
     * are in Tools ▸ Spring Boot: they were reachable from the palette only.
     */
    @Test
    void theSpringBootCommandsAreOnTheMenuBar() {
        List<MenuBarModel.MenuSpec> menus = MenuBarModel.menus(false);
        List<String> window = menus.stream()
                .filter(m -> "menubar.window".equals(m.titleKey()))
                .findFirst()
                .orElseThrow()
                .entries();
        assertEquals(window.indexOf("tool.collaboration") + 1, window.indexOf("tool.springBoot"), window.toString());
        MenuBarModel.MenuSpec tools = menus.stream()
                .filter(m -> "menubar.tools".equals(m.titleKey()))
                .findFirst()
                .orElseThrow();
        assertTrue(tools.entries().contains(MenuBarModel.submenu("menubar.tools.springBoot")), tools.toString());
        List<String> spring = tools.submenus().stream()
                .filter(m -> "menubar.tools.springBoot".equals(m.titleKey()))
                .findFirst()
                .orElseThrow()
                .entries();
        for (String id :
                List.of("springBoot.addStarters", "springBoot.propertiesToYaml", "springBoot.yamlToProperties")) {
            assertTrue(spring.contains(id), id + " is missing from Tools ▸ Spring Boot: " + spring);
        }
    }

    /** An inline-submenu entry names a submenu of the same menu; one that names none would show nothing. */
    @Test
    void everyInlineSubmenuEntryNamesASubmenu() {
        for (boolean simple : new boolean[] {false, true}) {
            for (MenuBarModel.MenuSpec menu : MenuBarModel.menus(simple, true)) {
                for (String entry : menu.entries()) {
                    String key = MenuBarModel.inlineSubmenu(entry);
                    if (key != null) {
                        assertTrue(
                                menu.submenus().stream().anyMatch(m -> key.equals(m.titleKey())),
                                menu.titleKey() + " places a submenu it does not have: " + key);
                    }
                }
            }
        }
        assertFalse(MenuBarModel.allCommandIds().stream().anyMatch(id -> MenuBarModel.inlineSubmenu(id) != null));
    }

    @Test
    void theFileMenuReachesSaveAllRevertAndReopenClosedTab() {
        List<String> file = MenuBarModel.menus(false).get(0).entries();
        for (String id : List.of("file.saveAll", "file.revert", "buffer.reopenClosed")) {
            assertTrue(file.contains(id), id + " is missing from File: " + file);
        }
    }

    @Test
    void everyMenuTitleIsLocalized() throws Exception {
        Properties messages = messages();
        List<String> missing = new ArrayList<>();
        for (MenuBarModel.MenuSpec menu : MenuBarModel.menus(false, true)) {
            if (!messages.containsKey(menu.titleKey())) {
                missing.add(menu.titleKey());
            }
            for (MenuBarModel.MenuSpec submenu : menu.submenus()) {
                if (!messages.containsKey(submenu.titleKey())) {
                    missing.add(submenu.titleKey());
                }
            }
        }
        assertTrue(missing.isEmpty(), "menu titles with no i18n key: " + missing);
    }

    /** A command listed twice would appear in two menus, which is a mistake rather than a feature. */
    @Test
    void noCommandAppearsTwice() {
        List<String> all = new ArrayList<>();
        for (MenuBarModel.MenuSpec menu : MenuBarModel.menus(false, true)) {
            for (String e : menu.allEntries()) {
                if (!MenuBarModel.SEPARATOR.equals(e)) {
                    all.add(e);
                }
            }
        }
        assertEquals(all.size(), all.stream().distinct().count(), "a command is listed in more than one menu");
    }

    /** A leading, trailing or doubled separator renders as a stray line in the menu. */
    @Test
    void separatorsAreWellPlaced() {
        List<MenuBarModel.MenuSpec> every = new ArrayList<>();
        for (MenuBarModel.MenuSpec menu : MenuBarModel.menus(false, true)) {
            every.add(menu);
            every.addAll(menu.submenus());
        }
        for (MenuBarModel.MenuSpec menu : every) {
            List<String> e = menu.entries();
            assertFalse(e.isEmpty(), menu.titleKey() + " is empty");
            assertFalse(MenuBarModel.SEPARATOR.equals(e.get(0)), menu.titleKey() + " starts with a separator");
            assertFalse(MenuBarModel.SEPARATOR.equals(e.get(e.size() - 1)), menu.titleKey() + " ends with a separator");
            for (int i = 1; i < e.size(); i++) {
                boolean doubled =
                        MenuBarModel.SEPARATOR.equals(e.get(i)) && MenuBarModel.SEPARATOR.equals(e.get(i - 1));
                assertFalse(doubled, menu.titleKey() + " has two separators in a row at " + i);
            }
        }
    }

    /**
     * Printing the file and exporting it to PDF are in File, in <b>both</b> menu tables.
     *
     * <p>They were in the palette only. The File menu listed just the two <em>preview</em> commands, which
     * are disabled for a source file — so the menu said printing was unavailable — and Simple UI mode's had
     * no print entry at all. The default keymap binds no chord to either, so the menu is the way in.
     */
    @Test
    void bothFileMenusPrintAndExportTheCurrentFile() {
        for (boolean simple : new boolean[] {false, true}) {
            List<String> file = MenuBarModel.menus(simple).stream()
                    .filter(m -> "menubar.file".equals(m.titleKey()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no File menu, simple=" + simple))
                    .allEntries();
            assertTrue(file.contains("editor.print"), "File should offer Print (simple=" + simple + "): " + file);
            assertTrue(
                    file.contains("editor.exportPdf"),
                    "File should offer Export to PDF (simple=" + simple + "): " + file);
        }
        // In the full menu they sit with the preview's own print and export entries, the file first.
        List<String> full = MenuBarModel.menus(false).get(0).entries();
        // The selection-only twins are in the editor's context menu and the palette: the File menu is at the
        // height the screen allows (MenuPopupBoundsFxTest).
        assertFalse(full.contains("editor.printSelection"), full.toString());
        assertFalse(full.contains("editor.exportSelectionPdf"), full.toString());
        assertEquals(full.indexOf("editor.print") + 1, full.indexOf("preview.print"), full.toString());
        // The export formats share one submenu, shown right after the print entries.
        assertEquals(
                full.indexOf("preview.print") + 1,
                full.indexOf(MenuBarModel.submenu("menubar.file.export")),
                full.toString());
        List<String> export = MenuBarModel.menus(false).get(0).submenus().stream()
                .filter(m -> "menubar.file.export".equals(m.titleKey()))
                .findFirst()
                .orElseThrow()
                .entries();
        assertEquals(export.indexOf("editor.exportPdf") + 2, export.indexOf("preview.exportPdf"), export.toString());
        // The ways to start a project share one submenu.
        assertEquals(
                List.of("project.newFromTemplate", "maven.newProject", "springBoot.newProject"),
                MenuBarModel.menus(false).get(0).submenus().stream()
                        .filter(m -> "menubar.file.newProject".equals(m.titleKey()))
                        .findFirst()
                        .orElseThrow()
                        .entries());
        assertTrue(full.contains(MenuBarModel.submenu("menubar.file.newProject")), full.toString());
        List<String> simpleFile = MenuBarModel.menus(true).get(0).entries();
        assertFalse(
                simpleFile.contains("editor.printSelection"), "the Simple menu keeps to the two whole-file entries");
    }

    /**
     * Simple UI mode's menus hold plain editing actions only: Toggle Comment and Encrypt File are for the full
     * menu bar, which has both — Toggle Comment in Edit, Encrypt File in Tools ▸ Encryption.
     */
    @Test
    void toggleCommentAndEncryptFileAreInTheFullMenusOnly() {
        for (String id : List.of("edit.toggleComment", EncryptionCoordinator.ENCRYPT_FILE)) {
            assertTrue(
                    MenuBarModel.menus(false).stream()
                            .anyMatch(m -> m.allEntries().contains(id)),
                    id + " is on the full menu bar");
            assertFalse(
                    MenuBarModel.menus(true).stream()
                            .anyMatch(m -> m.allEntries().contains(id)),
                    id + " is not on the Simple UI mode menu bar");
        }
        MenuBarModel.MenuSpec edit = MenuBarModel.menus(false).stream()
                .filter(m -> "menubar.edit".equals(m.titleKey()))
                .findFirst()
                .orElseThrow();
        assertTrue(edit.entries().contains("edit.toggleComment"), edit.entries().toString());
    }

    /**
     * The Help menu's rows run in Pauta's order: Command Palette, Documentation, the keyboard reference, Welcome
     * Page, Check for Updates, Update Editora, Message Log, Debug Log, Report a Problem, Pauta Conformance, About. Simple mode
     * keeps the palette, the documentation, the Welcome page and About. The Welcome page is a row of Help, so
     * it is not one of View any more.
     */
    @Test
    void theHelpMenuFollowsTheOrderEveryPautaAppUses() {
        assertEquals(
                List.of(
                        "palette.show",
                        "help.documentation",
                        "help.onlineDocumentation",
                        "help.keyboardShortcuts",
                        "view.welcome",
                        "help.checkForUpdates",
                        "help.updateEditora", // PLAT-4: the update panel is a row of Help, not only the palette's
                        "view.messageLog",
                        "view.debugLog",
                        "help.reportProblem",
                        "help.pauta",
                        "help.about"),
                rowsOf("menubar.help", false));
        assertEquals(
                List.of("palette.show", "help.documentation", "view.welcome", "help.about"),
                rowsOf("menubar.help", true));
        for (boolean simple : new boolean[] {false, true}) {
            assertFalse(rowsOf("menubar.view", simple).contains("view.welcome"), "simple=" + simple);
        }
    }

    /** A menu's command rows in order, separators and submenus left out. */
    private static List<String> rowsOf(String menu, boolean simple) {
        return MenuBarModel.menus(simple).stream()
                .filter(m -> menu.equals(m.titleKey()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + menu + ", simple=" + simple))
                .entries()
                .stream()
                .filter(e -> e.contains(".") && !e.startsWith("menubar."))
                .toList();
    }

    /**
     * The documentation link is in Help, in <b>both</b> menu tables.
     *
     * <p>Simple UI mode's Help is a deliberately short list, and this is the one entry that most belongs
     * there: it is what helps someone who does not yet know what the editor can do.
     */
    @Test
    void bothHelpMenusLinkToTheDocumentation() {
        for (boolean simple : new boolean[] {false, true}) {
            List<String> help = MenuBarModel.menus(simple).stream()
                    .filter(m -> "menubar.help".equals(m.titleKey()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no Help menu, simple=" + simple))
                    .entries();
            assertTrue(
                    help.contains("help.documentation"),
                    "Help should link to the docs (simple=" + simple + "), got " + help);
        }
    }

    /**
     * Git (named VCS until Git was plainly the one system it serves) keeps what is used daily at its top level
     * and the rest one level down, and a submenu has no submenus of its own (the bar builds exactly two levels).
     */
    @Test
    void theGitMenuKeepsTheDailyActionsAtTheTopAndGroupsTheRest() {
        MenuBarModel.MenuSpec vcs = MenuBarModel.menus().stream()
                .filter(m -> "menubar.git".equals(m.titleKey()))
                .findFirst()
                .orElseThrow();
        for (String daily :
                List.of("git.commit", "git.push", "git.pull", "git.fetch", "git.switchBranch", "tool.gitLog")) {
            assertTrue(vcs.entries().contains(daily), daily + " is a top-level Git entry");
        }
        long topLevel = vcs.entries().stream()
                .filter(e -> !MenuBarModel.SEPARATOR.equals(e))
                .count();
        assertTrue(topLevel <= 14, "the top level stays short, was " + topLevel);
        assertFalse(vcs.submenus().isEmpty());
        for (MenuBarModel.MenuSpec submenu : vcs.submenus()) {
            assertTrue(submenu.submenus().isEmpty(), submenu.titleKey() + " nests a further submenu");
        }
        for (MenuBarModel.MenuSpec other : MenuBarModel.menus(true)) {
            assertTrue(other.submenus().isEmpty(), "Simple UI mode has no submenus");
        }
    }

    /**
     * Local History is reachable by browsing, not only from the palette and the Project tree: its window,
     * a new label and the cross-file list sit in their own submenu beside Git's History & Blame.
     */
    @Test
    void theVcsMenuHasALocalHistorySubmenuBesideGitsHistory() {
        MenuBarModel.MenuSpec vcs = MenuBarModel.menus().stream()
                .filter(m -> "menubar.git".equals(m.titleKey()))
                .findFirst()
                .orElseThrow();
        List<String> titles =
                vcs.submenus().stream().map(MenuBarModel.MenuSpec::titleKey).toList();
        int git = titles.indexOf("menubar.git.history");
        assertEquals(git + 1, titles.indexOf("menubar.git.localHistory"), titles.toString());
        assertEquals(
                List.of("tool.fileHistory", "history.putLabel", "history.recentChanges"),
                vcs.submenus().get(git + 1).entries());
        assertTrue(vcs.submenus().get(git).entries().contains("git.fileHistory"));
        // Simple UI mode switches Local History off, so its menu does not offer it.
        for (MenuBarModel.MenuSpec simple : MenuBarModel.menus(true)) {
            assertFalse(simple.allEntries().contains("tool.fileHistory"));
        }
    }

    /** Review C10: Pause, Restart, Run to Cursor, Evaluate and the breakpoint list were only in the palette. */
    @Test
    void theRunMenuReachesEveryDebuggerAction() {
        MenuBarModel.MenuSpec run = MenuBarModel.menus().stream()
                .filter(m -> m.titleKey().equals("menubar.run"))
                .findFirst()
                .orElseThrow();
        List<String> all = run.allEntries();
        for (String id : List.of(
                "debug.start",
                "debug.pause",
                "debug.restart",
                "debug.stop",
                "debug.runToCursor",
                "debug.evaluate",
                "debug.showValue",
                "debug.addWatch",
                "debug.attach",
                "debug.mainClass",
                "debug.toggleBreakpoint",
                "debug.toggleBreakpointEnabled",
                "debug.addLogpoint",
                "debug.editBreakpoint",
                "debug.breakpoints",
                "debug.muteBreakpoints",
                "debug.toggleExceptionBreakpoints")) {
            assertTrue(all.contains(id), id + " is not in the Run menu");
        }
    }

    /**
     * The destructive rows are named in one short list beside the table. Every id in it is still on the menu
     * bar (a command that left the menu would otherwise sit there unnoticed), and the list holds what deletes,
     * discards, reverts or resets, not what closes, stops or edits text.
     */
    @Test
    void theDestructiveCommandsAreOnTheMenuBarAndOnlyTheyAreMarked() {
        List<String> onTheBar = MenuBarModel.allCommandIds();
        for (String id : MenuBarModel.destructiveCommandIds()) {
            assertTrue(onTheBar.contains(id), id + " is listed as destructive but is not on the menu bar");
            assertTrue(MenuBarModel.isDestructive(id));
        }
        for (String id : List.of(
                "file.revert",
                "file.clearRecent",
                "git.discardAll",
                "git.revertHunk",
                "git.deleteBranch",
                "git.tag.delete",
                "git.stashDrop",
                "macro.deleteSaved")) {
            assertTrue(MenuBarModel.isDestructive(id), id);
        }
        for (String id : List.of(
                "buffer.close",
                "buffer.closeAll",
                "app.quit",
                "debug.stop",
                "run.stop",
                "edit.deleteLine",
                "edit.cut",
                "git.unstageAll",
                "git.stashPop",
                "git.commit",
                "view.unsplit")) {
            assertTrue(onTheBar.contains(id), id + " is on the menu bar");
            assertFalse(MenuBarModel.isDestructive(id), id + " is not destructive");
        }
    }

    /** Review 3, choice 5: Start / Continue covers Continue; "Debug: Continue" read unevenly among bare rows. */
    @Test
    void theSteppingSubmenuHasNoSeparateContinue() {
        MenuBarModel.MenuSpec run = runMenu();
        MenuBarModel.MenuSpec stepping = submenuOf(run, "menubar.run.stepping");
        assertFalse(
                run.allEntries().contains("debug.continue"), run.allEntries().toString());
        assertTrue(run.entries().contains("debug.start"), "Start / Continue is in the Run menu itself");
        assertTrue(stepping.entries().contains("debug.pause"));
    }

    /**
     * The debugger's rows are in four submenus of Run by what they are for. As one Debugger submenu they were
     * fifty rows, taller than the screen, and the popup scrolled.
     */
    @Test
    void theDebuggerRowsAreSplitIntoSubmenusThatFitTheScreen() {
        MenuBarModel.MenuSpec run = runMenu();
        assertTrue(submenuOf(run, "menubar.run.launch")
                .entries()
                .containsAll(List.of("debug.startConfiguration", "debug.attachToProcess", "debug.browser")));
        assertTrue(submenuOf(run, "menubar.run.stepping")
                .entries()
                .containsAll(List.of("debug.stepOver", "debug.stepInto", "debug.stepOut", "debug.runToCursor")));
        assertTrue(submenuOf(run, "menubar.run.breakpoints")
                .entries()
                .containsAll(List.of(
                        "debug.toggleBreakpoint",
                        "debug.breakpoints",
                        "debug.muteBreakpoints",
                        "debug.exceptions.caught")));
        assertTrue(submenuOf(run, "menubar.run.debugger")
                .entries()
                .containsAll(List.of("debug.evaluate", "debug.addWatch", "debug.showHistory", "debug.threads")));
        for (MenuBarModel.MenuSpec submenu : run.submenus()) {
            long rows = submenu.entries().stream()
                    .filter(e -> !MenuBarModel.SEPARATOR.equals(e))
                    .count();
            assertTrue(rows <= 20, submenu.titleKey() + " fits a laptop screen: " + rows + " rows");
            assertTrue(submenu.submenus().isEmpty(), submenu.titleKey() + " nests a further submenu");
            assertTrue(
                    run.entries().contains(MenuBarModel.submenu(submenu.titleKey())),
                    submenu.titleKey() + " is placed in Run");
        }
    }

    private static MenuBarModel.MenuSpec runMenu() {
        return MenuBarModel.menus().stream()
                .filter(m -> m.titleKey().equals("menubar.run"))
                .findFirst()
                .orElseThrow();
    }

    private static MenuBarModel.MenuSpec submenuOf(MenuBarModel.MenuSpec menu, String titleKey) {
        return menu.submenus().stream()
                .filter(m -> m.titleKey().equals(titleKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError(menu.titleKey() + " has no submenu " + titleKey));
    }

    private static Properties catalog(String lang) throws Exception {
        Properties p = new Properties();
        String name = "/com/editora/i18n/messages" + (lang.isEmpty() ? "" : "_" + lang) + ".properties";
        try (InputStream in = MenuBarModelTest.class.getResourceAsStream(name)) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    /**
     * A menu says where its rows are, so no row repeats the palette's family prefix. A title whose bare remainder
     * would be one word ("File: Save", "Edit: Occur…", "Tool Window: Project") kept its prefix and read unlike its
     * neighbours (smoke test 2026-11-24): each such row needs a {@code menutitle.<id>} of its own, in every catalog.
     */
    @Test
    void noMenuRowShowsAPalettePrefixInAnyLanguage() throws Exception {
        Pattern prefix = Pattern.compile("^[\\p{L}\\p{M}]+(?: [\\p{L}\\p{M}]+)?\\s?:\\s+");
        List<String> prefixed = new ArrayList<>();
        for (String lang : Catalogs.CODES_WITH_BASE_EMPTY) {
            Properties catalog = catalog(lang);
            Properties base = messages();
            for (String id : MenuBarModel.allCommandIds()) {
                String own = catalog.getProperty("menutitle." + id, base.getProperty("menutitle." + id));
                String title = catalog.getProperty("command." + id, base.getProperty("command." + id, id));
                String shown = own != null ? own : MenuTitles.of(title);
                if (prefix.matcher(shown).find()) {
                    prefixed.add((lang.isEmpty() ? "en" : lang) + " " + id + " = " + shown);
                }
            }
        }
        assertTrue(prefixed.isEmpty(), "menu rows that still show a palette prefix: " + prefixed);
    }

    /** A {@code menutitle.<id>} names a command on the menu bar: one for a command no menu shows is left over. */
    @Test
    void everyMenuTitleNamesAMenuRow() throws Exception {
        List<String> all = new ArrayList<>(MenuBarModel.allCommandIds());
        // The ADE window's own menu bar names its side panes in Window ▸ Side Panes (AdeController.menuDefs).
        for (String pane : com.editora.config.AdeWindowState.PANES) {
            all.add(com.editora.ade.AdeController.paneCommand(pane));
        }
        List<String> stale = new ArrayList<>();
        for (String key : messages().stringPropertyNames()) {
            if (key.startsWith("menutitle.") && !all.contains(key.substring("menutitle.".length()))) {
                stale.add(key);
            }
        }
        assertTrue(stale.isEmpty(), "menu titles for commands no menu shows: " + stale);
    }
}
