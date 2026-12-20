package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.objective.Attempts;
import com.editora.objective.ConflictRadar;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveBrief;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveTransitions;
import com.editora.objective.Timeline;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What ties objectives and their agents together (C13, docs/design/ade/objectives.md): the files two of them both touch
 * ({@link ConflictRadar}), an objective handed to another agent or model, another attempt at one, the attempts compared
 * and one of them kept, and the lead asked to explain a change. Every agent turn is a visible session's of the
 * objective's, counted against its budget. FX thread.
 */
final class AdeCoordination {

    /** Where its git work runs (tests replace it). */
    static final String SITE = "AdeCoordination.git";

    private final AdeObjectives objectives;
    private final AdeObjectives.Host host;
    private final AdeTimelineTrees trees;

    /** The open objectives {@link #radar} was read from, to read it again only when one changed. */
    private List<Objective> radarOf = List.of();

    private Map<String, List<ConflictRadar.Overlap>> radar = Map.of();

    /** What each run was told it shares: the run, the other objective and the file. Told again after a restart. */
    private final Set<String> told = new HashSet<>();

    AdeCoordination(AdeObjectives objectives, AdeObjectives.Host host) {
        this.objectives = objectives;
        this.host = host;
        this.trees = new AdeTimelineTrees(host.git());
    }

    private @Nullable Path folder(String run) {
        return run.isEmpty() ? null : host.record(run).map(AdeChat::folderOf).orElse(null);
    }

    private static AcpAgentRegistry.AgentDef agentOf(SessionRecord r) {
        return AcpAgentRegistry.from(r.agentId());
    }

    // --- Conflict Radar -----------------------------------------------------------------------------------------

    /** What {@code o} shares with other open objectives, or two of its runs with each other: the surest first. */
    List<ConflictRadar.Overlap> overlaps(Objective o) {
        List<Objective> open = objectives.openObjectives();
        if (!open.equals(radarOf)) {
            radarOf = open;
            radar = ConflictRadar.of(open, run -> {
                Path at = folder(run);
                return at == null ? "" : AdeEvidenceRecorder.key(at);
            });
        }
        return radar.getOrDefault(o.id(), List.of());
    }

    /**
     * What run {@code run} of {@code o} hears with its next prompt: the files it or its objective changed that another
     * open objective changed too, each once; null for nothing new.
     */
    @Nullable
    String noteFor(Objective o, String run) {
        List<String> said = new ArrayList<>();
        for (ConflictRadar.Overlap overlap : overlaps(o)) {
            Objective other = overlap.within() ? null : objectives.find(overlap.objectiveId());
            if (other == null || overlap.kind() != ConflictRadar.Kind.CHANGED) {
                continue;
            }
            List<String> fresh = overlap.files().stream()
                    .filter(f -> told.add(run + "\n" + other.id() + "\n" + f))
                    .toList();
            if (!fresh.isEmpty()) {
                said.add(ObjectiveBrief.shared(other.outcome(), fresh, overlap.sameFolder(), host.redact()));
            }
        }
        return said.isEmpty() ? null : String.join("\n\n", said);
    }

    /** What {@code o} shares, a line for each other piece of work: what meets, and how many files. */
    Map<ConflictRadar.Overlap, String> lines(Objective o) {
        Map<ConflictRadar.Overlap, String> out = new LinkedHashMap<>();
        for (ConflictRadar.Overlap overlap : overlaps(o)) {
            String names = AdeWaysBack.named(overlap.files());
            String text;
            if (overlap.within()) {
                text = tr(
                        "ade.radar.runs",
                        AdeObjectivePlan.ownerText(o, overlap.runId()),
                        AdeObjectivePlan.ownerText(o, overlap.withRun()),
                        names);
            } else {
                Objective other = objectives.find(overlap.objectiveId());
                String outcome =
                        other == null ? overlap.objectiveId() : AdeMissionControl.shortQuestion(other.outcome());
                text = tr(
                        overlap.kind() == ConflictRadar.Kind.PLANNED
                                ? "ade.radar.planned"
                                : overlap.sameFolder() ? "ade.radar.sameFolder" : "ade.radar.changed",
                        outcome,
                        names);
            }
            out.put(overlap, text);
        }
        return out;
    }

    // --- agents -------------------------------------------------------------------------------------------------

    /**
     * An agent and model to hand {@code o} to or to try it with: what its menu row says.
     *
     * @param same whether it is the lead's own agent and model
     */
    record Choice(AcpAgentRegistry.AgentDef agent, @Nullable String model, String name, boolean same) {}

    /** The lead's agent as it is, its other models, then the other agents; none while the lead is not known. */
    List<Choice> choices(Objective o) {
        SessionRecord lead = objectives.record(ObjectiveAttention.leadRun(o));
        if (lead == null) {
            return List.of();
        }
        List<Choice> out = new ArrayList<>();
        AcpAgentRegistry.AgentDef own = agentOf(lead);
        String model = lead.model();
        List<AcpJson.ModelInfo> offered = host.models(lead.id());
        out.add(new Choice(own, model, tr("ade.handOff.same", own.displayName()), true));
        for (AcpJson.ModelInfo m : offered) {
            if (!m.modelId().equals(model)) {
                out.add(new Choice(own, m.modelId(), tr("ade.handOff.model", own.displayName(), m.name()), false));
            }
        }
        List<String> found = host.agentsFound();
        for (AcpAgentRegistry.AgentDef a : AcpAgentRegistry.all()) {
            if (a != own) {
                boolean missing = found != null && !a.inProcess() && !found.contains(a.displayName());
                out.add(new Choice(
                        a, null, missing ? tr("ade.start.agentNotFound", a.displayName()) : a.displayName(), false));
            }
        }
        return out;
    }

    // --- hand off -----------------------------------------------------------------------------------------------

    /** Why {@code o} cannot be handed to another agent now, as a message key; null when it can. */
    @Nullable
    String handOffUnavailable(Objective o) {
        if (o.state().terminal()) {
            return "ade.objective.refused.ended";
        }
        if (o.handover().on()) {
            return "ade.takeOver.first";
        }
        if (ObjectiveTransitions.busy(o) || !objectives.runningTurns(o).isEmpty()) {
            return "ade.handOff.busy";
        }
        if (o.state() == ObjectiveState.DRAFT || o.state() == ObjectiveState.INTEGRATING) {
            return "ade.objective.refused.notNow";
        }
        if (o.budget().overrun() != null) {
            return "ade.objective.resume.budget";
        }
        return folder(ObjectiveAttention.leadRun(o)) == null ? "ade.timeline.why.noFolder" : null;
    }

    /**
     * Hands {@code o} to {@code agent} with {@code model} (null: its own): a new session in the folder its lead works
     * in leads it from now, begun with the brief and what Editora kept of the work. The session before it stays, its
     * roles report to the new one.
     */
    void handOff(Objective o, AcpAgentRegistry.AgentDef agent, @Nullable String model) {
        String why = handOffUnavailable(o);
        String lead = ObjectiveAttention.leadRun(o);
        if (why != null) {
            host.echo().error(tr(why));
            return;
        }
        if (!handing.add(o.id())) {
            return; // pressed twice: the first is reading what the lead said last
        }
        host.lastReply(lead, last -> {
            handing.remove(o.id());
            handOff(now(o), agent, model, last);
        });
    }

    /** The objectives being handed off, by id. */
    private final Set<String> handing = new HashSet<>();

    private void handOff(Objective o, AcpAgentRegistry.AgentDef agent, @Nullable String model, String last) {
        String why = handOffUnavailable(o);
        SessionRecord lead = objectives.record(ObjectiveAttention.leadRun(o));
        if (why != null || lead == null) {
            host.echo().error(tr(why == null ? "ade.objective.role.noLead" : why));
            return;
        }
        boolean same = agent == agentOf(lead);
        String tree = lead.worktreeFolder();
        String branch = lead.branch();
        AdeWorktrees.Made there = tree == null || tree.isBlank()
                ? null
                : new AdeWorktrees.Made(
                        Path.of(tree),
                        Path.of(tree),
                        branch == null ? "" : branch,
                        lead.baseBranch() == null ? "" : lead.baseBranch(),
                        0);
        AdeNewSessionDialog.Request request = new AdeNewSessionDialog.Request(
                lead.projectFolder().isBlank() ? AdeChat.folderOf(lead) : Path.of(lead.projectFolder()),
                agent,
                "",
                false,
                "",
                lead.baseTyped() && lead.baseBranch() != null ? lead.baseBranch() : "",
                model,
                same ? lead.mode() : null, // another agent has modes of its own
                lead.extraFolders().stream().map(Path::of).toList(),
                (String) null);
        boolean plans = o.policy().autonomy() == ObjectivePolicy.Autonomy.PLAN_ONLY
                || o.policy().autonomy() != ObjectivePolicy.Autonomy.AUTONOMOUS
                        && !o.plan().exists()
                        && !o.review().exists(); // nothing done yet: it plans first, as the first lead did
        SessionRecord next = host.handOff(request, there, tr("ade.handOff.title", o.outcome()), plans);
        if (next == null) {
            host.echo().error(tr("ade.handOff.failed"));
            return;
        }
        String from = agentOf(lead).displayName();
        String prompt = ObjectiveBrief.handedOff(o, from, last, host.redact());
        host.line(next.id(), tr("ade.handOff.from", from));
        objectives.handedTo(o, next, () -> {
            host.line(lead.id(), tr("ade.handOff.to", agent.displayName()));
            host.adopt(o.roles().stream().map(r -> r.runId()).toList(), next.id());
            host.echo().say(tr("ade.handOff.done", agent.displayName()));
        });
        if (!host.prompt(next.id(), prompt)) {
            host.echo().error(tr("ade.objective.review.notSent"));
        }
    }

    // --- attempts -----------------------------------------------------------------------------------------------

    /** The attempts at {@code o}'s objective, the first made first; itself alone when there is no other. */
    List<Objective> attempts(Objective o) {
        return Attempts.of(o, objectives.every());
    }

    /** {@code o} among {@code attempts}, in words: the number it was made as. */
    static String attemptName(List<Objective> attempts, Objective o) {
        for (int i = 0; i < attempts.size(); i++) {
            if (attempts.get(i).id().equals(o.id())) {
                return tr("ade.attempt.name", i + 1);
            }
        }
        return tr("ade.attempt.name", attempts.size() + 1);
    }

    /** Why {@code o} cannot be tried another way now, as a message key; null when it can. */
    @Nullable
    String attemptUnavailable(Objective o) {
        if (o.state() == ObjectiveState.DRAFT) {
            return "ade.objective.refused.notNow";
        }
        if (Timeline.point(o, Timeline.START).isEmpty()) {
            return "ade.attempt.why.noBase";
        }
        return objectives.timeline().forkUnavailable(o);
    }

    /**
     * Starts another attempt at {@code o} by {@code agent} with {@code model} (null: its own): an objective of its own,
     * the same contract, in a worktree with the files from before {@code o}'s first turn. It is sent to work at once.
     */
    void attempt(Objective o, AcpAgentRegistry.AgentDef agent, @Nullable String model) {
        String why = attemptUnavailable(o);
        Timeline.Point start = Timeline.point(o, Timeline.START).orElse(null);
        if (why != null || start == null) {
            host.echo().error(tr(why == null ? "ade.attempt.why.noBase" : why));
            return;
        }
        int number = attempts(o).size() + 1;
        host.fork(
                ObjectiveAttention.leadRun(o),
                new AdeChatLifecycle.Fork(
                        0,
                        start.tree(),
                        tr("ade.attempt.title", number, o.outcome()),
                        tr("ade.attempt.line", number, agent.displayName()),
                        made -> objectives.forked(now(o), start, made),
                        new AdeChatLifecycle.With(agent, model),
                        ObjectiveBrief.ATTEMPT));
    }

    private Objective now(Objective o) {
        Objective found = objectives.find(o.id());
        return found == null ? o : found;
    }

    /** Shows in the Diff pane how {@code shown}'s files now differ from {@code other}'s, another attempt's. */
    void compare(Objective shown, Objective other) {
        Path here = folder(ObjectiveAttention.leadRun(shown));
        Path there = folder(ObjectiveAttention.leadRun(other));
        if (here == null || there == null) {
            host.echo().error(tr("ade.timeline.why.noFolder"));
            return;
        }
        List<Objective> all = attempts(shown);
        String label = tr("ade.timeline.diff", attemptName(all, other), attemptName(all, shown));
        OffFx.then(SITE, () -> trees.now(there), answer -> {
            String tree = answer.value();
            if (tree == null) {
                host.echo().error(tr("ade.attempt.compareFailed", attemptName(all, other)));
                return;
            }
            host.showComparison(here, tree, "", label); // one repository: its worktrees read each other's trees
        });
    }

    /** Why {@code o} cannot be the attempt kept now, as a message key; null when it can. */
    @Nullable
    String keepUnavailable(Objective o) {
        if (o.state() == ObjectiveState.CANCELLED || o.state() == ObjectiveState.FAILED) {
            return "ade.objective.refused.ended";
        }
        List<Objective> others = Attempts.givenUpFor(o, objectives.every());
        if (others.isEmpty()) {
            return "ade.attempt.keep.alone";
        }
        return others.stream()
                        .anyMatch(x -> ObjectiveTransitions.busy(x)
                                || x.handover().on()
                                || !objectives.runningTurns(x).isEmpty())
                ? "ade.attempt.keep.busy"
                : null;
    }

    /**
     * Keeps attempt {@code o}: the others still open are cancelled, after asking. Their sessions, branches and worktrees
     * stay, to be archived as any; {@code o} is accepted as ever.
     */
    void keep(Objective o) {
        String why = keepUnavailable(o);
        if (why != null) {
            host.echo().error(tr(why));
            return;
        }
        List<Objective> all = attempts(o);
        List<Objective> others = Attempts.givenUpFor(o, objectives.every());
        String names =
                String.join(", ", others.stream().map(x -> attemptName(all, x)).toList());
        if (!Confirm.ask(
                host.window(),
                tr("ade.attempt.keep.title"),
                tr("ade.attempt.keep.message", attemptName(all, o), names),
                tr("ade.attempt.keep"))) {
            return;
        }
        String late = keepUnavailable(now(o)); // one may have gone to work while the question was up
        if (late != null) {
            host.echo().error(tr(late));
            return;
        }
        Set<String> left = new HashSet<>(others.stream().map(Objective::id).toList());
        for (Objective x : others) {
            objectives.change(
                    x,
                    new ObjectiveCommand.Cancel(true),
                    result -> {
                        objectives.said(result);
                        if (result instanceof ObjectiveTransitions.Changed) {
                            left.remove(x.id());
                        }
                        if (left.isEmpty()) {
                            host.echo().say(tr("ade.attempt.kept", attemptName(all, o)));
                        }
                    },
                    () -> {});
        }
    }

    // --- Explain This Change -------------------------------------------------------------------------------------

    /** Why {@code o}'s lead cannot be asked now, in words; null when it can. */
    @Nullable
    String explainUnavailable(Objective o) {
        if (o.state().terminal()) {
            return tr("ade.objective.refused.ended");
        }
        String lead = ObjectiveAttention.leadRun(o);
        return lead.isEmpty() ? tr("ade.mission.noRun", o.outcome()) : objectives.holds(lead);
    }

    /** Asks {@code o}'s lead to explain {@code what}, {@code files} each with its lines: its next prompt. */
    void explain(Objective o, String what, List<String> files) {
        String why = explainUnavailable(o);
        if (why != null) {
            host.echo().error(why);
            return;
        }
        if (host.prompt(ObjectiveAttention.leadRun(o), ObjectiveBrief.explain(what, files))) {
            host.echo().say(tr("ade.explain.sent"));
        } else {
            host.echo().error(tr("ade.objective.review.notSent"));
        }
    }
}
