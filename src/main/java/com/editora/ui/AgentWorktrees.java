package com.editora.ui;

import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

/**
 * Where an AI Agent chat in a worktree of its own lives: a branch {@code agent/<name>} and a folder beside the
 * repository, {@code <repo>-agent-<name>}, the name made from the task's first words. Pure; unit-tested.
 */
final class AgentWorktrees {

    private AgentWorktrees() {}

    /** The prefix of every agent chat's branch: what tells an agent worktree from the user's own. */
    static final String BRANCH_PREFIX = "agent/";

    /** Most words, and most characters, of the task a name keeps. */
    static final int NAME_WORDS = 5;

    static final int NAME_CHARS = 40;

    /** A worktree for {@code task}: its name, branch and folder. */
    record Place(String name, String branch, Path folder) {}

    /**
     * The task's first words, lowercase, ASCII letters and digits joined by dashes ({@code "Fix the parser's
     * NPE!"} → {@code fix-the-parser-s-npe}); {@code "chat"} when nothing is left. Pure.
     */
    static String name(String task) {
        String plain = Normalizer.normalize(task == null ? "" : task, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        int words = 0;
        for (String w : plain.split("[^a-z0-9]+")) {
            if (w.isEmpty()) {
                continue;
            }
            if (words == NAME_WORDS || out.length() + w.length() + 1 > NAME_CHARS) {
                break;
            }
            if (out.length() > 0) {
                out.append('-');
            }
            out.append(w);
            words++;
        }
        return out.length() == 0 ? "chat" : out.toString();
    }

    /**
     * The place for {@code task} beside the repository at {@code root}: the first of {@code name}, {@code name-2},
     * … whose folder {@code taken} does not claim (a folder there, or a branch of that name). Pure.
     */
    static Place place(Path root, String task, Predicate<Place> taken) {
        Path repo = root.toAbsolutePath().normalize();
        Path parent = repo.getParent() == null ? repo : repo.getParent();
        String repoName =
                repo.getFileName() == null ? "repo" : repo.getFileName().toString();
        String base = name(task);
        for (int i = 1; ; i++) {
            String name = i == 1 ? base : base + "-" + i;
            Place p = new Place(name, BRANCH_PREFIX + name, parent.resolve(repoName + "-agent-" + name));
            if (!taken.test(p)) {
                return p;
            }
        }
    }

    /** Whether {@code branch} is an agent chat's ({@code agent/…}). Pure. */
    static boolean isAgentBranch(@Nullable String branch) {
        return branch != null && branch.startsWith(BRANCH_PREFIX) && branch.length() > BRANCH_PREFIX.length();
    }
}
