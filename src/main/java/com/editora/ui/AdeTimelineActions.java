package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveHistory;
import com.editora.objective.Role;
import com.editora.objective.Timeline;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the developer does with a point of an objective's timeline (C10, docs/design/ade/objectives.md): compare it, put
 * the files of the lead's folder back to it, or fork the objective from it. Putting files back asks first, naming them,
 * and keeps those there before ({@link AdeTimelineTrees}); it waits for every session that works in that folder. FX
 * thread.
 */
final class AdeTimelineActions {

    /** Where its git work runs (tests replace it). */
    static final String SITE = "AdeTimelineActions.git";

    /** Most files the question lists by name; the rest are counted. */
    static final int LISTED = 12;

    private final AdeObjectives objectives;
    private final AdeObjectives.Host host;
    private final AdeTimelineTrees trees;

    /** The objectives whose files are being put back. */
    private final Set<String> restoring = new HashSet<>();

    AdeTimelineActions(AdeObjectives objectives, AdeObjectives.Host host) {
        this.objectives = objectives;
        this.host = host;
        this.trees = new AdeTimelineTrees(host.git());
    }

    private @Nullable Path folder(String run) {
        SessionRecord r = host.record(run).orElse(null);
        return r == null ? null : AdeChat.folderOf(r);
    }

    private static boolean apart(Objective o, Timeline.Point p) {
        return o.role(p.runId()).filter(Role::apart).isPresent();
    }

    // --- compare ------------------------------------------------------------------------------------------------

    /**
     * Shows in the Diff pane what differs between {@code p} and {@code with}: {@link AdeObjectiveTimeline#NOW}, {@link
     * AdeObjectiveTimeline#BEFORE} or another point's id; the older first.
     */
    void compare(Objective o, Timeline.Point p, String with) {
        // the files now are those of the folder the point's run works in
        Path folder = folder(apart(o, p) ? p.runId() : ObjectiveAttention.leadRun(o));
        if (folder == null) {
            host.echo().error(tr("ade.timeline.why.noFolder"));
            return;
        }
        String name = AdeObjectiveCard.pointName(o, p.id());
        switch (with) {
            case AdeObjectiveTimeline.NOW ->
                host.showComparison(folder, p.tree(), "", tr("ade.timeline.diff", name, tr("ade.timeline.now")));
            case AdeObjectiveTimeline.BEFORE ->
                host.showComparison(
                        folder, p.before(), p.tree(), tr("ade.timeline.diff", tr("ade.timeline.before"), name));
            default -> {
                Timeline.Point other = Timeline.point(o, with).orElse(null);
                if (other == null) {
                    host.echo().error(tr("ade.timeline.gone"));
                    return;
                }
                boolean later = other.at() >= p.at();
                String otherName = AdeObjectiveCard.pointName(o, other.id());
                host.showComparison(
                        folder,
                        later ? p.tree() : other.tree(),
                        later ? other.tree() : p.tree(),
                        tr("ade.timeline.diff", later ? name : otherName, later ? otherName : name));
            }
        }
    }

    // --- restore ------------------------------------------------------------------------------------------------

    /** Why the lead's folder cannot be put back to {@code p} now, as a message key; null when it can. */
    @Nullable
    String restoreUnavailable(Objective o, Timeline.Point p) {
        if (o.state().terminal()) {
            return "ade.objective.refused.ended";
        }
        if (apart(o, p)) {
            return "ade.timeline.why.apart"; // what it and the lead have of each other would no longer be true
        }
        Path lead = folder(ObjectiveAttention.leadRun(o));
        if (lead == null) {
            return "ade.timeline.why.noFolder";
        }
        return host.worksIn(lead) || restoring.contains(o.id()) ? "ade.timeline.why.busy" : null;
    }

    /** As {@link #restoreUnavailable}, said; with files an IDE window holds unsaved too. True when it cannot. */
    private boolean refused(Objective o, Timeline.Point p) {
        String why = restoreUnavailable(o, p);
        if (why != null) {
            host.echo().error(tr(why));
            return true;
        }
        Path lead = folder(ObjectiveAttention.leadRun(o));
        int unsaved = lead == null ? 0 : host.unsavedUnder(lead);
        if (unsaved > 0) {
            host.echo().error(tr("ade.objective.role.merge.unsaved", unsaved));
            return true;
        }
        return false;
    }

    private static String words(String failure) {
        return failure.equals(AdeTimelineTrees.GONE) ? tr("ade.timeline.gone") : tr("ade.timeline.failed", failure);
    }

    /** Puts the lead's folder back to {@code p}, after naming the files that change and asking. */
    void restore(Objective o, Timeline.Point p) {
        Path folder = folder(ObjectiveAttention.leadRun(o));
        if (refused(o, p) || folder == null) {
            return;
        }
        OffFx.then(SITE, () -> trees.changes(folder, p.tree()), answer -> {
            List<String> files = answer.value();
            if (files == null) {
                Throwable why = answer.failure();
                host.echo().error(words(why == null ? "" : String.valueOf(why.getMessage())));
                return;
            }
            if (files.isEmpty()) {
                host.echo().say(tr("ade.timeline.same"));
                return;
            }
            Objective now = now(o);
            if (!Confirm.ask(host.window(), question(now, p, files), 480) || refused(now(o), p)) {
                return; // a turn may have begun while the question was up
            }
            write(now(o), p, folder);
        });
    }

    private Objective now(Objective o) {
        Objective found = objectives.find(o.id());
        return found == null ? o : found;
    }

    /** What putting the files back to {@code p} does, {@code files} the ones that change. */
    static Confirm.Question question(Objective o, Timeline.Point p, List<String> files) {
        List<String> parts = new ArrayList<>();
        List<String> listed = files.size() <= LISTED ? files : files.subList(0, LISTED);
        String names = String.join("\n", listed);
        parts.add(tr("ade.timeline.restore.files", files.size()) + "\n"
                + (listed.size() == files.size()
                        ? names
                        : tr("ade.timeline.restore.more", names, files.size() - listed.size())));
        List<String> undone = Timeline.undone(o, p);
        if (!undone.isEmpty()) {
            parts.add(tr("ade.timeline.restore.steps", String.join(", ", undone)));
        }
        List<Role> merged = Timeline.mergedAfter(o, p);
        if (!merged.isEmpty()) {
            parts.add(tr(
                    "ade.timeline.restore.merged",
                    String.join(
                            ", ",
                            merged.stream()
                                    .map(r -> AdeObjectivePlan.ownerText(o, r.runId()))
                                    .toList())));
        }
        parts.add(tr("ade.timeline.restore.kept"));
        return new Confirm.Question(
                tr("ade.timeline.restore.title"),
                tr("ade.timeline.restore.header", AdeObjectiveCard.pointName(o, p.id())),
                String.join("\n\n", parts),
                tr("ade.timeline.restore.action"));
    }

    private void write(Objective o, Timeline.Point p, Path folder) {
        restoring.add(o.id());
        host.changed();
        OffFx.then(SITE, () -> trees.restore(folder, p.tree(), o.id()), answer -> {
            restoring.remove(o.id());
            AdeTimelineTrees.Outcome out = answer.value();
            String failure = out == null ? String.valueOf(answer.failure()) : out.failure();
            if (out == null || failure != null) {
                host.echo().error(words(String.valueOf(failure)));
                host.changed();
                return;
            }
            Objective now = now(o);
            List<String> there = now.runIds().stream()
                    .filter(r -> now.role(r).filter(Role::apart).isEmpty())
                    .toList();
            objectives.send(now, new ObjectiveCommand.Restored(p.id(), out.before(), out.files(), there));
            objectives.readAfresh(List.of(AdeEvidenceRecorder.key(folder))); // its evidence follows the files
            host.echo().say(tr("ade.timeline.done", out.files()));
            List<String> kept = new ArrayList<>(List.of(out.before()));
            now.history().restores().stream()
                    .map(ObjectiveHistory.Restore::tree)
                    .forEach(kept::add);
            OffFx.run(SITE, () -> trees.keepOnly(folder, o.id(), kept), ignored -> {});
        });
    }

    // --- fork ---------------------------------------------------------------------------------------------------

    /** Why {@code o} cannot be forked now, as a message key; null when it can. */
    @Nullable
    String forkUnavailable(Objective o) {
        return host.runsHere(ObjectiveAttention.leadRun(o)) ? null : "ade.timeline.why.notOpen";
    }

    /**
     * Starts another attempt at {@code o} from {@code p}: a session in a worktree of its own with the files of that
     * point, leading an objective of its own that is the same contract with nothing checked yet. From a turn of the
     * lead's it has the conversation up to that turn; else it begins with the brief. {@code o} is left as it is.
     */
    void fork(Objective o, Timeline.Point p) {
        String why = forkUnavailable(o);
        if (why != null) {
            host.echo().error(tr(why));
            return;
        }
        String lead = ObjectiveAttention.leadRun(o);
        String name = AdeObjectiveCard.pointName(o, p.id());
        host.fork(
                lead,
                new AdeChatLifecycle.Fork(
                        p.runId().equals(lead) ? p.turn() : 0,
                        p.tree(),
                        tr("ade.timeline.fork.title", name),
                        tr("ade.timeline.fork.line", o.outcome(), name),
                        made -> objectives.forked(now(o), p, made)));
    }
}
