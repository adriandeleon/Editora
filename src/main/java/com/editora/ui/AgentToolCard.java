package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableBox;
import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One tool call in the Agent transcript, kept up to date as the agent reports on it: a one-line head (open/closed
 * chevron, kind icon, title, status and how long it took) over a body that opens on demand (the files it touched,
 * each a link to the file at its line, and what it returned). A call that failed opens by itself, so the error is
 * seen; one that worked stays one line.
 *
 * <p>The head is a button to the keyboard and a screen reader: Enter or Space opens it, and its name says the
 * title and the status.
 */
final class AgentToolCard extends VBox {

    private final String id;
    private final LongSupplier nanoClock;
    private final long startedAt;
    private final Consumer<AcpJson.Location> onOpenLocation;

    /** The one-line head: a button (click, Enter or Space) that opens and closes the card. */
    private final PressableBox head = new PressableBox(() -> {});

    private final Label chevron = new Label();
    private final HBox iconSlot = new HBox();
    private final Label title = new Label();
    private final TextFlow commandFlow = new TextFlow();
    /** Holds {@link #commandFlow} on one line, cut at the head's edge. */
    private final OneLine commandLine = new OneLine(commandFlow);

    private final Label statusLabel = new Label();
    /** "+3 −1" across the files the call changed, and the problems in them, between the title and the status. */
    private final HBox badges = new HBox();

    private final VBox body = UiZoom.spacing(new VBox(), 4);
    private final FlowPane locationsPane = new FlowPane();
    private final Label outputLabel = new Label();
    /** The output coloured ({@link #outputNode}), and the output it was made for; null until one is. */
    private @Nullable Node colouredOutput;

    private @Nullable String colouredFor;

    private String titleText = "";
    private @Nullable String kind;
    private String status = "pending";
    private @Nullable String command;
    private List<AcpJson.Location> locations = List.of();
    private String output = "";
    private List<DiffPreview> diffs = List.of();
    private AcpJson.@Nullable Problems problems;
    /** The pictures it returned (a screenshot), shown as thumbnails under the head, open or not. */
    private List<com.editora.agent.TranscriptImage> images = List.of();
    /** The thumbnails of {@link #images}, or null for none. */
    private @Nullable Node imageStrip;

    private boolean expanded;
    /** Every step is shown (Agent: Show Every Step): the body shows, whatever its own open state. */
    private boolean detail;
    /** Whether the user opened or closed it: then a status change no longer opens it by itself. */
    private boolean userToggled;
    /** Whether it opened by itself to show its change (an edit), to close again when the next turn starts. */
    private boolean autoOpened;

    /** Opens a changed file's change in the diff viewer; null: no such link. */
    private @Nullable Consumer<String> onReviewDiff;

    /** Most lines of a change the card shows; the diff viewer has the rest. */
    static final int INLINE_DIFF_LINES = 12;

    private long elapsedNanos = -1;

    AgentToolCard(String id, LongSupplier nanoClock, Consumer<AcpJson.Location> onOpenLocation) {
        this.id = id;
        this.nanoClock = nanoClock;
        this.startedAt = nanoClock.getAsLong();
        this.onOpenLocation = onOpenLocation;
        getStyleClass().add("agent-tool-card");

        chevron.getStyleClass().add("agent-tool-chevron");
        chevron.setMinWidth(Region.USE_PREF_SIZE);
        iconSlot.getStyleClass().add("agent-tool-icon");
        iconSlot.setAlignment(Pos.CENTER);
        iconSlot.setMinWidth(Region.USE_PREF_SIZE);
        title.getStyleClass().add("agent-tool-title");
        title.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        title.setMinWidth(0);
        commandFlow.getStyleClass().add("agent-tool-command");
        statusLabel.getStyleClass().add("agent-tool-status");
        statusLabel.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);
        badges.getStyleClass().add("agent-tool-badges");
        badges.setAlignment(Pos.CENTER_LEFT);
        badges.setMinWidth(Region.USE_PREF_SIZE);
        UiZoom.spacing(badges, 4);
        head.getChildren().addAll(chevron, iconSlot, title, badges, statusLabel);
        head.getStyleClass().add("agent-tool-head");
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 6);
        head.setAction(this::toggleByUser);
        LazyTooltip.install(title, () -> command != null ? command : titleText);

        locationsPane.getStyleClass().add("agent-tool-locations");
        locationsPane.setHgap(6);
        locationsPane.setVgap(2);
        outputLabel.getStyleClass().add("agent-tool-output");
        outputLabel.setWrapText(true);
        body.getStyleClass().add("agent-tool-body");
        body.setManaged(false);
        body.setVisible(false);
        getChildren().addAll(head, body);
        refresh();
    }

    String id() {
        return id;
    }

    String status() {
        return status;
    }

    /** Whether its body shows: opened, or every step shown (Agent: Show Every Step). */
    boolean expanded() {
        return expanded || detail;
    }

    /** Agent: Show Every Step: on, the body shows whatever its own state; off, it is as it was. */
    void setDetail(boolean on) {
        if (detail != on) {
            detail = on;
            refresh();
        }
    }

    /** The head's text as a screen reader says it (tests). */
    String accessibleName() {
        return head.getAccessibleText();
    }

    /** Characters it holds, for the transcript's budget. */
    int chars() {
        int lines = 0;
        for (DiffPreview d : diffs) {
            for (DiffPreview.Line l : d.lines()) {
                lines += l.text().length();
            }
        }
        return titleText.length() + output.length() + (command == null ? 0 : command.length()) + lines;
    }

    List<DiffPreview> diffs() {
        return diffs;
    }

    /** Takes what {@code call} says; its null fields and empty lists leave what the card shows. */
    void apply(AcpJson.ToolCall call) {
        if (call.title() != null && !call.title().isEmpty()) {
            titleText = call.title();
        }
        if (call.kind() != null && !call.kind().isEmpty()) {
            kind = call.kind();
        }
        if (call.command() != null && !call.command().isBlank()) {
            command = call.command().strip();
        }
        if (!call.locations().isEmpty()) {
            locations = call.locations();
        }
        if (!call.output().isEmpty()) {
            output = call.output();
        }
        if (!call.diffs().isEmpty()) {
            boolean first = diffs.isEmpty();
            diffs = call.diffs();
            if (first && !userToggled) {
                expanded = true; // a change is what matters most in a turn: it shows, not one click away
                autoOpened = true;
            }
        }
        if (call.problems() != null) {
            problems = call.problems();
        }
        if (!call.images().isEmpty() && !call.images().equals(images)) {
            images = call.images();
            showImages();
        }
        if (call.status() != null && !call.status().isEmpty() && !call.status().equals(status)) {
            status = call.status();
            if (finished(status) && elapsedNanos < 0) {
                elapsedNanos = nanoClock.getAsLong() - startedAt;
            }
            if ("failed".equals(status) && !userToggled) {
                expanded = true;
            }
        }
        refresh();
    }

    /**
     * Shows {@link #images} as thumbnails under the head (docs/ade-transcript.md, "Images"): a screenshot is what the
     * call is for, so it shows without opening the card. Named by the call's title.
     */
    private void showImages() {
        if (imageStrip != null) {
            getChildren().remove(imageStrip);
        }
        imageStrip = AgentImages.strip(images, titleText.isEmpty() ? tr("agent.tool.untitled") : firstLine(titleText));
        if (imageStrip != null) {
            getChildren().add(1, imageStrip);
        }
    }

    /** The thumbnails it shows, or null for none (tests). */
    @Nullable
    Node imageStrip() {
        return imageStrip;
    }

    /** Marks a call the agent never finished (the turn ended or was stopped) as stopped, not running forever. */
    void abandon() {
        if (!finished(status)) {
            status = "cancelled";
            refresh();
        }
    }

    /** Sets what "Open diff beside the chat" does for a changed file. */
    void setOnReviewDiff(@Nullable Consumer<String> onReviewDiff) {
        this.onReviewDiff = onReviewDiff;
    }

    /** A new turn started: a change that opened by itself closes (one the user opened stays as they left it). */
    void collapseIfAutoOpened() {
        if (autoOpened && !userToggled && !"failed".equals(status)) {
            autoOpened = false;
            setExpanded(false);
        }
    }

    /** Whether a status or what it did makes it a quiet step (see {@link #quiet(String, String, boolean)}). */
    boolean quiet() {
        return quiet(kind, status, !diffs.isEmpty());
    }

    /**
     * Pure: whether a call is a quiet step, one line without a card: it only looked (read, search, fetch, think) and
     * did not fail. An edit, a command, a failure or anything unknown keeps its card.
     */
    static boolean quiet(@Nullable String kind, String status, boolean changed) {
        if (changed || "failed".equals(status) || kind == null) {
            return false;
        }
        return switch (kind) {
            case "read", "search", "fetch", "think" -> true;
            default -> false;
        };
    }

    /** The title as its head says it (tests, and a step group's summary). */
    String titleText() {
        if (command != null && "execute".equals(kind)) {
            return firstLine(command);
        }
        return titleText.isEmpty() ? tr("agent.tool.untitled") : firstLine(titleText);
    }

    void setExpanded(boolean open) {
        expanded = open;
        refresh();
    }

    private void toggleByUser() {
        userToggled = true;
        setExpanded(!expanded());
    }

    static boolean finished(String status) {
        return "completed".equals(status) || "failed".equals(status) || "cancelled".equals(status);
    }

    private void refresh() {
        getStyleClass().removeAll("running", "completed", "failed", "cancelled", "quiet");
        getStyleClass().add(styleOf(status));
        if (quiet()) {
            getStyleClass().add("quiet");
        }
        boolean open = expanded();
        chevron.setText(open ? "▾" : "▸");
        String shownKind = kind == null ? "" : kind;
        if (!shownKind.equals(iconSlot.getUserData())) {
            iconSlot.getChildren().setAll(iconFor(kind));
            iconSlot.setUserData(shownKind);
        }
        if (command != null && "execute".equals(kind)) {
            title.setText(null);
            title.setGraphic(commandLine);
            if (commandFlow.getUserData() != command) {
                commandFlow.getChildren().setAll(commandRuns(command));
                commandFlow.setUserData(command);
            }
        } else {
            title.setGraphic(null);
            title.setText(titleText.isEmpty() ? tr("agent.tool.untitled") : firstLine(titleText));
        }
        statusLabel.setText(statusText());
        refreshBadges();
        head.setAccessibleText(tr(
                open ? "agent.tool.accessibleOpen" : "agent.tool.accessibleClosed",
                command != null ? command : titleText,
                tr("agent.tool.status." + styleOf(status)) + (problems == null ? "" : ", " + problemsText(problems))));
        body.setManaged(open);
        body.setVisible(open);
        if (open) {
            fillBody();
        }
    }

    private void fillBody() {
        locationsPane.getChildren().clear();
        for (AcpJson.Location l : locations) {
            PressableLabel link = new PressableLabel(() -> onOpenLocation.accept(l));
            link.setText(locationText(l));
            link.getStyleClass().add("agent-tool-location");
            link.setAccessibleHelp(tr("agent.openFileTooltip"));
            LazyTooltip.install(link, () -> l.path());
            locationsPane.getChildren().add(link);
        }
        outputLabel.setText(output);
        body.getChildren().clear();
        if (!locations.isEmpty() && diffs.isEmpty()) { // a change names its own file
            body.getChildren().add(locationsPane);
        }
        for (DiffPreview d : diffs) {
            body.getChildren().add(AgentDiffView.of(d, onOpenLocation, onReviewDiff, INLINE_DIFF_LINES));
        }
        if (command != null && !"execute".equals(kind)) {
            body.getChildren().add(new TextFlow(commandRuns(command).toArray(Node[]::new)));
        }
        // A change shows as its diff; what the tool told the model about it (the edited lines again) only when it
        // failed.
        boolean outputShown = !output.isEmpty() && (diffs.isEmpty() || "failed".equals(status));
        if (outputShown) {
            body.getChildren().add(outputNode());
        } else if (output.isEmpty() && locations.isEmpty() && diffs.isEmpty()) {
            Label none = new Label(tr("agent.tool.noOutput"));
            none.getStyleClass().add("agent-tool-none");
            body.getChildren().add(none);
        }
    }

    /**
     * What the body shows for the output: coloured when it plainly is JSON, XML or HTML, or one fenced block with a
     * language ({@link CodeSnippets#guess}), else the plain label. Coloured off the FX thread: the label shows until
     * the colours come, then gives its place to them. Only an open card asks, and an output coloured once is kept.
     */
    private Node outputNode() {
        String now = output;
        if (now.equals(colouredFor) && colouredOutput != null) {
            return colouredOutput;
        }
        CodeSnippets.Guess guess = CodeSnippets.guess(now);
        String text = now.endsWith("\n") ? now.substring(0, now.length() - 1) : now;
        if (guess == null) {
            return outputLabel;
        }
        var known = com.editora.editor.highlight.SnippetHighlighter.lines(
                guess.lang(), text.substring(guess.from(), guess.to()), lines -> {
                    if (!now.equals(output)) {
                        return; // the output changed meanwhile: its own ask colours it
                    }
                    colouredFor = now;
                    colouredOutput = CodeSnippets.outputFlow(CodeSnippets.outputLines(now, guess, lines));
                    int at = body.getChildren().indexOf(outputLabel);
                    if (at >= 0) {
                        body.getChildren().set(at, colouredOutput);
                    }
                });
        if (known != null) {
            colouredFor = now;
            colouredOutput = CodeSnippets.outputFlow(CodeSnippets.outputLines(now, guess, known));
        }
        return now.equals(colouredFor) && colouredOutput != null ? colouredOutput : outputLabel;
    }

    private void refreshBadges() {
        int added = 0;
        int removed = 0;
        for (DiffPreview d : diffs) {
            added += d.added();
            removed += d.removed();
        }
        badges.getChildren().setAll(AgentDiffView.counts(added, removed));
        if (problems != null) {
            Label p = new Label(problemsText(problems));
            p.getStyleClass().addAll("agent-problems", problemsStyle(problems));
            badges.getChildren().add(p);
        }
    }

    /** Pure: "No problems", "2 errors", "1 error, 3 warnings". */
    static String problemsText(AcpJson.Problems p) {
        if (p.errors() == 0 && p.warnings() == 0) {
            return tr("agent.problems.none");
        }
        if (p.warnings() == 0) {
            return tr("agent.problems.errors", p.errors());
        }
        if (p.errors() == 0) {
            return tr("agent.problems.warnings", p.warnings());
        }
        return tr("agent.problems.both", p.errors(), p.warnings());
    }

    static String problemsStyle(AcpJson.Problems p) {
        return p.errors() > 0 ? "errors" : p.warnings() > 0 ? "warnings" : "clear";
    }

    private String statusText() {
        String glyph = glyphFor(status);
        // A call that arrived finished (a resumed session's replay) took no time we saw: no "0.0 s".
        return elapsedNanos > 0 ? glyph + " " + duration(elapsedNanos) : glyph;
    }

    /** Pure: the status glyph shown at the end of the head. */
    static String glyphFor(String status) {
        return switch (status) {
            case "completed" -> "✓";
            case "failed" -> "✗";
            case "cancelled" -> "■";
            case "in_progress" -> "…";
            default -> "○";
        };
    }

    /** Pure: the style class for a status (any unknown one reads as running). */
    static String styleOf(String status) {
        return switch (status) {
            case "completed", "failed", "cancelled" -> status;
            default -> "running";
        };
    }

    /** Pure: "0.4 s", "12 s", "2 min 5 s". */
    static String duration(long nanos) {
        double seconds = nanos / 1e9;
        if (seconds < 10) {
            return String.format(Locale.ROOT, "%.1f s", Math.max(0, seconds));
        }
        long s = Math.round(seconds);
        return s < 60 ? s + " s" : (s / 60) + " min " + (s % 60) + " s";
    }

    /** Pure: a location as its chip says it, "Foo.java:42" (the file's name; the tooltip has the path). */
    static String locationText(AcpJson.Location l) {
        String name;
        try {
            Path file = Path.of(l.path()).getFileName();
            name = file == null ? l.path() : file.toString();
        } catch (RuntimeException e) {
            name = l.path();
        }
        return l.line() == null ? name : name + ":" + l.line();
    }

    private static String firstLine(String s) {
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl) + " …";
    }

    private static List<Node> commandRuns(String command) {
        return AgentCommandHighlighter.spans(firstLine(command)).stream()
                .map(span -> {
                    Text run = new Text(span.text());
                    if (span.styleClass() != null) {
                        run.getStyleClass().addAll("text", span.styleClass());
                    } else {
                        run.getStyleClass().add("agent-cmd-plain");
                    }
                    return (Node) run;
                })
                .toList();
    }

    /** The icon for an ACP tool kind. */
    static Node iconFor(@Nullable String kind) {
        return switch (kind == null ? "" : kind) {
            case "read" -> Icons.fileSheet();
            case "edit", "delete", "move" -> Icons.edit();
            case "search" -> Icons.find();
            case "execute" -> Icons.terminal();
            case "fetch" -> Icons.open();
            default -> Icons.tools();
        };
    }

    /**
     * One line of rich text, cut where its width ends. A {@link TextFlow} wraps whenever it is given less than its
     * preferred width, and a command in a card's head was: its lines drew over the cards above and below, the head
     * keeping the height of one. Here the flow always gets its whole width and the box clips it.
     */
    static final class OneLine extends Region {
        private final TextFlow flow;
        private final javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();

        OneLine(TextFlow flow) {
            this.flow = flow;
            getChildren().add(flow);
            setClip(clip);
            setMinWidth(0);
        }

        @Override
        protected double computePrefWidth(double height) {
            return flow.prefWidth(-1);
        }

        @Override
        protected double computePrefHeight(double width) {
            return flow.prefHeight(-1);
        }

        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected void layoutChildren() {
            double w = flow.prefWidth(-1);
            double h = flow.prefHeight(-1);
            flow.resizeRelocate(0, Math.max(0, (getHeight() - h) / 2), w, h);
            clip.setWidth(getWidth());
            clip.setHeight(getHeight());
        }
    }
}
