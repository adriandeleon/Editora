package com.editora.ui;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The card a side session proposed by the agent ({@code propose_session}) shows in its chat's transcript
 * (docs/ade-side-sessions.md, "Proposals"): "Proposed: …", the brief folded under a link, and Start and Dismiss while
 * it is open. It starts nothing by itself: Start is the user's, and starts exactly what New Side Session would, with the
 * brief as its first prompt. Once started, dismissed or gone (expired, or answered in another window) it is one muted
 * line. Kept apart from {@link AdeTranscript}, which only places it. FX thread.
 */
final class AdeProposalCard {

    /** What the card's buttons do, by the proposal's id; and whether it is still open (its chat's record says). */
    interface Actions {
        /** Whether proposal {@code id} is still open: neither started, dismissed nor expired. */
        boolean open(String id);

        /** Starts proposal {@code id} as a side session of its chat. */
        void start(String id);

        /** Dismisses proposal {@code id}. */
        void dismiss(String id);
    }

    /** How a proposal ended, as its folded line says. */
    enum Outcome {
        STARTED,
        DISMISSED,
        CLOSED
    }

    /** How much of the brief shows folded; Show brief shows all. */
    static final int BRIEF_FOLDED = 160;

    private AdeProposalCard() {}

    /** {@code p} as one line: the AI Agent panel's, the card's Copy and its accessible text. Pure. */
    static String line(TranscriptEvent.Proposal p) {
        return tr("ade.proposal.line", p.title());
    }

    /** The folded line of a proposal that ended as {@code outcome}. Pure. */
    static String endedLine(TranscriptEvent.Proposal p, Outcome outcome) {
        return tr("ade.proposal.ended." + outcome.name().toLowerCase(java.util.Locale.ROOT), p.title());
    }

    /** The head of {@code brief}: its first {@link #BRIEF_FOLDED} characters on one line, "…" when cut. Pure. */
    static String foldedBrief(String brief) {
        String one = brief.strip().replaceAll("\\s+", " ");
        return one.length() <= BRIEF_FOLDED
                ? one
                : one.substring(0, BRIEF_FOLDED).stripTrailing() + "…";
    }

    /**
     * The card for {@code p}: open with Start and Dismiss when {@code actions} says so, else the line {@code ended}
     * gives (null: closed). {@code actions} null (a transcript with no window) draws it closed.
     */
    static VBox build(TranscriptEvent.Proposal p, @Nullable Actions actions, @Nullable Outcome ended) {
        VBox card = UiZoom.spacing(new VBox(), 4);
        card.getStyleClass().addAll("ade-side-note", "ade-proposal");
        if (ended != null || actions == null || !actions.open(p.id())) {
            settle(card, p, ended == null ? Outcome.CLOSED : ended);
            return card;
        }
        Actions act = actions;
        Label glyph = new Label("⑂");
        glyph.getStyleClass().add("ade-box-glyph");
        Label title = new Label(tr("ade.proposal.title", p.title()));
        title.getStyleClass().add("ade-box-title");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        Label where = new Label(tr(p.worktree() ? "ade.proposal.inWorktree" : "ade.proposal.inFolder"));
        where.getStyleClass().add("ade-side-note-status");
        HBox head = UiZoom.spacing(new HBox(glyph, title, where), 6);
        head.setAlignment(Pos.CENTER_LEFT);
        Label brief = new Label(foldedBrief(p.brief()));
        brief.setWrapText(true);
        brief.getStyleClass().add("ade-side-note-quote");
        card.getChildren().addAll(head, brief);
        boolean folds = !foldedBrief(p.brief()).equals(p.brief().strip());
        if (folds) {
            Hyperlink more = new Hyperlink(tr("ade.proposal.showBrief"));
            more.getStyleClass().addAll("ade-fold-link", "ade-proposal-more");
            more.setOnAction(e -> {
                boolean whole = brief.getText().equals(p.brief().strip());
                brief.setText(whole ? foldedBrief(p.brief()) : p.brief().strip());
                more.setText(tr(whole ? "ade.proposal.showBrief" : "ade.proposal.foldBrief"));
            });
            card.getChildren().add(more);
        }
        Button start = button("ade.proposal.start", p, () -> act.start(p.id()));
        start.getStyleClass().add("accent");
        Button dismiss = button("ade.proposal.dismiss", p, () -> act.dismiss(p.id()));
        HBox buttons = UiZoom.spacing(new HBox(start, dismiss), 6);
        buttons.getStyleClass().add("ade-side-note-actions");
        card.getChildren().add(buttons);
        card.setAccessibleRole(AccessibleRole.TEXT);
        card.setAccessibleText(line(p) + ", " + foldedBrief(p.brief()));
        return card;
    }

    /** Folds {@code card} to the one muted line of a proposal that ended as {@code outcome}. */
    static void settle(VBox card, TranscriptEvent.Proposal p, Outcome outcome) {
        Label line = new Label(endedLine(p, outcome));
        line.setWrapText(true);
        line.getStyleClass().add("ade-line");
        card.getChildren().setAll(line);
        card.getStyleClass().add("ade-proposal-ended");
        card.setAccessibleRole(AccessibleRole.TEXT);
        card.setAccessibleText(endedLine(p, outcome));
    }

    private static Button button(String key, TranscriptEvent.Proposal p, Runnable run) {
        Button b = new Button(tr(key));
        b.getStyleClass().add("small");
        b.setAccessibleText(tr(key + ".named", p.title()));
        ControlNames.tip(b, tr(key + ".named", p.title()));
        b.setOnAction(e -> run.run());
        return b;
    }
}
