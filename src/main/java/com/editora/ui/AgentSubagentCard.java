package com.editora.ui;

import java.time.Instant;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.PressableBox;
import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;
import com.editora.session.SubagentRun;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A subagent of the chat's agent, as a card (docs/ade-side-sessions.md, A2): a head (open/folded chevron, state,
 * "Agent · its title · its role", how many steps and how long, and Stop while it runs and may be stopped) over one
 * line, the latest step while it runs, or once it ended the start of its report (the call's result). The ADE
 * transcript shows its steps under it when it is open ({@link AdeTranscript}); the IDE panel shows it folded only,
 * with Show steps in the ADE.
 *
 * <p>The head is a button to the keyboard and a screen reader: Enter or Space opens and folds it, Right opens it and
 * Left folds it, as on a sidebar heading; its accessible text says the subagent's title, its state, its steps and
 * whether it is open.
 */
final class AgentSubagentCard extends VBox {

    /** Whether it opens at all (the IDE panel's card does not: its steps are the ADE's). */
    private final boolean opens;

    private final Runnable onToggle;

    private final PressableBox head = new PressableBox(() -> {});
    private final Label chevron = new Label();
    private final Label state = new Label();
    private final Label title = new Label();
    private final Label meta = new Label();
    private final Button stop = new Button(tr("agent.subagent.stop"));
    private final Label line = new Label();

    private @Nullable SubagentRun run;
    private @Nullable String report;
    private boolean open;

    /**
     * A card that opens and folds with {@code onToggle} ({@code opens}), stops the run with {@code onStop} (null: no
     * Stop), and offers {@code onShowInAde} under it (null: not offered).
     */
    AgentSubagentCard(boolean opens, Runnable onToggle, @Nullable Runnable onStop, @Nullable Runnable onShowInAde) {
        this.opens = opens;
        this.onToggle = onToggle;
        getStyleClass().addAll("agent-tool-card", "agent-subagent-card");

        chevron.getStyleClass().add("agent-tool-chevron");
        chevron.setMinWidth(Region.USE_PREF_SIZE);
        chevron.setVisible(opens);
        chevron.setManaged(opens);
        state.getStyleClass().add("agent-subagent-state");
        state.setMinWidth(Region.USE_PREF_SIZE);
        title.getStyleClass().add("agent-tool-title");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        meta.getStyleClass().add("agent-tool-status");
        meta.setMinWidth(Region.USE_PREF_SIZE);
        stop.getStyleClass().addAll("small", "agent-subagent-stop");
        stop.setFocusTraversable(true);
        stop.setOnAction(e -> {
            if (onStop != null) {
                onStop.run();
            }
            e.consume();
        });
        head.getChildren().addAll(chevron, state, title, meta);
        if (onStop != null) {
            head.getChildren().add(stop);
        }
        head.getStyleClass().addAll("agent-tool-head", "agent-subagent-head");
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 6);
        head.setAction(() -> {
            if (opens) {
                onToggle.run();
            }
        });
        // Right opens and Left folds, as on a sidebar heading; Enter and Space are the head's own (it is a button).
        head.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (opens && !e.isShortcutDown() && !e.isAltDown() && !e.isShiftDown()) {
                if (e.getCode() == KeyCode.RIGHT && !open || e.getCode() == KeyCode.LEFT && open) {
                    onToggle.run();
                    e.consume();
                }
            }
        });

        line.getStyleClass().add("agent-subagent-line");
        line.setTextOverrun(OverrunStyle.ELLIPSIS);
        line.setMinWidth(0);
        line.setMaxWidth(Double.MAX_VALUE);
        getChildren().addAll(head, line);
        if (onShowInAde != null) {
            PressableLabel show = new PressableLabel(onShowInAde);
            show.setText(tr("agent.subagent.showInAde"));
            show.getStyleClass().addAll("agent-tool-location", "agent-subagent-show");
            getChildren().add(show);
        }
    }

    /** The head: the card's button (tests, focus). */
    PressableBox head() {
        return head;
    }

    /** Its Stop button (tests). */
    Button stopButton() {
        return stop;
    }

    /** The line under the head: the latest step, or the report's start (tests). */
    Label line() {
        return line;
    }

    boolean open() {
        return open;
    }

    /** Shows {@code now} with {@code report} (the call's result; null while it has none), open or folded. */
    void show(SubagentRun now, @Nullable String report, boolean open) {
        showQueued = false; // what a showSoon waited to show is this, or older
        this.run = now;
        this.report = report;
        this.open = opens && open;
        String style = styleOf(now);
        if (!getStyleClass().contains(style)) { // a style class taken off and put back makes the card's CSS apply again
            getStyleClass().removeAll("running", "completed", "failed", "cancelled", "waiting");
            getStyleClass().add(style);
        }
        chevron.setText(this.open ? "▾" : "▸");
        state.setText(glyphOf(now));
        String name = now.title().isBlank() ? tr("agent.subagent.untitled") : now.title();
        title.setText(
                showsRole(name, now.description())
                        ? tr("agent.subagent.headWithRole", name, now.description())
                        : tr("agent.subagent.head", name));
        // Its own name, so several running subagents' Stops are told apart by a screen reader (C13).
        String stopName = tr("agent.subagent.stopNamed", name);
        if (!stopName.equals(stop.getAccessibleText())) {
            stop.setAccessibleText(stopName);
            com.editora.editor.ControlNames.tip(stop, stopName);
        }
        meta.setText(tr("agent.subagent.meta", tr("agent.subagent.steps", now.calls()), duration(now)));
        boolean stoppable = now.active() && now.cancellable();
        if (!stoppable) {
            stop.setDisable(false); // ended: a later run of the card starts afresh
        }
        stop.setVisible(stoppable);
        stop.setManaged(stoppable);
        String shown;
        if (now.active()) {
            String latest = now.latestStep();
            shown = latest == null ? "" : latest; // folded or open: the latest step, while it runs
        } else if (now.failedRun() && now.error() != null) {
            shown = now.error();
        } else {
            shown = report == null ? "" : tr("agent.subagent.report", firstLine(report));
        }
        line.setText(shown);
        line.setVisible(!shown.isEmpty());
        line.setManaged(!shown.isEmpty());
        head.setAccessibleText(tr(
                !opens
                        ? "agent.subagent.accessible"
                        : this.open ? "agent.subagent.accessibleOpen" : "agent.subagent.accessibleFolded",
                name,
                tr("agent.subagent.state." + style),
                tr("agent.subagent.steps", now.calls())));
    }

    /** Whether a {@link #showSoon} waits for the next pulse. */
    private boolean showQueued;

    /**
     * {@link #show} on the next pulse, once however many times it is asked before then: a run streaming its steps
     * redraws its card once per pulse, not once per step. {@link #run()} and {@link #report()} answer at once.
     */
    void showSoon(SubagentRun now, @Nullable String report, boolean open) {
        this.run = now;
        this.report = report;
        queuedOpen = open;
        if (!showQueued) {
            showQueued = true;
            Platform.runLater(() -> {
                SubagentRun latest = run;
                if (showQueued && latest != null) {
                    show(latest, this.report, queuedOpen);
                }
            });
        }
    }

    /** Whether the card is open in the {@link #showSoon} waiting. */
    private boolean queuedOpen;

    /** The agent was asked to stop it: Stop is not offered again until it says so (the run's next state). */
    void stopAsked() {
        stop.setDisable(true);
    }

    /** The report it shows (the call's result), or null while it has none. */
    @Nullable
    String report() {
        return report;
    }

    /** The run it shows, or null before the first {@link #show}. */
    @Nullable
    SubagentRun run() {
        return run;
    }

    /** Pure: the style class of a run's state: running, waiting, completed, failed or cancelled. */
    static String styleOf(SubagentRun run) {
        if (SubagentRun.REQUIRES_ACTION.equals(run.state())) {
            return "waiting";
        }
        if (run.active() || !SubagentRun.IDLE.equals(run.state())) {
            return "running";
        }
        if (run.failedRun()) {
            return "failed";
        }
        return "cancelled".equals(run.stopReason()) ? "cancelled" : "completed";
    }

    /** Pure: the glyph of a run's state. */
    static String glyphOf(SubagentRun run) {
        return switch (styleOf(run)) {
            case "waiting" -> "!";
            case "completed" -> "✓";
            case "failed" -> "✗";
            case "cancelled" -> "■";
            default -> "◌";
        };
    }

    /**
     * Pure: how long it worked ("12 s"), until now while it runs, without the time it waited on the user (ADE UI/UX
     * review 2026-12-11, V8).
     */
    static String duration(SubagentRun run) {
        return AgentToolCard.duration(Math.max(0, run.worked(Instant.now()).toNanos()));
    }

    /**
     * Whether the head names the subagent's role after its title: not when there is none, or when the title begins
     * with it already ("Explore the code" of an "Explore" subagent read "Agent · Explore the code · Explore", V8). Pure.
     */
    static boolean showsRole(String title, String role) {
        String r = role.strip();
        if (r.isEmpty()) {
            return false;
        }
        String t = title.strip();
        if (!t.regionMatches(true, 0, r, 0, r.length())) {
            return true;
        }
        return t.length() > r.length() && Character.isLetterOrDigit(t.charAt(r.length()));
    }

    private static String firstLine(String s) {
        String t = s.strip();
        int nl = t.indexOf('\n');
        return nl < 0 ? t : t.substring(0, nl) + " …";
    }
}
