package com.editora.editor.markdown;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.regex.Pattern;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import com.editora.editor.MenuChords;
import com.editora.editor.PressableLabel;
import com.editora.i18n.Messages;
import com.editora.perf.OffFx;
import org.commonmark.ext.footnotes.FootnoteDefinition;
import org.commonmark.ext.footnotes.FootnoteReference;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.CustomNode;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.LinkReferenceDefinition;
import org.commonmark.node.SourceSpan;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * The rendered Markdown document of one buffer's live preview: its nodes, which source lines each top-level
 * block came from, and where each heading is.
 *
 * <p><b>Why it keeps the nodes.</b> The preview used to throw its whole node tree away 250 ms after every
 * keystroke and build, style and lay out a new one on the FX thread: ~0.5 s of frozen UI per pause in typing
 * for a 5,000-line document, seconds for 20,000. A keystroke changes one block. {@link #plan} (off the FX
 * thread) cuts the document into its top-level blocks and gives each a key — its exact source text — and
 * {@link #show} keeps every node whose key is unchanged, in place, and builds only the others. Nodes that
 * stay in the scene keep their CSS and layout, which was nine tenths of the cost.
 *
 * <p><b>Why it keeps the lines.</b> A scroll <em>fraction</em> means different places in the editor and in the
 * preview as soon as one tall image or code block sits above. With each block's source lines and its laid-out
 * position, a source line maps to a preview offset and back ({@link #yOfLine}, {@link #lineAtY}): the split
 * view's scroll sync, the position kept across a re-render and across a mode switch all go through that map,
 * and {@link #scrollToAnchor} finds a heading by its GitHub slug.
 *
 * <p><b>Only what is on screen is built.</b> The column ({@link BlockColumn}) is virtualized (PERF-08, Pauta
 * 6.2.0): every unit is an {@link Entry}, and a block is rendered when it comes within reach of the viewport, not
 * before. A 20,000-line document has a screenful of blocks in the scene, not thousands. What reads the whole
 * document reads the model instead: the scroll map sums the blocks' heights (measured, or estimated from their
 * lines) in O(log n); Find reads the text of a block that is not built from a rendering without pictures
 * ({@link MarkdownRenderer#renderTextOnly}); Copy of whole blocks copies their Markdown. Print and Export render
 * the whole document themselves ({@code MarkdownPrintLayout}), not through this class.
 */
public final class MarkdownPreview {

    private static final AtomicLong SURFACES = new AtomicLong();

    /**
     * This preview's Mermaid surface: a fence's key is this plus its source line, so a newer render of a fence
     * being typed in drops the one still queued for it.
     */
    private final String diagramSurface = "md-preview-" + SURFACES.incrementAndGet() + ":";

    /**
     * One top-level unit of a parsed document: a block, or a {@code <details>} with the blocks it folds. {@code
     * level} is a Markdown heading's level (1–6), 0 for any other block: what a folded section ends at.
     */
    record Unit(
            org.commonmark.node.Node first,
            org.commonmark.node.Node last,
            @Nullable String key,
            int startLine,
            int endLine,
            @Nullable String slug,
            List<String> refs,
            int level) {}

    /** A document cut into units, ready to {@link #show}. Built off the FX thread. {@code footnotes} is the
     *  number of each footnote label ({@link MarkdownRenderer#footnoteNumbers}). */
    public record Plan(
            List<Unit> units,
            @Nullable Path baseDir,
            Map<String, Integer> footnotes,
            String source,
            boolean remoteImages) {}

    /**
     * A unit of the document shown: built when it first comes within reach of the viewport. Its node is null
     * when not built, or when it shows nothing (a comment, a link definition).
     */
    final class Entry extends BlockColumn.Slot {
        final @Nullable String key;
        final int startLine;
        final int endLine;
        final @Nullable String slug;
        final List<String> refs;
        /** A heading's level, 0 for any other block. */
        final int level;

        private final Unit unit;
        private final MarkdownRenderer.RenderContext ctx;
        /** Find's reading of a block that is not built (it depends only on the key). */
        @Nullable
        List<PreviewFind.Run> runs;

        Entry(Unit unit, MarkdownRenderer.RenderContext ctx) {
            this.unit = unit;
            this.ctx = ctx;
            this.key = unit.key();
            this.startLine = unit.startLine();
            this.endLine = unit.endLine();
            this.slug = unit.slug();
            this.refs = unit.refs();
            this.level = unit.level();
        }

        @Nullable
        Node node() {
            return node;
        }

        /** Takes over what a block of the render before with the same key had built and measured. */
        void takeFrom(Entry before) {
            node = before.node;
            built = before.built;
            height = before.height;
            measuredAt = before.measuredAt;
            runs = before.runs;
        }

        @Override
        int lines() {
            return startLine < 0 ? 1 : endLine - startLine + 1;
        }

        @Override
        boolean likelyEmpty() {
            return unit.first() instanceof LinkReferenceDefinition
                    || (unit.first() instanceof HtmlBlock html
                            && unit.first() == unit.last()
                            && html.getLiteral().strip().startsWith("<!--")
                            && html.getLiteral().strip().endsWith("-->"));
        }

        @Override
        @Nullable
        Node build() {
            Node n = MarkdownRenderer.renderGroup(unit.first(), unit.last(), ctx);
            lastBuilt++;
            builtTotal++;
            if (n != null) {
                n.getProperties().put(BUILT_AT_LINE, startLine);
            }
            return n;
        }

        /** The text runs Find reads in this block, without building it when it is not built. */
        List<PreviewFind.Run> runs() {
            if (node != null) {
                return PreviewFind.runs(node);
            }
            if (built) {
                return List.of();
            }
            if (runs == null) {
                Node scratch = MarkdownRenderer.renderTextOnly(unit.first(), unit.last(), ctx);
                runs = scratch == null ? List.of() : PreviewFind.runs(scratch);
            }
            return runs;
        }
    }

    private final BlockColumn column = MarkdownRenderer.styleColumn(new BlockColumn());
    private final StackPane root = MarkdownRenderer.wrapColumn(column);
    private List<Entry> entries = List.of();
    /** The indices of the entries that came from source lines, in line order: the scroll map's blocks. */
    private int[] lined = new int[0];

    private String contextSignature = "";
    private Consumer<String> linkOpener = u -> {};
    private @Nullable ScrollPane pane;
    private int lastBuilt;
    private int lastReused;
    /** While positive (a {@code System.nanoTime} deadline), late layout — images arriving — re-anchors here. */
    private long anchorUntil;

    /**
     * The held line was set while the pane could not be scrolled yet (in no window, or not laid out: no viewport):
     * it is held until the pane's first layout, and {@link #anchorUntil} counts from then. Counted from the jump, a
     * first layout more than {@link #ANCHOR_HOLD_NANOS} later (a busy machine, a tab shown later) found the hold over
     * and the pane at the top, where it stayed.
     */
    private boolean anchorAwaitsLayout;

    /**
     * The held line is a heading the reader went to ({@link #scrollToAnchor}), not a render's place: while it is held
     * it stays at the top even when the pane is at its end. The jump is made before the blocks between are measured,
     * and a heading whose estimated place was past the end of the estimated document scrolled the pane to its end;
     * the rule that keeps a reader at the end there (Go to End) then kept it, and a re-render made the end the held
     * line, so the heading never came up (PreviewAnchorLinkFxTest in a full test run). Held as its block, not its
     * line: a render keeps the block at the top as it keeps the block on screen, so text typed above it moves the
     * line, not the view.
     */
    private @Nullable Entry jumpEntry;

    private double anchorLine = -1;

    /** For {@link #show}: keep on screen what is on screen (the block at the top stays at the top). */
    static final double KEEP_VIEW = -1;

    /** How long after a render late-arriving content (images, diagrams) keeps the anchored line in place. */
    private static final long ANCHOR_HOLD_NANOS = 1_500_000_000L;

    /** The thin bar beside the block that holds the editor's caret line (Split); unmanaged, so it moves
     *  nothing. */
    private final Region caretMarker = new Region();

    private @Nullable Node markedBlock;
    private int markedLine = -1;
    private IntConsumer jumpToSource = line -> {};

    /** Who puts the editor's caret on a source line when a block is double-clicked here. */
    public void onJumpToSource(IntConsumer jump) {
        this.jumpToSource = jump == null ? line -> {} : jump;
    }

    /**
     * Shows which block the editor's caret is in: a bar beside the block that came from source {@code line};
     * -1 removes it. Cheap enough for every change of line (a scan of the block list), and nothing is laid out
     * for it.
     */
    void markLine(int line) {
        markedLine = line;
        placeMarker();
    }

    /** The entry whose source lines hold {@code line}, or -1: a binary search, not a scan (PERF-08). */
    private int entryOfLine(int line) {
        int lo = 0;
        int hi = lined.length - 1;
        int found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (entries.get(lined[mid]).startLine <= line) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return found >= 0 && line <= entries.get(lined[found]).endLine ? lined[found] : -1;
    }

    private void placeMarker() {
        int at = markedLine < 0 ? -1 : entryOfLine(markedLine);
        markedBlock = at < 0 ? null : entries.get(at).node;
        Node block = markedBlock;
        boolean show = block != null && block.getParent() == column;
        caretMarker.setVisible(show);
        if (block != null && show) {
            Bounds b = block.getBoundsInParent();
            Bounds c = column.getBoundsInParent();
            caretMarker.resizeRelocate(
                    c.getMinX() + column.getInsets().getLeft() - 12, c.getMinY() + b.getMinY(), 3, b.getHeight());
        }
    }

    /** The source line a point of the document belongs to: the block under it, and how far down the block. */
    private int lineAt(Node target, double sceneY) {
        Node block = blockRootOf(target);
        Entry e = block == null ? null : entryOf(block);
        if (block != null && e != null && e.startLine >= 0) {
            Bounds b = block.localToScene(block.getBoundsInLocal());
            double frac = b.getHeight() <= 0 ? 0 : (sceneY - b.getMinY()) / b.getHeight();
            int lines = e.endLine - e.startLine + 1;
            return e.startLine + (int) Math.max(0, Math.min(lines - 1, Math.floor(frac * lines)));
        }
        return -1;
    }

    // --- the blocks, for selection and Find ------------------------------------------------------------

    /** The top-level block {@code node} is (in), built or on screen; null when it is not in a block. */
    @Nullable
    Node blockRootOf(@Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (BlockColumn.slotOf(n) != null) {
                return n;
            }
        }
        return null;
    }

    /** The entry of the current render whose node is {@code block}, or null. */
    private @Nullable Entry entryOf(Node block) {
        return BlockColumn.slotOf(block) instanceof Entry e
                        && e.index >= 0
                        && e.index < entries.size()
                        && entries.get(e.index) == e
                ? e
                : null;
    }

    /** The index of the block {@code node} is (in) in the document, or -1 when it is not of this render. */
    int blockIndexOf(@Nullable Node node) {
        Node block = blockRootOf(node);
        Entry e = block == null ? null : entryOf(block);
        return e == null ? -1 : e.index;
    }

    /** How many blocks the document has (built or not). */
    int blockCount() {
        return entries.size();
    }

    /** The node of block {@code i}, built now when it is not (not put in the scene); null when it shows nothing. */
    @Nullable
    Node blockNode(int i) {
        return column.node(i);
    }

    /** The node of block {@code i} when it is built, else null (nothing is built). */
    @Nullable
    Node builtNode(int i) {
        return entries.get(i).node;
    }

    /** The offset of block {@code i}'s top in the document (px), measured or estimated. */
    double blockTop(int i) {
        return top(i);
    }

    /** The block at offset {@code y} of the column (column coordinates); -1 when there is none. */
    int blockAtY(double y) {
        return column.indexAt(y);
    }

    /** The text runs of block {@code i} that Find reads. */
    List<PreviewFind.Run> runsOf(int i) {
        return entries.get(i).runs();
    }

    /** Keeps the blocks of these nodes in the scene wherever they are scrolled to (the ends of a selection). */
    void pinBlocks(@Nullable Node a, @Nullable Node b) {
        List<Entry> pins = new ArrayList<>(2);
        for (Node n : new Node[] {a, b}) {
            Node block = blockRootOf(n);
            Entry e = block == null ? null : entryOf(block);
            if (e != null && !pins.contains(e)) {
                pins.add(e);
            }
        }
        column.setPinned(pins);
    }

    /** Scrolls block {@code i} a third of the way down the pane and builds what is then on screen. */
    void revealBlock(int i) {
        unfoldAround(i); // a match Find goes to in a folded section shows it, as the editor's Find does
        if (pane != null && i >= 0 && i < entries.size()) {
            releaseAnchor();
            setScrollY(Math.max(0, top(i) - pane.getViewportBounds().getHeight() / 3));
            layoutNow();
        }
    }

    /** Lays out now what is waiting for the pulse, so the blocks now in view are built and measured. */
    void layoutNow() {
        if (pane != null && pane.getScene() != null) {
            pane.getScene().getRoot().layout();
        } else {
            column.fillNow();
        }
    }

    /** Shown instead of a blank pane when the document renders to nothing (an empty file, only comments). */
    private final Label emptyNote = new Label(Messages.tr("markdown.preview.empty"));

    public MarkdownPreview() {
        emptyNote.getStyleClass().add("md-preview-empty");
        emptyNote.setVisible(false);
        emptyNote.setManaged(false);
        emptyNote.setMouseTransparent(true);
        StackPane.setAlignment(emptyNote, Pos.TOP_CENTER);
        root.getChildren().add(emptyNote);
        caretMarker.getStyleClass().add("md-caret-marker");
        caretMarker.setManaged(false);
        caretMarker.setVisible(false);
        caretMarker.setMouseTransparent(true);
        root.getChildren().add(caretMarker);
        column.onBuilt(this::zoomed);
        column.onAttach(slot -> find.attached(slot.index));
        column.onReflow(this::reflow);
        column.afterLayout(() -> {
            placeMarker();
            placeToggles();
            if (selection.isActive()) {
                selection.invalidate(); // the highlight follows the text it is on
            }
        });
        // A double click puts the editor's caret on the line the block came from — where it is not on text
        // (there it selects the word), or with the shortcut key held anywhere. Not on a link, a task box or a
        // <details> summary: those have their own click.
        column.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getClickCount() != 2 || e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (!e.isShortcutDown() && selection.onText(e)) {
                return;
            }
            Node target = e.getPickResult() == null ? null : e.getPickResult().getIntersectedNode();
            for (Node n = target; n != null && n != column; n = n.getParent()) {
                if (n instanceof ButtonBase
                        || n.getOnMouseClicked() != null
                        || (n.hasProperties() && n.getProperties().containsKey(MarkdownRenderer.LINK_KEY))) {
                    return;
                }
            }
            int line = target == null ? -1 : lineAt(target, e.getSceneY());
            if (line >= 0) {
                jumpToSource.accept(line);
                e.consume();
            }
        });
        root.hoverProperty().addListener((o, was, now) -> placeToggles()); // the open sections' chevrons show
        root.heightProperty().addListener((o, was, now) -> {
            // The height changes in the middle of a layout pass: re-anchor once that pass is over.
            if (holdsAnchor() && !reanchorQueued) {
                reanchorQueued = true;
                Platform.runLater(() -> {
                    reanchorQueued = false;
                    if (holdsAnchor()) {
                        ScrollPane p = pane;
                        if (p != null && atEnd() && !holdsJump()) {
                            p.setVvalue(p.getVmax()); // at the end: the end, not the held line (see reflow)
                        } else {
                            setScrollY(yOfLine(anchorLine));
                        }
                    }
                });
            }
        });
    }

    private boolean reanchorQueued;
    private boolean reflowQueued;
    private double reflowShift;

    /**
     * Blocks just measured changed the height of the document: once the pane knows the new height, scrolls by
     * {@code shift} px from where the reader is so what is at the top stays there (a scroll pane keeps its
     * fraction, not its offset) — or to the held line after a render. Shifts add up until it runs, and it
     * starts from wherever the reader has scrolled meanwhile.
     *
     * <p>Where the reader was is kept in px, with whether that was the end: a pulse before this runs lays the pane
     * out with the new height first, and the pane keeps its offset in px, not its fraction. Read as a fraction then,
     * the reader looked scrolled away and short of the end, and a render's held line was kept instead of the end
     * (MarkdownPreviewFxTest on macOS CI: 0.776).
     */
    private void reflow(double shift) {
        ScrollPane at = pane;
        double y = scrollY();
        if (!(Math.abs(y - reflowAtY) <= STILL_PX)) {
            reflowShift = 0; // measured at another place: what was owed there is not owed here
            reflowAtEnd = false;
        }
        reflowAtEnd |= at != null && at.getVvalue() >= at.getVmax(); // or reached since it was first measured here
        reflowAtY = y;
        reflowShift += shift;
        if (reflowQueued) {
            return;
        }
        reflowQueued = true;
        Platform.runLater(() -> {
            ScrollPane p = pane;
            if (p == null || p.getContent() != root) {
                reflowQueued = false;
                return;
            }
            double from = scrollY(); // what the reader sees now, in px: the same before and after the pane's layout
            // Scrolled elsewhere since (a key, a command, the scroll sync): the shift was for the place left.
            boolean still = Math.abs(from - reflowAtY) <= STILL_PX;
            // At the end, the reader stays there: blocks in view measured taller would otherwise leave them just
            // short of it (a CI flake of goToEndStaysAtTheEndOnceTheBlocksThereAreMeasured: 0.99989).
            boolean atEnd = atEnd() && !holdsJump();
            double by = still ? reflowShift : 0;
            reflowQueued = false;
            reflowShift = 0;
            reflowAtY = Double.NaN;
            column.requestLayout();
            p.layout();
            if (atEnd) {
                p.setVvalue(p.getVmax()); // before a render's held line too: one taller block in view moved it off
            } else if (holdsAnchor()) {
                setScrollY(yOfLine(anchorLine));
            } else {
                setScrollY(Math.max(0, from + by));
            }
            layoutNow(); // the blocks now in view, built before the next frame is drawn
        });
    }

    /** The scroll position, in px, the pending {@link #reflow}'s shift was measured at; NaN when none is pending. */
    private double reflowAtY = Double.NaN;

    /** Whether the reader was at the end at {@link #reflowAtY}. */
    private boolean reflowAtEnd;

    /**
     * Whether the reader is at the end: the pane is, or it was when a {@link #reflow} still pending was measured and
     * nobody has scrolled since (the pane, laid out with the new height, kept its offset in px and so left the end).
     */
    private boolean atEnd() {
        ScrollPane p = pane;
        return p != null
                && (p.getVvalue() >= p.getVmax()
                        || (reflowQueued && reflowAtEnd && Math.abs(scrollY() - reflowAtY) <= STILL_PX));
    }

    /** How far, in px, the place a reflow was measured at may seem to move and still be the same place: rounding. */
    private static final double STILL_PX = 1.0;

    /** {@link #holdsAnchor} for a heading jumped to, which wins over staying at the end. */
    private boolean holdsJump() {
        return jumpEntry != null && holdsAnchor();
    }

    private boolean holdsAnchor() {
        return anchorLine >= 0
                && (anchorAwaitsLayout || System.nanoTime() < anchorUntil)
                && pane != null
                && pane.getContent() == root;
    }

    private final PreviewFind find = new PreviewFind(this);

    /** The search over this document's rendered text (the Find bar, while only the preview is showing). */
    public PreviewFind find() {
        return find;
    }

    private double zoom = 1.0;

    /** Sizes the document's images, formulas and diagrams for {@code zoom} (1 = 100%); text follows the font. */
    public void setZoom(double zoom) {
        if (Math.abs(zoom - this.zoom) > 1e-9) {
            this.zoom = zoom;
            for (Entry e : entries) {
                if (e.node != null) {
                    PreviewImageLoader.zoomAll(e.node, zoom); // on screen or kept: a block built later is zoomed then
                }
            }
        }
    }

    private @Nullable PreviewLightbox lightbox;

    /** A picture or a diagram was clicked: shows it enlarged over the window, until Esc or a click. */
    public void enlarge(@Nullable Node picture) {
        javafx.scene.image.Image image = PreviewLightbox.imageOf(picture);
        if (image == null || pane == null || pane.getScene() == null) {
            return; // not loaded (a placeholder, an error): nothing to enlarge
        }
        closeLightbox();
        lightbox = PreviewLightbox.show(pane, image);
    }

    /** The picture or diagram {@code node} is (in), when a click on it would open it enlarged; else null. */
    public static @Nullable Node enlargeableAt(@Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n.hasProperties() && n.getProperties().containsKey(MarkdownRenderer.ENLARGE_KEY)) {
                return n;
            }
        }
        return null;
    }

    /** The enlarged picture now showing, or null. */
    @Nullable
    PreviewLightbox lightbox() {
        return lightbox != null && lightbox.isShowing() ? lightbox : null;
    }

    private void closeLightbox() {
        if (lightbox != null) {
            lightbox.close();
            lightbox = null;
        }
    }

    // --- remote images, asked for first ------------------------------------------------------------------

    private boolean remoteGranted;
    private Runnable rerender = () -> {};
    private javafx.scene.layout.@Nullable HBox remoteBar;

    /** Who renders this document again when the reader allows its remote images. */
    public void onRerender(Runnable render) {
        this.rerender = render == null ? () -> {} : render;
    }

    /** Whether the reader allowed this document's remote images (policy "ask"), for this session. */
    boolean remoteGranted() {
        return remoteGranted;
    }

    /** Allows this document's remote images, or (a new document is shown here) forgets that it was. */
    void grantRemote(boolean granted) {
        if (remoteGranted != granted) {
            remoteGranted = granted;
            if (granted) {
                showRemoteBar(false);
                rerender.run();
            }
        }
    }

    /** The bar that says the document has remote images and offers to load them; null until first needed. */
    javafx.scene.layout.@Nullable HBox remoteBar() {
        return remoteBar != null && remoteBar.isVisible() ? remoteBar : null;
    }

    private void showRemoteBar(boolean show) {
        if (remoteBar == null) {
            if (!show) {
                return;
            }
            Label says = new Label(Messages.tr("markdown.remoteImages.blocked"));
            says.setWrapText(true);
            says.setMinWidth(0);
            HBox.setHgrow(says, Priority.ALWAYS);
            says.setMaxWidth(Double.MAX_VALUE);
            Button load = new Button(Messages.tr("markdown.remoteImages.load"));
            load.getStyleClass().add("small");
            load.setMinWidth(Region.USE_PREF_SIZE);
            load.setOnAction(e -> grantRemote(true));
            remoteBar = new HBox(10, says, load);
            MenuChords.offerButton(remoteBar, "markdown.loadRemoteImages", load);
            remoteBar.getStyleClass().add("md-remote-bar");
            remoteBar.setAlignment(Pos.CENTER_LEFT);
            remoteBar.setMaxHeight(Region.USE_PREF_SIZE);
            remoteBar.maxWidthProperty().bind(column.widthProperty());
            StackPane.setAlignment(remoteBar, Pos.TOP_CENTER);
            // The document starts below the bar instead of under it.
            remoteBar.heightProperty().addListener((o, was, now) -> padForRemoteBar());
            root.getChildren().add(remoteBar);
        }
        remoteBar.setVisible(show);
        remoteBar.setManaged(show);
        padForRemoteBar();
    }

    private void padForRemoteBar() {
        StackPane.setMargin(
                column,
                remoteBar != null && remoteBar.isVisible() ? new Insets(remoteBar.getHeight() + 6, 0, 0, 0) : null);
    }

    private final PreviewSelection selection = new PreviewSelection(this, column, root);
    private @Nullable String shownSource;
    private @Nullable Path shownBaseDir;

    /** The text selection of this document. */
    public PreviewSelection selection() {
        return selection;
    }

    /** The source line {@code sceneY} of the block {@code target} is in came from; -1 off the document. */
    public int sourceLineAt(@Nullable Node target, double sceneY) {
        return target == null ? -1 : lineAt(target, sceneY);
    }

    /** Goes to the source line of the block at a point (the context menu's "Go to Source Line"). */
    public boolean jumpToSourceAt(@Nullable Node target, double sceneY) {
        int line = sourceLineAt(target, sceneY);
        if (line >= 0) {
            jumpToSource.accept(line);
        }
        return line >= 0;
    }

    /** The source lines {@code {from, to}} of the blocks {@code first}…{@code last} of the document (indices of
     *  blocks, built or not), or null when one of them did not come from source lines. */
    private int @Nullable [] sourceLinesOf(int first, int last) {
        if (shownSource == null || first < 0 || last >= entries.size()) {
            return null;
        }
        int from = entries.get(first).startLine;
        int to = entries.get(last).endLine;
        return from < 0 || to < from ? null : new int[] {from, to};
    }

    /** The name the Copy's work is heard by, on its own thread: the source's lines, its plain text, its HTML. */
    public static final String COPY_SITE = "preview-copy-html";

    /**
     * Puts the selection on the clipboard, as plain text and as HTML: of the Markdown itself when the selection
     * is whole blocks (or everything), else read off the selected nodes. False when nothing is selected.
     *
     * <p>The Markdown's lines are cut out, its plain text and its HTML rendered and its local images read
     * (embedded) off the FX thread (PERF-01, Pauta 6.2.0); the clipboard is filled when that is done.
     */
    public boolean copySelection() {
        if (!selection.isActive()) {
            return false;
        }
        String source = shownSource;
        boolean all = selection.isAll() && source != null;
        int[] lines = null;
        String picked = null;
        if (!all) {
            picked = selection.text();
            int[] whole = selection.wholeBlocks();
            lines = whole == null ? null : sourceLinesOf(whole[0], whole[1]);
        }
        if (!all && (lines == null || source == null)) {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(picked);
            cc.putHtml(PreviewSelectionHtml.of(selection.parts()));
            Clipboard.getSystemClipboard().setContent(cc);
            return true;
        }
        String whole = Objects.requireNonNull(source); // all, or lines found in it: shown
        int[] range = lines;
        String nodesText = picked;
        boolean math = MathImages.isEnabled();
        Path base = shownBaseDir;
        record Copied(String text, @Nullable String html) {}
        OffFx.then(
                COPY_SITE,
                () -> {
                    String markdown;
                    String text;
                    if (range == null) {
                        markdown = whole;
                        text = MarkdownRenderer.plainText(whole);
                    } else {
                        String[] split = whole.split("\\R", -1);
                        markdown = String.join(
                                "\n",
                                Arrays.copyOfRange(
                                        split, Math.min(split.length, range[0]), Math.min(split.length, range[1] + 1)));
                        text = nodesText == null ? "" : nodesText;
                    }
                    return new Copied(text, MarkdownClipboardHtml.toHtmlIn(markdown, math, base));
                },
                answer -> {
                    Copied copied = answer.value();
                    if (copied == null) {
                        return;
                    }
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString(copied.text());
                    if (copied.html() != null) {
                        cc.putHtml(copied.html());
                    }
                    Clipboard.getSystemClipboard().setContent(cc);
                });
        return true;
    }

    /** The column of rendered blocks. */
    public Parent column() {
        return column;
    }

    /** How far below the top of the document {@code node} (somewhere inside a block) is, in px. */
    double offsetOf(Node node) {
        double y = 0;
        for (Node n = node; n != null && n != root; n = n.getParent()) {
            y += n.getBoundsInParent().getMinY();
        }
        return y;
    }

    /** Scrolls so that {@code node} is in view, a third of the way down the pane. */
    void reveal(Node node) {
        if (pane != null) {
            releaseAnchor();
            setScrollY(Math.max(0, offsetOf(node) - pane.getViewportBounds().getHeight() / 3));
        }
    }

    /** The node that is the scroll pane's content while this document is showing. Stable across renders. */
    Node root() {
        return root;
    }

    /** Whether this document is what {@code pane} currently shows. */
    public boolean isShowing() {
        return pane != null && pane.getContent() == root && !entries.isEmpty();
    }

    /** Counts the renders shown; observable, so whoever waits for a render need not poll. */
    private final ReadOnlyIntegerWrapper shows = new ReadOnlyIntegerWrapper();

    ReadOnlyIntegerProperty showsProperty() {
        return shows.getReadOnlyProperty();
    }

    /** Blocks built by the last {@link #show}, and blocks it kept from the render before. */
    int lastBuilt() {
        return lastBuilt;
    }

    int lastReused() {
        return lastReused;
    }

    private long builtTotal;

    /** Every block built since this preview was created — a render that reuses everything adds nothing. */
    long builtTotal() {
        return builtTotal;
    }

    /** Binds the scroll pane this document scrolls in; a gesture of the user's ends any anchoring. */
    public void attach(ScrollPane scrollPane) {
        this.pane = scrollPane;
        column.attach(scrollPane);
        selection.attach(scrollPane);
        scrollPane.addEventFilter(ScrollEvent.ANY, e -> releaseAnchor());
        scrollPane.addEventFilter(KeyEvent.KEY_PRESSED, e -> releaseAnchor());
        scrollPane.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> releaseAnchor());
        scrollPane.viewportBoundsProperty().addListener((obs, was, now) -> viewportResized(was, now));
    }

    /**
     * The pane's viewport changed height (the window resized, a bar came or went, the pane got its size). A scroll
     * pane keeps its fraction, which moved the reader's place by a share of the change (eight lines for a window
     * 250 px shorter, halfway down): the top stays where it was, or at the line held after a render or a jump.
     */
    private void viewportResized(Bounds was, Bounds now) {
        ScrollPane p = pane;
        if (p == null || p.getContent() != root || was.getHeight() == now.getHeight()) {
            return;
        }
        if (anchorAwaitsLayout && now.getHeight() > 0) {
            anchorAwaitsLayout = false;
            anchorUntil = System.nanoTime() + ANCHOR_HOLD_NANOS; // held from the first layout that can scroll
        }
        if (holdsAnchor()) {
            setScrollY(yOfLine(anchorLine));
            return;
        }
        double range = p.getVmax() - p.getVmin();
        double scrolledBefore = root.getLayoutBounds().getHeight() - was.getHeight();
        if (range > 0 && scrolledBefore > 0) {
            setScrollY(scrolledBefore * (p.getVvalue() - p.getVmin()) / range);
        }
    }

    private void showEmptyNote(boolean empty) {
        emptyNote.setVisible(empty);
        emptyNote.setManaged(empty);
    }

    /**
     * Scrolls to the top or ({@code end}) the end of the document and keeps it there. The blocks at the end are
     * built and measured only when they come into view, and their measured heights differ from the estimates:
     * left to the next pulse, the reflow kept the block at the top in place and so left the reader short of the
     * end (Go to End read 94 % down). Here they are measured first, and nothing measured on the way is owed.
     */
    public void scrollToEnd(boolean end) {
        ScrollPane p = pane;
        if (p == null) {
            return;
        }
        releaseAnchor(); // the reader moves now: a render's held line no longer pulls back
        for (int i = 0; i < 2; i++) {
            p.setVvalue(end ? p.getVmax() : p.getVmin());
            layoutNow();
        }
        p.setVvalue(end ? p.getVmax() : p.getVmin());
        reflowShift = 0;
        reflowAtY = Double.NaN; // a reflow still queued starts from the end, not from where it was measured
    }

    /** Stops holding the last render's line in place: something else now decides where the document is. */
    public void releaseAnchor() {
        anchorUntil = 0;
        anchorAwaitsLayout = false;
        jumpEntry = null;
    }

    /** Whether the pane has been laid out in a window, so a scroll position set now is where it shows. */
    private boolean laidOut() {
        ScrollPane p = pane;
        return p != null
                && p.getScene() != null
                && p.getSkin() != null
                && p.getViewportBounds().getHeight() > 0;
    }

    /** Forgets every node (the preview was closed, or what it showed is no longer this document). */
    public void clear() {
        selection.clear();
        find.clear();
        entries = List.of();
        lined = new int[0];
        levels = new int[0];
        column.setSlots(entries);
        contextSignature = "";
        releaseAnchor();
    }

    // --- planning (pure, off the FX thread) -----------------------------------------------------

    /** An {@code <img … src="http…">} of the HTML subset. */
    private static final Pattern REMOTE_IMG =
            Pattern.compile("<img\\b[^>]*\\bsrc\\s*=\\s*[\"']?\\s*https?://", Pattern.CASE_INSENSITIVE);

    /** Whether the document names an {@code http(s)} image — Markdown's or the HTML subset's. Pure. */
    static boolean namesRemoteImage(org.commonmark.node.Node ast) {
        boolean[] found = new boolean[1];
        ast.accept(new AbstractVisitor() {
            @Override
            public void visit(org.commonmark.node.Image image) {
                found[0] |= PreviewImageLoader.isRemote(image.getDestination());
            }

            @Override
            public void visit(HtmlInline html) {
                found[0] |= REMOTE_IMG.matcher(html.getLiteral()).find();
            }

            @Override
            public void visit(HtmlBlock html) {
                found[0] |= REMOTE_IMG.matcher(html.getLiteral()).find();
            }
        });
        return found[0];
    }

    /** Parses {@code markdown} and cuts it into keyed units. Pure CPU plus a {@code stat} per local image. */
    public static Plan plan(String markdown, @Nullable Path baseDir) {
        return plan(markdown, baseDir, null);
    }

    /**
     * As {@link #plan(String, Path)}, its formulas rasterized here for the glyph theme the preview will show
     * ({@code glyphsDark} null: the app's), so the FX thread finds them drawn (PERF-01, Pauta 6.2.0).
     */
    public static Plan plan(String markdown, @Nullable Path baseDir, @Nullable Boolean glyphsDark) {
        String md = markdown == null ? "" : markdown;
        if (baseDir != null && md.contains("[[") && MarkdownRenderer.wikiLinks()) {
            // The blocks are built on the FX thread, where the resolver only answers what it already knows.
            WikiLinkTargets.prepare(baseDir);
        }
        org.commonmark.node.Node ast = MarkdownRenderer.parseForRender(md);
        MarkdownRenderer.warmMath(ast, glyphsDark);
        String definitions = definitions(ast);
        // The anchors the table of contents and the link opener use: one numbering for all three.
        Map<Heading, String> slugs = MarkdownDocInfo.headingAnchors(ast);
        Map<String, Integer> footnotes = MarkdownRenderer.footnoteNumbers(ast);
        String definitionsAndNotes = definitions + '\u0003' + footnotes;
        Set<String> referred = new HashSet<>();
        List<Unit> units = new ArrayList<>();
        for (org.commonmark.node.Node n = ast.getFirstChild(); n != null; ) {
            org.commonmark.node.Node last = MarkdownRenderer.groupEnd(n, false);
            SourceSpan from = firstSpan(n);
            SourceSpan to = lastSpan(last);
            String key = null;
            int start = -1;
            int end = -1;
            if (from != null && to != null && to.getInputIndex() + to.getLength() <= md.length()) {
                start = from.getLineIndex();
                end = Math.max(start, to.getLineIndex());
                String text = md.substring(from.getInputIndex(), to.getInputIndex() + to.getLength());
                key = n.getClass().getSimpleName()
                        + '\u0000'
                        + text
                        + dependencies(n, last, text, definitionsAndNotes, baseDir);
            }
            String slug = n instanceof Heading h ? slugs.get(h) : null;
            if (n instanceof FootnoteDefinition def) {
                slug = MarkdownRenderer.footnoteAnchor(def.getLabel()); // where a reference to it scrolls to
            }
            int level = n instanceof Heading h ? h.getLevel() : 0;
            units.add(new Unit(n, last, key, start, end, slug, firstReferences(n, last, referred), level));
            n = last.getNext();
        }
        return new Plan(units, baseDir, footnotes, md, namesRemoteImage(ast));
    }

    private static @Nullable SourceSpan firstSpan(org.commonmark.node.Node n) {
        List<SourceSpan> spans = n.getSourceSpans();
        return spans.isEmpty() ? null : spans.get(0);
    }

    private static @Nullable SourceSpan lastSpan(org.commonmark.node.Node n) {
        List<SourceSpan> spans = n.getSourceSpans();
        return spans.isEmpty() ? null : spans.get(spans.size() - 1);
    }

    /**
     * What a unit's rendering depends on besides its own text: the document's link and footnote definitions
     * when it could use one (it contains a {@code [}), and the current content of the local image files it
     * shows — so an image exported again is a changed block.
     */
    private static String dependencies(
            org.commonmark.node.Node first,
            org.commonmark.node.Node last,
            String text,
            String definitions,
            @Nullable Path baseDir) {
        StringBuilder sb = new StringBuilder();
        if (text.indexOf('[') >= 0) {
            sb.append('\u0000').append(definitions);
        }
        if (text.indexOf("![") >= 0 || text.contains("<img") || text.contains("<IMG")) {
            for (String dest : imageDestinations(first, last)) {
                String url = MarkdownRenderer.resolveUrl(dest, baseDir);
                sb.append('\u0000').append(PreviewImageLoader.fileStamp(url));
            }
        }
        return sb.toString();
    }

    /**
     * The back-anchors ({@link MarkdownRenderer#footnoteBackAnchor}) of the footnotes this unit is the first to
     * refer to — where a definition's "back" link scrolls. {@code referred} collects the labels seen so far.
     */
    private static List<String> firstReferences(
            org.commonmark.node.Node first, org.commonmark.node.Node last, Set<String> referred) {
        List<String> out = new ArrayList<>();
        AbstractVisitor v = new AbstractVisitor() {
            @Override
            public void visit(CustomNode node) {
                if (node instanceof FootnoteReference ref
                        && referred.add(MarkdownRenderer.footnoteKey(ref.getLabel()))) {
                    out.add(MarkdownRenderer.footnoteBackAnchor(ref.getLabel()));
                }
                visitChildren(node);
            }
        };
        for (org.commonmark.node.Node n = first; n != null; n = n.getNext()) {
            n.accept(v);
            if (n == last) {
                break;
            }
        }
        return out.isEmpty() ? List.of() : out;
    }

    /** The destinations of every image in the siblings {@code first}…{@code last}, Markdown and HTML. */
    static List<String> imageDestinations(org.commonmark.node.Node first, org.commonmark.node.Node last) {
        List<String> out = new ArrayList<>();
        AbstractVisitor v = new AbstractVisitor() {
            @Override
            public void visit(Image image) {
                out.add(image.getDestination());
                visitChildren(image);
            }

            @Override
            public void visit(HtmlBlock html) {
                html(html.getLiteral());
            }

            @Override
            public void visit(HtmlInline html) {
                html(html.getLiteral());
            }

            private void html(String literal) {
                for (MarkdownHtml.Token t : MarkdownHtml.tokens(literal)) {
                    if (t instanceof MarkdownHtml.Tag tag && tag.name().equals("img") && tag.attr("src") != null) {
                        out.add(tag.attr("src"));
                    }
                }
            }
        };
        for (org.commonmark.node.Node n = first; n != null; n = n.getNext()) {
            n.accept(v);
            if (n == last) {
                break;
            }
        }
        return out;
    }

    /** Every link reference definition of the document, as one string: a change re-renders their users. */
    private static String definitions(org.commonmark.node.Node ast) {
        StringBuilder sb = new StringBuilder();
        ast.accept(new AbstractVisitor() {
            @Override
            public void visit(LinkReferenceDefinition d) {
                sb.append(d.getLabel())
                        .append('\u0001')
                        .append(d.getDestination())
                        .append('\u0001');
                sb.append(d.getTitle()).append('\u0002');
            }
        });
        return sb.toString();
    }

    /**
     * How many leading and trailing keys two renders have in common: {@code {prefix, suffix}}, never
     * overlapping. A null key matches nothing. Pure; unit-tested.
     */
    static int[] commonEnds(List<String> now, List<String> before) {
        int n = now.size();
        int m = before.size();
        int prefix = 0;
        while (prefix < n
                && prefix < m
                && now.get(prefix) != null
                && now.get(prefix).equals(before.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < n - prefix
                && suffix < m - prefix
                && now.get(n - 1 - suffix) != null
                && now.get(n - 1 - suffix).equals(before.get(m - 1 - suffix))) {
            suffix++;
        }
        return new int[] {prefix, suffix};
    }

    // --- showing (FX thread) ---------------------------------------------------------------------

    /** Whether diagrams render (off for an encrypted file: mmdc reads its source from a temporary file). */
    private boolean diagrams = true;

    public void setDiagrams(boolean on) {
        diagrams = on;
    }

    /**
     * Shows {@code plan} in the attached pane. A unit whose key is unchanged keeps the node it had; the others are
     * built when they come within reach of the viewport (the column is virtualized). {@code dark} is the
     * preview's own theme, or null to follow the app. {@code requested} is the source line to bring to the top
     * afterwards (fractional), or {@link #KEEP_VIEW}.
     */
    public void show(Plan plan, Consumer<String> onLinkClick, @Nullable Boolean dark, double requested) {
        this.linkOpener = onLinkClick == null ? u -> {} : onLinkClick;
        // A heading jumped to stays at the top through a render that keeps the view, as the block on screen would.
        boolean keepJump = requested < 0 && holdsJump() && isShowing();
        // A line held for a pane not laid out yet stays: what is "on screen" there is not what will show.
        double line = requested < 0 && !keepJump && anchorAwaitsLayout && anchorLine >= 0 ? anchorLine : requested;
        this.shownSource = plan.source();
        this.shownBaseDir = plan.baseDir();
        // What is at the top now, as a unit: text typed above it renumbers its lines but does not replace it.
        Entry topEntry = null;
        double topOffset = 0;
        double keptY = 0;
        // At the end, a re-render that keeps the place keeps the end: through a source line it came back a pixel
        // short on macOS (0.999976), so Go to End did not stay at the end once the settled edit's render landed.
        boolean atEnd = line < 0 && !keepJump && isShowing() && atEnd();
        if (keepJump) {
            keptY = scrollY();
            topEntry = jumpEntry;
        } else if (line < 0 && isShowing()) {
            double y = scrollY();
            keptY = y;
            int i = column.indexAt(y - column.getBoundsInParent().getMinY());
            if (i >= 0) {
                topEntry = entries.get(i);
                topOffset = y - top(i);
            }
        }
        String signature = dark + "|" + MathImages.epoch() + "|" + MermaidImages.epoch() + "|"
                + MermaidImages.isEnabled() + diagrams + "|" + PreviewImageLoader.remotePolicy() + remoteGranted + "|"
                + plan.baseDir() + "|"
                + PreviewPrefs.signature() + "|" + MarkdownRenderer.wikiLinks() + "|" + WikiLinkTargets.epoch();
        column.setMaxWidth(PreviewPrefs.contentWidth());
        List<Entry> before = entries;
        if (!signature.equals(contextSignature)) {
            before = List.of(); // a theme, a tool or the folder changed: every node is out of date
            contextSignature = signature;
        }
        MarkdownRenderer.RenderContext ctx = MarkdownRenderer.previewContext(
                plan.baseDir(),
                this::follow,
                dark,
                plan.footnotes(),
                new MarkdownRenderer.Live(
                        this::taskClicked, this::enlarge, PreviewPrefs.hideFrontMatter(), remoteGranted, diagrams),
                fenceLine -> diagramSurface + fenceLine);
        showRemoteBar(plan.remoteImages()
                && !remoteGranted
                && PreviewImageLoader.remotePolicy() == PreviewImageLoader.RemotePolicy.ASK);
        List<Unit> units = plan.units();
        int[] ends = commonEnds(
                units.stream().map(Unit::key).toList(),
                before.stream().map(e -> e.key).toList());
        int prefix = ends[0];
        int suffix = ends[1];
        int n = units.size();
        int m = before.size();
        Map<String, ArrayDeque<Entry>> pool = new HashMap<>();
        for (int i = prefix; i < m - suffix; i++) {
            Entry e = before.get(i);
            if (e.key != null) {
                pool.computeIfAbsent(e.key, k -> new ArrayDeque<>()).add(e);
            }
        }
        Map<Entry, Entry> moved = new IdentityHashMap<>();
        List<Entry> now = new ArrayList<>(n);
        int reused = 0;
        int linedCount = 0;
        for (int i = 0; i < n; i++) {
            Unit u = units.get(i);
            Entry kept = null;
            if (i < prefix) {
                kept = before.get(i);
            } else if (i >= n - suffix) {
                kept = before.get(m - (n - i));
            } else if (u.key() != null) {
                ArrayDeque<Entry> same = pool.get(u.key());
                kept = same == null ? null : same.poll(); // a block that moved keeps its node too
            }
            Entry e = new Entry(u, ctx);
            if (kept != null) {
                e.takeFrom(kept);
                moved.put(kept, e);
                if (e.built) {
                    reused++;
                }
            }
            if (u.startLine() >= 0) {
                linedCount++;
            }
            now.add(e);
        }
        int[] lines = new int[linedCount];
        for (int i = 0, k = 0; i < n; i++) {
            if (now.get(i).startLine >= 0) {
                lines[k++] = i;
            }
        }
        markHidden(now); // before the column sums the heights: a folded section takes none
        entries = now;
        lined = lines;
        lastBuilt = 0;
        lastReused = reused;
        column.setSlots(now); // the blocks of the old render that are not kept leave the scene here
        // The heading jumped to is held on as its new block; a line asked for, or the heading edited, ends the jump.
        jumpEntry = requested < 0 && jumpEntry != null ? moved.get(jumpEntry) : null;

        if (pane == null) {
            find.reapply();
            shows.set(shows.get() + 1);
            return;
        }
        boolean placedNow = pane.getContent() != root;
        if (placedNow) {
            double v = pane.getVvalue();
            pane.setContent(root);
            if (line < 0) {
                ScrollPane scrolled = pane;
                Platform.runLater(() -> scrolled.setVvalue(v)); // new content: same place
            }
            root.applyCss(); // only the column's own style: its blocks are styled one by one as they enter
        }
        Entry keepEntry = topEntry == null ? null : moved.get(topEntry);
        // Scrolled into the space above the first block (the column's top padding): that is a place no source line
        // names, so it is kept as it is. Through a line it became line 0, the very top, and a re-render undid a
        // first ↓ from the start of the document (PreviewOnlyFxTest on CI).
        boolean aboveFirstBlock = line < 0 && keepEntry != null && topOffset < 0;
        boolean anchored = line >= 0 || (keepEntry != null && !aboveFirstBlock);
        if (anchored) {
            anchorLine = line >= 0 || keepEntry == null ? line : lineAtY(top(keepEntry.index) + topOffset);
            anchorUntil = System.nanoTime() + ANCHOR_HOLD_NANOS;
            // First to the place, with nothing built (the pane learns the new height), then build what is there:
            // not a screenful at the old place on the way.
            column.holdBuild(true);
            layoutNow();
            column.holdBuild(false);
            setScrollY(yOfLine(anchorLine));
        }
        layoutNow(); // builds what the viewport shows, and only that
        if (anchored) {
            setScrollY(yOfLine(anchorLine)); // measured now: the line is exact
            layoutNow();
            anchorAwaitsLayout = !laidOut();
        } else if (aboveFirstBlock) {
            setScrollY(keptY); // nothing above the first block is re-measured: the same offset is the same place
            layoutNow();
        }
        if (atEnd && pane != null) {
            pane.setVvalue(pane.getVmax());
            layoutNow(); // the blocks now at the end, built before the frame
        }
        find.reapply(); // rebuilt blocks lost their marks
        showEmptyNote(allEmpty());
        selection.revalidate();
        placeMarker(); // the caret's block may be a new node, or on other lines
        shows.set(shows.get() + 1);
    }

    /** Whether the document shows nothing at all (only comments and definitions, or no text). */
    private boolean allEmpty() {
        for (Entry e : entries) {
            if (e.built ? e.node != null : !e.likelyEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** A block just built, with its images sized for the current zoom. */
    private @Nullable Node zoomed(@Nullable Node node) {
        if (node != null && zoom != 1.0) {
            PreviewImageLoader.zoomAll(node, zoom);
        }
        return node;
    }

    private IntPredicate taskToggle = line -> false;

    /** Who toggles the task item on a source line when its box is ticked here; false = the source refused. */
    public void onTaskToggle(IntPredicate toggle) {
        this.taskToggle = toggle == null ? line -> false : toggle;
    }

    /**
     * A task box was ticked. It was built for a source line, but its block may have moved since without being
     * rebuilt (text typed above it): the line is its block's line now, plus how far into the block the item
     * was when the block was built.
     */
    private boolean taskClicked(CheckBox box) {
        if (!(box.getProperties().get(MarkdownRenderer.TASK_LINE) instanceof Integer builtLine)) {
            return false;
        }
        Node block = blockRootOf(box);
        Entry e = block == null ? null : entryOf(block);
        if (block != null && e != null && e.startLine >= 0) {
            Object builtAt = block.getProperties().get(BUILT_AT_LINE);
            int offset = builtLine - (builtAt instanceof Integer start ? start : e.startLine);
            return taskToggle.test(e.startLine + offset);
        }
        return false;
    }

    /** Node property of a top-level block: the source line it started at when it was built. */
    private static final String BUILT_AT_LINE = "editora.md.builtAtLine";

    /**
     * Ticks or unticks the task item on {@code line} of {@code area}: one character replaced, so one undo
     * step. False when that line is not a task item (the text has changed since the preview was rendered).
     */
    public static boolean toggleTask(CodeArea area, int line) {
        if (line < 0 || line >= area.getParagraphs().size()) {
            return false;
        }
        String text = area.getParagraph(line).getText();
        int at = MarkdownRenderer.taskBoxOffset(text);
        if (at < 0) {
            return false;
        }
        area.replaceText(line, at, line, at + 1, text.charAt(at) == ' ' ? "x" : " ");
        return true;
    }

    /** A click on a rendered link: a {@code #slug} of this document scrolls to it, anything else is opened. */
    private void follow(String destination) {
        if (destination != null && destination.startsWith("#") && scrollToAnchor(destination.substring(1))) {
            return;
        }
        linkOpener.accept(destination);
    }

    /**
     * Scrolls the heading whose GitHub-style slug is {@code slug} (as {@code MarkdownToc} writes them; a
     * leading {@code #}, case and {@code %XX} escapes are tolerated) to the top. False when there is none.
     */
    public boolean scrollToAnchor(String slug) {
        if (slug == null) {
            return false;
        }
        String want = MarkdownRenderer.localPath(slug.startsWith("#") ? slug.substring(1) : slug)
                .toLowerCase(Locale.ROOT);
        for (Entry e : entries) {
            if (!(e.built && e.node == null) && (want.equals(e.slug) || e.refs.contains(want))) {
                unfoldAround(e.index); // a link to a heading in a folded section opens it
                // Held there for a moment, as a render's line is: a pane still taking its size (a file just opened
                // at the heading, a bar coming up) would otherwise keep its fraction and move the heading off.
                anchorLine = e.startLine;
                anchorUntil = e.startLine >= 0 ? System.nanoTime() + ANCHOR_HOLD_NANOS : 0;
                jumpEntry = e.startLine >= 0 ? e : null;
                setScrollY(top(e.index));
                layoutNow(); // built and measured: the blocks above it may have moved it
                setScrollY(top(e.index));
                anchorAwaitsLayout = e.startLine >= 0 && !laidOut(); // then held until it can be
                return true;
            }
        }
        return false;
    }

    /** The slugs of the rendered headings, in document order. */
    List<String> anchors() {
        List<String> out = new ArrayList<>();
        for (Entry e : entries) {
            if (e.slug != null) {
                out.add(e.slug);
            }
        }
        return out;
    }

    // --- folded sections --------------------------------------------------------------------------

    private final PreviewFolds folds = new PreviewFolds();

    /** Each block's heading level (0: not a heading), in document order: what {@link PreviewFolds} reads. */
    private int[] levels = new int[0];

    /** The chevrons beside the foldable headings in the scene: unmanaged, over the column, reused pass to pass. */
    private final List<Label> toggles = new ArrayList<>();

    /** A chevron's property: the {@link Entry} of the heading it folds. */
    private static final String TOGGLE_ENTRY = "editora.md.foldEntry";

    /** A chevron's property: whether it was last drawn folded (its text and accessible text are set on a change). */
    private static final String TOGGLE_STATE = "editora.md.foldState";

    private static final PseudoClass FOLDED = PseudoClass.getPseudoClass("folded");

    /** A chevron's box (px), and how far left of the column's text it sits: in its padding, clear of the caret
     *  marker (12 px left of the text). */
    private static final double TOGGLE_SIZE = 18;

    private static final double TOGGLE_GAP = 40;

    /** The chevron is centred on at most this much of the heading's top (its first line, not a wrapped whole). */
    private static final double TOGGLE_LINE = 40;

    /** Told after the reader folds or unfolds a section here (not after {@link #mirrorFolds}). */
    private Runnable foldsChanged = () -> {};

    /** While true, a change of the folds is the other view's, mirrored: {@link #foldsChanged} is not told. */
    private boolean quietFolds;

    /** Who is told when the reader folds or unfolds a section here: the editor mirrors it in Split. */
    public void onFoldsChanged(Runnable listener) {
        this.foldsChanged = listener == null ? () -> {} : listener;
    }

    /** What {@link #headingFolds} says of each heading: its source line, whether it is folded, and (asked only
     *  when needed: it walks the section) the last source line of its section. */
    public interface HeadingFold {
        void accept(int line, boolean folded, IntSupplier sectionEnd);
    }

    /**
     * Tells {@code each} about every heading that has a section to fold and is not itself inside a folded one (its
     * fold is not the reader's to see), in document order.
     */
    public void headingFolds(HeadingFold each) {
        for (Entry e : entries) {
            if (e.level > 0 && e.startLine >= 0 && !e.hidden && isFoldable(e.index)) {
                int i = e.index;
                each.accept(e.startLine, isFolded(i), () -> sectionEnd(i));
            }
        }
    }

    /** The last source line of heading block {@code i}'s section. */
    private int sectionEnd(int i) {
        int end = entries.get(i).endLine;
        for (int j = i + 1; j < entries.size() && !(levels[j] > 0 && levels[j] <= levels[i]); j++) {
            end = Math.max(end, entries.get(j).endLine);
        }
        return end;
    }

    /**
     * Folds exactly the headings whose source line {@code collapsedAt} says is folded (the editor's folds, in
     * Split), and unfolds the others; {@link #onFoldsChanged} is not told. True when anything changed.
     */
    public boolean mirrorFolds(IntPredicate collapsedAt) {
        quietFolds = true;
        try {
            return changeFolds(() -> {
                boolean any = false;
                for (Entry e : entries) {
                    if (e.level > 0 && e.startLine >= 0 && e.slug != null && isFoldable(e.index)) {
                        any |= folds.set(e.slug, collapsedAt.test(e.startLine));
                    }
                }
                return any;
            });
        } finally {
            quietFolds = false;
        }
    }

    /** Whether the last render shown is of exactly {@code source}: its blocks' lines are that text's lines. */
    public boolean shows(String source) {
        return source.equals(shownSource);
    }

    /** Sets each entry's {@link Entry#hidden} from the folds, and remembers the blocks' levels. O(n). */
    private void markHidden(List<Entry> list) {
        int n = list.size();
        int[] lv = new int[n];
        @Nullable String[] slugs = new String[n];
        for (int i = 0; i < n; i++) {
            lv[i] = list.get(i).level;
            slugs[i] = list.get(i).slug;
        }
        boolean[] hidden = folds.hidden(lv, slugs);
        for (int i = 0; i < n; i++) {
            list.get(i).hidden = hidden[i];
        }
        levels = lv;
    }

    /** The heading whose section {@code target} is in (or is), or -1: none, or not a block of this render. */
    int sectionAt(@Nullable Node target) {
        return PreviewFolds.sectionOf(levels, blockIndexOf(target));
    }

    /** Whether block {@code i} is in a folded section (it takes no space and is not in the scene). */
    boolean isHidden(int i) {
        return i >= 0 && i < entries.size() && entries.get(i).hidden;
    }

    /** Whether block {@code i} is a folded heading. */
    boolean isFolded(int i) {
        return i >= 0 && i < entries.size() && entries.get(i).level > 0 && folds.isFolded(entries.get(i).slug);
    }

    /** Whether block {@code i} is a heading with a section to fold. */
    boolean isFoldable(int i) {
        return PreviewFolds.foldable(levels, i) && entries.get(i).slug != null;
    }

    /** Whether the document has a heading with a section to fold. O(n), for a menu's showing. */
    boolean hasFoldable() {
        for (int i = 0; i < entries.size(); i++) {
            if (isFoldable(i)) {
                return true;
            }
        }
        return false;
    }

    /** Folds ({@code fold}) or unfolds the section of heading block {@code i}; true when that changed anything. */
    boolean setFolded(int i, boolean fold) {
        if (i < 0 || i >= entries.size() || (fold && !isFoldable(i))) {
            return false;
        }
        String slug = entries.get(i).slug;
        return changeFolds(() -> folds.set(slug, fold));
    }

    /** Folds every heading that has a section to fold; true when one was open. */
    public boolean foldAll() {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            String slug = entries.get(i).slug;
            if (slug != null && isFoldable(i)) {
                all.add(slug);
            }
        }
        return changeFolds(() -> folds.foldAll(all));
    }

    /** Unfolds every section; true when one was folded. */
    public boolean unfoldAll() {
        return changeFolds(folds::unfoldAll);
    }

    /**
     * Folds ({@code fold} true), unfolds (false) or toggles (null) the section the reader is in: the one the block
     * at the top of the view belongs to. Folding a section already folded folds the one around it, as the
     * editor's Fold does. True when something changed.
     */
    public boolean foldHere(@Nullable Boolean fold) {
        int at = entries.isEmpty()
                ? -1
                : column.indexAt(
                        Math.max(0, scrollY() - column.getBoundsInParent().getMinY()));
        int heading = PreviewFolds.sectionOf(levels, at);
        if (heading < 0) {
            return false;
        }
        if (!Boolean.TRUE.equals(fold) && isFolded(heading)) {
            return setFolded(heading, false);
        }
        if (Boolean.FALSE.equals(fold)) {
            return false;
        }
        if (isFoldable(heading) && !isFolded(heading)) {
            return setFolded(heading, true);
        }
        for (int outer : PreviewFolds.enclosing(levels, heading)) {
            if (isFoldable(outer) && !isFolded(outer)) {
                return setFolded(outer, true);
            }
        }
        return false;
    }

    /** Unfolds the sections that hide block {@code i}; true when one did. */
    private boolean unfoldAround(int i) {
        if (!isHidden(i)) {
            return false;
        }
        int[] around = PreviewFolds.enclosing(levels, i);
        return changeFolds(() -> {
            boolean any = false;
            for (int j : around) {
                any |= folds.set(entries.get(j).slug, false);
            }
            return any;
        });
    }

    /**
     * Applies a change of the folds: the hidden blocks are marked again, and the block at the top of the view stays
     * there (a scroll pane keeps its fraction, which would move it by a share of the change in height) — or, when
     * it is now hidden, the heading that folded it comes to the top.
     */
    private boolean changeFolds(BooleanSupplier change) {
        boolean showing = isShowing();
        double y = scrollY();
        int at = showing
                ? column.indexAt(Math.max(0, y - column.getBoundsInParent().getMinY()))
                : -1;
        double offset = at >= 0 ? y - top(at) : 0;
        if (!change.getAsBoolean()) {
            return false;
        }
        markHidden(entries);
        column.hiddenChanged();
        if (!quietFolds) {
            foldsChanged.run();
        }
        if (showing && pane != null) {
            releaseAnchor(); // the reader moves the document now: a render's held line no longer pulls back
            int keep = at;
            while (keep > 0 && entries.get(keep).hidden) {
                keep--;
            }
            double to = keep < 0 ? y : keep == at ? top(keep) + offset : top(keep);
            // First the pane learns the new height with nothing built, then what is at the place is built.
            column.holdBuild(true);
            layoutNow();
            column.holdBuild(false);
            setScrollY(to);
            layoutNow();
        }
        return true;
    }

    /** Puts a chevron beside each foldable heading in the scene; open ones show while the pointer is over the
     *  document, folded ones always. Runs after every layout pass: a walk of the blocks in the scene, no more. */
    private void placeToggles() {
        int k = 0;
        boolean hover = root.isHover();
        Bounds c = column.getBoundsInParent();
        double x = c.getMinX() + column.getInsets().getLeft() - TOGGLE_GAP;
        for (Node child : column.getChildren()) {
            if (!(BlockColumn.slotOf(child) instanceof Entry e)
                    || e.index < 0
                    || e.index >= entries.size()
                    || entries.get(e.index) != e
                    || !isFoldable(e.index)) {
                continue;
            }
            boolean folded = folds.isFolded(e.slug);
            Label t = k < toggles.size() ? toggles.get(k) : newToggle();
            k++;
            t.getProperties().put(TOGGLE_ENTRY, e);
            if (!(t.getProperties().get(TOGGLE_STATE) instanceof Boolean was) || was != folded) {
                t.getProperties().put(TOGGLE_STATE, folded);
                t.setText(folded ? "\u25B8" : "\u25BE"); // ▸ / ▾, as the editor's fold gutter
                t.setAccessibleText(
                        Messages.tr(folded ? "markdown.preview.unfoldSection" : "markdown.preview.foldSection"));
                t.pseudoClassStateChanged(FOLDED, folded);
            }
            Bounds b = child.getBoundsInParent();
            double padTop = 0;
            double text = b.getHeight();
            if (child instanceof Region r) { // the heading's text, not the rule below it
                Insets in = r.getInsets();
                padTop = in.getTop();
                text = Math.max(0, text - in.getTop() - in.getBottom());
            }
            double line = Math.min(text, TOGGLE_LINE);
            t.resizeRelocate(
                    x, c.getMinY() + b.getMinY() + padTop + (line - TOGGLE_SIZE) / 2, TOGGLE_SIZE, TOGGLE_SIZE);
            t.setVisible(folded || hover);
        }
        for (int i = k; i < toggles.size(); i++) {
            Label t = toggles.get(i);
            t.setVisible(false);
            t.getProperties().remove(TOGGLE_ENTRY); // no render's entries kept alive by a chevron not in use
        }
    }

    private Label newToggle() {
        PressableLabel t = new PressableLabel(() -> {}, false); // the keyboard has the fold commands
        t.setAction(() -> {
            if (t.getProperties().get(TOGGLE_ENTRY) instanceof Entry e
                    && e.index >= 0
                    && e.index < entries.size()
                    && entries.get(e.index) == e) {
                setFolded(e.index, !folds.isFolded(e.slug));
            }
        });
        t.getStyleClass().add("md-fold-toggle");
        t.setManaged(false);
        t.setAlignment(Pos.CENTER);
        t.setCursor(Cursor.HAND);
        toggles.add(t);
        root.getChildren().add(t);
        return t;
    }

    /** The chevrons in use (tests). */
    List<Label> toggles() {
        List<Label> out = new ArrayList<>();
        for (Label t : toggles) {
            if (t.getProperties().containsKey(TOGGLE_ENTRY)) {
                out.add(t);
            }
        }
        return out;
    }

    // --- line ⇄ offset map -------------------------------------------------------------------------

    /** The offset of block {@code i}'s top in the document (px from the top of the content). */
    private double top(int i) {
        return column.getBoundsInParent().getMinY() + column.topOf(i);
    }

    private double bottom(int i) {
        return top(i) + column.heightOf(i);
    }

    /**
     * The offset in the document (px from its top) at which source {@code line} is rendered: as the pure
     * {@link #yOfLine(double, double[], double[], double[], double[])}, with a binary search over the blocks
     * that have lines instead of arrays of them all (it runs on every scroll of a split view).
     */
    double yOfLine(double line) {
        int n = lined.length;
        if (n == 0 || line <= 0) {
            return 0;
        }
        int lo = 0;
        int hi = n - 1;
        int k = -1; // the last block that starts at or before the line
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (entries.get(lined[mid]).startLine <= line) {
                k = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        if (k < 0) {
            double start = entries.get(lined[0]).startLine;
            return top(lined[0]) * line / start;
        }
        Entry e = entries.get(lined[k]);
        double after = e.endLine + 1;
        double top = top(lined[k]);
        double bottom = bottom(lined[k]);
        if (line < after) {
            return top + (bottom - top) * (line - e.startLine) / (after - e.startLine);
        }
        if (k + 1 == n) {
            return bottom;
        }
        double nextStart = entries.get(lined[k + 1]).startLine;
        return bottom + (top(lined[k + 1]) - bottom) * (line - after) / (nextStart - after);
    }

    /** The source line rendered at offset {@code y} of the document: the inverse of {@link #yOfLine(double)}. */
    double lineAtY(double y) {
        int n = lined.length;
        if (n == 0) {
            return 0;
        }
        Entry firstEntry = entries.get(lined[0]);
        double top0 = top(lined[0]);
        if (y <= top0) {
            return top0 <= 0 ? firstEntry.startLine : firstEntry.startLine * Math.max(0, y) / top0;
        }
        int lo = 0;
        int hi = n - 1;
        int i = n; // the first block whose bottom is below y
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (y < bottom(lined[mid])) {
                i = mid;
                hi = mid - 1;
            } else {
                lo = mid + 1;
            }
        }
        if (i == n) {
            return entries.get(lined[n - 1]).endLine + 1;
        }
        Entry e = entries.get(lined[i]);
        double top = top(lined[i]);
        double bottom = bottom(lined[i]);
        if (y >= top || i == 0) {
            double after = e.endLine + 1;
            return e.startLine + (after - e.startLine) * (y - top) / Math.max(1e-9, bottom - top);
        }
        Entry prev = entries.get(lined[i - 1]);
        double after = prev.endLine + 1;
        double prevBottom = bottom(lined[i - 1]);
        return after + (e.startLine - after) * (y - prevBottom) / Math.max(1e-9, top - prevBottom);
    }

    /**
     * Maps a (fractional) source line to an offset, given each block's first and last line and its top and
     * bottom edge, in document order. Inside a block the offset moves in proportion; in the blank lines
     * between two blocks it moves across the gap between them. Pure; unit-tested.
     */
    static double yOfLine(double line, double[] start, double[] end, double[] top, double[] bottom) {
        int n = start.length;
        if (n == 0) {
            return 0;
        }
        if (line <= 0) {
            return 0;
        }
        if (line <= start[0]) {
            return top[0] * line / start[0];
        }
        for (int i = 0; i < n; i++) {
            double after = end[i] + 1; // the line after the block's last
            if (line < after) {
                return top[i] + (bottom[i] - top[i]) * (line - start[i]) / (after - start[i]);
            }
            if (i + 1 == n) {
                return bottom[i];
            }
            if (line < start[i + 1]) {
                return bottom[i] + (top[i + 1] - bottom[i]) * (line - after) / (start[i + 1] - after);
            }
        }
        return bottom[n - 1];
    }

    /** The inverse of {@link #yOfLine(double, double[], double[], double[], double[])}. Pure; unit-tested. */
    static double lineAtY(double y, double[] start, double[] end, double[] top, double[] bottom) {
        int n = start.length;
        if (n == 0) {
            return 0;
        }
        if (y <= top[0]) {
            return top[0] <= 0 ? start[0] : start[0] * Math.max(0, y) / top[0];
        }
        for (int i = 0; i < n; i++) {
            double after = end[i] + 1;
            if (y < bottom[i]) {
                return start[i] + (after - start[i]) * (y - top[i]) / Math.max(1e-9, bottom[i] - top[i]);
            }
            if (i + 1 == n) {
                return after;
            }
            if (y < top[i + 1]) {
                return after + (start[i + 1] - after) * (y - bottom[i]) / Math.max(1e-9, top[i + 1] - bottom[i]);
            }
        }
        return end[n - 1] + 1;
    }

    // --- scrolling ---------------------------------------------------------------------------------

    private double scrollable() {
        return pane == null
                ? 0
                : root.getLayoutBounds().getHeight() - pane.getViewportBounds().getHeight();
    }

    /** How far the document is scrolled, in px from its top. */
    double scrollY() {
        ScrollPane p = pane;
        if (p == null) {
            return 0;
        }
        double range = p.getVmax() - p.getVmin();
        return range <= 0 ? 0 : Math.max(0, scrollable()) * (p.getVvalue() - p.getVmin()) / range;
    }

    /** Scrolls so that offset {@code y} of the document is at the top of the pane (as far as it goes). */
    void setScrollY(double y) {
        if (pane == null) {
            return;
        }
        double scrollable = scrollable();
        double frac = scrollable <= 0 ? 0 : Math.max(0, Math.min(1, y / scrollable));
        pane.setVvalue(pane.getVmin() + frac * (pane.getVmax() - pane.getVmin()));
    }

    /** The source line at the top of the pane. */
    double topLine() {
        return lineAtY(scrollY());
    }
}
