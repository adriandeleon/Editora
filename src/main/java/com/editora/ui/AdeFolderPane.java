package com.editora.ui;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A side pane that shows the folder the shown chat works in (docs/ade-side-panes.md): Terminal, Files, Run / Test and
 * Problems. Each has a head line naming the folder with an Open in IDE button, and its body. It follows a chat only
 * while it is on screen: {@link #leave} lets go of every listener, watcher and lease the pane took in {@link #enter},
 * so a hidden pane does no work per event.
 *
 * <p>Changes that come from another thread are drawn through {@link #refreshSoon}, once per pulse however many came.
 * FX thread otherwise.
 */
abstract class AdeFolderPane implements AdePane {

    final AdePaneHost host;
    final VBox root;
    final Label where = new Label();
    final Button openInIde = new Button();
    /** A one-line note under the head (an IDE window has the folder), hidden when empty. */
    final Label note = new Label();

    /** The folder's name and Open in IDE: shown only while the pane has a folder. */
    private final HBox head;

    @Nullable
    TranscriptModel model;

    @Nullable
    Path folder;

    private final AtomicBoolean refreshQueued = new AtomicBoolean();

    /** Where Ask the Agent puts the prompt it drafts (W24): the shown session's composer, set by the panes. */
    Consumer<String> ask = AdeAskAgent.NOWHERE;

    AdeFolderPane(AdePaneHost host, String openTip) {
        this.host = host;
        where.getStyleClass().add("ade-folder-pane-where");
        where.setMaxWidth(Double.MAX_VALUE);
        where.setMinWidth(0);
        HBox.setHgrow(where, Priority.ALWAYS);
        openInIde.setText(tr("ade.folderPane.openInIde"));
        openInIde.setMinWidth(Region.USE_PREF_SIZE); // the folder name gives up the room, not the button (W4)
        openInIde.getStyleClass().addAll("flat", "ade-folder-pane-open");
        ControlNames.tip(openInIde, openTip);
        openInIde.setAccessibleText(openTip);
        openInIde.setOnAction(e -> openInIde());
        head = UiZoom.spacing(new HBox(where, openInIde), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-folder-pane-head");
        note.getStyleClass().addAll("ade-placeholder", "ade-folder-pane-note");
        note.setWrapText(true);
        note.setFocusTraversable(true); // reachable, so a screen reader reads it
        note.setAccessibleRole(AccessibleRole.TEXT);
        showNote("");
        root = UiZoom.spacing(UiZoom.padding(new VBox(head, note), 0, 12, 12, 12), 8);
        root.getStyleClass().add("ade-folder-pane");
        showFolder();
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public final void follow(@Nullable TranscriptModel next) {
        follow(next, null);
    }

    @Override
    public final void follow(@Nullable TranscriptModel next, @Nullable Path nextFolder) {
        if (next == model && Objects.equals(nextFolder, folder)) {
            return;
        }
        leave();
        model = next;
        folder = next == null ? null : nextFolder;
        showFolder();
        enter();
    }

    /** Lets go of the followed chat's model, its folder's watchers and its lease. */
    abstract void leave();

    /** Shows {@link #model} and {@link #folder} (either may be null), and watches what the pane draws from. */
    abstract void enter();

    /** Draws what changed since the last refresh (FX thread). */
    void refresh() {}

    /** The pane's Open in IDE: its IDE tool window, or the selected file. */
    abstract void openInIde();

    /** Opens the selected row in the IDE (Enter). */
    void openSelected() {
        openInIde();
    }

    /** Sets where Ask the Agent puts its prompt (W24). */
    final void setAsk(Consumer<String> draft) {
        this.ask = draft;
    }

    /** Copies the selected row; false when nothing was copied. */
    boolean copySelected() {
        return false;
    }

    /**
     * Has {@link #refresh} run once, on the FX thread, for what changed now: any thread, any number of times. The
     * refresh reads the folder followed when it runs, not the one followed when it was queued: a change heard for the
     * new folder that joins a refresh queued for the old one is drawn, not dropped with it (ADE review round 2, K2).
     */
    final void refreshSoon() {
        if (!refreshQueued.compareAndSet(false, true)) {
            return;
        }
        Platform.runLater(() -> {
            refreshQueued.set(false);
            if (folder != null) {
                refresh();
            }
        });
    }

    /** Whether a refresh is queued and not yet drawn (tests). */
    boolean refreshQueued() {
        return refreshQueued.get();
    }

    final void showNote(String text) {
        note.setText(text);
        note.setVisible(!text.isEmpty());
        note.setManaged(!text.isEmpty());
    }

    private void showFolder() {
        Path f = folder;
        String name = f == null
                ? ""
                : f.getFileName() == null ? f.toString() : f.getFileName().toString();
        // No folder: the head says nothing and the pane's body says why (no session, or no folder). The head said "This
        // chat has no folder." over "No session is open…" (M6 smoke S15).
        where.setText(f == null ? "" : name);
        ControlNames.tip(where, f == null ? null : f.toString());
        where.setAccessibleText(f == null ? emptyText() : tr("ade.folderPane.where", f.toString()));
        openInIde.setDisable(f == null);
        // With no folder the pane shows its empty-state sentence alone, no controls (ADE review 2026-12-10, U11).
        shown(head, f != null);
    }

    /** Shows {@code node} and gives it room, or hides it and takes its room away. */
    static void shown(javafx.scene.Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /** The no-session or no-folder sentence for a placeholder. */
    final String emptyText() {
        return tr(model == null ? "ade.folderPane.noSession" : "ade.folderPane.noFolder");
    }

    /** {@code file} as the pane names it: relative to the folder when inside it. */
    final String relative(Path file) {
        Path f = folder;
        if (f != null && file.startsWith(f)) {
            String rel = f.relativize(file).toString();
            return rel.isEmpty() ? file.toString() : rel.replace('\\', '/');
        }
        return file.toString();
    }
}
