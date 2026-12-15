package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's decision dock (P3 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-ui-design.md, "Decision dock"):
 * what blocks the agent, on top of the composer and joined to it, until it is answered. A permission request is one
 * row (the question, Allow once, Allow…, Reject); a question shows its compact form; a plan waiting for approval shows
 * the plan's actions. With several waiting, the oldest shows with "1 of 3 waiting", and ↑ and ↓ (or the small arrows)
 * step through them. Reject with a reason is the composer itself ({@link #rejectWithReason}). A chat whose turn looks
 * stuck (H7, {@link AdeLooksStuck}) shows a {@link Stuck} card here while no request waits: Nudge, Let it run and Stop.
 * It blocks nothing, so text written in the composer goes to the agent as usual.
 *
 * <p>The transcript ({@link AdeTranscript}) owns it and says when what waits changed ({@link #refresh}); the composer
 * ({@link AdeComposer#setDock}) shows it over its field. It holds no state of its own beyond which request it shows:
 * each request's card is its entry's ({@link AdeTranscriptEntry.Permission#dockCard}), a plan's actions are the turn
 * cards' ({@link AdeTurnCards}). It is tall at most {@link #MAX_SHARE} of its column, its content scrolling inside.
 * FX thread.
 */
final class AdeDecisionDock extends VBox {

    /** The share of the column the dock grows to, at most, before its content scrolls. */
    static final double MAX_SHARE = 0.4;

    private static final PseudoClass PLAN = PseudoClass.getPseudoClass("plan");

    private final AdeTranscript transcript;
    private final AdeTurnCards cards;
    /**
     * The dock's content, scrolling once it is taller than {@link #MAX_SHARE} of the transcript. Its height is the
     * content's at the width it gets (a ScrollPane asks its content's height at no width, which for a row that wraps
     * in a narrow column is too short).
     */
    private final ScrollPane scroll = new ScrollPane() {
        @Override
        public Orientation getContentBias() {
            return Orientation.HORIZONTAL;
        }

        @Override
        protected double computePrefHeight(double width) {
            Node content = getContent();
            if (content == null || width < 0) {
                return super.computePrefHeight(width);
            }
            Insets in = getInsets();
            double inner = width - in.getLeft() - in.getRight();
            return in.getTop() + content.prefHeight(inner) + in.getBottom();
        }
    };

    private final Button previous = new Button("↑");
    private final Button next = new Button("↓");
    private final VBox stepper;

    /** What waits, oldest first, as last refreshed. */
    private List<AdeTranscriptEntry> waiting = List.of();
    /** The request shown, one of {@link #waiting}; null while none waits. */
    private @Nullable AdeTranscriptEntry shown;
    /** The muted line of a plan's row; a permission's is its card's. */
    private final Label planMeta = new Label();

    private final Label planTitle = new Label();
    /** Where the keyboard goes when what it was on in the dock went: the composer's field. */
    private Runnable focusHome = () -> {};
    /** Told when the dock came, went or shows another kind of request: the composer's look and placeholder follow. */
    private Runnable onChange = () -> {};

    private int refreshes;

    /**
     * A Looks stuck card (H7): what the loop watch saw ({@code title}), a muted {@code detail}, what Nudge does
     * ({@code nudgeTip}), and the card's three answers.
     */
    record Stuck(String title, String detail, String nudgeTip, Runnable stop, Runnable nudge, Runnable letRun) {}

    /** The chat's Looks stuck card, or null; shown while no request waits. */
    private @Nullable Stuck stuck;
    /** Whether the dock shows {@link #stuck} now. */
    private boolean stuckShown;
    /** Whether {@link #stuck} changed since its card was built. */
    private boolean stuckDirty;
    /** The stuck card's buttons, as built: Nudge, Let it run, Stop. */
    private List<Button> stuckButtons = List.of();

    /**
     * Whether the keyboard is on the dock, as the scene last said. An answer takes away the control that had the
     * focus, and the scene moves its focus only at the next pulse: read now, the focus owner is a control no longer in
     * the dock, so the dock keeps what the scene said before.
     */
    private boolean keyboardIn;

    private final javafx.beans.value.ChangeListener<@Nullable Node> focusFollower =
            (obs, was, now) -> keyboardIn = inside(now);

    AdeDecisionDock(AdeTranscript transcript, AdeTurnCards cards) {
        this.transcript = transcript;
        this.cards = cards;
        getStyleClass().add("ade-dock");
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.dock.name"));
        scroll.getStyleClass().add("ade-dock-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setFocusTraversable(false);
        HBox.setHgrow(scroll, Priority.ALWAYS);
        scroll.setMinWidth(0);
        for (Button b : List.of(previous, next)) {
            b.getStyleClass().addAll("flat", "small", "ade-dock-step");
            b.setFocusTraversable(false); // ↑ and ↓ step from the row; the arrows are for the mouse
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        previous.setOnAction(e -> step(-1));
        next.setOnAction(e -> step(1));
        ControlNames.tip(previous, tr("ade.dock.previous"));
        previous.setAccessibleText(tr("ade.dock.previous"));
        ControlNames.tip(next, tr("ade.dock.next"));
        next.setAccessibleText(tr("ade.dock.next"));
        stepper = new VBox(previous, next);
        stepper.getStyleClass().add("ade-dock-stepper");
        stepper.setAlignment(Pos.CENTER);
        stepper.managedProperty().bind(stepper.visibleProperty());
        stepper.setVisible(false);
        HBox row = new HBox(scroll, stepper);
        row.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(row);
        planTitle.getStyleClass().add("ade-dock-question");
        planTitle.setWrapText(true);
        planMeta.getStyleClass().add("ade-dock-meta");
        planMeta.managedProperty().bind(planMeta.visibleProperty());
        managedProperty().bind(visibleProperty());
        setVisible(false);
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        sceneProperty().addListener((obs, was, now) -> {
            if (was != null) {
                was.focusOwnerProperty().removeListener(focusFollower);
            }
            keyboardIn = false;
            if (now != null) {
                now.focusOwnerProperty().addListener(focusFollower);
                keyboardIn = inside(now.getFocusOwner());
            }
        });
    }

    /** Sets where the keyboard goes when what it was on in the dock went (the composer's field). */
    void setFocusHome(Runnable home) {
        this.focusHome = home;
    }

    /** Sets what runs when the dock came, went or shows another request ({@code null}: nothing). */
    void setOnChange(@Nullable Runnable r) {
        this.onChange = r == null ? () -> {} : r;
    }

    /** Fits the dock to a column {@code height} high: at most {@link #MAX_SHARE} of it, its content scrolling. */
    void fitTo(double height) {
        scroll.setMaxHeight(height > 0 ? Math.floor(height * MAX_SHARE) : Region.USE_COMPUTED_SIZE);
    }

    /** The most the content shows before it scrolls, or below 0 while no column was measured (tests). */
    double maxContentHeight() {
        return scroll.getMaxHeight();
    }

    /** Whether something shows in the dock: a request that waits, or a Looks stuck card. */
    boolean waits() {
        return shown != null || stuckShown;
    }

    /** Whether a request waits in the dock, which blocks the agent: text written in the composer answers it. */
    boolean blocks() {
        return shown != null;
    }

    /** Shows {@code next} as the chat's Looks stuck card while no request waits (null: none). FX thread. */
    void setStuck(@Nullable Stuck next) {
        if (stuck == null && next == null) {
            return;
        }
        stuck = next;
        stuckDirty = true;
        refresh();
    }

    /** The Looks stuck card given, or null (tests). */
    @Nullable
    Stuck stuck() {
        return stuck;
    }

    /** Whether the Looks stuck card shows (tests). */
    boolean stuckShown() {
        return stuckShown;
    }

    /** The Looks stuck card's buttons, Nudge, Let it run and Stop; empty while it does not show (tests). */
    List<Button> stuckButtons() {
        return stuckShown ? stuckButtons : List.of();
    }

    /** What waits, oldest first (tests). */
    List<AdeTranscriptEntry> waiting() {
        return waiting;
    }

    /** The request shown, or null (tests). */
    @Nullable
    AdeTranscriptEntry shown() {
        return shown;
    }

    /** How many times what waits was read again (tests: no refresh on a streamed chunk). */
    int refreshes() {
        return refreshes;
    }

    /**
     * What waits may have changed: the dock reads it again from the transcript. It keeps the request it shows while
     * that one waits, else shows the oldest; it hides when none waits. The keyboard, when it was on the request that
     * went, goes back to the composer: an Enter meant for one request never answers the next.
     */
    void refresh() {
        refreshes++;
        List<AdeTranscriptEntry> now = transcript.waitingDecisions();
        AdeTranscriptEntry was = shown;
        boolean wasStuck = stuckShown;
        boolean hadFocus = focusInside();
        waiting = now;
        AdeTranscriptEntry pick = was != null && now.contains(was) ? was : now.isEmpty() ? null : now.getFirst();
        boolean nowStuck = pick == null && stuck != null; // a request that blocks the agent comes first
        boolean changed = pick != was || nowStuck != wasStuck || (nowStuck && stuckDirty);
        stuckDirty = false;
        shown = pick;
        stuckShown = nowStuck;
        if (changed) {
            showContent();
        }
        showMeta();
        boolean any = pick != null || nowStuck;
        boolean arrives = any && !isVisible();
        setVisible(any);
        if (arrives) {
            AdeMotion.appear(this, true); // a short fade and rise over the composer; reduced motion: at once (P11)
        }
        if (changed) {
            onChange.run();
            if (hadFocus) {
                focusHome.run();
            }
        }
    }

    /** Shows the request {@code delta} places after (or before) the one shown, if there is one. False when none. */
    boolean step(int delta) {
        int at = waiting.indexOf(shown);
        int to = at + delta;
        if (at < 0 || to < 0 || to >= waiting.size()) {
            return false;
        }
        boolean hadFocus = focusInside();
        shown = waiting.get(to);
        showContent();
        showMeta();
        onChange.run();
        if (hadFocus) {
            focusFirst();
        }
        return true;
    }

    /** Shows {@code entry} when it waits (the keyboard's way came to it in the transcript). False when it does not. */
    boolean show(AdeTranscriptEntry entry) {
        int at = waiting.indexOf(entry);
        return at >= 0 && step(at - waiting.indexOf(shown));
    }

    /** Puts the keyboard on the shown request's first control: a question's first option, else its main answer. */
    boolean focusFirst() {
        if (shown instanceof AdeTranscriptEntry.Permission p && p.card != null) {
            AgentPermissionCard card = p.card;
            AgentQuestionForm form = card.questionForm();
            Node first = form != null ? form.firstStop() : null;
            if (first == null && !card.dockButtons().isEmpty()) {
                first = card.dockButtons().getFirst();
            }
            if (first != null) {
                first.requestFocus();
                return true;
            }
            return false;
        }
        if (shown == null && stuckShown && !stuckButtons.isEmpty()) {
            stuckButtons.getFirst().requestFocus(); // Nudge
            return true;
        }
        if (shown != null) {
            for (Node n : cards.planActionsView().getChildrenUnmodifiable()) {
                if (n instanceof ButtonBase b && b.isVisible() && !b.isDisabled()) {
                    b.requestFocus();
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Enter in an empty composer: a permission is allowed once (its main answer); a question or a plan takes the
     * keyboard into the dock, where Enter then answers with what is focused. False when nothing waits or the answer
     * did not count (the grace period).
     */
    boolean pressPrimary() {
        if (shown instanceof AdeTranscriptEntry.Permission p && !p.plan && !p.request.isQuestion()) {
            return p.dockCard(transcript).pressPrimary();
        }
        return (shown != null || stuckShown) && focusFirst();
    }

    /**
     * Rejects what the dock shows with {@code reason}, typed in the composer (P3): a permission is rejected once and the
     * reason goes to the agent as the next prompt; a question is declined and the reason goes as the user's reply; a
     * plan is rejected with the reason as its comment. False when nothing waits or the answer did not count, so the
     * composer keeps the text.
     */
    boolean rejectWithReason(String reason) {
        String said = reason.strip();
        AdeTranscriptEntry at = shown;
        if (at == null || said.isEmpty()) {
            return false;
        }
        if (at instanceof AdeTranscriptEntry.Permission p && !p.plan) {
            AgentPermissionCard card = p.dockCard(transcript);
            p.reason = said; // for its line, which the answer settles at once
            boolean done;
            if (p.request.isQuestion()) {
                done = card.answer("reject_once");
                if (done) {
                    transcript.repliedInsteadOfAnswering(said);
                }
            } else {
                done = card.rejectWithReason(said);
            }
            if (!done) {
                p.reason = null;
            }
            p.showRecord();
            return done;
        }
        return cards.reject(said);
    }

    /** What the composer's placeholder says while the dock shows its request: a catalog key. */
    String placeholderKey() {
        if (shown == null && stuckShown) {
            return "ade.dock.placeholder.stuck";
        }
        if (shown instanceof AdeTranscriptEntry.Permission p && !p.plan) {
            return p.request.isQuestion() ? "ade.dock.placeholder.question" : "ade.dock.placeholder.permission";
        }
        return "ade.dock.placeholder.plan";
    }

    /** The shown request's card, or null for none or a plan (tests). */
    @Nullable
    AgentPermissionCard card() {
        return shown instanceof AdeTranscriptEntry.Permission p && !p.plan ? p.card : null;
    }

    /** The muted line under the question, as shown ("" for none; tests). */
    String metaText() {
        AgentPermissionCard card = card();
        if (card != null) {
            return card.dockMetaText();
        }
        return planMeta.isVisible() ? planMeta.getText() : "";
    }

    /** Whether the small arrows show (tests). */
    boolean stepperShown() {
        return stepper.isVisible();
    }

    private void showContent() {
        AdeTranscriptEntry at = shown;
        pseudoClassStateChanged(PLAN, false);
        if (at == null) {
            Stuck s = stuckShown ? stuck : null;
            scroll.setContent(s == null ? null : stuckCard(s));
            if (s == null) {
                stuckButtons = List.of();
            }
            return;
        }
        if (at instanceof AdeTranscriptEntry.Permission p && !p.plan) {
            scroll.setContent(p.dockCard(transcript));
            return;
        }
        // A plan waiting for approval: its head and the turn cards' plan actions (and their reject comment row).
        pseudoClassStateChanged(PLAN, true);
        Label glyph = new Label("◇");
        glyph.getStyleClass().add("ade-dock-glyph");
        glyph.setMinWidth(Region.USE_PREF_SIZE);
        planTitle.setText(cards.dockPlanTitle());
        VBox texts = UiZoom.spacing(new VBox(planTitle, planMeta), 2);
        texts.setMinWidth(0);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox head = UiZoom.spacing(new HBox(glyph, texts), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-dock-head");
        VBox plan = UiZoom.spacing(new VBox(head, cards.planActionsView(), cards.rejectRowView()), 6);
        plan.getStyleClass().addAll("ade-dock-card", "ade-dock-plan");
        scroll.setContent(plan);
    }

    /** The Looks stuck card (H7): its head, then Nudge, Let it run and Stop. */
    private Node stuckCard(Stuck s) {
        Label glyph = new Label("⟳");
        glyph.getStyleClass().add("ade-dock-glyph");
        glyph.setMinWidth(Region.USE_PREF_SIZE);
        Label title = new Label(s.title());
        title.getStyleClass().add("ade-dock-question");
        title.setWrapText(true);
        Label detail = new Label(s.detail());
        detail.getStyleClass().add("ade-dock-meta");
        detail.setWrapText(true);
        VBox texts = UiZoom.spacing(new VBox(title, detail), 2);
        texts.setMinWidth(0);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox head = UiZoom.spacing(new HBox(glyph, texts), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-dock-head");
        Button nudge = new Button(tr("ade.stuck.nudge"));
        nudge.getStyleClass().addAll("accent", "ade-dock-primary");
        ControlNames.tip(nudge, s.nudgeTip());
        nudge.setAccessibleHelp(s.nudgeTip());
        nudge.setOnAction(e -> s.nudge().run());
        Button letRun = new Button(tr("ade.stuck.letRun"));
        ControlNames.tip(letRun, tr("ade.stuck.letRun.tip"));
        letRun.setAccessibleHelp(tr("ade.stuck.letRun.tip"));
        letRun.setOnAction(e -> s.letRun().run());
        Button stop = new Button(tr("ade.stuck.stop"));
        stop.getStyleClass().add("ade-dock-reject");
        ControlNames.tip(stop, tr("ade.stuck.stop.tip"));
        stop.setAccessibleHelp(tr("ade.stuck.stop.tip"));
        stop.setOnAction(e -> s.stop().run());
        stuckButtons = List.of(nudge, letRun, stop);
        for (Button b : stuckButtons) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        HBox actions = UiZoom.spacing(new HBox(nudge, letRun, stop), 8);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox card = UiZoom.spacing(new VBox(head, actions), 6);
        card.getStyleClass().addAll("ade-dock-card", "ade-dock-stuck");
        card.setAccessibleRole(AccessibleRole.PARENT);
        card.setAccessibleText(s.title());
        return card;
    }

    /**
     * The muted line: an outward action's class, who asks, and "2 of 3 waiting" while more than one waits; the arrows
     * with it.
     */
    private void showMeta() {
        AdeTranscriptEntry at = shown;
        if (at == null) {
            stepper.setVisible(false);
            return;
        }
        List<String> parts = new ArrayList<>();
        if (at instanceof AdeTranscriptEntry.Permission p && !p.plan) {
            String outward = p.dockCard(transcript).outwardNote();
            if (outward != null) {
                parts.add(outward); // an outward action asks in every mode (H5): said first
            }
        }
        String who = transcript.askedBy(at);
        if (who != null) {
            parts.add(tr("ade.dock.subagent", who));
        }
        int index = waiting.indexOf(at);
        if (waiting.size() > 1) {
            parts.add(tr("ade.dock.count", index + 1, waiting.size()));
        }
        String meta = String.join(" · ", parts);
        if (at instanceof AdeTranscriptEntry.Permission p && !p.plan) {
            p.dockCard(transcript).setDockMeta(meta);
        } else {
            planTitle.setText(cards.dockPlanTitle());
            planMeta.setText(meta);
            planMeta.setVisible(!meta.isEmpty());
        }
        stepper.setVisible(waiting.size() > 1);
        previous.setDisable(index <= 0);
        next.setDisable(index >= waiting.size() - 1);
    }

    /**
     * ↑ and ↓ step through what waits while the keyboard is on the dock's row; not in a question's form or a text
     * field, whose keys are their own.
     */
    private void onKey(KeyEvent e) {
        if (e.getCode() != KeyCode.UP && e.getCode() != KeyCode.DOWN) {
            return;
        }
        if (e.isAltDown() || e.isShortcutDown() || e.isShiftDown()) {
            return;
        }
        for (Node n = e.getTarget() instanceof Node t ? t : null; n != null && n != this; n = n.getParent()) {
            if (n instanceof AgentQuestionForm || n instanceof TextInputControl) {
                return;
            }
        }
        if (step(e.getCode() == KeyCode.UP ? -1 : 1) || waiting.size() > 1) {
            e.consume();
        }
    }

    /** Whether the keyboard is on the dock, or was until an answer took its control away (see {@link #keyboardIn}). */
    private boolean focusInside() {
        return keyboardIn || inside(getScene() == null ? null : getScene().getFocusOwner());
    }

    private boolean inside(@Nullable Node focus) {
        for (Node n = focus; n != null; n = n.getParent()) {
            if (n == this) {
                return true;
            }
        }
        return false;
    }
}
