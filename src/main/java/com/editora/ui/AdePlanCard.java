package com.editora.ui;

import java.util.function.Consumer;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A plan the agent asked to have approved, as one card in the ADE transcript (docs/ade-transcript.md, "Plan
 * actions"; ADE review 2026-12-10, U2): its head says where it stands ("Plan ready for review", then how it was
 * answered), its body is the plan itself, rendered as Markdown and folded past {@link #FOLD_LINES} lines. While it
 * waits, the plan's actions, which {@link AdeTurnCards} owns, are in the decision dock over the composer (P3,
 * {@link AdeDecisionDock}): the card stays as the plan to read, amber until it is answered.
 *
 * <p>A plan request (Claude Code's {@code ExitPlanMode}) carries the plan as text, and the card shows it. A turn that
 * ended in plan mode wrote its plan as its reply, right above the card, so the card says so instead of showing it
 * twice. The card stays in the transcript once answered: the approved plan can be read again. FX thread.
 */
final class AdePlanCard extends VBox {

    /** Lines of a plan shown before "Show the whole plan". */
    static final int FOLD_LINES = 20;

    /** Characters of a plan shown before "Show the whole plan", however few its lines. */
    static final int FOLD_CHARS = 6_000;

    private static final PseudoClass ANSWERED = PseudoClass.getPseudoClass("answered");
    private static final PseudoClass REJECTED = PseudoClass.getPseudoClass("rejected");

    private final Label glyph = new Label("◇");
    private final Label title = new Label();
    private final VBox body = new VBox();
    /** Where the plan's actions go while it waits. */
    private final VBox actions = new VBox();

    private String text;
    private final @Nullable Consumer<String> onLink;
    /** A written plan's latest text, shown at most this often while the agent rewrites it ({@link #showText}). */
    static final int REWRITE_MILLIS = 400;

    private @Nullable FxThrottle rewrite;
    private boolean answered;

    /**
     * A card for a plan whose text is {@code text} (Markdown; "" when the plan is the agent's reply above it).
     * {@code waitingTitle} is its head while it waits; {@code onLink} opens a link in the plan.
     */
    AdePlanCard(String text, String waitingTitle, @Nullable Consumer<String> onLink) {
        this.text = text.strip();
        this.onLink = onLink;
        getStyleClass().addAll("ade-box", "ade-plan-card", "ade-plan-needs-you"); // amber: it waits on you
        UiZoom.spacing(this, 6);
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.planCard.name"));

        glyph.getStyleClass().add("ade-box-glyph");
        glyph.setMinWidth(Region.USE_PREF_SIZE);
        title.getStyleClass().add("ade-box-title");
        title.setWrapText(true);
        title.setMinWidth(0);
        title.setText(waitingTitle);
        HBox head = UiZoom.spacing(new HBox(glyph, title), 6);
        head.getStyleClass().add("ade-box-head");
        head.setAlignment(Pos.CENTER_LEFT);

        body.getStyleClass().add("ade-plan-card-body");
        UiZoom.spacing(body, 4);
        actions.getStyleClass().add("ade-plan-card-actions");
        UiZoom.spacing(actions, 4);
        actions.setVisible(false); // the ADE's plan actions wait in the decision dock (P3) unless put here
        actions.setManaged(false);
        getChildren().addAll(head, body, actions);
        showBody();
    }

    /**
     * A card for a plan the agent wrote in Markdown ({@code plan_update}; docs/ade-transcript.md, "Plans an agent
     * writes"): nothing to approve, so not amber; its head says it is the agent's plan, or that the agent took it
     * back ({@code removed}).
     */
    static AdePlanCard written(String text, boolean removed, @Nullable Consumer<String> onLink) {
        AdePlanCard card = new AdePlanCard(text, tr("ade.planCard.written"), onLink);
        card.getStyleClass().remove("ade-plan-needs-you");
        card.getStyleClass().add("ade-plan-written");
        if (removed) {
            card.removed();
        }
        return card;
    }

    /**
     * A written plan rewritten: its text becomes {@code next}, shown at most every {@link #REWRITE_MILLIS} while the
     * agent streams it, the whole plan still shown if it was.
     */
    void showText(String next) {
        String stripped = next.strip();
        if (stripped.equals(text)) {
            return;
        }
        text = stripped;
        FxThrottle t = rewrite;
        if (t == null) {
            t = new FxThrottle(REWRITE_MILLIS, false, this::rewritten);
            rewrite = t;
        }
        t.request();
    }

    private void rewritten() {
        AdeFoldedText f = folded;
        boolean whole = f != null && f.folds() && f.wholeShown();
        showBody();
        if (whole) {
            showWhole();
        }
    }

    /** A written plan the agent took back ({@code plan_removed}): its head says so, the plan stays to be read. */
    void removed() {
        glyph.setText("·");
        title.setText(tr("ade.planCard.removed"));
        pseudoClassStateChanged(ANSWERED, true);
    }

    /** The plan's own text as its card shows it, or "" when it is the reply above. */
    String planText() {
        return text;
    }

    /** The head line (tests, and the transcript's copy). */
    String titleText() {
        return title.getText();
    }

    /** Whether it holds a plan that was answered. */
    boolean answered() {
        return answered;
    }

    /** Puts the plan's actions into the card: {@code nodes} are the ones of the plan that waits. */
    void showActions(Node... nodes) {
        actions.getChildren().setAll(nodes);
        actions.setVisible(true);
        actions.setManaged(true);
    }

    /** The waiting head line changed (the plan's task count). */
    void setWaitingTitle(String text) {
        if (!answered) {
            title.setText(text);
        }
    }

    /**
     * The plan was answered with {@code outcome} (null: it ended unanswered): the actions go, the head says how, and
     * the plan stays to be read again.
     */
    void answered(TranscriptEvent.@Nullable PlanOutcome outcome) {
        answered = true;
        actions.getChildren().clear(); // nothing left to press, by click, Tab or screen reader
        actions.setVisible(false);
        actions.setManaged(false);
        glyph.setText(
                outcome == TranscriptEvent.PlanOutcome.IMPLEMENT || outcome == TranscriptEvent.PlanOutcome.APPROVE
                        ? "✓"
                        : outcome == TranscriptEvent.PlanOutcome.REJECT ? "✗" : "·");
        title.setText(outcomeText(outcome));
        pseudoClassStateChanged(ANSWERED, true);
        pseudoClassStateChanged(REJECTED, outcome == TranscriptEvent.PlanOutcome.REJECT);
    }

    /** What an answered plan's head says. Pure. */
    static String outcomeText(TranscriptEvent.@Nullable PlanOutcome outcome) {
        return outcome == null
                ? tr("ade.planCard.unanswered")
                : switch (outcome) {
                    case IMPLEMENT -> tr("ade.planCard.implementing");
                    case APPROVE -> tr("ade.box.approved");
                    case REJECT -> tr("ade.box.rejected");
                    case LEFT -> tr("ade.planCard.left");
                };
    }

    /** Whether the whole plan shows, not its first {@link #FOLD_LINES} lines (tests). */
    boolean wholeShown() {
        AdeFoldedText f = folded;
        return f == null || f.wholeShown();
    }

    /** Shows the whole plan, as "Show the whole plan" does. */
    void showWhole() {
        AdeFoldedText f = folded;
        if (f != null) {
            f.showWhole();
        }
    }

    /** Folds a long plan again, as "Fold the plan" does (ADE UI/UX review 2026-12-11, C26). */
    void fold() {
        AdeFoldedText f = folded;
        if (f != null) {
            f.fold();
        }
    }

    /** The plan's text as it shows (tests); null for a plan that is the reply above. */
    @Nullable
    AdeFoldedText folded() {
        return folded;
    }

    /** The plan's text, folded past {@link #FOLD_LINES} lines where a block ends; "" says the plan is the reply above. */
    private @Nullable AdeFoldedText folded;

    private void showBody() {
        if (text.isEmpty()) {
            Label above = new Label(tr("ade.planCard.above"));
            above.getStyleClass().add("ade-plan-card-note");
            above.setWrapText(true);
            body.getChildren().setAll(above);
            return;
        }
        AdeFoldedText f = new AdeFoldedText(
                text,
                true,
                FOLD_LINES,
                FOLD_CHARS,
                AdeFoldedText.Words.PLAN,
                onLink,
                "ade-reply-plain",
                "agent-message",
                "ade-plan-card-text");
        folded = f;
        body.getChildren().setAll(f);
    }

    /** Lines in {@code s}. Pure. */
    static int lines(String s) {
        if (s.isEmpty()) {
            return 0;
        }
        int n = 1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    /** The first {@code max} lines of {@code s}. Pure. */
    static String head(String s, int max) {
        int at = -1;
        for (int n = 0; n < max; n++) {
            at = s.indexOf('\n', at + 1);
            if (at < 0) {
                return s;
            }
        }
        return s.substring(0, at);
    }
}
