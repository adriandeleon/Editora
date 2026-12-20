package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveBrief;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.PlanStep;
import com.editora.objective.Role;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What an objective's roles need beyond a side session (C8, docs/design/ade/objectives.md): the worktree a tester works
 * in, its changes merged into the lead's files when the developer says so, and the steps the coordinator gave out begun.
 * The window's {@link AdeObjectives} owns it. FX thread; Git runs off it.
 */
final class AdeObjectiveRoles {

    private static final String SITE = "AdeObjectiveRoles.git";

    private final AdeObjectives objectives;
    private final AdeObjectives.Host host;
    private final AdeRoleTrees trees;

    /** How many roles of each objective wait for their worktree, by objective id. */
    private final Map<String, Integer> starting = new HashMap<>();

    /** The roles whose files are being brought together with the lead's, by run. */
    private final Set<String> bringing = new HashSet<>();

    /** What each run hears with its next prompt: files merged, or let outside its steps. Lost with the window. */
    private final Map<String, List<String>> notes = new HashMap<>();

    AdeObjectiveRoles(AdeObjectives objectives, AdeObjectives.Host host) {
        this.objectives = objectives;
        this.host = host;
        this.trees = new AdeRoleTrees(host.git());
    }

    /** How many roles of objective {@code id} are being started in a worktree. */
    int starting(String id) {
        return starting.getOrDefault(id, 0);
    }

    /** What run {@code id} hears with its next prompt, taken so it goes once; null for nothing. */
    @Nullable
    String noteFor(String id) {
        List<String> said = notes.remove(id);
        return said == null ? null : String.join("\n\n", said);
    }

    private void note(String run, String text) {
        notes.computeIfAbsent(run, k -> new ArrayList<>()).add(text);
    }

    private static @Nullable Path folder(@Nullable SessionRecord r) {
        return r == null ? null : AdeChat.folderOf(r);
    }

    private @Nullable Path folder(String run) {
        return folder(host.record(run).orElse(null));
    }

    private boolean idle(String run) {
        SessionRecord.Status s = host.record(run).map(SessionRecord::status).orElse(SessionRecord.Status.IDLE);
        return s != SessionRecord.Status.WORKING && s != SessionRecord.Status.NEEDS_YOU;
    }

    /** A worktree made for a role: where, the commit of the files it starts from, and the ref that keeps it until then. */
    record Place(AdeWorktrees.Made made, String base, String ref) {}

    /** Role {@code run} of {@code o} started in {@code place}: its first files are kept under its run's name. */
    void startedIn(Objective o, String run, Place place) {
        OffFx.run(
                SITE,
                () -> trees.rename(place.made().folder(), place.ref(), AdeRoleTrees.ref(o.id(), run), place.base()),
                failure -> {}); // the first name keeps them then
    }

    /**
     * Makes the worktree a role of {@code o} works in, with the files of {@code lead}'s folder as they are now,
     * uncommitted ones too; {@code then} gets it. Why it cannot be made is said, and the role does not start: working
     * in the lead's folder instead is the developer's choice.
     */
    void place(Objective o, SessionRecord lead, String title, String runKey, Consumer<Place> then) {
        Path files = folder(lead);
        Path project = lead.projectFolder().isBlank() ? files : Path.of(lead.projectFolder());
        if (files == null || project == null) {
            host.echo().error(tr("ade.objective.role.noLead"));
            return;
        }
        if (host.worktreeCapReached(project)) {
            host.echo().error(tr("ade.objective.role.worktreeCap"));
            return;
        }
        starting.merge(o.id(), 1, Integer::sum);
        String base = lead.branch() == null ? "" : lead.branch();
        host.roleWorktree(
                project,
                title,
                base,
                made -> run(() -> trees.begin(files, made.folder(), AdeRoleTrees.ref(o.id(), runKey)), out -> {
                    started(o.id());
                    if (out.done()) {
                        then.accept(new Place(made, out.base(), AdeRoleTrees.ref(o.id(), runKey)));
                    } else {
                        host.echo()
                                .error(tr(
                                        "ade.objective.role.filesFailed",
                                        String.valueOf(out.failure()),
                                        made.folder()));
                    }
                }),
                why -> {
                    started(o.id());
                    host.echo().error(why);
                });
    }

    private void started(String id) {
        starting.computeIfPresent(id, (k, n) -> n <= 1 ? null : n - 1);
    }

    private void run(Callable<AdeRoleTrees.Outcome> work, Consumer<AdeRoleTrees.Outcome> then) {
        OffFx.then(SITE, work, answer -> {
            AdeRoleTrees.Outcome out = answer.value();
            then.accept(out != null ? out : AdeRoleTrees.Outcome.failed(String.valueOf(answer.failure())));
        });
    }

    // --- bringing a role's files and the lead's together ---------------------------------------------------------

    private enum How {
        MERGE,
        UPDATE,
        /** As {@link #UPDATE}, the files that do not merge left with both sides in them. */
        MARKED
    }

    /** Merges what role {@code run} of {@code o} changed in its worktree into the lead's files, uncommitted there. */
    void merge(Objective o, String run) {
        bring(o, run, How.MERGE, out -> {
            if (!out.conflicts().isEmpty()) {
                String names = AdeWaysBack.named(out.conflicts());
                host.echo()
                        .sayWithAction(
                                tr(
                                        "ade.objective.role.merge.conflicts",
                                        out.conflicts().size(),
                                        names),
                                tr("ade.objective.role.merge.askResolve"),
                                () -> resolve(o, run));
                return;
            }
            List<String> files = now(o).unmerged(run);
            keep(o, run, out, true);
            note(ObjectiveAttention.leadRun(o), ObjectiveBrief.merged(o.ownerName(run), files));
            host.echo().say(tr("ade.objective.role.merge.done", out.files()));
        });
    }

    /** Brings the lead's files into the worktree of role {@code run} of {@code o}; its own changes stay. */
    void update(Objective o, String run) {
        bring(o, run, How.UPDATE, out -> {
            if (!out.conflicts().isEmpty()) {
                host.echo()
                        .sayWithAction(
                                tr(
                                        "ade.objective.role.merge.conflicts",
                                        out.conflicts().size(),
                                        AdeWaysBack.named(out.conflicts())),
                                tr("ade.objective.role.merge.askResolve"),
                                () -> resolve(o, run));
                return;
            }
            keep(o, run, out, false);
            host.echo().say(tr("ade.objective.role.update.done", out.files()));
        });
    }

    /** Puts both sides of the files that do not merge in role {@code run}'s worktree and asks it to resolve them. */
    private void resolve(Objective o, String run) {
        bring(o, run, How.MARKED, out -> {
            keep(o, run, out, false);
            if (!out.conflicts().isEmpty() && !host.prompt(run, ObjectiveBrief.resolve(out.conflicts()))) {
                host.echo().error(tr("ade.objective.role.notAsked"));
            }
        });
    }

    private Objective now(Objective o) {
        Objective found = objectives.find(o.id());
        return found == null ? o : found;
    }

    /** What was brought together is stored, then both folders are read: the evidence there follows the files. */
    private void keep(Objective o, String run, AdeRoleTrees.Outcome out, boolean merged) {
        objectives.send(o, new ObjectiveCommand.RoleBrought(run, out.base(), merged));
        Path lead = folder(ObjectiveAttention.leadRun(o));
        Path own = folder(run);
        if (lead != null && own != null) {
            objectives.readAfresh(List.of(AdeEvidenceRecorder.key(lead), AdeEvidenceRecorder.key(own)));
        }
    }

    /** {@code how} for role {@code run} of {@code o}, once neither run works; {@code then} gets what it did. */
    private void bring(Objective o, String run, How how, Consumer<AdeRoleTrees.Outcome> then) {
        String leadRun = ObjectiveAttention.leadRun(o);
        Path lead = folder(leadRun);
        Path own = folder(run);
        Role role = now(o).role(run).orElse(null);
        if (role == null || !role.apart() || lead == null || own == null) {
            host.echo().error(tr("ade.objective.role.noWorktree"));
            return;
        }
        if (!idle(leadRun) || !idle(run)) {
            host.echo().error(tr("ade.objective.role.merge.busy"));
            return;
        }
        int unsaved = host.unsavedUnder(how == How.MERGE ? lead : own);
        if (unsaved > 0) {
            host.echo().error(tr("ade.objective.role.merge.unsaved", unsaved));
            return;
        }
        if (!bringing.add(run)) {
            return; // asked twice
        }
        String ref = AdeRoleTrees.ref(o.id(), run);
        run(
                () -> switch (how) {
                    case MERGE -> trees.merge(lead, own, role.base(), ref);
                    case UPDATE -> trees.update(lead, own, role.base(), ref, false);
                    case MARKED -> trees.update(lead, own, role.base(), ref, true);
                },
                out -> {
                    bringing.remove(run);
                    if (out.failure() != null) {
                        host.echo().error(tr("ade.objective.role.merge.failed", out.failure()));
                        return;
                    }
                    then.accept(out);
                });
    }

    // --- steps, files ------------------------------------------------------------------------------------------

    /**
     * The coordinator gave out steps of {@code o} ({@code events}): each role given one begins it, its worktree brought
     * up to the lead's files first where that can be done. One whose objective's budget is spent, or the lead, hears of
     * it with its next prompt.
     */
    void assigned(Objective o, List<ObjectiveEvent> events) {
        Map<String, List<PlanStep>> given = new LinkedHashMap<>();
        for (ObjectiveEvent e : events) {
            if (e.kind() == ObjectiveEvent.Kind.ASSIGNED) {
                o.plan()
                        .step(e.detail().split("=", 2)[0])
                        .filter(s -> !s.owner().isEmpty())
                        .ifPresent(s -> given.computeIfAbsent(s.owner(), k -> new ArrayList<>())
                                .add(s));
            }
        }
        given.forEach((run, steps) -> {
            if (objectives.holds(run) != null) {
                return;
            }
            Runnable begin = () -> {
                if (!host.prompt(run, ObjectiveBrief.assigned(steps, host.redact()))) {
                    host.echo().error(tr("ade.objective.role.notAsked"));
                }
            };
            Role role = o.role(run).orElse(null);
            Path lead = folder(ObjectiveAttention.leadRun(o));
            Path own = folder(run);
            if (role == null
                    || !role.apart()
                    || lead == null
                    || own == null
                    || !idle(run)
                    || !idle(ObjectiveAttention.leadRun(o))
                    || host.unsavedUnder(own) > 0
                    || !bringing.add(run)) {
                begin.run();
                return;
            }
            run(() -> trees.update(lead, own, role.base(), AdeRoleTrees.ref(o.id(), run), false), out -> {
                bringing.remove(run);
                if (out.done()) {
                    keep(o, run, out, false);
                }
                begin.run(); // with the files it has when the lead's do not merge: its own merge says so
            });
        });
    }

    /** The developer lets role {@code run} of {@code o} change {@code files}, outside its steps. */
    void allow(Objective o, String run, List<String> files) {
        objectives.send(o, new ObjectiveCommand.AllowFiles(run, files));
        note(run, ObjectiveBrief.allowed(files));
    }
}
