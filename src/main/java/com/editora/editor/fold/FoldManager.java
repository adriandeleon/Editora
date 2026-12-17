package com.editora.editor.fold;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;

import com.editora.editor.ControlNames;
import com.editora.editor.DocumentText;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressablePane;
import com.editora.editor.git.BlameInfo;
import com.editora.fold.FoldRegions;
import com.editora.fold.FoldRegions.Region;
import com.editora.perf.OffFx;
import com.editora.text.LanguageRegistry;
import org.fxmisc.richtext.CharacterHit;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.TwoDimensional;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;

/**
 * Computes foldable regions for a {@link CodeArea}, drives folding/unfolding, and supplies the gutter
 * graphic factory that draws line numbers alongside IntelliJ-style fold chevrons
 * ({@code &#9662;} expanded / {@code &#9656;} collapsed).
 *
 * <p>Folding is delegated to {@code CodeArea}'s public fold API, which collapses paragraphs by tagging
 * their paragraph style with {@code "collapse"} (hidden via {@code visibility: collapse} in RichTextFX's
 * built-in stylesheet). Regions are recomputed on a debounced text change.
 */
public final class FoldManager {

    private final CodeArea area;
    private IntSupplier caretLine;
    private Supplier<CodeArea> secondView = () -> null;
    /** Full-text source, taken in O(1) on the FX thread and read off it; EditorBuffer supplies its per-version
     *  shared snapshot. */
    private final Supplier<DocumentText> textSnapshot;

    private List<Region> regions = List.of();
    /** Server-supplied regions ({@code textDocument/foldingRange}, #738); null while none have arrived, in
     *  which case {@link #recompute()} falls back to the {@link FoldRegions} heuristic. */
    private @Nullable List<Region> serverRegions;

    private Map<Integer, Region> byStart = Map.of();
    private String language = "plaintext";
    /** Languages whose file is usually one top-level type, kept open by Fold All. */
    private static final Set<String> TYPE_BODY_LANGUAGES = Set.of("java", "kotlin", "scala", "groovy", "csharp");
    /** Supersedes debounced background detections when the text/language/region sources change again. */
    private long recomputeGeneration;
    /** The generation the last scan (synchronous or in flight) was made for; a debounced pass for it is redundant. */
    private long detectedGeneration = -1;

    /** The generation whose scan last answered (see {@link #scansSettledForTest}). */
    private long landedGeneration = -1;
    /** Max number of lines shown in a collapsed region's hover preview. */
    private static final int PREVIEW_LINES = 40;
    /** Minimum digit width the line-number gutter pads to, so a file of fewer than 10 lines still reserves
     *  2-digit width — adding the 10th line then doesn't widen the gutter and shift the text rightward. */
    private static final int MIN_LINE_DIGITS = 2;
    /** Fixed width of the gutter's bookmark-marker column, reserved on every row so the gutter (and
     *  thus each line's text indentation) keeps a constant width whether or not the line is bookmarked. */
    private static final double BOOKMARK_SLOT_WIDTH = 12;
    /** Width of the Git change-bar column, reserved on every row while change tracking is on so toggling
     *  a bar never shifts the text indentation (mirrors the bookmark slot). */
    private static final double CHANGE_SLOT_WIDTH = 3;
    /** Width of a marked row's bar as the mouse sees it (it paints wider on hover). */
    private static final double CHANGE_HIT_WIDTH = 8;
    /** Width of the coverage column, reserved on every row while a coverage report speaks of the file. */
    private static final double COVERAGE_SLOT_WIDTH = 4;
    /** Width of the Run column, reserved on every row only while this is a compact source file. Snug
     *  around the (narrow) play glyph so it doesn't leave dead space next to the line number. */
    private static final double RUN_SLOT_WIDTH = 13;
    /** Width of the plugin-mark column (plugin API level 2), reserved on every row while a plugin marks a line. */
    private static final double PLUGIN_MARK_SLOT_WIDTH = 13;
    /** Width of the breakpoint column (leftmost), reserved on every row only while debugging is enabled.
     *  Clicking anywhere in this strip toggles a breakpoint (IntelliJ-style), so it never collides with
     *  the gutter's bookmark-toggle click. */
    private static final double BREAKPOINT_SLOT_WIDTH = 14;
    /** Material "circle" — the filled red breakpoint dot. */
    static final String BREAKPOINT_GLYPH_PATH = "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2z";
    /** A diamond — a logpoint (it logs, never stops), told apart by shape as well as colour. */
    static final String LOGPOINT_GLYPH_PATH = "M12 1.5L22.5 12L12 22.5L1.5 12z";
    /** Two bars over the dot — a conditional breakpoint ("="), as VS Code marks one. */
    static final String CONDITION_MARK_PATH = "M7 8.5h10v2.4H7zM7 13.1h10v2.4H7z";
    /** A "λ" over a breakpoint dot that also (or only) stops inside lambdas of its line. */
    static final String LAMBDA_MARK_PATH = "M8 6h2.6L17.2 18h-2.6zM11.3 10.4l1.4 2.4L9.8 18H7.2z";
    /** An arrow into the dot of a method breakpoint: it stops on entering the method (Eclipse's entry mark). */
    static final String METHOD_MARK_PATH = "M5.5 10.6h6.6V7.4l5.9 4.6-5.9 4.6v-3.2H5.5z";
    /** An eye over the dot of a field watchpoint: it watches the field (IntelliJ's watchpoint eye). */
    static final String FIELD_MARK_PATH =
            "M12 7.6c-3 0-5.4 1.9-6.6 4.4 1.2 2.5 3.6 4.4 6.6 4.4s5.4-1.9 6.6-4.4C17.4 9.5 15 7.6 12 7.6z"
                    + "M12 14.3a2.3 2.3 0 1 1 0-4.6 2.3 2.3 0 0 1 0 4.6z";
    /** A "1" over the dot of a temporary breakpoint (removed once hit), in the dot's 24-unit box. */
    static final String TEMPORARY_MARK_PATH = "M10.6 6.5h2.8v11h-2.8zM8.4 8.6l2.2-2.1v2.9l-2.2 1.2z";
    /** A ring over the dot of a recording breakpoint: it records the stop and the program goes on (a lens). */
    static final String RECORDING_MARK_PATH =
            "M12 6.6a5.4 5.4 0 1 0 0 10.8 5.4 5.4 0 1 0 0-10.8zM12 9.4a2.6 2.6 0 1 1 0 5.2 2.6 2.6 0 0 1 0-5.2z";
    /** An hourglass over the dot of a triggered breakpoint: it waits until another breakpoint is hit. */
    static final String TRIGGERED_MARK_PATH = "M7.5 6h9v2.2L13.4 12l3.1 3.8V18h-9v-2.2l3.1-3.8-3.1-3.8z";
    /** The execution-point arrow drawn in the breakpoint strip of the line the debugger is stopped on. */
    static final String EXEC_ARROW_PATH = "M3 7.5h9V3l9.5 9-9.5 9v-4.5H3z";
    /** Material "play_arrow" triangle, shared by the gutter Run glyph and the right-click Run menu item. */
    static final String RUN_GLYPH_PATH = "M8 5v14l11-7z";

    /** Style class of a {@code .http} request's glyph while it runs: a ■ (stop) instead of the ▶. */
    public static final String HTTP_RUNNING_CLASS = "http-running-marker";

    static final String STOP_GLYPH_PATH = "M7 7h10v10H7z";

    /** Notified after a user-driven fold/unfold so callers can persist the new state. */
    private Runnable onFoldStateChanged = () -> {};
    /** Notified after regions are recomputed (e.g. on text or language change). */
    private Runnable onRegionsChanged = () -> {};
    /** Suppresses change notifications while we programmatically restore saved folds. */
    private boolean restoring;

    /** Saved collapsed header lines waiting for those regions, kept in step with edits; null when none. */
    private @Nullable List<Integer> pendingCollapsed;

    /** Whether a line carries a bookmark (drawn as a gutter marker); default none. */
    private IntPredicate isBookmarked = i -> false;
    /** The lightbulb's style class on a line ({@code fix} or {@code assist}), or null for none. */
    private IntFunction<@Nullable String> bulbClass = i -> null;

    private IntConsumer onBulb = i -> {};
    private Supplier<String> bulbTooltip = () -> "";

    /** Whether this is a compact source file (reserve the Run slot on every row while true). */
    private BooleanSupplier runEnabled = () -> false;
    /** Whether a line draws the clickable green Run glyph (a single {@code main}, or each .http request). */
    private IntPredicate isRunLine = i -> false;
    /** Invoked with the clicked line when the user clicks a gutter Run glyph. */
    private IntConsumer onRun = i -> {};
    /** An extra style class for a line's Run glyph (e.g. {@code test-run-marker}), or {@code null}. */
    private IntFunction<String> runExtraClass = i -> null;
    /** Hover text for a line's Run glyph (e.g. "Run test method foo"), or {@code null} for no tooltip. */
    private IntFunction<String> runTooltip = i -> null;

    /** Whether debugging is enabled for this buffer (reserve the leftmost breakpoint slot on every row). */
    private BooleanSupplier breakpointsEnabled = () -> false;
    /** Whether a line carries a breakpoint (draws the red dot there). */
    private IntPredicate isBreakpoint = i -> false;
    /** Extra CSS class for a line's breakpoint glyph (e.g. {@code conditional}/{@code logpoint}/disabled),
     *  or {@code null} for a plain breakpoint. */
    private IntFunction<String> breakpointClass = i -> null;
    /** Hover text for a line's breakpoint glyph (what a live debug session says about it), or {@code null}. */
    private IntFunction<String> breakpointTooltip = i -> null;
    /** Invoked when the user clicks the breakpoint strip on a line (toggles the breakpoint). */
    private IntConsumer onBreakpointToggle = i -> {};
    /** Invoked when the user Shift+clicks the breakpoint strip on a line (adds or edits a logpoint there). */
    private IntConsumer onBreakpointShiftClick = i -> onBreakpointToggle.accept(i);
    /** Whether the debugger is stopped on a line (draws the execution arrow in its breakpoint strip). */
    private IntPredicate isExecutionLine = i -> false;
    /** A right-click on a line's breakpoint glyph. */
    private BiConsumer<Integer, ContextMenuEvent> onBreakpointMenu = (i, e) -> {};
    /** While the debugger is paused: whether hovering a line's number offers Run to Here (IntelliJ's gutter arrow). */
    private IntPredicate runToHereAt = i -> false;
    /** A click on a line's Run to Here arrow: the line, and whether Shift was down (ignore breakpoints on the way). */
    private BiConsumer<Integer, Boolean> onRunToHere = (i, force) -> {};
    /** The Run to Here arrow's hover text for a line. */
    private IntFunction<String> runToHereTooltip = i -> "";
    /** The one tooltip the hovered line number's Run to Here arrow shows (only one line is hovered at a time). */
    private @Nullable Tooltip runToHereTip;

    /** Whether Git change tracking is active for this buffer (reserve the change-bar slot). */
    private BooleanSupplier changeBarsEnabled = () -> false;
    /** CSS style class for a line's Git change bar (e.g. {@code git-added}), or {@code null} for none. */
    private IntFunction<String> changeClass = i -> null;
    /** Hunk text (unified diff) for a line's change bar hover tooltip, or {@code null} for none. */
    private IntFunction<String> changeTooltip = i -> null;
    /** A line's change bar was clicked. */
    private IntConsumer onChangeClick = i -> {};
    /** Whether the buffer has agent changes not reviewed yet (reserve the agent slot). */
    private BooleanSupplier agentEnabled = () -> false;
    /** CSS style class for a line's agent mark ({@code agent-change}, {@code agent-change-deleted}) or {@code null}. */
    private IntFunction<String> agentClass = i -> null;
    /** The agent mark's tooltip, or {@code null}. */
    private IntFunction<String> agentTooltip = i -> null;
    /** A line's agent mark was clicked. */
    private IntConsumer onAgentClick = i -> {};
    /** Whether a plugin's decorator marks a line of this buffer (reserve the plugin-mark slot). */
    private BooleanSupplier pluginMarksEnabled = () -> false;
    /** A line's plugin mark, or {@code null}. */
    private IntFunction<@Nullable GutterGlyph> pluginMarkAt = i -> null;
    /** A line's clickable plugin mark was clicked. */
    private IntConsumer onPluginMarkClick = i -> {};
    /** Whether a coverage report speaks of this file (reserve the coverage slot). */
    private BooleanSupplier coverageEnabled = () -> false;
    /** CSS style class for a line's coverage mark (e.g. {@code coverage-missed}), or {@code null} for none. */
    private IntFunction<String> coverageClass = i -> null;
    /** The coverage mark's tooltip, or {@code null}. */
    private IntFunction<String> coverageTooltip = i -> null;
    /** Whether the report is older than the file: the marks are drawn faded. */
    private BooleanSupplier coverageStale = () -> false;

    /** Whether the IntelliJ-style blame "Annotate" column is shown (reserve the leftmost annotation slot). */
    private BooleanSupplier blameEnabled = () -> false;
    /** Per-line blame annotation (author/date/tooltip/heatmap bg/hash), or {@code null} for an empty row. */
    private IntFunction<BlameInfo> blameInfo = i -> null;
    /** Fixed pixel width of the annotation column (computed once from the widest annotation), so the
     *  line numbers stay aligned regardless of which row is built. */
    private DoubleSupplier blameColumnWidth = () -> 0;
    /** Invoked when the user clicks a line's blame annotation (shows that line's commit). */
    private IntConsumer onBlameClick = i -> {};

    /** Digit width the gutter line numbers were last padded to; re-pad visible rows when it changes. */
    private int lastLineDigits = 1;

    /** Shared hover preview of a collapsed line's hidden content; reused across all lines, and built on the
     *  first hover over a collapsed header (a Tooltip is a popup window with a scene of its own). */
    private @Nullable Tooltip linePreview;
    /** The inline colours {@link #setPreviewColors} chose, applied to the preview when it is built. */
    private String previewStyle = "";
    /** Paragraph whose preview is currently showing, or -1 when hidden. */
    private int previewPar = -1;
    /** Current preview foreground, also exposed as a looked-up color to plain styled-text runs. */
    private Color previewForeground = Color.gray(0.2); // until the editor theme sets it: a neutral ink

    /**
     * A split shows the document in two views, each with its own caret. The "at caret" commands then mean the
     * caret of the view the user is in ({@code focused}); left alone it is the primary view's. A fold is made
     * through the primary view, so RichTextFX moves only that view's caret off a line it hides: the
     * {@code second} view's (null while there is none) is put on the fold's header here.
     */
    public void setSplitViews(Supplier<CodeArea> focused, Supplier<CodeArea> second) {
        this.caretLine = () -> focused.get().getCurrentParagraph();
        this.secondView = second;
        this.focusedView = focused;
    }

    /** The view whose caret the lightbulb follows: only its gutter draws the bulb. */
    private @Nullable Supplier<CodeArea> focusedView;

    private void foldStateChanged() {
        CodeArea view = secondView.get();
        int line = view == null ? -1 : view.getCurrentParagraph();
        if (line > 0 && view.isFolded(line)) {
            while (line > 0 && view.isFolded(line)) {
                line--;
            }
            view.moveTo(line, view.getParagraphLength(line));
        }
        onFoldStateChanged.run();
        for (Runnable listener : foldStateListeners) {
            listener.run();
        }
    }

    /** Also told when a fold opens or closes, besides {@link #setOnFoldStateChanged}'s one callback. */
    private final List<Runnable> foldStateListeners = new ArrayList<>();

    /**
     * Adds {@code listener}, told whenever a region is folded or unfolded (as {@link #setOnFoldStateChanged}'s
     * callback is, which the window keeps for saving the folds): the Markdown preview mirrors them in Split.
     */
    public void addFoldStateListener(Runnable listener) {
        foldStateListeners.add(listener);
    }

    public FoldManager(CodeArea area) {
        this(area, () -> DocumentText.of(area));
    }

    /** How long after the last edit the regions are detected again. */
    public static final Duration SETTLE = Duration.ofMillis(250);

    /** This manager's own settle timer, until an owner's settled-edit dispatcher takes over. */
    private Subscription settleTimer;

    /**
     * Drops this manager's own settle timer: the owner calls {@link #editsSettled} {@link #SETTLE} after the last
     * edit from the one timer it runs for every such milestone (an editor buffer's settled-edit dispatcher).
     */
    public void settleExternally() {
        settleTimer.unsubscribe();
    }

    /** The edits have settled for {@link #SETTLE}: detects the regions again when they may have changed. */
    public void editsSettled() {
        // A load's own insertion settles here too; its restore already scanned (or is scanning) this very
        // generation, so the pass would only repeat that detection. Any edit since bumps the generation.
        settles++;
        if (heuristicEnabled && recomputeGeneration != detectedGeneration) {
            settleDetections++;
            recomputeAsync();
        }
    }

    public FoldManager(CodeArea area, Supplier<DocumentText> textSnapshot) {
        this.area = area;
        this.caretLine = area::getCurrentParagraph;
        this.textSnapshot = textSnapshot;
        settleTimer = area.multiPlainChanges().successionEnds(SETTLE).subscribe(ignore -> editsSettled());
        // Manual regions are anchored to nothing, so they shift through every edit immediately (the
        // BookmarkManager pattern) — the debounced recompute above re-detects, it cannot re-anchor.
        // The empty-list early-out keeps this a single field check per keystroke for every buffer
        // without manual folds, i.e. almost all of them.
        area.plainTextChanges().subscribe(ch -> {
            recomputeGeneration++;
            editCount++;
            noteEditNearFold(ch.getPosition(), ch.getInserted(), ch.getRemoved());
            if (manualRegions.isEmpty() && pendingCollapsed == null) {
                return;
            }
            int startLine = area.offsetToPosition(ch.getPosition(), TwoDimensional.Bias.Forward)
                    .getMajor();
            int removedLines = ManualFolds.lineBreaks(ch.getRemoved());
            int insertedLines = ManualFolds.lineBreaks(ch.getInserted());
            manualRegions = ManualFolds.shift(manualRegions, startLine, removedLines, insertedLines);
            if (pendingCollapsed != null) {
                // The detection this edit just superseded is redone on the settle; its headers moved meanwhile.
                pendingCollapsed = ManualFolds.shiftLines(pendingCollapsed, startLine, removedLines, insertedLines);
            }
        });
        installHoverPreview();
    }

    /** How many 250 ms settles have run and started a detection, and detections started and answered (tests). */
    private int settles;

    private int settleDetections;

    private int detectionsStarted;

    private int detectionsAnswered;

    /**
     * TEST SEAM — {@code {settles run, detections they started, detections started off the FX thread, detections
     * answered}}, read on the FX thread: a test waits for a settle and for the detections to land instead of for a
     * fixed time, then checks what they did.
     */
    public int[] settlesForTest() {
        return new int[] {settles, settleDetections, detectionsStarted, detectionsAnswered};
    }

    /** User-defined fold ranges with no syntactic basis (see {@link ManualFolds}); merged into
     *  {@link #regions} by {@link #recompute}. */
    private List<Region> manualRegions = List.of();

    /** False for large-file mode: manual/server folds still work, but no whole-document heuristic scan runs. */
    private boolean heuristicEnabled = true;

    public void setHeuristicEnabled(boolean enabled) {
        if (heuristicEnabled == enabled) {
            return;
        }
        heuristicEnabled = enabled;
        recompute();
    }

    /**
     * Adds a manual fold range (already-present or degenerate spans are ignored) and folds it. Returns
     * whether it was added.
     */
    public boolean addManualFold(Region r) {
        if (r == null || r.endLine() <= r.startLine() || manualRegions.contains(r)) {
            return false;
        }
        List<Region> next = new ArrayList<>(manualRegions);
        next.add(r);
        manualRegions = next;
        if (!waitForRegions(() -> foldManual(r))) {
            foldManual(r);
        }
        return true;
    }

    /**
     * Gives the new manual range its chevron at once, merged into the regions shown (no scan: the header needs it
     * before {@link #fold} records the collapse), folds it, and has the regions detected again off the thread.
     */
    private void foldManual(Region r) {
        List<Region> merged = new ArrayList<>(regions);
        merged.add(r);
        applyRegions(FoldRegions.canonicalOrder(merged));
        fold(r);
        recomputeAsync(false);
    }

    /** Removes every manual fold range, unfolding any that are collapsed. Returns how many were removed. */
    public int removeManualFolds() {
        List<Region> removed = manualRegions;
        if (removed.isEmpty()) {
            return 0;
        }
        for (Region r : removed) {
            if (isCollapsed(r.startLine())) {
                unfold(r.startLine());
            }
        }
        manualRegions = List.of();
        recompute();
        return removed.size();
    }

    /** The manual fold ranges, for persistence (see {@code MainController.persistFolds}). */
    public List<Region> manualRegions() {
        return manualRegions;
    }

    /** Installs restored manual fold ranges (session restore); folding state arrives separately via
     *  {@link #applyCollapsedStartLines}, which needs the merged regions in place first. */
    public void setManualRegions(List<Region> restored) {
        manualRegions = restored == null || restored.isEmpty() ? List.of() : List.copyOf(restored);
        recompute();
    }

    /**
     * Shows the fold preview whenever the pointer is anywhere on a collapsed header line (text or
     * gutter), and hides it otherwise. The vertical position of the pointer selects the paragraph,
     * so the whole line is a hover target.
     */
    private void installHoverPreview() {
        area.addEventHandler(MouseEvent.MOUSE_MOVED, this::updateHoverPreview);
        area.addEventHandler(MouseEvent.MOUSE_EXITED, e -> hidePreview());
    }

    /**
     * Colors the collapsed-region preview to match the editor theme. A Tooltip renders in its own
     * popup that the scene's editor-theme stylesheet doesn't reach, so the colors are set inline.
     */
    public void setPreviewColors(Color background, Color foreground) {
        previewForeground = foreground;
        Color border = background.interpolate(foreground, 0.3);
        previewStyle = "-fx-background-color: " + hex(background) + ";"
                + "-fx-text-fill: " + hex(foreground) + ";"
                + "-fx-border-color: " + hex(border) + ";"
                + "-fx-border-width: 1;"
                + "-fx-padding: 6 8 6 8;"
                + "-fx-font-family: \"JetBrains Mono\", \"monospace\";"
                + "-fx-font-size: 12px;"
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 12, 0.15, 0, 3);";
        if (linePreview != null) {
            linePreview.setStyle(previewStyle);
        }
    }

    private Tooltip linePreview() {
        if (linePreview == null) {
            linePreview = ControlNames.tooltip();
            linePreview.getStyleClass().add("fold-preview-tooltip");
            linePreview.setShowDuration(javafx.util.Duration.INDEFINITE);
            linePreview.setStyle(previewStyle);
        }
        return linePreview;
    }

    private static String hex(Color c) {
        return String.format(
                "#%02x%02x%02x",
                (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255), (int)
                        Math.round(c.getBlue() * 255));
    }

    private void updateHoverPreview(MouseEvent e) {
        int par = paragraphAt(e.getX(), e.getY());
        if (par >= 0 && byStart.containsKey(par) && isCollapsed(par)) {
            if (par != previewPar || linePreview == null || !linePreview.isShowing()) {
                previewPar = par;
                Tooltip preview = linePreview();
                preview.setText(null);
                preview.setGraphic(foldPreviewGraphic(byStart.get(par)));
                preview.show(area, e.getScreenX() + 12, e.getScreenY() + 16);
            }
        } else {
            hidePreview();
        }
    }

    private void hidePreview() {
        previewPar = -1;
        if (linePreview != null && linePreview.isShowing()) {
            linePreview.hide();
        }
    }

    private int paragraphAt(double x, double y) {
        try {
            CharacterHit hit = area.hit(x, y);
            return area.offsetToPosition(hit.getInsertionIndex(), Bias.Forward).getMajor();
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    public void setOnFoldStateChanged(Runnable callback) {
        this.onFoldStateChanged = callback == null ? () -> {} : callback;
    }

    /** Sets a callback invoked whenever foldable regions are recomputed. */
    public void setOnRegionsChanged(Runnable callback) {
        this.onRegionsChanged = callback == null ? () -> {} : callback;
    }

    /**
     * Installs the regions a language server reported ({@code textDocument/foldingRange}, #738), or
     * {@code null}/empty to go back to the {@link FoldRegions} heuristic — which is what happens when LSP is
     * off, the file is remote, or the server has no folding provider.
     *
     * <p>Recomputes only when the region list actually changed. The request rides the same debounced
     * document pulse as diagnostics, and a server re-reports identical regions for any edit that doesn't
     * move a block boundary — by far the common case — so skipping the no-op keeps the gutter untouched
     * instead of rebuilding fold graphics on every settle.
     */
    public void setServerRegions(List<Region> newRegions) {
        List<Region> next = newRegions == null || newRegions.isEmpty() ? null : List.copyOf(newRegions);
        if (Objects.equals(serverRegions, next)) {
            return;
        }
        serverRegions = next;
        recompute();
    }

    /** Sets the language (see {@link LanguageRegistry}) and recomputes regions. */
    public void setLanguage(String language) {
        this.language = language;
        recompute();
    }

    /**
     * Recomputes foldable regions from the current text. Only the gutter graphics whose fold-start
     * status actually changed are recreated, so editing never reinstalls the whole factory (which
     * would reset the viewport).
     */
    public void recompute() {
        recomputeAsync(true);
    }

    /** Applies the server and manual regions at once: with the heuristic off there is no text to scan. */
    private void recomputeWithoutScan() {
        recomputeGeneration++; // invalidate a debounced result captured before this explicit recompute
        detectedGeneration = recomputeGeneration;
        landedGeneration = recomputeGeneration;
        detecting = false;
        applyRegions(detectRegions("", language, serverRegions, manualRegions, false));
        runWaiters();
    }

    /**
     * True while a detection a fold command must wait for is in flight: one started by a change of the regions'
     * sources (language, server regions, manual ranges) or a restore, not the settle after typing.
     */
    private boolean detecting;

    /** Fold commands asked for while {@link #detecting}, run in order when the regions land. */
    private final List<Runnable> waiters = new ArrayList<>();

    /**
     * TEST SEAM — whether the regions are those of the current text: no debounced scan is still owed for an edit and
     * none is still out (QUAL-07, Pauta 6.2.0: a test waits for the scan, not for a time). FX thread.
     */
    public boolean scansSettledForTest() {
        return !heuristicEnabled
                || recomputeGeneration == 0 // no text yet: nothing to scan
                || (recomputeGeneration == detectedGeneration && landedGeneration == detectedGeneration);
    }

    /** Runs {@code then} once the regions are known: now, or when the detection a command would wait for lands. */
    public void whenRegionsKnown(Runnable then) {
        if (!waitForRegions(then)) {
            then.run();
        }
    }

    /** Queues {@code again} when the regions are being detected; false when they are known and it may go on now. */
    private boolean waitForRegions(Runnable again) {
        if (!detecting) {
            return false;
        }
        waiters.add(again);
        return true;
    }

    private void runWaiters() {
        if (waiters.isEmpty()) {
            return;
        }
        List<Runnable> now = new ArrayList<>(waiters);
        waiters.clear();
        now.forEach(Runnable::run);
    }

    /**
     * Takes {@code regions} now, without a scan: a narrow/widen text swap re-based the ones it held (see
     * {@link NarrowCarry}), so the gutter is right in the swap's own frame. The debounced scan the swap's edit
     * started still runs and has the last word.
     */
    public void carryRegions(List<Region> regions) {
        applyRegions(regions);
    }

    /**
     * Runs the expensive brace/indent/comment scan away from the FX thread after typing or initial load, and
     * for a consumer that wants the regions current without stalling the thread (the Structure outline on a
     * tab switch). Capturing RichTextFX text stays on FX; only the pure detector crosses threads. A
     * generation check prevents an older snapshot from replacing regions for newer text or language state.
     * With the heuristic off (large-file mode) there is no scan to move: the server and manual regions are
     * applied synchronously, which reads no text.
     */
    public void recomputeAsync() {
        recomputeAsync(false);
    }

    /**
     * As {@link #recomputeAsync()}; {@code awaited} makes fold commands wait for the answer (PERF-01, Pauta 6.2.0:
     * every recompute scans off the FX thread, and a command never acts on regions not yet known).
     */
    private void recomputeAsync(boolean awaited) {
        if (!heuristicEnabled) {
            recomputeWithoutScan();
            return;
        }
        long generation = ++recomputeGeneration;
        detectedGeneration = generation;
        detecting |= awaited;
        DocumentText text = textSnapshot.get(); // O(1); the String is built on the worker
        String languageSnapshot = language;
        List<Region> serverSnapshot = serverRegions;
        List<Region> manualSnapshot = manualRegions;
        detectionsStarted++;
        OffFx.then(
                DETECT_SITE,
                () -> detectRegions(text.text(), languageSnapshot, serverSnapshot, manualSnapshot, true),
                answer -> {
                    detectionsAnswered++;
                    if (generation == recomputeGeneration && heuristicEnabled) {
                        landedGeneration = generation;
                        detecting = false;
                        applyRegions(answer.or(List.of()));
                        runWaiters();
                    }
                });
    }

    /**
     * The regions {@code text} folds into, as this manager would detect them: the structure view computes a
     * whole-file outline from here while the buffer is narrowed (the manager's own regions then describe the
     * region the area holds). Pure; safe off the FX thread.
     */
    public static List<Region> detectRegions(
            String text,
            String language,
            @Nullable List<Region> serverRegions,
            List<Region> manualRegions,
            boolean heuristicEnabled) {
        // A language server's regions win when it supplied any: it parses the grammar, so it knows the
        // import block is one region and where a javadoc ends — neither of which brace/indent scanning can
        // derive. An empty or absent answer falls back to the heuristic rather than leaving the file
        // unfoldable, which also covers the window between opening a file and its server reporting ready.
        List<Region> base = serverRegions != null && !serverRegions.isEmpty()
                ? serverRegions
                : heuristicEnabled ? FoldRegions.detect(text, language) : List.of();
        // Block comments, #region markers, and the user's manual ranges are ADDITIVE regardless of where
        // the base came from — a server's answer replaces the structural heuristic, not these. A server
        // that also reports comment regions (LSP folding kinds) just dedups in canonicalOrder.
        List<Region> comments = heuristicEnabled ? FoldRegions.blockComments(text, language) : List.of();
        List<Region> markerRegions = heuristicEnabled ? FoldRegions.markers(text, language) : List.of();
        if (comments.isEmpty() && markerRegions.isEmpty() && manualRegions.isEmpty()) {
            return base;
        }
        List<Region> merged = new ArrayList<>(base);
        merged.addAll(comments);
        merged.addAll(markerRegions);
        merged.addAll(manualRegions);
        return FoldRegions.canonicalOrder(merged);
    }

    private void applyRegions(List<Region> detected) {
        List<Integer> restoreCollapsed = pendingCollapsed;
        pendingCollapsed = null;
        Set<Integer> oldStarts = byStart.keySet();
        regions = detected;
        Map<Integer, Region> map = new HashMap<>();
        for (Region r : regions) {
            // Keep the outermost region for a given header line (largest span wins).
            Region existing = map.get(r.startLine());
            if (existing == null || r.endLine() > existing.endLine()) {
                map.put(r.startLine(), r);
            }
        }
        Set<Integer> changed = new HashSet<>(oldStarts);
        changed.addAll(map.keySet());
        changed.removeIf(line -> oldStarts.contains(line) && map.containsKey(line));
        byStart = map;
        if (orphanCheckPending) {
            orphanCheckPending = false;
            expandOrphanRuns();
        }
        int total = area.getParagraphs().size();
        // Only recreate the gutter graphics for changed fold-start lines that are *currently visible*; the
        // graphic factory reads the (now-updated) byStart when it lazily builds offscreen rows on scroll,
        // so recreating them eagerly is wasted work — and recreating thousands at once (e.g. the initial
        // recompute of a large file, which marks every fold header changed) froze the FX thread for seconds.
        // Ask where the viewport is ONLY when something actually has to be recreated. Both
        // firstVisibleParToAllParIndex and lastVisibleParToAllParIndex force a VirtualFlow layout, so
        // querying them unconditionally spent a synchronous layout pass to discover there was nothing to do
        // — and that is the common case twice over: on the typing path most edits leave the fold structure
        // untouched (this runs on every 250 ms settle), and at startup the recompute that setLanguage
        // triggers runs against a still-empty document, measured at ~10 ms of pure forced layout.
        if (!changed.isEmpty()) {
            recreateVisibleGutter(area, changed, total);
            CodeArea second = secondView.get();
            if (second != null && second.getScene() != null) { // a split's second view shows the same chevrons
                recreateVisibleGutter(second, changed, total);
            }
        }
        // The line-number gutter pads to the digit width of the line count (see LineNumberText). Since the
        // line number is now set directly (no live binding), re-pad the visible rows when that width
        // changes — i.e. the count crossed a power of 10. Runs only on this debounced recompute, not per
        // keystroke; offscreen rows get the right width when they're next built.
        int d = digits(lineCount());
        if (d != lastLineDigits) {
            lastLineDigits = d;
            repadVisibleLineNumbers(total);
        }
        onRegionsChanged.run();
        if (restoreCollapsed != null) {
            collapseDeferred(restoreCollapsed);
        }
    }

    /**
     * Collapses the saved headers of a deferred restore. Unlike the synchronous restore this runs after the
     * file is on screen, so it must leave the caret, the selection and the viewport where they are — and it
     * keeps open a region the caret has since been taken into (a queued {@code file:line} jump, a find), which
     * is where the synchronous order ends up too: restore first, then the jump unfolds its target.
     */
    private void collapseDeferred(List<Integer> startLines) {
        Set<Integer> wanted = new HashSet<>(startLines);
        int caret = area.getCaretPosition();
        int anchor = area.getAnchor();
        int caretLine = area.getCurrentParagraph();
        int anchorLine =
                area.offsetToPosition(anchor, TwoDimensional.Bias.Forward).getMajor();
        int topPar = -1;
        boolean folded = false;
        boolean anchorHidden = false;
        restoring = true;
        try {
            for (Region r : regions) {
                if (!wanted.contains(r.startLine())
                        || isCollapsed(r.startLine())
                        || (caretLine > r.startLine() && caretLine <= r.endLine())) {
                    continue;
                }
                if (!folded) {
                    topPar = firstVisiblePar(); // forces a layout: asked once, and only when something folds
                    folded = true;
                }
                anchorHidden |= anchorLine > r.startLine() && anchorLine <= r.endLine();
                area.foldParagraphs(r.startLine(), r.endLine());
                shadeHeader(r.startLine(), true);
            }
        } finally {
            restoring = false;
        }
        if (folded) {
            int to = Math.min(caret, area.getLength()); // foldParagraphs() moved the caret to a fold header
            area.selectRange(anchorHidden ? to : Math.min(anchor, area.getLength()), to);
            restoreViewport(topPar);
        }
    }

    /**
     * Whether a restore of this document's folds waits for a background detection: always, when there is a
     * heuristic scan to run. The scan used to be synchronous below 256 KiB, which cost every open a
     * whole-document walk on the FX thread that the debounced pass then repeated; without a heuristic
     * (large-file mode) there is nothing to scan and the manual/server regions apply at once.
     */
    private boolean deferRestore() {
        return heuristicEnabled;
    }

    /** Starts the background detection of a deferred restore, carrying {@code collapsed} to its arrival. */
    private void restoreDeferred(List<Integer> collapsed) {
        if (collapsed != null && !collapsed.isEmpty()) {
            List<Integer> merged = new ArrayList<>(pendingCollapsed == null ? List.of() : pendingCollapsed);
            merged.addAll(collapsed);
            pendingCollapsed = merged;
        }
        recomputeAsync(true);
    }

    /** Recreates the gutter graphics of those of {@code lines} (null = all) that {@code view} is showing. */
    private static void recreateVisibleGutter(CodeArea view, java.util.@Nullable Collection<Integer> lines, int total) {
        int first;
        int last;
        try {
            first = Math.max(0, view.firstVisibleParToAllParIndex());
            last = Math.min(total - 1, view.lastVisibleParToAllParIndex());
        } catch (RuntimeException notLaidOutYet) {
            return; // no viewport yet (e.g. during open) — the factory builds correct graphics on layout
        }
        if (lines == null) {
            for (int i = first; i <= last; i++) {
                view.recreateParagraphGraphic(i);
            }
            return;
        }
        for (int line : lines) {
            if (line >= first && line <= last) {
                view.recreateParagraphGraphic(line);
            }
        }
    }

    /** {@code -1}: the paragraph is its own line number. {@code 0}: the row has none. */
    private IntUnaryOperator lineNumberAt = paragraph -> -1;

    private IntSupplier lineNumberSpan = () -> -1;

    /**
     * Line numbers that are not simply the paragraph's position: a filtered log shows a subset of its lines,
     * and each keeps the number it has in the whole log. {@code numberAt} answers {@code -1} for "this
     * paragraph's own position" and {@code 0} for "no number"; {@code span} is the largest number to make
     * room for ({@code -1}: the paragraph count).
     */
    void setLineNumbers(IntUnaryOperator numberAt, IntSupplier span) {
        lineNumberAt = numberAt;
        lineNumberSpan = span;
    }

    private int lineCount() {
        int span = lineNumberSpan.getAsInt();
        return span < 0 ? area.getParagraphs().size() : Math.max(span, 1);
    }

    /**
     * Re-numbers the rows on screen after the mapping behind {@link #setLineNumbers} changed meaning (the buffer
     * narrowed or widened). The text swap keeps the visible cells, and a cell re-reads its number only when it
     * is rebuilt — so without this the first rows would keep showing 1, 2, 3 over lines 120, 121, 122.
     */
    void refreshLineNumbers() {
        lastLineDigits = digits(lineCount());
        repadVisibleLineNumbers(area.getParagraphs().size());
    }

    /** Recreates the visible rows' gutter graphics so their line numbers re-pad to a new digit width. */
    private void repadVisibleLineNumbers(int total) {
        recreateVisibleGutter(area, null, total);
        CodeArea second = secondView.get();
        if (second != null && second.getScene() != null) {
            recreateVisibleGutter(second, null, total);
        }
    }

    /** Wires the bookmark gutter marker: a predicate for which lines are bookmarked. The marker is purely
     *  a visual indicator — adding/removing a bookmark is done from the command palette or the editor's
     *  right-click menu, never by clicking the gutter (see {@link #buildGutter}). */
    public void setBookmarkHooks(IntPredicate isBookmarked) {
        this.isBookmarked = isBookmarked == null ? i -> false : isBookmarked;
    }

    /**
     * Wires the code-action lightbulb: {@code bulbClass} names the bulb a line shows ({@code fix} when the server
     * has a quick fix there, {@code assist} for other quick actions) or null, and {@code onBulb} runs when it is
     * clicked. It sits in the bookmark column, which every row reserves, so it never shifts the line's text, and it
     * stands in for a bookmark glyph while it shows.
     */
    public void setBulbHooks(IntFunction<@Nullable String> bulbClass, IntConsumer onBulb, Supplier<String> tooltip) {
        this.bulbClass = bulbClass == null ? i -> null : bulbClass;
        this.onBulb = onBulb == null ? i -> {} : onBulb;
        this.bulbTooltip = tooltip == null ? () -> "" : tooltip;
    }

    /**
     * Wires the gutter Run column (Java 25 compact source files): {@code enabled} reserves the fixed-width
     * slot on every row while this is a compact source file (so the glyph appearing never shifts text),
     * {@code isRunLine} marks the top-level {@code main} line, and {@code onRun} runs the file on a click.
     */
    public void setRunHooks(BooleanSupplier enabled, IntPredicate isRunLine, IntConsumer onRun) {
        setRunHooks(enabled, isRunLine, onRun, null);
    }

    /** As {@link #setRunHooks(BooleanSupplier, IntPredicate, IntConsumer)}, plus {@code extraClassFor} — an
     *  extra CSS class per Run-glyph line (e.g. {@code test-run-marker} to tint a JUnit test ▶), or null. */
    public void setRunHooks(
            BooleanSupplier enabled,
            IntPredicate isRunLine,
            IntConsumer onRun,
            @Nullable IntFunction<String> extraClassFor) {
        setRunHooks(enabled, isRunLine, onRun, extraClassFor, null);
    }

    /** As above, plus {@code tooltipFor} — hover text per Run-glyph line (e.g. "Run test method foo"), or null. */
    public void setRunHooks(
            BooleanSupplier enabled,
            IntPredicate isRunLine,
            IntConsumer onRun,
            @Nullable IntFunction<String> extraClassFor,
            @Nullable IntFunction<String> tooltipFor) {
        this.runEnabled = enabled == null ? () -> false : enabled;
        this.isRunLine = isRunLine == null ? i -> false : isRunLine;
        this.onRun = onRun == null ? i -> {} : onRun;
        this.runExtraClass = extraClassFor == null ? i -> null : extraClassFor;
        this.runTooltip = tooltipFor == null ? i -> null : tooltipFor;
    }

    /**
     * Wires the gutter breakpoint column (leftmost): {@code enabled} reserves the fixed-width strip on
     * every row while debugging is on, {@code isBreakpoint} draws the red dot, {@code classFor} gives an
     * extra glyph class (conditional/logpoint/disabled) or {@code null}, and {@code onToggle} fires when
     * the user clicks the strip on a line.
     */
    public void setBreakpointHooks(
            BooleanSupplier enabled, IntPredicate isBreakpoint, IntFunction<String> classFor, IntConsumer onToggle) {
        this.breakpointsEnabled = enabled == null ? () -> false : enabled;
        this.isBreakpoint = isBreakpoint == null ? i -> false : isBreakpoint;
        this.breakpointClass = classFor == null ? i -> null : classFor;
        this.onBreakpointToggle = onToggle == null ? i -> {} : onToggle;
    }

    /**
     * Wires the debugger's own marks in the breakpoint strip: {@code isExecutionLine} draws the execution arrow on
     * the line the debugger is stopped at, and {@code onMenu} handles a right-click on a breakpoint glyph.
     */
    public void setDebugGutterHooks(IntPredicate isExecutionLine, BiConsumer<Integer, ContextMenuEvent> onMenu) {
        this.isExecutionLine = isExecutionLine == null ? i -> false : isExecutionLine;
        this.onBreakpointMenu = onMenu == null ? (i, e) -> {} : onMenu;
    }

    /**
     * Wires IntelliJ's gutter Run to Cursor: while the debugger is paused ({@code offeredAt} a line), hovering a line's
     * number shows an arrow in its place; a click runs to that line ({@code onRun}, Shift: ignoring breakpoints).
     */
    public void setRunToHereHooks(
            IntPredicate offeredAt, BiConsumer<Integer, Boolean> onRun, IntFunction<String> tooltipFor) {
        this.runToHereAt = offeredAt == null ? i -> false : offeredAt;
        this.onRunToHere = onRun == null ? (i, force) -> {} : onRun;
        this.runToHereTooltip = tooltipFor == null ? i -> "" : tooltipFor;
    }

    /**
     * Handles a Shift+click on a line's breakpoint strip — IntelliJ's gesture for a logpoint, a breakpoint that logs
     * and does not suspend. Unset ({@code null}), a Shift+click toggles a breakpoint as a plain click does.
     */
    public void setBreakpointShiftClick(@Nullable IntConsumer onShiftClick) {
        this.onBreakpointShiftClick = onShiftClick == null ? i -> onBreakpointToggle.accept(i) : onShiftClick;
    }

    /** Supplies the hover text of a line's breakpoint glyph ({@code null} = none). */
    public void setBreakpointTooltip(IntFunction<String> tooltipFor) {
        this.breakpointTooltip = tooltipFor == null ? i -> null : tooltipFor;
    }

    /**
     * Wires the Git change-bar gutter column: {@code enabled} decides whether the (fixed-width) slot is
     * reserved on every row, and {@code classFor} returns the CSS style class for a line's bar
     * (e.g. {@code git-modified}) or {@code null} when the line is unchanged.
     */
    public void setChangeHook(
            BooleanSupplier enabled,
            IntFunction<String> classFor,
            IntFunction<String> tooltipFor,
            IntConsumer onClick) {
        this.onChangeClick = onClick == null ? i -> {} : onClick;
        this.changeBarsEnabled = enabled == null ? () -> false : enabled;
        this.changeClass = classFor == null ? i -> null : classFor;
        this.changeTooltip = tooltipFor == null ? i -> null : tooltipFor;
    }

    /**
     * Wires the agent column, between coverage and the Git change bars: {@code enabled} reserves its slot on every
     * row while the buffer has agent changes you have not reviewed, {@code classFor} gives a line's mark, and
     * {@code onClick} opens the change on that line.
     */
    public void setAgentHook(
            BooleanSupplier enabled,
            IntFunction<String> classFor,
            IntFunction<String> tooltipFor,
            IntConsumer onClick) {
        this.agentEnabled = enabled;
        this.agentClass = classFor;
        this.agentTooltip = tooltipFor;
        this.onAgentClick = onClick;
    }

    /**
     * A mark a plugin draws in the gutter: one of a few shapes ({@link #PLUGIN_MARK_SHAPES}) in a theme tint, with a
     * tooltip, clickable or not.
     */
    public record GutterGlyph(
            String shape, String tint, @Nullable String tooltip, boolean clickable) {}

    /**
     * The shapes a plugin mark can take, drawn in a 10×10 box; {@code bean} (a leaf) and {@code globe} are Editora's
     * own (a Spring bean, a request mapping: SpringBootGutter), not offered to plugins.
     */
    public static final Map<String, String> PLUGIN_MARK_SHAPES = Map.of(
            "dot",
            "M1,5 a4,4 0 1,0 8,0 a4,4 0 1,0 -8,0 Z",
            "bar",
            "M3.5,0 h3 v10 h-3 Z",
            "arrow",
            "M2,1 L9,5 L2,9 Z",
            "check",
            "M0.5,5.5 L2,4 L4,6 L8.5,1.5 L10,3 L4,9 Z",
            "cross",
            "M1,2.4 L2.4,1 L5,3.6 L7.6,1 L9,2.4 L6.4,5 L9,7.6 L7.6,9 L5,6.4 L2.4,9 L1,7.6 L3.6,5 Z",
            "flag",
            "M1.5,0 h1.5 v10 h-1.5 Z M3,0.5 L9.5,3 L3,5.5 Z",
            "star",
            "M5,0 L6.2,3.6 L10,3.6 L6.9,5.8 L8.1,9.5 L5,7.2 L1.9,9.5 L3.1,5.8 L0,3.6 L3.8,3.6 Z",
            "diamond",
            "M5,0 L10,5 L5,10 L0,5 Z",
            "bean",
            "M1,9.5 C0.5,4 4,0.5 9.5,0.5 C9.5,6 6,9.5 1,9.5 Z",
            "globe",
            "M0.5,5 a4.5,4.5 0 1,1 9,0 a4.5,4.5 0 1,1 -9,0 Z M1.5,5 a3.5,3.5 0 1,0 7,0 a3.5,3.5 0 1,0 -7,0 Z"
                    + " M1,4.5 h8 v1 h-8 Z M3,5 a2,4.5 0 1,1 4,0 a2,4.5 0 1,1 -4,0 Z"
                    + " M4,5 a1,3.5 0 1,0 2,0 a1,3.5 0 1,0 -2,0 Z");

    /**
     * Wires the plugin-mark column, just before the line numbers: {@code enabled} reserves its slot on every row while
     * a plugin marks a line of the buffer, {@code markAt} gives a line's mark, and {@code onClick} runs when a
     * clickable one is clicked.
     */
    public void setPluginMarkHook(
            BooleanSupplier enabled, IntFunction<@Nullable GutterGlyph> markAt, IntConsumer onClick) {
        this.pluginMarksEnabled = enabled;
        this.pluginMarkAt = markAt;
        this.onPluginMarkClick = onClick;
    }

    /** A plugin mark's node: its shape in its tint (TEST SEAM). */
    static SVGPath pluginMarkNode(GutterGlyph glyph) {
        SVGPath svg = new SVGPath();
        svg.setContent(PLUGIN_MARK_SHAPES.getOrDefault(glyph.shape(), PLUGIN_MARK_SHAPES.get("dot")));
        svg.getStyleClass().addAll("plugin-gutter-mark", "plugin-tint-" + glyph.tint());
        svg.setScaleX(0.9);
        svg.setScaleY(0.9);
        return svg;
    }

    /**
     * Wires the coverage column, just before the change bars: {@code enabled} reserves its (narrow) slot on every
     * row while a report speaks of the file, {@code classFor} gives a line's mark ({@code coverage-covered}, {@code
     * coverage-partial}, {@code coverage-missed}) or {@code null}, and {@code stale} fades every mark while the report
     * is older than the file.
     */
    public void setCoverageHook(
            BooleanSupplier enabled,
            IntFunction<String> classFor,
            IntFunction<String> tooltipFor,
            BooleanSupplier stale) {
        this.coverageEnabled = enabled;
        this.coverageClass = classFor;
        this.coverageTooltip = tooltipFor;
        this.coverageStale = stale;
    }

    /**
     * Wires the IntelliJ-style blame "Annotate" gutter column (leftmost): {@code enabled} reserves the
     * fixed-width annotation slot on every row while blame is on, {@code infoFor} supplies a line's
     * author/date/tooltip/heatmap-bg/hash (or {@code null} for a blank row), {@code columnWidth} is the
     * stable column width (so line numbers don't jitter as rows recycle), and {@code onClick} shows that
     * line's commit when the annotation is clicked.
     */
    public void setBlameHooks(
            BooleanSupplier enabled, IntFunction<BlameInfo> infoFor, DoubleSupplier columnWidth, IntConsumer onClick) {
        this.blameEnabled = enabled == null ? () -> false : enabled;
        this.blameInfo = infoFor == null ? i -> null : infoFor;
        this.blameColumnWidth = columnWidth == null ? () -> 0 : columnWidth;
        this.onBlameClick = onClick == null ? i -> {} : onClick;
    }

    public Optional<Region> regionStartingAt(int line) {
        return Optional.ofNullable(byStart.get(line));
    }

    /** The foldable regions detected in the current text, in document order. */
    public List<Region> regions() {
        return regions;
    }

    // --- keeping a collapsed fold whole through edits ----------------------------------------------
    //
    // A fold is nothing but the `collapse` paragraph style on its body, and "collapsed" is inferred from the
    // paragraph after the header. So an edit that separates the header from its hidden run — a line break
    // typed at the header's end, the header line deleted or joined, a visible line joined INTO the run —
    // left text in the document that was not drawn and that no chevron or fold command could reveal.
    // Two rules keep that from happening: an edit that adds or removes a line break on a collapsed header
    // or in its hidden run expands that fold, and after the next region detection any hidden run whose
    // header no longer starts a region is expanded too (the header was edited into something else).

    /** Stands in for a line break inside a collapsed fold in {@link #linesAsUnits}. Never typed; a document
     *  that contains it is simply not masked. */
    static final char HIDDEN_BREAK = '\u0000';

    /** Whether the last {@link #linesAsUnits} call put a {@link #HIDDEN_BREAK} into the text it returned. */
    private boolean lastUnitsMasked;

    private boolean orphanCheckPending;

    /**
     * The last paragraph of the hidden run under the collapsed header {@code par}, or {@code par} itself
     * when nothing is hidden under it — so a line command can take the header together with its body.
     */
    public int hiddenRunEnd(int par) {
        int n = area.getParagraphs().size();
        int q = par;
        if (par >= 0 && par < n && !area.isFolded(par)) {
            while (q + 1 < n && area.isFolded(q + 1)) {
                q++;
            }
        }
        return q;
    }

    /**
     * {@code text} as the pure line commands (kill line, duplicate, move, transpose) should see it: a
     * collapsed header and its hidden body are ONE line, as they are on screen. The line breaks inside a
     * fold become {@link #HIDDEN_BREAK}, which keeps every offset unchanged; pass the edit's replacement
     * through {@link #restoreBreaks}. Returns {@code text} itself when no collapsed fold is at, directly
     * above or directly below any of the lines {@code pars} — the only folds such a command can reach.
     *
     * <p>Only those folds are looked at (PERF-01, Pauta 6.2.0): the hidden runs that touch the lines around each
     * of {@code pars}, found from the area's fold state, and the check for a real {@link #HIDDEN_BREAK} covers
     * just the lines a command can rewrite — never a walk over the whole document on the FX thread.
     */
    public String linesAsUnits(String text, int... pars) {
        lastUnitsMasked = false;
        int n = area.getParagraphs().size();
        List<int[]> runs = new ArrayList<>(); // [first hidden line, last hidden line]
        int spanFrom = Integer.MAX_VALUE;
        int spanTo = -1;
        for (int par : pars) {
            int lo = Integer.MAX_VALUE;
            int hi = -1;
            for (int p = Math.max(0, par - 1); p <= par + 2 && p < n; p++) {
                if (area.isFolded(p)) {
                    lo = Math.min(lo, p);
                    hi = Math.max(hi, p);
                }
            }
            if (hi < 0) {
                continue;
            }
            while (lo > 0 && area.isFolded(lo - 1)) {
                lo--;
            }
            while (hi + 1 < n && area.isFolded(hi + 1)) {
                hi++;
            }
            runs.add(new int[] {lo, hi});
            spanFrom = Math.min(spanFrom, Math.min(Math.max(0, par - 1), Math.max(0, lo - 1)));
            spanTo = Math.max(spanTo, Math.max(Math.min(n - 1, par + 2), hi));
        }
        if (runs.isEmpty()) {
            return text;
        }
        int from = Math.min(text.length(), area.getAbsolutePosition(spanFrom, 0));
        int to = spanTo + 1 < n ? Math.min(text.length(), area.getAbsolutePosition(spanTo + 1, 0)) : text.length();
        for (int i = from; i < to; i++) {
            if (text.charAt(i) == HIDDEN_BREAK) {
                return text; // a real NUL where the command works: never masked
            }
        }
        char[] chars = text.toCharArray();
        for (int[] run : runs) {
            for (int p = Math.max(1, run[0]); p <= run[1]; p++) {
                int brk = area.getAbsolutePosition(p, 0) - 1;
                if (brk >= 0 && brk < chars.length && chars[brk] == '\n') {
                    chars[brk] = HIDDEN_BREAK;
                    lastUnitsMasked = true;
                }
            }
        }
        return lastUnitsMasked ? new String(chars) : text;
    }

    /**
     * Undoes the last {@link #linesAsUnits} on that edit's replacement text — and only when that call
     * actually masked something. A document that contains real NUL characters is never masked, so turning
     * them into line breaks here split the line a command had merely moved or duplicated.
     */
    public String restoreBreaks(String replacement) {
        return lastUnitsMasked ? unmask(replacement) : replacement;
    }

    /** Turns every {@link #HIDDEN_BREAK} back into a line break; see {@link #restoreBreaks}. */
    public static String unmask(String replacement) {
        return replacement.indexOf(HIDDEN_BREAK) < 0 ? replacement : replacement.replace(HIDDEN_BREAK, '\n');
    }

    /**
     * Expands the collapsed fold headed by the paragraph containing {@code offset} (if any) and returns
     * the end offset of what was its last hidden line; {@code offset} itself when that paragraph heads no
     * collapsed fold. For a line command that rewrites every line of the unit in place (comment).
     */
    public int expandHeaderAt(int offset) {
        int par = area.offsetToPosition(offset, Bias.Forward).getMajor();
        int end = hiddenRunEnd(par);
        if (end == par) {
            return offset;
        }
        unfold(par);
        return area.getAbsolutePosition(end, area.getParagraphLength(end));
    }

    /**
     * The span a whole-line rewrite (comment) should cover for the selection {@code [selStart, selEnd]}:
     * unchanged, unless the selection ends on a collapsed header — then that fold is expanded and the span
     * runs from the start of the selection's first line to the end of the fold's last line. A non-empty
     * selection that ends at the very start of a line does not include that line.
     */
    public int[] expandHeaderSpan(int selStart, int selEnd) {
        var pos = area.offsetToPosition(selEnd, Bias.Forward);
        int end = selEnd > selStart && pos.getMinor() == 0 ? selEnd : expandHeaderAt(selEnd);
        if (end == selEnd) {
            return new int[] {selStart, selEnd};
        }
        return new int[] {
            selStart - area.offsetToPosition(selStart, Bias.Forward).getMinor(), end
        };
    }

    /** Per text change (so: per keystroke) — one position lookup and at most three paragraph-style reads. */
    private void noteEditNearFold(int position, String inserted, String removed) {
        int n = area.getParagraphs().size();
        var at = area.offsetToPosition(Math.min(position, area.getLength()), Bias.Forward);
        int first = at.getMajor();
        boolean insertedBreak = inserted.indexOf('\n') >= 0;
        int last = insertedBreak
                ? area.offsetToPosition(Math.min(position + inserted.length(), area.getLength()), Bias.Forward)
                        .getMajor()
                : first;
        if (!area.isFolded(first) && !area.isFolded(last) && !(last + 1 < n && area.isFolded(last + 1))) {
            return;
        }
        orphanCheckPending = true; // a same-line edit: the header may stop being a region start
        // Lines inserted in front of a header (at its column 0) push it down whole, body attached.
        boolean pushedDown = removed.isEmpty() && at.getMinor() == 0 && !area.isFolded(first) && !area.isFolded(last);
        if ((insertedBreak || removed.indexOf('\n') >= 0) && !pushedDown) {
            // Deferred: changing paragraph styles from inside the change notification would re-enter the
            // document (and, during an undo, the undo manager).
            Platform.runLater(() -> expandRunsAt(first, last, last + 1));
        }
    }

    private void expandRunsAt(int... pars) {
        boolean changed = false;
        for (int par : pars) {
            if (par >= 0 && par < area.getParagraphs().size() && area.isFolded(par)) {
                expandRun(par);
                changed = true;
            }
        }
        if (changed && !restoring) {
            foldStateChanged();
        }
    }

    /** Reveals the run of hidden paragraphs containing {@code par}, whether or not anything heads it. */
    private void expandRun(int par) {
        int start = par;
        while (start > 0 && area.isFolded(start - 1)) {
            start--;
        }
        if (start > 0) {
            area.unfoldParagraphs(start - 1);
            shadeHeader(start - 1, false);
            return;
        }
        // A run that begins the document has no paragraph above it to unfold from.
        for (int p = 0; p < area.getParagraphs().size() && area.isFolded(p); p++) {
            List<String> style = new ArrayList<>(area.getParagraph(p).getParagraphStyle());
            style.remove("collapse");
            area.setParagraphStyle(p, style);
        }
    }

    /** Expands every hidden run whose header is not (any longer) the start of a region. */
    private void expandOrphanRuns() {
        boolean changed = false;
        for (int p = 0; p < area.getParagraphs().size(); p++) {
            if (area.isFolded(p) && (p == 0 || (!area.isFolded(p - 1) && !byStart.containsKey(p - 1)))) {
                expandRun(p);
                changed = true;
            }
        }
        if (changed && !restoring) {
            foldStateChanged();
        }
    }

    /** True if the region whose header is {@code startLine} is currently collapsed. */
    public boolean isCollapsed(int startLine) {
        int next = startLine + 1;
        return next < area.getParagraphs().size() && area.isFolded(next);
    }

    public void fold(Region region) {
        hidePreview();
        int topPar = firstVisiblePar();
        int caret = area.getCaretPosition();
        int anchor = area.getAnchor();
        int bodyStart = area.getAbsolutePosition(region.startLine(), area.getParagraphLength(region.startLine()));
        int bodyEnd = area.getAbsolutePosition(region.endLine(), area.getParagraphLength(region.endLine()));

        area.foldParagraphs(region.startLine(), region.endLine());
        shadeHeader(region.startLine(), true);

        // foldParagraphs() moves the caret to the fold header; restore it unless it was in the
        // now-hidden body, so folding a block elsewhere doesn't relocate the user's cursor — nor drop the
        // selection it ends, unless that started in the body.
        if (caret <= bodyStart || caret > bodyEnd) {
            int to = Math.min(caret, area.getLength());
            area.selectRange(anchor <= bodyStart || anchor > bodyEnd ? Math.min(anchor, area.getLength()) : to, to);
        }
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    public void unfold(int startLine) {
        hidePreview();
        int topPar = firstVisiblePar();
        int anchor = area.getAnchor();
        int caret = area.getCaretPosition();
        area.unfoldParagraphs(startLine);
        if (anchor != caret) {
            area.selectRange(anchor, caret); // unfoldParagraphs() collapses the selection, as folding does
        }
        shadeHeader(startLine, false);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /**
     * Reveals {@code line} if it is hidden inside one or more collapsed regions, unfolding from the
     * outermost in. No-op if the line is already visible. (Used by Go to Line so a folded target is
     * shown rather than silently scrolled to a hidden paragraph.)
     */
    public void unfoldContaining(int line) {
        // A restore still detecting has folded nothing yet; when it lands it keeps open the region the caret is in.
        int n = area.getParagraphs().size();
        if (line < 0 || line >= n || !area.isFolded(line)) {
            return;
        }
        boolean changed = false;
        // Each pass unfolds the innermost-visible region above the line; repeat for nested folds.
        int guard = 0;
        while (line < area.getParagraphs().size() && area.isFolded(line) && guard++ < n) {
            int header = line;
            while (header > 0 && area.isFolded(header)) {
                header--;
            }
            area.unfoldParagraphs(header);
            shadeHeader(header, false);
            changed = true;
        }
        if (changed && !restoring) {
            foldStateChanged();
        }
    }

    public void foldAll() {
        if (waitForRegions(() -> foldAll())) {
            return; // done once the detection in flight lands
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        int lines = area.getParagraphs().size();
        for (Region r : regions) {
            if (wholeFileBody(r, lines)) {
                continue; // a Java class's body: folded, the file read as five lines
            }
            if (!isCollapsed(r.startLine())) {
                area.foldParagraphs(r.startLine(), r.endLine());
                shadeHeader(r.startLine(), true);
            }
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /** A bulk fold put the caret back: the viewport restored next keeps it on screen. */
    private boolean revealCaret;

    /**
     * Puts the caret back where it was before a bulk fold or unfold: each region folded or unfolded moved it to that
     * region's header, so Fold All left it in another method, off screen. A caret a fold now
     * hides goes to the end of the header of the outermost fold hiding it, as IntelliJ's Collapse All leaves it.
     */
    private void keepCaret(int caret, int anchor) {
        revealCaret = true;
        int at = Math.min(caret, area.getLength());
        int line = area.offsetToPosition(at, TwoDimensional.Bias.Backward).getMajor();
        if (!area.isFolded(line)) {
            int from = Math.min(anchor, area.getLength());
            int fromLine =
                    area.offsetToPosition(from, TwoDimensional.Bias.Backward).getMajor();
            area.selectRange(area.isFolded(fromLine) ? at : from, at);
            return;
        }
        int header = line;
        while (header > 0 && area.isFolded(header)) {
            header--;
        }
        area.moveTo(header, area.getParagraphLength(header));
    }

    /**
     * Whether {@code r} is an outermost region spanning most of the file and holding others — a Java or Kotlin
     * file's one top-level type (only in {@link #TYPE_BODY_LANGUAGES}: a JSON file's root object still folds). Fold All leaves it open and folds what is inside it, the outline IntelliJ's
     * Collapse All gives.
     */
    private boolean wholeFileBody(Region r, int lines) {
        if (!TYPE_BODY_LANGUAGES.contains(language) || lines <= 0 || r.endLine() - r.startLine() + 1 < lines * 0.8) {
            return false;
        }
        boolean holdsOthers = false;
        for (Region other : regions) {
            if (other == r) {
                continue;
            }
            if (other.startLine() <= r.startLine() && other.endLine() >= r.endLine()) {
                return false; // not outermost
            }
            holdsOthers |= other.startLine() > r.startLine() && other.endLine() <= r.endLine();
        }
        return holdsOthers;
    }

    public void unfoldAll() {
        if (waitForRegions(() -> unfoldAll())) {
            return; // done once the detection in flight lands
        }
        if (!hasCollapsedParagraph()) {
            return; // nothing folded: skip firstVisiblePar() (a forced VirtualFlow layout) and the shade sweep
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        int n = area.getParagraphs().size();
        for (int p = 0; p + 1 < n; p++) {
            if (!area.isFolded(p) && area.isFolded(p + 1)) {
                area.unfoldParagraphs(p);
            }
        }
        for (Region r : regions) {
            shadeHeader(r.startLine(), false);
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /** Whether any paragraph is currently collapsed. A plain style read per paragraph — no layout, unlike
     *  {@link #firstVisiblePar()} — so it is safe to use as an early-out on a hot path. */
    private boolean hasCollapsedParagraph() {
        int n = area.getParagraphs().size();
        for (int p = 0; p < n; p++) {
            if (area.isFolded(p)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Folds everything except the regions containing {@code line} (VS Code's {@code foldAllExcept}):
     * the top-level regions that don't contain it, plus — inside each ancestor kept open — that
     * ancestor's direct children that don't contain it. Deliberately not "every non-containing region
     * recursively": folding the top-most excluded region already hides its interior, and recording
     * thousands of nested collapses in a big file bloats the persisted fold state for no visible change.
     */
    public void foldAllExcept(int line) {
        if (waitForRegions(() -> foldAllExcept(line))) {
            return; // done once the detection in flight lands
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        for (Region r : regions) {
            if (r.startLine() <= line && line <= r.endLine()) {
                continue; // an ancestor of the caret — stays open
            }
            Region parent = FoldTree.parentFold(regions, r.startLine());
            // Fold r only if every ancestor it has contains the line (i.e. r is a top-most excluded
            // region); an excluded ancestor will be folded itself and hides r anyway.
            boolean topMostExcluded = true;
            while (parent != null) {
                if (!(parent.startLine() <= line && line <= parent.endLine())) {
                    topMostExcluded = false;
                    break;
                }
                parent = FoldTree.parentFold(regions, parent.startLine());
            }
            if (topMostExcluded && !isCollapsed(r.startLine())) {
                area.foldParagraphs(r.startLine(), r.endLine());
                shadeHeader(r.startLine(), true);
            }
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /**
     * Unfolds every collapsed region except those containing {@code line} (VS Code's
     * {@code unfoldAllExcept} — the header line counts as contained, which is where the caret sits on a
     * collapsed fold, so "except the fold I'm on" reads naturally).
     */
    public void unfoldAllExcept(int line) {
        if (waitForRegions(() -> unfoldAllExcept(line))) {
            return; // done once the detection in flight lands
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        boolean changed = false;
        for (Integer s : collapsedStartLines()) {
            // collapsedStartLines also reports regions merely HIDDEN inside a folded ancestor (that is
            // what lets nested fold state persist). Unfolding such a phantom header would rip the
            // ancestor open instead — only a fold whose own header line is visible is really "a fold on
            // screen" this command should touch.
            if (area.isFolded(s)) {
                continue;
            }
            Region r = byStart.get(s);
            if (r != null && r.startLine() <= line && line <= r.endLine()) {
                continue;
            }
            area.unfoldParagraphs(s);
            shadeHeader(s, false);
            changed = true;
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (changed && !restoring) {
            foldStateChanged();
        }
    }

    /** {@link #foldAllExcept(int)} at the caret's line. */
    public void foldAllExceptCaret() {
        foldAllExcept(caretLine.getAsInt());
    }

    /** {@link #unfoldAllExcept(int)} at the caret's line. */
    public void unfoldAllExceptCaret() {
        unfoldAllExcept(caretLine.getAsInt());
    }

    /**
     * Folds every multi-line block comment (VS Code's {@code foldAllBlockComments}); {@code done} gets the count on
     * the FX thread once the comments are found, off it (PERF-01, Pauta 6.2.0). Refused while a kind scan is in
     * flight.
     */
    public void foldAllBlockComments(IntConsumer done) {
        String lang = language;
        scanKind(text -> FoldRegions.blockComments(text, lang), found -> done.accept(foldExactly(found)));
    }

    /** Folds every {@code #region} marker region (VS Code's {@code foldAllMarkerRegions}), as above. */
    public void foldAllMarkerRegions(IntConsumer done) {
        String lang = language;
        scanKind(text -> FoldRegions.markers(text, lang), found -> done.accept(foldExactly(found)));
    }

    /** Unfolds every {@code #region} marker region ({@code unfoldAllMarkerRegions}), as above. */
    public void unfoldAllMarkerRegions(IntConsumer done) {
        String lang = language;
        scanKind(text -> FoldRegions.markers(text, lang), found -> done.accept(unfoldMarkers(found)));
    }

    /** The scan of one kind of region (comments, markers) for a command, named for {@link com.editora.perf.BlockingSites}. */
    public static final String KIND_SCAN_SITE = "FoldManager.kindScan";

    /** The scan of a recompute, named for {@link com.editora.perf.BlockingSites}. */
    public static final String DETECT_SITE = "FoldManager.detect";

    /** Whether a kind scan is in flight: a second command meanwhile is refused. */
    private boolean kindScanBusy;

    /** Counts edits, so a kind scan's answer applies only to the text it was made from. */
    private long editCount;

    /**
     * Runs {@code scan} on a snapshot of the text off the FX thread and {@code apply} with its answer on it, when the
     * text has not changed meanwhile; otherwise scans again (at most three times), then gives up.
     */
    private void scanKind(Function<String, List<Region>> scan, Consumer<List<Region>> apply) {
        if (kindScanBusy) {
            return;
        }
        kindScanBusy = true;
        scanKind(scan, apply, 3);
    }

    private void scanKind(Function<String, List<Region>> scan, Consumer<List<Region>> apply, int triesLeft) {
        long edits = editCount;
        DocumentText text = textSnapshot.get();
        OffFx.then(KIND_SCAN_SITE, () -> scan.apply(text.text()), answer -> {
            if (edits != editCount && triesLeft > 1) {
                scanKind(scan, apply, triesLeft - 1); // typed meanwhile: its lines moved
                return;
            }
            kindScanBusy = false;
            if (edits == editCount && answer.ok()) {
                apply.accept(answer.or(List.of()));
            }
        });
    }

    private int unfoldMarkers(List<Region> markers) {
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        int n = 0;
        for (Region r : markers) {
            // Same phantom-header guard as unfoldAllExcept: a marker region hidden inside a folded
            // ancestor reads as collapsed, and unfolding it would rip the ancestor open.
            if (isCollapsed(r.startLine()) && !area.isFolded(r.startLine())) {
                area.unfoldParagraphs(r.startLine());
                shadeHeader(r.startLine(), false);
                n++;
            }
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (n > 0 && !restoring) {
            foldStateChanged();
        }
        return n;
    }

    /** Folds exactly the given regions (a kind-specific detector's output), skipping collapsed ones. */
    private int foldExactly(List<Region> toFold) {
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        int n = 0;
        for (Region r : toFold) {
            if (!isCollapsed(r.startLine())) {
                area.foldParagraphs(r.startLine(), r.endLine());
                shadeHeader(r.startLine(), true);
                n++;
            }
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (n > 0 && !restoring) {
            foldStateChanged();
        }
        return n;
    }

    /** Collapses the innermost expanded foldable region around the caret; no-op if none applies. */
    public void foldAtCaret() {
        if (waitForRegions(() -> foldAtCaret())) {
            return; // done once the detection in flight lands
        }
        int line = caretLine.getAsInt();
        Region target = null; // innermost (largest startLine) containing, expanded region
        for (Region r : regions) {
            if (r.startLine() <= line
                    && line <= r.endLine()
                    && !isCollapsed(r.startLine())
                    && (target == null || r.startLine() > target.startLine())) {
                target = r;
            }
        }
        if (target != null) {
            fold(target);
        }
    }

    /** Expands the collapsed region at the caret (its header line, or the innermost containing it). */
    public void unfoldAtCaret() {
        if (waitForRegions(() -> unfoldAtCaret())) {
            return; // done once the detection in flight lands
        }
        int line = caretLine.getAsInt();
        Region atHeader = byStart.get(line);
        if (atHeader != null && isCollapsed(atHeader.startLine())) {
            unfold(atHeader.startLine());
            return;
        }
        Region target = null; // innermost containing, collapsed region
        for (Region r : regions) {
            if (r.startLine() <= line
                    && line <= r.endLine()
                    && isCollapsed(r.startLine())
                    && (target == null || r.startLine() > target.startLine())) {
                target = r;
            }
        }
        if (target != null) {
            unfold(target.startLine());
        }
    }

    /** Toggles the region at the caret: expands it if collapsed, otherwise collapses it. */
    public void toggleFoldAtCaret() {
        if (waitForRegions(() -> toggleFoldAtCaret())) {
            return; // done once the detection in flight lands
        }
        int line = caretLine.getAsInt();
        boolean collapsedHere = false;
        for (Region r : regions) {
            if (r.startLine() <= line && line <= r.endLine() && isCollapsed(r.startLine())) {
                collapsedHere = true;
                break;
            }
        }
        if (collapsedHere) {
            unfoldAtCaret();
        } else {
            foldAtCaret();
        }
    }

    /**
     * Folds every region at fold {@code level} (1-based, VS Code {@code editor.foldLevel1..7}): the whole
     * document is expanded first, then each region at depth {@code level - 1} is collapsed — so shallower
     * levels stay open and deeper regions are hidden inside the folds (revealing them when unfolded).
     */
    public void foldLevel(int level) {
        if (waitForRegions(() -> foldLevel(level))) {
            return; // done once the detection in flight lands
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        unfoldEverythingNoFire();
        for (Region r : FoldTree.atLevel(regions, level)) {
            area.foldParagraphs(r.startLine(), r.endLine());
            shadeHeader(r.startLine(), true);
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /** Collapses the innermost region around the caret <b>and</b> every region nested inside it. */
    public void foldRecursivelyAtCaret() {
        if (waitForRegions(() -> foldRecursivelyAtCaret())) {
            return; // done once the detection in flight lands
        }
        Region target = FoldTree.innermostContaining(regions, caretLine.getAsInt());
        if (target == null) {
            return;
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        // Deepest-first: each region is still visible (its parent not yet folded) when we collapse it, so
        // the nested folds are genuinely recorded — unlike foldAll, which only truly folds the outermost.
        List<Region> toFold = new ArrayList<>(FoldTree.descendantsOf(regions, target));
        toFold.add(target);
        toFold.sort((a, b) -> FoldTree.depthOf(regions, b) - FoldTree.depthOf(regions, a));
        for (Region r : toFold) {
            if (!isCollapsed(r.startLine())) {
                area.foldParagraphs(r.startLine(), r.endLine());
                shadeHeader(r.startLine(), true);
            }
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /** Expands the collapsed region around the caret <b>and</b> every region nested inside it. */
    public void unfoldRecursivelyAtCaret() {
        if (waitForRegions(() -> unfoldRecursivelyAtCaret())) {
            return; // done once the detection in flight lands
        }
        int line = caretLine.getAsInt();
        Region target = byStart.get(line);
        if (target == null || !isCollapsed(target.startLine())) {
            target = null;
            for (Region r : regions) { // innermost collapsed region containing the caret
                if (r.startLine() <= line
                        && line <= r.endLine()
                        && isCollapsed(r.startLine())
                        && (target == null || r.startLine() > target.startLine())) {
                    target = r;
                }
            }
        }
        if (target == null) {
            return;
        }
        int topPar = firstVisiblePar();
        int keptCaret = area.getCaretPosition();
        int keptAnchor = area.getAnchor();
        // Shallowest-first: revealing the parent exposes each child header, which is then itself a visible
        // collapsed header we can unfold (the detector lists regions innermost-first, so we must re-order).
        Region root = target;
        List<Region> toUnfold = new ArrayList<>(FoldTree.descendantsOf(regions, root));
        toUnfold.add(root);
        toUnfold.sort((a, b) -> FoldTree.depthOf(regions, a) - FoldTree.depthOf(regions, b));
        for (Region r : toUnfold) {
            if (isCollapsed(r.startLine())) {
                area.unfoldParagraphs(r.startLine());
                shadeHeader(r.startLine(), false);
            }
        }
        keepCaret(keptCaret, keptAnchor);
        restoreViewport(topPar);
        if (!restoring) {
            foldStateChanged();
        }
    }

    /** Reveals the whole document without firing the fold-state callback (used by {@link #foldLevel}). */
    private void unfoldEverythingNoFire() {
        int n = area.getParagraphs().size();
        for (int p = 0; p + 1 < n; p++) {
            if (!area.isFolded(p) && area.isFolded(p + 1)) {
                area.unfoldParagraphs(p);
            }
        }
        for (Region r : regions) {
            shadeHeader(r.startLine(), false);
        }
    }

    private int firstVisiblePar() {
        try {
            return area.firstVisibleParToAllParIndex();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Re-anchors the viewport to the paragraph that was at the top, keeping the view from jumping. */
    private void restoreViewport(int topPar) {
        if (topPar < 0) {
            return;
        }
        int target = nearestVisible(topPar);
        boolean reveal = revealCaret;
        revealCaret = false;
        Platform.runLater(() -> {
            try {
                area.showParagraphAtTop(target);
                if (reveal) {
                    // the view kept, but the kept caret on screen too: a Collapse All then Expand All left its line
                    // just below the view
                    area.requestFollowCaret();
                }
            } catch (RuntimeException ignored) {
                // Viewport not ready; ignore.
            }
        });
    }

    /** Nearest non-folded paragraph at or above {@code par}. */
    private int nearestVisible(int par) {
        int p = Math.max(0, Math.min(par, area.getParagraphs().size() - 1));
        while (p > 0 && area.isFolded(p)) {
            p--;
        }
        return p;
    }

    /** Header line indices of every currently collapsed region, for persistence. */
    public List<Integer> collapsedStartLines() {
        List<Integer> out = new ArrayList<>();
        for (Region r : regions) {
            if (isCollapsed(r.startLine())) {
                out.add(r.startLine());
            }
        }
        List<Integer> pending = pendingCollapsed;
        if (pending != null) { // a restore still detecting: its folds are saved as they will be applied
            for (int line : pending) {
                if (!out.contains(line)) {
                    out.add(line);
                }
            }
            Collections.sort(out);
        }
        return out;
    }

    /** Re-applies previously saved collapsed regions (by header line) without firing change events. */
    public void applyCollapsedStartLines(List<Integer> startLines) {
        if (startLines == null || startLines.isEmpty()) {
            return;
        }
        if (deferRestore()) {
            restoreDeferred(startLines);
            return;
        }
        restoring = true;
        try {
            recompute();
        } finally {
            restoring = false;
        }
        collapseRestored(startLines);
    }

    /**
     * Restores manual ranges and collapsed headers with one region recomputation instead of two. That
     * recomputation runs in the background and the collapsed headers are applied when its regions arrive;
     * anything that needs them sooner computes them on demand ({@link #collapsedStartLines},
     * {@link #unfoldContaining}, the fold commands).
     */
    public void restore(List<Region> manual, List<Integer> collapsedStartLines) {
        manualRegions = manual == null || manual.isEmpty() ? List.of() : List.copyOf(manual);
        if (deferRestore()) {
            restoreDeferred(collapsedStartLines);
            return;
        }
        recompute();
        if (collapsedStartLines != null && !collapsedStartLines.isEmpty()) {
            collapseRestored(collapsedStartLines);
        }
    }

    private void collapseRestored(List<Integer> startLines) {
        restoring = true;
        try {
            for (Region r : regions) {
                if (startLines.contains(r.startLine()) && !isCollapsed(r.startLine())) {
                    area.foldParagraphs(r.startLine(), r.endLine());
                    shadeHeader(r.startLine(), true);
                }
            }
        } finally {
            restoring = false;
        }
    }

    /**
     * Shades (or clears) the folded region's header line so a collapsed block is visible at a glance.
     *
     * <p>No-ops when the line already carries the wanted style. {@code setParagraphStyle} is a styled-document
     * mutation (it rebuilds the paragraph and emits a rich change), not a cheap property write, and the
     * fold-all/unfold-all commands clear the shade on <em>every</em> region in the file — thousands in a large
     * source file, almost none of which were ever shaded. Measured on {@code EditorBuffer.java}, the unguarded
     * clear was the single biggest cost of {@code unfoldAll} (and so of entering Simple UI mode, which unfolds
     * every open buffer).
     */
    private void shadeHeader(int line, boolean folded) {
        if (line < 0 || line >= area.getParagraphs().size()) {
            return;
        }
        Collection<String> want = folded ? List.of("fold-header-line") : List.of();
        Collection<String> have = area.getParagraph(line).getParagraphStyle();
        if (have != null && have.size() == want.size() && have.containsAll(want)) {
            return;
        }
        area.setParagraphStyle(line, want);
    }

    /**
     * A gutter graphic factory: an optional right-aligned line number plus a fold chevron on lines
     * that begin a foldable region. Clicking the chevron toggles that region.
     */
    public IntFunction<Node> gutterFactory(boolean showLineNumbers) {
        return gutterFactory(showLineNumbers, false);
    }

    /** {@link #gutterFactory(boolean)} for the main view, or for the split's {@code second} one. */
    public IntFunction<Node> gutterFactory(boolean showLineNumbers, boolean second) {
        lastLineDigits = digits(lineCount());
        return idx -> buildGutter(idx, showLineNumbers, second);
    }

    /**
     * Keeps a press on a gutter control from also being a press on the text. The gutter is a paragraph
     * graphic <em>inside</em> the area, so a press that bubbles out of it reaches the area's own handlers,
     * which move the caret to that row and drop the selection and any extra carets — toggling a breakpoint
     * or a fold must not cost you your place. The click itself is a separate event and still arrives. One
     * shared handler: gutter rows are rebuilt as cells recycle.
     */
    private static final EventHandler<MouseEvent> OWN_POINTER = e -> {
        var type = e.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            // The press it swallows was also what focused the editor; keep that, in whichever view this is.
            for (Node n = (Node) e.getSource(); n != null; n = n.getParent()) {
                if (n instanceof CodeArea view) {
                    view.requestFocus();
                    break;
                }
            }
        }
        if (type == MouseEvent.MOUSE_PRESSED
                || type == MouseEvent.MOUSE_DRAGGED
                || type == MouseEvent.MOUSE_RELEASED
                || type == MouseEvent.DRAG_DETECTED) {
            e.consume();
        }
    };

    private static void ownPointer(Node control) {
        control.addEventHandler(MouseEvent.ANY, OWN_POINTER);
    }

    /** The style class of a line number showing the Run to Here arrow. */
    static final String RUN_TO_HERE_CLASS = "run-to-here";

    /**
     * IntelliJ's Run to Cursor in the gutter: while paused, a hovered line number turns into an arrow (its width kept,
     * so the text does not move) and a click on it runs to the line. Only an armed number keeps the press from the
     * text; any other click on a number goes on to the editor as before.
     */
    private void runToHere(Label lineNo, int idx) {
        lineNo.setUserData(idx);
        lineNo.addEventHandler(MouseEvent.ANY, runToHereMouse);
    }

    /**
     * The one handler every line number's Run to Here goes through (rows are rebuilt as cells recycle, so none is made
     * per row); the row's line is the number's user data.
     */
    private final EventHandler<MouseEvent> runToHereMouse = e -> {
        if (!(e.getSource() instanceof Label lineNo) || !(lineNo.getUserData() instanceof Integer idx)) {
            return;
        }
        var type = e.getEventType();
        boolean armed = lineNo.getStyleClass().contains(RUN_TO_HERE_CLASS);
        if (type == MouseEvent.MOUSE_ENTERED) {
            if (runToHereAt.test(idx)) {
                armRunToHere(lineNo, idx);
            }
        } else if (type == MouseEvent.MOUSE_EXITED) {
            disarmRunToHere(lineNo);
        } else if (armed && type == MouseEvent.MOUSE_PRESSED) {
            e.consume(); // the press is the arrow's: the caret stays where it is
        } else if (armed && type == MouseEvent.MOUSE_CLICKED && e.getButton() == MouseButton.PRIMARY) {
            disarmRunToHere(lineNo);
            onRunToHere.accept(idx, e.isShiftDown());
            e.consume();
        }
    };

    private void armRunToHere(Label lineNo, int idx) {
        if (lineNo.getStyleClass().contains(RUN_TO_HERE_CLASS)) {
            return;
        }
        lineNo.getStyleClass().add(RUN_TO_HERE_CLASS);
        lineNo.setContentDisplay(ContentDisplay.CENTER); // over the number: its width stays
        lineNo.setGraphic(runToHereGlyph());
        lineNo.setCursor(Cursor.HAND);
        Tooltip tip = runToHereTip;
        if (tip == null) {
            tip = ControlNames.tooltip();
            runToHereTip = tip;
        }
        tip.setText(runToHereTooltip.apply(idx));
        Tooltip.install(lineNo, tip);
    }

    private void disarmRunToHere(Label lineNo) {
        if (!lineNo.getStyleClass().remove(RUN_TO_HERE_CLASS)) {
            return;
        }
        lineNo.setGraphic(null);
        lineNo.setCursor(null);
        if (runToHereTip != null) {
            Tooltip.uninstall(lineNo, runToHereTip);
        }
    }

    /** The Run to Here arrow drawn over a hovered line number: the execution arrow's shape, in the accent colour. */
    static Node runToHereGlyph() {
        SVGPath svg = new SVGPath();
        svg.setContent(EXEC_ARROW_PATH);
        svg.getStyleClass().add("run-to-here-arrow");
        svg.setScaleX(0.55);
        svg.setScaleY(0.55);
        return new Group(svg);
    }

    /**
     * One gutter row. A folded paragraph's cell is laid out at zero height, but the line-number Label doesn't
     * clip to it, so the hidden lines' numbers would overflow and stack into a smear on the fold-header row:
     * the row clips to its own bounds so a collapsed (0-height) cell shows nothing. The clip follows the row's
     * size from {@code layoutChildren} — a resize marks the row for layout — rather than through two property
     * bindings, which Flowless would allocate and later tear down for every rebuilt cell.
     */
    private static final class GutterRow extends HBox {
        private final Rectangle clip = new Rectangle();

        GutterRow() {
            getStyleClass().add("fold-gutter");
            setAlignment(Pos.CENTER_RIGHT);
            setClip(clip);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            clip.setWidth(getWidth());
            clip.setHeight(getHeight());
        }
    }

    /** The padded line-number strings of this gutter's rows (see {@link LineNumberText}). FX-thread only. */
    private final LineNumberText lineNumberText = new LineNumberText();

    private Node buildGutter(int idx, boolean showLineNumbers, boolean second) {
        HBox box = new GutterRow();
        // The gutter itself is deliberately NOT clickable: a whole-gutter click used to toggle a bookmark,
        // which misfired constantly on the narrow breakpoint / Run targets sitting inside it (a slightly-off
        // click on the ▶ or the breakpoint strip added a stray bookmark instead). Bookmarks are added from
        // the command palette (`bookmarks.toggle`) or the editor right-click menu; only the individual
        // slots below (breakpoint, Run, blame, fold chevron) handle clicks, each on its own glyph/strip.

        // Blame "Annotate" column (leftmost, IntelliJ-style): a fixed-width per-line author + date with an
        // age-heatmap background tint, a hover tooltip (full commit), and click → show that line's commit.
        // The slot is reserved on every row while blame is on, so toggling it shifts the editor right as a
        // block (like IntelliJ) and the line numbers stay aligned.
        if (blameEnabled.getAsBoolean()) {
            box.getChildren().add(buildBlameSlot(idx));
        }

        // Breakpoint strip (leftmost), reserved on every row only while debugging is enabled. Clicking
        // anywhere in the strip toggles a breakpoint. The red dot is drawn only on breakpointed lines.
        if (breakpointsEnabled.getAsBoolean()) {
            StackPane bpSlot = new StackPane();
            bpSlot.getStyleClass().add("breakpoint-slot");
            bpSlot.setMinWidth(BREAKPOINT_SLOT_WIDTH);
            bpSlot.setPrefWidth(BREAKPOINT_SLOT_WIDTH);
            bpSlot.setMaxWidth(BREAKPOINT_SLOT_WIDTH);
            bpSlot.setMaxHeight(Double.MAX_VALUE);
            bpSlot.setCursor(Cursor.HAND);
            if (isBreakpoint.test(idx)) {
                bpSlot.getChildren().add(breakpointMarker(breakpointClass.apply(idx)));
                String bpTip = breakpointTooltip.apply(idx);
                if (bpTip != null && !bpTip.isEmpty()) {
                    LazyTooltip.install(bpSlot, () -> bpTip);
                }
                final int bpIdx = idx;
                bpSlot.setOnContextMenuRequested(e -> {
                    onBreakpointMenu.accept(bpIdx, e);
                    e.consume();
                });
            }
            if (isExecutionLine.test(idx)) {
                bpSlot.getChildren().add(executionArrow());
            }
            ownPointer(bpSlot);
            bpSlot.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY) {
                    (e.isShiftDown() ? onBreakpointShiftClick : onBreakpointToggle).accept(idx);
                    e.consume();
                }
            });
            box.getChildren().add(bpSlot);
        }

        // A fixed-width bookmark slot is reserved on EVERY row, so toggling a bookmark only fills/empties
        // the slot and never changes the gutter width — which would otherwise shift that line's text
        // indentation rightward (the paragraph graphic's width is the text's left inset). The glyph
        // itself is created only for bookmarked lines, so unbookmarked rows allocate just an empty slot — a
        // bare Region, not a Pane: a StackPane's children list, alignment and margin bookkeeping would be
        // built for every row only to stay empty.
        javafx.scene.layout.Region bookmarkSlot;
        Supplier<CodeArea> follows = focusedView;
        CodeArea followed = follows == null ? null : follows.get();
        // drawn in the view whose caret it follows only: both views of a split drew it
        String bulb = followed != null && (second ? followed == area : followed == secondView.get())
                ? null
                : bulbClass.apply(idx);
        if (bulb != null) {
            Node marker = bulbMarker(bulb);
            final int bulbIdx = idx;
            // A button to a screen reader too (it was announced as nothing, EV4); from the keyboard, the code
            // actions command opens the same list.
            PressablePane slot = new PressablePane(() -> onBulb.accept(bulbIdx), false);
            slot.getChildren().add(marker);
            slot.setCursor(Cursor.HAND);
            LazyTooltip.install(slot, bulbTooltip::get, null);
            slot.setAccessibleText(bulbTooltip.get());
            ownPointer(slot);
            bookmarkSlot = slot;
        } else if (isBookmarked.test(idx)) {
            bookmarkSlot = new StackPane(bookmarkMarker());
        } else {
            bookmarkSlot = new javafx.scene.layout.Region();
        }
        bookmarkSlot.getStyleClass().add("bookmark-slot");
        bookmarkSlot.setMinWidth(BOOKMARK_SLOT_WIDTH);
        bookmarkSlot.setPrefWidth(BOOKMARK_SLOT_WIDTH);
        bookmarkSlot.setMaxWidth(BOOKMARK_SLOT_WIDTH);
        box.getChildren().add(bookmarkSlot);

        // (Personal-Notes markers are drawn inline at the note's start by NoteHighlightOverlay, not in the
        // gutter — see EditorBuffer's note overlay.)

        // Run slot (compact source files only): sits just to the LEFT of the line number, with a clickable
        // green play glyph on the top-level main line — IntelliJ-style. Reserved per-row (like the bookmark
        // slot) so the glyph never shifts that line's text; only present for compact files, so other files'
        // gutters are unaffected.
        if (runEnabled.getAsBoolean()) {
            StackPane runSlot = new StackPane();
            runSlot.getStyleClass().add("run-slot");
            runSlot.setAlignment(Pos.CENTER_RIGHT); // hug the line number rather than centering with dead space
            runSlot.setMinWidth(RUN_SLOT_WIDTH);
            runSlot.setPrefWidth(RUN_SLOT_WIDTH);
            runSlot.setMaxWidth(RUN_SLOT_WIDTH);
            if (isRunLine.test(idx)) {
                Node marker = runGlyph(runExtraClass.apply(idx));
                marker.setCursor(Cursor.HAND);
                String runTip = runTooltip.apply(idx);
                if (runTip != null && !runTip.isBlank()) {
                    LazyTooltip.install(marker, () -> runTip, null);
                }
                final int runIdx = idx;
                ownPointer(marker);
                marker.setOnMouseClicked(e -> {
                    if (e.getButton() == MouseButton.PRIMARY) {
                        onRun.accept(runIdx);
                        e.consume();
                    }
                });
                runSlot.getChildren().add(marker);
            }
            box.getChildren().add(runSlot);
        }

        // Plugin marks (plugin API level 2): a decorator's shape in a theme tint, just before the line number.
        // Reserved on every row while a plugin marks a line here, so a mark coming or going never shifts the text.
        if (pluginMarksEnabled.getAsBoolean()) {
            StackPane slot = new StackPane();
            slot.getStyleClass().add("plugin-mark-slot");
            slot.setMinWidth(PLUGIN_MARK_SLOT_WIDTH);
            slot.setPrefWidth(PLUGIN_MARK_SLOT_WIDTH);
            slot.setMaxWidth(PLUGIN_MARK_SLOT_WIDTH);
            GutterGlyph glyph = pluginMarkAt.apply(idx);
            if (glyph != null) {
                slot.getChildren().add(pluginMarkNode(glyph));
                String tip = glyph.tooltip();
                if (tip != null && !tip.isBlank()) {
                    LazyTooltip.install(slot, () -> tip, null);
                }
                if (glyph.clickable()) {
                    slot.setCursor(Cursor.HAND);
                    ownPointer(slot);
                    slot.setOnMouseClicked(e -> {
                        if (e.getButton() == MouseButton.PRIMARY) {
                            onPluginMarkClick.accept(idx);
                            e.consume();
                        }
                    });
                }
            }
            box.getChildren().add(slot);
        }

        if (showLineNumbers) {
            Label lineNo = new Label();
            lineNo.getStyleClass().add("lineno");
            lineNo.setAlignment(Pos.CENTER_RIGHT);
            // Set the text directly from the live (O(1)) paragraph count rather than a per-row reactive
            // binding — the binding's subscribe/unsubscribe churn as cells recycle was a measurable cost
            // on every scroll (a layout-forced scroll sweep over README.md was ~12-21% faster without it).
            // Padding re-pads via repadVisibleLineNumbers() only when the digit width of the line count
            // actually changes (a power-of-10 crossing — rare), not per row. The padded string comes from a
            // per-gutter cache, so a rebuilt cell (every edited paragraph) formats nothing.
            int number = lineNumberAt.applyAsInt(idx);
            int width = digits(lineCount());
            lineNo.setText(
                    number == 0
                            ? lineNumberText.blank(width)
                            : lineNumberText.padded(number < 0 ? idx + 1 : number, width));
            if (breakpointsEnabled.getAsBoolean()) {
                runToHere(lineNo, idx);
            }
            box.getChildren().add(lineNo);
        }

        // The chevron column is reserved on every row, but only a fold-start line gets the Label: a Label is
        // a Control with a skin and a Text child, and nine rows in ten would build one to show a space. The
        // rest get a bare Region that the stylesheet gives the same width (.fold-chevron-slot).
        if (!byStart.containsKey(idx)) { // no Optional per row: this runs for every rebuilt cell
            javafx.scene.layout.Region slot = new javafx.scene.layout.Region();
            slot.getStyleClass().add("fold-chevron-slot");
            box.getChildren().add(slot);
        } else {
            Label chevron = new Label(isCollapsed(idx) ? "▸" : "▾"); // ▸ / ▾
            chevron.getStyleClass().add("fold-chevron");
            chevron.setCursor(Cursor.HAND);
            ownPointer(chevron);
            chevron.setOnMouseClicked(e -> {
                if (isCollapsed(idx)) {
                    unfold(idx);
                } else {
                    // Resolved now, not when this row was built: a header's graphic is only rebuilt when its
                    // fold-START status changes, so a block that grew since would fold at its old extent.
                    regionStartingAt(idx).ifPresent(this::fold);
                }
                e.consume(); // a fold click is not a text click
            });
            box.getChildren().add(chevron);
        }

        // Coverage: a thin stripe before the change bar, green where the line ran, amber where it ran in part and
        // red where it never ran; the slot is reserved on every row while a report speaks of the file.
        if (coverageEnabled.getAsBoolean()) {
            String cls = coverageClass.apply(idx);
            StackPane mark = new StackPane();
            mark.getStyleClass().add("coverage-mark");
            mark.setMinWidth(COVERAGE_SLOT_WIDTH);
            mark.setPrefWidth(COVERAGE_SLOT_WIDTH);
            mark.setMaxWidth(COVERAGE_SLOT_WIDTH);
            mark.setMaxHeight(Double.MAX_VALUE);
            if (cls != null) {
                mark.getStyleClass().add(cls);
                if (coverageStale.getAsBoolean()) {
                    mark.getStyleClass().add("coverage-stale");
                }
                String tip = coverageTooltip.apply(idx);
                if (tip != null && !tip.isBlank()) {
                    LazyTooltip.install(mark, () -> tip, null);
                }
            }
            box.getChildren().add(mark);
        }

        // Agent change: an amber stripe for a line an agent changed that you have not reviewed (a wedge on the row's
        // top
        // edge for lines it removed above), beside the Git bar; a click opens the change with Keep and Undo.
        if (agentEnabled.getAsBoolean()) {
            String cls = agentClass.apply(idx);
            StackPane agentBar = new StackPane();
            agentBar.getStyleClass().add("agent-change-bar");
            double width = cls == null ? CHANGE_SLOT_WIDTH : CHANGE_HIT_WIDTH;
            agentBar.setMinWidth(width);
            agentBar.setPrefWidth(width);
            agentBar.setMaxWidth(width);
            agentBar.setMaxHeight(Double.MAX_VALUE);
            if (cls != null) {
                agentBar.getStyleClass().add(cls);
                HBox.setMargin(agentBar, new Insets(0, 0, 0, CHANGE_SLOT_WIDTH - CHANGE_HIT_WIDTH));
                if (cls.equals("agent-change-deleted")) {
                    Polygon wedge = new Polygon(0, 0, CHANGE_HIT_WIDTH, 0, CHANGE_HIT_WIDTH, CHANGE_HIT_WIDTH);
                    wedge.getStyleClass().add("agent-change-wedge");
                    StackPane.setAlignment(wedge, Pos.TOP_RIGHT);
                    agentBar.getChildren().add(wedge);
                }
                ownPointer(agentBar);
                agentBar.setOnMouseClicked(e -> {
                    if (e.getButton() == MouseButton.PRIMARY) {
                        onAgentClick.accept(idx);
                        e.consume();
                    }
                });
                String tip = agentTooltip.apply(idx);
                if (tip != null && !tip.isBlank()) {
                    LazyTooltip.install(agentBar, () -> tip, null);
                }
            }
            box.getChildren().add(agentBar);
        }

        // Git change bar: a thin full-height stripe at the gutter's inner edge (next to the text),
        // IntelliJ-style. The slot is reserved on every row while tracking is on, so a bar
        // appearing/disappearing never shifts the line's text indentation.
        if (changeBarsEnabled.getAsBoolean()) {
            String cls = changeClass.apply(idx);
            StackPane bar = new StackPane();
            bar.getStyleClass().add("git-change-bar");
            // A marked row's bar is wider than the slot it paints in: 3 px is not something a mouse lands
            // on. The extra width reaches back over the fold column's padding (a negative margin, so the
            // row's width — the text's left inset — is the same with and without a bar).
            double width = cls == null ? CHANGE_SLOT_WIDTH : CHANGE_HIT_WIDTH;
            bar.setMinWidth(width);
            bar.setPrefWidth(width);
            bar.setMaxWidth(width);
            bar.setMaxHeight(Double.MAX_VALUE);
            if (cls != null) {
                bar.getStyleClass().add(cls);
                HBox.setMargin(bar, new Insets(0, 0, 0, CHANGE_SLOT_WIDTH - CHANGE_HIT_WIDTH));
                if (cls.equals("git-deleted")) {
                    // Lines were removed *above* this one: a corner flag on the row's top edge, against the
                    // text, not a full-height stripe that reads as "this line changed".
                    Polygon wedge = new Polygon(0, 0, CHANGE_HIT_WIDTH, 0, CHANGE_HIT_WIDTH, CHANGE_HIT_WIDTH);
                    wedge.getStyleClass().add("git-deleted-wedge");
                    StackPane.setAlignment(wedge, Pos.TOP_RIGHT);
                    bar.getChildren().add(wedge);
                }
                ownPointer(bar);
                bar.setOnMouseClicked(e -> {
                    if (e.getButton() == MouseButton.PRIMARY) {
                        onChangeClick.accept(idx);
                        e.consume();
                    }
                });
            }
            String hunk = changeTooltip.apply(idx);
            if (hunk != null && !hunk.isBlank()) {
                LazyTooltip.install(bar, () -> hunk, "git-diff-tooltip");
            }
            box.getChildren().add(bar);
        }
        return box;
    }

    /**
     * The age-heatmap backgrounds, one per distinct tint. An inline style string is parsed by the CSS engine
     * for every cell that carries it, and blame puts one on every row scrolled into view; the tints are a
     * few dozen values per file, so each is resolved once. FX-thread only.
     */
    private static final Map<String, Background> BLAME_TINTS = new HashMap<>();

    /** The cached {@link Background} for a heatmap colour, or {@code null} when it is not a plain colour. */
    static @Nullable Background blameTint(String web) {
        Background tint = BLAME_TINTS.get(web);
        if (tint == null) {
            try {
                tint = new Background(new BackgroundFill(Color.web(web), CornerRadii.EMPTY, Insets.EMPTY));
            } catch (RuntimeException notAPlainColour) {
                return null;
            }
            if (BLAME_TINTS.size() >= 1024) {
                BLAME_TINTS.clear(); // a different file's range of ages; the cache only needs the current ones
            }
            BLAME_TINTS.put(web, tint);
        }
        return tint;
    }

    /**
     * Builds the leftmost blame "Annotate" cell for a row: a fixed-width author (left, ellipsized) + date
     * (right) with an age-heatmap background, a full-commit hover tooltip, and click → show that line's
     * commit. A blank slot of the same width is returned for an empty / not-yet-loaded row so the column
     * width — and thus the line-number alignment — stays constant across rows.
     */
    private Node buildBlameSlot(int idx) {
        double w = Math.max(0, blameColumnWidth.getAsDouble());
        HBox slot = new HBox();
        slot.getStyleClass().add("blame-slot");
        slot.setMinWidth(w);
        slot.setPrefWidth(w);
        slot.setMaxWidth(w);
        slot.setMaxHeight(Double.MAX_VALUE);
        slot.setAlignment(Pos.CENTER_LEFT);
        BlameInfo info = blameInfo.apply(idx);
        if (info == null || info.isEmpty()) {
            return slot; // reserve the column on blank/unloaded rows so nothing shifts
        }
        if (info.bg() != null && !info.bg().isBlank()) {
            Background tint = blameTint(info.bg());
            if (tint != null) {
                slot.setBackground(tint);
            } else {
                slot.setStyle("-fx-background-color: " + info.bg() + ";"); // not a plain colour: let CSS parse it
            }
        }
        Label author = new Label(info.author());
        author.getStyleClass().add("blame-author");
        author.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(author, Priority.ALWAYS);
        Label date = new Label(info.date());
        date.getStyleClass().add("blame-date");
        slot.getChildren().addAll(author, date);
        if (info.tooltip() != null && !info.tooltip().isBlank()) {
            LazyTooltip.install(slot, info::tooltip, "blame-tooltip");
        }
        slot.setCursor(Cursor.HAND);
        final int blameIdx = idx;
        ownPointer(slot);
        slot.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                onBlameClick.accept(blameIdx);
                e.consume();
            }
        });
        return slot;
    }

    /** The lightbulb glyph (Material "lightbulb"), colored by {@code .bulb-marker} and {@code kind}. */
    private static Node bulbMarker(String kind) {
        SVGPath svg = new SVGPath();
        String bulb = "M9 21c0 .55.45 1 1 1h4c.55 0 1-.45 1-1v-1H9v1zm3-19C8.14 2 5 5.14 5 9c0 2.38 1.19 4.47 3 "
                + "5.74V17c0 .55.45 1 1 1h6c.55 0 1-.45 1-1v-2.26c1.81-1.27 3-3.36 3-5.74 0-3.86-3.14-7-7-7z";
        // the fix bulb has a "!" cut out of it, as IntelliJ's quick-fix bulb does: not told apart by colour alone (EV4)
        svg.setContent("fix".equals(kind) ? bulb + "M11 5h2v5.5h-2zM11 11.5h2v2h-2z" : bulb);
        svg.setFillRule(FillRule.EVEN_ODD);
        svg.getStyleClass().addAll("bulb-marker", kind);
        svg.setScaleX(0.6); // as large as the 12 px bookmark column allows: 8 by 11 was hard to see (EV4)
        svg.setScaleY(0.6);
        return new Group(svg);
    }

    /** A small bookmark glyph for the gutter (Material "bookmark"); colored via the {@code .bookmark-marker}
     *  CSS class (an SVG fill). Display only — it has no click behavior. Map cards draw it too. */
    public static Node bookmarkMarker() {
        SVGPath svg = new SVGPath();
        svg.setContent("M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2z");
        svg.getStyleClass().add("bookmark-marker");
        svg.setScaleX(0.55);
        svg.setScaleY(0.55);
        return new Group(svg); // Group bounds reflect the scaled glyph, so the gutter stays narrow
    }

    /** A small green play glyph (Material "play_arrow") for the gutter Run marker + the Run menu item;
     *  colored via the {@code .run-marker} CSS class. Returned in a {@link Group} so its bounds reflect
     *  the scaled size and the gutter stays narrow. */
    public static Node runGlyph() {
        return runGlyph(null);
    }

    /** {@code extraClass} (e.g. {@code test-run-marker}) tints/distinguishes the glyph; null for the plain ▶. */
    public static Node runGlyph(@Nullable String extraClass) {
        SVGPath svg = new SVGPath();
        svg.setContent(HTTP_RUNNING_CLASS.equals(extraClass) ? STOP_GLYPH_PATH : RUN_GLYPH_PATH);
        svg.getStyleClass().add("run-marker");
        if (extraClass != null) {
            svg.getStyleClass().add(extraClass);
        }
        svg.setScaleX(1.217); // 20% bigger than before (1.014) so the Run target is easier to click
        svg.setScaleY(1.217);
        return new Group(svg);
    }

    /** A small filled red dot for the gutter breakpoint marker; colored via {@code .breakpoint-marker}.
     *  {@code extraClass} (e.g. {@code conditional}/{@code logpoint}/{@code disabled}, space-separated when
     *  there are several) tweaks the look. */
    public static Node breakpointMarker(@Nullable String extraClass) {
        List<String> kinds = extraClass == null || extraClass.isEmpty() ? List.of() : List.of(extraClass.split(" "));
        SVGPath svg = new SVGPath();
        svg.setContent(kinds.contains("logpoint") ? LOGPOINT_GLYPH_PATH : BREAKPOINT_GLYPH_PATH);
        svg.getStyleClass().add("breakpoint-marker");
        for (String one : kinds) { // a kind and/or the live-session state
            svg.getStyleClass().add("breakpoint-" + one);
        }
        svg.setScaleX(0.5);
        svg.setScaleY(0.5);
        boolean conditional = kinds.contains("conditional");
        boolean lambda = kinds.contains("lambda");
        boolean method = kinds.contains("method");
        boolean field = kinds.contains("field");
        boolean recording = kinds.contains("recording");
        boolean triggered = kinds.contains("triggered");
        if (!conditional && !lambda && !method && !field && !recording && !triggered && !kinds.contains("temporary")) {
            return new Group(svg);
        }
        // An arrow in: a method breakpoint; an eye: a field watchpoint (their colour says a condition). "=" over the
        // dot: a condition, readable without telling colours apart; "λ" one that stops in lambdas; a ring one that
        // records and goes on; "1" temporary; an hourglass one that waits for another breakpoint (first: it does not
        // stop at all until then).
        SVGPath mark = new SVGPath();
        mark.setContent(
                method
                        ? METHOD_MARK_PATH
                        : field
                                ? FIELD_MARK_PATH
                                : triggered
                                        ? TRIGGERED_MARK_PATH
                                        : conditional
                                                ? CONDITION_MARK_PATH
                                                : lambda
                                                        ? LAMBDA_MARK_PATH
                                                        : recording ? RECORDING_MARK_PATH : TEMPORARY_MARK_PATH);
        if (field || recording) {
            mark.setFillRule(FillRule.EVEN_ODD); // the pupil is a hole in the eye
        }
        mark.getStyleClass().add("breakpoint-condition-mark");
        if (kinds.contains("muted")) {
            mark.getStyleClass().add("breakpoint-muted"); // faded with its dot
        }
        mark.setScaleX(0.5);
        mark.setScaleY(0.5);
        return new Group(svg, mark); // both scale about (12, 12), the centre of the 24-unit glyph box
    }

    /** The execution-point arrow (the debugger is stopped on this line), drawn over any breakpoint glyph. */
    public static Node executionArrow() {
        SVGPath svg = new SVGPath();
        svg.setContent(EXEC_ARROW_PATH);
        svg.getStyleClass().add("exec-arrow");
        svg.setScaleX(0.55);
        svg.setScaleY(0.55);
        return new Group(svg);
    }

    /**
     * The collapsed region rendered from the editor's already-applied style spans, capped at
     * {@link #PREVIEW_LINES}. Reading those spans is both cheaper and safer than re-tokenizing on the FX
     * thread: TextMate grammars are shared with the background highlighter and are not thread-safe.
     */
    public Node foldPreviewGraphic(Region region) {
        int total = area.getParagraphs().size();
        int last = Math.min(region.endLine(), region.startLine() + PREVIEW_LINES - 1);
        VBox lines = new VBox();
        lines.getStyleClass().add("fold-preview-content");
        lines.setStyle("-fold-preview-foreground: " + hex(previewForeground) + ";");
        if (area.getScene() != null) {
            // A Tooltip owns a separate popup scene, so it cannot inherit the editor theme. Copy the live
            // scene's app, syntax, and selected editor-theme stylesheets onto the graphic itself.
            lines.getStylesheets().setAll(area.getScene().getStylesheets());
        }
        for (int p = region.startLine(); p <= last && p < total; p++) {
            lines.getChildren().add(styledLine(p));
        }
        if (region.endLine() > last) {
            lines.getChildren().add(textRun("…", null));
        }
        return lines;
    }

    /** One logical line split into the same styled text runs the editor displays. */
    private HBox styledLine(int paragraph) {
        HBox line = new HBox();
        String raw = area.getParagraph(paragraph).getText();
        StyleSpans<Collection<String>> spans;
        try {
            spans = area.getStyleSpans(paragraph);
        } catch (RuntimeException ex) {
            spans = null; // a transient styling mismatch must not make the fold preview disappear
        }
        if (spans == null) {
            line.getChildren().add(textRun(raw, null));
            return line;
        }
        int pos = 0;
        for (StyleSpan<Collection<String>> span : spans) {
            if (pos >= raw.length()) {
                break;
            }
            int end = Math.min(raw.length(), pos + span.getLength());
            if (end > pos) {
                line.getChildren().add(textRun(raw.substring(pos, end), span.getStyle()));
            }
            pos = end;
        }
        if (pos < raw.length()) {
            line.getChildren().add(textRun(raw.substring(pos), null));
        }
        if (line.getChildren().isEmpty()) {
            // Preserve blank logical lines. An empty Text has no layout height and would collapse the row.
            line.getChildren().add(textRun("\u200b", null));
        }
        return line;
    }

    private static Text textRun(String value, @Nullable Collection<String> styles) {
        Text text = new Text(value);
        text.getStyleClass().add("text");
        if (styles != null) {
            text.getStyleClass().addAll(styles);
        }
        return text;
    }

    /**
     * Digit width the line-number gutter pads to. This is the source of the gutter's (and thus each line's
     * text-indent) width, so we clamp it to a {@link #MIN_LINE_DIGITS} floor: a file of &lt;10 lines still
     * reserves 2-digit width, so adding the 10th line no longer widens the gutter and shifts the text
     * rightward. (Crossing a higher power of ten — 99→100 — still steps once, matching VS Code/IntelliJ.)
     */
    private static int digits(int total) {
        return Math.max(MIN_LINE_DIGITS, rawDigits(total));
    }

    /** Number of decimal digits needed for {@code total} (>= 1). */
    private static int rawDigits(int total) {
        return (int) Math.floor(Math.log10(Math.max(1, total))) + 1;
    }
}
