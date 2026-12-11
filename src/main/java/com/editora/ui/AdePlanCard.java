package com.editora.ui;

import java.util.function.Consumer;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.editor.markdown.MathImages;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A plan the agent asked to have approved, as one card in the ADE transcript (docs/ade-transcript.md, "Plan
 * actions"; ADE review 2026-12-10, U2): its head says where it stands ("Plan ready for review", then how it was
 * answered), its body is the plan itself, rendered as Markdown and folded past {@link #FOLD_LINES} lines, and while it
 * waits it holds the plan's actions, which {@link AdeTurnCards} owns and moves into the card of the plan that waits.
 *
 * <p>A plan request (Claude Code's {@code ExitPlanMode}) carries the plan as text, and the card shows it. A turn that
 * ended in plan mode wrote its plan as its reply, right above the card, so the card says so instead of showing it
 * twice. The card stays in the transcript once answered: the approved plan can be read again. FX thread.
 */
final class AdePlanCard extends VBox {

    /** Lines of a plan shown before "Show the whole plan". */
    static final int FOLD_LINES = 20;

    /** Name the plan's Markdown is parsed under, off the FX thread (PERF-01). */
    static final String PARSE_SITE = "AdePlanCard.parse";

    private static final PseudoClass ANSWERED = PseudoClass.getPseudoClass("answered");
    private static final PseudoClass REJECTED = PseudoClass.getPseudoClass("rejected");

    private final Label glyph = new Label("◇");
    private final Label title = new Label();
    private final VBox body = new VBox();
    /** Where the plan's actions go while it waits. */
    private final VBox actions = new VBox();

    private final String text;
    private final @Nullable Consumer<String> onLink;
    private boolean answered;
    private boolean whole;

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
        getChildren().addAll(head, body, actions);
        showBody();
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
        return whole || lines(text) <= FOLD_LINES;
    }

    /** Shows the whole plan, as "Show the whole plan" does. */
    void showWhole() {
        if (!whole) {
            whole = true;
            showBody();
        }
    }

    private void showBody() {
        if (text.isEmpty()) {
            Label above = new Label(tr("ade.planCard.above"));
            above.getStyleClass().add("ade-plan-card-note");
            above.setWrapText(true);
            body.getChildren().setAll(above);
            return;
        }
        boolean folded = !wholeShown();
        String md = folded ? head(text, FOLD_LINES) : text;
        // The text, wrapped, until its render lands: the card has its height from the start.
        Label plain = new Label(md);
        plain.setWrapText(true);
        plain.getStyleClass().add("ade-reply-plain");
        StackPane holder = new StackPane(plain);
        holder.getStyleClass().addAll("agent-message", "ade-plan-card-text");
        StackPane.setAlignment(plain, Pos.TOP_LEFT);
        body.getChildren().setAll(holder);
        if (folded) {
            PressableLabel all = new PressableLabel(this::showWhole);
            all.setText(tr("ade.planCard.showWhole", lines(text)));
            all.setAccessibleText(all.getText());
            all.getStyleClass().addAll("agent-tool-location", "ade-plan-card-whole");
            body.getChildren().add(all);
        }
        boolean math = MathImages.isEnabled();
        OffFx.then(PARSE_SITE, () -> parsed(md, math), answer -> {
            org.commonmark.node.Node doc = answer.value();
            if (doc == null || holder.getChildren().getFirst() != plain) {
                return; // could not parse: the text stays; or shown whole meanwhile
            }
            try {
                Node rendered = MarkdownRenderer.renderDocument(
                        doc, null, onLink, MarkdownRenderer.ImagePolicy.DATA_ONLY, null, false);
                holder.getChildren().setAll(rendered);
                StackPane.setAlignment(rendered, Pos.TOP_LEFT);
            } catch (RuntimeException ex) {
                // the plain text stays
            }
        });
    }

    private static org.commonmark.node.@Nullable Node parsed(String md, boolean math) {
        BlockingSites.enter(PARSE_SITE);
        try {
            return MarkdownRenderer.parseForRender(md, math);
        } catch (RuntimeException ex) {
            return null;
        }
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
