package com.editora.ui;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Evidence;
import com.editora.objective.Objective;
import com.editora.objective.Plan;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An objective's workspace (O7; docs/design/ade/objectives.md): its views named as the objective's, each the ADE's
 * pane that already shows it for the objective's run. Overview is the card itself, the side pane closed; Plan is the
 * Plan pane; Changes, the Diff pane; Tests, the Run pane; Activity, the History pane; Context (C11), the Files pane, each with the objective's part at
 * its top ({@link AdeObjectiveSection}, C1). The bar on the card lists them,
 * with what each can count (the plan's steps done, the test runs observed) and never a percentage; the commands
 * {@code ade.objective.view.*} choose one from the keyboard. FX thread.
 */
final class AdeObjectiveWorkspace extends HBox {

    /** A view of the objective's workspace. */
    enum View {
        OVERVIEW(null),
        PLAN("plan"),
        CHANGES("diff"),
        TESTS("runTest"),
        ACTIVITY("history"),
        CONTEXT("files");

        /** The side pane that shows it; null: none (the side pane closes). */
        final @Nullable String pane;

        View(@Nullable String pane) {
            this.pane = pane;
        }

        /** The command that chooses it. */
        String command() {
            return "ade.objective.view." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** The views' commands, in the bar's order. */
    static List<String> commands() {
        return java.util.Arrays.stream(View.values()).map(View::command).toList();
    }

    private final Map<View, Button> buttons = new EnumMap<>(View.class);

    /** {@code chosen} is given the view a button names. */
    AdeObjectiveWorkspace(Consumer<View> chosen) {
        getStyleClass().add("ade-objective-workspace");
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 4);
        for (View v : View.values()) {
            Button b = new Button(tr("ade.objective.view." + v.name()));
            b.getStyleClass().addAll("flat", "ade-objective-view");
            ControlNames.tip(b, tr("ade.objective.view." + v.name() + ".tip"));
            b.setOnAction(e -> chosen.accept(v));
            buttons.put(v, b);
            getChildren().add(b);
        }
    }

    /** Shows what {@code o}'s views count. */
    void show(Objective o) {
        Plan plan = o.plan();
        button(View.PLAN)
                .setText(
                        plan.exists()
                                ? tr(
                                        "ade.objective.view.PLAN.count",
                                        Plan.doneCount(o),
                                        plan.live().size())
                                : tr("ade.objective.view.PLAN"));
        int runs = testRuns(o);
        button(View.TESTS)
                .setText(runs == 0 ? tr("ade.objective.view.TESTS") : tr("ade.objective.view.TESTS.count", runs));
        for (Map.Entry<View, Button> e : buttons.entrySet()) {
            e.getValue().setAccessibleText(e.getValue().getText());
        }
    }

    /** How many of {@code o}'s test runs Editora observed (a run an agent only reported is not counted). */
    static int testRuns(Objective o) {
        int n = 0;
        for (Evidence e : o.evidence()) {
            if (e.source() == Evidence.Source.OBSERVED) {
                n++;
            }
        }
        return n;
    }

    /** View {@code v}'s button (tests). */
    Button button(View v) {
        return java.util.Objects.requireNonNull(buttons.get(v));
    }
}
