package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.layout.VBox;

import com.editora.base.Os;
import com.editora.update.InstallKind;
import com.editora.update.UpdateSteps;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The update panel's steps for an install: what to do, the command with Copy (never run from here), and the release
 * file to download; with no newer release known, only how updates reach this install.
 */
@Tag("fx")
class UpdateDialogFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static <T extends Node> List<T> all(Node root, Class<T> type) {
        List<T> out = new ArrayList<>();
        if (type.isInstance(root)) {
            out.add(type.cast(root));
        }
        if (root instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                out.addAll(all(child, type));
            }
        }
        return out;
    }

    @Test
    void homebrewIsGivenItsCommandToCopy() throws Exception {
        List<String> opened = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            VBox box = new VBox();
            UpdateDialog.fillSteps(
                    box, UpdateSteps.of(InstallKind.HOMEBREW, "0.31.0", "aarch64", Os.Kind.MAC), true, opened::add);
            assertEquals(
                    tr("update.steps.homebrew"), all(box, Label.class).get(0).getText());
            TextField command = all(box, TextField.class).get(0);
            assertEquals("brew upgrade --cask editora", command.getText());
            assertTrue(!command.isEditable());
            Button copy = all(box, Button.class).stream()
                    .filter(b -> b.getText().equals(tr("update.copyCommand")))
                    .findFirst()
                    .orElseThrow();
            copy.fire();
            assertEquals(
                    "brew upgrade --cask editora",
                    Clipboard.getSystemClipboard().getString());
            assertEquals(tr("update.copied"), copy.getText());
            assertTrue(opened.isEmpty(), "nothing is opened, downloaded or run");
        });
    }

    @Test
    void aMacAppDownloadsTheDmgForItsCpu() throws Exception {
        List<String> opened = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            VBox box = new VBox();
            UpdateDialog.fillSteps(
                    box, UpdateSteps.of(InstallKind.MAC_APP, "0.31.0", "aarch64", Os.Kind.MAC), true, opened::add);
            Button download = all(box, Button.class).get(0);
            assertEquals(tr("update.download", "Editora-0.31.0-macos-arm64.dmg"), download.getText());
            download.fire();
            assertEquals(
                    List.of(
                            "https://github.com/adriandeleon/Editora/releases/download/v0.31.0/Editora-0.31.0-macos-arm64.dmg"),
                    opened);
            assertTrue(all(box, TextField.class).isEmpty(), "no command for a .dmg");
            assertEquals(1, all(box, Hyperlink.class).size(), "the guide's page on updating");
        });
    }

    @Test
    void withNoNewerReleaseOnlyHowUpdatesComeIsSaid() throws Exception {
        FxTestSupport.runOnFx(() -> {
            VBox box = new VBox();
            UpdateDialog.fillSteps(
                    box, UpdateSteps.of(InstallKind.DEB, "0.30.2", "amd64", Os.Kind.LINUX), false, url -> {});
            assertTrue(all(box, Button.class).isEmpty(), "nothing to download yet");
            assertTrue(all(box, TextField.class).isEmpty(), "nor a command for a file not out yet");
            assertEquals(tr("update.steps.deb"), all(box, Label.class).get(0).getText());
        });
    }

    /** PLAT-5: notes that arrive after the panel opened take the placeholder's place; none, and it just goes. */
    @Test
    void notesThatArriveLaterReplaceThePlaceholder() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Label loading = new Label(tr("update.loadingNotes"));
            Label after = new Label("after");
            VBox content = new VBox(new Label("before"), loading, after);
            UpdateDialog.fillNotes(content, loading, "* faster", url -> {});
            assertEquals(3, content.getChildren().size());
            assertTrue(!content.getChildren().contains(loading), "the placeholder is gone");
            assertEquals(after, content.getChildren().get(2), "the notes sit where it was");

            Label again = new Label(tr("update.loadingNotes"));
            VBox empty = new VBox(again);
            UpdateDialog.fillNotes(empty, again, null, url -> {});
            assertTrue(empty.getChildren().isEmpty(), "no notes: nothing in their place");
        });
    }
}
