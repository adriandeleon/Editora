package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.command.TextInputKeymap;
import com.editora.editor.ControlNames;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.objective.ObjectivePolicy;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The start screen's objective composer (docs/design/ade/gap-analysis.md §9, O2): an Objective chip that makes the
 * session start for an objective, its prompt the outcome; under the prompt, the acceptance criteria one per line and
 * the constraints; and an autonomy chip. Plan only is offered only for an agent known to have a plan mode, since
 * nothing else would hold it to planning. Made only while objectives are switched on, so a start screen without them
 * loads none of their classes. FX thread.
 */
final class AdeObjectiveComposer {

    final ToggleButton toggle = new ToggleButton(tr("ade.objective.composer.toggle"));
    final MenuButton autonomyChip = new MenuButton();
    final TextArea criteria = new TextArea();
    final TextField constraints = new TextField();
    private final VBox fields = new VBox();

    private ObjectivePolicy.Autonomy autonomy = ObjectivePolicy.DEFAULT.autonomy();

    /** Whether the agent chosen has a plan mode; null while not known. */
    private @Nullable Boolean planMode;

    /**
     * A composer whose fields start the session on Ctrl+Enter ({@code start}); {@code changed} runs when it is
     * switched on or off.
     */
    AdeObjectiveComposer(Runnable start, Runnable changed) {
        toggle.getStyleClass().addAll("ade-start-chip", "ade-start-objective");
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(toggle, tr("ade.objective.composer.toggle.tip"));
        toggle.setAccessibleHelp(tr("ade.objective.composer.toggle.tip"));
        autonomyChip.getStyleClass().addAll("ade-composer-chip", "ade-start-chip", "ade-start-autonomy");
        autonomyChip.setPopupSide(Side.BOTTOM);
        autonomyChip.setMinWidth(Region.USE_PREF_SIZE);
        autonomyChip.managedProperty().bind(autonomyChip.visibleProperty());

        criteria.getStyleClass().addAll("ade-composer-input", "ade-objective-criteria-input");
        criteria.setWrapText(true);
        criteria.setPrefRowCount(3);
        criteria.setPromptText(tr("ade.objective.composer.criteria"));
        criteria.setAccessibleText(tr("ade.objective.dialog.criteria"));
        constraints.getStyleClass().add("ade-objective-constraints-input");
        constraints.setPromptText(tr("ade.objective.composer.constraints"));
        constraints.setAccessibleText(tr("ade.objective.dialog.constraints"));
        TextInputKeymap.installShared(criteria);
        TextInputKeymap.installShared(constraints);
        // Enter adds a criterion; Ctrl+Enter starts, as Enter does in the constraints' one line.
        criteria.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && e.isShortcutDown()) {
                e.consume();
                start.run();
            }
        });
        constraints.setOnAction(e -> start.run());
        fields.getStyleClass().add("ade-objective-fields");
        fields.getChildren().addAll(criteria, constraints);
        UiZoom.spacing(fields, 4);
        fields.managedProperty().bind(fields.visibleProperty());

        toggle.selectedProperty().addListener((o, was, now) -> {
            show();
            changed.run();
        });
        show();
    }

    /** The fields that go under the prompt while it is on. */
    Node fields() {
        return fields;
    }

    /** Whether the session starts for an objective. */
    boolean on() {
        return toggle.isSelected();
    }

    /** The autonomy chosen. */
    ObjectivePolicy.Autonomy autonomy() {
        return autonomy;
    }

    /** Chooses {@code value}; plan only falls back to collaborative for an agent known to have no plan mode. */
    void autonomy(ObjectivePolicy.Autonomy value) {
        autonomy = value == ObjectivePolicy.Autonomy.PLAN_ONLY && Boolean.FALSE.equals(planMode)
                ? ObjectivePolicy.Autonomy.COLLABORATIVE
                : value;
        show();
    }

    /** The objective typed, its outcome {@code outcome} (the prompt). */
    AdeObjectives.Draft draft(String outcome) {
        return new AdeObjectives.Draft(
                outcome.strip(),
                List.of(criteria.getText().split("\\R")),
                constraints.getText().strip(),
                autonomy);
    }

    /** After a start: the next objective's fields start empty, the toggle and the autonomy as they were. */
    void cleared() {
        criteria.clear();
        constraints.clear();
    }

    /** The agent chosen offers {@code modes} (empty: not known yet): whether Plan only can be offered. */
    void modes(List<AcpJson.ModeInfo> modes) {
        planMode = modes.isEmpty() ? null : modes.stream().anyMatch(AdePlanApproval::isPlanMode);
        autonomy(autonomy);
    }

    private void show() {
        boolean now = toggle.isSelected();
        fields.setVisible(now);
        autonomyChip.setVisible(now);
        toggle.setAccessibleText(tr(now ? "ade.objective.composer.toggle.on" : "ade.objective.composer.toggle"));
        autonomyChip.setText(AdeObjectives.autonomyName(autonomy));
        String hint = AdeObjectives.autonomyHint(autonomy);
        ControlNames.tip(autonomyChip, hint);
        autonomyChip.setAccessibleText(
                tr("ade.objective.composer.autonomy.accessible", AdeObjectives.autonomyName(autonomy)));
        autonomyChip.setAccessibleHelp(hint);
        ToggleGroup group = new ToggleGroup();
        List<MenuItem> rows = new ArrayList<>();
        for (ObjectivePolicy.Autonomy a : ObjectivePolicy.Autonomy.values()) {
            boolean unheld = a == ObjectivePolicy.Autonomy.PLAN_ONLY && Boolean.FALSE.equals(planMode);
            RadioMenuItem row = new RadioMenuItem(
                    unheld
                            ? tr("ade.objective.autonomy.noPlanMode", AdeObjectives.autonomyName(a))
                            : AdeObjectives.autonomyName(a));
            row.setToggleGroup(group);
            row.setSelected(a == autonomy);
            RowReasons.because(row, unheld ? "ade.objective.refused.noPlanMode" : null);
            row.setOnAction(e -> autonomy(a));
            rows.add(row);
        }
        autonomyChip.getItems().setAll(rows);
    }
}
