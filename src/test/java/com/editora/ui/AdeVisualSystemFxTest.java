package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;

import com.editora.ade.AdeController;
import com.editora.config.AdeWindowState;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's visual system (P1 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-ui-design.md, "Visual system"),
 * on the real window: one surface per region, parted by tone and never by a border, the type scale, icon buttons for
 * the toolbar actions that have an obvious glyph, and the empty state's one action with its chord as a key chip.
 */
@Tag("fx")
class AdeVisualSystemFxTest {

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
            });
            fx.dispose();
        }
    }

    /** Opens the ADE with the Diff pane shown, as a window used before leaves it. */
    private AdeController openAde() throws Exception {
        fx = FxWindowFixture.create(
                dir.resolve("config"), shared -> shared.getSettings().setKeymap("cua"));
        AdeWindowState state = new AdeWindowState();
        state.paneVisible = true;
        state.pane = "diff";
        fx.shared.saveAdeState(state);
        assertTrue(fx.shared.flushWrites());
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
        AdeController ade = FxTestSupport.callOnFx(() -> fx.ade());
        FxTestSupport.runOnFx(() -> {
            ade.registry().run("tool.adeDiff"); // the side pane starts closed (P7): open it to see its surface
            Parent root = ade.stage().getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        return ade;
    }

    private static Region region(Scene scene, String selector) {
        Node n = scene.lookup(selector);
        assertNotNull(n, selector + " is in the ADE window");
        return (Region) n;
    }

    /** The first background fill of {@code r}, or null when it draws none. */
    private static @Nullable Paint ground(Region r) {
        return r.getBackground() == null || r.getBackground().getFills().isEmpty()
                ? null
                : r.getBackground().getFills().getFirst().getFill();
    }

    /** Whether {@code r} draws a border a user can see: a stroke wider than 0 in a colour that is not transparent. */
    static boolean drawsABorder(Region r) {
        if (r.getBorder() == null) {
            return false;
        }
        for (BorderStroke s : r.getBorder().getStrokes()) {
            var w = s.getWidths();
            boolean wide = w.getTop() > 0 || w.getRight() > 0 || w.getBottom() > 0 || w.getLeft() > 0;
            boolean seen = false;
            for (Paint p : List.of(s.getTopStroke(), s.getRightStroke(), s.getBottomStroke(), s.getLeftStroke())) {
                if (!(p instanceof Color c) || c.getOpacity() > 0) {
                    seen = true;
                }
            }
            if (wide && seen) {
                return true;
            }
        }
        return false;
    }

    @Test
    void eachRegionIsOneSurfacePartedByToneNotByBorders() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade.stage().getScene();
            Paint frame = ground(region(scene, ".ade-sidebar"));
            Paint paper = ground(region(scene, ".ade-center"));
            assertNotNull(frame, "the sidebar has a ground");
            assertNotNull(paper, "the transcript column has a ground");
            assertNotEquals(frame, paper, "the sidebar and the transcript part by tone");
            assertEquals(
                    Themes.backgroundFor(fx.shared.getSettings().getTheme()), paper, "the transcript is the paper");
            for (String frameRegion : List.of(".ade-header", ".ade-pane-stripe", ".ade-status-bar")) {
                assertEquals(
                        frame, ground(region(scene, frameRegion)), frameRegion + " is on the frame, as the sidebar");
            }
            assertEquals(paper, ground(region(scene, ".ade-side-pane")), "the side pane is on the paper");

            List<String> boxed = new ArrayList<>();
            for (String selector :
                    List.of(".ade-header", ".ade-status-bar", ".ade-pane-stripe", ".ade-sessions", ".ade-diff-list")) {
                if (drawsABorder(region(scene, selector))) {
                    boxed.add(selector);
                }
            }
            assertEquals(List.of(), boxed, "no region, and no list inside one, draws a border");
        });
    }

    @Test
    void theTypeScaleIsTheWindowsOwn() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade.stage().getScene();
            // The sidebar has no title of its own since P6: the Active / Archived switch on top names the column.
            assertNull(scene.lookup(".ade-sidebar .ade-column-title"), "the switch names the sidebar");
            Labeled title = (Labeled) scene.lookup(".ade-column-title");
            assertNotNull(title, "the side pane's title");
            assertEquals(15, title.getFont().getSize(), 0.01, "a column's title is the 15 px title size");
            Labeled filter = (Labeled) scene.lookup(".ade-sessions-view");
            assertNotNull(filter);
            assertEquals(12, filter.getFont().getSize(), 0.01, "the Active / Archived switch is 12 px meta");
            Labeled group = (Labeled) scene.lookup(".ade-sidebar .ade-placeholder");
            assertNotNull(group);
            assertEquals(13.5, group.getFont().getSize(), 0.01, "the window's own size is the 13.5 px UI size");
        });
    }

    @Test
    void theToolbarActionsWithAGlyphAreIconButtonsThatSayTheirChord() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade.stage().getScene();
            Button add = (Button) scene.lookup(".ade-sidebar .ade-new-session");
            assertNotNull(add);
            assertTrue(add.getText() == null || add.getText().isEmpty(), "New session is an icon: " + add.getText());
            assertNotNull(add.getGraphic(), "its + glyph");
            assertTrue(add.getStyleClass().contains("accent"), "the sidebar's one main action, in the accent");
            assertTrue(add.getAccessibleText().startsWith(tr("ade.session.new.button")), add.getAccessibleText());
            assertEquals(
                    add.getAccessibleText(), com.editora.editor.ControlNames.tipText(add), "its tooltip says the same");
            assertTrue(add.isFocusTraversable(), "the keyboard reaches it");

            Button showIde = (Button) scene.lookup(".ade-show-ide");
            assertNotNull(showIde);
            assertTrue(showIde.getText() == null || showIde.getText().isEmpty(), showIde.getText());
            assertNotNull(showIde.getGraphic(), "its IDE window glyph");
            assertEquals(
                    showIde.getAccessibleText(), com.editora.editor.ControlNames.tipText(showIde), "its tooltip too");
            // The shared chord that shows the IDE, as the platform writes it: Ctrl+Alt+A, or ⌥⌘A on macOS.
            String chord = fx.windowManager.chordOf(AdeController.OPEN_ADE);
            assertEquals(com.editora.command.KeymapManager.isMac() ? "⌥⌘A" : "Ctrl+Alt+A", chord);
            assertTrue(
                    showIde.getAccessibleText().contains(chord),
                    "its name says the chord: " + showIde.getAccessibleText());
        });
    }

    /**
     * The middle column with no session has one main action (P1's empty state; P5 made it the start screen): the
     * composer card's round Send, in the accent, and no other accent button while AI is on.
     */
    @Test
    void theStartScreenHasOneMainAction() throws Exception {
        AdeController ade = openAde();
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade.stage().getScene();
            Region start = region(scene, ".ade-center .ade-start");
            List<Button> accents = new ArrayList<>();
            for (Node n : start.lookupAll(".button")) {
                if (n instanceof Button b && b.getStyleClass().contains("accent") && b.isVisible()) {
                    accents.add(b);
                }
            }
            Button send = (Button) start.lookup(".ade-start-send");
            assertNotNull(send, "the composer card's round Send");
            assertTrue(send.getStyleClass().contains("ade-composer-send"), "drawn as P4's Send");
            assertEquals(tr("ade.start.send"), send.getAccessibleText());
            TextArea field = (TextArea) start.lookup(".ade-start-input");
            field.setText("Fix the cart");
            if (start.lookup(".ade-ai-card") != null) {
                // AI off: Turn on AI is the one main action, and Send waits for it.
                assertEquals(1, accents.size(), "Turn on AI alone: " + accents);
                assertTrue(accents.getFirst().getStyleClass().contains("ade-ai-turn-on"));
                assertTrue(send.isDisabled());
            } else {
                assertEquals(List.of(), accents, "no accent button beside the composer's Send: " + accents);
                assertFalse(send.isDisabled());
            }
        });
    }
}
