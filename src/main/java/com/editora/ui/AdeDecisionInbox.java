package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Decision;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The decisions that wait for the developer, of every objective (C6, the blueprint's decision inbox): Mission Control's
 * <em>Needs you</em> lists them over its objectives. Each is a row with its question, its objective and how long it
 * has; the chosen one opens under its row as the card shows it ({@link AdeObjectiveDecision}) and is answered there.
 * The first is open until another is chosen. What is being typed stays through a refresh that does not change the
 * decision. FX thread.
 */
final class AdeDecisionInbox extends VBox {

    /** What it asks of the window. */
    interface Host {
        /** The project {@code o} works in. */
        String projectOf(Objective o);

        /** Answers {@code d} of {@code o}, as its card does. */
        void answer(Objective o, Decision d, Decision.Status status, String text);

        /** Shows {@code d} of {@code o} where it was asked: its run's session, its card open. */
        void openDecision(Objective o, Decision d);
    }

    /** The most of the window's height it takes; past it, it scrolls. */
    private static final double SHARE = 0.55;

    private final Host host;
    private final Label title = new Label();
    private final VBox rows = new VBox();
    private final ScrollPane scroll = new ScrollPane(rows);

    /** What it shows; a refresh that says the same changes nothing. */
    private List<Shown> shown = List.of();

    /** The open decision's key; null for the first, and {@link #CLOSED} once the developer closed the open one. */
    private @Nullable String chosen;

    private static final String CLOSED = "";

    private @Nullable AdeObjectiveDecision view;
    private @Nullable Shown viewOf;

    /** A row's content: the decision, with the words around it and the plan steps its view quotes. */
    private record Shown(String key, Decision decision, String meta, com.editora.objective.Plan plan, Objective of) {
        boolean same(Shown other) {
            return key.equals(other.key)
                    && decision.equals(other.decision)
                    && meta.equals(other.meta)
                    && plan.equals(other.plan);
        }
    }

    AdeDecisionInbox(Host host) {
        this.host = host;
        getStyleClass().addAll("ade-objective", "ade-decision-inbox"); // the card's look for the card's decision view
        title.getStyleClass().add("ade-decision-inbox-title");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().addAll("ade-objective-details-scroll", "edge-to-edge");
        sceneProperty().addListener((o, was, scene) -> {
            scroll.maxHeightProperty().unbind();
            if (scene != null) {
                scroll.maxHeightProperty().bind(scene.heightProperty().multiply(SHARE));
            }
        });
        UiZoom.spacing(rows, 4);
        UiZoom.spacing(this, 4);
        getChildren().addAll(title, scroll);
        managedProperty().bind(visibleProperty());
        setVisible(false);
    }

    /** Lists {@code waiting}, in its order; hidden when there is none. */
    void show(List<ObjectiveAttention.Waiting> waiting) {
        List<Shown> now = new ArrayList<>();
        for (ObjectiveAttention.Waiting w : waiting) {
            now.add(new Shown(w.key(), w.decision(), metaOf(w), w.objective().plan(), w.objective()));
        }
        setVisible(!now.isEmpty());
        boolean same = now.size() == shown.size();
        for (int i = 0; same && i < now.size(); i++) {
            same = now.get(i).same(shown.get(i));
        }
        if (same) {
            return;
        }
        boolean focused = hasKeyboard();
        shown = now;
        if (chosen != null && !CLOSED.equals(chosen) && find(chosen) == null) {
            chosen = null; // answered: the next one opens
        }
        AdeObjectiveDecision was = view;
        Shown wasOf = viewOf;
        AdeObjectiveDecision.Typed typed = was == null ? null : was.typed();
        if (chosen == null && typed != null && !typed.text().isEmpty() && wasOf != null && find(wasOf.key()) != null) {
            chosen = wasOf.key(); // one being answered stays open, though another comes before it now
        }
        fill();
        AdeObjectiveDecision open = view;
        if (typed != null
                && open != null
                && open != was
                && wasOf != null
                && wasOf.key().equals(openKey())) {
            open.goOnWith(typed); // the same decision, changed (its limit passed)
        }
        if (focused && !hasKeyboard() && !rowButtons().isEmpty()) {
            rowButtons().getFirst().requestFocus(); // what had the keyboard is gone: the next decision has it
        }
    }

    private String metaOf(ObjectiveAttention.Waiting w) {
        Decision d = w.decision();
        List<String> parts = new ArrayList<>();
        parts.add(w.objective().outcome());
        String project = host.projectOf(w.objective());
        if (!project.isBlank()) {
            parts.add(project);
        }
        switch (d.status()) {
            case EXPIRED -> parts.add(tr("ade.objective.decision.expired"));
            case HELD -> parts.add(tr("ade.objective.decision.held"));
            default -> {
                if (d.expiresAt() > 0) {
                    parts.add(tr(
                            "ade.mission.decision.until", AdeObjectiveDecision.timeText(d.expiresAt(), d.askedAt())));
                }
            }
        }
        return String.join(" · ", parts);
    }

    private @Nullable Shown find(String key) {
        for (Shown s : shown) {
            if (s.key().equals(key)) {
                return s;
            }
        }
        return null;
    }

    /** The key of the decision that is open, or null. */
    private @Nullable String openKey() {
        if (CLOSED.equals(chosen) || shown.isEmpty()) {
            return null;
        }
        return chosen != null ? chosen : shown.getFirst().key();
    }

    private void fill() {
        title.setText(tr("ade.mission.decisions", shown.size()));
        String open = openKey();
        List<Node> nodes = new ArrayList<>();
        for (Shown s : shown) {
            boolean isOpen = s.key().equals(open);
            nodes.add(row(s, isOpen));
            if (isOpen) {
                nodes.add(viewOf(s));
            }
        }
        if (open == null) {
            view = null;
            viewOf = null;
        }
        rows.getChildren().setAll(nodes);
    }

    /** {@code s}'s decision as the card shows it; the one shown already when nothing in it changed. */
    private AdeObjectiveDecision viewOf(Shown s) {
        AdeObjectiveDecision kept = view;
        if (kept != null && viewOf != null && viewOf.same(s)) {
            return kept;
        }
        AdeObjectiveDecision made = new AdeObjectiveDecision(s.of(), s.decision(), (status, text) -> {
            Shown now = find(s.key()); // as the store last said: the card may have answered it meanwhile
            if (now != null) {
                host.answer(now.of(), now.decision(), status, text);
            }
        });
        view = made;
        viewOf = s;
        return made;
    }

    private HBox row(Shown s, boolean open) {
        // The question is the button's own text: as a graphic, text that wraps is measured with no width, rows tall.
        Button pick = new Button((open ? "▾  " : "▸  ") + s.decision().question());
        pick.getStyleClass().addAll("flat", "ade-decision-inbox-row");
        pick.setWrapText(true);
        pick.setMaxWidth(Double.MAX_VALUE);
        pick.setMinWidth(0);
        pick.setAlignment(Pos.TOP_LEFT);
        Label meta = new Label(s.meta());
        meta.getStyleClass().addAll("ade-mission-meta", "ade-decision-inbox-meta");
        meta.setWrapText(true);
        VBox text = new VBox(pick, meta);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        pick.setAccessibleText(tr("ade.mission.row", s.decision().question(), s.meta()));
        pick.setOnAction(e -> {
            chosen = open ? CLOSED : s.key();
            int at = shown.indexOf(s);
            fill();
            rowButtons().get(at).requestFocus();
        });
        Button go = new Button(tr("ade.mission.decision.show"));
        go.getStyleClass().add("ade-objective-action");
        go.setMinWidth(Region.USE_PREF_SIZE);
        go.setAccessibleText(tr("ade.mission.decision.show") + ": " + s.of().outcome());
        ControlNames.tip(go, tr("ade.mission.decision.show.tip"));
        go.setOnAction(e -> host.openDecision(s.of(), s.decision()));
        HBox row = UiZoom.spacing(new HBox(text, go), 8);
        row.setAlignment(Pos.TOP_LEFT);
        row.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.DOWN || e.getCode() == KeyCode.UP) {
                List<Button> all = rowButtons();
                int to = shown.indexOf(s) + (e.getCode() == KeyCode.DOWN ? 1 : -1);
                if (to >= 0 && to < all.size()) {
                    e.consume();
                    all.get(to).requestFocus();
                } else {
                    e.consume();
                    past.accept(to < 0);
                }
            }
        });
        return row;
    }

    /** Takes the keyboard past an end: true past the top, false past the bottom. */
    private java.util.function.Consumer<Boolean> past = up -> {};

    void onPast(java.util.function.Consumer<Boolean> handler) {
        past = handler;
    }

    private boolean hasKeyboard() {
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        for (Node n = owner; n != null; n = n.getParent()) {
            if (n == this) {
                return true;
            }
        }
        return false;
    }

    /** Puts the keyboard on the first row ({@code first}) or the last. False when there is none. */
    boolean focusRow(boolean first) {
        if (!isVisible() || shown.isEmpty()) {
            return false;
        }
        List<Button> all = rowButtons();
        (first ? all.getFirst() : all.getLast()).requestFocus();
        return true;
    }

    /** The rows' buttons, in order. */
    List<Button> rowButtons() {
        List<Button> out = new ArrayList<>();
        for (Node n : rows.getChildren()) {
            if (n instanceof HBox row
                    && row.getChildren().getFirst() instanceof VBox text
                    && text.getChildren().getFirst() instanceof Button b) {
                out.add(b);
            }
        }
        return out;
    }

    /** The open decision's view, or null (tests). */
    @Nullable
    AdeObjectiveDecision openView() {
        return view;
    }

    /** The questions listed, in order (tests). */
    List<String> questions() {
        return shown.stream().map(s -> s.decision().question()).toList();
    }

    /** The heading (tests). */
    String titleText() {
        return title.getText();
    }
}
