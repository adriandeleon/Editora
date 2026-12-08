package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Polygon;
import javafx.scene.text.Font;

import com.editora.editor.LazyTooltip;
import com.editora.editor.PressablePane;
import com.editora.editor.fold.FoldManager;
import com.editora.run.MainMethodScanner;
import com.editora.test.JavaTestScanner;
import com.editora.test.TestSourceLocator;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The gutter of a Project Map card: beside each line's number, what the editor's gutter
 * shows there — a breakpoint (a click in the strip sets or removes one), a bookmark, a ▶ that runs a JUnit test or a
 * Java {@code main} method, and the Git change bar. Every line here is a 0-based line of the card's file; a
 * declaration card starts at its first line. Each column is there only when it has something to say for the file, so
 * a card of a file with none of them keeps a gutter of numbers.
 */
final class MapCardGutter {

    static final double BREAKPOINT_WIDTH = 14;
    static final double BOOKMARK_WIDTH = 12;
    static final double RUN_WIDTH = 13;
    static final double BAR_WIDTH = 3;
    /** The coverage stripe's width, as the editor's. */
    static final double COVERAGE_WIDTH = 4;
    /** A marked bar's width to the mouse; it paints its inner {@link #BAR_WIDTH}, as the editor's does. */
    static final double BAR_HIT_WIDTH = 8;

    /** A breakpoint's glyph on a line: its classes (as the editor's gutter has them; null: a plain one) and hover. */
    record Breakpoint(@Nullable String classes, String tooltip) {}

    /** What a line's ▶ runs: a JUnit test class or method, or a Java {@code main} method. */
    record Run(JavaTestScanner.@Nullable TestTarget test, MainMethodScanner.@Nullable MainMethod main) {
        /** The ▶'s hover text, as the editor's gutter words it. */
        String tooltip() {
            if (main != null) {
                return tr("editmenu.runMainTooltip", TestSourceLocator.simpleName(main.fqn()));
            }
            if (test == null) {
                return "";
            }
            return test.methodName() == null
                    ? tr("testrunner.gutter.runClass", TestSourceLocator.displayName(test.className()))
                    : tr("testrunner.gutter.runMethod", test.methodName());
        }
    }

    /**
     * A file's marks: whether a breakpoint may be set in it (the strip is there), its breakpoints and bookmarks by
     * line, and whether its JUnit tests and {@code main} methods can be run from here.
     */
    record Marks(
            boolean breakpointsOn,
            Map<Integer, Breakpoint> breakpoints,
            Set<Integer> bookmarks,
            boolean tests,
            boolean mains,
            Map<Integer, String> coverage,
            boolean coverageStale) {
        static final Marks NONE = new Marks(false, Map.of(), Set.of(), false, false);

        Marks {
            breakpoints = Map.copyOf(breakpoints);
            bookmarks = Set.copyOf(bookmarks);
            coverage = Map.copyOf(coverage);
        }

        /** With coverage from a report no older than the file. */
        Marks(
                boolean breakpointsOn,
                Map<Integer, Breakpoint> breakpoints,
                Set<Integer> bookmarks,
                boolean tests,
                boolean mains,
                Map<Integer, String> coverage) {
            this(breakpointsOn, breakpoints, bookmarks, tests, mains, coverage, false);
        }

        /** Without coverage. */
        Marks(
                boolean breakpointsOn,
                Map<Integer, Breakpoint> breakpoints,
                Set<Integer> bookmarks,
                boolean tests,
                boolean mains) {
            this(breakpointsOn, breakpoints, bookmarks, tests, mains, Map.of(), false);
        }
    }

    /** A file's Git change bars: line → the editor's bar class ({@code git-added} …), and each bar's hunk text. */
    record Changes(Map<Integer, String> bars, Map<Integer, String> tooltips) {
        Changes {
            bars = Map.copyOf(bars);
            tooltips = Map.copyOf(tooltips);
        }
    }

    /** Where a card's marks come from, and what its gutter's clicks do. */
    interface Source {
        /** The marks of {@code file} as they are now. */
        Marks marks(Path file);

        /** {@code file}'s change bars against HEAD, on the FX thread; null when Git does not track it. */
        default void changes(Path file, Consumer<@Nullable Changes> found) {
            found.accept(null);
        }

        /** Sets or removes a breakpoint on {@code line} of {@code file}, whose text is {@code text}. */
        default void toggleBreakpoint(Path file, int line, String text) {}

        /** Runs what a line's ▶ of {@code file} stands for. */
        default void run(Path file, Run run) {}
    }

    /** A card's folds as its gutter draws them: a chevron on each fold's first line, ▸ folded, ▾ open (item 6). */
    interface Folds {
        Folds NONE = new Folds() {
            @Override
            public boolean any() {
                return false;
            }

            @Override
            public boolean header(int paragraph) {
                return false;
            }

            @Override
            public boolean folded(int paragraph) {
                return false;
            }

            @Override
            public void toggle(int paragraph) {}
        };

        /** Whether the card has a fold at all: the chevron column is there only then. */
        boolean any();

        /** Whether a fold starts on {@code paragraph}. */
        boolean header(int paragraph);

        /** Whether the fold starting on {@code paragraph} is folded. */
        boolean folded(int paragraph);

        /** A click on the chevron of the fold starting on {@code paragraph}. */
        void toggle(int paragraph);
    }

    /** The ▶ lines of {@code text} (a Java file): its JUnit tests when {@code tests}, its mains when {@code mains}. */
    static Map<Integer, Run> runs(String text, boolean tests, boolean mains) {
        Map<Integer, Run> out = new HashMap<>();
        if (tests) {
            for (JavaTestScanner.TestTarget target : JavaTestScanner.scan(text)) {
                out.put(target.line(), new Run(target, null));
            }
        }
        if (mains) {
            for (MainMethodScanner.MainMethod main : MainMethodScanner.scan(text)) {
                out.put(main.line(), new Run(null, main));
            }
        }
        return out;
    }

    /**
     * A card's gutter: paragraph {@code p} is line {@code firstLine + p} of the file, numbered up to {@code lastLine +
     * 1}; {@code onBreakpoint} gets the file line of a click in the breakpoint strip, {@code onRun} a clicked ▶.
     */
    static IntFunction<Node> rows(
            int firstLine,
            int lastLine,
            Marks marks,
            @Nullable Changes changes,
            Map<Integer, Run> runs,
            IntConsumer onBreakpoint,
            Consumer<Run> onRun) {
        return rows(firstLine, lastLine, marks, changes, runs, -1, onBreakpoint, onRun);
    }

    /**
     * As above, with the debugger's arrow on the file's {@code executionLine} (-1: none) in
     * the breakpoint strip, which is there for it even where breakpoints are not.
     */
    static IntFunction<Node> rows(
            int firstLine,
            int lastLine,
            Marks marks,
            @Nullable Changes changes,
            Map<Integer, Run> runs,
            int executionLine,
            IntConsumer onBreakpoint,
            Consumer<Run> onRun) {
        return rows(firstLine, lastLine, marks, changes, runs, executionLine, Folds.NONE, onBreakpoint, onRun);
    }

    /** As above, with {@code folds}' chevrons after the line numbers, as the editor's gutter has them. */
    static IntFunction<Node> rows(
            int firstLine,
            int lastLine,
            Marks marks,
            @Nullable Changes changes,
            Map<Integer, Run> runs,
            int executionLine,
            Folds folds,
            IntConsumer onBreakpoint,
            Consumer<Run> onRun) {
        boolean folding = folds.any();
        String format = "%" + String.valueOf(Math.max(1, lastLine + 1)).length() + "d";
        boolean bookmarks = !marks.bookmarks().isEmpty();
        boolean running = !runs.isEmpty();
        boolean covered = !marks.coverage().isEmpty(); // a coverage report speaks of the file (round 3, item 8)
        return paragraph -> {
            int line = firstLine + paragraph;
            HBox row = new HBox();
            row.getStyleClass().addAll("fold-gutter", "project-map-card-gutter"); // the editor gutter's look
            row.setAlignment(Pos.TOP_RIGHT);
            if (marks.breakpointsOn() || executionLine >= 0) {
                StackPane strip = breakpointSlot(line, marks.breakpoints().get(line), onBreakpoint);
                if (line == executionLine) {
                    strip.getChildren().add(FoldManager.executionArrow());
                }
                row.getChildren().add(strip);
            }
            if (bookmarks) {
                Region slot =
                        marks.bookmarks().contains(line) ? new StackPane(FoldManager.bookmarkMarker()) : new Region();
                fixWidth(slot, BOOKMARK_WIDTH);
                row.getChildren().add(slot);
            }
            if (running) {
                row.getChildren().add(runSlot(runs.get(line), onRun));
            }
            Label number = new Label(String.format(Locale.ROOT, format, line + 1));
            number.getStyleClass().add("lineno");
            number.setAlignment(Pos.TOP_RIGHT);
            number.setFont(Font.font("monospace", 12));
            row.getChildren().add(number);
            if (folding) {
                if (folds.header(paragraph)) {
                    row.getChildren().add(chevron(paragraph, folds));
                } else {
                    // The chevron's width as the number's padding, not a node per row: a card of 24 has its
                    // gutter rows on screen at once (MapCardCostFxTest counts the nodes).
                    number.getStyleClass().add("fold-pad");
                }
            }
            if (covered) {
                row.getChildren().add(coverageMark(marks.coverage().get(line), marks.coverageStale()));
            }
            if (changes != null) {
                row.getChildren()
                        .add(bar(changes.bars().get(line), changes.tooltips().get(line)));
            }
            return row;
        };
    }

    /** The number a gutter row shows, stripped ("" for none). For tests. */
    static String numberOf(Node row) {
        if (row instanceof Label label) {
            return label.getText().strip();
        }
        if (row instanceof HBox box) {
            for (Node child : box.getChildren()) {
                if (child instanceof Label label && label.getStyleClass().contains("lineno")) {
                    return label.getText().strip();
                }
            }
        }
        return "";
    }

    private static StackPane breakpointSlot(int line, @Nullable Breakpoint breakpoint, IntConsumer onBreakpoint) {
        // Pressed by a click or a screen reader; not a Tab stop (the card's own keys toggle a breakpoint).
        PressablePane slot = new PressablePane(() -> onBreakpoint.accept(line), false);
        slot.getStyleClass().add("breakpoint-slot");
        fixWidth(slot, BREAKPOINT_WIDTH);
        slot.setMaxHeight(Double.MAX_VALUE);
        slot.setCursor(Cursor.HAND);
        slot.setAccessibleText(tr("project.map.gutter.breakpoint", line + 1));
        if (breakpoint != null) {
            slot.getChildren().add(FoldManager.breakpointMarker(breakpoint.classes()));
            if (!breakpoint.tooltip().isBlank()) {
                LazyTooltip.install(slot, breakpoint::tooltip);
            }
        }
        ownPointer(slot);
        return slot;
    }

    /**
     * The chevron of the fold starting on {@code paragraph}, which toggles it. A row with no fold pads its number as
     * wide instead ({@code fold-pad}), so the text does not shift between rows.
     */
    private static Node chevron(int paragraph, Folds folds) {
        boolean folded = folds.folded(paragraph);
        Label chevron = new Label(folded ? "▸" : "▾");
        chevron.getStyleClass().add("fold-chevron");
        chevron.setCursor(Cursor.HAND);
        String tip = tr(folded ? "project.map.fold.unfoldTip" : "project.map.fold.foldTip");
        LazyTooltip.install(chevron, () -> tip, null);
        ownPointer(chevron);
        chevron.setOnMouseClicked(event -> {
            folds.toggle(paragraph);
            event.consume(); // a fold click is not a text click
        });
        return chevron;
    }

    /**
     * The coverage stripe of a line, as the editor's gutter has it: green where the tests ran it, amber in part, red
     * never, nothing where the report says nothing ({@code cls} null). Reserved on every row while the report speaks of
     * the file. Faded, as the editor fades its own, when the file changed after the report was written ({@code
     * stale}): the lines may have moved.
     */
    private static Region coverageMark(@Nullable String cls, boolean stale) {
        Region mark = new Region();
        mark.getStyleClass().add("coverage-mark");
        if (cls != null) {
            mark.getStyleClass().add(cls);
            if (stale) {
                mark.getStyleClass().add("coverage-stale");
            }
        }
        fixWidth(mark, COVERAGE_WIDTH);
        return mark;
    }

    private static StackPane runSlot(@Nullable Run run, Consumer<Run> onRun) {
        StackPane slot = new StackPane();
        slot.getStyleClass().add("run-slot");
        slot.setAlignment(Pos.CENTER_RIGHT);
        fixWidth(slot, RUN_WIDTH);
        if (run != null) {
            PressablePane glyph = new PressablePane(() -> onRun.accept(run), false);
            glyph.getChildren().add(FoldManager.runGlyph(run.test() != null ? "test-run-marker" : null));
            glyph.setCursor(Cursor.HAND);
            String tip = run.tooltip();
            LazyTooltip.install(glyph, () -> tip, null);
            glyph.setAccessibleText(tip);
            ownPointer(glyph);
            slot.getChildren().add(glyph);
        }
        return slot;
    }

    private static StackPane bar(@Nullable String cls, @Nullable String tooltip) {
        StackPane bar = new StackPane();
        bar.getStyleClass().add("git-change-bar");
        fixWidth(bar, cls == null ? BAR_WIDTH : BAR_HIT_WIDTH);
        bar.setMaxHeight(Double.MAX_VALUE);
        if (cls != null) {
            // Wider than its slot, reaching back over the number's padding: the row is as wide with a bar as without.
            HBox.setMargin(bar, new Insets(0, 0, 0, BAR_WIDTH - BAR_HIT_WIDTH));
            bar.getStyleClass().add(cls);
            if (cls.equals("git-deleted")) {
                // Lines were removed above this one: a corner flag on the row's top edge, as in the editor.
                Polygon wedge = new Polygon(0, 0, BAR_HIT_WIDTH, 0, BAR_HIT_WIDTH, BAR_HIT_WIDTH);
                wedge.getStyleClass().add("git-deleted-wedge");
                StackPane.setAlignment(wedge, Pos.TOP_RIGHT);
                bar.getChildren().add(wedge);
            }
            if (tooltip != null) {
                LazyTooltip.install(bar, () -> tooltip, "git-diff-tooltip");
            }
        }
        return bar;
    }

    private static void fixWidth(Region region, double width) {
        region.setMinWidth(width);
        region.setPrefWidth(width);
        region.setMaxWidth(width);
    }

    /**
     * Keeps a press on a gutter control from also being a press on the card's text, which would move its caret and
     * drop its selection; the click still arrives. The card keeps focus, as a press on its text would give it.
     */
    private static final EventHandler<MouseEvent> OWN_POINTER = e -> {
        var type = e.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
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

    private MapCardGutter() {}
}
