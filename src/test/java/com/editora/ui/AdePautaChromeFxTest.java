package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.base.Os;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.config.Settings;
import com.editora.editor.UiZoom;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE window against the Pauta 6.2.0 rules its audit found unmet (docs/ade-pauta-audit-2026-12.md): the Command
 * Palette and its chord (KBD-05, WIN-14), the echo area's Message Log (WIN-16, DIAG-01), the UI zoom's commands
 * (WIN-12), a status bar the user may hide (WIN-01), menu-bar rows that are command rows with their chords
 * (MENU-01, MENU-02), and a name for every control (ACC-01).
 */
@Tag("fx")
class AdePautaChromeFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.close();
                }
                Themes.applyUiZoom(Settings.DEFAULT_UI_ZOOM); // the zoom is the app's, not one window's
            });
            fx.dispose();
        }
        Os.override(null);
    }

    private AdeController openAde() throws Exception {
        fx = FxWindowFixture.create(
                dir.resolve("config"), shared -> shared.getSettings().setKeymap("cua"));
        FxTestSupport.runOnFx(() -> fx.controller.registry.run("window.openAde"));
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> fx.ade() != null && fx.ade().isBuilt());
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the ADE window built");
        return FxTestSupport.callOnFx(() -> fx.ade());
    }

    /**
     * M6 check S4: at the sidebar's default width the header read "Sess…", "By st…", "New ses…". The sort toggle went
     * with the status grouping (decision 3 of docs/ade-projects.md); the header is the title and New session.
     */
    @Test
    void theSidebarHeaderFitsItsDefaultWidth() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            javafx.scene.Scene scene = ade.stage().getScene();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            assertEquals(null, scene.lookup(".ade-session-sort"), "no sort toggle");
            javafx.scene.control.Button add = (javafx.scene.control.Button) scene.lookup(".ade-new-session");
            java.util.List<String> cut = new java.util.ArrayList<>();
            for (javafx.scene.Node n : add.getParent().lookupAll(".text")) {
                if (n instanceof javafx.scene.text.Text t && t.getText().endsWith("…")) {
                    cut.add(t.getText());
                }
            }
            assertEquals(java.util.List.of(), cut, "nothing in the sidebar's header is cut short");
        });
    }

    @Test
    void theCommandPaletteOpensOnItsChordAndListsQuit() throws Exception {
        AdeController ade = openAde();
        boolean mac = KeymapManager.isMac();
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.registry().get("app.quit").isPresent(), "Quit is a command of the window (WIN-14)");
            assertTrue(ade.registry().get("palette.show").isPresent(), "the palette is a command (PAL-01)");
            assertFalse(ade.paletteShown());
            // Ctrl+Shift+P in the CUA keymap (Cmd+Shift+P on macOS): KBD-05.
            Scene scene = ade.stage().getScene();
            Event.fireEvent(
                    scene.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "p", "p", KeyCode.P, true, !mac, false, mac));
            assertTrue(ade.paletteShown(), "the palette opened on its chord");
            ade.registry().run("palette.show");
            assertFalse(ade.paletteShown(), "the command closes it again");
        });
    }

    @Test
    void theComposersSendAndTheArchivedSwitchAreCommands() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.registry().get("agent.send").isPresent(), "Send is a command (KBD-01)");
            AdeSessionList list = FxTestSupport.field((AdeSessions) ade.content(), "list");
            assertFalse(list.showsArchived());
            ade.registry().run("ade.showArchived");
            assertTrue(list.showsArchived(), "the command switches the sidebar to Archived (KBD-01)");
            ade.registry().run("ade.showArchived");
            assertFalse(list.showsArchived());
        });
    }

    @Test
    void theEchoAreaOpensTheMessageLogAndKeepsEveryMessage() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            ade.registry().run("ade.renameSession"); // nothing selected: the window says so in its echo area
            assertEquals(
                    com.editora.i18n.Messages.tr("ade.session.noneSelected"),
                    ade.echoText(),
                    "the content's message is in the echo area");
            assertEquals(ade.echoText(), ade.messages().getFirst().text(), "and in the Message Log");
            assertFalse(ade.messageLogShown());
            ade.registry().run("view.messageLog"); // what a click on the echo area runs
            assertTrue(ade.messageLogShown(), "the Message Log opened (WIN-16, DIAG-01)");
            ade.registry().run("view.messageLog");
            assertFalse(ade.messageLogShown());
        });
    }

    @Test
    void anErrorIsRedAndAWarningAmberInTheEchoArea() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeChrome.EchoArea echo = new AdeChrome.EchoArea(() -> {}, () -> null);
            echo.say("plain");
            assertFalse(echo.node().getStyleClass().contains("status-echo-error"));
            echo.say("it broke", MessageLog.Severity.ERROR);
            assertTrue(echo.node().getStyleClass().contains("status-echo-error"), "an error is red (WIN-16)");
            echo.say("careful", MessageLog.Severity.WARN);
            assertTrue(echo.node().getStyleClass().contains("status-echo-warn"), "a warning is amber");
            assertFalse(echo.node().getStyleClass().contains("status-echo-error"), "and no longer red");
            assertEquals(
                    List.of("careful", "it broke", "plain"),
                    echo.entries().stream().map(MessageLog.Entry::text).toList(),
                    "every message is kept, newest first");
        });
    }

    @Test
    void theUiZoomHasItsThreeCommandsInTheAdeAndIsSaved() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            Settings settings = fx.shared.getSettings();
            assertEquals(Settings.DEFAULT_UI_ZOOM, settings.getUiZoom());
            ade.registry().run("view.uiZoomIn");
            assertEquals(Settings.DEFAULT_UI_ZOOM + UiZoom.STEP, settings.getUiZoom(), "zoomed in (WIN-12)");
            assertEquals(settings.getUiZoom(), UiZoom.percent(), "and applied at once");
            ade.registry().run("view.uiZoomOut");
            assertEquals(Settings.DEFAULT_UI_ZOOM, settings.getUiZoom(), "zoomed out");
            ade.registry().run("view.uiZoomIn");
            ade.registry().run("view.uiZoomReset");
            assertEquals(Settings.DEFAULT_UI_ZOOM, settings.getUiZoom(), "back to the default");
        });
    }

    @Test
    void theStatusBarCanBeHiddenAndStaysHidden() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.statusBarShown(), "shown by default (WIN-01)");
            ade.registry().run("view.toggleStatusBar");
            assertFalse(ade.statusBarShown(), "the user may hide it");
            ade.close();
        });
        assertTrue(fx.shared.flushWrites());
        assertFalse(fx.shared.readAdeState().statusBarVisible, "the choice is kept in ade-state.json");
        assertTrue(new AdeWindowState().statusBarVisible, "a new state shows it");
        // The next ADE window opens with it hidden.
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> fx.ade() != null && fx.ade().isBuilt());
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the ADE window opened again");
        FxTestSupport.runOnFx(() -> assertFalse(fx.ade().statusBarShown()));
    }

    /**
     * Run as each OS (through {@link Os#override}): in-window (Windows, Linux) a row is a {@link CustomMenuItem} that
     * lays out its chord; on the macOS system menu bar AppKit draws text only, so a row is a plain {@link MenuItem}
     * with the chord in its text. Neither carries an accelerator (MENU-02).
     */
    @ParameterizedTest
    @EnumSource(Os.Kind.class)
    void everyMenuBarRowIsACommandRowWithItsChord(Os.Kind os) throws Exception {
        Os.override(os);
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            MenuBar bar = (MenuBar) ade.stage().getScene().lookup(".ade-menu-bar");
            assertNotNull(bar, "the window has a menu bar");
            boolean system = bar.isUseSystemMenuBar();
            assertEquals(os == Os.Kind.MAC, system, "the menus are the system menu bar only on macOS");
            List<String> ids = new ArrayList<>();
            for (Menu menu : bar.getMenus()) {
                if (menu.getOnShowing() != null) {
                    menu.getOnShowing().handle(new Event(Menu.ON_SHOWING)); // what opening it does: rows built
                }
                for (MenuItem item : menu.getItems()) {
                    if (item instanceof SeparatorMenuItem) {
                        continue;
                    }
                    if (item instanceof Menu submenu) { // Window's Side Panes: its rows are command rows too
                        for (MenuItem row : submenu.getItems()) {
                            if (row instanceof SeparatorMenuItem) {
                                continue; // a CustomMenuItem too, so it would pass for a command row in-window
                            }
                            assertCommandRow(
                                    row,
                                    system,
                                    menu.getText() + " > " + submenu.getText() + " > "
                                            + MainMenuBar.displayTextOf(row));
                            ids.add(MainMenuBar.displayTextOf(row));
                        }
                        continue;
                    }
                    assertCommandRow(item, system, menu.getText() + " > " + MainMenuBar.displayTextOf(item));
                    ids.add(MainMenuBar.displayTextOf(item));
                }
            }
            String quit = MainMenuBar.displayTextOf(rowTitled(bar, "Quit"));
            assertTrue(quit.startsWith("Quit"), quit);
            String chord = fx.windowManager.chordOf("window.openAde");
            assertNotNull(chord);
            assertTrue(
                    MainMenuBar.displayTextOf(rowTitled(bar, "Show IDE Window")).endsWith(chord),
                    "Show IDE Window shows the chord that shows the IDE (MENU-15)");
            assertTrue(ids.size() > 10, "every menu has its rows: " + ids);
        });
    }

    @Test
    void theSidebarToggleIsNamedAsTheSidebarIsAndKeepsItsCommandId() throws Exception {
        // Smoke F5: the Window menu said "Toggle Chats List" (the IDE's title) over a sidebar headed "Sessions".
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            assertEquals("agent.toggleChats", AdeController.TOGGLE_SIDEBAR, "the id stays: keymaps bind it");
            assertEquals(
                    "Window: Toggle Sessions List",
                    ade.registry()
                            .get(AdeController.TOGGLE_SIDEBAR)
                            .orElseThrow()
                            .title());
            MenuBar bar = (MenuBar) ade.stage().getScene().lookup(".ade-menu-bar");
            for (Menu menu : bar.getMenus()) {
                if (menu.getOnShowing() != null) {
                    menu.getOnShowing().handle(new Event(Menu.ON_SHOWING));
                }
            }
            String row = MainMenuBar.displayTextOf(rowTitled(bar, "Toggle Sessions List"));
            assertTrue(row.startsWith("Toggle Sessions List"), row);
            assertTrue(row.contains(com.editora.i18n.Messages.tr("ade.sessions")), "the sidebar's own heading");
        });
    }

    /**
     * M6 smoke S11: the Session menu read "Session: Open", "Session: Rename…" beside "New Session", and "Previous Chat",
     * "Next Chat", "Go to the Chat" in a window that says session everywhere else. Every row is titled without a
     * category prefix, and none says chat.
     */
    @Test
    void theSessionMenuRowsAreTitledAlikeAndSaySession() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            MenuBar bar = (MenuBar) ade.stage().getScene().lookup(".ade-menu-bar");
            Menu session = bar.getMenus().stream()
                    .filter(m -> m.getText().equals(com.editora.i18n.Messages.tr("ade.menu.session")))
                    .findFirst()
                    .orElseThrow();
            if (session.getOnShowing() != null) {
                session.getOnShowing().handle(new Event(Menu.ON_SHOWING));
            }
            java.util.List<String> odd = new java.util.ArrayList<>();
            int rows = 0;
            for (MenuItem item : session.getItems()) {
                String title = MainMenuBar.displayTextOf(item).split(" {3}")[0];
                if (title.isBlank()) {
                    continue; // a separator
                }
                rows++;
                if (title.matches("^[\\p{L} ]+: .*")
                        || title.toLowerCase(java.util.Locale.ROOT).contains("chat")) {
                    odd.add(title);
                }
            }
            assertTrue(rows > 10, "the menu's rows were read: " + rows);
            assertEquals(java.util.List.of(), odd, "rows with a prefix or that say chat");
        });
    }

    /**
     * M6 Pauta check P15 (TBAR-03): the New session button's tooltip and name kept the chord read when the window was
     * built. After a keymap switch they say the new one.
     */
    @Test
    void theNewSessionButtonSaysTheChordOfTheKeymapNowInUse() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            AdeSessions sessions = (AdeSessions) ade.content();
            KeymapManager keymap = FxTestSupport.field(sessions, "keymap");
            javafx.scene.control.Button add =
                    (javafx.scene.control.Button) sessions.list().lookup(".ade-new-session");
            String chord = "C-S-F8";
            assertFalse(add.getAccessibleText().contains(keymap.display(chord)), add.getAccessibleText());
            java.util.Map<String, String> rebind = new java.util.HashMap<>();
            // Every chord it had: the non-Mac keymaps give New session two (Linux re-check 2026-12-10, N4).
            keymap.bindings().forEach((was, id) -> {
                if (id.equals(AdeSessions.NEW_SESSION)) {
                    rebind.put(was, KeymapManager.UNBIND);
                }
            });
            rebind.put(chord, AdeSessions.NEW_SESSION);
            keymap.applyOverrides(rebind); // a keymap switch, as Settings applies it
            ade.settingsApplied();
            assertTrue(add.getAccessibleText().contains(keymap.display(chord)), add.getAccessibleText());
            String tip = com.editora.editor.ControlNames.tipText(add);
            assertTrue(tip != null && tip.contains(keymap.display(chord)), String.valueOf(tip));
        });
    }

    /**
     * M6 smoke S13: the Session menu was 30 rows and ran to the bottom of a 1000 px screen. The ways back, the pull
     * request's rows and the transcript cards' commands sit in three submenus, the mode and model commands in a fourth,
     * and the menu keeps 20 rows or fewer.
     */
    @Test
    void theSessionMenuPutsTheBranchPrAndCardRowsInSubmenus() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            MenuBar bar = (MenuBar) ade.stage().getScene().lookup(".ade-menu-bar");
            Menu session = bar.getMenus().stream()
                    .filter(m -> m.getText().equals(com.editora.i18n.Messages.tr("ade.menu.session")))
                    .findFirst()
                    .orElseThrow();
            if (session.getOnShowing() != null) {
                session.getOnShowing().handle(new Event(Menu.ON_SHOWING));
            }
            long rows = session.getItems().stream()
                    .filter(i -> !(i instanceof javafx.scene.control.SeparatorMenuItem))
                    .count();
            assertTrue(rows <= 20, "the Session menu's rows: " + rows);
            java.util.Map<String, java.util.List<String>> subs = new java.util.LinkedHashMap<>();
            for (MenuItem item : session.getItems()) {
                if (item instanceof Menu sub) {
                    subs.put(
                            sub.getText(),
                            sub.getItems().stream()
                                    .map(MainMenuBar::displayTextOf)
                                    .filter(t -> !t.isBlank())
                                    .map(t -> t.split(" {3}")[0])
                                    .toList());
                }
            }
            assertEquals(
                    java.util.List.of(
                            com.editora.i18n.Messages.tr("ade.menu.branch"),
                            com.editora.i18n.Messages.tr("ade.menu.pr"),
                            com.editora.i18n.Messages.tr("ade.menu.cards"),
                            com.editora.i18n.Messages.tr("ade.menu.agent"),
                            com.editora.i18n.Messages.tr("ade.menu.worktrees"),
                            com.editora.i18n.Messages.tr("ade.menu.goTo")),
                    java.util.List.copyOf(subs.keySet()));
            // Review, Copy Branch Name (the header's, P9), Commit… (G3), Merge, Cherry-pick, Push, both hand-offs, Open
            // in IDE, and Where the Session Runs… (ADE vs Claude Code Desktop, G18).
            assertEquals(
                    10,
                    subs.get(com.editora.i18n.Messages.tr("ade.menu.branch")).size(),
                    subs.toString());
            assertTrue(
                    subs.get(com.editora.i18n.Messages.tr("ade.menu.branch"))
                            .contains(com.editora.i18n.Messages.tr("ade.menutitle.ade.commit")),
                    "Commit… is titled as the menu's other rows, without its \"Session:\" prefix");
            // Open PR, Fix Checks, Refresh PR, Auto-fix's switch (docs/ade-autofix.md, AF2), Auto-fix Anyway and Turn
            // Off Auto-fix for Every Session (AF4).
            assertEquals(
                    6, subs.get(com.editora.i18n.Messages.tr("ade.menu.pr")).size(), subs.toString());
            // The cards' seven, Rewind to Here (side sessions S2), Find in Transcript (ADE review 2026-12-10, U16),
            // and the transcript's three views, Export Transcript… and Copy as Markdown (G9).
            assertEquals(
                    14, subs.get(com.editora.i18n.Messages.tr("ade.menu.cards")).size(), subs.toString());
            // Choose Mode, Next Mode, Choose Model (docs/ade-sessions.md, "Mode and model"), Show Context Usage
            // ("Context and usage"), Show Activity and Show Activity of All Sessions (T6 of docs/ade-ide-tools.md),
            // then Tools and MCP Servers (G17), Add Folder and Remove Folder (G16).
            assertEquals(
                    9, subs.get(com.editora.i18n.Messages.tr("ade.menu.agent")).size(), subs.toString());
            // Clean Up Worktrees… (G15 of docs/ade-ccd-gaps-2026-12-11.md).
            assertEquals(
                    1,
                    subs.get(com.editora.i18n.Messages.tr("ade.menu.worktrees")).size(),
                    subs.toString());
            // Previous, Next, Next Waiting and Focus Session: moved under Go To to make room for G11's rows; then
            // Previous
            // and Next Prompt (docs/ade-history.md).
            assertEquals(
                    6, subs.get(com.editora.i18n.Messages.tr("ade.menu.goTo")).size(), subs.toString());
        });
    }

    /**
     * A menu-bar row as its bar draws it: in-window a {@link CustomMenuItem} that lays out its chord, on the macOS
     * system menu bar a plain item whose text carries it; never with an accelerator (MENU-02).
     */
    private static void assertCommandRow(MenuItem row, boolean systemMenuBar, String what) {
        if (systemMenuBar) {
            assertFalse(row instanceof CustomMenuItem, what + " on the system menu bar is text AppKit can draw");
        } else {
            assertTrue(row instanceof CustomMenuItem, what + " in the window lays out its chord (MENU-02)");
        }
        assertEquals(null, row.getAccelerator(), "no accelerator on a menu-bar row (MENU-02)");
    }

    private static MenuItem rowTitled(MenuBar bar, String title) {
        for (Menu menu : bar.getMenus()) {
            for (MenuItem item : menu.getItems()) {
                if (MainMenuBar.displayTextOf(item).startsWith(title)) {
                    return item;
                }
            }
        }
        throw new AssertionError("no row titled " + title);
    }

    @Test
    void everyControlOfTheAdeWindowHasAName() throws Exception {
        AdeController ade = openAde();
        // The sidebar's headings and their buttons are swept too (docs/ade-projects.md): an IDE project with a chat,
        // and a chat in a folder that is no project, under Other folders with its Add as project.
        java.nio.file.Path swept = java.nio.file.Files.createDirectories(dir.resolve("swept"));
        java.nio.file.Path loose = java.nio.file.Files.createDirectories(dir.resolve("loose"));
        FxTestSupport.runOnFx(() -> {
            AdeSessions sessions = (AdeSessions) ade.content();
            fx.shared.projects().createOrGet("swept", swept);
            fx.shared.saveProjectsQueued();
            long now = System.currentTimeMillis();
            sessions.catalog()
                    .add(com.editora.session.SessionRecord.create("claude", swept.toString(), "in swept", now));
            sessions.catalog().add(com.editora.session.SessionRecord.create("claude", loose.toString(), "loose", now));
        });
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> ((AdeSessions) ade.content())
                                        .list().rows().stream()
                                                .filter(r -> r instanceof AdeSessionList.Group g
                                                        && (g.kind() == AdeSessionList.Kind.PROJECT
                                                                || g.kind() == AdeSessionList.Kind.FOLDER))
                                                .count()
                                == 2);
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the project's and the folder's headings listed");
        AccessibleNames names = new AccessibleNames();
        FxTestSupport.runOnFx(() -> {
            ade.stage().getScene().getRoot().applyCss();
            ade.stage().getScene().getRoot().layout();
            assertTrue(
                    ade.stage().getScene().getRoot().lookup(".ade-group-add-project") != null,
                    "the sweep reaches a heading's buttons");
            Scene scene = ade.stage().getScene();
            names.scene(scene, "the ADE window");
            MenuBar bar = (MenuBar) scene.lookup(".ade-menu-bar");
            for (Menu menu : bar.getMenus()) {
                if (menu.getOnShowing() != null) {
                    menu.getOnShowing().handle(new Event(Menu.ON_SHOWING));
                }
                names.rows(menu.getItems(), "the ADE menu bar");
            }
            ade.registry().run("palette.show");
            names.scene(scene, "the ADE window's Command Palette");
            ade.registry().run("palette.show");
            ade.registry().run("view.messageLog");
            names.scene(scene, "the ADE window's Message Log");
            ade.registry().run("view.messageLog");
        });
        assertTrue(names.controls > 5, "the walk found the window's controls: " + names.controls);
        assertEquals(java.util.Map.of(), names.unnamed(), "every control has an accessible name (ACC-01)");
    }
}
