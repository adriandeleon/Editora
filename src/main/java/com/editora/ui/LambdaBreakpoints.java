package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuItem;

import com.editora.config.Breakpoint;
import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.debug.LineFunctions;

import static com.editora.i18n.Messages.tr;

/**
 * Lambda breakpoints (VS Code's inline breakpoints, IntelliJ's lambda breakpoints): a line breakpoint in Java,
 * JavaScript or TypeScript that also stops — or only stops — inside functions that start on its line (lambdas, arrow
 * functions, function expressions), each time a function's body runs, which a line breakpoint does not: it stops
 * once, when the line itself runs. The breakpoint keeps the lambdas by number on the
 * line ({@link Breakpoint#lambdas()}); {@link BreakpointTargets} turns them into the adapter's column breakpoints.
 */
final class LambdaBreakpoints {

    private final CoordinatorHost host;

    LambdaBreakpoints(CoordinatorHost host) {
        this.host = host;
    }

    /** Whether the caret's line of {@code b} is Java that starts a lambda (the editor menu then offers the command). */
    static boolean caretLineHasLambdas(EditorBuffer b) {
        var area = b.getFocusedArea();
        return !LineFunctions.on(
                        b.getLanguage(),
                        area.getParagraph(area.getCurrentParagraph()).getText())
                .isEmpty();
    }

    /**
     * Debug: Toggle Lambda Breakpoint — stops inside the lambda the caret is in (or the first on its line). On a line
     * with a breakpoint it adds that lambda to it, or takes it away; a breakpoint left stopping nowhere is removed.
     */
    void toggleAtCaret(EditorBuffer b) {
        var area = b.getFocusedArea();
        int line = area.getCurrentParagraph();
        if (!BreakpointTargets.functionsLanguage(b.getLanguage())) {
            host.setStatus(tr("status.debug.lambdaJavaOnly"));
            return;
        }
        var found = LineFunctions.on(b.getLanguage(), area.getParagraph(line).getText());
        if (found.isEmpty()) {
            host.setStatus(tr("status.debug.noLambdaHere", line + 1));
            return;
        }
        toggle(b, line, LineFunctions.numberAt(found, area.getCaretColumn()));
    }

    /**
     * Debug: Toggle Stop on the Line — whether the breakpoint on the caret's line stops on the line itself as well as
     * in its lambdas. Refused (it has to stop somewhere) on a breakpoint with no lambdas, and with none on the line.
     */
    void toggleStopOnLineAtCaret(EditorBuffer b) {
        int line = b.getFocusedArea().getCurrentParagraph();
        Breakpoint bp = b.getBreakpointManager().get(line);
        if (bp == null || !bp.hasLambdas()) {
            host.setStatus(tr("status.debug.noLambdaBreakpointHere", line + 1));
            return;
        }
        b.getBreakpointManager().setLambdas(line, bp.lambdas(), !bp.lambdasOnly());
        b.refreshGutterLine(line);
    }

    /** Adds lambda {@code number} of {@code line} to its breakpoint (making one), or takes it away; says which. */
    void toggle(EditorBuffer b, int line, int number) {
        var mgr = b.getBreakpointManager();
        Breakpoint bp = mgr.get(line);
        boolean added;
        if (bp == null) {
            b.toggleBreakpoint(line);
            mgr.setLambdas(line, List.of(number), true);
            added = true;
        } else if (bp.lambdas().contains(number)) {
            List<Integer> rest = new ArrayList<>(bp.lambdas());
            rest.remove(Integer.valueOf(number));
            if (rest.isEmpty() && bp.lambdasOnly() && !bp.hasColumns()) { // it stopped nowhere else: it goes
                if (bp.withLambdas(List.of(), false).carriesDetails()) {
                    b.toggleBreakpoint(line); // its condition goes too: recorded, and said with how to take it back
                    return;
                }
                b.dropBreakpoint(line); // this key sets it again: nothing to record
            } else {
                mgr.setLambdas(line, rest, bp.lambdasOnly());
            }
            added = false;
        } else {
            List<Integer> more = new ArrayList<>(bp.lambdas());
            more.add(number);
            mgr.setLambdas(line, more, bp.lambdasOnly());
            added = true;
        }
        b.refreshGutterLine(line);
        host.setStatus(tr(added ? "status.debug.lambdaAdded" : "status.debug.lambdaRemoved", number, line + 1));
    }

    /**
     * Adds inline position {@code column} (0-based) of {@code line} to its breakpoint (making one that stops only
     * there), or takes it away; a breakpoint left stopping nowhere is removed, as {@link #toggle} does. Says which.
     */
    void toggleColumn(EditorBuffer b, int line, int column) {
        var mgr = b.getBreakpointManager();
        Breakpoint bp = mgr.get(line);
        boolean added;
        if (bp == null) {
            b.toggleBreakpoint(line);
            mgr.setColumns(line, List.of(column), true);
            added = true;
        } else if (bp.columns().contains(column)) {
            List<Integer> rest = new ArrayList<>(bp.columns());
            rest.remove(Integer.valueOf(column));
            if (rest.isEmpty() && bp.lambdasOnly() && !bp.hasLambdas()) { // it stopped nowhere else: it goes
                if (bp.withColumns(List.of(), false).carriesDetails()) {
                    b.toggleBreakpoint(line); // its condition goes too: recorded, and said with how to take it back
                    return;
                }
                b.dropBreakpoint(line);
            } else {
                mgr.setColumns(line, rest, bp.lambdasOnly());
            }
            added = false;
        } else {
            List<Integer> more = new ArrayList<>(bp.columns());
            more.add(column);
            // a line breakpoint given a position stops there as well; one stopping only elsewhere keeps doing so
            mgr.setColumns(line, more, bp.lambdasOnly());
            added = true;
        }
        b.refreshGutterLine(line);
        host.setStatus(tr(added ? "status.debug.inlineAdded" : "status.debug.inlineRemoved", line + 1, column + 1));
    }

    /**
     * Pure: of the positions {@code columns} (0-based, ascending, not empty) a debugger offers on a line, the one an
     * inline breakpoint at {@code caret} takes: the last at or before it, else the first.
     */
    static int positionAt(List<Integer> columns, int caret) {
        int pick = columns.getFirst();
        for (int c : columns) {
            if (c <= caret) {
                pick = c;
            }
        }
        return pick;
    }

    /**
     * Pure: where the word or token at {@code caret} on {@code line} starts — the column given to a debugger that
     * moves a breakpoint to its nearest position itself. Before a line's first character, that character.
     */
    static int tokenStart(String line, int caret) {
        int c = Math.max(0, Math.min(caret, line.length()));
        int first = 0;
        while (first < line.length() && Character.isWhitespace(line.charAt(first))) {
            first++;
        }
        if (c <= first) {
            return Math.min(first, line.length());
        }
        while (c > 0 && Character.isJavaIdentifierPart(line.charAt(c - 1))) {
            c--;
        }
        return c;
    }

    /**
     * The gutter menu's "Stop on the Line" and "Stop in Lambda n" choices for breakpoint {@code bp} on {@code line}:
     * none in a language whose functions it cannot stop in, or on a line that starts no function.
     */
    List<MenuItem> choices(EditorBuffer b, int line, Breakpoint bp) {
        List<MenuItem> items = new ArrayList<>();
        var area = b.getArea();
        if (!BreakpointTargets.functionsLanguage(b.getLanguage())
                || line < 0
                || line >= area.getParagraphs().size()) {
            return items;
        }
        var found = LineFunctions.on(b.getLanguage(), area.getParagraph(line).getText());
        if (found.isEmpty()) {
            return items;
        }
        var mgr = b.getBreakpointManager();
        CheckMenuItem onLine = new CheckMenuItem(tr("debug.gutter.stopOnLine"));
        onLine.setSelected(bp.stopsOnLine());
        RowReasons.when(onLine, bp.hasLambdas(), "row.unavailable.mustStopOnLine"); // it has to stop somewhere
        onLine.setOnAction(ev -> {
            // As the menu's other rows: the caret goes to the line, and the command for the breakpoint there runs.
            b.getFocusedArea().moveTo(line, 0);
            toggleStopOnLineAtCaret(b);
        });
        MenuChords.tag(onLine, "debug.toggleStopOnLine");
        items.add(onLine);
        for (int i = 0; i < found.size(); i++) {
            int number = i + 1;
            CheckMenuItem one = new CheckMenuItem(
                    tr("debug.gutter.stopInLambda", number, found.get(i).preview()));
            one.setMnemonicParsing(false);
            one.setSelected(bp.lambdas().contains(number));
            one.setOnAction(ev -> {
                List<Integer> next = new ArrayList<>(bp.lambdas());
                if (one.isSelected()) {
                    next.add(number);
                } else {
                    next.remove(Integer.valueOf(number));
                }
                mgr.setLambdas(line, next, bp.lambdasOnly()); // the last one off: it stops on the line again
                b.refreshGutterLine(line);
            });
            items.add(one);
        }
        return items;
    }
}
