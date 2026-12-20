package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.ArtifactIndex;
import com.editora.objective.Objective;
import com.editora.objective.Plan;
import com.editora.objective.PlanStep;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What an objective leaves to read (C13, {@link ArtifactIndex}): its plan, its roles' reports, its decision records, the
 * output of its checks and the documents it changed, the newest first, by kind when one is chosen. A text unfolds where
 * it is; a file opens in the Files pane. FX thread.
 */
final class AdeArtifactExplorer extends VBox {

    /** Items listed before Show Older: the timeline is under them. */
    static final int FIRST = 3;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final AdeObjectives objectives;
    private final VBox rows = UiZoom.spacing(new VBox(), 2);

    /** The items whose text is unfolded, by kind and id; of the objective shown. */
    private final Set<String> open = new HashSet<>();

    /** The kind shown; null for every kind. */
    private ArtifactIndex.@Nullable Kind kind;

    private boolean all;
    private @Nullable Objective shown;
    private List<ArtifactIndex.Item> filled = List.of();

    AdeArtifactExplorer(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add("ade-artifacts");
        UiZoom.spacing(this, 4);
    }

    /** Shows {@code o}'s artifacts; nothing while it has none. */
    void show(Objective o) {
        boolean other = shown == null || !shown.id().equals(o.id());
        if (other) {
            open.clear();
            kind = null;
            all = false;
        }
        Objective was = shown;
        shown = o;
        List<ArtifactIndex.Item> items = ArtifactIndex.of(o);
        boolean same =
                !other && items.equals(filled) && was != null && was.plan().equals(o.plan());
        filled = items;
        if (!same) {
            fill(); // else what is unfolded, and the keyboard, stay as they are
        }
    }

    private void fill() {
        Objective o = shown;
        if (o == null || filled.isEmpty()) {
            getChildren().clear();
            return;
        }
        Map<ArtifactIndex.Kind, Integer> counts = new EnumMap<>(ArtifactIndex.Kind.class);
        filled.forEach(i -> counts.merge(i.kind(), 1, Integer::sum));
        if (kind != null && !counts.containsKey(kind)) {
            kind = null;
        }
        getChildren().setAll(AdeObjectiveSection.heading(tr("ade.artifacts.heading", filled.size())));
        if (counts.size() > 1) {
            getChildren().add(filters(counts));
        }
        fillRows(o);
        getChildren().add(rows);
    }

    private Node filters(Map<ArtifactIndex.Kind, Integer> counts) {
        FlowPane line = new FlowPane(UiZoom.px(2), UiZoom.px(2));
        line.getStyleClass().add("review-bys");
        ToggleGroup group = new ToggleGroup();
        line.getChildren().add(filter(group, null, tr("ade.artifacts.kind.ALL")));
        counts.forEach((k, n) -> line.getChildren().add(filter(group, k, tr("ade.artifacts.kind." + k.name(), n))));
        return line;
    }

    private ToggleButton filter(ToggleGroup group, ArtifactIndex.@Nullable Kind k, String text) {
        ToggleButton b = new ToggleButton(text);
        b.getStyleClass().addAll("flat", "review-by");
        b.setToggleGroup(group);
        b.setSelected(kind == k);
        b.setUserData(k);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setOnAction(e -> {
            b.setSelected(true); // one is always chosen
            kind = k;
            Objective o = shown;
            if (o != null) {
                fillRows(o);
            }
        });
        return b;
    }

    private void fillRows(Objective o) {
        rows.getChildren().clear();
        List<ArtifactIndex.Item> items =
                filled.stream().filter(i -> kind == null || i.kind() == kind).toList();
        boolean fold = !all && items.size() > FIRST;
        for (ArtifactIndex.Item i : fold ? items.subList(0, FIRST) : items) {
            rows.getChildren().add(row(o, i));
        }
        if (fold) {
            Button older = new Button(tr("ade.artifacts.all", items.size()));
            older.getStyleClass().addAll("flat", "ade-objective-output-toggle");
            older.setOnAction(e -> {
                int at = rows.getChildren().size() - 1;
                all = true;
                fillRows(o);
                focusRow(at);
            });
            rows.getChildren().add(older);
        }
    }

    /** The keyboard goes on from the button that went: to the first control of row {@code at}. */
    private void focusRow(int at) {
        if (at < rows.getChildren().size()) {
            rows.getChildren().get(at).lookupAll("*").stream()
                    .filter(n -> n instanceof Button || n instanceof Hyperlink)
                    .findFirst()
                    .ifPresent(Node::requestFocus);
        }
    }

    private Node row(Objective o, ArtifactIndex.Item i) {
        String when =
                i.at() <= 0 ? "" : TIME.format(Instant.ofEpochMilli(i.at()).atZone(ZoneId.systemDefault())) + "  ";
        String what = words(o, i);
        return switch (i.kind()) {
            case PLAN -> unfolding(when, what, i, then -> then.accept(planText(o)));
            case REPORT ->
                unfolding(
                        when,
                        what,
                        i,
                        then -> objectives.reportText(
                                o,
                                i.id(),
                                text -> then.accept(text.isBlank() ? tr("ade.objective.report.gone") : text)));
            case OUTPUT ->
                unfolding(
                        when,
                        what,
                        i,
                        then -> o.evidence().stream()
                                .filter(e -> e.id().equals(i.id()))
                                .findFirst()
                                .ifPresent(e -> objectives.output(
                                        o,
                                        e,
                                        text -> then.accept(
                                                text.isBlank() ? tr("ade.objective.evidence.output.gone") : text))));
            case ADR -> file(when, what, i, () -> objectives.openAdr(o, i.id()));
            case DOCUMENT -> file(when, what, i, () -> objectives.openDocument(o, i.id()));
        };
    }

    private VBox unfolding(String when, String what, ArtifactIndex.Item i, Consumer<Consumer<String>> read) {
        boolean output = i.kind() == ArtifactIndex.Kind.OUTPUT;
        boolean plan = i.kind() == ArtifactIndex.Kind.PLAN;
        Label text = new Label(when + what);
        text.getStyleClass().add("ade-artifact-" + i.kind().name().toLowerCase(Locale.ROOT));
        return AdeObjectiveSection.unfolding(
                text,
                open,
                i.kind() + ":" + i.id(),
                tr(
                        plan
                                ? "ade.artifacts.plan.show"
                                : output ? "ade.objective.evidence.output.show" : "ade.objective.report.show"),
                tr(
                        plan
                                ? "ade.artifacts.plan.hide"
                                : output ? "ade.objective.evidence.output.hide" : "ade.objective.report.hide"),
                plan ? what : tr(output ? "ade.objective.evidence.output.of" : "ade.objective.report.of", what),
                read);
    }

    private static Node file(String when, String what, ArtifactIndex.Item i, Runnable pressed) {
        Label text = new Label(when + what);
        text.setMinWidth(Region.USE_PREF_SIZE);
        Hyperlink link = new Hyperlink(i.title());
        link.getStyleClass()
                .addAll("review-file", "ade-artifact-" + i.kind().name().toLowerCase(Locale.ROOT));
        link.setWrapText(true);
        ControlNames.tip(link, tr("ade.artifacts.file.tip"));
        link.setAccessibleText(what + " " + i.title());
        link.setOnAction(e -> pressed.run());
        HBox line = UiZoom.spacing(new HBox(text, link), 4);
        line.setAlignment(Pos.BASELINE_LEFT);
        return line;
    }

    private static String words(Objective o, ArtifactIndex.Item i) {
        return switch (i.kind()) {
            case PLAN -> tr("ade.artifacts.plan", o.plan().revision());
            case REPORT -> tr("ade.objective.report.row", AdeObjectivePlan.ownerText(o, i.runId()), i.title());
            case OUTPUT ->
                o.evidence().stream()
                        .filter(e -> e.id().equals(i.id()))
                        .findFirst()
                        .map(AdeObjectiveSection::foundText)
                        .orElse(i.title());
            case ADR -> tr("ade.artifacts.adr", i.id());
            case DOCUMENT -> tr("ade.artifacts.document");
        };
    }

    /** {@code o}'s plan as a text to read or copy: a line a step, with what it is for under it. */
    static String planText(Objective o) {
        List<String> lines = new ArrayList<>();
        for (PlanStep s : o.plan().live()) {
            String mark = Plan.state(s, o) == Plan.StepState.DONE ? "[x] " : "[ ] ";
            lines.add(mark + s.id() + "  " + s.text()
                    + (s.owner().isEmpty() ? "" : " (" + AdeObjectivePlan.ownerText(o, s.owner()) + ")"));
            if (!s.why().isEmpty()) {
                lines.add("      " + s.why());
            }
            if (!s.files().isEmpty()) {
                lines.add("      " + String.join(", ", s.files()));
            }
        }
        return String.join("\n", lines);
    }

    // ---- for tests ----

    /** The rows' texts as listed, a file's with its name. */
    List<String> lines() {
        return rows.getChildren().stream()
                .filter(n -> !(n instanceof Button))
                .map(n -> n.lookupAll("*").stream()
                        .filter(x -> x instanceof Label && !(x.getParent() instanceof Button) || x instanceof Hyperlink)
                        .map(x -> ((javafx.scene.control.Labeled) x).getText())
                        .reduce((a, b) -> a + " " + b)
                        .orElse(""))
                .toList();
    }

    /** The row of kind {@code k} that is listed first; null for none. */
    @Nullable
    Node row(ArtifactIndex.Kind k) {
        return rows.lookup(".ade-artifact-" + k.name().toLowerCase(Locale.ROOT));
    }

    /** The button that shows kind {@code k} alone, every kind for null; null when there is none. */
    @Nullable
    ToggleButton filterButton(ArtifactIndex.@Nullable Kind k) {
        return lookupAll(".review-by").stream()
                .map(ToggleButton.class::cast)
                .filter(b -> b.getUserData() == k)
                .findFirst()
                .orElse(null);
    }
}
