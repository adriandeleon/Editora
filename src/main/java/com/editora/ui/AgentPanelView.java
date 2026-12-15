package com.editora.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;

import static com.editora.i18n.Messages.tr;

/**
 * Shows a {@link TranscriptModel} in an {@link AgentPanel}: each event becomes the panel call that draws it. A
 * permission card answered here settles the request in the model (the first answer from any view wins), and one
 * settled in another view is shown answered here. FX thread.
 */
final class AgentPanelView implements TranscriptView {

    private final AgentPanel panel;
    private final TranscriptModel model;
    /** The cards of the permission requests shown here, by request id, until settled. */
    private final Map<Long, AgentPermissionCard> cards = new HashMap<>();
    /** The turn summaries shown here, by id, for their file rows (which arrive later). */
    private final Map<Long, AgentTurnSummary> summaries = new HashMap<>();

    AgentPanelView(AgentPanel panel, TranscriptModel model) {
        this.panel = panel;
        this.model = model;
    }

    /** The panel it draws in. */
    AgentPanel panel() {
        return panel;
    }

    @Override
    public void apply(TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.UserPrompt p -> {
                panel.appendUserPrompt(p.text(), p.context(), p.at(), p.images());
                if (p.recall()) {
                    panel.rememberPrompt(p.text());
                }
            }
            case TranscriptEvent.AgentText t -> panel.appendChunk(t.text(), t.at());
            case TranscriptEvent.MessageMark m -> {} // where a rewind resumes: the panel has no Rewind
            case TranscriptEvent.Thought t -> panel.appendThought(t.text());
            case TranscriptEvent.ToolCall c -> panel.toolCall(c.call());
            case TranscriptEvent.ToolLine l -> panel.appendToolLine(l.command());
            case TranscriptEvent.Line l -> panel.appendLine(l.text());
            case TranscriptEvent.AutofixResult r -> panel.appendLine(tr("ade.autofix.card.result", r.text()));
            case TranscriptEvent.Paused p -> panel.appendLine(p.logLine());
            // The panel draws no note card (the ADE's, docs/ade-side-sessions.md): a line saying whose turn ended.
            case TranscriptEvent.SideNote n -> panel.appendLine(AdeSideNoteCard.line(n));
            case TranscriptEvent.SideStarted s ->
                panel.appendLine(AdeSideLinkCard.line(s, AdeSideLinkCard.State.UNKNOWN));
            case TranscriptEvent.Failure f -> panel.appendError(f.message(), f.retry());
            case TranscriptEvent.Permission p -> {
                long id = p.id();
                cards.put(id, panel.askPermission(p.request(), answer -> model.settlePermission(id, answer)));
            }
            case TranscriptEvent.PermissionSettled s -> {
                AgentPermissionCard card = cards.remove(s.id());
                if (card != null) {
                    card.settledElsewhere(s.optionId());
                }
            }
            case TranscriptEvent.TurnSummary s -> {
                TranscriptEvent.TurnActions a = s.actions();
                summaries.put(
                        s.id(),
                        panel.appendTurnSummary(s.fileCount(), a.keepAll(), a.review(), a.undo())
                                .withSaveAll(a.saveAll()));
            }
            case TranscriptEvent.TurnFiles f -> {
                AgentTurnSummary summary = summaries.get(f.summaryId());
                if (summary != null) {
                    summary.setFiles(fileChanges(f.files()));
                }
            }
            case TranscriptEvent.Rewound r -> panel.appendLine(r.note()); // the panel has no Rewind (ade-transcript.md)
            // Chapters and proposals are the ADE's cards (docs/ade-transcript.md); the panel shows a line of each.
            case TranscriptEvent.Chapter c -> panel.appendLine(tr("ade.chapter.line", c.title()));
            case TranscriptEvent.Proposal p -> panel.appendLine(tr("ade.proposal.line", p.title()));
            case TranscriptEvent.Compacted c -> panel.appendLine(AdeTranscriptEntry.Compacted.label(c)); // H9
            // The plan card is the ADE's (docs/ade-transcript.md, "Plan actions"); the panel shows the plan as text.
            case TranscriptEvent.PlanWait _ -> {}
            case TranscriptEvent.PlanAnswered _ -> {}
            case TranscriptEvent.PlanText t -> panel.planText(t.planId(), t.markdown(), t.asked());
            case TranscriptEvent.PlanRemoved r -> panel.planRemoved(r.planId());
            // A subagent is a folded card here; its steps are the ADE's (docs/ade-side-sessions.md, D1), never the
            // chat's.
            case TranscriptEvent.Subagent a -> panel.subagent(a.run());
            case TranscriptEvent.SubagentStep a -> panel.subagent(a.run()); // its latest step and counts
            case TranscriptEvent.Cleared c -> {
                cards.clear();
                summaries.clear();
                panel.clearTranscript();
            }
            case TranscriptEvent.Title t -> panel.setSessionTitle(t.title());
            case TranscriptEvent.AgentLabel l -> panel.setAgentLabel(l.name());
            case TranscriptEvent.ModelLabel l -> panel.setModelLabel(l.name());
            case TranscriptEvent.ModeLabel l -> panel.setModeLabel(l.name());
            case TranscriptEvent.Usage u -> panel.setUsage(u.text());
            case TranscriptEvent.ContextUse u -> panel.setContextUse(u.used(), u.size());
            case TranscriptEvent.Plan p -> panel.setPlan(p.entries());
            case TranscriptEvent.Busy b -> panel.setBusy(b.busy());
        }
    }

    /** The model's file rows as the summary bar's. Pure. */
    static List<AgentTurnSummary.FileChange> fileChanges(List<TranscriptEvent.FileChange> files) {
        return files.stream()
                .map(f -> new AgentTurnSummary.FileChange(f.file(), f.created(), f.added(), f.removed()))
                .toList();
    }
}
