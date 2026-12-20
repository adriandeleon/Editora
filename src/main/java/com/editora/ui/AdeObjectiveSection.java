package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.git.GitNumstat;
import com.editora.objective.Criterion;
import com.editora.objective.Evidence;
import com.editora.objective.EvidenceRules;
import com.editora.objective.FailBefore;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.RecipeUse;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An objective's part of a side pane (C1, docs/design/ade/comparison-plan.md, E1): at the top of the Plan, Diff, Run
 * and History panes while the session shown belongs to an objective, over what the pane shows of the session. Plan:
 * the objective's plan and its recipe's stages. Changes: a header of files, lines and the newest test run, then the
 * review's groups (O8). Tests: the criteria with their evidence and fail-before (O4, O5), then the newest evidence.
 * Activity: the decisions made, the roles' reports and the objective's timeline (C10), newest first. Context: what
 * fills the context, and the files pinned and left out (C11). Its body scrolls past a part of the window's height and folds away
 * by its heading. It is filled only while its pane is on screen; the card keeps the rest. FX thread.
 */
final class AdeObjectiveSection extends VBox {

    static final String STYLE = "ade-objective-section";

    /** The most of the window's height its body takes before it scrolls. */
    static final double BODY_SHARE = 0.45;

    /** Evidence rows the Tests view lists, newest first. */
    static final int RECENT_EVIDENCE = 8;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final AdeObjectiveWorkspace.View view;
    private final AdeObjectives objectives;
    private final Label outcome = new Label();
    private final Button fold = new Button();
    private final VBox body = new VBox();
    private final ScrollPane scroll = new ScrollPane(body);

    /** The review's groups (Changes). */
    private final @Nullable AdeObjectiveReview review;

    /** The plan (Plan). */
    private final AdeObjectivePlan plan;

    /** The timeline (Activity). */
    private final AdeObjectiveTimeline timeline;

    /** The context (Context). */
    private final AdeObjectiveContext context;

    /** The Changes view's header line. */
    private final Label changes = new Label();

    private @Nullable Objective shown;

    /** Whether its body is folded away; per pane, for the window's life. */
    private boolean folded;

    /** The lines counted per file since the base, as last read (Changes). */
    private Map<String, GitNumstat.Counts> lines = Map.of();

    /** The events last read (Activity), oldest first. */
    private List<ObjectiveEvent> events = List.of();

    /** The objective {@link #shown} was last filled with, to fill again only when it changed. */
    private @Nullable Objective filled;

    /** What {@link AdeObjectives#failBeforeState} said when the criteria were last filled (O5). */
    private String failBeforeShown = "";

    AdeObjectiveSection(AdeObjectiveWorkspace.View view, AdeObjectives objectives) {
        this.view = view;
        this.objectives = objectives;
        // the card's look and its parts' rules, then its own
        getStyleClass()
                .addAll(AdeObjectiveCard.STYLE, STYLE, STYLE + "-" + view.name().toLowerCase(Locale.ROOT));
        setAccessibleRole(AccessibleRole.NODE);
        Label glyph = new Label("◎");
        glyph.getStyleClass().add("ade-objective-glyph");
        Label label = new Label(tr("ade.objective.label"));
        label.getStyleClass().add("ade-objective-label");
        label.setMinWidth(Region.USE_PREF_SIZE);
        outcome.getStyleClass().add("ade-objective-outcome");
        outcome.setMinWidth(0);
        outcome.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(outcome, Priority.ALWAYS);
        fold.getStyleClass().addAll("flat", "ade-objective-toggle");
        fold.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(fold, tr("ade.objective.section.fold"));
        fold.setAccessibleText(tr("ade.objective.section.fold"));
        fold.setOnAction(e -> {
            folded = !folded;
            layoutFold();
        });
        HBox head = UiZoom.spacing(new HBox(glyph, label, outcome, fold), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-objective-line");
        UiZoom.spacing(body, 6);
        body.getStyleClass().add("ade-objective-section-body");
        scroll.getStyleClass().addAll("ade-objective-details-scroll", "edge-to-edge");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sceneProperty().addListener((o, was, scene) -> {
            scroll.maxHeightProperty().unbind();
            if (scene != null) {
                scroll.maxHeightProperty().bind(scene.heightProperty().multiply(BODY_SHARE));
                Objective now = shown;
                if (now != null) {
                    fill(now, true); // its pane came on screen: read what may have changed while it was off
                }
            }
        });
        plan = new AdeObjectivePlan(objectives);
        timeline = new AdeObjectiveTimeline(objectives);
        context = new AdeObjectiveContext(objectives);
        review = view == AdeObjectiveWorkspace.View.CHANGES ? new AdeObjectiveReview(objectives) : null;
        changes.getStyleClass().add("ade-objective-changes");
        changes.setWrapText(true);
        getChildren().addAll(head, scroll);
        setVisible(false);
        setManaged(false);
        layoutFold();
    }

    /** The view it is part of. */
    AdeObjectiveWorkspace.View view() {
        return view;
    }

    /** The objective shown; null while the session shown has none (tests). */
    @Nullable
    Objective shown() {
        return shown;
    }

    /**
     * Shows {@code o}, the objective of the session shown, or hides itself for null. Filled only while its pane is on
     * screen; filled again as it comes on.
     */
    void show(@Nullable Objective o) {
        shown = o;
        setVisible(o != null);
        setManaged(o != null);
        if (o == null) {
            filled = null;
            return;
        }
        outcome.setText(o.outcome());
        ControlNames.tip(outcome, o.outcome());
        setAccessibleText(tr("ade.objective.label") + ": " + o.outcome());
        if (getScene() != null) {
            fill(o, false);
        }
    }

    private void layoutFold() {
        fold.setText(folded ? "▸" : "▾");
        scroll.setVisible(!folded);
        scroll.setManaged(!folded);
    }

    /** Fills the body with {@code o}: again when it changed, or when {@code reread}, its pane just shown. */
    private void fill(Objective o, boolean reread) {
        Objective was = filled;
        boolean other = was == null || !was.id().equals(o.id());
        if (other) {
            outputsOpen.clear(); // another objective's evidence has the same ids
            reportsOpen.clear();
        }
        filled = o;
        switch (view) {
            case PLAN -> {
                if (was == null
                        || other
                        || !was.plan().equals(o.plan())
                        || !was.criteria().equals(o.criteria())
                        || !was.recipe().equals(o.recipe())
                        || !was.evidence().equals(o.evidence())
                        || !was.roles().equals(o.roles())
                        || was.state().terminal() != o.state().terminal()) {
                    body.getChildren().setAll(planRows(o, plan));
                }
            }
            case CHANGES -> fillChanges(o, was, other, reread);
            case TESTS -> {
                String failBefore = objectives.failBeforeState(o);
                boolean ended = o.state().terminal();
                if (was == null
                        || other
                        || !was.criteria().equals(o.criteria())
                        || !was.evidence().equals(o.evidence())
                        || !failBefore.equals(failBeforeShown)
                        || was.state().terminal() != ended) {
                    failBeforeShown = failBefore;
                    body.getChildren().setAll(testRows(o, ended));
                }
            }
            case ACTIVITY -> {
                if (was == null || other || was.seq() != o.seq() || reread) {
                    if (other) {
                        events = List.of();
                        body.getChildren().setAll(activityRows(o, events));
                    }
                    objectives.events(o.id(), list -> {
                        Objective now = shown;
                        if (now != null && now.id().equals(o.id())) {
                            events = list;
                            body.getChildren().setAll(activityRows(now, list));
                        }
                    });
                }
            }
            case CONTEXT -> { // C11
                context.show(o, reread || other);
                if (body.getChildren().isEmpty()) {
                    body.getChildren().setAll(context);
                }
            }
            case OVERVIEW -> {}
        }
    }

    // ---- Plan ----

    /** The plan (C5: {@link AdeObjectivePlan}); then the recipe's stages. */
    private List<Node> planRows(Objective o, AdeObjectivePlan plan) {
        plan.show(o);
        VBox recipe = recipeRows(o, place -> objectives.setStage(o, place));
        return recipe.getChildren().isEmpty() ? List.of(plan) : List.of(plan, recipe);
    }

    /**
     * The recipe it started with, if any: its name and how many stages are met, then each stage (O9). One worked in
     * order marks the stage it is in and has a menu that puts it in another, by {@code move} (a place from 0, the number
     * of stages for past them all). Then the project's policies and agent file that hold it (C9).
     */
    static VBox recipeRows(Objective o, java.util.function.IntConsumer move) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("ade-objective-recipe");
        RecipeUse use = o.recipe();
        if (use.exists()) {
            stageRows(o, use, move, box);
        }
        if (!use.policies().isEmpty()) {
            Label row = held(tr(
                    "ade.objective.recipe.policies",
                    String.join(", ", use.policies().stream().map(p -> p.name()).toList())));
            List<String> what = new ArrayList<>();
            for (com.editora.objective.Policy.Use p : use.policies()) {
                what.add(com.editora.objective.RecipeLoader.POLICIES + "/" + p.file());
                if (p.tools().set()) {
                    what.add(AdeRecipes.tools(p.tools()));
                }
                if (!p.protect().isEmpty()) {
                    what.add(tr("ade.recipe.ask.protect", String.join(", ", p.protect())));
                }
            }
            ControlNames.tip(row, String.join("\n", what));
            row.setAccessibleHelp(String.join("\n", what));
            box.getChildren().add(row);
        }
        if (use.lead().exists()) {
            Label row = held(tr("ade.objective.recipe.lead", use.lead().name()));
            String what =
                    com.editora.objective.RecipeLoader.AGENTS + "/" + use.lead().file()
                            + (use.lead().tools().set()
                                    ? "\n" + AdeRecipes.tools(use.lead().tools())
                                    : "");
            ControlNames.tip(row, what);
            row.setAccessibleHelp(what);
            box.getChildren().add(row);
        }
        return box;
    }

    private static Label held(String text) {
        Label row = new Label(text);
        row.getStyleClass().addAll("ade-objective-stage", "ade-objective-held");
        row.setWrapText(true);
        row.setMinHeight(Region.USE_PREF_SIZE);
        return row;
    }

    private static void stageRows(Objective o, RecipeUse use, java.util.function.IntConsumer move, VBox box) {
        List<RecipeUse.Stage> checked =
                use.stages().stream().filter(s -> !s.criteria().isEmpty()).toList();
        long met = checked.stream().filter(s -> s.met(o)).count();
        Label heading = heading(tr("ade.objective.recipe", use.name(), met, checked.size()));
        heading.setWrapText(true);
        ControlNames.tip(
                heading, tr("ade.objective.recipe.tip", com.editora.objective.RecipeLoader.FOLDER + "/" + use.file()));
        box.getChildren().add(heading);
        if (use.ordered() && !o.state().terminal()) {
            box.getChildren().add(stageMenu(use, move));
        }
        int n = 0;
        for (RecipeUse.Stage s : use.stages()) {
            int place = n++;
            boolean free = s.criteria().isEmpty();
            boolean done = use.ordered() ? place < use.at() : !free && s.met(o);
            boolean now = use.ordered() && place == use.at() && !o.state().terminal();
            String mark = done ? "✓" : now ? "▸" : free && !use.ordered() ? "·" : "○";
            Label row = new Label(mark + "  " + n + ". " + s.title());
            row.getStyleClass()
                    .addAll(
                            "ade-objective-stage",
                            done ? "stage-met" : now ? "stage-now" : free ? "stage-free" : "stage-open");
            row.setWrapText(true);
            row.setMinHeight(Region.USE_PREF_SIZE);
            List<String> what = new ArrayList<>();
            if (!s.check().isEmpty()) {
                what.add(tr("ade.objective.recipe.check", s.check()));
            }
            if (s.failsFirst()) { // C9
                what.add(tr("ade.recipe.ask.failsFirst"));
            }
            for (String id : s.artifacts()) {
                o.criterion(id).ifPresent(c -> what.add(tr("ade.recipe.ask.artifact", c.check())));
            }
            if (!s.signOff().isEmpty()) {
                what.add(tr("ade.objective.recipe.signOff", s.signOff()));
            }
            if (s.tools().set()) {
                what.add(AdeRecipes.tools(s.tools()));
            }
            String state = tr(
                    use.ordered()
                            ? done
                                    ? "ade.objective.recipe.passed"
                                    : now ? "ade.objective.recipe.now" : "ade.objective.recipe.later"
                            : free
                                    ? "ade.objective.recipe.free"
                                    : done ? "ade.objective.recipe.met" : "ade.objective.recipe.open");
            row.setAccessibleText(
                    n + ". " + s.title() + ", " + state + (what.isEmpty() ? "" : ", " + String.join(", ", what)));
            if (!what.isEmpty()) {
                ControlNames.tip(row, String.join("\n", what));
            }
            box.getChildren().add(row);
        }
    }

    /** The stage the work is in, and the others it may be put in (C9). */
    private static MenuButton stageMenu(RecipeUse use, java.util.function.IntConsumer move) {
        int count = use.stages().size();
        MenuButton menu = new MenuButton(
                use.at() < count
                        ? tr("ade.objective.recipe.stageOf", use.at() + 1, count)
                        : tr("ade.objective.recipe.stagesPassed"));
        menu.getStyleClass().add("ade-objective-stage-menu");
        ControlNames.tip(menu, tr("ade.objective.recipe.stageOf.tip"));
        menu.setAccessibleHelp(tr("ade.objective.recipe.stageOf.tip"));
        ToggleGroup group = new ToggleGroup();
        for (int i = 0; i <= count; i++) {
            int place = i;
            RadioMenuItem row = new RadioMenuItem(
                    i < count ? (i + 1) + ". " + use.stages().get(i).title() : tr("ade.objective.recipe.stopHolding"));
            row.setMnemonicParsing(false);
            row.setToggleGroup(group);
            row.setSelected(i == use.at());
            row.setOnAction(e -> {
                if (place != use.at()) {
                    move.accept(place);
                }
            });
            if (i == count) {
                menu.getItems().add(new SeparatorMenuItem());
            }
            menu.getItems().add(row);
        }
        return menu;
    }

    // ---- Changes ----

    private void fillChanges(Objective o, @Nullable Objective was, boolean other, boolean reread) {
        AdeObjectiveReview groups = review;
        if (groups == null) {
            return;
        }
        if (other) {
            lines = Map.of();
        }
        boolean changed = was == null
                || other
                || !was.landed().equals(o.landed())
                || !was.plan().equals(o.plan())
                || !was.criteria().equals(o.criteria())
                || was.state().terminal() != o.state().terminal();
        if (changed) {
            groups.show(o);
        } else if (reread) {
            groups.refresh(); // its pane shown: files may have changed by hand since
        }
        changes.setText(changesText(o, lines));
        if (body.getChildren().isEmpty()) {
            body.getChildren().setAll(changes, groups);
        }
        if (!o.landed().exists()) {
            changes.setText(tr("ade.objective.changes.none"));
            return;
        }
        if (was == null || changed || reread || !was.evidence().equals(o.evidence())) {
            TreeSet<String> files = new TreeSet<>();
            o.landed().turns().forEach(t -> files.addAll(t.files()));
            objectives.lineCounts(o, List.copyOf(files), counts -> {
                Objective now = shown;
                if (now != null && now.id().equals(o.id())) {
                    lines = counts;
                    changes.setText(changesText(now, counts));
                    groups.setLines(counts);
                }
            });
        }
    }

    /**
     * The Changes header: the files its turns changed, the lines added and deleted since its base when Git told them,
     * and the newest test run observed.
     */
    static String changesText(Objective o, Map<String, GitNumstat.Counts> lines) {
        TreeSet<String> files = new TreeSet<>();
        o.landed().turns().forEach(t -> files.addAll(t.files()));
        List<String> parts = new ArrayList<>();
        parts.add(tr("ade.objective.changes.files", files.size()));
        int[] sum = sum(files, lines);
        if (sum != null) {
            parts.add(tr("ade.objective.changes.lines", sum[0], sum[1]));
        }
        Evidence newest = null;
        for (Evidence e : o.evidence()) {
            if (e.source() == Evidence.Source.OBSERVED && e.failBefore() == null) {
                if (newest == null || e.finishedAt() >= newest.finishedAt()) {
                    newest = e;
                }
            }
        }
        parts.add(
                newest == null
                        ? tr("ade.objective.changes.noTests")
                        : tr("ade.objective.changes.tests", newest.passed(), newest.failed()));
        return String.join(" · ", parts);
    }

    /** The lines added and deleted in {@code files}, or null when none of them was counted. */
    static int @Nullable [] sum(java.util.Collection<String> files, Map<String, GitNumstat.Counts> lines) {
        int added = 0;
        int deleted = 0;
        boolean any = false;
        for (String f : files) {
            GitNumstat.Counts c = lines.get(f);
            if (c != null && !c.binary()) {
                added += c.added();
                deleted += c.deleted();
                any = true;
            }
        }
        return any ? new int[] {added, deleted} : null;
    }

    // ---- Tests ----

    /** The criteria, each with how it is checked, then the newest evidence. */
    private List<Node> testRows(Objective o, boolean ended) {
        List<Node> rows = new ArrayList<>();
        if (o.criteria().isEmpty()) {
            rows.add(note(tr("ade.objective.tests.none")));
        } else {
            rows.add(heading(
                    tr("ade.objective.tests.heading", o.metCount(), o.criteria().size())));
            VBox criteria = new VBox();
            criteria.getStyleClass().add("ade-objective-criteria");
            for (Criterion c : o.criteria()) {
                criteria.getChildren().add(criterionRow(o, c, ended));
            }
            rows.add(criteria);
        }
        List<Evidence> list = o.evidence();
        if (!list.isEmpty()) {
            rows.add(heading(tr("ade.objective.evidence.heading")));
            VBox evidence = new VBox();
            evidence.getStyleClass().add("ade-objective-evidence");
            for (int i = list.size() - 1; i >= Math.max(0, list.size() - RECENT_EVIDENCE); i--) {
                evidence.getChildren().add(evidenceRow(o, list.get(i)));
            }
            rows.add(evidence);
        }
        return rows;
    }

    /** The evidence whose output is unfolded, by id; of the objective shown. */
    private final java.util.Set<String> outputsOpen = new java.util.HashSet<>();

    /** One piece of evidence in words; and, when the end of its output is kept, a button that unfolds it (C4). */
    private Node evidenceRow(Objective o, Evidence e) {
        Label text = new Label(evidenceText(e));
        text.getStyleClass().add("ade-objective-evidence-row");
        if (e.source() == Evidence.Source.REPORTED) {
            text.getStyleClass().add("reported");
        }
        text.setWrapText(true);
        if (!e.output()) {
            return text;
        }
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        Button show = new Button();
        show.getStyleClass().addAll("flat", "ade-objective-output-toggle");
        show.setMinWidth(Region.USE_PREF_SIZE);
        TextArea output = new TextArea();
        output.getStyleClass().add("ade-objective-output");
        output.setEditable(false);
        output.setPrefRowCount(OUTPUT_ROWS);
        output.setAccessibleText(tr("ade.objective.evidence.output.of", evidenceText(e)));
        HBox line = UiZoom.spacing(new HBox(text, show), 6);
        line.setAlignment(Pos.BASELINE_LEFT);
        VBox row = new VBox(line, output);
        Runnable refresh = () -> {
            boolean open = outputsOpen.contains(e.id());
            show.setText(tr(open ? "ade.objective.evidence.output.hide" : "ade.objective.evidence.output.show"));
            show.setAccessibleText(show.getText() + ": " + evidenceText(e));
            output.setVisible(open);
            output.setManaged(open);
            if (open && output.getText().isEmpty()) {
                objectives.output(o, e, kept -> {
                    output.setText(kept.isBlank() ? tr("ade.objective.evidence.output.gone") : kept);
                    // A failed build says why at its end: the caret goes to the last line's start, and the area, laid
                    // out (one that is not scrolls nowhere), to it.
                    applyCss();
                    layout();
                    output.positionCaret(output.getText().lastIndexOf('\n') + 1);
                    output.setScrollTop(Double.MAX_VALUE);
                });
            }
        };
        show.setOnAction(a -> {
            if (!outputsOpen.remove(e.id())) {
                outputsOpen.add(e.id());
            }
            refresh.run();
        });
        refresh.run();
        return row;
    }

    /** Lines an unfolded output shows before it scrolls. */
    private static final int OUTPUT_ROWS = 10;

    private void act(java.util.function.Consumer<Objective> action) {
        Objective o = shown;
        if (o != null) {
            action.accept(o);
        }
    }

    /**
     * One criterion: a box the developer ticks, or, for one checked by tests, its status in words and why (O4); and a
     * menu of how it is checked.
     */
    private VBox criterionRow(Objective o, Criterion c, boolean ended) {
        Node mark;
        if (c.byEvidence()) {
            Label text = new Label(c.id() + "  " + c.text());
            text.setWrapText(true);
            text.getStyleClass().add("ade-objective-criterion");
            Label status = new Label(criterionStatus(c, o.evidence()));
            status.setWrapText(true);
            status.getStyleClass().addAll("ade-objective-criterion-status", statusStyle(c.status()));
            VBox both = new VBox(text, status);
            if (objectives.checkRunning(o, c.id())) {
                status.setText(tr("ade.objective.check.runningShort"));
                status.getStyleClass().setAll("label", "ade-objective-criterion-status", "criterion-unverified");
            }
            String before = failBeforeLine(o, c);
            if (before != null) {
                Label line = new Label(before);
                line.setWrapText(true);
                line.getStyleClass().addAll("ade-objective-fail-before", failBeforeStyle(o, c));
                both.getChildren().add(line);
            }
            both.setAccessibleRole(AccessibleRole.TEXT);
            both.setAccessibleText(text.getText() + ", " + status.getText() + (before == null ? "" : ", " + before));
            mark = both;
        } else {
            CheckBox box = new CheckBox(c.id() + "  " + c.text());
            box.setWrapText(true);
            box.setSelected(c.met());
            box.setDisable(ended);
            box.getStyleClass().add("ade-objective-criterion");
            box.setOnAction(e -> act(now -> objectives.setCriterion(now, c.id(), box.isSelected())));
            box.setMaxWidth(Double.MAX_VALUE); // grows, so every row's menu sits at the right edge
            mark = box;
        }
        HBox.setHgrow(mark, Priority.ALWAYS);
        TextField named = new TextField();
        named.getStyleClass().add("ade-objective-check-class");
        named.setVisible(false);
        named.setManaged(false);
        Criterion.Kind[] naming = {Criterion.Kind.TEST}; // what the field names, set as it opens
        MenuButton how = new MenuButton(checkShort(c));
        how.getStyleClass().addAll("flat", "ade-objective-check");
        how.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(
                how,
                how.getText().equals(checkText(c))
                        ? tr("ade.objective.check.tip")
                        : checkText(c) + "\n" + tr("ade.objective.check.tip"));
        how.setAccessibleText(tr("ade.objective.check.tip") + ": " + checkText(c));
        how.setDisable(ended);
        java.util.function.BiConsumer<Criterion.Kind, String> name = (kind, prompt) -> {
            naming[0] = kind;
            named.setText(c.kind() == kind ? c.check() : "");
            named.setPromptText(tr(prompt));
            named.setAccessibleText(tr(prompt));
            named.setVisible(true);
            named.setManaged(true);
            named.requestFocus();
            named.selectAll();
        };
        how.getItems()
                .addAll(
                        checkItem("ade.objective.check.manual", () -> setCheck(c, Criterion.Kind.MANUAL, "")),
                        new SeparatorMenuItem(),
                        checkItem("ade.objective.check.allTests", () -> setCheck(c, Criterion.Kind.TEST, "")),
                        checkItem(
                                "ade.objective.check.testClass",
                                () -> name.accept(Criterion.Kind.TEST, "ade.objective.check.testClass.prompt")),
                        new SeparatorMenuItem(),
                        checkItem(
                                "ade.objective.check.build",
                                () -> name.accept(Criterion.Kind.BUILD, "ade.objective.check.build.prompt")),
                        checkItem(
                                "ade.objective.check.analysis",
                                () -> name.accept(Criterion.Kind.ANALYSIS, "ade.objective.check.analysis.prompt")),
                        checkItem(
                                "ade.objective.check.noNewIssues",
                                () -> setCheck(c, Criterion.Kind.DIAGNOSTICS, Criterion.NEW_ISSUES)),
                        checkItem("ade.objective.check.noErrors", () -> setCheck(c, Criterion.Kind.DIAGNOSTICS, "")),
                        checkItem(
                                "ade.objective.check.artifact",
                                () -> name.accept(Criterion.Kind.ARTIFACT, "ade.objective.check.artifact.prompt")));
        if (c.kind() == Criterion.Kind.TEST && !c.check().isEmpty()) {
            // O5: does the test fail on the code before the change, and why
            MenuItem failsBefore =
                    checkItem("ade.objective.failBefore.run", () -> act(now -> objectives.failBefore(now, c.id())));
            com.editora.editor.RowReasons.because(failsBefore, objectives.failBeforeUnavailable(o, c.id()));
            how.getItems().addAll(new SeparatorMenuItem(), failsBefore);
        }
        Button run = c.runnable() ? runButton(o, c) : null; // C4
        named.setOnAction(e -> {
            String target = named.getText().strip();
            if (!target.isEmpty() || naming[0] == Criterion.Kind.BUILD) { // a build needs no name: the usual one
                setCheck(c, naming[0], target);
            }
        });
        named.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                named.setVisible(false);
                named.setManaged(false);
                e.consume();
            }
        });
        HBox line = UiZoom.spacing(run == null ? new HBox(mark, how) : new HBox(mark, run, how), 6);
        line.setAlignment(Pos.BASELINE_LEFT); // the menu's words on the criterion's first line
        VBox row = new VBox(line, named);
        row.getStyleClass().add("ade-objective-criterion-row");
        return row;
    }

    private static MenuItem checkItem(String key, Runnable action) {
        MenuItem item = new MenuItem(tr(key));
        item.setOnAction(e -> action.run());
        return item;
    }

    private void setCheck(Criterion c, Criterion.Kind kind, String check) {
        act(now -> objectives.setCheck(now, c.id(), kind, check));
    }

    /** Run Check for {@code c}, or Stop while it runs; its tooltip says why when it cannot run now (C4). */
    private Button runButton(Objective o, Criterion c) {
        boolean running = objectives.checkRunning(o, c.id());
        Button run = new Button(tr(running ? "ade.objective.check.stop" : "ade.objective.check.run"));
        run.getStyleClass().addAll("flat", "ade-objective-check-run");
        run.setMinWidth(Region.USE_PREF_SIZE);
        String why = running ? null : objectives.checkUnavailable(o, c.id());
        ControlNames.tip(run, why == null ? tr("ade.objective.check.run.tip") : tr(why));
        run.setAccessibleText(run.getText() + ": " + c.id() + (why == null ? "" : ", " + tr(why)));
        run.setOnAction(e -> act(now -> {
            if (objectives.checkRunning(now, c.id())) {
                objectives.stopCheck(now, c.id());
            } else {
                objectives.runCheck(now, c.id()); // says why when it cannot
            }
        }));
        if (why != null) {
            run.getStyleClass().add("unavailable");
        }
        return run;
    }

    /**
     * What a test class criterion's newest run on the base showed, or that one runs, in words; null when neither (O5).
     */
    @Nullable
    String failBeforeLine(Objective o, Criterion c) {
        if (c.kind() != Criterion.Kind.TEST || c.check().isEmpty()) {
            return null;
        }
        if (objectives.failBeforeRunning(o, c.id())) {
            return tr("ade.objective.failBefore.runningShort");
        }
        FailBefore newest = FailBefore.newest(o.evidence(), c.check());
        return newest == null ? null : failBeforeText(newest);
    }

    /** The style of that line: amber when the run on the base shows nothing sure about the change. */
    private static String failBeforeStyle(Objective o, Criterion c) {
        FailBefore newest = FailBefore.newest(o.evidence(), c.check());
        return newest != null && newest.result() != FailBefore.Result.FAILS_ASSERTION
                ? "fail-before-warn" // amber: the test does not show the bug, or not surely
                : "fail-before-shown";
    }

    /** What a run on the base showed, in words (O5). */
    static String failBeforeText(FailBefore fb) {
        return tr("ade.objective.failBefore.result." + fb.result().name(), fb.reason(), fb.base());
    }

    /** The style a test criterion's status takes: its colour, named for what the colour means. */
    static String statusStyle(Criterion.Status status) {
        return switch (status) {
            case MET -> "criterion-passed"; // green: verified
            case NOT_MET -> "criterion-failed"; // red: broken
            case STALE -> "criterion-stale-warn"; // amber: not true of the files now
            case UNVERIFIED -> "criterion-unverified";
        };
    }

    /** Most characters of what checks a criterion shown on its menu. */
    private static final int MAX_SHOWN_CHECK = 28;

    /**
     * {@link #checkText} with a long name cut to its telling end, so it leaves the criterion's words their room: a file
     * by its name alone, a class by its last part, tasks in the middle.
     */
    static String checkShort(Criterion c) {
        String check = c.check();
        String shown = check;
        if (c.kind() == Criterion.Kind.ARTIFACT) {
            shown = check.substring(Math.max(check.lastIndexOf('/'), check.lastIndexOf('\\')) + 1);
        }
        int over = shown.length() - MAX_SHOWN_CHECK;
        if (over > 0) {
            int start = c.kind() == Criterion.Kind.TEST ? 0 : MAX_SHOWN_CHECK / 2;
            shown = shown.substring(0, start) + "…" + shown.substring(start + over + 1);
        }
        return shown.equals(check)
                ? checkText(c)
                : checkText(new Criterion(c.id(), c.text(), c.kind(), shown, c.status(), c.checkedAt()));
    }

    /** How {@code c} is checked, in words. */
    static String checkText(Criterion c) {
        String check = c.check();
        return switch (c.kind()) {
            case TEST -> check.isEmpty() ? tr("ade.objective.check.byTests") : tr("ade.objective.check.byClass", check);
            case BUILD ->
                check.isEmpty() ? tr("ade.objective.check.byBuild") : tr("ade.objective.check.byTasks", check);
            case ANALYSIS -> tr("ade.objective.check.byTasks", check);
            case DIAGNOSTICS ->
                tr(check.isEmpty() ? "ade.objective.check.byNoErrors" : "ade.objective.check.byNoNewIssues");
            case ARTIFACT -> tr("ade.objective.check.byFile", check);
            case MANUAL, COVERAGE, REVIEW -> tr("ade.objective.check.byYou");
        };
    }

    /** The status in words of a criterion evidence decides, with what it rests on (O4, C4). */
    static String criterionStatus(Criterion c, List<Evidence> evidence) {
        Evidence basis = EvidenceRules.basis(c, evidence).orElse(null);
        return switch (c.status()) {
            case MET ->
                tr(
                        c.kind() == Criterion.Kind.TEST
                                ? "ade.objective.criterion.met"
                                : "ade.objective.criterion.met.check",
                        basis == null ? "" : basis.revision().shortTree());
            case NOT_MET -> basis == null ? tr("ade.objective.criterion.unverified") : notMet(c, basis);
            case STALE -> {
                if (basis != null && basis.moved()) {
                    yield tr("ade.objective.criterion.moved");
                }
                yield basis != null && !basis.revision().known()
                        ? tr("ade.objective.criterion.unknownFiles")
                        : tr("ade.objective.criterion.stale");
            }
            case UNVERIFIED ->
                tr(
                        c.kind() == Criterion.Kind.TEST
                                ? "ade.objective.criterion.unverified"
                                : "ade.objective.criterion.unverified.check");
        };
    }

    /** Why {@code basis} does not meet {@code c}. */
    private static String notMet(Criterion c, Evidence basis) {
        return switch (c.kind()) {
            case BUILD -> tr("ade.objective.criterion.notMet.build", basis.exitCode());
            case ANALYSIS -> tr("ade.objective.criterion.notMet.analysis", basis.exitCode());
            case DIAGNOSTICS ->
                basis.exitCode() != 0
                        ? tr("ade.objective.criterion.notMet.incomplete")
                        : tr(
                                "ade.objective.criterion.notMet.diagnostics",
                                basis.issues().errors(),
                                Math.max(0, basis.issues().fresh()));
            case ARTIFACT ->
                tr(
                        basis.exitCode() == Evidence.OLDER
                                ? "ade.objective.criterion.notMet.older"
                                : "ade.objective.criterion.notMet.missing");
            case TEST, MANUAL, COVERAGE, REVIEW -> tr("ade.objective.criterion.notMet", basis.failedOf(c.check()));
        };
    }

    /** What an observed check found, its files aside. */
    private static String found(Evidence e, String command) {
        return switch (e.kind()) {
            case TEST -> tr("ade.objective.evidence.found.tests", command, e.passed(), e.failed());
            case BUILD, ANALYSIS, OTHER ->
                e.exitCode() == 0
                        ? tr("ade.objective.evidence.found.passed", command)
                        : tr("ade.objective.evidence.found.failed", command, e.exitCode());
            case DIAGNOSTICS -> {
                String text = tr(
                        "ade.objective.evidence.found.diagnostics",
                        e.issues().errors(),
                        e.issues().warnings(),
                        Math.max(0, e.issues().fresh()),
                        e.passed());
                yield e.skipped() == 0
                        ? text
                        : text + " · " + tr("ade.objective.evidence.found.unchecked", e.skipped());
            }
            case ARTIFACT ->
                tr(
                        switch (e.exitCode()) {
                            case 0 -> "ade.objective.evidence.found.file";
                            case Evidence.OLDER -> "ade.objective.evidence.found.file.older";
                            default -> "ade.objective.evidence.found.file.missing";
                        },
                        command);
        };
    }

    /** What a check showed, by whom it was run aside (C10). */
    static String foundText(Evidence e) {
        String command = e.command().isEmpty() ? tr("ade.objective.evidence.tests") : e.command();
        if (e.source() != Evidence.Source.REPORTED) {
            return found(e, command);
        }
        return e.exitCode() == 0
                ? tr("ade.objective.evidence.found.passed", command)
                : tr("ade.objective.evidence.found.failed", command, e.exitCode());
    }

    /** One piece of evidence in words: when, what ran, how it went, and who saw it at which files. */
    static String evidenceText(Evidence e) {
        String when = TIME.format(Instant.ofEpochMilli(e.finishedAt()).atZone(ZoneId.systemDefault()));
        String command = e.command().isEmpty() ? tr("ade.objective.evidence.tests") : e.command();
        FailBefore before = e.failBefore();
        if (before != null) {
            String text = when + "  " + tr("ade.objective.evidence.failBefore", before.test(), failBeforeText(before));
            return e.stale() ? text + " · " + tr("ade.objective.evidence.stale") : text;
        }
        if (e.source() == Evidence.Source.REPORTED) {
            return when + "  "
                    + tr(
                            e.exitCode() == 0
                                    ? "ade.objective.evidence.reported.passed"
                                    : "ade.objective.evidence.reported.failed",
                            command);
        }
        String text = when + "  " + found(e, command) + " · "
                + tr("ade.objective.evidence.atFiles", e.revision().shortTree());
        if (e.moved()) {
            text += " · " + tr("ade.objective.evidence.moved");
        } else if (!e.revision().known()) {
            text += " · " + tr("ade.objective.evidence.unknownFiles");
        } else if (e.stale()) {
            text += " · " + tr("ade.objective.evidence.stale");
        }
        return text;
    }

    // ---- Activity ----

    /**
     * The decisions made (C6), newest first: each its question and answer, and Save as ADR, or the record it was
     * written to; none when the developer made none.
     */
    private List<Node> decisionRows(Objective o) {
        List<Node> rows = new ArrayList<>();
        for (com.editora.objective.Decision d : o.decisions().reversed()) {
            if (!d.decided()) {
                continue;
            }
            Label text = new Label(d.id() + "  " + d.question());
            text.getStyleClass().add("ade-objective-made");
            text.setWrapText(true);
            String status =
                    tr("ade.objective.decision.status." + d.status().name().toLowerCase(java.util.Locale.ROOT));
            Label said = new Label(d.answer().isEmpty() ? status : status + " · " + d.answer());
            said.getStyleClass().add("ade-objective-step-note");
            said.setWrapText(true);
            javafx.scene.control.Labeled record;
            if (d.adr().isEmpty()) {
                javafx.scene.control.Button save =
                        new javafx.scene.control.Button(tr("ade.objective.decision.saveAdr"));
                save.getStyleClass().add("ade-objective-action");
                com.editora.editor.ControlNames.tip(save, tr("ade.objective.decision.saveAdr.tip"));
                save.setAccessibleText(tr("ade.objective.decision.saveAdr") + ": " + d.question());
                save.setOnAction(e -> act(now -> objectives.saveAdr(now, d.id())));
                record = save;
            } else {
                javafx.scene.control.Hyperlink link = new javafx.scene.control.Hyperlink(d.adr());
                link.getStyleClass().add("ade-objective-adr");
                link.setWrapText(true);
                link.setOnAction(e -> act(now -> objectives.openAdr(now, d.id())));
                record = link;
            }
            VBox.setMargin(record, new javafx.geometry.Insets(0, 0, 0, com.editora.editor.UiZoom.px(20)));
            VBox row = new VBox(text, said, record);
            row.getStyleClass().add("ade-objective-made-row");
            com.editora.editor.UiZoom.spacing(row, 4);
            rows.add(row);
        }
        if (!rows.isEmpty()) {
            rows.addFirst(heading(tr("ade.objective.decision.made")));
        }
        return rows;
    }

    /** The decisions made, the roles' reports, then the timeline (C10: {@link AdeObjectiveTimeline}). */
    private List<Node> activityRows(Objective o, List<ObjectiveEvent> list) {
        List<Node> rows = decisionRows(o);
        rows.addAll(reportRows(o));
        timeline.show(o, list);
        rows.add(timeline);
        return rows;
    }

    /** The reports listed at first: the timeline is under them (C10). */
    static final int REPORTS = 2;

    /** The objective whose reports are all listed; empty for none. */
    private String reportsAll = "";

    /** The reports whose text is unfolded, by id; of the objective shown (C8). */
    private final java.util.Set<String> reportsOpen = new java.util.HashSet<>();

    /** What its roles reported, newest first (C8): each the role and its first line, its text unfolded on a press. */
    private List<Node> reportRows(Objective o) {
        if (o.artifacts().isEmpty()) {
            return List.of();
        }
        VBox box = UiZoom.spacing(new VBox(), 2);
        box.getStyleClass().add("ade-objective-reports");
        boolean fold = !reportsAll.equals(o.id()) && o.artifacts().size() > REPORTS;
        List<com.editora.objective.Artifact> newest = o.artifacts().reversed();
        for (com.editora.objective.Artifact a : fold ? newest.subList(0, REPORTS) : newest) {
            String what = tr("ade.objective.report.row", AdeObjectivePlan.ownerText(o, a.runId()), a.title());
            box.getChildren()
                    .add(unfolding(
                            new Label(TIME.format(Instant.ofEpochMilli(a.at()).atZone(ZoneId.systemDefault())) + "  "
                                    + what),
                            reportsOpen,
                            a.id(),
                            tr("ade.objective.report.show"),
                            tr("ade.objective.report.hide"),
                            tr("ade.objective.report.of", what),
                            then -> objectives.reportText(
                                    o,
                                    a.id(),
                                    text -> then.accept(text.isBlank() ? tr("ade.objective.report.gone") : text))));
        }
        if (fold) {
            Button older = new Button(tr("ade.timeline.older"));
            older.getStyleClass().addAll("flat", "ade-objective-output-toggle");
            older.setAccessibleText(tr("ade.objective.report.heading") + ", " + tr("ade.timeline.older"));
            older.setOnAction(e -> {
                reportsAll = o.id();
                box.getChildren().setAll(((VBox) reportRows(o).getLast()).getChildren());
            });
            box.getChildren().add(older);
        }
        return List.of(heading(tr("ade.objective.report.heading")), box);
    }

    /** {@code text} with a button that unfolds what {@code read} gives under it; {@code open} has those unfolded. */
    static VBox unfolding(
            Label text,
            java.util.Set<String> open,
            String id,
            String showText,
            String hideText,
            String name,
            java.util.function.Consumer<java.util.function.Consumer<String>> read) {
        text.setWrapText(true);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        Button show = new Button();
        show.getStyleClass().addAll("flat", "ade-objective-output-toggle");
        show.setMinWidth(Region.USE_PREF_SIZE);
        TextArea area = new TextArea();
        area.getStyleClass().add("ade-objective-report");
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(OUTPUT_ROWS);
        area.setAccessibleText(name);
        HBox line = UiZoom.spacing(new HBox(text, show), 6);
        line.setAlignment(Pos.BASELINE_LEFT);
        Runnable refresh = () -> {
            boolean on = open.contains(id);
            show.setText(on ? hideText : showText);
            show.setAccessibleText(show.getText() + ": " + name);
            area.setVisible(on);
            area.setManaged(on);
            if (on && area.getText().isEmpty()) {
                read.accept(area::setText);
            }
        };
        show.setOnAction(e -> {
            if (!open.remove(id)) {
                open.add(id);
            }
            refresh.run();
        });
        refresh.run();
        return new VBox(line, area);
    }

    // ---- parts ----

    static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("ade-objective-heading");
        return l;
    }

    static Label note(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("ade-objective-section-note");
        l.setWrapText(true);
        return l;
    }

    // ---- for tests ----

    /** The review (Changes); null for the other views. */
    @Nullable
    AdeObjectiveReview review() {
        return review;
    }

    /** The Changes header's text. */
    String changesText() {
        return changes.getText();
    }

    /** The plan's part (Plan). */
    AdeObjectivePlan plan() {
        return plan;
    }

    /** The plan's step rows shown (Plan). */
    List<VBox> stepRows() {
        return body.lookupAll(".ade-objective-step-row").stream()
                .map(VBox.class::cast)
                .toList();
    }

    /** The plan's heading, "" when there is no plan (Plan). */
    String planHeadingText() {
        return body.lookupAll(".ade-objective-plan-heading").stream()
                .map(n -> ((Label) n).getText())
                .findFirst()
                .orElse("");
    }

    /** The recipe's lines: its heading, then a line per stage (Plan). */
    List<String> recipeLines() {
        return body.lookupAll(".ade-objective-recipe").stream()
                .flatMap(n -> ((VBox) n).getChildren().stream())
                .map(n -> n instanceof Label l ? l.getText() : "")
                .toList();
    }

    /** Each decision made, its question and answer, then its Save as ADR or its record's link (Activity; C6). */
    List<VBox> madeRows() {
        return body.lookupAll(".ade-objective-made-row").stream()
                .map(VBox.class::cast)
                .toList();
    }

    /** The events' lines shown (Activity). */
    List<String> eventLines() {
        return timeline.eventLines();
    }

    /** The timeline (Activity). */
    AdeObjectiveTimeline timeline() {
        return timeline;
    }

    /** The context (Context). */
    AdeObjectiveContext context() {
        return context;
    }

    /** The body's folding button. */
    Button foldButton() {
        return fold;
    }

    /** Its body's height on screen. */
    double bodyHeight() {
        return scroll.getHeight();
    }

    /** Whether its body shows. */
    boolean bodyShown() {
        return scroll.isVisible();
    }
}
