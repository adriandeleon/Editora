package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import javafx.scene.Node;
import javafx.scene.control.Button;

import com.editora.command.CommandRegistry;
import com.editora.toolbar.ToolbarCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Live Collab tool window with nothing shared or joined: its icon, once turned on in Settings → Tool Windows,
 * is on the stripe (it was taken off again while the window shared nothing, so turning it on showed nothing);
 * Tool Window: Live Collab opens it; its Share Project button shares; and the toolbar can carry it.
 */
@Tag("fx")
class CollabToolWindowFxTest {

    @TempDir
    Path root;

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
        Files.writeString(root.resolve("notes.md"), "# notes\n");
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    private boolean onTheStripe() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Map<ToolWindow, Button> buttons = FxTestSupport.field(fx.controller.toolWindows, "stripeButtons");
            Button b = buttons.get(fx.controller.collabToolWindow);
            return b != null && b.getParent() != null && b.isVisible();
        });
    }

    @Test
    void theIconTurnedOnIsOnTheStripeWithNothingShared() throws Exception {
        assertFalse(onTheStripe(), "off by default");
        FxTestSupport.runOnFx(() -> fx.controller.toolWindows.setVisible(fx.controller.collabToolWindow, true));
        assertTrue(onTheStripe(), "turned on in Settings → Tool Windows: there, though nothing is shared");
        FxTestSupport.runOnFx(() -> fx.controller.collab.changed()); // a session coming and going must not hide it
        assertTrue(onTheStripe());
    }

    @Test
    void theWindowOpensWithNothingSharedAndOffersToShare() throws Exception {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("tool.collaboration"));
        assertTrue(FxTestSupport.callOnFx(() -> fx.controller.toolWindows.isOpen(fx.controller.collabToolWindow)));
        CollabPanel panel = FxTestSupport.callOnFx(() -> fx.controller.collab.panel());
        // The panel's sections sit in a scroll pane, whose content joins the scene with its first layout.
        OnFx.until(() -> shareButton(panel) != null, "Share Project, with nothing shared");
        Button share = FxTestSupport.callOnFx(() -> shareButton(panel));
        assertTrue(FxTestSupport.callOnFx(() -> panel.lookupAll(".button").stream()
                .anyMatch((Node n) ->
                        n instanceof Button b && tr("collab.panel.join").equals(b.getText()))));
        FxTestSupport.runOnFx(share::fire);
        assertNotNull(FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting()), "it shares the project");
    }

    private static Button shareButton(CollabPanel panel) {
        return panel.lookupAll(".button").stream()
                .filter(n ->
                        n instanceof Button b && tr("collab.panel.shareProject").equals(b.getText()))
                .map(n -> (Button) n)
                .findFirst()
                .orElse(null);
    }

    @Test
    void theToolbarCanCarryLiveCollab() {
        ToolbarCatalog.Item item = ToolbarCatalog.item("tool.collaboration");
        assertNotNull(item);
        assertEquals("tool.collaboration", item.commandId());
    }
}
