package com.editora.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.Timeline;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An objective's timeline in the History pane (C10, docs/design/ade/objectives.md): its events and the points its files
 * are kept at, newest first, under the plan step each belongs to. A point opens by a press, one at a time, and offers
 * what can be done with it: compare it with the files now or with another point, put the files back to it, or start
 * another attempt from it ({@link AdeTimelineActions}). FX thread.
 */
final class AdeObjectiveTimeline extends VBox {

    /** Entries listed at first, and added by Show Older. */
    static final int PAGE = 50;

    /** What a point is compared with: the files now. */
    static final String NOW = "now";

    /** What a turn's point is compared with: the files as the turn began. */
    static final String BEFORE = "before";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    /** One choice of Compare with. */
    record Choice(String id, String name) {}

    private final AdeObjectives objectives;
    private @Nullable Objective shown;
    private List<ObjectiveEvent> events = List.of();
    private int listed = PAGE;

    /** The id of the point opened; empty for none. */
    private String open = "";

    /** What the opened point is compared with. */
    private String with = NOW;

    private @Nullable ComboBox<Choice> choices;

    /** A change came while the list of choices was open: shown once it closes. */
    private boolean late;

    AdeObjectiveTimeline(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add("ade-timeline");
        UiZoom.spacing(this, 4);
    }

    /** Shows {@code o}'s timeline, {@code log} its events, oldest first. */
    void show(Objective o, List<ObjectiveEvent> log) {
        Objective was = shown;
        if (was == null || !was.id().equals(o.id())) {
            open = "";
            with = NOW;
            listed = PAGE;
        }
        shown = o;
        events = log;
        ComboBox<Choice> box = choices;
        if (box != null && box.isShowing()) {
            late = true;
            return;
        }
        fill();
    }

    private void fill() {
        late = false;
        Objective o = shown;
        if (o == null) {
            return;
        }
        String focused = focusedKey();
        choices = null;
        List<Timeline.Entry> all = Timeline.of(o, events).entries();
        List<Node> rows = new ArrayList<>();
        if (all.isEmpty()) {
            rows.add(styled(new Label(tr("ade.objective.activity.none")), "ade-objective-section-note"));
            getChildren().setAll(rows);
            return;
        }
        Label heading = new Label(
                all.size() > listed ? tr("ade.timeline.some", listed, all.size()) : tr("ade.timeline.heading"));
        rows.add(styled(heading, "ade-objective-heading"));
        String step = null;
        int from = Math.max(0, all.size() - listed);
        for (int i = all.size() - 1; i >= from; i--) {
            Timeline.Entry e = all.get(i);
            if (o.plan().exists() && !e.step().equals(step)) {
                step = e.step();
                rows.add(styled(new Label(stepText(o, step)), "ade-timeline-step"));
            }
            switch (e) {
                case Timeline.Happened h -> rows.add(eventRow(o, h.event()));
                case Timeline.Kept k -> rows.add(pointRow(o, k.point()));
            }
        }
        if (from > 0) {
            Button older = new Button(tr("ade.timeline.older"));
            older.getStyleClass().add("ade-objective-action");
            older.setUserData("older");
            older.setOnAction(e -> {
                listed += PAGE;
                fill();
            });
            rows.add(older);
        }
        getChildren().setAll(rows);
        if (focused != null) {
            focus(focused);
        }
    }

    /** The key of the control of it that has the keyboard, to give it back once filled again; null for none. */
    private @Nullable String focusedKey() {
        Node at = getScene() == null ? null : getScene().getFocusOwner();
        for (Node n = at; n != null; n = n.getParent()) {
            if (n == this) {
                return at != null && at.getUserData() instanceof String key ? key : null;
            }
        }
        return null;
    }

    private void focus(String key) {
        for (Node n : lookupAll(".ade-timeline-focus")) {
            if (key.equals(n.getUserData())) {
                n.requestFocus();
                return;
            }
        }
    }

    private static <T extends Node> T keyed(T node, String key) {
        node.getStyleClass().add("ade-timeline-focus");
        node.setUserData(key);
        return node;
    }

    private static Label styled(Label l, String style) {
        l.getStyleClass().add(style);
        l.setWrapText(true);
        return l;
    }

    private static String stepText(Objective o, String id) {
        return id.isEmpty()
                ? tr("ade.timeline.noStep")
                : o.plan().step(id).map(s -> id + "  " + s.text()).orElse(id);
    }

    /** {@code at} as the time, with its day when that is not today; empty when not known. */
    private static String time(long at) {
        if (at <= 0) {
            return "";
        }
        ZonedDateTime when = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        String time = TIME.format(when);
        return (when.toLocalDate().equals(LocalDate.now(ZoneId.systemDefault()))
                        ? time
                        : DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).format(when) + " " + time)
                + "  ";
    }

    private Node eventRow(Objective o, ObjectiveEvent e) {
        Label row = styled(new Label(time(e.at()) + AdeObjectiveCard.eventText(e, o)), "ade-objective-event");
        boolean forked = e.kind() == ObjectiveEvent.Kind.FORKED;
        if (!forked && e.kind() != ObjectiveEvent.Kind.FORK_OF) {
            return row;
        }
        String other = e.detail().substring(e.detail().lastIndexOf('=') + 1);
        if (objectives.find(other) == null) {
            return row;
        }
        Hyperlink link = keyed(
                new Hyperlink(tr(forked ? "ade.timeline.showFork" : "ade.timeline.showOriginal")), "link:" + e.seq());
        link.getStyleClass().add("ade-timeline-link");
        link.setOnAction(a -> objectives.open(other, AdeObjectives.Focus.OVERVIEW, ""));
        return new VBox(row, link);
    }

    // ---- a point ----

    private Node pointRow(Objective o, Timeline.Point p) {
        String name = AdeObjectiveCard.pointName(o, p.id());
        String note = switch (p.kind()) {
            case START -> tr("ade.timeline.note.start");
            case TURN ->
                tr("ade.timeline.note.turn", p.files())
                        + (p.steps().isEmpty() ? "" : " · " + String.join(", ", p.steps()));
            case BEFORE_RESTORE -> tr("ade.timeline.note.kept");
        };
        boolean opened = p.id().equals(open);
        Button head = keyed(new Button((opened ? "▾ " : "▸ ") + time(p.at()) + name + " · " + note), "point:" + p.id());
        head.getStyleClass().addAll("flat", "ade-timeline-point");
        head.setWrapText(true);
        head.setMaxWidth(Double.MAX_VALUE);
        head.setAlignment(Pos.CENTER_LEFT);
        String tip = tr(opened ? "ade.timeline.close" : "ade.timeline.open");
        ControlNames.tip(head, tip);
        head.setAccessibleText(time(p.at()) + name + ", " + note + ", " + tip);
        head.setOnAction(e -> {
            open = opened ? "" : p.id();
            with = NOW;
            fill();
        });
        VBox row = new VBox(head);
        row.getStyleClass().add("ade-timeline-point-row");
        if (opened) {
            row.getChildren().add(inspector(o, p));
        }
        return row;
    }

    /** What can be done with {@code p}. */
    private Node inspector(Objective o, Timeline.Point p) {
        List<Choice> offered = new ArrayList<>();
        offered.add(new Choice(NOW, tr("ade.timeline.now")));
        if (!p.before().isEmpty()) {
            offered.add(new Choice(BEFORE, tr("ade.timeline.before")));
        }
        Timeline.points(o).reversed().stream()
                .filter(x -> !x.id().equals(p.id()))
                .forEach(x -> offered.add(new Choice(x.id(), AdeObjectiveCard.pointName(o, x.id()))));
        ComboBox<Choice> box = keyed(new ComboBox<>(), "with");
        box.getItems().setAll(offered);
        box.setCellFactory(v -> new NameCell());
        box.setButtonCell(new NameCell());
        box.setValue(
                offered.stream().filter(c -> c.id().equals(with)).findFirst().orElse(offered.getFirst()));
        box.setAccessibleText(tr("ade.timeline.compareWith"));
        box.valueProperty().addListener((ob, was, now) -> {
            if (now != null) {
                with = now.id();
            }
        });
        box.showingProperty().addListener((ob, was, now) -> {
            if (!now && late) {
                javafx.application.Platform.runLater(this::fill); // once the choice made is taken
            }
        });
        choices = box;
        Label label = new Label(tr("ade.timeline.compareWith"));
        label.getStyleClass().add("ade-timeline-label");
        label.setLabelFor(box);
        label.setMinWidth(Region.USE_PREF_SIZE);
        Button compare = action("compare", "ade.timeline.compare", "ade.timeline.compare.tip", null);
        compare.setOnAction(e -> act(now -> objectives.timeline().compare(now, p, with)));
        Button restore = action(
                "restore",
                "ade.timeline.restore",
                "ade.timeline.restore.tip",
                objectives.timeline().restoreUnavailable(o, p));
        restore.setOnAction(e -> act(now -> objectives.timeline().restore(now, p)));
        Button fork = action(
                "fork",
                "ade.fork.menu",
                "ade.timeline.fork.tip",
                objectives.timeline().forkUnavailable(o));
        fork.setOnAction(e -> act(now -> objectives.timeline().fork(now, p)));
        VBox all = UiZoom.spacing(new VBox(flow(label, box, compare), flow(restore, fork)), 4);
        all.getStyleClass().add("ade-timeline-inspector");
        return all;
    }

    private static FlowPane flow(Node... nodes) {
        FlowPane flow = new FlowPane(nodes);
        flow.getStyleClass().add("ade-timeline-flow");
        flow.setRowValignment(javafx.geometry.VPos.CENTER);
        return flow;
    }

    /** A button of the inspector; its tooltip says {@code why} it cannot run now, as pressing it does. */
    private static Button action(String id, String key, String tip, @Nullable String why) {
        Button b = keyed(new Button(tr(key)), id);
        b.getStyleClass().add("ade-objective-action");
        b.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(b, tr(why == null ? tip : why));
        b.setAccessibleText(tr(key) + (why == null ? "" : ", " + tr(why)));
        if (why != null) {
            b.getStyleClass().add("unavailable");
        }
        return b;
    }

    private void act(java.util.function.Consumer<Objective> action) {
        Objective o = shown;
        if (o != null) {
            action.accept(o);
        }
    }

    private static final class NameCell extends ListCell<Choice> {
        @Override
        protected void updateItem(@Nullable Choice item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.name());
        }
    }

    // ---- for tests ----

    /** The events' lines. */
    List<String> eventLines() {
        return lookupAll(".ade-objective-event").stream()
                .map(n -> ((Label) n).getText())
                .toList();
    }

    /** The points' rows, newest first. */
    List<Button> pointRows() {
        return lookupAll(".ade-timeline-point").stream().map(Button.class::cast).toList();
    }

    /** The steps' headings, newest first. */
    List<String> stepLines() {
        return lookupAll(".ade-timeline-step").stream()
                .map(n -> ((Label) n).getText())
                .toList();
    }

    /** The control keyed {@code key}: {@code compare}, {@code restore}, {@code fork}, {@code older}; null for none. */
    @Nullable
    Node control(String key) {
        return lookupAll("*").stream()
                .filter(n -> key.equals(n.getUserData()))
                .findFirst()
                .orElse(null);
    }

    /** Compare with's choices; null while no point is open. */
    @Nullable
    ComboBox<Choice> choices() {
        return choices;
    }
}
