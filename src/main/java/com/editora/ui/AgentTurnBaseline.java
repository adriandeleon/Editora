package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import com.editora.git.GitService;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * The last of the before-write layers (docs/ade-acp-v2.md §2, layer 4): the working tree of a session's own Git
 * worktree, kept as a tree object when a turn starts, so a file the agent changed with nothing announced (a shell
 * command, {@code sed -i}, a formatter) still has its text before the turn when the turn ends. Only for a linked
 * worktree, where the session's agent is the one who works (decision D4); never for your own checkout, where your
 * edits would pass for the agent's.
 *
 * <p>The tree is written through an index of its own, a copy of the worktree's index kept between turns, so git
 * hashes only the files that changed since: the worktree's own index, its stash and its refs are never touched.
 * Blocking git: every method off the FX thread.
 */
final class AgentTurnBaseline {

    /** Most files one turn's catch-up looks at: past it, a turn that rewrote the tree is left to the other layers. */
    static final int MAX_FILES = 200;

    /** Largest file whose text before is kept, as for a write through the editor. */
    static final long MAX_BYTES = com.editora.agent.AcpFsGuard.MAX_READ_BYTES;

    private final AdeWorktrees.Git git;
    private final Path top;
    private final Path scratch;
    private final Map<String, String> ownIndex;

    private AgentTurnBaseline(AdeWorktrees.Git git, Path top, Path scratch) {
        this.git = git;
        this.top = top;
        this.scratch = scratch;
        this.ownIndex = Map.of(
                "GIT_INDEX_FILE", scratch.resolve("index").toAbsolutePath().toString());
    }

    /**
     * The baseline of the linked worktree that holds {@code folder}, with its own index in a new scratch folder; null
     * when {@code folder} is in no linked worktree (your own checkout, or no repository) or git cannot say.
     */
    static @Nullable AgentTurnBaseline of(AdeWorktrees.Git git, Path folder) {
        ProcessRunner.Result where =
                git.run(folder, false, "rev-parse", "--show-toplevel", "--absolute-git-dir", "--git-common-dir");
        if (!where.ok()) {
            return null;
        }
        String[] lines = where.out().strip().split("\\R");
        if (lines.length < 3) {
            return null;
        }
        Path top = Path.of(lines[0]);
        Path gitDir = Path.of(lines[1]).normalize();
        Path common = top.resolve(lines[2]).normalize();
        if (gitDir.equals(common)) {
            return null; // the main checkout: not a session's own worktree
        }
        try {
            Path scratch = Files.createTempDirectory("editora-turn-baseline");
            Path index = gitDir.resolve("index");
            if (Files.isRegularFile(index)) {
                // Its stat cache: the first tree hashes only what changed since the worktree's last git command. With
                // its time, or a file changed in the index's second to a text as long keeps its old text.
                GitService.copyIndex(index, scratch.resolve("index"));
            }
            return new AgentTurnBaseline(git, top, scratch);
        } catch (IOException e) {
            return null;
        }
    }

    /** The worktree's top folder. */
    Path top() {
        return top;
    }

    /** The working tree now, new files included and ignored ones not, as a tree id; null when git failed. */
    @Nullable
    String tree() {
        ProcessRunner.Result added =
                git.run(top, true, ownIndex, GitService.guarded(java.util.List.of("add", "-A"), "."));
        if (!added.ok()) {
            return null;
        }
        ProcessRunner.Result tree = git.run(top, false, ownIndex, "write-tree");
        return tree.ok() && !tree.out().isBlank() ? tree.out().strip() : null;
    }

    /**
     * The files that differ between tree {@code before} and the working tree now, each with its text in
     * {@code before} ({@code \n} line ends; null for a file that is new since), at most {@link #MAX_FILES}. A binary
     * file, or one larger than {@link #MAX_BYTES}, is left out. Empty when git failed.
     */
    Map<Path, @Nullable String> changedSince(String before) {
        Map<Path, @Nullable String> out = new LinkedHashMap<>();
        String after = tree();
        if (after == null || after.equals(before)) {
            return out;
        }
        ProcessRunner.Result diff =
                git.run(top, false, "diff-tree", "-r", "-z", "--no-renames", "--name-status", before, after);
        if (!diff.ok()) {
            return out;
        }
        String[] fields = diff.out().split("\0");
        for (int i = 0; i + 1 < fields.length && out.size() < MAX_FILES; i += 2) {
            String status = fields[i].strip();
            String name = fields[i + 1];
            Path file = top.resolve(name).normalize();
            if (status.startsWith("A")) {
                out.put(file, null);
                continue;
            }
            ProcessRunner.Result size = git.run(top, false, "cat-file", "-s", before + ":" + name);
            if (!size.ok() || Long.parseLong(size.out().strip()) > MAX_BYTES) {
                continue;
            }
            ProcessRunner.Result blob = git.run(top, false, "cat-file", "blob", before + ":" + name);
            if (blob.ok() && blob.out().indexOf('\0') < 0) {
                out.put(file, blob.out().replace("\r\n", "\n"));
            }
        }
        return out;
    }

    /** Deletes the scratch folder and its index. */
    void close() {
        try (var files = Files.list(scratch)) {
            for (Path f : files.toList()) {
                Files.deleteIfExists(f);
            }
            Files.deleteIfExists(scratch);
        } catch (IOException | RuntimeException e) {
            scratch.toFile().deleteOnExit();
        }
    }
}
