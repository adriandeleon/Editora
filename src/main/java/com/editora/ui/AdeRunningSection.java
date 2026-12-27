package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ObservableDoubleValue;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Run pane's Running section (docs/ade-side-panes.md): the apps that run from the chat's folder, above the last
 * test run. One row each, with its name, its ports and where it came from, and Open, Show Log and Stop. Show Log on an
 * app the agent started opens its output under its row ({@link AdeRunLog}; docs/ade-ide-tools.md, T9), followed only
 * while the section shows; an IDE run's goes to its IDE window's Run tool window.
 *
 * <p>It scans only while the pane shows a folder and its window is on screen: off the FX thread ({@link
 * AdePaneHost#scans}), one scan at a time, the next {@link #EVERY} after the last one ended. {@link #stop} (the pane
 * hid, or moved to another chat) ends the loop and drops a scan still under way. While it runs it follows the chat's
 * transcript for the shell commands the agent ran ({@link Commands}), which say what the agent started and where its
 * output went. FX thread.
 */
final class AdeRunningSection {

    /** The least time between the end of one scan and the start of the next. */
    static final Duration EVERY = Duration.seconds(3);

    /** How soon a scan follows a Stop, so the row goes once the app has. */
    static final Duration AFTER_STOP = Duration.millis(600);

    /** The most of the pane's height the rows take before they scroll ({@link #limitTo}). */
    static final double SHARE = 0.4;

    /** {@link #SHARE} while an app's output shows under its row: the output needs the room. */
    static final double SHARE_WITH_LOG = 0.75;

    /** The commands of the section's rows; titles are {@code command.<id>}. */
    static final String OPEN = "ade.run.openApp";

    /** The system browser's Open: Shift+Open, the row menu and this command (docs/ade-browser.md, B5). */
    static final String OPEN_IN_BROWSER = "ade.run.openAppInBrowser";

    static final String SHOW_LOG = "ade.run.showAppLog";
    static final String STOP = "ade.run.stopApp";
    static final String RESTART = "ade.run.restartApp";

    private final AdePaneHost host;
    final VBox view;

    /** What shows an address in the ADE's Preview pane; null: nothing does, so Open is the system browser's. */
    private @Nullable Consumer<String> preview;

    /** What shows a file of the folder at a line in the Files pane; null: the IDE window does. */
    private @Nullable BiConsumer<Path, Integer> viewFile;

    /** Where Ask the Agent on an app's output puts its prompt: the shown session's composer. */
    private Consumer<String> ask = AdeAskAgent.NOWHERE;

    /** The app output shown under its row, null when none is. */
    private @Nullable AdeRunLog log;

    /** The output shown when the section last stopped: it shows again when the section starts on the same folder. */
    private @Nullable Shown reopen;

    /** An app's output: the folder, the file, the app's name and process id. */
    private record Shown(Path folder, Path file, String app, long pid) {}

    /** The share of the pane's height the rows take ({@link #SHARE}, or {@link #SHARE_WITH_LOG}). */
    private final javafx.beans.property.DoubleProperty share = new javafx.beans.property.SimpleDoubleProperty(SHARE);

    private final Label heading = new Label();
    private final VBox rows = new VBox();
    /** The rows, scrolled: a folder with many listening processes must not push the pane past its window. */
    private final ScrollPane scroller = new ScrollPane(rows);

    private final Label empty = new Label();

    /** What a Restart is doing, or why it did not: reachable, so a screen reader reads it. */
    private final Label note = new Label();

    /** The Restart under way, null when none is. */
    private @Nullable Restarting restarting;

    /** How many source files changed since each app started. Used by one scan at a time. */
    private AdeSourceChanges changes = new AdeSourceChanges();

    /** A Restart under way: the app it stops, and the scan that shows how it went (0 until it started again). */
    private static final class Restarting {
        final AdeRunningApps.App app;
        int settledBy;

        Restarting(AdeRunningApps.App app) {
            this.app = app;
        }
    }

    private final Map<Long, Row> shown = new LinkedHashMap<>();
    private final PauseTransition next = new PauseTransition(EVERY);
    private final Commands commands = new Commands();

    private @Nullable Path folder;
    private @Nullable TranscriptModel model;
    private boolean active;
    private boolean inFlight;
    /** Bumped by every start and stop: a scan of an older one is dropped when it ends. */
    private long generation;

    private int scans;
    private @Nullable List<AdeRunningApps.App> apps;

    AdeRunningSection(AdePaneHost host) {
        this.host = host;
        heading.setText(tr("ade.running.heading"));
        heading.getStyleClass().add("ade-running-heading");
        empty.getStyleClass().add("ade-placeholder");
        empty.setWrapText(true);
        empty.setFocusTraversable(true); // reachable, so a screen reader reads that nothing runs
        empty.setAccessibleRole(AccessibleRole.TEXT);
        note.getStyleClass().add("ade-placeholder");
        note.setWrapText(true);
        note.setFocusTraversable(true);
        note.setAccessibleRole(AccessibleRole.TEXT);
        AdeFolderPane.shown(note, false);
        rows.getStyleClass().add("ade-running-rows");
        rows.setAccessibleRole(AccessibleRole.PARENT);
        rows.setAccessibleText(tr("ade.running.list"));
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroller.setFocusTraversable(false); // the rows are the stops; the scroller only moves them into view
        scroller.getStyleClass().add("ade-running-scroll");
        view = UiZoom.spacing(new VBox(heading, scroller, note, empty), 4);
        view.getStyleClass().add("ade-running");
        next.setOnFinished(e -> tick());
        // A pane shown for the first time joins its window after enter(): scan once it is there.
        view.sceneProperty().addListener((o, was, scene) -> {
            if (scene != null && active && !inFlight && apps == null) {
                tick();
            }
        });
        drawEmpty();
    }

    /** Scans {@code where} for running apps from now on, and follows {@code chat}'s shell commands. */
    void start(@Nullable TranscriptModel chat, Path where) {
        stop();
        folder = where;
        model = chat;
        commands.clear();
        if (chat != null) {
            chat.attach(commands); // replays the transcript: the commands are rebuilt in one go
        }
        active = true;
        Shown again = reopen;
        reopen = null;
        if (again != null && again.folder().equals(where)) {
            openLog(again); // back from the Files pane (a frame opened there): the output is where it was
        }
        tick();
    }

    /** Stops scanning, lets go of the transcript, and forgets what was shown. */
    void stop() {
        active = false;
        generation++;
        next.stop();
        AdeRunLog open = log;
        if (open != null) {
            Path f = folder;
            closeLog();
            reopen = f == null ? null : new Shown(f, open.file(), open.app(), open.pid());
        }
        TranscriptModel m = model;
        model = null;
        if (m != null) {
            m.detach(commands);
        }
        commands.clear();
        folder = null;
        apps = null;
        restarting = null;
        say("");
        shown.clear();
        rows.getChildren().clear();
        drawEmpty();
    }

    /**
     * One step of the loop: scans now unless a scan is under way or the window is not on screen, then waits for the
     * next step. The scan reads the IDE's runs and the chat's commands here, the rest off the FX thread.
     */
    void tick() {
        next.stop();
        Path f = folder;
        if (!active || f == null) {
            return;
        }
        if (inFlight) {
            return; // the scan under way schedules the next step when it ends
        }
        if (!onScreen()) {
            next.setDuration(EVERY);
            next.playFromStart();
            return;
        }
        inFlight = true;
        scans++;
        long gen = generation;
        AdeSourceChanges counter = changes;
        AdeRunningApps.Ask ask = new AdeRunningApps.Ask(f, host.ideRuns(f), commands.list());
        try {
            host.scans().execute(() -> {
                List<AdeRunningApps.App> found;
                try {
                    found = counter.stamp(ask.folder(), AdeRunningApps.probe(host, ask));
                } catch (RuntimeException e) {
                    found = List.of();
                }
                List<AdeRunningApps.App> result = found;
                Platform.runLater(() -> ended(gen, result));
            });
        } catch (RejectedExecutionException e) {
            inFlight = false; // the window is closing
        }
    }

    private void ended(long gen, List<AdeRunningApps.App> found) {
        inFlight = false;
        if (gen != generation || !active) {
            if (active) {
                tick(); // started again while this one ran: scan the new folder now
            }
            return;
        }
        draw(found);
        next.setDuration(EVERY);
        next.playFromStart();
    }

    /** Whether the window the section is in shows (not hidden, not minimized). */
    private boolean onScreen() {
        Scene scene = view.getScene();
        Window w = scene == null ? null : scene.getWindow();
        return w != null && w.isShowing() && !(w instanceof Stage s && s.isIconified());
    }

    private void draw(List<AdeRunningApps.App> found) {
        apps = found;
        Map<Long, AdeRunningApps.App> byPid = new LinkedHashMap<>();
        for (AdeRunningApps.App a : found) {
            byPid.put(a.pid(), a);
        }
        shown.keySet().removeIf(pid -> !byPid.containsKey(pid));
        List<Node> order = new ArrayList<>();
        for (AdeRunningApps.App a : found) {
            Row row = shown.get(a.pid());
            if (row == null) {
                row = new Row();
                shown.put(a.pid(), row);
            }
            row.set(a);
            order.add(row.box);
            AdeRunLog l = log;
            if (l != null && l.pid() == a.pid()) {
                order.add(l.view); // under its app's row
            }
        }
        AdeRunLog l = log;
        if (l != null) {
            boolean gone = !byPid.containsKey(l.pid());
            l.setEnded(gone);
            if (gone) {
                order.add(l.view); // the app ended: its output stays, last, until closed
            }
        }
        if (!rows.getChildren().equals(order)) {
            rows.getChildren().setAll(order); // a row kept keeps its focus
        }
        drawEmpty();
        settle();
    }

    /** Ends the Restart under way once its app shows again, or once a scan after its start does not find it. */
    private void settle() {
        Restarting r = restarting;
        if (r == null || r.settledBy == 0) {
            return;
        }
        Row again = null;
        for (Row row : shown.values()) {
            if (row.app.pid() != r.app.pid()
                    && row.app.name().equals(r.app.name())
                    && row.app.source() == r.app.source()) {
                again = row;
            }
        }
        if (again == null && scans < r.settledBy) {
            return;
        }
        restarting = null;
        boolean keyboard = note.isFocused();
        if (keyboard && again != null) {
            again.name.requestFocus(); // back in the row the keyboard was in when it pressed Restart
        } else if (keyboard) {
            focus();
        }
        say("");
    }

    private void say(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    private void drawEmpty() {
        List<AdeRunningApps.App> a = apps;
        String text = a == null ? tr("ade.running.looking") : a.isEmpty() ? tr("ade.running.none") : "";
        empty.setText(text);
        AdeFolderPane.shown(empty, !text.isEmpty());
        AdeFolderPane.shown(scroller, (a != null && !a.isEmpty()) || log != null);
    }

    /**
     * Caps the rows at {@link #SHARE} of {@code paneHeight}; past that they scroll. Without a cap, forty listening
     * processes made the section taller than the window, which then drew the pane over its own title bar.
     */
    void limitTo(ObservableDoubleValue paneHeight) {
        scroller.maxHeightProperty()
                .bind(javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> Math.max(0, paneHeight.get() * share.get()), paneHeight, share));
    }

    /** The rows' scroller (tests). */
    ScrollPane scroller() {
        return scroller;
    }

    /** Scrolls {@code row} into sight: the keyboard reached it. */
    private void reveal(Node row) {
        double content = rows.getBoundsInLocal().getHeight();
        double viewport = scroller.getViewportBounds().getHeight();
        if (content <= viewport) {
            return;
        }
        Bounds b = row.getBoundsInParent();
        double top = scroller.getVvalue() * (content - viewport);
        double y = b.getMinY() < top ? b.getMinY() : b.getMaxY() > top + viewport ? b.getMaxY() - viewport : top;
        scroller.setVvalue(y / (content - viewport));
    }

    // --- actions -----------------------------------------------------------------------------------------------------

    /** The app the keyboard is in, else the first one; null when none runs. */
    AdeRunningApps.@Nullable App target() {
        Scene scene = view.getScene();
        Node owner = scene == null ? null : scene.getFocusOwner();
        for (Row row : shown.values()) {
            for (Node n = owner; n != null; n = n.getParent()) {
                if (n == row.box) {
                    return row.app;
                }
            }
        }
        List<AdeRunningApps.App> a = apps;
        return a == null || a.isEmpty() ? null : a.getFirst();
    }

    /** Sets what shows an address in the ADE's Preview pane: Open goes there (docs/ade-browser.md, B5). */
    void setPreview(@Nullable Consumer<String> preview) {
        this.preview = preview;
    }

    /**
     * Opens {@code app}'s first port in the ADE's Preview pane, or in the system browser where there is none; false
     * when it listens on no port.
     */
    boolean open(AdeRunningApps.@Nullable App app) {
        if (app == null || app.ports().isEmpty()) {
            return false;
        }
        Consumer<String> p = preview;
        if (p == null) {
            host.openUrl(url(app.ports().getFirst()));
        } else {
            p.accept(url(app.ports().getFirst()));
        }
        return true;
    }

    /** Opens {@code app}'s first port in the system browser; false when it listens on none. */
    boolean openInBrowser(AdeRunningApps.@Nullable App app) {
        if (app == null || app.ports().isEmpty()) {
            return false;
        }
        host.openUrl(url(app.ports().getFirst()));
        return true;
    }

    static String url(int port) {
        return "http://localhost:" + port;
    }

    /**
     * Shows {@code app}'s output: an IDE run's Run tool window; else the file an agent's command wrote it to, under the
     * app's row (D9 of docs/ade-ide-tools.md), with the keyboard in it.
     */
    boolean showLog(AdeRunningApps.@Nullable App app) {
        if (app == null) {
            return false;
        }
        AdeRunningApps.IdeRun ide = app.ide();
        if (ide != null) {
            ide.showLog().run();
            return true;
        }
        Path file = app.log();
        Path f = folder;
        if (file == null || f == null) {
            return false;
        }
        AdeRunLog open = log;
        if (open == null || open.pid() != app.pid() || !open.file().equals(file)) {
            openLog(new Shown(f, file, app.name(), app.pid()));
        }
        AdeRunLog now = log;
        if (now != null) {
            scroller.applyCss(); // the rows join the scene with the scroller's skin (see focus())
            now.focus();
        }
        return true;
    }

    /** Shows {@code shown}'s output under its app's row, in place of the one shown. */
    private void openLog(Shown shown) {
        closeLog();
        AdeRunLog opened = new AdeRunLog(shown.folder(), shown.file(), shown.app(), shown.pid(), new AdeRunLog.Host() {
            @Override
            public java.util.concurrent.Executor io() {
                return host.io();
            }

            @Override
            public void view(Path file, int line) {
                BiConsumer<Path, Integer> v = viewFile;
                if (v != null && file.startsWith(shown.folder())) {
                    v.accept(file, line);
                } else {
                    host.openInIde(shown.folder(), file, line); // outside the folder: the Files pane does not list it
                }
            }

            @Override
            public void openInIde(Path file, int line) {
                host.openInIde(shown.folder(), file, line);
            }

            @Override
            public void ask(String prompt) {
                ask.accept(prompt);
            }

            @Override
            public void close() {
                closeLog();
            }
        });
        log = opened;
        share.set(SHARE_WITH_LOG);
        opened.view.focusWithinProperty().addListener((o, was, now) -> {
            if (now) {
                reveal(opened.view);
            }
        });
        List<AdeRunningApps.App> a = apps;
        if (a != null) {
            draw(a);
        } else {
            rows.getChildren().setAll(opened.view);
            drawEmpty();
        }
        opened.start();
    }

    /** Closes the output shown, if one is: its file is no longer followed. */
    void closeLog() {
        AdeRunLog open = log;
        if (open == null) {
            return;
        }
        log = null;
        open.close();
        boolean hadFocus = open.focused();
        rows.getChildren().remove(open.view);
        share.set(SHARE);
        drawEmpty();
        if (hadFocus) {
            Row row = shown.get(open.pid());
            if (row != null) {
                row.name.requestFocus(); // the keyboard goes back to the app it came from
            }
        }
    }

    /** Sets what shows a file of the folder at a line in the Files pane (a stack frame of an app's output). */
    void setViewFile(@Nullable BiConsumer<Path, Integer> viewFile) {
        this.viewFile = viewFile;
    }

    /** Sets where Ask the Agent on an app's output puts its prompt. */
    void setAsk(Consumer<String> ask) {
        this.ask = ask;
    }

    /** The app output shown, when the keyboard is in it; else null. */
    @Nullable
    AdeRunLog focusedLog() {
        AdeRunLog l = log;
        return l != null && l.focused() ? l : null;
    }

    /**
     * Stops {@code app}: an IDE run with its window's own Stop; any other process only after the user said yes, then
     * gracefully and, after a grace period, forcibly, with what it started. False when nothing was stopped.
     */
    boolean stopApp(AdeRunningApps.@Nullable App app) {
        if (app == null) {
            return false;
        }
        AdeRunningApps.IdeRun ide = app.ide();
        if (ide != null) {
            ide.stop().run();
        } else {
            // An app the chat's agent started says so, as its row does (re-check 2026-12-11, F3).
            boolean agent = app.source() == AdeRunningApps.Source.AGENT;
            String on = AdeRunningApps.ports(app.ports());
            String question;
            if (app.ports().isEmpty()) {
                question = agent
                        ? tr("ade.running.stopQuestionAgentNoPort", app.program(), app.pid())
                        : tr("ade.running.stopQuestionNoPort", app.program(), app.pid());
            } else {
                question = agent
                        ? tr("ade.running.stopQuestionAgent", app.program(), app.pid(), on)
                        : tr("ade.running.stopQuestion", app.program(), app.pid(), on);
            }
            if (!host.confirmStop(tr("ade.running.stopTitle"), question)) {
                return false;
            }
            host.stopProcess(app.pid(), app.started());
        }
        if (active && !inFlight) {
            next.setDuration(AFTER_STOP);
            next.playFromStart();
        }
        return true;
    }

    /**
     * Restarts {@code app}, one the ADE or an IDE window started: stops it, then starts it again as it was started, and
     * says so under the rows. False for an app Editora cannot start again (the agent's, a terminal's), and while a
     * Restart of it is under way.
     */
    boolean restartApp(AdeRunningApps.@Nullable App app) {
        AdeRunningApps.IdeRun run = app == null ? null : app.ide();
        AdeRunningApps.Restart restart = run == null ? null : run.restart();
        Restarting before = restarting;
        if (app == null || restart == null || (before != null && before.app.pid() == app.pid())) {
            return false;
        }
        Row row = shown.get(app.pid());
        boolean keyboard = row != null && row.box.isFocusWithin();
        Restarting now = new Restarting(app);
        restarting = now;
        say(tr("ade.running.restarting", app.name()));
        if (keyboard) {
            note.requestFocus(); // the row goes with its process
        }
        restart.run(failed -> {
            if (restarting != now) {
                return; // the pane moved to another chat, or another Restart followed
            }
            if (failed != null) {
                restarting = null;
                say(failed);
            } else {
                now.settledBy = scans + 1; // the next scan to start: one under way may have looked too early
            }
            tick();
        });
        return true;
    }

    /** The words for {@code changes}: {@code 3 files changed since it started}; empty for none. */
    static String changedWords(AdeSourceChanges.@Nullable Changes changes) {
        return changes == null ? "" : tr("ade.running.changed", changes.count());
    }

    /** The changed files' names, for the tooltip: the latest few, and how many more there are. */
    static String changedTip(AdeSourceChanges.@Nullable Changes changes) {
        if (changes == null) {
            return "";
        }
        String names = String.join("\n", changes.latest());
        int more = changes.count() - changes.latest().size();
        return more == 0 ? names : names + "\n" + tr("ade.running.changedMore", more);
    }

    /** The words of {@code source}, as the row says them. */
    static String sourceWords(AdeRunningApps.Source source) {
        return switch (source) {
            case AGENT -> tr("ade.running.byAgent");
            case IDE -> tr("ade.running.byIde");
            case OUTSIDE -> tr("ade.running.outside");
            case ADE -> tr("ade.running.byAde");
        };
    }

    /** The row's second line: ports, where it came from, process id. */
    static String detail(AdeRunningApps.App app) {
        String ports = app.ports().isEmpty() ? tr("ade.running.noPort") : AdeRunningApps.ports(app.ports());
        return tr("ade.running.detail", ports, sourceWords(app.source()), app.pid());
    }

    /**
     * Moves the keyboard to the first row; false when there is none. The rows are the scroller's content, in the scene
     * only once the scroller has its skin (at the pulse after it first shows): a focus asked before that went nowhere,
     * so the skin is made now.
     */
    boolean focus() {
        Row first = shown.isEmpty() ? null : shown.values().iterator().next();
        if (first == null) {
            return false;
        }
        scroller.applyCss();
        first.name.requestFocus();
        return true;
    }

    /** Whether Editora can start {@code app} again: it, or an IDE window, started it. */
    static boolean canRestart(AdeRunningApps.App app) {
        AdeRunningApps.IdeRun run = app.ide();
        return run != null && run.restart() != null;
    }

    /** What a row shows before its first app. */
    private static final AdeRunningApps.App NOTHING =
            new AdeRunningApps.App(0, "", "", List.of(), AdeRunningApps.Source.OUTSIDE, null, null);

    /**
     * One app's row: its name and detail, and how many files changed since it started; then Open, Show Log, Restart and
     * Stop, each named after its command.
     */
    private final class Row {
        final HBox box;
        final Label glyph = new Label("●");
        final Label name = new Label();
        final Label detail = new Label();
        final Label newer = new Label();
        final Tooltip changedTip = ControlNames.tooltip();
        final Button open = new Button(tr("ade.running.open"));
        final Button log = new Button(tr("ade.running.log"));
        final Button restart = new Button(tr("ade.running.restart"));
        final Button stop = new Button(tr("ade.running.stop"));
        AdeRunningApps.App app = NOTHING;

        Row() {
            glyph.getStyleClass().add("ade-running-glyph");
            glyph.setMinWidth(Region.USE_PREF_SIZE);
            name.getStyleClass().add("ade-running-name");
            name.setFocusTraversable(true); // the row's stop for the keyboard: Enter opens, the Menu key lists all
            name.setAccessibleRole(AccessibleRole.TEXT);
            name.setMinWidth(0);
            name.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    if (!open(app)) {
                        showLog(app);
                    }
                    e.consume();
                }
            });
            detail.getStyleClass().add("ade-placeholder");
            detail.setMinWidth(0);
            newer.getStyleClass().add("ade-running-changed");
            newer.setMinWidth(0);
            Tooltip.install(newer, changedTip);
            AdeFolderPane.shown(newer, false);
            VBox text = new VBox(name, detail, newer);
            text.setMinWidth(0);
            text.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(text, Priority.ALWAYS);
            for (Button b : List.of(open, log, restart, stop)) {
                b.getStyleClass().addAll("flat", "small");
                b.setMinWidth(Region.USE_PREF_SIZE);
            }
            // Open shows the app in the Preview pane; Shift+Open in the system browser, as the menu's row does.
            boolean[] shift = {false};
            open.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> shift[0] = e.isShiftDown());
            open.addEventFilter(javafx.scene.input.KeyEvent.KEY_RELEASED, e -> shift[0] = e.isShiftDown());
            open.setOnAction(e -> {
                if (shift[0]) {
                    openInBrowser(app);
                } else {
                    open(app);
                }
                shift[0] = false;
            });
            log.setOnAction(e -> showLog(app));
            restart.setOnAction(e -> restartApp(app));
            stop.setOnAction(e -> stopApp(app));
            CommandTips.name(open, OPEN, () -> tr("ade.running.openTip", app.name(), url(firstPort())));
            CommandTips.name(log, SHOW_LOG, () -> tr("ade.running.logTip", app.name()));
            CommandTips.name(restart, RESTART, () -> tr("ade.running.restartTip", app.name()));
            CommandTips.name(stop, STOP, () -> tr("ade.running.stopTip", app.name()));
            box = UiZoom.spacing(new HBox(glyph, text, open, log, restart, stop), 6);
            box.setAlignment(Pos.CENTER_LEFT);
            box.getStyleClass().add("ade-running-row");
            box.focusWithinProperty().addListener((o, was, now) -> {
                if (now) {
                    reveal(box);
                }
            });
            box.setOnContextMenuRequested(e -> {
                menu().show(box, e.getScreenX(), e.getScreenY());
                e.consume();
            });
        }

        private int firstPort() {
            return app.ports().isEmpty() ? 0 : app.ports().getFirst();
        }

        void set(AdeRunningApps.App next) {
            boolean changed = !next.equals(app);
            app = next;
            if (!changed) {
                return;
            }
            box.getStyleClass().removeIf(s -> s.startsWith("ade-running-by-"));
            box.getStyleClass().add("ade-running-by-" + next.source().name().toLowerCase(java.util.Locale.ROOT));
            name.setText(next.name());
            detail.setText(detail(next));
            String since = changedWords(next.changes());
            newer.setText(since);
            changedTip.setText(changedTip(next.changes()));
            AdeFolderPane.shown(newer, !since.isEmpty());
            String spoken = tr("ade.running.row", next.name(), detail(next));
            name.setAccessibleText(since.isEmpty() ? spoken : tr("ade.running.rowChanged", spoken, since));
            AdeFolderPane.shown(restart, canRestart(next));
            AdeFolderPane.shown(open, !next.ports().isEmpty());
            AdeFolderPane.shown(log, next.ide() != null || next.log() != null);
            for (Button b : List.of(open, log, restart, stop)) {
                CommandTips.refresh(b);
            }
        }

        /** The row's right-click menu (MENU-05): its commands, each with its chord. */
        ContextMenu menu() {
            List<MenuItem> items = new ArrayList<>();
            if (open.isVisible()) {
                items.add(RowMenus.row(OPEN, Icons.open(), () -> open(app)));
                items.add(RowMenus.row(OPEN_IN_BROWSER, Icons.htmlPreview(), () -> openInBrowser(app)));
            }
            if (log.isVisible()) {
                items.add(RowMenus.row(SHOW_LOG, Icons.fileSheet(), () -> showLog(app)));
            }
            if (restart.isVisible()) {
                items.add(RowMenus.row(RESTART, Icons.refresh(), () -> restartApp(app)));
            }
            items.add(RowMenus.row(STOP, Icons.stopSquare(), () -> stopApp(app)));
            return new ContextMenu(items.toArray(MenuItem[]::new));
        }
    }

    /**
     * The shell commands the chat's agent ran, oldest first, at most {@link #MAX_COMMANDS}: read from its tool calls,
     * rebuilt in one go when attached. A tool call heard again (its update) replaces its command.
     */
    static final class Commands implements TranscriptView {
        static final int MAX_COMMANDS = 200;

        private final LinkedHashMap<String, String> byCall = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                return size() > MAX_COMMANDS;
            }
        };

        @Override
        public void apply(TranscriptEvent event) {
            switch (event) {
                case TranscriptEvent.ToolCall call -> {
                    AcpJson.ToolCall c = call.call();
                    String command = c.command();
                    if (command != null && !command.isBlank()) {
                        byCall.put(c.id(), command);
                    }
                }
                case TranscriptEvent.Cleared _ -> byCall.clear();
                default -> {}
            }
        }

        List<String> list() {
            return List.copyOf(byCall.values());
        }

        void clear() {
            byCall.clear();
        }
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** How many scans started. */
    int scans() {
        return scans;
    }

    /** Whether the loop waits for its next step. */
    boolean waiting() {
        return next.getStatus() == Animation.Status.RUNNING;
    }

    /** Whether the section scans: it shows a folder. */
    boolean active() {
        return active;
    }

    /** Whether a scan is under way. */
    boolean inFlight() {
        return inFlight;
    }

    /** The apps drawn; null before the first scan ended. */
    @Nullable
    List<AdeRunningApps.App> apps() {
        return apps;
    }

    String emptyText() {
        return empty.getText();
    }

    /** The app output shown under its row, null when none is. */
    @Nullable
    AdeRunLog log() {
        return log;
    }

    /** The commands of the chat followed. */
    List<String> commands() {
        return commands.list();
    }

    /** The row of {@code pid}'s Open, Show Log and Stop buttons, null when it has no row. */
    @Nullable
    List<Button> buttons(long pid) {
        Row row = shown.get(pid);
        return row == null ? null : List.of(row.open, row.log, row.stop);
    }

    /** The Restart button of {@code pid}'s row, null when it has no row. */
    @Nullable
    Button restartButton(long pid) {
        Row row = shown.get(pid);
        return row == null ? null : row.restart;
    }

    /** What {@code pid}'s row says of the files changed since it started, "" for nothing. */
    String changedText(long pid) {
        Row row = shown.get(pid);
        return row == null || !row.newer.isVisible() ? "" : row.newer.getText();
    }

    /** What the section says of a Restart, "" for nothing. */
    String noteText() {
        return note.isVisible() ? note.getText() : "";
    }

    /** The label {@link #noteText} is in. */
    Label note() {
        return note;
    }

    /** Has {@code next} count the changed files. */
    void countWith(AdeSourceChanges next) {
        changes = next;
    }

    /** The spoken text of {@code pid}'s row. */
    @Nullable
    String rowText(long pid) {
        Row row = shown.get(pid);
        return row == null ? null : row.name.getAccessibleText();
    }

    /** The right-click menu of {@code pid}'s row. */
    @Nullable
    ContextMenu menu(long pid) {
        Row row = shown.get(pid);
        return row == null ? null : row.menu();
    }

    /** The node the keyboard reaches first in {@code pid}'s row. */
    @Nullable
    Label rowName(long pid) {
        Row row = shown.get(pid);
        return row == null ? null : row.name;
    }
}
