package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import com.editora.agent.TranscriptImage;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A transcript's picture whole (docs/ade-transcript.md, "Images"): a plain window owned by the one the thumbnail is
 * in, the picture fitted to it, its aspect kept, with Copy Image and Save As…. Esc closes it. The picture is decoded
 * off the FX thread, at most {@link #MAX_SIDE} pixels on a side, and is let go when the window closes. FX thread.
 */
final class AgentImageViewer {

    /** The longest side a picture is shown at: a larger one is scaled down as it is decoded. */
    static final int MAX_SIDE = 8192;

    private static final double WIDTH = 900;
    private static final double HEIGHT = 680;

    private final Stage stage = new Stage();
    private final TranscriptImage image;
    private final ImageView view = new ImageView();
    private final Label status = new Label();
    private final Button copy = new Button(tr("agent.image.copy"));
    private final Button saveAs = new Button(tr("agent.image.saveAs"));
    private @Nullable Image shown;

    /** The viewer last opened (tests); weak, so a closed viewer is not held. */
    private static java.lang.ref.WeakReference<@Nullable AgentImageViewer> last =
            new java.lang.ref.WeakReference<>(null);

    /** TEST SEAM — where Save As… writes; null asks with a file chooser. */
    static @Nullable Path saveTargetForTest;

    private AgentImageViewer(@Nullable Window owner, TranscriptImage image, String name) {
        this.image = image;
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.setTitle(name);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.setAccessibleRole(AccessibleRole.IMAGE_VIEW);
        view.setAccessibleText(name);
        status.getStyleClass().add("agent-image-viewer-status");
        StackPane centre = new StackPane(view, status);
        centre.getStyleClass().add("agent-image-viewer-canvas");
        centre.setMinSize(0, 0);
        view.fitWidthProperty().bind(centre.widthProperty().subtract(UiZoom.px(16)));
        view.fitHeightProperty().bind(centre.heightProperty().subtract(UiZoom.px(16)));
        copy.setOnAction(e -> copyImage());
        saveAs.setOnAction(e -> saveAs());
        copy.setDisable(true);
        saveAs.setDisable(true);
        Button close = new Button(tr("agent.image.close"));
        close.setOnAction(e -> stage.close());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox buttons = UiZoom.spacing(new HBox(copy, saveAs, spacer, close), 8);
        buttons.setAlignment(Pos.CENTER_LEFT);
        UiZoom.padding(buttons, 8);
        BorderPane root = new BorderPane(centre);
        root.setBottom(buttons);
        root.getStyleClass().add("agent-image-viewer");
        Scene scene = new Scene(root, UiZoom.px(WIDTH), UiZoom.px(HEIGHT));
        scene.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
                e.consume();
            } else if (KeyCombination.keyCombination("Shortcut+C").match(e) && shown != null) {
                copyImage();
                e.consume();
            } else if (KeyCombination.keyCombination("Shortcut+S").match(e) && shown != null) {
                saveAs();
                e.consume();
            }
        });
        stage.setScene(scene);
        mirrorStylesheets(owner);
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> {
            shown = null; // the whole picture is let go with its window
            view.setImage(null);
        });
    }

    /** Opens {@code image}, called {@code name}, over {@code owner}: decoded off the FX thread, shown when it lands. */
    static AgentImageViewer show(@Nullable Window owner, TranscriptImage image, String name) {
        AgentImageViewer v = new AgentImageViewer(owner, image, name);
        last = new java.lang.ref.WeakReference<>(v);
        v.load();
        if (owner != null) {
            WindowPlacement.centerOnOwner(v.stage, owner, UiZoom.px(WIDTH), UiZoom.px(HEIGHT));
        }
        v.stage.show();
        v.stage.requestFocus();
        return v;
    }

    private void load() {
        if (!image.kept()) {
            status.setText(tr("agent.image.notKept", stage.getTitle()));
            return;
        }
        status.setText(tr("agent.image.loading"));
        int w = image.width();
        int h = image.height();
        double fit = w > MAX_SIDE || h > MAX_SIDE ? MAX_SIDE : 0;
        OffFx.then(AgentImages.DECODE_SITE, () -> AgentImages.decode(image, fit, fit), answer -> {
            Image whole = answer.value();
            if (whole == null) {
                status.setText(tr("agent.image.notKept", stage.getTitle()));
                return;
            }
            if (!stage.isShowing()) {
                return; // closed before it landed
            }
            shown = whole;
            view.setImage(whole);
            status.setText("");
            copy.setDisable(false);
            saveAs.setDisable(false);
        });
    }

    /** Copy Image: the picture to the clipboard, as a picture. */
    void copyImage() {
        Image now = shown;
        if (now == null) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putImage(now);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /** Save As…: asks where, then writes the picture's own bytes there, off the FX thread. */
    void saveAs() {
        Path target = saveTargetForTest;
        if (target == null) {
            FileChooser chooser = new FileChooser();
            chooser.setTitle(tr("agent.image.saveAsTitle"));
            chooser.setInitialFileName(fileName());
            File chosen = chooser.showSaveDialog(stage);
            if (chosen == null) {
                return;
            }
            target = chosen.toPath();
        }
        Path to = target;
        OffFx.run(
                AgentImages.DECODE_SITE,
                () -> {
                    byte[] bytes = image.read();
                    if (bytes == null) {
                        throw new java.io.IOException("not kept");
                    }
                    Files.write(to, bytes);
                },
                failure -> status.setText(failure == null ? "" : tr("agent.image.saveFailed", to.toString())));
    }

    /** The name Save As… offers: the picture's own, else "image" and its type's extension. */
    String fileName() {
        String name = image.name();
        if (!name.isBlank() && name.contains(".")) {
            return name;
        }
        return (name.isBlank() ? "image" : name) + "." + image.extension();
    }

    private void mirrorStylesheets(@Nullable Window owner) {
        if (owner == null || owner.getScene() == null) {
            return;
        }
        ObservableList<String> sheets = owner.getScene().getStylesheets();
        ListChangeListener<String> mirror =
                change -> stage.getScene().getStylesheets().setAll(sheets);
        stage.getScene().getStylesheets().setAll(sheets);
        sheets.addListener(mirror);
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> sheets.removeListener(mirror));
    }

    // --- test reads ----------------------------------------------------------------------------------------

    static @Nullable AgentImageViewer last() {
        return last.get();
    }

    Stage stage() {
        return stage;
    }

    @Nullable
    Image shown() {
        return shown;
    }

    ImageView view() {
        return view;
    }
}
