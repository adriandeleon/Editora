package com.editora.ui;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.objective.Handover;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveTransitions;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Take Over and Resume (C12, docs/design/ade/objectives.md). Take Over stops an objective's running turns, has its
 * prompts wait and its agents' writing tools refused, and once every turn has ended keeps the files of the lead's folder
 * as a Git tree and opens that folder in the IDE. Resume reads what the developer changed since, tells the runs there
 * with their next prompt, and asks the lead to go on when it was at work. FX thread.
 */
final class AdeTakeOver {

    /** Where its git work runs (tests replace it). */
    static final String SITE = "AdeTakeOver.git";

    private final AdeObjectives objectives;
    private final AdeObjectives.Host host;
    private final AdeTimelineTrees trees;

    /** The objectives whose files are being read: to keep them, or to say what changed. */
    private final Set<String> reading = new HashSet<>();

    /** The objectives whose folder opens in the IDE once the files are the developer's: those taken over here. */
    private final Set<String> opening = new HashSet<>();

    AdeTakeOver(AdeObjectives objectives, AdeObjectives.Host host) {
        this.objectives = objectives;
        this.host = host;
        this.trees = new AdeTimelineTrees(host.git());
    }

    /** The folder {@code o}'s lead works in: its worktree when it has one; null when it is not known. */
    @Nullable
    Path folder(Objective o) {
        return host.record(ObjectiveAttention.leadRun(o)).map(AdeChat::folderOf).orElse(null);
    }

    /** Says {@code text} here and in the IDE window that shows {@code o}'s strip, where its button was pressed. */
    void say(Objective o, String text, boolean error) {
        if (error) {
            host.echo().error(text);
        } else {
            host.echo().say(text);
        }
        host.sayInHybrid(o, text);
    }

    /** Why {@code o}'s files cannot be taken over now, as a message key; null when they can. */
    @Nullable
    String unavailable(Objective o) {
        if (o.state().terminal()) {
            return "ade.objective.refused.ended";
        }
        if (o.state() == ObjectiveState.DRAFT || o.state() == ObjectiveState.INTEGRATING) {
            return "ade.objective.refused.notNow";
        }
        return folder(o) == null ? "ade.timeline.why.noFolder" : null;
    }

    /** Take Over: pressed again while it is on, the folder is shown in the IDE again. */
    void take(Objective o) {
        if (o.handover().ready()) {
            host.showHybrid(o);
            return;
        }
        String why = unavailable(o);
        if (why != null) {
            say(o, tr(why), true);
            return;
        }
        opening.add(o.id());
        if (o.handover().on()) {
            return;
        }
        List<String> running = objectives.runningTurns(o);
        say(o, tr("ade.takeOver.taking"), false);
        objectives.send(o, new ObjectiveCommand.TakeOver(!running.isEmpty()));
        running.forEach(host::stopTurn);
    }

    /**
     * Each objective being taken over whose turns have all ended: its files are kept, and are the developer's from then
     * on. Run whenever an objective or a turn changed, so one the quit cut short goes on after the launch.
     */
    void settle(List<Objective> all) {
        for (Objective o : all) {
            Handover h = o.handover();
            if (h.on()
                    && !h.ready()
                    && o.state() == ObjectiveState.PAUSED
                    && objectives.runningTurns(o).isEmpty()
                    && reading.add(o.id())) {
                keep(o);
            }
        }
    }

    private void keep(Objective o) {
        Path folder = folder(o);
        if (folder == null) {
            kept(o, "");
            return;
        }
        OffFx.then(SITE, () -> trees.keepTaken(folder, o.id()), answer -> {
            String tree = answer.value();
            kept(o, tree == null ? "" : tree); // no Git there: what changes cannot be told, and Resume says so
        });
    }

    private void kept(Objective o, String tree) {
        objectives.change(
                o,
                new ObjectiveCommand.TakenOver(tree),
                result -> {
                    reading.remove(o.id());
                    if (!(result instanceof ObjectiveTransitions.Changed changed)) {
                        return;
                    }
                    if (opening.remove(o.id())) {
                        say(o, tr("ade.takeOver.taken"), false);
                        host.showHybrid(changed.objective());
                    }
                },
                () -> reading.remove(o.id()));
    }

    /** Shows in the Diff pane what the developer changed since the Take Over. */
    void showChanges(Objective o) {
        Handover.Taken taken = o.handover().taken();
        Path folder = folder(o);
        if (taken == null || !taken.ready() || folder == null || taken.tree().isEmpty()) {
            say(o, tr("ade.takeOver.noTree"), true);
            return;
        }
        host.showComparison(folder, taken.tree(), "", tr("ade.takeOver.diff"));
    }

    /** Resume: the files go back to the agents, who hear what changed. */
    void giveBack(Objective o) {
        Handover.Taken taken = o.handover().taken();
        if (taken == null || reading.contains(o.id())) {
            return;
        }
        if (!taken.ready()) {
            say(o, tr("ade.objective.refused.takingOver"), false);
            return;
        }
        Path folder = folder(o);
        int unsaved = folder == null ? 0 : host.unsavedUnder(folder);
        if (unsaved > 0) {
            say(o, tr("ade.objective.role.merge.unsaved", unsaved), true); // the agents would not see them
            return;
        }
        if (folder == null || taken.tree().isEmpty()) {
            given(o, taken, folder, null);
            return;
        }
        reading.add(o.id());
        OffFx.then(SITE, () -> trees.changedIn(folder, taken.tree()), answer -> {
            reading.remove(o.id());
            given(o, taken, folder, answer.value());
        });
    }

    private void given(Objective o, Handover.Taken taken, @Nullable Path folder, @Nullable List<String> files) {
        objectives.change(
                o,
                new ObjectiveCommand.GiveBack(files, Handover.runsThere(o)),
                result -> {
                    if (!(result instanceof ObjectiveTransitions.Changed changed)) {
                        objectives.said(result);
                        return;
                    }
                    Objective now = changed.objective();
                    if (folder != null) {
                        objectives.readAfresh(
                                List.of(AdeEvidenceRecorder.key(folder))); // its evidence follows the files
                        OffFx.run(SITE, () -> trees.forgetTaken(folder, o.id()), ignored -> {});
                    }
                    boolean asked = taken.goOn() && Objective.Reasons.STOPPED.equals(now.stateReason());
                    String end = asked ? "asked" : "waits";
                    say(
                            o,
                            files == null
                                    ? tr("ade.takeOver.given.unknown." + end)
                                    : tr("ade.takeOver.given." + end, files.size()),
                            false);
                    if (asked) {
                        objectives.resume(now);
                    }
                },
                () -> {});
    }

    /** Runs {@code then} with the objective's folder as {@link #folder}, or says there is none. */
    void inFolder(Objective o, Consumer<Path> then) {
        Path folder = folder(o);
        if (folder == null) {
            say(o, tr("ade.timeline.why.noFolder"), true);
        } else {
            then.accept(folder);
        }
    }

    /** The worktree or project {@code o}'s lead works in, as every view names it: the folder's name; empty for none. */
    String placeOf(Objective o) {
        SessionRecord lead = host.record(ObjectiveAttention.leadRun(o)).orElse(null);
        Path folder = lead == null ? null : AdeChat.folderOf(lead);
        Path name = folder == null ? null : folder.getFileName();
        if (lead == null || name == null) {
            return "";
        }
        String tree = lead.worktreeFolder();
        return tr(
                tree == null || tree.isBlank() ? "ade.hybrid.place.project" : "ade.hybrid.place.worktree",
                name.toString());
    }
}
