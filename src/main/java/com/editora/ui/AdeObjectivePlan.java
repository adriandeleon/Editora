package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.objective.Objective;
import com.editora.objective.Plan;
import com.editora.objective.PlanEdit;
import com.editora.objective.PlanGraph;
import com.editora.objective.PlanStep;
import com.editora.objective.Role;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An objective's plan in the Plan pane (O6, C5): its heading, what changed its scope, the developer's changes its lead
 * has not heard of, and the steps as a list, or as a graph when some wait for others. Each step's menu adds one after
 * it, moves it, has it done again, cancels it, gives it to another run, or shows what the turn that completed it
 * changed; every change is a revision of the plan. FX thread.
 */
final class AdeObjectivePlan extends VBox {

    /** The longest text a box of the graph shows; its tooltip has the rest. */
    static final int BOX_TEXT = 90;

    private final AdeObjectives objectives;

    private final ToggleButton list = new ToggleButton(tr("ade.objective.plan.list"));
    private final ToggleButton graph = new ToggleButton(tr("ade.objective.plan.graph"));
    private final HBox views = new HBox(list, graph);

    /** Where a step is being typed: kept while the plan changes under it, so that nothing typed is lost. */
    private final TextField adding = new TextField();

    /** The step it goes after, empty for first; null while none is being added. */
    private @Nullable String addingAfter;

    /** Each step's control that opens its menu, by its id: the keyboard goes back to it after a change. */
    private final Map<String, Control> menus = new HashMap<>();

    private @Nullable AdePlanGraph drawn;
    private @Nullable Objective shown;

    AdeObjectivePlan(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add("ade-objective-plan-view");
        UiZoom.spacing(this, 4);
        ToggleGroup group = new ToggleGroup();
        for (ToggleButton b : List.of(list, graph)) {
            b.getStyleClass().addAll("flat", "review-by");
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setToggleGroup(group);
            b.setOnAction(e -> {
                b.setSelected(true); // one is always chosen
                fill();
            });
        }
        ControlNames.tip(list, tr("ade.objective.plan.list.tip"));
        ControlNames.tip(graph, tr("ade.objective.plan.graph.tip"));
        list.setSelected(true);
        adding.getStyleClass().add("ade-objective-step-field");
        adding.setPromptText(tr("ade.objective.plan.add.prompt"));
        adding.setOnAction(e -> add());
        adding.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                String after = addingAfter;
                stopAdding();
                focusStep(after);
                e.consume();
            }
        });
    }

    /** Shows {@code o}'s plan. */
    void show(Objective o) {
        Objective was = shown;
        if (was != null && !was.id().equals(o.id())) {
            addingAfter = null;
            adding.clear();
        }
        shown = o;
        fill();
    }

    private void fill() {
        Objective o = shown;
        if (o == null) {
            return;
        }
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        String on = menus.entrySet().stream()
                .filter(e -> e.getValue() == owner)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
        boolean typing = owner == adding;
        int caret = adding.getCaretPosition();
        menus.clear();
        drawn = null;
        Plan p = o.plan();
        List<PlanStep> live = p.live();
        String after = addingAfter;
        if (after != null
                && (o.state().terminal() || !after.isEmpty() && live.stream().noneMatch(s -> s.id().equals(after)))) {
            addingAfter = o.state().terminal() || live.isEmpty()
                    ? null
                    : live.getLast().id(); // its place is gone
        }
        List<Node> rows = new ArrayList<>();
        if (p.exists()) {
            rows.add(heading(o, p, live));
            Plan.Change change = p.change();
            if (change != null && change.material() && change.revision() == p.revision()) {
                Label scope =
                        new Label(tr("ade.objective.plan.scope", change.revision(), change.added(), change.dropped()));
                scope.setWrapText(true);
                scope.getStyleClass().addAll("ade-objective-plan-scope", "plan-scope-warn");
                rows.add(scope);
            }
        } else {
            Label none = new Label(tr("ade.objective.plan.none"));
            none.setWrapText(true);
            none.getStyleClass().add("ade-objective-section-note");
            rows.add(none);
        }
        if (!p.untold().isEmpty() && !o.state().terminal()) {
            rows.add(untold(p));
        }
        boolean asGraph = graph.isSelected() && PlanGraph.worthwhile(p);
        if (asGraph) {
            rows.add(graph(o));
            if (addingAfter != null) {
                rows.add(adding);
            }
        } else {
            VBox steps = UiZoom.spacing(new VBox(), 2);
            steps.getStyleClass().add("ade-objective-plan");
            if ("".equals(addingAfter)) {
                steps.getChildren().add(adding);
            }
            for (PlanStep step : live) {
                steps.getChildren().add(listRow(o, step));
                if (step.id().equals(addingAfter)) {
                    steps.getChildren().add(adding);
                }
            }
            rows.add(steps);
        }
        if (!o.state().terminal() && addingAfter == null) {
            Button add = new Button(tr("ade.objective.plan.add"));
            add.getStyleClass().addAll("flat", "ade-objective-plan-add");
            ControlNames.tip(add, tr("ade.objective.plan.add.tip"));
            add.setOnAction(
                    e -> startAdding(live.isEmpty() ? "" : live.getLast().id()));
            rows.add(add);
        }
        getChildren().setAll(rows);
        if (typing && addingAfter != null) {
            adding.requestFocus();
            adding.positionCaret(caret); // focus selects all of it
        } else if (on != null) {
            focusStep(on);
        }
    }

    private HBox heading(Objective o, Plan p, List<PlanStep> live) {
        Plan.Change change = p.change();
        boolean yours = change != null && change.byYou();
        Label text = new Label(tr(
                yours ? "ade.objective.plan.heading.yours" : "ade.objective.plan.heading",
                p.revision(),
                Plan.doneCount(o),
                live.size()));
        text.getStyleClass().addAll("ade-objective-heading", "ade-objective-plan-heading");
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox head = UiZoom.spacing(new HBox(text), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        if (PlanGraph.worthwhile(p)) {
            head.getChildren().add(views);
        }
        return head;
    }

    /** How many changes the lead has not heard of, and the button that tells it now. */
    private HBox untold(Plan p) {
        Label text = new Label(tr("ade.objective.plan.untold", p.untold().size()));
        text.setWrapText(true);
        text.getStyleClass().add("ade-objective-plan-untold");
        Button tell = new Button(tr("ade.objective.plan.tell"));
        tell.getStyleClass().addAll("small", "ade-objective-plan-tell");
        tell.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(tell, tr("ade.objective.plan.tell.tip"));
        tell.setOnAction(e -> {
            Objective now = shown;
            if (now != null) {
                objectives.tellPlan(now);
            }
        });
        HBox row = UiZoom.spacing(new HBox(text, tell), 8);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    // ---- the list ----

    private HBox listRow(Objective o, PlanStep step) {
        VBox text = stepRow(o, step);
        HBox.setHgrow(text, Priority.ALWAYS);
        MenuButton menu = new MenuButton("⋯");
        menu.getStyleClass().addAll("flat", "no-arrow", "ade-objective-step-menu");
        menu.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(menu, tr("ade.objective.plan.step.menu", step.id()));
        menu.setAccessibleText(tr("ade.objective.plan.step.menu", step.id()) + ": " + step.text());
        menu.getItems().setAll(items(o, step));
        menus.put(step.id(), menu);
        HBox row = UiZoom.spacing(new HBox(text, menu), 6);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    /** One step: its mark, id and text, and under it who does it, what it waits for and what checks it. */
    static VBox stepRow(Objective o, PlanStep step) {
        Plan.StepState state = Plan.state(step, o);
        Label text = new Label(mark(state) + "  " + step.id() + "  " + step.text());
        text.setWrapText(true);
        text.getStyleClass().add("ade-objective-step");
        if (state == Plan.StepState.DONE) {
            text.getStyleClass().add("step-done");
        }
        VBox row = new VBox(text);
        row.getStyleClass().add("ade-objective-step-row");
        List<String> notes = notes(o, step, state);
        if (!notes.isEmpty()) {
            Label under = new Label(String.join(" · ", notes));
            under.setWrapText(true);
            under.getStyleClass().add("ade-objective-step-note");
            if (state == Plan.StepState.CLAIMED) {
                under.getStyleClass().add("step-claimed-warn");
            } else if (state == Plan.StepState.BLOCKED) {
                under.getStyleClass().add("step-blocked-warn"); // it waits on the developer: amber (C6)
            }
            row.getChildren().add(under);
        }
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(said(step, state, notes));
        return row;
    }

    /** What a step's row and box say to a screen reader. */
    private static String said(PlanStep step, Plan.StepState state, List<String> notes) {
        return step.id() + ", " + step.text() + ", " + tr("ade.objective.plan.status." + state.name())
                + (notes.isEmpty() ? "" : ", " + String.join(", ", notes));
    }

    private static String mark(Plan.StepState state) {
        return switch (state) {
            case DONE -> "✓";
            case IN_PROGRESS -> "▸";
            case EXPECTED_FAILURE -> "✗";
            case BLOCKED -> "◆";
            case PENDING, CLAIMED -> "○";
        };
    }

    private static List<String> notes(Objective o, PlanStep step, Plan.StepState state) {
        List<String> notes = new ArrayList<>();
        if (!step.owner().isEmpty()) {
            notes.add(tr("ade.objective.plan.owner", ownerText(o, step.owner())));
        }
        if (!step.dependsOn().isEmpty()) {
            notes.add(tr("ade.objective.plan.after", String.join(", ", step.dependsOn())));
        }
        Plan.blockedBy(step, o).ifPresent(d -> notes.add(tr("ade.objective.plan.blocked", d.id()))); // C6
        if (state == Plan.StepState.EXPECTED_FAILURE) {
            notes.add(tr("ade.objective.plan.expected", step.criterion()));
        } else if (state == Plan.StepState.CLAIMED) {
            notes.add(tr("ade.objective.plan.claimed", step.criterion()));
        } else if (!step.criterion().isEmpty()) {
            notes.add(tr("ade.objective.plan.checks", step.criterion()));
        }
        PlanStep.Checkpoint kept = step.checkpoint();
        if (kept != null) {
            notes.add(tr("ade.objective.plan.checkpoint", kept.turn()));
        }
        return notes;
    }

    /** The name of the run {@code owner} is: the lead, or its role, numbered from the second of its kind. */
    static String ownerText(Objective o, String owner) {
        Role role = o.role(owner).orElse(null);
        if (role == null) {
            return tr(o.ledBefore(owner) ? "ade.objective.plan.earlierLead" : "ade.objective.plan.lead");
        }
        String number = o.ownerName(owner).substring(role.kind().key().length());
        return AdeObjectiveCard.roleName(role.kind()) + (number.isEmpty() ? "" : " " + number);
    }

    // ---- the graph ----

    private AdePlanGraph graph(Objective o) {
        AdePlanGraph made = new AdePlanGraph(PlanGraph.of(o.plan()), id -> box(o, id));
        made.setAccessibleText(tr("ade.objective.plan.graph.tip"));
        drawn = made;
        return made;
    }

    /** One step's box: its mark, id and text; pressing it opens the step's menu. */
    private Control box(Objective o, String id) {
        PlanStep step = o.plan().step(id).orElseThrow();
        Plan.StepState state = Plan.state(step, o);
        List<String> notes = notes(o, step, state);
        String text = step.text().length() <= BOX_TEXT
                ? step.text()
                : step.text().substring(0, BOX_TEXT).stripTrailing() + "…";
        Button box = new Button(mark(state) + " " + id + "  " + text);
        box.setWrapText(true);
        box.getStyleClass()
                .addAll(
                        "ade-objective-graph-box",
                        switch (state) {
                            case DONE -> "step-done";
                            case IN_PROGRESS -> "step-now";
                            case CLAIMED -> "step-claimed-warn";
                            case BLOCKED -> "step-blocked-warn";
                            case PENDING, EXPECTED_FAILURE -> "step-open";
                        });
        ControlNames.tip(box, notes.isEmpty() ? step.text() : step.text() + "\n" + String.join("\n", notes));
        box.setAccessibleText(said(step, state, notes));
        box.setOnAction(e -> {
            ContextMenu menu = new ContextMenu(items(o, step).toArray(MenuItem[]::new));
            menu.show(box, Side.BOTTOM, 0, 0);
        });
        menus.put(id, box);
        return box;
    }

    // ---- a step's menu ----

    /** What can be done to {@code step}: a row that cannot run now says why. */
    private List<MenuItem> items(Objective o, PlanStep step) {
        Plan p = o.plan();
        String ended = o.state().terminal() ? "ade.objective.refused.ended" : null;
        boolean done = step.status() == PlanStep.Status.DONE;
        List<PlanStep> live = p.live();
        boolean first = live.getFirst().id().equals(step.id());
        boolean last = live.getLast().id().equals(step.id());
        MenuItem after = item("ade.objective.plan.addAfter", () -> startAdding(step.id()));
        MenuItem up = item("ade.objective.plan.up", () -> edit(PlanEdit.Kind.MOVE, step.id(), "up"));
        MenuItem down = item("ade.objective.plan.down", () -> edit(PlanEdit.Kind.MOVE, step.id(), "down"));
        MenuItem again = item("ade.objective.plan.again", () -> edit(PlanEdit.Kind.RETRY, step.id(), ""));
        MenuItem cancel = item("ade.objective.plan.cancel", () -> edit(PlanEdit.Kind.CANCEL, step.id(), ""));
        RowReasons.because(after, ended);
        RowReasons.because(
                up,
                ended != null
                        ? ended
                        : first
                                ? "ade.objective.plan.why.first"
                                : p.canMove(step, true) ? null : "ade.objective.refused.stepWaits");
        RowReasons.because(
                down,
                ended != null
                        ? ended
                        : last
                                ? "ade.objective.plan.why.last"
                                : p.canMove(step, false) ? null : "ade.objective.refused.stepWaits");
        RowReasons.because(again, ended != null ? ended : done ? null : "ade.objective.refused.stepNotDone");
        String open = ended != null ? ended : done ? "ade.objective.refused.stepDone" : null;
        RowReasons.because(cancel, open);
        List<MenuItem> items = new ArrayList<>(List.of(after, up, down, new SeparatorMenuItem(), again, cancel));
        if (!o.roles().isEmpty()) {
            Menu give = new Menu(tr("ade.objective.plan.give"));
            List<String> runs = new ArrayList<>(List.of(""));
            o.roles().forEach(r -> runs.add(r.runId()));
            for (String run : runs) {
                boolean its = run.equals(step.owner());
                MenuItem to = new MenuItem((its ? "✓ " : "") + ownerText(o, run));
                to.setOnAction(e -> edit(PlanEdit.Kind.REASSIGN, step.id(), run));
                give.getItems().add(to);
            }
            RowReasons.because(give, open);
            items.add(give);
        }
        PlanStep.Checkpoint kept = step.checkpoint();
        if (kept != null) {
            MenuItem turn = new MenuItem(tr("ade.objective.plan.turn", kept.turn()));
            turn.setOnAction(e -> objectives.showTurn(kept.runId(), kept.turn()));
            items.addAll(List.of(new SeparatorMenuItem(), turn));
        }
        return items;
    }

    private static MenuItem item(String key, Runnable action) {
        MenuItem item = new MenuItem(tr(key));
        item.setOnAction(e -> action.run());
        return item;
    }

    private void edit(PlanEdit.Kind kind, String stepId, String value) {
        Objective now = shown;
        if (now != null) {
            objectives.editPlan(now, kind, stepId, value);
        }
    }

    // ---- adding ----

    private void startAdding(String after) {
        addingAfter = after;
        adding.setAccessibleText(
                after.isEmpty()
                        ? tr("ade.objective.plan.add.prompt")
                        : tr("ade.objective.plan.add.prompt") + ", " + tr("ade.objective.plan.after", after));
        fill();
        adding.requestFocus();
    }

    private void stopAdding() {
        addingAfter = null;
        adding.clear();
        fill();
    }

    private void add() {
        String after = addingAfter;
        String text = adding.getText().strip();
        if (after == null || text.isEmpty()) {
            return;
        }
        stopAdding();
        edit(PlanEdit.Kind.INSERT, after, text);
        focusStep(after);
    }

    private void focusStep(@Nullable String id) {
        Control to = id == null ? null : menus.get(id);
        if (to != null) {
            to.requestFocus();
        }
    }

    // ---- for tests ----

    /** Step {@code id}'s rows, as its menu lists them. */
    List<MenuItem> itemsOf(String id) {
        Objective o = java.util.Objects.requireNonNull(shown);
        return items(o, o.plan().step(id).orElseThrow());
    }

    /** The field a new step is typed in. */
    TextField field() {
        return adding;
    }

    /** Graph, the list's other view; in no scene while no step waits for another. */
    ToggleButton graphButton() {
        return graph;
    }

    /** The graph drawn; null while the list shows. */
    @Nullable
    AdePlanGraph drawn() {
        return drawn;
    }

    /** What opens step {@code id}'s menu. */
    @Nullable
    Control menuOf(String id) {
        return menus.get(id);
    }
}
