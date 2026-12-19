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
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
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
import com.editora.objective.Plan;
import com.editora.objective.PlanStep;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An objective's part of a side pane (C1, docs/design/ade/comparison-plan.md, E1): at the top of the Plan, Diff, Run
 * and History panes while the session shown belongs to an objective, over what the pane shows of the session. Plan:
 * the objective's plan and its recipe's stages. Changes: a header of files, lines and the newest test run, then the
 * review's groups (O8). Tests: the criteria with their evidence and fail-before (O4, O5), then the newest evidence.
 * Activity: the objective's events, newest first. Its body scrolls past a part of the window's height and folds away
 * by its heading. It is filled only while its pane is on screen; the card keeps the rest. FX thread.
 */
final class AdeObjectiveSection extends VBox {

    static final String STYLE = "ade-objective-section";

    /** The most of the window's height its body takes before it scrolls. */
    static final double BODY_SHARE = 0.45;

    /** Events the Activity view lists, newest first. */
    static final int ACTIVITY = 50;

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
        filled = o;
        switch (view) {
            case PLAN -> {
                if (was == null
                        || other
                        || !was.plan().equals(o.plan())
                        || !was.criteria().equals(o.criteria())
                        || !was.recipe().equals(o.recipe())
                        || !was.evidence().equals(o.evidence())) {
                    body.getChildren().setAll(planRows(o));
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
                        body.getChildren().setAll(activityRows(events));
                    }
                    objectives.events(o.id(), list -> {
                        Objective now = shown;
                        if (now != null && now.id().equals(o.id())) {
                            events = list;
                            body.getChildren().setAll(activityRows(list));
                        }
                    });
                }
            }
            case OVERVIEW -> {}
        }
    }

    // ---- Plan ----

    /** The plan's heading, what changed its scope, its steps; then the recipe's stages. */
    private List<Node> planRows(Objective o) {
        List<Node> rows = new ArrayList<>();
        Plan p = o.plan();
        if (!p.exists()) {
            rows.add(note(tr("ade.objective.plan.none")));
        } else {
            List<PlanStep> live = p.live();
            Label heading = heading(tr("ade.objective.plan.heading", p.revision(), Plan.doneCount(o), live.size()));
            heading.getStyleClass().add("ade-objective-plan-heading");
            rows.add(heading);
            Plan.Change change = p.change();
            if (change != null && change.material() && change.revision() == p.revision()) {
                Label scope =
                        new Label(tr("ade.objective.plan.scope", change.revision(), change.added(), change.dropped()));
                scope.setWrapText(true);
                scope.getStyleClass().addAll("ade-objective-plan-scope", "plan-scope-warn");
                rows.add(scope);
            }
            VBox steps = UiZoom.spacing(new VBox(), 2);
            steps.getStyleClass().add("ade-objective-plan");
            for (PlanStep step : live) {
                steps.getChildren().add(stepRow(o, step));
            }
            rows.add(steps);
        }
        VBox recipe = recipeRows(o);
        if (!recipe.getChildren().isEmpty()) {
            rows.add(recipe);
        }
        return rows;
    }

    /** One step: its mark, id and text, and under it what it waits for and what checks it. */
    static VBox stepRow(Objective o, PlanStep step) {
        boolean done = Plan.verified(step, o);
        boolean claimed = Plan.claimed(step, o);
        String mark = done ? "✓" : step.status() == PlanStep.Status.IN_PROGRESS ? "▸" : "○";
        Label text = new Label(mark + "  " + step.id() + "  " + step.text());
        text.setWrapText(true);
        text.getStyleClass().add("ade-objective-step");
        if (done) {
            text.getStyleClass().add("step-done");
        }
        VBox row = new VBox(text);
        row.getStyleClass().add("ade-objective-step-row");
        List<String> notes = new ArrayList<>();
        if (!step.dependsOn().isEmpty()) {
            notes.add(tr("ade.objective.plan.after", String.join(", ", step.dependsOn())));
        }
        if (claimed) {
            notes.add(tr("ade.objective.plan.claimed", step.criterion()));
        } else if (!step.criterion().isEmpty()) {
            notes.add(tr("ade.objective.plan.checks", step.criterion()));
        }
        if (!notes.isEmpty()) {
            Label under = new Label(String.join(" · ", notes));
            under.setWrapText(true);
            under.getStyleClass().add("ade-objective-step-note");
            if (claimed) {
                under.getStyleClass().add("step-claimed-warn");
            }
            row.getChildren().add(under);
        }
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(step.id() + ", " + step.text() + ", "
                + tr("ade.objective.plan.status."
                        + (claimed ? "CLAIMED" : step.status().name()))
                + (notes.isEmpty() ? "" : ", " + String.join(", ", notes)));
        return row;
    }

    /** The recipe it started with, if any: its name and how many stages are met, then each stage (O9). */
    static VBox recipeRows(Objective o) {
        VBox box = UiZoom.spacing(new VBox(), 2);
        box.getStyleClass().add("ade-objective-recipe");
        com.editora.objective.RecipeUse use = o.recipe();
        if (!use.exists()) {
            return box;
        }
        List<com.editora.objective.RecipeUse.Stage> checked =
                use.stages().stream().filter(s -> !s.criteria().isEmpty()).toList();
        long met = checked.stream().filter(s -> s.met(o)).count();
        Label heading = heading(tr("ade.objective.recipe", use.name(), met, checked.size()));
        heading.setWrapText(true);
        ControlNames.tip(
                heading, tr("ade.objective.recipe.tip", com.editora.objective.RecipeLoader.FOLDER + "/" + use.file()));
        box.getChildren().add(heading);
        int n = 0;
        for (com.editora.objective.RecipeUse.Stage s : use.stages()) {
            n++;
            boolean free = s.criteria().isEmpty();
            boolean done = !free && s.met(o);
            Label row = new Label((free ? "·" : done ? "✓" : "○") + "  " + n + ". " + s.title());
            row.getStyleClass().addAll("ade-objective-stage", done ? "stage-met" : free ? "stage-free" : "stage-open");
            row.setWrapText(true);
            row.setMinHeight(Region.USE_PREF_SIZE);
            List<String> what = new ArrayList<>();
            if (!s.check().isEmpty()) {
                what.add(tr("ade.objective.recipe.check", s.check()));
            }
            if (!s.signOff().isEmpty()) {
                what.add(tr("ade.objective.recipe.signOff", s.signOff()));
            }
            String state = tr(
                    free
                            ? "ade.objective.recipe.free"
                            : done ? "ade.objective.recipe.met" : "ade.objective.recipe.open");
            row.setAccessibleText(
                    n + ". " + s.title() + ", " + state + (what.isEmpty() ? "" : ", " + String.join(", ", what)));
            if (!what.isEmpty()) {
                ControlNames.tip(row, String.join("\n", what));
            }
            box.getChildren().add(row);
        }
        return box;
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
                || !was.review().equals(o.review())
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
        if (!o.review().exists()) {
            changes.setText(tr("ade.objective.changes.none"));
            return;
        }
        if (was == null || changed || reread || !was.evidence().equals(o.evidence())) {
            TreeSet<String> files = new TreeSet<>();
            o.review().turns().forEach(t -> files.addAll(t.files()));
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
        o.review().turns().forEach(t -> files.addAll(t.files()));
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
                Label row = new Label(evidenceText(list.get(i)));
                row.getStyleClass().add("ade-objective-evidence-row");
                if (list.get(i).source() == Evidence.Source.REPORTED) {
                    row.getStyleClass().add("reported");
                }
                row.setWrapText(true);
                evidence.getChildren().add(row);
            }
            rows.add(evidence);
        }
        return rows;
    }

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
        TextField named = new TextField(c.check());
        named.setPromptText(tr("ade.objective.check.testClass.prompt"));
        named.getStyleClass().add("ade-objective-check-class");
        named.setVisible(false);
        named.setManaged(false);
        MenuButton how = new MenuButton(checkText(c));
        how.getStyleClass().addAll("flat", "ade-objective-check");
        how.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(how, tr("ade.objective.check.tip"));
        how.setAccessibleText(tr("ade.objective.check.tip") + ": " + checkText(c));
        how.setDisable(ended);
        MenuItem manual = new MenuItem(tr("ade.objective.check.manual"));
        manual.setOnAction(e -> act(now -> objectives.setCheck(now, c.id(), Criterion.Kind.MANUAL, "")));
        MenuItem allTests = new MenuItem(tr("ade.objective.check.allTests"));
        allTests.setOnAction(e -> act(now -> objectives.setCheck(now, c.id(), Criterion.Kind.TEST, "")));
        MenuItem testClass = new MenuItem(tr("ade.objective.check.testClass"));
        testClass.setOnAction(e -> {
            named.setVisible(true);
            named.setManaged(true);
            named.requestFocus();
            named.selectAll();
        });
        how.getItems().addAll(manual, allTests, testClass);
        if (c.byEvidence() && !c.check().isEmpty()) {
            // O5: does the test fail on the code before the change, and why
            MenuItem failsBefore = new MenuItem(tr("ade.objective.failBefore.run"));
            com.editora.editor.RowReasons.because(failsBefore, objectives.failBeforeUnavailable(o, c.id()));
            failsBefore.setOnAction(e -> act(now -> objectives.failBefore(now, c.id())));
            how.getItems().addAll(new javafx.scene.control.SeparatorMenuItem(), failsBefore);
        }
        named.setOnAction(e -> {
            String name = named.getText().strip();
            if (!name.isEmpty()) {
                act(now -> objectives.setCheck(now, c.id(), Criterion.Kind.TEST, name));
            }
        });
        named.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                named.setVisible(false);
                named.setManaged(false);
                e.consume();
            }
        });
        HBox line = UiZoom.spacing(new HBox(mark, how), 6);
        line.setAlignment(Pos.BASELINE_LEFT); // the menu's words on the criterion's first line
        VBox row = new VBox(line, named);
        row.getStyleClass().add("ade-objective-criterion-row");
        return row;
    }

    /**
     * What a test class criterion's newest run on the base showed, or that one runs, in words; null when neither (O5).
     */
    @Nullable
    String failBeforeLine(Objective o, Criterion c) {
        if (!c.byEvidence() || c.check().isEmpty()) {
            return null;
        }
        if (objectives.failBeforeRunning(o, c.id())) {
            return tr("ade.objective.failBefore.runningShort");
        }
        FailBefore newest = newestFailBefore(o, c.check());
        return newest == null ? null : failBeforeText(newest);
    }

    /** The style of that line: amber when the run on the base shows nothing sure about the change. */
    private static String failBeforeStyle(Objective o, Criterion c) {
        FailBefore newest = newestFailBefore(o, c.check());
        return newest != null && newest.result() != FailBefore.Result.FAILS_ASSERTION
                ? "fail-before-warn" // amber: the test does not show the bug, or not surely
                : "fail-before-shown";
    }

    /** The newest run on the base of the class {@code check} names; null for none. */
    static @Nullable FailBefore newestFailBefore(Objective o, String check) {
        FailBefore newest = null;
        long at = Long.MIN_VALUE;
        for (Evidence e : o.evidence()) {
            FailBefore fb = e.failBefore();
            if (fb != null && fb.ran(check) && e.finishedAt() >= at) {
                newest = fb;
                at = e.finishedAt();
            }
        }
        return newest;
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

    /** How {@code c} is checked, as its menu says it. */
    static String checkText(Criterion c) {
        if (!c.byEvidence()) {
            return tr("ade.objective.check.byYou");
        }
        return c.check().isEmpty() ? tr("ade.objective.check.byTests") : tr("ade.objective.check.byClass", c.check());
    }

    /** A test criterion's status in words, with what it rests on (O4). */
    static String criterionStatus(Criterion c, List<Evidence> evidence) {
        Evidence basis = EvidenceRules.basis(c, evidence).orElse(null);
        return switch (c.status()) {
            case MET ->
                tr(
                        "ade.objective.criterion.met",
                        basis == null ? "" : basis.revision().shortTree());
            case NOT_MET -> {
                int failed = basis == null ? 0 : failedFor(basis, c.check());
                yield tr("ade.objective.criterion.notMet", failed);
            }
            case STALE -> {
                if (basis != null && basis.moved()) {
                    yield tr("ade.objective.criterion.moved");
                }
                yield basis != null && !basis.revision().known()
                        ? tr("ade.objective.criterion.unknownFiles")
                        : tr("ade.objective.criterion.stale");
            }
            case UNVERIFIED -> tr("ade.objective.criterion.unverified");
        };
    }

    /** How many tests failed in {@code e} of what {@code check} names. */
    private static int failedFor(Evidence e, String check) {
        if (check.isEmpty()) {
            return e.failed();
        }
        int failed = 0;
        for (Evidence.ClassResult c : e.classes()) {
            if (c.name().equals(check)
                    || c.name().endsWith("." + check)
                    || c.name().endsWith("$" + check)) {
                failed += c.failed();
            }
        }
        return failed;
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
        String text = when + "  "
                + tr(
                        "ade.objective.evidence.observed",
                        command,
                        e.passed(),
                        e.failed(),
                        e.revision().shortTree());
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

    /** The newest {@link #ACTIVITY} events, newest first, and how many there are when not all are listed. */
    private static List<Node> activityRows(List<ObjectiveEvent> list) {
        List<Node> rows = new ArrayList<>();
        if (list.isEmpty()) {
            rows.add(note(tr("ade.objective.activity.none")));
            return rows;
        }
        rows.add(heading(
                list.size() > ACTIVITY
                        ? tr("ade.objective.activity.some", ACTIVITY, list.size())
                        : tr("ade.objective.activity.heading")));
        VBox box = new VBox();
        box.getStyleClass().add("ade-objective-events");
        int from = Math.max(0, list.size() - ACTIVITY);
        for (int i = list.size() - 1; i >= from; i--) {
            ObjectiveEvent e = list.get(i);
            Label row = new Label(TIME.format(Instant.ofEpochMilli(e.at()).atZone(ZoneId.systemDefault())) + "  "
                    + AdeObjectiveCard.eventText(e));
            row.getStyleClass().add("ade-objective-event");
            row.setWrapText(true);
            box.getChildren().add(row);
        }
        rows.add(box);
        return rows;
    }

    // ---- parts ----

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("ade-objective-heading");
        return l;
    }

    private static Label note(String text) {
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

    /** The events' lines shown (Activity). */
    List<String> eventLines() {
        return body.lookupAll(".ade-objective-event").stream()
                .map(n -> ((Label) n).getText())
                .toList();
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
