package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.event.Event;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.command.Command;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.editor.ControlNames;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE UI/UX review 2026-12-11, batch F2, against a real ACP agent ({@link FakeAcpAgent}): the keymap's Find and Find
 * in Files from the composer (W6), the palette's names and keys as the menus have them (W1, W6), the Help menu (W7),
 * View ▸ Settings… and the ADE's own settings in its palette (W4), and the chords in the composer's tooltips, its chips'
 * menus opening upward (C19, C20).
 */
@Tag("fx")
class AdeFindChordsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                for (Window w : List.copyOf(Window.getWindows())) {
                    if (w instanceof Stage s && tr("report.title").equals(s.getTitle())) {
                        s.close();
                    }
                }
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde(boolean alone) throws Exception {
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(true);
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            s.setMcpSupport(false);
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = () -> {});
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        if (alone) {
            FxTestSupport.runOnFx(() -> {
                assertTrue(fx.windowManager.requestClose(fx.controller), "only the ADE now");
                assertTrue(fx.windowManager.liveControllers().isEmpty());
            });
        }
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startDone(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.list().shownChats().stream()
                        .anyMatch(r -> r.id().equals(id) && r.status() == SessionRecord.Status.DONE)),
                id + " done");
        return id;
    }

    private static KeyEvent press(KeyCode code, boolean shift) {
        boolean mac = KeymapManager.isMac();
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, !mac, false, mac);
    }

    /** The rows of the menu titled {@code menuTitle}, its submenus' rows after their own, separators left out. */
    private static List<String> menuRows(MenuBar bar, String menuTitle) {
        for (Menu menu : bar.getMenus()) {
            if (menu.getText().replace("_", "").equals(menuTitle)) {
                List<String> rows = new ArrayList<>();
                addRows(menu, rows);
                return rows;
            }
        }
        throw new AssertionError("no menu " + menuTitle);
    }

    private static void addRows(Menu menu, List<String> rows) {
        Event.fireEvent(menu, new Event(Menu.ON_SHOWING)); // the rows are filled as it opens
        for (MenuItem item : menu.getItems()) {
            if (item instanceof javafx.scene.control.SeparatorMenuItem) {
                continue;
            }
            rows.add(MainMenuBar.displayTextOf(item));
            if (item instanceof Menu sub) {
                addRows(sub, rows);
            }
        }
    }

    private MenuBar menuBar() {
        return (MenuBar) fx.ade().stage().getScene().lookup(".ade-menu-bar");
    }

    /** W6: Ctrl+F finds in the transcript and Ctrl+Shift+F searches the sessions, from the composer. */
    @Test
    void findAndFindInFilesWorkFromTheComposer() throws Exception {
        AdeSessions sessions = openAde(false);
        startDone(sessions, "hi #echo");
        AtomicInteger searched = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            // Search Sessions asks for its words in a dialog: counted here instead.
            fx.ade().registry().register(Command.of(AdeController.SEARCH_SESSIONS, searched::incrementAndGet));
            TextArea input = FxTestSupport.field(sessions.composer(), "input");
            input.requestFocus();
            AdeTranscript view = sessions.view();
            assertNotNull(view);
            assertFalse(view.findBar().isShowing());
            Event.fireEvent(input, press(KeyCode.F, false));
            assertTrue(view.findBar().isShowing(), "Ctrl+F from the composer opened Find in Transcript");
            view.findBar().close();
            input.requestFocus();
            Event.fireEvent(input, press(KeyCode.F, true));
            assertEquals(1, searched.get(), "Ctrl+Shift+F from the composer ran Search Sessions");
        });
    }

    /** W6: with the palette open, its field types; Find is not taken from it. */
    @Test
    void findIsLeftToThePaletteWhileItIsOpen() throws Exception {
        AdeSessions sessions = openAde(false);
        startDone(sessions, "hi #echo");
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            ade.registry().run(AdeController.PALETTE);
            assertTrue(ade.paletteShown());
            assertFalse(ade.runAlias("find.show"), "the palette's field keeps Ctrl+F");
            AdeTranscript view = sessions.view();
            assertNotNull(view);
            assertFalse(view.findBar().isShowing());
        });
    }

    /**
     * W1 and W6: the palette names a command as the menu bar does ("Next Region", not "Window: Other (Editor / Tool
     * Window)"), and shows the keys that run it here, Find's and Find in Files' included, as the menus do.
     */
    @Test
    void thePaletteAndMenusShowTheAdesOwnNamesAndKeys() throws Exception {
        openAde(false);
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            String find = fx.windowManager.chordOf("find.show");
            String search = fx.windowManager.chordOf("search.inFiles");
            assertNotNull(find);
            assertNotNull(search);

            List<String> session = menuRows(menuBar(), tr("ade.menu.session").replace("_", ""));
            assertTrue(session.stream().anyMatch(r -> r.endsWith(find)), "Find in Transcript's row: " + session);
            assertTrue(session.stream().anyMatch(r -> r.endsWith(search)), "Search Sessions' row: " + session);
            List<String> window = menuRows(menuBar(), tr("menubar.window").replace("_", ""));
            assertTrue(window.stream().anyMatch(r -> r.startsWith("Next Region")), window.toString());
            assertTrue(window.stream().anyMatch(r -> r.startsWith("Previous Region")), window.toString());

            ade.registry().run(AdeController.PALETTE);
            assertEquals("Next Region", ade.paletteLine("window.other").split(" \\| ")[0]);
            assertEquals(
                    "Previous Region", ade.paletteLine("window.otherReverse").split(" \\| ")[0]);
            assertEquals(
                    tr("ade.menutitle.agent.nextChat"),
                    ade.paletteLine("agent.nextChat").split(" \\| ")[0]);
            assertTrue(
                    ade.paletteLine("ade.transcript.find").endsWith(" | " + find),
                    ade.paletteLine("ade.transcript.find"));
            assertTrue(ade.paletteLine("ade.searchSessions").endsWith(" | " + search));
            ade.registry().run(AdeController.PALETTE);
        });
    }

    /** W7: a Help menu with the ADE's guide, Keyboard Shortcuts and Report a Problem…, over the ADE window. */
    @Test
    void theHelpMenuHasTheGuideTheKeysAndReportAProblem() throws Exception {
        openAde(true);
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            List<String> help = menuRows(menuBar(), tr("menubar.help").replace("_", ""));
            assertEquals(3, help.size(), help.toString());
            assertTrue(help.get(0).startsWith(tr("ade.menutitle.ade.help.guide")), help.toString());
            assertTrue(
                    help.stream().anyMatch(r -> r.startsWith(tr("command.help.keyboardShortcuts"))), help.toString());
            assertTrue(ade.registry().get(AdeController.HELP_GUIDE).isPresent());
            assertTrue(AdeController.guideUrl().endsWith("/ade"));
            List<String> view = menuRows(menuBar(), tr("menubar.view").replace("_", ""));
            assertTrue(view.stream().anyMatch(r -> r.startsWith(tr("ade.menutitle.view.settings"))), view.toString());

            ade.registry().run(AdeController.REPORT_PROBLEM);
            Stage report = Window.getWindows().stream()
                    .filter(w -> w instanceof Stage s && tr("report.title").equals(s.getTitle()))
                    .map(w -> (Stage) w)
                    .findFirst()
                    .orElse(null);
            assertNotNull(report, "Report a Problem opened with no IDE window");
            assertEquals(ade.stage(), report.getOwner(), "over the ADE window");
        });
    }

    /**
     * W4: with no IDE window, View ▸ Settings… offers the ADE's own settings at once (keep-awake among them), and a
     * link that opens an IDE window on Settings ▸ AI Agent.
     */
    @Test
    void settingsWithNoIdeWindowOfferTheAdesOwnAndOpenOne() throws Exception {
        AdeSessions sessions = openAde(true);
        List<List<String>> offered = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            assertTrue(ade.registry().get(AdeController.CHANGE_SETTING).isPresent(), "in the ADE's palette");
            assertTrue(fx.shared.getSettings().isAdeKeepAwake());
            sessions.switches.pickSetting = names -> {
                offered.add(names);
                return tr("settings.adeKeepAwake");
            };
            ade.registry().run(AdeController.SETTINGS);
            assertFalse(fx.shared.getSettings().isAdeKeepAwake(), "the switch picked flipped");
            assertTrue(offered.getFirst().contains(tr("settings.adeAutoAdvance")), offered.toString());
            assertEquals(tr("ade.settings.openInIde"), ade.echoActionText());
            ade.fireEchoAction();
        });
        Await.until(
                () -> onFx(() -> fx.windowManager.liveControllers().stream()
                        .anyMatch(c -> c.settingsWindow().shownPage() == SettingsWindow.Category.AGENT)),
                "an IDE window opened on Settings ▸ AI Agent");
        assertTrue(fx.shared.flushWrites());
        assertTrue(Files.readString(fx.shared.getSettingsFile()).matches("(?s).*\"adeKeepAwake\"\\s*:\\s*false.*"));
    }

    /** W4: with an IDE window open, View ▸ Settings… opens its Settings on AI Agent, down at the ADE sessions card. */
    @Test
    void settingsWithAnIdeWindowOpenOnTheAdeSessionsCard() throws Exception {
        openAde(false);
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeController.SETTINGS));
        Await.until(
                () -> onFx(() -> fx.controller.settingsWindow().shownPage() == SettingsWindow.Category.AGENT),
                "Settings on AI Agent");
        Await.until(() -> onFx(() -> fx.controller.settingsWindow().scrolled() > 0), "scrolled to the ADE card");
        FxTestSupport.runOnFx(() -> fx.controller.settingsWindow().stage.close());
    }

    /** C19, C20: the chips' and Send's tooltips name their keys, and the chips' menus open upward. */
    @Test
    void theComposersTooltipsNameTheirKeysAndChipsOpenUpward() throws Exception {
        AdeSessions sessions = openAde(false);
        startDone(sessions, "hi #echo");
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = sessions.composer();
            assertEquals(Side.TOP, composer.modeChip().button.getPopupSide(), "above the composer (C20)");
            assertEquals(Side.TOP, composer.modelChip().button.getPopupSide());
            String modeTip = ControlNames.tipText(composer.modeChip().button);
            String cycle = fx.windowManager.chordOf(AdeSessions.CYCLE_MODE);
            assertNotNull(cycle);
            assertTrue(modeTip.contains(cycle), "the mode chip names Next Mode's key: " + modeTip);
            Button send = FxTestSupport.field(composer, "action");
            String sendTip = ControlNames.tipText(send);
            assertTrue(sendTip.startsWith(tr("ade.composer.send.tooltip")), sendTip);
            // The key as the platform writes it: Enter on Windows and Linux, ↩ on macOS.
            assertTrue(sendTip.contains(KeymapManager.isMac() ? "↩" : "Enter"), "Send names its key: " + sendTip);
        });
    }

    /** C20's keys: Implement and Reject plan run from their own chords. */
    @Test
    void thePlanCommandsHaveChords() throws Exception {
        openAde(false);
        FxTestSupport.runOnFx(() -> {
            assertNotNull(fx.windowManager.chordOf(AdeSessions.IMPLEMENT_PLAN));
            assertNotNull(fx.windowManager.chordOf(AdeSessions.REJECT_PLAN));
        });
    }

    /** W4: with keep-awake off in Settings, a running turn lets the computer sleep; on again, it holds it. */
    @Test
    void keepAwakeOffLetsTheComputerSleepWhileATurnRuns() throws Exception {
        List<Boolean> holds = new java.util.concurrent.CopyOnWriteArrayList<>();
        KeepAwake.Inhibitor real = KeepAwake.inhibitor;
        KeepAwake.inhibitor = holds::add;
        try {
            AdeSessions sessions = openAde(false);
            FxTestSupport.runOnFx(() -> {
                sessions.askNewSession = folders -> Optional.of(
                        new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "wait #hang"));
                fx.ade().registry().run(AdeSessions.NEW_SESSION);
            });
            Await.until(() -> onFx(KeepAwake::held), "a running turn holds the computer awake");

            FxTestSupport.runOnFx(() -> {
                fx.shared.getSettings().setAdeKeepAwake(false);
                fx.windowManager.broadcastSettingsApplied();
                assertFalse(KeepAwake.held(), "off: let go while the turn still runs");
                fx.shared.getSettings().setAdeKeepAwake(true);
                fx.windowManager.broadcastSettingsApplied();
                assertTrue(KeepAwake.held(), "on again: held again");
                fx.shared.getSettings().setAdeKeepAwake(false);
                fx.windowManager.broadcastSettingsApplied();
                fx.ade().registry().run(AdeSessions.STOP);
            });
            String id = FxTestSupport.callOnFx(sessions::shownId);
            Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "the turn stopped");
            FxTestSupport.runOnFx(() -> assertFalse(KeepAwake.held()));
            assertEquals(List.of(true, false, true, false), holds);
        } finally {
            KeepAwake.inhibitor = real;
        }
    }
}
