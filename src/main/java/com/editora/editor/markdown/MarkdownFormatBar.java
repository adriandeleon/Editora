package com.editora.editor.markdown;

import java.util.LinkedHashMap;
import java.util.Map;

import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Separator;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.shape.Rectangle;
import javafx.util.StringConverter;

import com.editora.editor.ControlNames;
import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuIcons;
import com.editora.editor.UiZoom;
import com.editora.markdown.MarkdownHeading;
import com.editora.markdown.MarkdownInline;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The floating IntelliJ-style format bar shown above a non-empty selection in a Markdown buffer. It is a
 * plain (non-focus-traversable, free-positioned) {@link HBox} of flat buttons plus a Normal/H1–H6
 * paragraph-style dropdown; each control calls back into the owning {@link EditorBuffer}'s format
 * methods. Kept in the {@code editor} package (no dependency on {@code ui}), like {@code CompletionPopup}.
 * {@link EditorBuffer} owns its show/hide/position lifecycle.
 */
public final class MarkdownFormatBar {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    /** Set on a view while the primary button is down in it: a selection being dragged out is not finished. */
    private static final String DRAGGING = "editora.formatBar.dragging";

    private static final double GAP = 4;

    private final HBox node = new HBox();
    /** Keeps the controls that do not fit a pane narrower than the bar inside its rounded box. */
    private final Rectangle clip = new Rectangle();
    /** Button property: the catalog key of its tooltip (the command it stands for is derived from it). */
    private static final String HINT = "editora.formatBar.hint";

    private final EditorBuffer buffer;
    /** The inline markers whose buttons light up when the selection already carries them. */
    private final Map<Button, String> toggles = new LinkedHashMap<>();

    private final ComboBox<Integer> heading;
    /** True while {@link #sync} sets the Style box, so that is not taken for the user picking a level. */
    private boolean syncing;

    public MarkdownFormatBar(EditorBuffer buffer) {
        this.buffer = buffer;
        UiZoom.follow(node, () -> node.setSpacing(UiZoom.px(2)));
        node.getStyleClass().add("markdown-format-bar");
        node.setManaged(false); // free-positioned by EditorBuffer via resizeRelocate
        node.setFocusTraversable(false);
        UiZoom.padding(node, 3);
        node.setAlignment(Pos.CENTER_LEFT);
        // Always one row: in a pane narrower than the bar the controls shrink, and what still does not fit is
        // cut at the bar's edge rather than wrapped onto a second row.
        clip.widthProperty().bind(node.widthProperty());
        clip.heightProperty().bind(node.heightProperty());
        heading = headingBox(buffer);

        // Icon glyphs (the same MenuIcons used by the editor right-click menu) instead of letter labels —
        // an italic "I" barely slants, and icons keep the bar consistent with the menu. Typst uses a
        // different markup set (single-* bold, _emph_, no native strikethrough/task/pipe-table), so its bar
        // carries bold/emphasis/raw/link/bullet + the heading dropdown; the heading/link cores dispatch on
        // the buffer type in EditorBuffer.
        if (buffer.isTypst()) {
            node.getChildren()
                    .addAll(
                            toggle(MenuIcons.bold(), "tooltip.markdown.bold", "*"),
                            toggle(MenuIcons.italic(), "tooltip.markdown.italic", "_"),
                            toggle(MenuIcons.code(), "tooltip.markdown.code", "`"),
                            button(MenuIcons.link(), "tooltip.markdown.link", buffer::formatLinkFromClipboard),
                            button(MenuIcons.bulletList(), "tooltip.markdown.bulletList", buffer::formatBulletList),
                            button(
                                    MenuIcons.table(),
                                    "tooltip.markdown.insertTable",
                                    buffer::insertTypstTableInteractive),
                            new Separator(Orientation.VERTICAL),
                            heading);
        } else {
            node.getChildren()
                    .addAll(
                            toggle(MenuIcons.bold(), "tooltip.markdown.bold", "**"),
                            toggle(MenuIcons.italic(), "tooltip.markdown.italic", "*"),
                            toggle(MenuIcons.strikethrough(), "tooltip.markdown.strikethrough", "~~"),
                            toggle(MenuIcons.code(), "tooltip.markdown.code", "`"),
                            button(MenuIcons.link(), "tooltip.markdown.link", buffer::formatLinkFromClipboard),
                            button(MenuIcons.bulletList(), "tooltip.markdown.bulletList", buffer::formatBulletList),
                            button(
                                    MenuIcons.orderedList(),
                                    "tooltip.markdown.orderedList",
                                    () -> buffer.markdown().formatOrderedList()),
                            button(MenuIcons.taskList(), "tooltip.markdown.taskList", buffer::formatTaskList),
                            button(
                                    MenuIcons.quote(),
                                    "tooltip.markdown.blockquote",
                                    () -> buffer.markdown().formatBlockquote()),
                            button(MenuIcons.table(), "tooltip.markdown.insertTable", buffer::insertTableInteractive),
                            new Separator(Orientation.VERTICAL),
                            heading);
        }
    }

    public Node node() {
        return node;
    }

    /** What sits after the Style box, behind a separator (the AI actions), or null for nothing. */
    private @Nullable Node trailing;

    private final Separator trailingSeparator = new Separator(Orientation.VERTICAL);

    {
        // Drawn, unlike the bar's other separator (a gap only): the AI actions are a group of their own.
        trailingSeparator.getStyleClass().add("md-fmt-ai-divider");
    }

    /**
     * Puts {@code extra} at the end of the bar, behind a separator, or takes the last one away when it is null:
     * the AI actions join the bar, so a selection gets one bar in one row rather than two stacked bars.
     */
    public void setTrailing(@Nullable Node extra) {
        if (extra == trailing) {
            return;
        }
        if (trailing != null) {
            node.getChildren().removeAll(trailingSeparator, trailing);
        }
        trailing = extra;
        if (extra != null) {
            node.getChildren().addAll(trailingSeparator, extra);
        }
    }

    /**
     * Whether placing {@code bar} (which may not exist yet) can change anything: it could come up — the
     * feature is on and {@code view} has a selection — or it is up and may have to move or go away. The
     * buffer asks before queueing an update, because the triggers are every scroll event and caret move.
     */
    public static boolean updateNeeded(
            @Nullable MarkdownFormatBar bar, boolean enabled, org.fxmisc.richtext.@Nullable CodeArea view) {
        return view == null
                || (enabled && view.getSelection().getLength() > 0)
                || (bar != null && bar.node.isVisible());
    }

    /**
     * Keeps the bar away while a selection is still being dragged out with the mouse: it comes up on
     * release ({@code onRelease} asks for the update), not over the text the pointer is heading for.
     */
    public static void trackMouse(CodeArea view, Runnable onRelease) {
        view.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                view.getProperties().put(DRAGGING, Boolean.TRUE);
            }
        });
        view.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> {
            if (view.getProperties().remove(DRAGGING) != null) {
                onRelease.run();
            }
        });
    }

    /** Whether {@code view}'s selection calls for the bar: some text other than blanks, and not mid-drag. */
    public static boolean wanted(CodeArea view) {
        return view.getSelection().getLength() > 0
                && !view.getProperties().containsKey(DRAGGING)
                && !view.getSelectedText().isBlank();
    }

    /**
     * Where the bar's top edge goes for a caret line spanning {@code [top, bottom]} in a pane {@code paneH}
     * tall. The bar sits next to the caret on the side the selection is not on — {@code below} when the
     * selection runs upward from the caret — and takes the other side only when that one has no room, so it
     * covers the selected text only when there is nowhere else to be. Pure.
     */
    public static double placeY(double top, double bottom, double barH, double paneH, boolean below) {
        double above = top - barH - UiZoom.px(GAP);
        double under = bottom + UiZoom.px(GAP);
        boolean aboveFits = above >= 0;
        boolean underFits = under + barH <= paneH;
        if (below) {
            return underFits || !aboveFits ? under : above;
        }
        return aboveFits || !underFits ? above : under;
    }

    /** Shows the bar for {@code view}'s selection inside {@code pane}; false when the caret is not on screen. */
    public boolean showFor(CodeArea view, AnchorPane pane) {
        Bounds screen = view.getCaretBounds().orElse(null);
        Bounds local = screen == null ? null : pane.screenToLocal(screen);
        if (local == null) {
            node.setVisible(false);
            return false;
        }
        // Styled here only when it has just been put in this pane or shown again, not each time it follows the
        // selection or a scroll (PERF-10).
        boolean placedNow = node.getParent() != pane || !node.isVisible();
        if (node.getParent() != pane) {
            if (node.getParent() instanceof AnchorPane old) {
                old.getChildren().remove(node);
            }
            pane.getChildren().add(node);
        }
        sync();
        node.setVisible(true);
        if (placedNow) {
            node.applyCss();
        }
        double room = Math.max(UiZoom.px(60), pane.getWidth());
        double pref = node.prefWidth(-1);
        double w = Math.min(pref, room);
        double h = node.prefHeight(-1);
        // Clipped only when it does not fit: a clip also cuts off the bar's drop shadow.
        node.setClip(pref > room ? clip : null);
        var sel = view.getSelection();
        boolean oneLine = view.offsetToPosition(sel.getStart(), TwoDimensional.Bias.Forward)
                        .getMajor()
                == view.offsetToPosition(sel.getEnd(), TwoDimensional.Bias.Backward)
                        .getMajor();
        boolean below = !oneLine && view.getCaretPosition() >= sel.getEnd();
        double x = Math.max(0, Math.min(local.getMinX(), Math.max(0, pane.getWidth() - w)));
        node.resizeRelocate(x, placeY(local.getMinY(), local.getMaxY(), h, pane.getHeight(), below), w, h);
        node.toFront();
        return true;
    }

    /** Makes the controls say what the selection already is: lit marker buttons, the line's heading level. */
    private void sync() {
        // The lines of the selection and one either side, read once: the buttons and the Style value used to
        // copy the whole document once each, on every Shift+arrow and scroll pulse (PERF-08, Pauta 6.2.0).
        CodeArea a = buffer.getFocusedArea() != null ? buffer.getFocusedArea() : buffer.getArea();
        var sel = a.getSelection();
        int first = Math.max(
                0,
                a.offsetToPosition(sel.getStart(), TwoDimensional.Bias.Forward).getMajor() - 1);
        int last = Math.min(
                a.getParagraphs().size() - 1,
                a.offsetToPosition(sel.getEnd(), TwoDimensional.Bias.Forward).getMajor() + 1);
        int base = a.getAbsolutePosition(first, 0);
        String around = a.getText(first, 0, last, a.getParagraphLength(last));
        boolean typst = buffer.isTypst();
        toggles.forEach((b, marker) -> b.pseudoClassStateChanged(
                SELECTED,
                !typst && MarkdownInline.isMarked(around, sel.getStart() - base, sel.getEnd() - base, marker)));
        for (Node n : node.getChildren()) {
            if (n instanceof Button b && b.getProperties().get(HINT) instanceof String key) { // its own buttons only
                // one string again, so a screen reader hears the chord the tooltip shows
                String name = hint(tr(key), buffer.markdown().chord(commandFor(key, buffer.isTypst())));
                ControlNames.name(b, name);
            }
        }
        syncing = true;
        try {
            heading.setValue(
                    typst
                            ? buffer.markdown().headingLevel()
                            : MarkdownHeading.levelAt(around, a.getCaretPosition() - base));
        } finally {
            syncing = false;
        }
    }

    /** A tooltip naming the key binding of its command when the active keymap has one. Pure. */
    static String hint(String text, @Nullable String chord) {
        return chord == null ? text : text + "  ·  " + chord;
    }

    /** The command a button with tooltip {@code tooltipKey} runs: {@code markdown.bold}, or its Typst twin. Pure. */
    static String commandFor(String tooltipKey, boolean typst) {
        String name = tooltipKey.substring(tooltipKey.lastIndexOf('.') + 1);
        if (!typst) {
            return "markdown." + name;
        }
        return "typst."
                + switch (name) {
                    case "italic" -> "emph";
                    case "code" -> "raw";
                    default -> name;
                };
    }

    private Button toggle(Node icon, String tooltipKey, String marker) {
        Button b = button(icon, tooltipKey, () -> buffer.formatInline(marker));
        toggles.put(b, marker);
        return b;
    }

    private static Button button(Node icon, String tooltipKey, Runnable action) {
        Button b = new Button();
        b.setGraphic(icon);
        b.getStyleClass().addAll("flat", "md-fmt-btn");
        b.setFocusTraversable(false);
        String name = tr(tooltipKey); // icon-only: the tooltip text is its name (sync adds the command's chord)
        ControlNames.name(b, name);
        b.getProperties().put(HINT, tooltipKey);
        b.setOnAction(e -> action.run());
        return b;
    }

    private ComboBox<Integer> headingBox(EditorBuffer buffer) {
        ComboBox<Integer> box = new ComboBox<>(FXCollections.observableArrayList(0, 1, 2, 3, 4, 5, 6));
        box.getStyleClass().add("md-fmt-heading");
        box.setFocusTraversable(false);
        box.setPromptText(tr("markdown.heading.style"));
        box.setAccessibleText(tr("markdown.heading.style"));
        box.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer n) {
                if (n == null) {
                    return "";
                }
                return n == 0 ? tr("markdown.heading.normal") : tr("markdown.heading.h" + n);
            }

            @Override
            public @Nullable Integer fromString(String s) {
                return null;
            }
        });
        box.setOnAction(e -> {
            Integer v = box.getValue();
            if (v != null && !syncing) {
                buffer.setHeadingLevel(v);
            }
        });
        return box;
    }
}
