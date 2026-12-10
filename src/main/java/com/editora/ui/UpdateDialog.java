package com.editora.ui;

import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.base.AppInfo;
import com.editora.base.Os;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.perf.OffFx;
import com.editora.update.InstallKind;
import com.editora.update.ReleaseInfo;
import com.editora.update.UpdateSteps;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Help: Update Editora — the newer release's notes and how to update this Editora to it, for the way it was installed
 * ({@link InstallKind}): the command its package manager takes, with a Copy button, or the release file to download
 * and what to do with it. Nothing is downloaded, installed or run from here: Editora never replaces files a package
 * manager owns, and the command is the reader's to run. With no newer release known it says so, and still says how
 * updates reach this install.
 */
final class UpdateDialog {

    private UpdateDialog() {}

    /** Fetches release notes the panel did not have when it opened: hands them (null: none) to the consumer, on FX. */
    @FunctionalInterface
    interface NotesLoader {
        void load(Consumer<@Nullable String> notes);
    }

    /**
     * Shows the panel.
     *
     * @param update the newer release, or null when none is known
     * @param openUrl opens a link in the browser
     * @param notesLater fetches the notes of an {@code update} that came without them; null when none are to come
     */
    static void show(
            @Nullable Window owner,
            @Nullable ReleaseInfo update,
            Consumer<String> openUrl,
            @Nullable NotesLoader notesLater) {
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.INFORMATION));
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(tr("dialog.update.title", AppInfo.NAME));
        alert.setHeaderText(null);
        alert.setGraphic(null);
        alert.getDialogPane().getStyleClass().add("update-dialog");
        VBox content = UiZoom.spacing(new VBox(), 12);
        content.getStyleClass().add("update-content");
        UiZoom.prefWidth(content, 600);

        Label headline = new Label(
                update == null
                        ? tr("update.upToDate", AppInfo.VERSION)
                        : tr("update.available", AppInfo.NAME, update.version(), AppInfo.VERSION));
        headline.getStyleClass().add("update-headline");
        headline.setWrapText(true);
        content.getChildren().add(headline);

        if (update != null) {
            content.getChildren().add(section(tr("update.whatsNew")));
            if (!update.notes().isBlank()) {
                content.getChildren().add(notes(update.notes(), openUrl));
            } else if (notesLater != null) {
                Label loading = new Label(tr("update.loadingNotes"));
                loading.getStyleClass().add("update-notes-loading");
                content.getChildren().add(loading);
                notesLater.load(text -> fillNotes(content, loading, text, openUrl));
            }
            String page = update.url().isBlank() ? AppInfo.RELEASES_PAGE : update.url();
            Hyperlink releasePage = new Hyperlink(tr("update.releasePage"));
            releasePage.setOnAction(e -> openUrl.accept(page));
            content.getChildren().add(releasePage);
        }

        content.getChildren().add(section(tr("update.howTo")));
        VBox steps = UiZoom.spacing(new VBox(), 8);
        steps.getStyleClass().add("update-steps");
        Label working = new Label(tr("update.lookingAtInstall"));
        steps.getChildren().add(working);
        content.getChildren().add(steps);
        String version = update == null ? AppInfo.VERSION : update.version();
        // Which packages own this install is asked of the disk, dpkg and rpm: never on the FX thread (PERF-01).
        OffFx.then(
                "update-install-kind",
                () -> InstallKind.of(InstallKind.Facts.gather()),
                answer -> fillSteps(
                        steps,
                        UpdateSteps.of(
                                answer.or(InstallKind.UNKNOWN),
                                version,
                                System.getProperty("os.arch", ""),
                                Os.current()),
                        update != null,
                        openUrl));

        alert.getDialogPane().setContent(content);
        alert.getButtonTypes().setAll(new ButtonType(tr("dialog.close"), ButtonBar.ButtonData.OK_DONE));
        Dialogs.showAndWait(alert);
    }

    private static Label section(String title) {
        Label l = new Label(title);
        l.getStyleClass().add("update-section");
        return l;
    }

    /** The release notes, rendered: text from GitHub, so only {@code data:} images load (none from elsewhere). */
    private static Node notes(String markdown, Consumer<String> openUrl) {
        Node rendered = MarkdownRenderer.renderPopup(
                MarkdownRenderer.parseForRender(markdown),
                null,
                url -> openUrl.accept(url),
                MarkdownRenderer.ImagePolicy.DATA_ONLY);
        ScrollPane scroll = new ScrollPane(rendered);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("update-notes");
        UiZoom.prefHeight(scroll, 240);
        return scroll;
    }

    /** Puts the notes that arrived after the panel opened where {@code placeholder} is (just drops it: none came). */
    static void fillNotes(VBox content, Node placeholder, @Nullable String text, Consumer<String> openUrl) {
        int at = content.getChildren().indexOf(placeholder);
        if (at < 0) {
            return;
        }
        if (text == null || text.isBlank()) {
            content.getChildren().remove(at);
        } else {
            content.getChildren().set(at, notes(text, openUrl));
        }
        Window w = content.getScene() == null ? null : content.getScene().getWindow();
        if (w != null) {
            w.sizeToScene();
        }
    }

    /** The steps for this install: what to do, the command to copy, or the file to download. */
    static void fillSteps(VBox box, UpdateSteps steps, boolean newer, Consumer<String> openUrl) {
        box.getChildren().clear();
        Label explanation = new Label(tr(steps.explanation()));
        explanation.setWrapText(true);
        explanation.getStyleClass().add("update-explanation");
        box.getChildren().add(explanation);
        if (newer && steps.download() != null && steps.downloadUrl() != null) {
            String url = steps.downloadUrl();
            Button download = new Button(tr("update.download", steps.download()));
            download.getStyleClass().add("update-download");
            download.setOnAction(e -> openUrl.accept(url));
            box.getChildren().add(download);
        }
        String command = steps.command();
        if (command != null && (newer || steps.download() == null)) {
            TextField field = new TextField(command);
            field.setEditable(false);
            field.getStyleClass().add("update-command");
            HBox.setHgrow(field, Priority.ALWAYS);
            Button copy = new Button(tr("update.copyCommand"));
            copy.setOnAction(e -> {
                ClipboardContent c = new ClipboardContent();
                c.putString(command);
                Clipboard.getSystemClipboard().setContent(c);
                copy.setText(tr("update.copied"));
            });
            HBox line = UiZoom.spacing(new HBox(field, copy), 6);
            line.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(line);
        }
        Hyperlink guide = new Hyperlink(tr("update.guide"));
        guide.setOnAction(e -> openUrl.accept(AppInfo.docsUrl() + "/getting-started#updating-and-removing"));
        box.getChildren().add(guide);
        Window w = box.getScene() == null ? null : box.getScene().getWindow();
        if (w != null) {
            w.sizeToScene(); // the steps took the place of one line
        }
    }
}
