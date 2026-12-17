package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One check that ran for an objective, as Editora knows it (O4): a test run Editora observed in a run's folder, or a
 * check an agent reported running in its own shell. Only {@link Source#OBSERVED} evidence at known files can meet a
 * criterion ({@link EvidenceRules}); a report is shown for what it is, and never meets one.
 *
 * <p>Holds counts and test class names, never a tool's output.
 *
 * @param id unique within its objective ({@code e1}, {@code e2}, …); given when it is recorded
 * @param source who saw it
 * @param runId the chat whose turn reported it; empty for an observed run, which belongs to its folder
 * @param command what ran, in short: the build tool and what it ran, or the reported command line
 * @param folder the folder it ran in, as the services' registry keys it (its real path); empty when not known
 * @param whole whether every test of the folder ran, not a class or a method of them
 * @param exitCode how the run ended: 0 for success
 * @param passed how many tests passed
 * @param failed how many failed or broke
 * @param skipped how many were skipped
 * @param classes the test classes that ran, with their counts, at most {@link #MAX_CLASSES}
 * @param revision the folder's files when it started; {@link WorkspaceRevision#UNKNOWN} for a report
 * @param moved whether the folder's files changed while it ran: what it tested is not known
 * @param startedAt when it started (epoch ms)
 * @param finishedAt when it ended (epoch ms)
 * @param stale whether the folder's files changed since: it says nothing about them now
 * @param staleAt when it went stale (epoch ms); 0 while it is not
 * @param failBefore for a run on the objective's base, what it showed (O5); null for a run at the files as they are
 */
public record Evidence(
        String id,
        Source source,
        String runId,
        String command,
        String folder,
        boolean whole,
        int exitCode,
        int passed,
        int failed,
        int skipped,
        List<ClassResult> classes,
        WorkspaceRevision revision,
        boolean moved,
        long startedAt,
        long finishedAt,
        boolean stale,
        long staleAt,
        @Nullable FailBefore failBefore) {

    /** Most test classes kept per run. */
    public static final int MAX_CLASSES = 300;

    /** Longest command kept, in characters. */
    public static final int MAX_COMMAND = 200;

    /** Who saw a check. */
    public enum Source {
        /** Editora ran it, or watched it run, and read its results itself. */
        OBSERVED,
        /** An agent ran it in its own shell; Editora read only the agent's account of it. */
        REPORTED;

        static Source parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's source: not trusted
                }
            }
            return REPORTED;
        }
    }

    /**
     * One test class of a run.
     *
     * @param name its name as the run gave it, qualified when the run qualified it
     * @param passed how many of its tests passed
     * @param failed how many failed or broke
     */
    public record ClassResult(String name, int passed, int failed) {
        public ClassResult {
            name = Objects.requireNonNull(name, "name").strip();
        }

        /** Whether it is the class {@code check} names: the same name, or its simple name. */
        boolean named(String check) {
            return name.equals(check) || name.endsWith("." + check) || name.endsWith("$" + check);
        }
    }

    public Evidence {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(revision, "revision");
        runId = Objects.requireNonNull(runId, "runId").strip();
        command = cut(Objects.requireNonNull(command, "command").strip(), MAX_COMMAND);
        folder = Objects.requireNonNull(folder, "folder").strip();
        classes = List.copyOf(classes.size() > MAX_CLASSES ? classes.subList(0, MAX_CLASSES) : classes);
    }

    /** A run at the files as they are: no {@code failBefore}. */
    public Evidence(
            String id,
            Source source,
            String runId,
            String command,
            String folder,
            boolean whole,
            int exitCode,
            int passed,
            int failed,
            int skipped,
            List<ClassResult> classes,
            WorkspaceRevision revision,
            boolean moved,
            long startedAt,
            long finishedAt,
            boolean stale,
            long staleAt) {
        this(
                id,
                source,
                runId,
                command,
                folder,
                whole,
                exitCode,
                passed,
                failed,
                skipped,
                classes,
                revision,
                moved,
                startedAt,
                finishedAt,
                stale,
                staleAt,
                null);
    }

    /**
     * Whether it is a run of the tests at the files as they were: what a criterion checked by tests rests on. A run
     * on the objective's base ({@link #failBefore}) is not: it ran other code.
     */
    public boolean testRun() {
        return failBefore == null;
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Whether it can say anything about the files: observed, at files that were read and held still while it ran. */
    public boolean atKnownFiles() {
        return source == Source.OBSERVED && revision.known() && !moved;
    }

    /** Whether every test it ran passed, and at least one ran. */
    public boolean passedAll() {
        return exitCode == 0 && failed == 0 && passed > 0;
    }

    /** Whether it ran what {@code check} asks for: every test of the folder when empty, else that test class. */
    public boolean covers(String check) {
        if (check.isEmpty()) {
            return whole;
        }
        return classes.stream().anyMatch(c -> c.named(check));
    }

    /** Whether what {@code check} asks for passed in it (see {@link #covers}). */
    public boolean passed(String check) {
        if (check.isEmpty()) {
            return whole && passedAll();
        }
        return classes.stream().filter(c -> c.named(check)).allMatch(c -> c.failed() == 0 && c.passed() > 0)
                && covers(check);
    }

    /** Whether {@code other} is the same run: one recorded twice is kept once. */
    public boolean sameRun(Evidence other) {
        return source == other.source
                && testRun() == other.testRun()
                && startedAt == other.startedAt
                && folder.equals(other.folder)
                && runId.equals(other.runId)
                && command.equals(other.command);
    }

    /** This evidence with id {@code value}. */
    public Evidence withId(String value) {
        return new Evidence(
                value,
                source,
                runId,
                command,
                folder,
                whole,
                exitCode,
                passed,
                failed,
                skipped,
                classes,
                revision,
                moved,
                startedAt,
                finishedAt,
                stale,
                staleAt,
                failBefore);
    }

    /** This evidence gone stale at {@code at}. */
    public Evidence staled(long at) {
        return new Evidence(
                id,
                source,
                runId,
                command,
                folder,
                whole,
                exitCode,
                passed,
                failed,
                skipped,
                classes,
                revision,
                moved,
                startedAt,
                finishedAt,
                true,
                at,
                failBefore);
    }
}
