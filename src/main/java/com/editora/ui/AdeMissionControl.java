package com.editora.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveMetrics;
import com.editora.objective.Plan;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Mission Control (O7; docs/design/ade/objectives.md): every objective, of every project, in one list sorted by what
 * needs the developer first (a decision, then review, then what works, then what ended), each with what it can show
 * done (steps, criteria, decisions waiting, test runs observed), its project, its run's branch and when it last
 * changed; never a percentage. A search over outcomes, criteria, projects and branches, a filter by group, and a dense
 * list of one line per objective. <em>Needs you</em> lists the decisions themselves over the objectives, answered there
 * (C6, {@link AdeDecisionInbox}). All of it from the keyboard: the search has the keyboard when it shows, ↓ goes into
 * the list, Enter (or a click) opens the objective (its run's session, its card open), Esc goes back to the session it
 * covers.
 *
 * <p>It covers the focused side's middle column as the start screen does, and puts back what it covered. It reads the
 * window's objectives each time it shows or they change; it holds none. FX thread.
 */
final class AdeMissionControl extends VBox {

    /** What it asks of the window. */
    interface Host {
        /** Every objective, as the store last said. */
        List<Objective> objectives();

        /** The name of the project {@code o} works in: its sidebar heading's, else its folder's. */
        String projectOf(Objective o);

        /** The branch {@code o}'s lead works on, or empty: never a role's (O10). */
        String branchOf(Objective o);

        /** How {@code o} ended past its state's words: merged, its pull request (C3); empty for nothing more. */
        default String endingOf(Objective o) {
            return "";
        }

        /** How many files of {@code o} other open work changed too (C13). */
        default int sharedFilesOf(Objective o) {
            return 0;
        }

        /** Shows {@code o}: its run's session, its card open. */
        void open(Objective o);

        /** Shows decision {@code decisionId} of {@code o} where it was asked (C6). */
        default void openDecision(Objective o, String decisionId) {}

        /** Answers {@code d} of {@code o}, as its card does (C6). */
        default void answer(
                Objective o,
                com.editora.objective.Decision d,
                com.editora.objective.Decision.Status status,
                String text) {}

        /** The clock (epoch ms). */
        long now();

        /** The filter it was left with, by name (C1); every objective's by default. */
        default String keptFilter() {
            return Filter.ALL.name();
        }

        /** Whether its list was left dense (C1). */
        default boolean keptDense() {
            return false;
        }

        /** Its filter or dense list changed: kept across restarts (C1). */
        default void keep(Filter filter, boolean dense) {}

        /**
         * Every objective's metrics by id, read from the store's logs off the FX thread and given to {@code then} on it
         * (C14); none by default.
         */
        default void metrics(java.util.function.Consumer<Map<String, ObjectiveMetrics>> then) {}
    }

    /** What the filter shows: every objective, or one group's. */
    enum Filter {
        ALL,
        NEEDS_YOU,
        REVIEW,
        RUNNING,
        ENDED;

        /** The group it shows, or null for {@link #ALL}. */
        ObjectiveAttention.@Nullable Group group() {
            return this == ALL ? null : ObjectiveAttention.Group.valueOf(name());
        }
    }

    private final Host host;
    private final Label title = new Label(tr("ade.mission.title"));
    private final Label summary = new Label();
    private final Hyperlink back = new Hyperlink();
    private final TextField search = new TextField();
    private final Map<Filter, ToggleButton> filters = new EnumMap<>(Filter.class);
    private final ToggleGroup filterGroup = new ToggleGroup();
    private final ToggleButton dense = new ToggleButton(tr("ade.mission.dense"));
    private final ToggleButton metrics = new ToggleButton(tr("ade.mission.metrics"));
    private final Label baseline = new Label();
    /** The metrics last read (C14), by objective id; read again when an objective changed since. */
    private Map<String, ObjectiveMetrics> measured = Map.of();
    /** What {@link #measured} was read for: each objective's id and its log's length. */
    private String measuredFor = "";

    private boolean measuring;
    private final ListView<Objective> list = new ListView<>();
    private final Label empty = new Label();
    private final AdeDecisionInbox inbox;
    private @Nullable Runnable goBack;

    AdeMissionControl(Host host) {
        this.host = host;
        inbox = new AdeDecisionInbox(new AdeDecisionInbox.Host() {
            @Override
            public String projectOf(Objective o) {
                return host.projectOf(o);
            }

            @Override
            public void answer(
                    Objective o,
                    com.editora.objective.Decision d,
                    com.editora.objective.Decision.Status status,
                    String text) {
                host.answer(o, d, status, text);
            }

            @Override
            public void openDecision(Objective o, com.editora.objective.Decision d) {
                host.openDecision(o, d.id());
            }
        });
        inbox.onPast(up -> {
            if (up) {
                focusSearch();
            } else if (!list.getItems().isEmpty()) {
                focusList();
            }
        });
        getStyleClass().addAll("ade-empty-column", "ade-mission");
        setAccessibleRole(AccessibleRole.NODE);
        title.getStyleClass().addAll("ade-empty-title", "ade-mission-title");
        summary.getStyleClass().add("ade-mission-summary");
        back.getStyleClass().addAll("ade-start-back", "ade-mission-back");
        back.setVisible(false);
        back.managedProperty().bind(back.visibleProperty());
        back.setOnAction(e -> goBack());

        search.setPromptText(tr("ade.mission.search"));
        search.setAccessibleText(tr("ade.mission.search"));
        search.getStyleClass().add("ade-mission-search");
        HBox.setHgrow(search, Priority.ALWAYS);
        search.textProperty().addListener((o, was, now) -> refresh());
        search.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.DOWN && inbox().focusRow(true)) {
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN && !list.getItems().isEmpty()) {
                e.consume();
                focusList();
            } else if (e.getCode() == KeyCode.ENTER && !list.getItems().isEmpty()) {
                e.consume();
                Objective o = list.getSelectionModel().getSelectedItem();
                host.open(o != null ? o : list.getItems().getFirst());
            }
        });

        HBox filterRow = UiZoom.spacing(new HBox(), 4);
        filterRow.setAlignment(Pos.CENTER_LEFT);
        filterRow.getStyleClass().add("ade-mission-filters");
        for (Filter f : Filter.values()) {
            ToggleButton b = new ToggleButton();
            b.setToggleGroup(filterGroup);
            b.getStyleClass().addAll("flat", "ade-mission-filter");
            b.setUserData(f);
            filters.put(f, b);
            filterRow.getChildren().add(b);
        }
        filterButton(Filter.ALL).setSelected(true);
        filterGroup.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true); // one filter is always chosen
            } else {
                refresh();
                host.keep(filter(), dense.isSelected());
            }
        });
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        dense.getStyleClass().addAll("flat", "ade-mission-dense");
        ControlNames.tip(dense, tr("ade.mission.dense.tip"));
        dense.selectedProperty().addListener((o, was, now) -> {
            pseudoClassStateChanged(DENSE, now);
            list.refresh();
            host.keep(filter(), now);
        });
        metrics.getStyleClass().addAll("flat", "ade-mission-dense", "ade-mission-metrics");
        ControlNames.tip(metrics, tr("ade.mission.metrics.tip"));
        metrics.selectedProperty().addListener((o, was, now) -> {
            measuredFor = ""; // read afresh each time it is shown
            refresh();
        });
        filterRow.getChildren().addAll(gap, metrics, dense);
        baseline.getStyleClass().addAll("ade-mission-summary", "ade-mission-baseline");
        baseline.setWrapText(true);
        baseline.setVisible(false);
        baseline.managedProperty().bind(baseline.visibleProperty());

        list.getStyleClass().addAll("ade-mission-list", "edge-to-edge");
        list.setAccessibleText(tr("ade.mission.title"));
        list.setCellFactory(v -> new Row());
        list.setOnKeyPressed(e -> {
            Objective o = list.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.ENTER && o != null) {
                e.consume();
                host.open(o);
            } else if (e.getCode() == KeyCode.UP
                    && list.getSelectionModel().getSelectedIndex() <= 0
                    && inbox.focusRow(false)) {
                e.consume();
            }
        });
        list.setPlaceholder(empty);
        empty.getStyleClass().add("ade-mission-empty");
        empty.setWrapText(true);
        VBox.setVgrow(list, Priority.ALWAYS);

        VBox head = UiZoom.spacing(new VBox(back, title, summary, search, filterRow, baseline), 8);
        head.getStyleClass().add("ade-mission-head");
        UiZoom.padding(head, 16);
        getChildren().addAll(head, inbox, list);
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && goBack != null && !e.isShortcutDown() && !e.isAltDown()) {
                e.consume();
                goBack();
            } else if (e.getCode() == KeyCode.F && e.isShortcutDown() && !e.isAltDown()) {
                e.consume();
                focusSearch();
            }
        });
        // As it was left (C1), both read first: choosing the one keeps it with the other as it is now. A filter
        // this build does not know is All.
        Filter keptFilter = parseFilter(host.keptFilter());
        boolean keptDense = host.keptDense();
        dense.setSelected(keptDense);
        filterButton(keptFilter).setSelected(true);
        refresh();
    }

    /** The filter named {@code name}; {@link Filter#ALL} for one this build does not know. */
    static Filter parseFilter(String name) {
        for (Filter f : Filter.values()) {
            if (f.name().equals(name)) {
                return f;
            }
        }
        return Filter.ALL;
    }

    private static final javafx.css.PseudoClass DENSE = javafx.css.PseudoClass.getPseudoClass("dense");

    /** Lists the objectives again, as the store and the search say now. */
    void refresh() {
        List<Objective> every = host.objectives();
        Map<ObjectiveAttention.Group, Integer> counts = ObjectiveAttention.counts(every);
        summary.setText(tr(
                "ade.mission.summary",
                counts.get(ObjectiveAttention.Group.NEEDS_YOU),
                counts.get(ObjectiveAttention.Group.REVIEW),
                counts.get(ObjectiveAttention.Group.RUNNING),
                counts.get(ObjectiveAttention.Group.ENDED)));
        for (Map.Entry<Filter, ToggleButton> e : filters.entrySet()) {
            ObjectiveAttention.Group g = e.getKey().group();
            int n = g == null ? every.size() : counts.getOrDefault(g, 0);
            e.getValue().setText(tr("ade.mission.filter." + e.getKey().name(), n));
        }
        Filter filter = filter();
        String query = search.getText() == null ? "" : search.getText();
        List<Objective> shown = new ArrayList<>();
        for (Objective o : ObjectiveAttention.sorted(every)) {
            if ((filter.group() == null || ObjectiveAttention.group(o) == filter.group())
                    && ObjectiveAttention.matches(o, query, host.projectOf(o), host.branchOf(o))) {
                shown.add(o);
            }
        }
        inbox.show(filter == Filter.NEEDS_YOU ? ObjectiveAttention.inbox(shown) : List.of());
        Objective selected = list.getSelectionModel().getSelectedItem();
        list.getItems().setAll(shown);
        if (selected != null) {
            for (Objective o : shown) {
                if (o.id().equals(selected.id())) {
                    list.getSelectionModel().select(o);
                    break;
                }
            }
        }
        showMetrics(every);
        empty.setText(
                every.isEmpty()
                        ? tr("ade.mission.none")
                        : query.isBlank() ? tr("ade.mission.noneHere") : tr("ade.mission.noMatch", query.strip()));
    }

    /**
     * With Metrics on (C14): the baseline over the list, from the ended objectives, and each row's metrics; read again
     * when an objective changed since they were.
     */
    private void showMetrics(List<Objective> every) {
        boolean on = metrics.isSelected();
        baseline.setVisible(on);
        if (!on) {
            return;
        }
        StringBuilder key = new StringBuilder();
        for (Objective o : every) {
            key.append(o.id()).append(':').append(o.seq()).append(' ');
        }
        String now = key.toString();
        if (!now.equals(measuredFor) && !measuring) {
            measuring = true;
            measuredFor = now;
            host.metrics(read -> {
                measuring = false;
                measured = Map.copyOf(read);
                refresh();
            });
        }
        List<ObjectiveMetrics> ended = new ArrayList<>();
        for (Objective o : every) {
            ObjectiveMetrics m = measured.get(o.id());
            if (m != null && ObjectiveAttention.group(o) == ObjectiveAttention.Group.ENDED) {
                ended.add(m);
            }
        }
        baseline.setText(
                tr("ade.metrics.local") + "\n" + AdeObjectiveMetrics.baseline(ObjectiveMetrics.Baseline.of(ended)));
        list.refresh();
    }

    /** What {@code o}'s row says with Metrics on (C14; tests): its metrics, or that they are being read. */
    String metricsOf(Objective o) {
        ObjectiveMetrics m = measured.get(o.id());
        return m == null ? tr("ade.metrics.reading") : AdeObjectiveMetrics.line(m);
    }

    /** The Metrics switch (tests). */
    ToggleButton metricsSwitch() {
        return metrics;
    }

    /** The baseline's words (tests). */
    String baselineText() {
        return baseline.getText();
    }

    private void focusList() {
        list.requestFocus();
        if (list.getSelectionModel().isEmpty()) {
            list.getSelectionModel().selectFirst();
        }
    }

    /** The decisions that wait, over the objectives of <em>Needs you</em> (C6). */
    AdeDecisionInbox inbox() {
        return inbox;
    }

    /** The filter chosen. */
    Filter filter() {
        return filterGroup.getSelectedToggle() != null
                        && filterGroup.getSelectedToggle().getUserData() instanceof Filter f
                ? f
                : Filter.ALL;
    }

    /** Chooses filter {@code f}. */
    void choose(Filter f) {
        filterButton(f).setSelected(true);
    }

    /** The longest a row quotes a waiting decision's question; past it the question is cut with an ellipsis (C3). */
    static final int QUESTION_CHARS = 60;

    /**
     * What a row says after the outcome: its state and how it ended, project, branch, the plan's steps done, the files
     * changed, the criteria met, the decision waiting (its question, short), the test runs observed and when it last
     * changed, each only when it has one. Never a percentage. Pure but for the catalog's language.
     */
    static String detail(Objective o, String project, String branch, long now) {
        return detail(o, project, branch, "", now);
    }

    /** As {@link #detail(Objective, String, String, long)}, with {@code ending} after the state (C3). */
    static String detail(Objective o, String project, String branch, String ending, long now) {
        return detail(o, project, branch, ending, 0, now);
    }

    /** As above, with how many files other open work changed too after its files (C13). */
    static String detail(Objective o, String project, String branch, String ending, int shared, long now) {
        List<String> parts = new ArrayList<>();
        parts.add(AdeObjectiveCard.stateText(o));
        if (!ending.isBlank()) {
            parts.add(ending);
        }
        if (!project.isBlank()) {
            parts.add(project);
        }
        if (!branch.isBlank()) {
            parts.add(branch);
        }
        if (o.plan().exists()) {
            parts.add(tr("ade.mission.steps", Plan.doneCount(o), o.plan().live().size()));
        }
        int files = o.landed().files().size();
        if (files > 0) {
            parts.add(tr("ade.objective.changes.files", files));
        }
        if (shared > 0) {
            parts.add(tr("ade.radar.count", shared));
        }
        if (!o.criteria().isEmpty()) {
            parts.add(tr("ade.mission.criteria", o.metCount(), o.criteria().size()));
        }
        List<com.editora.objective.Decision> waiting = o.holdingDecisions();
        if (!waiting.isEmpty()) {
            String question = shortQuestion(waiting.getFirst().question());
            parts.add(
                    waiting.size() == 1
                            ? tr("ade.mission.decision", question)
                            : tr("ade.mission.decisionMore", question, waiting.size() - 1));
        }
        int runs = AdeObjectiveWorkspace.testRuns(o);
        if (runs > 0) {
            parts.add(tr("ade.mission.tests", runs));
        }
        parts.add(AgentCoordinator.relativeTimeLabel(o.updatedAt() / 1000, now / 1000));
        return String.join(" · ", parts);
    }

    /** What {@code o}'s row says after its outcome, as the window tells it now (C3; tests). */
    String detailOf(Objective o) {
        return detail(o, host.projectOf(o), host.branchOf(o), host.endingOf(o), host.sharedFilesOf(o), host.now());
    }

    /** {@code question} on one line, cut at {@link #QUESTION_CHARS} with an ellipsis. */
    static String shortQuestion(String question) {
        String q = question.strip().replaceAll("\\s+", " ");
        return q.length() <= QUESTION_CHARS
                ? q
                : q.substring(0, QUESTION_CHARS - 1).strip() + "…";
    }

    private final class Row extends ListCell<Objective> {
        /**
         * Dense, the outcome keeps its words up to half the row, and the detail after it gives way first: with Metrics
         * on (C14) the line is longer than the row, and both were cut alike, the outcome to a few letters.
         */
        private final Label outcome = new Label() {
            @Override
            protected double computeMinWidth(double height) {
                return dense.isSelected() ? Math.min(computePrefWidth(height), list.getWidth() / 2) : 0;
            }
        };

        private final Label meta = new Label();
        private final Label glyph = new Label();
        private final VBox text = new VBox(outcome, meta);
        private final HBox box = new HBox(glyph, text);

        Row() {
            getStyleClass().add("ade-mission-row");
            outcome.getStyleClass().add("ade-mission-outcome");
            meta.getStyleClass().add("ade-mission-meta");
            glyph.getStyleClass().add("ade-mission-glyph");
            meta.setMinWidth(0);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            // Sized by the list, never by its text: a long row (C3: a decision's question, the files) made the whole
            // list wider than the window, scrolled sideways. The detail wraps; Dense keeps one line, cut.
            setPrefWidth(0);
            meta.setWrapText(true);
            glyph.setMinWidth(Region.USE_PREF_SIZE); // never squeezed to an ellipsis by a long detail
            box.setAlignment(Pos.TOP_LEFT);
            UiZoom.spacing(box, 8);
            setOnMouseClicked(e -> {
                Objective o = getItem();
                if (o != null && !isEmpty() && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                    host.open(o); // a click opens it, as Enter does
                }
            });
        }

        @Override
        protected void updateItem(@Nullable Objective o, boolean blank) {
            super.updateItem(o, blank);
            if (blank || o == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            ObjectiveAttention.Group g = ObjectiveAttention.group(o);
            glyph.setText(glyphOf(g));
            glyph.getStyleClass().removeIf(c -> c.startsWith("mission-"));
            glyph.getStyleClass()
                    .add("mission-" + g.name().toLowerCase(Locale.ROOT).replace('_', '-') + "-glyph");
            if (g == ObjectiveAttention.Group.NEEDS_YOU) {
                glyph.getStyleClass().add("mission-needs-you-warn"); // waits on the developer: amber
            }
            outcome.setText(o.outcome());
            String detail = metrics.isSelected() ? metricsOf(o) : detailOf(o);
            meta.setText(detail);
            boolean oneLine = dense.isSelected();
            meta.setWrapText(!oneLine);
            text.getChildren().setAll(oneLine ? List.<Node>of(line(outcome, meta)) : List.<Node>of(outcome, meta));
            setText(null);
            setGraphic(box);
            setAccessibleText(tr("ade.mission.row", o.outcome(), detail));
        }

        /**
         * As tall as its row at {@code width}: the cell's own measure takes its graphic's height with no width, so a
         * detail that wraps would be cut to one line.
         */
        @Override
        protected double computePrefHeight(double width) {
            double w = width > 0 ? width : getWidth();
            if (w <= 0 || getGraphic() != box) {
                return super.computePrefHeight(width);
            }
            javafx.geometry.Insets in = getInsets();
            return in.getTop() + in.getBottom() + box.prefHeight(Math.max(0, w - in.getLeft() - in.getRight()));
        }

        private HBox line(Label a, Label b) {
            HBox h = UiZoom.spacing(new HBox(a, b), 8);
            h.setAlignment(Pos.BASELINE_LEFT);
            HBox.setHgrow(b, Priority.ALWAYS);
            return h;
        }
    }

    /** The mark of a group, beside the words that say it. */
    static String glyphOf(ObjectiveAttention.Group g) {
        return switch (g) {
            case NEEDS_YOU -> "●";
            case REVIEW -> "◉";
            case RUNNING -> "◎";
            case ENDED -> "○";
        };
    }

    /**
     * Covers {@code side}'s middle column, keeping its top, middle and bottom to put back (Esc, Back);
     * {@code sessionTitle} names the session it covers, and {@code then} runs once it is put back. Over nothing
     * ({@code sessionTitle} null) there is nothing to go back to.
     */
    void cover(BorderPane side, @Nullable String sessionTitle, Runnable then) {
        if (side.getCenter() == this) {
            return;
        }
        Node top = side.getTop();
        Node centre = side.getCenter();
        Node bottom = side.getBottom();
        side.setTop(null);
        side.setBottom(null);
        side.setCenter(this);
        back.setText(sessionTitle == null ? tr("ade.mission.backToStart") : tr("ade.start.back", sessionTitle));
        back.setVisible(true);
        goBack = () -> {
            if (side.getCenter() == this) {
                side.setTop(top);
                side.setCenter(centre);
                side.setBottom(bottom);
                then.run();
            }
        };
        refresh();
    }

    /** Puts back what it covers. */
    void goBack() {
        Runnable r = goBack;
        goBack = null;
        back.setVisible(false);
        if (r != null) {
            r.run();
        }
    }

    /** Drops what it covers without putting it back: the side shows something else now. */
    void forget() {
        goBack = null;
        back.setVisible(false);
    }

    /** Whether it covers a side's middle column. */
    boolean covering() {
        return goBack != null;
    }

    /** Puts the keyboard in the search. */
    void focusSearch() {
        search.requestFocus();
        search.selectAll();
    }

    /** The search (tests). */
    TextField search() {
        return search;
    }

    /** The list (tests). */
    ListView<Objective> list() {
        return list;
    }

    /** The heading's counts (tests). */
    String summaryText() {
        return summary.getText();
    }

    /** The dense switch (tests). */
    ToggleButton denseSwitch() {
        return dense;
    }

    /** Filter {@code f}'s button (tests). */
    ToggleButton filterButton(Filter f) {
        return java.util.Objects.requireNonNull(filters.get(f));
    }

    /** The Back link (tests). */
    Hyperlink backLink() {
        return back;
    }

    /** What the list says when it lists none (tests). */
    String emptyText() {
        return empty.getText();
    }
}
