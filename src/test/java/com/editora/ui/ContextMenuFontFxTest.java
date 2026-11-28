package com.editora.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import com.editora.editor.MenuChords;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Context-menu typography must not inherit file-, editor-, or toolbar-specific owner styles. */
@Tag("fx")
class ContextMenuFontFxTest {

    private static FxWindowFixture fx;

    @BeforeAll
    static void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        FxTestSupport.runOnFx(() -> {
            Scene scene = FxTestSupport.<Stage>field(fx.controller, "stage").getScene();
            scene.getRoot().resize(1500, 800);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
            fx = null; // a static field would otherwise keep the closed window reachable for the whole run
        }
    }

    @Test
    void menuIgnoresItsOwnersCompleteFontConfiguration() throws Exception {
        Node root = FxTestSupport.callOnFx(() ->
                FxTestSupport.<Stage>field(fx.controller, "stage").getScene().getRoot());

        Font normal = menuFont(root, null);
        Font fromFileStyledOwner = menuFont(
                root,
                "-fx-font-family: 'JetBrains Mono'; -fx-font-size: 27px;"
                        + " -fx-font-style: italic; -fx-font-weight: bold;");

        assertNotNull(normal);
        assertNotNull(fromFileStyledOwner);
        assertEquals(14.0, fromFileStyledOwner.getSize(), 0.01);
        assertEquals(normal.getFamily(), fromFileStyledOwner.getFamily());
        assertEquals(normal.getStyle(), fromFileStyledOwner.getStyle());
    }

    /** A tagged item's chord sits in the accelerator column in the menu bar's chord font: Inter, 11px. */
    @Test
    void chordUsesTheMenuBarsChordFont() throws Exception {
        Node root = FxTestSupport.callOnFx(() ->
                FxTestSupport.<Stage>field(fx.controller, "stage").getScene().getRoot());
        ContextMenu menu = FxTestSupport.callOnFx(() -> {
            MenuItem save = MenuChords.tag(new MenuItem("Save"), "file.save");
            ContextMenu result = new ContextMenu(save);
            result.show(root, 100, 100);
            return result;
        });
        try {
            FxTestSupport.runOnFx(() -> {
                MenuItem save = menu.getItems().get(0);
                assertNotNull(save.getAccelerator(), "file.save is bound in every bundled keymap");
                Node skin = menu.getSkin().getNode();
                skin.applyCss();
                if (skin instanceof Parent parent) {
                    parent.layout();
                }
                Label chord = (Label) skin.lookup(".accelerator-text");
                Label title = skin.lookupAll(".label").stream()
                        .filter(Label.class::isInstance)
                        .map(Label.class::cast)
                        .filter(label -> "Save".equals(label.getText()))
                        .findFirst()
                        .orElseThrow();
                assertNotNull(chord);
                assertEquals(save.getAccelerator().getDisplayText(), chord.getText());
                assertEquals(11.0, chord.getFont().getSize(), 0.01, "the menu bar's .menu-item-chord size");
                assertEquals(title.getFont().getFamily(), chord.getFont().getFamily());
            });
        } finally {
            FxTestSupport.runOnFx(menu::hide);
        }
    }

    private static Font menuFont(Node owner, String ownerStyle) throws Exception {
        String oldStyle = FxTestSupport.callOnFx(owner::getStyle);
        ContextMenu menu = FxTestSupport.callOnFx(() -> {
            if (ownerStyle != null) {
                owner.setStyle(ownerStyle);
            }
            ContextMenu result = new ContextMenu(new MenuItem("Rename…"));
            result.show(owner, 100, 100);
            return result;
        });
        try {
            return FxTestSupport.callOnFx(() -> {
                Node skin = menu.getSkin().getNode();
                skin.applyCss();
                if (skin instanceof Parent parent) {
                    parent.layout();
                }
                return skin.lookupAll(".label").stream()
                        .filter(Label.class::isInstance)
                        .map(Label.class::cast)
                        .filter(label -> "Rename…".equals(label.getText()))
                        .map(Label::getFont)
                        .findFirst()
                        .orElse(null);
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                menu.hide();
                owner.setStyle(oldStyle);
            });
        }
    }
}
