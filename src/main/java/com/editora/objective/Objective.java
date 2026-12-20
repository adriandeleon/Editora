package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * One objective: a durable contract above the chats that work on it (docs/design/ade/gap-analysis.md §7). Immutable;
 * {@link ObjectiveTransitions} makes each change, so that every state it reaches went through the table.
 *
 * @param id letters, digits, {@code .}, {@code _} and {@code -}, as a chat's id: it names the objective's event log
 * @param projectFolder the project it belongs to, as the session catalog writes folders
 * @param outcome what the developer wants, in their words
 * @param constraints what the agent must not do, in the developer's words; empty for none
 * @param criteria the acceptance criteria, in the developer's order; ids unique
 * @param policy how it may run
 * @param state where it is in its life
 * @param stateReason why it is there, as a short key ({@link Reasons}); null when the state says it all
 * @param runIds the chats working on it, oldest first, no duplicates
 * @param decisions the decisions its agents put to the developer, oldest first, ids unique (O3)
 * @param evidence the checks that ran for it, oldest first, ids unique, at most {@link #MAX_EVIDENCE} (O4)
 * @param base the files before its first turn, kept as a Git tree: the code a test should fail on (O5); {@link
 *     WorkspaceRevision#UNKNOWN} until that turn began, or where no checkpoint was taken
 * @param plan its agent's plan, as steps with ids that last (O6); {@link Plan#NONE} until it sends one
 * @param review the turns that changed its files and what the developer said of their groups (O8); {@link
 *     ObjectiveReview#NONE} until a turn changes a file
 * @param recipe the workflow recipe it was started with, its stages, the criteria made for them and the stage it is in
 *     (O9), and the project's policies and agent file that hold it (C9); {@link RecipeUse#NONE} for none
 * @param roles the runs that work on it beside its lead, each a side session of the lead's chat, oldest first (O10)
 * @param budget what its runs may spend and have spent (O10); {@link Budget#NONE} for no limit
 * @param suggested acceptance criteria its lead's agent suggested, waiting for the developer to add or drop each (C3);
 *     stripped, none blank, none twice, at most {@link #MAX_SUGGESTED}
 * @param artifacts what its runs made that is kept beside its changes, its roles' reports, oldest first, ids unique, at
 *     most {@link Artifact#MAX} (C8)
 * @param history the times its files were put back, and what it is a fork of (C10); {@link ObjectiveHistory#NONE} for
 *     neither
 * @param context the files pinned for its runs, and those left out (C11); {@link ObjectiveContext#NONE} for none
 * @param handover who has its files, its agents or the developer who took them over (C12); {@link Handover#NONE} while
 *     they never did
 * @param revision 1 when made; one more each time the outcome, constraints or criteria are revised
 * @param seq the sequence number of its last event; its next event is {@code seq + 1}
 * @param createdAt when it was made (epoch ms)
 * @param updatedAt when it last changed (epoch ms)
 */
public record Objective(
        String id,
        String projectFolder,
        String outcome,
        String constraints,
        List<Criterion> criteria,
        ObjectivePolicy policy,
        ObjectiveState state,
        @Nullable String stateReason,
        List<String> runIds,
        List<Decision> decisions,
        List<Evidence> evidence,
        WorkspaceRevision base,
        Plan plan,
        ObjectiveReview review,
        RecipeUse recipe,
        List<Role> roles,
        Budget budget,
        List<String> suggested,
        List<Artifact> artifacts,
        ObjectiveHistory history,
        ObjectiveContext context,
        Handover handover,
        int revision,
        long seq,
        long createdAt,
        long updatedAt) {

    /** Short keys for {@link #stateReason}; each has an {@code ade.objective.reason.<key>} string. */
    public static final class Reasons {
        /** The app quit while a run worked or waited. */
        public static final String INTERRUPTED = "interrupted";
        /** The developer stopped the run. */
        public static final String STOPPED = "stopped";
        /** A run waits on a permission, a question or a plan. */
        public static final String ASKED = "asked";
        /** A run's turn ended in an error: retry or give up. */
        public static final String RUN_FAILED = "runFailed";
        /** Accepted while criteria were not met, by the developer's explicit choice. */
        public static final String ACCEPTED_UNMET = "acceptedUnmet";
        /** A decision the agent put to the developer waits for an answer (O3). */
        public static final String DECISION = "decision";
        /** Paused: every decision it waits for passed its time limit with no answer, which approves nothing (C6). */
        public static final String DECISION_EXPIRED = "decisionExpired";
        /** Its budget is spent: its runs were stopped, and its prompts wait until the developer raises it (O10). */
        public static final String BUDGET = "budget";
        /** The developer took its files over: its agents wait until they are given back (C12). */
        public static final String TAKEN_OVER = "takenOver";
        /** Cancelled: the developer kept another attempt at it (C13). */
        public static final String OTHER_KEPT = "otherKept";
        /** Verifying: a test run is going in one of its runs' folders (C2). */
        public static final String TESTS_RUNNING = "testsRunning";
        /** Verifying: a criterion checked by tests rests on evidence older than the files (C2). */
        public static final String STALE = "stale";
        /** Integrating: accepted, to be committed (C2). */
        public static final String COMMIT = "commit";
        /** Integrating: accepted, to be opened as a pull request (C2). */
        public static final String PR = "pr";
        /** Completed: accepted with every criterion met (C3: how it ended). */
        public static final String ACCEPTED = "accepted";
        /** Completed: accepted and committed, every criterion met (C3). */
        public static final String COMMITTED = "committed";
        /** Completed: accepted and committed while criteria were not met (C3). */
        public static final String COMMITTED_UNMET = "committedUnmet";
        /** Completed: accepted and opened as a pull request, every criterion met (C3). */
        public static final String PR_OPENED = "prOpened";
        /** Completed: accepted and opened as a pull request while criteria were not met (C3). */
        public static final String PR_OPENED_UNMET = "prOpenedUnmet";

        private Reasons() {}
    }

    /** Most evidence kept per objective: the oldest goes first. */
    public static final int MAX_EVIDENCE = 20;

    /** Most suggested criteria waiting at once (C3). */
    public static final int MAX_SUGGESTED = 8;

    /** The longest suggested criterion kept; a longer one is cut there (C3). */
    public static final int MAX_SUGGESTION = 300;

    /** As {@code SessionRecord}'s ids: safe as a file name everywhere. */
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}");

    public Objective {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(policy, "policy");
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Not an objective id: " + id);
        }
        outcome = outcome.strip();
        constraints = constraints.strip();
        criteria = List.copyOf(criteria);
        runIds = List.copyOf(new java.util.LinkedHashSet<>(runIds));
        decisions = List.copyOf(decisions);
        evidence = List.copyOf(evidence);
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(review, "review");
        Objects.requireNonNull(recipe, "recipe");
        roles = List.copyOf(roles);
        Objects.requireNonNull(budget, "budget");
        suggested = suggestions(suggested);
        artifacts = List.copyOf(artifacts);
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(handover, "handover");
        if (criteria.stream().map(Criterion::id).distinct().count() != criteria.size()) {
            throw new IllegalArgumentException("Criterion ids repeat in " + id);
        }
        if (decisions.stream().map(Decision::id).distinct().count() != decisions.size()) {
            throw new IllegalArgumentException("Decision ids repeat in " + id);
        }
        if (evidence.stream().map(Evidence::id).distinct().count() != evidence.size()) {
            throw new IllegalArgumentException("Evidence ids repeat in " + id);
        }
    }

    /** A new id: {@code o-} and the time and a random part in base 36. */
    public static String newId(long now) {
        return "o-" + Long.toString(now, 36) + "-"
                + Long.toString(ThreadLocalRandom.current().nextLong(1L << 40), 36);
    }

    /**
     * A new objective on chat {@code runId}, {@link ObjectiveState#READY}, revision 1, no events yet. Criteria texts
     * are numbered {@code c1}, {@code c2}, … in order; blank ones are dropped.
     */
    public static Objective create(
            String id, String projectFolder, String outcome, List<String> criteria, String runId, long now) {
        return create(id, projectFolder, ObjectiveSpec.of(outcome, criteria), runId, now);
    }

    /** As {@link #create(String, String, String, List, String, long)}, with {@code spec}'s constraints and policy. */
    public static Objective create(String id, String projectFolder, ObjectiveSpec spec, String runId, long now) {
        List<Criterion> criteria = numbered(spec.criteria());
        String constraints = spec.constraints();
        ObjectivePolicy policy = spec.policy();
        RecipeUse recipe = RecipeUse.NONE;
        Recipe.Chosen chosen = spec.recipe();
        if (chosen != null || spec.rules().any()) {
            // O9, C9: its criteria after the developer's, its constraints after theirs, autonomy capped
            RecipeUse.Applied applied = RecipeUse.apply(chosen, spec.rules(), criteria, constraints, policy);
            criteria = applied.criteria();
            constraints = applied.constraints();
            policy = applied.policy();
            recipe = applied.use();
        }
        return new Objective(
                id,
                projectFolder,
                spec.outcome(),
                constraints,
                criteria,
                policy,
                ObjectiveState.READY,
                null,
                List.of(runId),
                List.of(),
                List.of(),
                WorkspaceRevision.UNKNOWN,
                Plan.NONE,
                ObjectiveReview.NONE,
                recipe,
                List.of(),
                spec.limits(),
                List.of(),
                List.of(),
                ObjectiveHistory.NONE,
                ObjectiveContext.NONE,
                Handover.NONE,
                1,
                0,
                now,
                now);
    }

    /**
     * A draft (C2): as {@link #create(String, String, ObjectiveSpec, String, long)} makes one, but {@link
     * ObjectiveState#DRAFT} and with no run until it is started.
     */
    public static Objective draft(String id, String projectFolder, ObjectiveSpec spec, long now) {
        Objective made = create(id, projectFolder, spec, "", now);
        return new Objective(
                made.id,
                made.projectFolder,
                made.outcome,
                made.constraints,
                made.criteria,
                made.policy,
                ObjectiveState.DRAFT,
                null,
                List.of(),
                made.decisions,
                made.evidence,
                made.base,
                made.plan,
                made.review,
                made.recipe,
                made.roles,
                made.budget,
                made.suggested,
                made.artifacts,
                made.history,
                made.context,
                made.handover,
                made.revision,
                made.seq,
                made.createdAt,
                made.updatedAt);
    }

    /** Run {@code runId} its lead, the first of its runs: a draft started (C2). */
    Objective withLead(String runId, long at) {
        List<String> nextRuns = new ArrayList<>();
        nextRuns.add(runId);
        nextRuns.addAll(runIds);
        return withRuns(nextRuns, at);
    }

    /** Run {@code runId} leads it from now, the one before it still one of its runs (C13). */
    Objective handedTo(String runId, long at) {
        List<String> nextRuns = new ArrayList<>(runIds);
        nextRuns.add(runId);
        return withRuns(nextRuns, at);
    }

    private Objective withRuns(List<String> nextRuns, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                nextRuns,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** {@code texts}, blank ones dropped, as manual criteria {@code c1}, {@code c2}, …. */
    static List<Criterion> numbered(List<String> texts) {
        List<Criterion> out = new ArrayList<>();
        for (String t : texts) {
            if (!t.isBlank()) {
                out.add(Criterion.manual("c" + (out.size() + 1), t));
            }
        }
        return out;
    }

    /** Criterion {@code criterionId}, if it has one. */
    public Optional<Criterion> criterion(String criterionId) {
        return criteria.stream().filter(c -> c.id().equals(criterionId)).findFirst();
    }

    /** Decision {@code decisionId}, if it has one. */
    public Optional<Decision> decision(String decisionId) {
        return decisions.stream().filter(d -> d.id().equals(decisionId)).findFirst();
    }

    /** The decisions asked and not answered, set aside or expired, oldest first. */
    public List<Decision> pendingDecisions() {
        return decisions.stream().filter(Decision::pending).toList();
    }

    /** The decisions it, or some of its steps, waits for (C6): the pending, those kept blocked, the expired. */
    public List<Decision> holdingDecisions() {
        return decisions.stream().filter(Decision::holds).toList();
    }

    /** How many criteria are met. */
    public int metCount() {
        return (int) criteria.stream().filter(Criterion::met).count();
    }

    /** Run {@code runId}'s role, if it is one (O10); a run with none is a lead. */
    public Optional<Role> role(String runId) {
        return roles.stream().filter(r -> r.runId().equals(runId)).findFirst();
    }

    /**
     * The name of the run a plan step's {@code owner} is, as agents read and write it (C5): {@code lead}, or its role's
     * key, numbered from the second of its kind: {@code tester}, {@code tester2}.
     */
    public String ownerName(String owner) {
        Role own = role(owner).orElse(null);
        if (own == null) {
            return ledBefore(owner) ? "earlier lead" : "lead";
        }
        int n = 0;
        for (Role r : roles) {
            if (r.kind() == own.kind()) {
                n++;
            }
            if (r.equals(own)) {
                break;
            }
        }
        return own.kind().key() + (n > 1 ? n : "");
    }

    /** The run {@code name} ({@link #ownerName}) is: empty text for the lead, nothing when there is none such. */
    public Optional<String> ownerNamed(String name) {
        return name.equalsIgnoreCase("lead")
                ? Optional.of("")
                : roles.stream()
                        .map(Role::runId)
                        .filter(id -> ownerName(id).equalsIgnoreCase(name))
                        .findFirst();
    }

    /** Whether run {@code runId} led it until the developer handed it to another (C13). */
    public boolean ledBefore(String runId) {
        return runIds.contains(runId) && role(runId).isEmpty() && !runId.equals(ObjectiveAttention.leadRun(this));
    }

    /** The role whose own worktree is the folder evidence is keyed {@code key} by (C8); empty for none. */
    public Optional<Role> roleIn(String key) {
        return key.isEmpty()
                ? Optional.empty()
                : roles.stream().filter(r -> r.folder().equals(key)).findFirst();
    }

    /**
     * What there is to review (C8): its turns, but for those of a role in its own worktree that were not merged into
     * the lead's folder yet. Their changes are not among the files reviewed.
     */
    public ObjectiveReview landed() {
        if (roles.stream().noneMatch(Role::apart)) {
            return review;
        }
        List<TurnRecord> turns = review.turns().stream()
                .filter(t -> role(t.runId())
                        .map(r -> !r.apart() || t.endedAt() <= r.mergedAt())
                        .orElse(true))
                .toList();
        return turns.size() == review.turns().size() ? review : new ObjectiveReview(turns, review.marks());
    }

    /** The files the role of run {@code runId} changed in its own worktree since they were last merged (C8). */
    public List<String> unmerged(String runId) {
        Role r = role(runId).orElse(null);
        if (r == null || !r.apart()) {
            return List.of();
        }
        java.util.TreeSet<String> files = new java.util.TreeSet<>();
        for (TurnRecord t : review.turns()) {
            if (t.runId().equals(runId) && t.endedAt() > r.mergedAt()) {
                files.addAll(t.files());
            }
        }
        return List.copyOf(files);
    }

    /** Artifact {@code artifactId}, if it is kept (C8). */
    public Optional<Artifact> artifact(String artifactId) {
        return artifacts.stream().filter(a -> a.id().equals(artifactId)).findFirst();
    }

    /** {@code role} added: a run of it from now (O10). */
    Objective withRole(Role role, long at) {
        List<Role> nextRoles = new ArrayList<>(roles);
        nextRoles.add(role);
        List<String> nextRuns = new ArrayList<>(runIds);
        nextRuns.add(role.runId());
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                nextRuns,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                nextRoles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /**
     * {@code texts} as suggested criteria: each stripped and cut to {@link #MAX_SUGGESTION}, blank ones and repeats
     * dropped, the first {@link #MAX_SUGGESTED} kept.
     */
    static List<String> suggestions(List<String> texts) {
        java.util.LinkedHashSet<String> kept = new java.util.LinkedHashSet<>();
        for (String text : texts) {
            String t = text.strip();
            if (t.length() > MAX_SUGGESTION) {
                t = t.substring(0, MAX_SUGGESTION).strip();
            }
            if (!t.isEmpty() && kept.size() < MAX_SUGGESTED) {
                kept.add(t);
            }
        }
        return List.copyOf(kept);
    }

    /** {@code value} as its suggested criteria (C3). */
    Objective withSuggested(List<String> value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                value,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** {@code value} as its roles, the same runs (C8). */
    Objective withRoles(List<Role> value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                value,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** {@code value} as its artifacts (C8). */
    Objective withArtifacts(List<Artifact> value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                value,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** {@code value} as its history (C10). */
    Objective withHistory(ObjectiveHistory value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                value,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** {@code value} as its pinned and left-out files (C11). */
    Objective withContext(ObjectiveContext value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                value,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** Its files taken over, given back or told of (C12). */
    Objective withHandover(Handover value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                value,
                revision,
                seq,
                createdAt,
                at);
    }

    /**
     * A fork of it on chat {@code runId} (C10): the same contract, recipe, limits, pinned files and base, and
     * the plan as it stood at {@code point}. Nothing observed or said of the other holds: no criterion is met, no
     * evidence, review, decision or role is taken over, and nothing of the budget is spent.
     */
    Objective fork(String newId, String runId, Timeline.Point point, long now) {
        List<String> undone = Timeline.undone(this, point);
        java.util.Set<String> there = Timeline.doneThere(this, point).keySet();
        List<PlanStep> steps = plan.steps().stream()
                .map(s -> undone.contains(s.id()) ? s.withStatus(PlanStep.Status.PENDING, now) : s)
                .map(s -> there.contains(s.id()) ? s.withStatus(PlanStep.Status.DONE, now) : s)
                .map(s -> s.status() == PlanStep.Status.IN_PROGRESS // nobody is at it yet
                        ? s.withStatus(PlanStep.Status.PENDING, now)
                        : s)
                .map(s -> s.withCheckpoint(null).withOwner(""))
                .toList();
        Plan copied = plan.exists() ? new Plan(plan.revision(), plan.source(), steps, plan.next(), null) : Plan.NONE;
        return new Objective(
                newId,
                projectFolder,
                outcome,
                constraints,
                criteria.stream()
                        .map(c -> c.withStatus(Criterion.Status.UNVERIFIED, 0))
                        .toList(),
                policy,
                ObjectiveState.READY,
                null,
                List.of(runId),
                List.of(),
                List.of(),
                base,
                copied,
                ObjectiveReview.NONE,
                recipe,
                List.of(),
                new Budget(budget.maxTurns(), budget.maxMinutes(), budget.maxCost(), 0, 0, List.of()),
                List.of(),
                List.of(),
                new ObjectiveHistory(List.of(), new ObjectiveHistory.Origin(id, point.id())),
                new ObjectiveContext(context.pinned(), context.leftOut(), List.of()), // its brief tells them
                Handover.NONE,
                1,
                0,
                now,
                now);
    }

    /** {@code value} as its budget (O10). */
    Objective withBudget(Budget value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                value,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** Whether every criterion is met (true with none). */
    public boolean allMet() {
        return metCount() == criteria.size();
    }

    Objective withState(ObjectiveState value, @Nullable String reason, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                value,
                reason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective withCriteria(List<Criterion> value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                value,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective revised(
            String newOutcome, String newConstraints, List<Criterion> newCriteria, ObjectivePolicy newPolicy, long at) {
        return new Objective(
                id,
                projectFolder,
                newOutcome,
                newConstraints,
                newCriteria,
                newPolicy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                // A step checked by a criterion revised away checks nothing now (O6).
                plan.withoutCriteria(
                        newCriteria.stream().map(Criterion::id).collect(java.util.stream.Collectors.toSet())),
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision + 1,
                seq,
                createdAt,
                at);
    }

    Objective withDecisions(List<Decision> value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                value,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective withEvidence(List<Evidence> value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                value,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective withBase(WorkspaceRevision value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                value,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective withPlan(Plan value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                value,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective withRecipe(RecipeUse value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                value,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    Objective withReview(ObjectiveReview value, long at) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                value,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                seq,
                createdAt,
                at);
    }

    /** Evidence {@code evidenceId}, if it has it. */
    public Optional<Evidence> evidence(String evidenceId) {
        return evidence.stream().filter(e -> e.id().equals(evidenceId)).findFirst();
    }

    Objective withSeq(long value) {
        return new Objective(
                id,
                projectFolder,
                outcome,
                constraints,
                criteria,
                policy,
                state,
                stateReason,
                runIds,
                decisions,
                evidence,
                base,
                plan,
                review,
                recipe,
                roles,
                budget,
                suggested,
                artifacts,
                history,
                context,
                handover,
                revision,
                value,
                createdAt,
                updatedAt);
    }
}
