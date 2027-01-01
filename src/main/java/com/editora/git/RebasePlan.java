package com.editora.git;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * An interactive rebase as the user arranged it — which commits, in which order, each picked, reworded, squashed,
 * fixed up or dropped — turned into what {@code git rebase -i} is given. No editor ever opens: the todo is written into
 * git's todo file by the {@code sequence.editor} itself ({@link #sequenceEditor}), a reword is a {@code pick} followed
 * by an {@code exec} that amends the commit with the new message, and a squash is a {@code fixup} followed by an amend
 * with the messages put together, so a {@code GIT_EDITOR} of the user's never starts in a process with no terminal.
 * Each amend is guarded to the commit it was written for ({@link #todo(List, boolean)}), so skipping that commit's
 * conflicted pick never amends another.
 * The commands are shell words and run where git runs (a remote host's {@code sh}, Git for Windows' too). Pure.
 */
public final class RebasePlan {

    private RebasePlan() {}

    /** What becomes of a commit. */
    public enum Action {
        PICK,
        REWORD,
        SQUASH,
        FIXUP,
        DROP;

        /** The key that sets it in the dialog, and the word {@code git rebase -i} uses: {@code p}, {@code r}, … */
        public char key() {
            return name().toLowerCase(Locale.ROOT).charAt(0);
        }

        /** The action whose {@link #key} is {@code c}, or null. */
        public static @Nullable Action forKey(char c) {
            for (Action a : values()) {
                if (a.key() == Character.toLowerCase(c)) {
                    return a;
                }
            }
            return null;
        }
    }

    /** A commit of the range: its hash, subject and whole message. */
    public record Commit(String hash, String subject, String message) {}

    /**
     * One row of the plan: a commit, what becomes of it, and its message: a reword's new one, or on a squash, the whole
     * message of the commit it is squashed into, in place of the messages put together so far (null puts them together).
     */
    public record Step(
            Commit commit, Action action, @Nullable String message) {

        public Step(Commit commit, Action action) {
            this(commit, action, null);
        }
    }

    /** Why the plan cannot run (a message key of {@code status.git.rebasePlan.*}), or null when it can. */
    public static @Nullable String problem(List<Step> steps) {
        boolean kept = false;
        for (Step step : steps) {
            switch (step.action()) {
                case DROP -> {}
                case SQUASH, FIXUP -> {
                    if (!kept) {
                        return "nothingToSquashInto"; // a squash needs a commit kept before it
                    }
                    if (step.action() == Action.SQUASH
                            && step.message() != null
                            && step.message().isBlank()) {
                        return "emptyMessage";
                    }
                }
                case REWORD -> {
                    if (step.message() == null || step.message().isBlank()) {
                        return "emptyMessage";
                    }
                    kept = true;
                }
                case PICK -> kept = true;
            }
        }
        return kept ? null : "nothingKept";
    }

    /** Whether {@code steps} change anything: every commit picked, in order, is the branch as it is. */
    public static boolean changesNothing(List<Step> steps, List<Commit> original) {
        if (steps.size() != original.size()) {
            return false;
        }
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).action() != Action.PICK || !steps.get(i).commit().equals(original.get(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * The todo {@code git rebase -i} runs, one line per command: {@code pick}, {@code fixup} and {@code drop} by hash,
     * and after a reworded or squashed commit an {@code exec} that amends it with its message, as on top of a base.
     */
    public static String todo(List<Step> steps) {
        return todo(steps, false);
    }

    /**
     * {@link #todo(List)}; {@code fromRoot} when the rebase runs {@code --root} (no base commit).
     *
     * <p>Each amend is guarded so that it only ever amends the commit it was written for. A {@code label} just before
     * that commit's {@code pick} names where HEAD stood, and the {@code exec} amends only when HEAD's parent is that
     * label: the pick made a commit there. When the pick stopped on a conflict and the user skipped it
     * ({@code git rebase --skip}), git drops the commit but still runs the {@code exec}; unguarded, it amended
     * whatever HEAD was then — the commit before, perhaps outside the range or already pushed. The first commit of a
     * {@code --root} rebase has no parent: there the guard is that HEAD moved off the label. git deletes its labels
     * ({@code refs/rewritten/}) when the rebase ends.
     */
    public static String todo(List<Step> steps, boolean fromRoot) {
        List<String> lines = new ArrayList<>();
        String message = null; // the kept commit's message, when it changes
        List<String> squashed = new ArrayList<>();
        int pickAt = -1; // the kept commit's pick line
        boolean first = true; // the kept commit is the first one kept
        boolean anyKept = false;
        int labels = 0;
        for (Step step : steps) {
            Commit c = step.commit();
            switch (step.action()) {
                case PICK, REWORD -> {
                    labels += amendIfChanged(lines, message, squashed, pickAt, labels, fromRoot && first);
                    first = !anyKept;
                    anyKept = true;
                    pickAt = lines.size();
                    lines.add("pick " + c.hash());
                    message = step.action() == Action.REWORD ? String.valueOf(step.message()) : c.message();
                    squashed.clear();
                    if (step.action() == Action.REWORD) {
                        squashed.add(""); // a marker: the message changed even with nothing squashed into it
                    }
                }
                case SQUASH -> {
                    lines.add("fixup " + c.hash());
                    if (step.message() == null) {
                        squashed.add(c.message());
                    } else {
                        message = step.message();
                        squashed.clear();
                        squashed.add(""); // a marker, as for a reword
                    }
                }
                case FIXUP -> lines.add("fixup " + c.hash());
                case DROP -> lines.add("drop " + c.hash());
            }
        }
        amendIfChanged(lines, message, squashed, pickAt, labels, fromRoot && first);
        return String.join("\n", lines) + "\n";
    }

    /** Adds the guarded amend of the kept commit picked at line {@code pickAt}, when its message changes: 1, else 0. */
    private static int amendIfChanged(
            List<String> lines,
            @Nullable String message,
            List<String> squashed,
            int pickAt,
            int labels,
            boolean rootCommit) {
        if (message == null || squashed.isEmpty() || pickAt < 0) {
            return 0;
        }
        StringBuilder all = new StringBuilder(message.strip());
        for (String m : squashed) {
            if (!m.isBlank()) {
                all.append("\n\n").append(m.strip());
            }
        }
        String label = LABEL_PREFIX + (labels + 1);
        lines.add(pickAt, "label " + label);
        lines.add("exec " + guardedAmend(label, rootCommit, all.toString()));
        return 1;
    }

    /** The prefix of the labels the todo sets ({@code refs/rewritten/editora-amend-1}, …). */
    static final String LABEL_PREFIX = "editora-amend-";

    /**
     * {@link #amend} only when HEAD is the commit picked after {@code label}: its parent is the label, or, for the
     * first commit of a {@code --root} rebase ({@code rootCommit}), HEAD has moved off the label. No double quote:
     * see {@link #printfQuoted}.
     */
    static String guardedAmend(String label, boolean rootCommit, String message) {
        String ref = "$(git rev-parse refs/rewritten/" + label + ")";
        String test = rootCommit
                ? "test x$(git rev-parse HEAD) != x" + ref
                : "test x$(git rev-parse -q --verify HEAD~1) = x" + ref;
        return "if " + test + "; then " + amend(message) + "; fi";
    }

    /** {@code git commit --amend} with {@code message}, as a shell command. */
    static String amend(String message) {
        return "printf '%b' " + printfQuoted(message + "\n") + " | git commit --amend --quiet -F -";
    }

    /**
     * The {@code sequence.editor} that writes {@code todo} into the file git hands it: git runs the editor through
     * {@code sh} with the todo file's path as its argument, so {@code printf … >} followed by that path replaces it.
     */
    public static String sequenceEditor(String todo) {
        return "printf '%b' " + printfQuoted(todo) + " >";
    }

    /**
     * {@code s} as one single-quoted shell word that {@code printf '%b'} turns back into {@code s}: a backslash doubled,
     * a line break written {@code \n} and a double quote written {@code \0042} (all undone by {@code %b}), a single
     * quote closed, escaped and reopened. No double quote is left in the word: on Windows the JDK passes one inside an
     * argument unescaped, and git.exe's command-line parsing drops it.
     */
    static String printfQuoted(String s) {
        String escaped = s.replace("\\", "\\\\")
                .replace("\n", "\\n")
                .replace("\r", "")
                .replace("\"", "\\0042")
                .replace("'", "'\\''");
        return "'" + escaped + "'";
    }

    /**
     * The {@code git} arguments that run {@code steps} on top of {@code base} (null: from the root commit), carrying
     * uncommitted changes across as a pull does.
     */
    public static String[] args(List<Step> steps, @Nullable String base) {
        List<String> args = new ArrayList<>(List.of(
                "-c",
                "sequence.editor=" + sequenceEditor(todo(steps, base == null)),
                "rebase",
                "-i",
                "--autostash",
                "--no-autosquash"));
        if (base == null) {
            args.add("--root");
        } else {
            args.add("--end-of-options");
            args.add(base);
        }
        return args.toArray(String[]::new);
    }

    /** The longest command line a rebase is given (Linux caps one argument at 128 KiB). */
    public static final int MAX_TODO = 100_000;

    /** The longest command line a rebase is given on Windows, which caps a whole command line at 32,767 chars. */
    public static final int MAX_TODO_WINDOWS = 30_000;

    /**
     * Whether {@link #args} for {@code steps} on {@code base} is too long to run: the arguments as they are passed,
     * the todo quoted for the shell twice over (a backslash or a quote can grow several times), measured against
     * {@link #MAX_TODO}, or {@link #MAX_TODO_WINDOWS} when git is started on Windows ({@code windows}).
     */
    public static boolean tooLong(List<Step> steps, @Nullable String base, boolean windows) {
        long length = 0;
        for (String arg : args(steps, base)) {
            length += arg.length() + 3; // a space between, and the quotes Windows may put around it
        }
        return length > (windows ? MAX_TODO_WINDOWS : MAX_TODO);
    }

    /**
     * The commits of {@code git log --reverse --format=%H%x1f%s%x1f%B%x1e}, oldest first. Pure.
     */
    public static List<Commit> parseLog(String out) {
        List<Commit> commits = new ArrayList<>();
        for (String record : out.split("\u001e")) {
            String r = record.strip();
            if (r.isEmpty()) {
                continue;
            }
            String[] f = r.split("\u001f", 3);
            if (f.length == 3) {
                commits.add(new Commit(f[0].strip(), f[1], f[2].strip()));
            }
        }
        return commits;
    }

    /** The {@code git log} arguments that list the commits after {@code base} (null: all of them), oldest first. */
    public static List<String> logArgs(@Nullable String base) {
        List<String> args = new ArrayList<>(List.of("log", "--reverse", "--no-color", "--format=%H%x1f%s%x1f%B%x1e"));
        args.add(base == null ? "HEAD" : base + "..HEAD");
        return args;
    }
}
