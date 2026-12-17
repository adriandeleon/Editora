package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What evidence says about criteria (O4). Pure.
 *
 * <ul>
 *   <li>A {@link Criterion.Kind#MANUAL} criterion is the developer's: evidence never changes it.
 *   <li>A {@link Criterion.Kind#TEST} criterion rests on the newest {@link Evidence.Source#OBSERVED} run that ran
 *       what it names: {@link Criterion.Status#MET} when that passed, {@link Criterion.Status#NOT_MET} when it failed,
 *       {@link Criterion.Status#STALE} when the files changed since (or while it ran, or could not be read), {@link
 *       Criterion.Status#UNVERIFIED} with no such run. A reported check never counts, however it went, nor a run on
 *       the objective's base ({@link FailBefore}, O5): it ran other code.
 *   <li>Observed evidence goes stale when its folder's files are read again and differ from those it ran at.
 * </ul>
 */
public final class EvidenceRules {

    private EvidenceRules() {}

    /** The status {@code criterion} has with {@code evidence}. */
    public static Criterion.Status status(Criterion criterion, List<Evidence> evidence) {
        if (!criterion.byEvidence()) {
            return criterion.status();
        }
        Evidence basis = basis(criterion, evidence).orElse(null);
        if (basis == null) {
            return Criterion.Status.UNVERIFIED;
        }
        if (basis.stale() || !basis.atKnownFiles()) {
            return Criterion.Status.STALE;
        }
        return basis.passed(criterion.check()) ? Criterion.Status.MET : Criterion.Status.NOT_MET;
    }

    /** The evidence {@code criterion}'s status rests on: the newest observed run of what it names; empty for none. */
    public static Optional<Evidence> basis(Criterion criterion, List<Evidence> evidence) {
        if (!criterion.byEvidence()) {
            return Optional.empty();
        }
        Evidence newest = null;
        for (Evidence e : evidence) {
            if (e.source() == Evidence.Source.OBSERVED
                    && e.testRun() // a run on the base ran other code: it says nothing of the files now
                    && e.covers(criterion.check())
                    && (newest == null || e.finishedAt() >= newest.finishedAt())) {
                newest = e;
            }
        }
        return Optional.ofNullable(newest);
    }

    /**
     * The ids of the evidence that {@code now}, a fresh read of {@code folder}'s files, makes stale: observed there,
     * not stale yet, at other files. A read that failed makes none stale: it cannot tell.
     */
    public static List<String> staleAt(List<Evidence> evidence, String folder, WorkspaceRevision now) {
        List<String> out = new ArrayList<>();
        if (!now.known()) {
            return out;
        }
        for (Evidence e : evidence) {
            if (e.source() == Evidence.Source.OBSERVED
                    && !e.stale()
                    && e.folder().equals(folder)
                    && e.revision().known()
                    && !e.revision().sameFiles(now)) {
                out.add(e.id());
            }
        }
        return out;
    }
}
