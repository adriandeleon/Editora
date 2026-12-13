package com.editora.ui;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P12 of docs/ade-redesign-proposals-2026-12-12.md (docs/ade-ui-design.md, "Density and reading width"), in a real ADE
 * window over the stand-in agent: Compact is one style class on the window's root that tightens a measured row, and
 * Comfortable comes back whole; Ctrl+= / Ctrl+- / Ctrl+0 zoom the ADE window (the UI zoom) while the IDE window keeps
 * them for its text; and the header and the composer draw the one ring class.
 */
@Tag("fx")
class AdeDensityFxTest {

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
                fx.controller.config.getSettings().setUiZoom(Settings.DEFAULT_UI_ZOOM);
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
        DefaultUiZoom.restore();
    }

    private AdeSessions openAde() throws Exception {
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
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private void startDone(AdeSessions sessions, String prompt) throws Exception {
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
    }

    private Scene adeScene() {
        return fx.ade().stage().getScene();
    }

    private void layout() {
        Parent root = adeScene().getRoot();
        root.applyCss();
        root.layout();
    }

    /** The height of the sidebar's row for a session, its list cell's. */
    private double rowHeight() {
        Node row = adeScene().lookup(".ade-session-row");
        assertNotNull(row, "a session's row in the sidebar");
        for (Node n = row; n != null; n = n.getParent()) {
            if (n instanceof ListCell<?> cell) {
                return cell.getHeight();
            }
        }
        throw new AssertionError("the row is in no list cell");
    }

    private static double height(Scene scene, String selector) {
        Region r = assertInstanceOf(Region.class, scene.lookup(selector), selector);
        return r.getHeight();
    }

    private static KeyEvent ctrl(KeyCode code) {
        boolean mac = KeymapManager.isMac();
        String text = code == KeyCode.EQUALS ? "=" : code == KeyCode.MINUS ? "-" : code == KeyCode.DIGIT0 ? "0" : "";
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", text, code, false, !mac, false, mac);
    }

    /** A sidebar row's, the session header's and the composer's heights, once the window has laid itself out. */
    private double[] measure() throws Exception {
        OnFx.pulses(3);
        return FxTestSupport.callOnFx(() -> {
            layout();
            return new double[] {
                rowHeight(), height(adeScene(), ".ade-session-header"), height(adeScene(), ".ade-composer")
            };
        });
    }

    /** Each filled sidebar cell's left padding, top to bottom: its indent (a heading, a row, a side session's row). */
    private List<Double> indents() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<Double> out = new ArrayList<>();
            for (Node n : adeScene().getRoot().lookupAll(".ade-sessions .list-cell")) {
                if (n instanceof ListCell<?> cell && !cell.isEmpty() && cell.isVisible()) {
                    out.add(cell.getPadding().getLeft());
                }
            }
            return out;
        });
    }

    /** The top padding of the session header's ship track's first step (P8): its chips are there, shown or not. */
    private double trackStepPadding() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            adeScene().getRoot().applyCss();
            Region step = assertInstanceOf(Region.class, adeScene().lookup(".ade-track-step"), "a ship track step");
            return step.getPadding().getTop();
        });
    }

    @Test
    void compactPutsOneClassOnTheRootAndTightensTheRowsAndComfortableComesBackWhole() throws Exception {
        AdeSessions sessions = openAde();
        startDone(sessions, "hi #echo");
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            assertFalse(ade.compact(), "Comfortable by default");
            assertTrue(ade.windowRoot().getStyleClass().contains("ade-window"));
        });
        double[] comfortable = measure();
        List<Double> indents = indents();
        double track = trackStepPadding();

        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            ade.registry().run(AdeController.TOGGLE_DENSITY); // View ▸ Toggle Compact Density
            assertTrue(ade.compact(), "the root carries ade-compact");
            assertEquals(
                    Settings.ADE_DENSITY_COMPACT,
                    fx.controller.config.getSettings().getAdeDensity(),
                    "kept");
            for (Node n : adeScene().getRoot().lookupAll(".ade-compact")) {
                assertSame(ade.windowRoot(), n, "one class, on the root alone");
            }
        });
        double[] compact = measure();
        assertEquals(indents, indents(), "Compact tightens rows, it keeps every indent");
        assertTrue(trackStepPadding() < track, "the ship track's steps are tighter too");
        assertTrue(
                compact[0] <= comfortable[0] - 4, "a sidebar row is tighter: " + compact[0] + " < " + comfortable[0]);
        assertTrue(compact[1] < comfortable[1] - 3, "the header too: " + compact[1] + " < " + comfortable[1]);
        assertTrue(compact[2] < comfortable[2] - 4, "the composer too: " + compact[2] + " < " + comfortable[2]);

        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeController.TOGGLE_DENSITY);
            assertFalse(fx.ade().compact());
            assertEquals(
                    Settings.ADE_DENSITY_COMFORTABLE,
                    fx.controller.config.getSettings().getAdeDensity());
        });
        double[] back = measure();
        assertEquals(comfortable[0], back[0], 0.5, "Comfortable's row height comes back");
        assertEquals(comfortable[1], back[1], 0.5, "and its header");
        assertEquals(comfortable[2], back[2], 0.5, "and its composer");
        assertEquals(track, trackStepPadding(), 0.01, "and the ship track's steps");
        // Settings' "Density" row (or the ADE's own palette) reaches the window through settingsApplied.
        FxTestSupport.runOnFx(() -> {
            fx.controller.config.getSettings().setAdeDensity(Settings.ADE_DENSITY_COMPACT);
            fx.windowManager.broadcastSettingsApplied();
            assertTrue(fx.ade().compact());
            fx.controller.config.getSettings().setAdeDensity(Settings.ADE_DENSITY_COMFORTABLE);
            fx.windowManager.broadcastSettingsApplied();
            assertFalse(fx.ade().compact());
        });
    }

    @Test
    void thePaletteShowsTheZoomKeysOnTheZoomCommandsAndListsTheDensityToggle() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            assertTrue(ade.registry().get(AdeController.TOGGLE_DENSITY).isPresent());
            ade.registry().run(AdeController.PALETTE);
            String in = ade.paletteLine(AdeController.UI_ZOOM_IN);
            assertNotNull(in);
            assertTrue(in.contains("|") && in.endsWith("="), "Zoom In shows the keymap's Ctrl+=: " + in);
            String density = ade.paletteLine(AdeController.TOGGLE_DENSITY);
            assertNotNull(density, "the palette lists Toggle Compact Density");
        });
    }

    @Test
    void theZoomChordsZoomTheAdeWindowAndTheIdeKeepsThemForItsText() throws Exception {
        AdeSessions sessions = openAde();
        startDone(sessions, "hi #echo"); // the composer in the window, its field focused
        FxTestSupport.runOnFx(() -> {
            Settings s = fx.controller.config.getSettings();
            assertEquals(100, s.getUiZoom());
            double font = s.getFontZoom();
            TextArea input = FxTestSupport.field(sessions.composer(), "input");
            input.requestFocus();
            assertSame(adeScene(), input.getScene(), "the composer's field is in the ADE window");
            Event.fireEvent(input, ctrl(KeyCode.EQUALS));
            assertEquals(110, s.getUiZoom(), "Ctrl+= in the ADE zoomed the window in");
            Event.fireEvent(input, ctrl(KeyCode.EQUALS));
            assertEquals(120, s.getUiZoom());
            Event.fireEvent(input, ctrl(KeyCode.MINUS));
            assertEquals(110, s.getUiZoom(), "Ctrl+- out");
            Event.fireEvent(input, ctrl(KeyCode.DIGIT0));
            assertEquals(100, s.getUiZoom(), "Ctrl+0 back to 100 %");
            assertEquals(font, s.getFontZoom(), "the IDE's text zoom did not move");

            // In the IDE window the same keys keep zooming its text, not the interface.
            Stage ide = FxTestSupport.field(fx.controller, "stage");
            Event.fireEvent(ide.getScene().getRoot(), ctrl(KeyCode.EQUALS));
            assertEquals(100, s.getUiZoom(), "the IDE's Ctrl+= is not the UI zoom");
            assertTrue(s.getFontZoom() > font, "it zoomed the IDE's text");
            Event.fireEvent(ide.getScene().getRoot(), ctrl(KeyCode.DIGIT0));
            assertEquals(font, s.getFontZoom());
        });
    }

    @Test
    void theHeaderAndTheComposerDrawTheOneRingClass() throws Exception {
        AdeSessions sessions = openAde();
        startDone(sessions, "hi #echo");
        FxTestSupport.runOnFx(() -> {
            AdeUsageRing composerRing = sessions.composer().ring();
            AdeUsageRing headerRing = sessions.header().usageRing();
            assertSame(AdeUsageRing.class, composerRing.getClass());
            assertSame(AdeUsageRing.class, headerRing.getClass());
            assertTrue(composerRing.getStyleClass().contains("ade-context-ring"));
            // No second ring class is left: neither the composer nor the header nests a ring of its own.
            for (Class<?> owner : List.of(AdeComposer.class, AdeSessionHeader.class, AdePlanUsage.class)) {
                List<String> rings = Arrays.stream(owner.getDeclaredClasses())
                        .filter(c -> !Modifier.isInterface(c.getModifiers()))
                        .map(Class::getSimpleName)
                        .filter(n -> n.contains("Ring"))
                        .toList();
                assertEquals(List.of(), rings, owner.getSimpleName() + " has a ring class of its own");
            }
            // The composer's ring at its size, unchanged: 18 px at 100 %.
            layout();
            assertEquals(AdeUsageRing.SIZE, composerRing.prefWidth(-1), 0.5);
            assertEquals(18, AdeUsageRing.SIZE, 0.01);
        });
    }
}
