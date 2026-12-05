package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

import com.editora.editor.ControlNames;
import com.editora.editor.EditorBuffer;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import com.editora.editor.crypto.EncryptionState;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The graphic header of an editor tab — icon, title, state markers and the drag handle that reorders the
 * strip — for any {@link TabContent} and, with its pin/dirty/read-only/remote markers, for a buffer. The tab
 * text itself stays empty: the header is the title. Owned by {@code MainController}, which decides when a
 * header is (re)rendered and keeps the window-title and preview-tab bookkeeping around those calls.
 */
final class TabHeaders {

    private final Supplier<EditorArea> editorArea;
    private final Predicate<Tab> pinned;
    private final Function<Tab, @Nullable Path> path;

    /** The tab whose header is being dragged, for drops on a group body ({@link EditorArea}). */
    private @Nullable Tab draggedTab;

    TabHeaders(Supplier<EditorArea> editorArea, Predicate<Tab> pinned, Function<Tab, @Nullable Path> path) {
        this.editorArea = editorArea;
        this.pinned = pinned;
        this.path = path;
    }

    @Nullable
    Tab draggedTab() {
        return draggedTab;
    }

    /**
     * Gives {@code tab} the generic header of a {@link TabContent}: its icon and title in a draggable
     * graphic, its pin when it is pinned, and for a tab that shows a file (an image, a PDF, a hex view, a
     * restored file not built yet) the full path as its tooltip. Buffer tabs replace it via
     * {@link #bufferHeader}; a restore placeholder gets it again when its file moves before its editor exists.
     */
    void contentHeader(Tab tab, TabContent content) {
        Label title = new Label(content.title());
        title.getStyleClass().add("tab-title");
        HBox header = UiZoom.spacing(new HBox(), 6);
        header.getStyleClass().add("tab-header");
        header.setAlignment(Pos.CENTER_LEFT);
        if (pinned.test(tab)) {
            header.getChildren().add(Icons.pin());
        }
        Path file = path.apply(tab);
        tab.setText(""); // the header is the title
        if (file != null) {
            setTooltip(tab, tooltipText(file));
        }
        Node icon = content.icon();
        if (icon != null) {
            header.getChildren().add(icon);
        }
        header.getChildren().add(title);
        enableTabDrag(header, tab);
        if (pinned.test(tab)) {
            header.getStyleClass().add("pinned");
        }
        tab.setGraphic(header);
    }

    /**
     * Renders a buffer tab's header: pin and dirty markers, the remote glyph, the file-type icon, the title
     * (italic when {@code preview}: the tab will be reused), the state style classes and the full-path tooltip.
     */
    void bufferHeader(Tab tab, EditorBuffer buffer, boolean preview) {
        com.editora.editor.collab.BufferCollab shared = com.editora.editor.collab.BufferCollab.of(buffer);
        // A live-collaboration guest's copy shows the host's unsaved state: the host saves it.
        boolean dirty = buffer.isDirty() || shared != null && shared.hostDirty();
        boolean isPinned = pinned.test(tab);
        // The graphic header supports drag reordering and optional state/file icons.
        String shownTitle = titleFor(buffer);
        Label title = new Label((dirty ? "• " : "") + shownTitle);
        title.getStyleClass().add("tab-title");
        if (preview) {
            title.getStyleClass().add("preview-tab-title"); // italic: this tab will be reused
        }
        Path p = buffer.getPath();
        boolean remote = Vfs.isRemote(p);
        HBox header = UiZoom.spacing(new HBox(), 6);
        header.getStyleClass().add("tab-header");
        if (dirty) header.getStyleClass().add("dirty");
        if (isPinned) header.getStyleClass().add("pinned");
        if (!buffer.isEditable()) header.getStyleClass().add("read-only");
        if (remote) header.getStyleClass().add("remote");
        header.setAlignment(Pos.CENTER_LEFT);
        if (isPinned) {
            header.getChildren().add(Icons.pin());
        }
        if (remote) {
            header.getChildren().add(Icons.remote()); // cloud glyph: this file lives on a remote host
        }
        boolean encrypted = buffer.encryption().isEncrypted();
        if (encrypted) {
            header.getStyleClass().add("encrypted");
        }
        // A file-type glyph reflecting the file's kind (Java/Python/image/…) — by its resolved language when the
        // name says nothing (a shebang script, a picked language) — or a generic doc.
        Node typeIcon = FileIcons.forBuffer(buffer.getTitle(), buffer.getLanguage());
        typeIcon.getStyleClass().add("tab-file-icon");
        header.getChildren().add(typeIcon);
        if (encrypted) {
            header.getChildren().add(Icons.lock()); // beside the type glyph: what is inside, and that it is encrypted
        }
        header.getChildren().add(title);
        if (!buffer.agentChanges().isEmpty()) { // agent changes you have not reviewed: an amber dot
            javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(3.5);
            dot.getStyleClass().add("tab-agent-change");
            header.getChildren().add(dot);
            header.setAccessibleHelp(
                    tr("tab.agentChangesA11y", buffer.agentChanges().size()));
        }
        if (shared != null) {
            for (int lane : shared.present()) { // who else is looking at this file, in their caret's colour
                javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(3.5);
                dot.getStyleClass().addAll("collab-dot", "collab-lane-" + lane);
                header.getChildren().add(dot);
            }
        }
        enableTabDrag(header, tab);
        tab.setText("");
        tab.setGraphic(header);
        tab.getProperties().put(SHOWN_TITLE, shownTitle);
        watchForClose(tab);
        refreshSameName(tab, buffer);
        toggleClass(tab, "dirty", dirty);
        toggleClass(tab, "pinned", isPinned);
        toggleClass(tab, "read-only", !buffer.isEditable());
        toggleClass(tab, "remote", remote);
        String tip = tooltipText(p);
        EncryptionState state = buffer.encryption().state();
        if (encrypted && state != null) {
            tip = EncryptionViews.tabTooltip(tip, state);
        }
        setTooltip(tab, tip);
    }

    /** Tab property: the tooltip's own text, before the Git status line. */
    private static final Object TIP_TEXT = new Object();

    /** Tab property: the file's Git status in words ("Git: modified"), while it has one. */
    private static final Object GIT_WORDS = new Object();

    /**
     * Sets {@code tab}'s tooltip text, with the file's Git status as a last line while it has one. The tooltip
     * itself is built on the header's first hover ({@link ControlNames#tip(Tab, String)}).
     */
    private static void setTooltip(Tab tab, String text) {
        tab.getProperties().put(TIP_TEXT, text);
        ControlNames.tip(tab, tab.getProperties().get(GIT_WORDS) instanceof String words ? text + "\n" + words : text);
    }

    /** Gives {@code tab}, a file's tab, the file's full path as its tooltip. */
    static void fileTooltip(Tab tab, @Nullable Path file) {
        setTooltip(tab, tooltipText(file));
    }

    /**
     * The file's Git status changed ({@code words} null: it has none): the tooltip says it in words, so the
     * title's color is not the status's only sign.
     */
    static void gitStatus(Tab tab, @Nullable String words) {
        if (words == null) {
            tab.getProperties().remove(GIT_WORDS);
        } else {
            tab.getProperties().put(GIT_WORDS, words);
        }
        if (tab.getProperties().get(TIP_TEXT) instanceof String text) {
            ControlNames.tip(tab, words == null ? text : text + "\n" + words);
        }
    }

    /** Tab property: the title last rendered, so a sibling knows whether its own needs re-rendering. */
    private static final Object SHOWN_TITLE = new Object();

    /** Tab property: the close watcher is installed (once per tab). */
    private static final Object CLOSE_WATCHED = new Object();

    /**
     * The title a buffer tab shows: its file name, with the nearest distinguishing folder appended when
     * another open file has the same name ({@code pom.xml · core}).
     */
    private String titleFor(EditorBuffer buffer) {
        Path p = buffer.getPath();
        if (p == null || Vfs.isRemote(p)) {
            return buffer.getTitle();
        }
        return TabTitles.titleFor(p, openPaths());
    }

    /** The local paths of every open buffer tab across the groups. */
    private List<Path> openPaths() {
        List<Path> out = new ArrayList<>();
        EditorArea area = editorArea.get();
        if (area == null) {
            return out;
        }
        for (Tab t : area.tabs()) {
            if (t.getUserData() instanceof EditorBuffer b && b.getPath() != null && !Vfs.isRemote(b.getPath())) {
                out.add(b.getPath());
            }
        }
        return out;
    }

    /**
     * Re-renders the other open tabs that share {@code buffer}'s file name when their title would change —
     * the first {@code pom.xml} gains its folder when a second opens, and loses it when that one closes.
     */
    private void refreshSameName(Tab tab, EditorBuffer buffer) {
        Path p = buffer.getPath();
        if (p == null || p.getFileName() == null) {
            return;
        }
        String name = p.getFileName().toString();
        EditorArea area = editorArea.get();
        if (area == null) {
            return;
        }
        for (Tab t : List.copyOf(area.tabs())) {
            if (t == tab || !(t.getUserData() instanceof EditorBuffer b) || b.getPath() == null) {
                continue;
            }
            if (!name.equals(b.getPath().getFileName().toString())) {
                continue;
            }
            String expected = titleFor(b);
            if (!expected.equals(t.getProperties().get(SHOWN_TITLE))) {
                boolean preview = t.getGraphic() != null && t.getGraphic().lookup(".preview-tab-title") != null;
                bufferHeader(t, b, preview);
            }
        }
    }

    /** When {@code tab} leaves its pane (closed), the same-named survivors drop their folder suffix. */
    private void watchForClose(Tab tab) {
        if (tab.getProperties().containsKey(CLOSE_WATCHED)) {
            return;
        }
        tab.getProperties().put(CLOSE_WATCHED, Boolean.TRUE);
        tab.tabPaneProperty().addListener((obs, was, now) -> {
            if (now == null && tab.getUserData() instanceof EditorBuffer b) {
                Platform.runLater(() -> {
                    EditorArea area = editorArea.get();
                    if (area != null && !area.tabs().contains(tab)) { // gone, not moved between groups
                        refreshSameName(tab, b);
                    }
                });
            }
        });
    }

    /** The full-path tooltip text of a file tab ("untitled" for none; a remote file shows its display label). */
    static String tooltipText(@Nullable Path p) {
        return (p == null
                ? "untitled"
                : Vfs.isRemote(p) ? Vfs.displayLabel(p) : p.toAbsolutePath().toString());
    }

    /** Wires drag-and-drop on a tab's header so the user can reorder the strip with the mouse. */
    private void enableTabDrag(Node header, @Nullable Tab tab) {
        header.setOnDragDetected(e -> {
            Dragboard db = header.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.putString("tab"); // marker; the dragged tab is tracked in draggedTab
            db.setContent(content);
            // A snapshot of the tab follows the cursor so it's clear what's being dragged.
            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            db.setDragView(header.snapshot(params, null), e.getX(), e.getY());
            draggedTab = tab;
            header.getStyleClass().add("tab-dragging");
            e.consume();
        });
        header.setOnDragOver(e -> {
            if (draggedTab != null && draggedTab != tab) {
                e.acceptTransferModes(TransferMode.MOVE);
                // Show an insertion line on the side the tab would land.
                boolean after = e.getX() > header.getBoundsInLocal().getWidth() / 2;
                toggleStyle(header, "tab-drop-after", after);
                toggleStyle(header, "tab-drop-before", !after);
            }
            e.consume();
        });
        header.setOnDragExited(e -> clearDropMarkers(header));
        header.setOnDragDropped(e -> {
            clearDropMarkers(header);
            boolean done = false;
            if (draggedTab != null && draggedTab != tab) {
                // Drop on the right half of the target inserts after it, left half before it.
                done = editorArea
                        .get()
                        .moveBeside(
                                draggedTab,
                                tab,
                                e.getX() > header.getBoundsInLocal().getWidth() / 2,
                                pinned);
            }
            e.setDropCompleted(done);
            e.consume();
        });
        header.setOnDragDone(e -> {
            header.getStyleClass().remove("tab-dragging");
            clearDropMarkers(header);
            draggedTab = null;
        });
    }

    private static void clearDropMarkers(Node header) {
        header.getStyleClass().removeAll("tab-drop-before", "tab-drop-after");
    }

    private static void toggleStyle(Node node, String styleClass, boolean on) {
        node.getStyleClass().remove(styleClass);
        if (on) {
            node.getStyleClass().add(styleClass);
        }
    }

    /** Adds or removes a style class on the tab itself (once: no duplicates on repeated renders). */
    static void toggleClass(Tab tab, String styleClass, boolean on) {
        if (on) {
            if (!tab.getStyleClass().contains(styleClass)) {
                tab.getStyleClass().add(styleClass);
            }
        } else {
            tab.getStyleClass().remove(styleClass);
        }
    }
}
