package com.editora.ui;

import java.util.List;

import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.session.TurnEvidence;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The turn footer's evidence chip (H6, docs/ade-sessions.md, "Turn evidence"): Checked, Checks failed or Not verified,
 * from {@link TurnEvidence}, in the accent when the agent's reply claims a success the evidence does not show, and the
 * message the recap's Ask the Agent to verify drafts. Worked out once, as a turn ends; FX thread for the chip.
 */
final class AdeTurnEvidence {

    /** The reply claims success the evidence does not show. */
    static final PseudoClass CLAIMED = PseudoClass.getPseudoClass("claimed");

    private AdeTurnEvidence() {}

    /** The evidence of a turn whose work holds {@code members} and whose last reply is {@code reply}; null: no chip. */
    static TurnEvidence.@Nullable Verdict of(List<AdeTranscriptEntry> members, String reply) {
        List<AcpJson.ToolCall> calls = new java.util.ArrayList<>(members.size());
        for (AdeTranscriptEntry m : members) {
            if (m instanceof AdeTranscriptEntry.Tool t && t.state != null) {
                calls.add(t.state);
            }
        }
        return TurnEvidence.of(calls, reply);
    }

    /**
     * The evidence of the newest turn of {@code entries} (a transcript's, oldest first; {@link
     * com.editora.session.TranscriptModel#entries}): its calls after its prompt, against {@code reply}, its last reply.
     * Null when it shows no chip, or has no prompt kept. Walks back from the end, once per finished turn (H12).
     */
    static TurnEvidence.@Nullable Verdict latest(
            List<com.editora.session.TranscriptEvent> entries, @Nullable String reply) {
        List<AcpJson.ToolCall> calls = new java.util.ArrayList<>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            com.editora.session.TranscriptEvent e = entries.get(i);
            if (e instanceof com.editora.session.TranscriptEvent.UserPrompt p && !p.duringTurn()) {
                java.util.Collections.reverse(calls);
                return calls.isEmpty() ? null : TurnEvidence.of(calls, reply == null ? "" : reply);
            }
            if (e instanceof com.editora.session.TranscriptEvent.ToolCall t) {
                calls.add(t.call());
            }
        }
        return null;
    }

    /** The chip's words: "Checked", "Checks failed" or "Not verified". */
    static String text(TurnEvidence.Verdict v) {
        return switch (v.chip()) {
            case CHECKED -> tr("ade.evidence.checked");
            case FAILED -> tr("ade.evidence.failed");
            case NOT_VERIFIED -> tr("ade.evidence.unverified");
        };
    }

    /** The chip's glyph, so the state is never colour alone (ACC-05). */
    static String glyph(TurnEvidence.Verdict v) {
        return switch (v.chip()) {
            case CHECKED -> "✓";
            case FAILED -> "✗";
            case NOT_VERIFIED -> "○";
        };
    }

    /** What the chip's tooltip and accessible help say: what it rests on, and the claim it does not bear out. */
    static String help(TurnEvidence.Verdict v) {
        String check = v.check();
        String base = switch (v.chip()) {
            case CHECKED -> tr("ade.evidence.checked.tip", check == null ? "" : check);
            case FAILED -> tr("ade.evidence.failed.tip", check == null ? "" : check);
            case NOT_VERIFIED -> tr("ade.evidence.unverified.tip");
        };
        return v.attention() ? base + " " + tr("ade.evidence.claimed.tip") : base;
    }

    /** The chip: its glyph and words, styled by its state, the accent when {@link TurnEvidence.Verdict#attention}. */
    static Label chip(TurnEvidence.Verdict v) {
        Label chip = new Label(glyph(v) + " " + text(v));
        chip.getStyleClass()
                .addAll(
                        "ade-evidence-chip",
                        switch (v.chip()) {
                            case CHECKED -> "ade-evidence-passed";
                            case FAILED -> "ade-evidence-failed";
                            case NOT_VERIFIED -> "ade-evidence-unverified";
                        });
        chip.pseudoClassStateChanged(CLAIMED, v.attention());
        chip.setMinWidth(Region.USE_PREF_SIZE);
        chip.setAccessibleText(tr("ade.evidence.accessible", text(v)));
        String help = help(v);
        chip.setAccessibleHelp(help);
        ControlNames.tip(chip, help);
        return chip;
    }

    /** The message Ask the Agent to verify puts in the composer, unsent: run the checks, or look at the failed one. */
    static String draft(TurnEvidence.Verdict v) {
        String check = v.check();
        return v.chip() == TurnEvidence.Chip.FAILED && check != null
                ? tr("ade.evidence.verifyFailedPrompt", check)
                : tr("ade.evidence.verifyPrompt");
    }
}
