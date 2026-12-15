package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polygon;

import com.editora.dap.DapModels;
import com.editora.dap.DapServerRegistry;
import com.editora.process.ExecTargets;
import com.editora.project.DebugModel;
import com.editora.project.FolderBreakpoints;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.text.LanguageRegistry;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The breakpoint column of the ADE Files viewer (docs/ade-debugger.md §2c, phase 5): a dot on each line of the shown
 * file that has a breakpoint, grey while it is off, and an arrow on the line a session of the folder is paused at. A
 * click on a line sets a breakpoint there, or removes the one there. The breakpoints are the app's one store, so a
 * breakpoint set here shows at once in an IDE window's gutter on the same file, and one set there shows here.
 *
 * <p>It shows, as an IDE window's gutter does, only while debugging is on in Settings, for a file of a language with a
 * debugger that runs on this machine, in a folder whose services are live. Showing a file builds the folder's debugger
 * (no adapter, no program, no lease: §2a) to read its breakpoints; nothing starts until a session is asked for. The
 * viewer puts {@link #cell} in its gutter and redraws when told. FX thread.
 */
final class AdeViewerBreakpoints {

    private final AdePaneHost host;
    private final Runnable redraw;
    private final Consumer<String> refused;

    private @Nullable Path folder;
    private @Nullable Path file;
    private @Nullable FolderDebugger debugger;
    /** The shown file's breakpoints: 1-based line → whether it is on. */
    private Map<Integer, Boolean> lines = Map.of();
    /** The 1-based line a session of the folder is paused at in the shown file; -1 for none. */
    private int paused = -1;

    private @Nullable Runnable unwatchStore;
    private @Nullable Runnable unwatchDebugger;

    /**
     * @param host the ADE's pane host: the folder's services and Settings
     * @param redraw redraws the viewer's gutter: what the column shows changed
     * @param refused hears why a breakpoint could not be set
     */
    AdeViewerBreakpoints(AdePaneHost host, Runnable redraw, Consumer<String> refused) {
        this.host = host;
        this.redraw = redraw;
        this.refused = refused;
    }

    /** The viewer shows {@code file} of {@code folder}, or nothing with nulls: the column follows it. */
    void show(@Nullable Path folder, @Nullable Path file) {
        Path f = folder == null ? null : folder.toAbsolutePath().normalize();
        Path shown = file == null ? null : file.toAbsolutePath().normalize();
        if (java.util.Objects.equals(f, this.folder) && java.util.Objects.equals(shown, this.file)) {
            return;
        }
        unwatch();
        this.folder = f;
        this.file = shown;
        debugger = f != null && shown != null && gated(shown) ? debuggerOf(f) : null;
        FolderDebugger d = debugger;
        if (d != null) {
            unwatchStore = d.breakpoints()
                    .watch(changed -> Platform.runLater(() -> {
                        Path now = this.file;
                        if (changed == null || changed.equals(now)) {
                            read();
                        }
                    }));
            unwatchDebugger = d.watch(this::read);
        }
        read();
    }

    /** The viewer hides: the column stops watching the folder's breakpoints and sessions. */
    void leave() {
        show(null, null);
    }

    /** Whether the column shows for the file shown now. */
    boolean active() {
        return debugger != null;
    }

    /** The shown file's breakpoints, 1-based line → whether it is on (tests). */
    Map<Integer, Boolean> lines() {
        return lines;
    }

    /** The 1-based line the shown file is paused at, or -1 (tests). */
    int pausedLine() {
        return paused;
    }

    /**
     * Sets a breakpoint at {@code line} (1-based) of the shown file, or removes the one there, in the app's store.
     * False when the column does not show.
     */
    boolean toggle(int line) {
        FolderDebugger d = debugger;
        Path f = file;
        if (d == null || f == null) {
            return false;
        }
        FolderBreakpoints store = d.breakpoints();
        if (lines.containsKey(line)) {
            store.remove(f, line);
            read();
            return true;
        }
        try {
            host.io()
                    .execute(
                            () -> { // the store reads the file for the line's text
                                String why = store.set(f, line);
                                Platform.runLater(() -> {
                                    if (why != null) {
                                        refused.accept(why);
                                    }
                                    read();
                                });
                            });
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            return false; // the window is closing
        }
        return true;
    }

    /**
     * The keyboard's way to what a click on a slot does: toggles the breakpoint on the line {@code area}'s caret is on,
     * as {@code debug.toggleBreakpoint} does in an IDE window. The viewer binds that command's chord to it. False when
     * the column does not show.
     */
    boolean toggleAtCaret(org.fxmisc.richtext.GenericStyledArea<?, ?, ?> area) {
        return toggle(area.getCurrentParagraph() + 1);
    }

    /**
     * The column's cell beside 0-based {@code paragraph}: a slot as wide on every line, so the text does not shift,
     * with the line's breakpoint dot and the paused arrow; null when the column does not show.
     */
    @Nullable
    Node cell(int paragraph) {
        if (debugger == null) {
            return null;
        }
        int line = paragraph + 1;
        StackPane slot = new StackPane();
        slot.getStyleClass().add("ade-breakpoint-slot");
        Boolean on = lines.get(line);
        if (on != null) {
            Circle dot = new Circle(4);
            dot.getStyleClass().add("breakpoint-marker");
            if (!on) {
                dot.getStyleClass().add("breakpoint-disabled");
            }
            slot.getChildren().add(dot);
        }
        if (line == paused) {
            Polygon arrow = new Polygon(0, 0, 7, 4.5, 0, 9);
            arrow.getStyleClass().add("exec-arrow");
            slot.getChildren().add(arrow);
        }
        slot.setAccessibleText(slotText(line, on, line == paused));
        slot.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 1) {
                toggle(line);
                e.consume();
            }
        });
        return slot;
    }

    /** A line's slot in words, for a screen reader. Pure. */
    static String slotText(int line, @Nullable Boolean on, boolean paused) {
        String mark = on == null
                ? tr("ade.viewerBreakpoints.none", line)
                : on ? tr("ade.viewerBreakpoints.on", line) : tr("ade.viewerBreakpoints.off", line);
        return paused ? mark + " " + tr("ade.viewerBreakpoints.paused") : mark;
    }

    /** Whether {@code file} can have breakpoints here: debugging on, a debugger for its language, on this machine. */
    private boolean gated(Path file) {
        return host.debugSupport()
                && DapServerRegistry.isDebuggable(LanguageRegistry.forFileName(String.valueOf(file.getFileName())))
                && ExecTargets.runsHere(file);
    }

    /** The folder's debugger, built (cheaply) when its services are live; null otherwise. */
    private @Nullable FolderDebugger debuggerOf(Path folder) {
        ProjectServices live = host.liveServices(folder);
        if (live == null) {
            return null;
        }
        try {
            return live.debugger();
        } catch (IllegalStateException e) {
            return null; // closed, or a set with no debugger
        }
    }

    private void read() {
        FolderDebugger d = debugger;
        Path f = file;
        Map<Integer, Boolean> now = new HashMap<>();
        int at = -1;
        if (d != null && f != null) {
            for (FolderBreakpoints.Line l : d.breakpoints().list(f)) {
                now.merge(l.line(), l.enabled(), Boolean::logicalOr);
            }
            at = pausedAt(d.focused(), f);
        }
        if (now.equals(lines) && at == paused) {
            return;
        }
        lines = Map.copyOf(now);
        paused = at;
        redraw.run();
    }

    /** The 1-based line {@code m} is paused at in {@code file}: its selected frame, else its top one; -1 for none. */
    static int pausedAt(@Nullable DebugModel m, Path file) {
        if (m == null || !"SUSPENDED".equals(m.state()) || m.frames().isEmpty()) {
            return -1;
        }
        DapModels.StackFrameInfo frame = m.frames().get(0);
        for (DapModels.StackFrameInfo f : m.frames()) {
            if (f.id() == m.selectedFrame()) {
                frame = f;
            }
        }
        Path at = frame.file();
        return at != null && at.toAbsolutePath().normalize().equals(file) && frame.line() >= 0 ? frame.line() + 1 : -1;
    }

    private void unwatch() {
        Runnable store = unwatchStore;
        Runnable sessions = unwatchDebugger;
        unwatchStore = null;
        unwatchDebugger = null;
        if (store != null) {
            store.run();
        }
        if (sessions != null) {
            sessions.run();
        }
    }
}
