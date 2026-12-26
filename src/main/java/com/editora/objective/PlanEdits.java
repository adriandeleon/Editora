package com.editora.objective;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The developer's own changes to a plan (C5): each makes a revision and waits on the plan ({@link Plan#untold}) until
 * the lead is told of it. Until then the lead's list, sent without knowing, undoes none of them ({@link #held}). Pure.
 */
final class PlanEdits {

    private PlanEdits() {}

    /**
     * What a change came to.
     *
     * @param plan the plan after; null when refused or when it changes nothing
     * @param edit the change as kept and logged; null with no plan
     * @param refusal why it was refused, an {@code ade.objective.refused.<key>} string; empty for none
     */
    record Outcome(@Nullable Plan plan, @Nullable PlanEdit edit, String refusal) {}

    private static final Outcome NOTHING = new Outcome(null, null, "");

    private static Outcome refused(String reason) {
        return new Outcome(null, null, reason);
    }

    /** {@code command} on {@code objective}'s plan at {@code now}. */
    static Outcome apply(Objective objective, ObjectiveCommand.EditPlan command, long now) {
        Plan plan = objective.plan();
        if (command.kind() == PlanEdit.Kind.INSERT) {
            return insert(plan, command.stepId(), command.value(), now);
        }
        PlanStep step = plan.step(command.stepId()).filter(s -> !s.dropped()).orElse(null);
        if (step == null) {
            return refused("unknownStep");
        }
        boolean done = step.status() == PlanStep.Status.DONE;
        return switch (command.kind()) {
            case INSERT -> NOTHING; // above
            case MOVE -> move(plan, step, "up".equals(command.value()), now);
            case RETRY -> {
                if (!done) {
                    yield refused("stepNotDone");
                }
                yield kept(
                        plan,
                        replaced(plan.steps(), step.withStatus(PlanStep.Status.PENDING, now)),
                        PlanEdit.Kind.RETRY,
                        step.id(),
                        "",
                        now);
            }
            case CANCEL -> done ? refused("stepDone") : cancel(plan, step, now);
            case REASSIGN -> reassign(objective, plan, step, command.value(), "", now);
        };
    }

    /** Step {@code step} of {@code plan} given to run {@code run}, empty for the lead, by {@code by} (C8). */
    static Outcome reassign(Objective objective, Plan plan, PlanStep step, String run, String by, long now) {
        if (!run.isEmpty() && objective.role(run).isEmpty()) {
            return refused("unknownRole");
        }
        if (step.status() == PlanStep.Status.DONE) {
            return refused("stepDone");
        }
        return run.equals(step.owner())
                ? NOTHING
                : kept(
                        plan,
                        replaced(plan.steps(), step.withOwner(run)),
                        PlanEdit.Kind.REASSIGN,
                        step.id(),
                        run,
                        by,
                        now);
    }

    /** A step added after {@code afterId}, first for an empty one; it waits for that step in a plan whose steps wait. */
    private static Outcome insert(Plan plan, String afterId, String text, long now) {
        if (text.isBlank()) {
            return refused("blankStep");
        }
        List<PlanStep> live = plan.live();
        if (live.size() >= Plan.MAX_LIVE) {
            return refused("tooManySteps");
        }
        if (!afterId.isEmpty() && live.stream().noneMatch(s -> s.id().equals(afterId))) {
            return refused("unknownStep");
        }
        int next = plan.next() + 1;
        List<String> waits = !afterId.isEmpty() && PlanGraph.worthwhile(plan) ? List.of(afterId) : List.of();
        PlanStep made = new PlanStep(
                        "s" + next,
                        text,
                        PlanStep.Status.PENDING,
                        "",
                        waits,
                        "",
                        false,
                        now,
                        "",
                        PlanStep.Mark.ADDED,
                        null)
                .withStage(plan.step(afterId).map(PlanStep::stage).orElse(0)); // C9: beside the step it follows
        List<PlanStep> steps = new ArrayList<>(plan.steps());
        steps.add(afterId.isEmpty() ? 0 : place(steps, afterId) + 1, made);
        steps.stream()
                .filter(PlanStep::dropped)
                .limit(Math.max(0, steps.size() - Plan.MAX_KEPT))
                .toList()
                .forEach(steps::remove);
        Plan grown = new Plan(
                plan.revision(),
                plan.exists() ? plan.source() : Plan.Source.AGENT_LIST, // its lead's list is matched to it after
                steps,
                next,
                plan.change(),
                plan.untold());
        return kept(grown, steps, PlanEdit.Kind.INSERT, made.id(), afterId, now);
    }

    /** One place up or down among the live steps; never ahead of a step it waits for. */
    private static Outcome move(Plan plan, PlanStep step, boolean up, long now) {
        List<PlanStep> live = new ArrayList<>(plan.live());
        int at = live.indexOf(step);
        int to = up ? at - 1 : at + 1;
        if (to < 0 || to >= live.size()) {
            return NOTHING;
        }
        if (!canSwap(live, Math.min(at, to))) {
            return refused("stepWaits");
        }
        live.remove(at);
        live.add(to, step);
        plan.steps().stream().filter(PlanStep::dropped).forEach(live::add);
        return kept(
                plan,
                live,
                PlanEdit.Kind.MOVE,
                step.id(),
                to == 0 ? "" : live.get(to - 1).id(),
                now);
    }

    /** Whether the live steps at {@code at} and after it may change places: the second does not wait for the first. */
    static boolean canSwap(List<PlanStep> live, int at) {
        return at >= 0
                && at + 1 < live.size()
                && !live.get(at + 1).dependsOn().contains(live.get(at).id());
    }

    /** {@code step} cancelled: the steps that waited for it wait for those it waited for. */
    private static Outcome cancel(Plan plan, PlanStep step, long now) {
        List<PlanStep> steps = new ArrayList<>();
        for (PlanStep s : plan.steps()) {
            if (s.id().equals(step.id())) {
                continue;
            }
            if (s.dependsOn().contains(step.id())) {
                Set<String> waits = new java.util.LinkedHashSet<>();
                for (String d : s.dependsOn()) {
                    if (d.equals(step.id())) {
                        waits.addAll(step.dependsOn());
                    } else {
                        waits.add(d);
                    }
                }
                waits.remove(s.id());
                steps.add(s.withDependsOn(List.copyOf(waits)));
            } else {
                steps.add(s);
            }
        }
        steps.add(step.cancel(now));
        return kept(plan, steps, PlanEdit.Kind.CANCEL, step.id(), "", now);
    }

    /** {@code plan} with {@code steps}, revised by the developer, the change waiting to be told. */
    private static Outcome kept(
            Plan plan, List<PlanStep> steps, PlanEdit.Kind kind, String stepId, String value, long now) {
        return kept(plan, steps, kind, stepId, value, "", now);
    }

    private static Outcome kept(
            Plan plan, List<PlanStep> steps, PlanEdit.Kind kind, String stepId, String value, String by, long now) {
        int revision = plan.revision() + 1;
        PlanEdit edit = new PlanEdit(revision, kind, stepId, value, by);
        boolean neverTold = plan.untold().stream()
                .anyMatch(e -> e.kind() == PlanEdit.Kind.INSERT && e.stepId().equals(stepId));
        List<PlanEdit> untold = new ArrayList<>();
        for (PlanEdit e : plan.untold()) {
            boolean same = e.stepId().equals(stepId) && (e.kind() == kind || kind == PlanEdit.Kind.CANCEL);
            if (!same) { // the last word on a step is the one told
                untold.add(e);
            }
        }
        if (!(kind == PlanEdit.Kind.CANCEL && neverTold)) { // a step the lead never heard of needs no cancelling
            untold.add(edit);
        }
        Plan.Change change = new Plan.Change(
                revision,
                kind == PlanEdit.Kind.INSERT ? 1 : 0,
                kind == PlanEdit.Kind.CANCEL ? 1 : 0,
                0,
                false,
                now,
                by.isEmpty());
        return new Outcome(new Plan(revision, plan.source(), steps, plan.next(), change, untold), edit, "");
    }

    /**
     * {@code plan} with {@code steps} done as they were (C10: the files that did them are back), each with the files it
     * was done with; the lead hears no more that they are to be done again.
     */
    static Plan doneAgain(Plan plan, java.util.Map<String, PlanStep.Checkpoint> steps, long now) {
        java.util.Set<String> done = steps.keySet();
        if (done.isEmpty()) {
            return plan;
        }
        return new Plan(
                plan.revision() + 1,
                plan.source(),
                plan.steps().stream()
                        .map(s -> done.contains(s.id())
                                ? s.withStatus(PlanStep.Status.DONE, now).withCheckpoint(steps.get(s.id()))
                                : s)
                        .toList(),
                plan.next(),
                new Plan.Change(plan.revision() + 1, 0, 0, 0, false, now, true),
                plan.untold().stream()
                        .filter(e -> e.kind() != PlanEdit.Kind.RETRY || !done.contains(e.stepId()))
                        .toList());
    }

    static List<PlanStep> replaced(List<PlanStep> steps, PlanStep with) {
        return steps.stream().map(s -> s.id().equals(with.id()) ? with : s).toList();
    }

    private static int place(List<PlanStep> steps, String id) {
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * {@code after}, what the lead's list made of {@code before}, with the developer's untold changes held: a step to
     * be done again stays not done, and steps moved keep the plan's order, a new one after the step it was sent after.
     * The steps added and cancelled are held by {@link PlanMatcher} until the lead lists them, told or not.
     */
    static List<PlanStep> held(Plan before, List<PlanStep> after) {
        Set<String> again = new HashSet<>();
        boolean moved = false;
        for (PlanEdit e : before.untold()) {
            if (e.kind() == PlanEdit.Kind.RETRY) {
                again.add(e.stepId());
            }
            moved |= e.kind() == PlanEdit.Kind.MOVE;
        }
        List<PlanStep> out = new ArrayList<>();
        for (PlanStep s : after) {
            PlanStep was = before.step(s.id()).orElse(null);
            boolean hold = was != null
                    && again.contains(s.id())
                    && s.status() == PlanStep.Status.DONE
                    && was.status() != PlanStep.Status.DONE;
            out.add(hold ? s.withStatus(Objects.requireNonNull(was).status(), was.changedAt()) : s);
        }
        return moved ? inOrderOf(before, out) : out;
    }

    private static List<PlanStep> inOrderOf(Plan before, List<PlanStep> after) {
        List<PlanStep> out = new ArrayList<>();
        for (PlanStep old : before.live()) {
            after.stream()
                    .filter(s -> !s.dropped() && s.id().equals(old.id()))
                    .findFirst()
                    .ifPresent(out::add);
        }
        String previous = "";
        for (PlanStep s : after) {
            if (s.dropped()) {
                continue;
            }
            if (out.stream().noneMatch(o -> o.id().equals(s.id()))) {
                out.add(place(out, previous) + 1, s);
            }
            previous = s.id();
        }
        after.stream().filter(PlanStep::dropped).forEach(out::add);
        return out;
    }
}
