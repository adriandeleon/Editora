package com.editora.objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * One check that ran for an objective, as Editora knows it (O4): a run Editora observed in a run's folder, or a check
 * an agent reported running in its own shell. Only {@link Source#OBSERVED} evidence at known files can meet a criterion
 * ({@link EvidenceRules}); a report is shown for what it is, and never meets one. What was checked is its {@link Kind}
 * (C4): tests, a build, static analysis, the language servers' diagnostics, or a file that must exist.
 *
 * <p>Holds counts and test names, never a tool's output: the end of that is a file of its own ({@link
 * ObjectiveStore#output}).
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
 * @param kind what was checked (C4)
 * @param issues what the language servers said, for {@link Kind#DIAGNOSTICS}; {@link Issues#NONE} for the others
 * @param methods the test methods of the run by name (C4); few are stored: see {@link #keeping}
 * @param output whether the end of its output is kept ({@link ObjectiveStore#output})
 * @param apart whether it ran in a role's own worktree, at files that are not the objective's yet (C8): it meets nothing
 *     until the lead's folder has the very files it ran at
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
        @Nullable FailBefore failBefore,
        Kind kind,
        Issues issues,
        List<MethodResult> methods,
        boolean output,
        boolean apart) {

    /** Most test classes kept per run. */
    public static final int MAX_CLASSES = 300;

    /** Most test methods a run is read with. */
    public static final int MAX_METHODS = 20_000;

    /** Most test methods stored per run, but for those criteria name ({@link #keeping}). */
    static final int KEEP_ALL_METHODS = 200;

    /** Longest command kept, in characters. */
    public static final int MAX_COMMAND = 200;

    /** The exit code of an {@link Kind#ARTIFACT} check whose file is not there (C4). */
    public static final int MISSING = 1;

    /** The exit code of one whose file is there, last written before the objective began: the change did not make it. */
    public static final int OLDER = 2;

    /** What was checked (C4). */
    public enum Kind {
        /** Tests ran. */
        TEST,
        /** The project was compiled or packaged. */
        BUILD,
        /** A static analyser, linter or style check ran. */
        ANALYSIS,
        /** The language servers were asked about the changed files. */
        DIAGNOSTICS,
        /** A file was looked for. */
        ARTIFACT,
        /** A newer build's kind: shown, and it meets nothing here. */
        OTHER;

        static Kind parse(@Nullable String name) {
            if (name == null || name.isBlank()) {
                return TEST; // what every index before C4 held
            }
            try {
                return valueOf(name.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                return OTHER;
            }
        }
    }

    /**
     * What the language servers said of the changed files (C4).
     *
     * @param errors how many errors
     * @param warnings how many warnings
     * @param fresh how many are new since the objective's base; {@link #UNKNOWN} when there is no base to compare with
     */
    public record Issues(int errors, int warnings, int fresh) {
        public static final int UNKNOWN = -1;
        public static final Issues NONE = new Issues(0, 0, UNKNOWN);

        public Issues {
            errors = Math.max(0, errors);
            warnings = Math.max(0, warnings);
            fresh = Math.max(UNKNOWN, fresh);
        }
    }

    /**
     * One test method of a run (C4), every case of a parameterized one together.
     *
     * @param className its class as the run gave it
     * @param method its name, with no parameters or case index
     */
    public record MethodResult(String className, String method, int passed, int failed) {
        public MethodResult {
            className = Objects.requireNonNull(className, "className").strip();
            method = Objects.requireNonNull(method, "method").strip();
        }

        /** Whether it is the method {@code check} ({@code ParserTest#parses}) names. */
        boolean named(String check) {
            int hash = check.indexOf('#');
            return hash > 0
                    && method.equals(check.substring(hash + 1))
                    && new ClassResult(className, 0, 0).named(check.substring(0, hash));
        }
    }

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
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(issues, "issues");
        methods = List.copyOf(methods.size() > MAX_METHODS ? methods.subList(0, MAX_METHODS) : methods);
    }

    /** One that ran in the lead's folder. */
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
            long staleAt,
            @Nullable FailBefore failBefore,
            Kind kind,
            Issues issues,
            List<MethodResult> methods,
            boolean output) {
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
                failBefore,
                kind,
                issues,
                methods,
                output,
                false);
    }

    /** A run of tests, with no method kept by name and no output. */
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
            long staleAt,
            @Nullable FailBefore failBefore) {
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
                failBefore,
                Kind.TEST,
                Issues.NONE,
                List.of(),
                false);
    }

    /**
     * An observed check that is no test run (C4): a build, static analysis, diagnostics or a file.
     *
     * @param checked how many files were looked at, for diagnostics; else 0
     * @param skipped how many could not be
     */
    public static Evidence check(
            Kind kind,
            String command,
            String folder,
            int exitCode,
            int checked,
            int skipped,
            Issues issues,
            WorkspaceRevision revision,
            boolean moved,
            long startedAt,
            long finishedAt) {
        return new Evidence(
                "",
                Source.OBSERVED,
                "",
                command,
                folder,
                false,
                exitCode,
                checked,
                0,
                skipped,
                List.of(),
                revision,
                moved,
                startedAt,
                finishedAt,
                false,
                0,
                null,
                kind,
                issues,
                List.of(),
                false);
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
        return failBefore == null && kind == Kind.TEST;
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

    /**
     * Whether it checked what {@code criterion} asks for: for tests, every test of the folder when it names none, else
     * that class or method; for a build or an analysis, the tasks it names, all of them, or any when it names none; for
     * diagnostics, the changed files; for an artifact, that file.
     */
    public boolean covers(Criterion criterion) {
        if (apart) {
            return false; // C8: it ran a role's files, which are not merged
        }
        String check = criterion.check();
        return switch (criterion.kind()) {
            case TEST -> testRun() && coversTests(check);
            case BUILD -> kind == Kind.BUILD && ranTasks(check);
            case ANALYSIS -> kind == Kind.ANALYSIS && ranTasks(check);
            case DIAGNOSTICS ->
                kind == Kind.DIAGNOSTICS && (!Criterion.NEW_ISSUES.equals(check) || issues.fresh() != Issues.UNKNOWN);
            case ARTIFACT -> kind == Kind.ARTIFACT && command.equals(check);
            case MANUAL, COVERAGE, REVIEW -> false;
        };
    }

    /** Whether what {@code criterion} asks for passed in it (see {@link #covers}). */
    public boolean passed(Criterion criterion) {
        if (!covers(criterion)) {
            return false;
        }
        return switch (criterion.kind()) {
            case TEST -> passedTests(criterion.check());
            case DIAGNOSTICS ->
                exitCode == 0
                        && (Criterion.NEW_ISSUES.equals(criterion.check())
                                ? issues.fresh() == 0
                                : issues.errors() == 0);
            default -> exitCode == 0;
        };
    }

    private boolean coversTests(String check) {
        if (check.isEmpty()) {
            return whole;
        }
        return check.indexOf('#') > 0
                ? methods.stream().anyMatch(m -> m.named(check))
                : classes.stream().anyMatch(c -> c.named(check));
    }

    private boolean passedTests(String check) {
        if (check.isEmpty()) {
            return passedAll();
        }
        return check.indexOf('#') > 0
                ? methods.stream().filter(m -> m.named(check)).allMatch(m -> m.failed() == 0 && m.passed() > 0)
                : classes.stream().filter(c -> c.named(check)).allMatch(c -> c.failed() == 0 && c.passed() > 0);
    }

    /**
     * Whether its command ran every task {@code check} names, or anything when it names none, and as much of the project:
     * a build of some modules alone ({@code -pl core}) is no build of the project.
     */
    private boolean ranTasks(String check) {
        List<String> ran = List.of(command.split("\\s+"));
        List<String> asked = check.isEmpty() ? List.of() : List.of(check.split("\\s+"));
        return ran.containsAll(asked) && parts(ran).equals(parts(asked));
    }

    /** The words of a build's command line that make it build a part of the project. */
    private static Set<String> parts(List<String> words) {
        Set<String> out = new HashSet<>();
        for (String w : words) {
            if (PART.matcher(w).matches()) {
                out.add(w);
            }
        }
        return out;
    }

    /**
     * Maven's {@code -pl}, {@code -rf}; Gradle's {@code :app:assemble}, {@code -p} and {@code -x}; npm's and Cargo's
     * {@code --workspace=a}, {@code --package}. (Cargo's bare {@code --workspace} is every part.)
     */
    private static final Pattern PART = Pattern.compile("-pl.*|--projects.*|-rf.*|--resume-from.*|-p|--project-dir.*"
            + "|-x|--exclude-task.*|-w|--workspace=.*|--package.*|:[\\w.-]+(:[\\w.-]+)*");

    /** How many tests failed in it of what {@code check} names: a class, a method, or every test for none. */
    public int failedOf(String check) {
        if (check.isEmpty()) {
            return failed;
        }
        return check.indexOf('#') > 0
                ? methods.stream()
                        .filter(m -> m.named(check))
                        .mapToInt(MethodResult::failed)
                        .sum()
                : classes.stream()
                        .filter(c -> c.named(check))
                        .mapToInt(ClassResult::failed)
                        .sum();
    }

    /**
     * This run with the methods worth keeping by name (C4): every one when it ran few, else those that failed and those
     * {@code checks} name, so a run of thousands of tests does not fill the index. A method named by a criterion later
     * is then not known to have run: it waits for the next run.
     */
    public Evidence keeping(Collection<String> checks) {
        if (methods.size() <= KEEP_ALL_METHODS) {
            return this;
        }
        List<MethodResult> kept = new ArrayList<>();
        for (MethodResult m : methods) {
            if (checks.stream().anyMatch(m::named)) {
                kept.add(m);
            }
        }
        for (MethodResult m : methods) {
            if (kept.size() >= KEEP_ALL_METHODS) {
                break;
            }
            if (m.failed() > 0 && !kept.contains(m)) {
                kept.add(m);
            }
        }
        return with(id, stale, staleAt, kept, output);
    }

    /** Whether {@code other} is the same run: one recorded twice is kept once. */
    public boolean sameRun(Evidence other) {
        return source == other.source
                && kind == other.kind
                && testRun() == other.testRun()
                && startedAt == other.startedAt
                && folder.equals(other.folder)
                && runId.equals(other.runId)
                && command.equals(other.command);
    }

    /** This evidence with id {@code value}. */
    public Evidence withId(String value) {
        return with(value, stale, staleAt, methods, output);
    }

    /** This evidence gone stale at {@code at}. */
    public Evidence staled(long at) {
        return with(id, true, at, methods, output);
    }

    /** This evidence with the end of its output kept, or not (C4). */
    public Evidence withOutput(boolean kept) {
        return with(id, stale, staleAt, methods, kept);
    }

    /** This run of tests with its methods by name (C4); trim them with {@link #keeping} before it is stored. */
    public Evidence withMethods(List<MethodResult> list) {
        return with(id, stale, staleAt, list, output);
    }

    /** This evidence in folder {@code key}, {@code nowApart} from the objective's files or not (C8). */
    Evidence in(String key, boolean nowApart) {
        return with(id, stale, staleAt, methods, output, key, nowApart);
    }

    private Evidence with(
            String newId, boolean nowStale, long nowStaleAt, List<MethodResult> newMethods, boolean hasOutput) {
        return with(newId, nowStale, nowStaleAt, newMethods, hasOutput, folder, apart);
    }

    private Evidence with(
            String newId,
            boolean nowStale,
            long nowStaleAt,
            List<MethodResult> newMethods,
            boolean hasOutput,
            String inFolder,
            boolean nowApart) {
        return new Evidence(
                newId,
                source,
                runId,
                command,
                inFolder,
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
                nowStale,
                nowStaleAt,
                failBefore,
                kind,
                issues,
                newMethods,
                hasOutput,
                nowApart);
    }
}
