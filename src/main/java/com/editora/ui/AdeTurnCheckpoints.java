package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.git.GitService;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * A chat's turn checkpoints (docs/ade-harness-wants.md, H4): the files of the chat's Git repository as they were when
 * each turn started and ended, kept as Git trees under {@code refs/editora/turns/<chat>/<n>} (start) and {@code
 * <n>-end}. They cover what the change sets cannot see, whatever wrote it: an agent's shell ({@code sed -i}, a
 * codemod, {@code npm install}) or an ACP agent that writes to the disk itself. Rewind and the Diff pane's turn scope
 * fall back to them for any file the change sets do not know.
 *
 * <p>Each tree is written through an index of the chat's own ({@code GIT_INDEX_FILE}, in the repository's Git folder,
 * started from a copy of the repository's index so that {@code git add -A} only reads files whose size or time moved).
 * The repository's index, stash, branch and working tree are never touched. Ignored files are not covered. The refs
 * and the index go with the chat ({@link #removeAll}). A repository too wide to snapshot at every turn (the file
 * system's root, the home folder or one above it, or one holding Editora's own data: {@link #tooWide}) gets none.
 *
 * <p>Snapshots run one after another on the chat's own thread ({@link #snapshotLater}); every other method blocks on
 * git and is called off the FX thread.
 */
final class AdeTurnCheckpoints {

    private static final Logger LOG = Logger.getLogger(AdeTurnCheckpoints.class.getName());

    /** Where the turn refs live. */
    static final String PREFIX = "refs/editora/turns/";

    /** One file a turn changed, relative to nothing: {@code file} is absolute. */
    record Change(Path file, Kind kind) {}

    /** How a file differs between two checkpoints. */
    enum Kind {
        /** Not in the older tree: made since. */
        ADDED,
        /** In both, with other contents. */
        MODIFIED,
        /** In the older tree only: deleted since. */
        DELETED
    }

    private final AdeWorktrees.Git git;
    private final Path folder;
    private final String key;
    private final ExecutorService thread;
    private @Nullable Path top;
    private @Nullable Path index;
    private boolean noRepo;
    /** Whether the repository is too wide to snapshot ({@link #tooWide}): null until {@link #writeTree} asks. */
    private @Nullable Boolean wide;
    /** The home folder, as {@link #tooWide} reads it; null when the JVM names none. */
    private final @Nullable Path home;
    /** The folders Editora keeps its own data in, as {@link #tooWide} reads them. */
    private final List<Path> dataDirs;

    /** The checkpoints of chat {@code chatId}, whose agent works in {@code folder}. */
    AdeTurnCheckpoints(AdeWorktrees.Git git, Path folder, String chatId) {
        this(git, folder, chatId, userHome(), dataDirs(userHome(), System.getenv("EDITORA_HOME")));
    }

    /** As above, with the home folder and Editora's data folders named. */
    private AdeTurnCheckpoints(
            AdeWorktrees.Git git, Path folder, String chatId, @Nullable Path home, List<Path> dataDirs) {
        this.git = git;
        this.folder = folder.toAbsolutePath().normalize();
        this.key = safe(chatId);
        this.home = home;
        this.dataDirs = List.copyOf(dataDirs);
        this.thread = Executors.newSingleThreadExecutor(
                Thread.ofVirtual().name("ade-turn-checkpoints").factory());
    }

    /** {@code id} as one ref name component: anything but letters, digits, {@code -} and {@code _} becomes {@code _}. */
    static String safe(String id) {
        return id.replaceAll("[^A-Za-z0-9_-]", "_");
    }

    /** The ref of prompt turn {@code turn}'s start ({@code end} false) or end. Pure. */
    static String ref(String chatId, int turn, boolean end) {
        return PREFIX + safe(chatId) + "/" + turn + (end ? "-end" : "");
    }

    /** The folder the chat works in. */
    Path folder() {
        return folder;
    }

    /**
     * Snapshots the repository on the chat's thread, after any snapshot still running, keeping it as turn {@code
     * turn}'s start or end; completes with the tree, or null when there is no repository or git failed.
     */
    CompletableFuture<@Nullable String> snapshotLater(int turn, boolean end) {
        CompletableFuture<@Nullable String> done = new CompletableFuture<>();
        try {
            thread.execute(() -> {
                String tree = null;
                try {
                    tree = snapshot(turn, end);
                } catch (RuntimeException e) {
                    LOG.log(Level.FINE, "Turn checkpoint failed", e);
                }
                done.complete(tree);
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            done.complete(null); // the chat was closed
        }
        return done;
    }

    /**
     * Completes once every snapshot asked before it is kept: a file's History (T3 of docs/ade-ide-tools.md) opened as a
     * turn ends reads that turn's end. At once when the chat is closed.
     */
    CompletableFuture<@Nullable Void> settled() {
        CompletableFuture<@Nullable Void> done = new CompletableFuture<>();
        try {
            thread.execute(() -> done.complete(null));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            done.complete(null);
        }
        return done;
    }

    /** Snapshots the repository now and keeps it as turn {@code turn}'s start or end: the tree, or null. Blocking. */
    synchronized @Nullable String snapshot(int turn, boolean end) {
        String tree = writeTree();
        Path t = top();
        if (tree == null || t == null) {
            return null;
        }
        ProcessRunner.Result kept = git.run(t, false, "update-ref", ref(key, turn, end), tree);
        return kept.ok() ? tree : null;
    }

    /** The tree kept for turn {@code turn}'s start or end, or null when none is. Blocking. */
    @Nullable
    String tree(int turn, boolean end) {
        Path t = top();
        if (t == null) {
            return null;
        }
        ProcessRunner.Result r = git.run(t, false, "rev-parse", "--verify", "--quiet", ref(key, turn, end) + "^{tree}");
        return r.ok() && !r.out().isBlank() ? r.out().strip() : null;
    }

    /**
     * The files under the chat's folder that differ between tree {@code from} and tree {@code to} (null: the files
     * now, snapshotted without a ref). Blocking.
     */
    synchronized List<Change> changes(String from, @Nullable String to) {
        Path t = top();
        String now = to != null ? to : writeTree();
        if (t == null || now == null) {
            return List.of();
        }
        ProcessRunner.Result r = git.run(t, false, "diff-tree", "-r", "-z", "--no-renames", "--name-status", from, now);
        if (!r.ok()) {
            return List.of();
        }
        return parse(t, folder, r.out());
    }

    /** {@code git diff-tree -z --name-status} output as changes under {@code folder}, files against {@code top}. Pure. */
    static List<Change> parse(Path top, Path folder, String out) {
        List<Change> changes = new ArrayList<>();
        String[] parts = out.split("\0");
        for (int i = 0; i + 1 < parts.length; i += 2) {
            String status = parts[i].strip();
            if (status.isEmpty()) {
                i--; // a stray separator: realign on the next field
                continue;
            }
            Kind kind = switch (status.charAt(0)) {
                case 'A' -> Kind.ADDED;
                case 'D' -> Kind.DELETED;
                default -> Kind.MODIFIED;
            };
            Path file = top.resolve(parts[i + 1]).normalize();
            if (file.startsWith(folder)) {
                changes.add(new Change(file, kind));
            }
        }
        return changes;
    }

    /**
     * {@code file}'s text in tree {@code tree}: null when the tree has no such file, or it is not text (it holds a NUL
     * character). Blocking.
     */
    @Nullable
    String text(String tree, Path file) {
        Path t = top();
        if (t == null || !file.startsWith(t)) {
            return null;
        }
        String rel = t.relativize(file).toString().replace('\\', '/');
        ProcessRunner.Result r = git.run(t, false, "cat-file", "blob", tree + ":" + rel);
        if (!r.ok() || r.out().indexOf('\0') >= 0) {
            return null;
        }
        return r.out();
    }

    /** Deletes the chat's turn refs and its index, and stops its thread. Blocking. */
    synchronized void removeAll() {
        thread.shutdown();
        Path t = top();
        if (t == null) {
            return;
        }
        ProcessRunner.Result refs = git.run(t, false, "for-each-ref", "--format=%(refname)", PREFIX + key + "/");
        if (refs.ok()) {
            for (String ref : refs.out().split("\n")) {
                if (ref.startsWith(PREFIX + key + "/")) {
                    git.run(t, false, "update-ref", "-d", ref.strip());
                }
            }
        }
        Path own = index;
        if (own != null) {
            try {
                Files.deleteIfExists(own);
                Files.deleteIfExists(own.resolveSibling(own.getFileName() + ".lock"));
            } catch (IOException e) {
                LOG.log(Level.FINE, "Could not delete " + own, e);
            }
        }
    }

    /**
     * Makes worktree {@code worktree}'s files what checkpoint {@code tree} holds (Fork from here, H10): the files it
     * holds are written, the checkout's others removed, and the index is left at the worktree's commit, so what the
     * checkpoint changed shows as uncommitted changes. Ignored files are left alone. Null when done, else git's reason.
     * Off the FX thread.
     */
    static @Nullable String restoreInto(AdeWorktrees.Git git, Path worktree, String tree) {
        ProcessRunner.Result read = git.run(worktree, true, "read-tree", "-u", "--reset", tree);
        if (!read.ok()) {
            return read.err().strip();
        }
        ProcessRunner.Result reset = git.run(worktree, false, "reset", "-q");
        return reset.ok() ? null : reset.err().strip();
    }

    /** The JVM's home folder, or null when it names none. */
    private static @Nullable Path userHome() {
        String h = System.getProperty("user.home");
        return h == null || h.isBlank() ? null : Path.of(h);
    }

    /**
     * Where Editora keeps its data with no {@code --config-dir}: {@code ~/.editora}, {@code ~/.editora-dev}, and
     * {@code EDITORA_HOME} when set (as {@code ConfigManager.resolveConfigDir} picks among them). Pure.
     */
    static List<Path> dataDirs(@Nullable Path home, @Nullable String editoraHome) {
        List<Path> dirs = new ArrayList<>();
        if (home != null) {
            dirs.add(home.resolve(".editora"));
            dirs.add(home.resolve(".editora-dev"));
        }
        if (editoraHome != null && !editoraHome.isBlank()) {
            dirs.add(Path.of(editoraHome.strip()));
        }
        return dirs;
    }

    /**
     * Whether a repository whose top folder is {@code top} is too wide to snapshot at every turn: the file system's
     * root, the home folder or a folder above it, or a folder that holds one of Editora's {@code dataDirs}. A home
     * folder kept in Git (a dotfiles repository) makes every folder in it with no repository of its own a chat in
     * that one, and {@code git add -A} there would hash the whole home folder (caches, downloads, Editora's own data)
     * into it at each turn's start and end. Pure but for resolving links in paths that exist.
     */
    static boolean tooWide(Path top, @Nullable Path home, List<Path> dataDirs) {
        Path t = real(top);
        if (t.getParent() == null) {
            return true; // the file system's root
        }
        if (home != null && real(home).startsWith(t)) {
            return true; // the home folder, or a folder above it
        }
        for (Path d : dataDirs) {
            if (real(d).startsWith(t)) {
                return true;
            }
        }
        return false;
    }

    /** {@code p} with its links resolved when it exists, else only made absolute and normal. */
    private static Path real(Path p) {
        try {
            return p.toRealPath();
        } catch (IOException | RuntimeException e) {
            return p.toAbsolutePath().normalize();
        }
    }

    /** The repository's top folder, found once; null when the folder is in no repository. */
    private synchronized @Nullable Path top() {
        if (top != null || noRepo) {
            return top;
        }
        ProcessRunner.Result r = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (!r.ok() || r.out().isBlank()) {
            noRepo = true;
            return null;
        }
        // In the folder's spelling: the files Git names are compared with the folder's (a linked /var on macOS).
        top = AdeWorktrees.topAsFolderSpells(folder, Path.of(r.out().strip()));
        return top;
    }

    /**
     * Writes the working tree as a tree through the chat's own index, made on first use from a copy of the
     * repository's index (so later runs read only the files that moved): the tree, or null.
     */
    private @Nullable String writeTree() {
        Path t = top();
        if (t == null || wide(t)) {
            return null;
        }
        Path own = ownIndex(t);
        if (own == null) {
            return null;
        }
        Map<String, String> env = Map.of("GIT_INDEX_FILE", own.toString());
        ProcessRunner.Result added = git.run(t, true, env, GitService.guarded(List.of("add", "-A"), "."));
        ProcessRunner.Result tree = added.ok() ? git.run(t, false, env, "write-tree") : added;
        return tree.ok() && !tree.out().isBlank() ? tree.out().strip() : null;
    }

    /** Whether repository {@code t} is {@link #tooWide}, found once and logged once when it is. */
    private boolean wide(Path t) {
        Boolean w = wide;
        if (w == null) {
            w = tooWide(t, home, dataDirs);
            wide = w;
            if (w) {
                LOG.info("No turn checkpoints in " + t
                        + ": too wide (the root, the home folder or above, or Editora's data)");
            }
        }
        return w;
    }

    /** The chat's index file, in the repository's Git folder, started from a copy of its index; null on failure. */
    private @Nullable Path ownIndex(Path t) {
        if (index != null && Files.exists(index)) {
            return index;
        }
        ProcessRunner.Result where = git.run(t, false, "rev-parse", "--git-path", "editora-turns/" + key + ".index");
        ProcessRunner.Result theirs = git.run(t, false, "rev-parse", "--git-path", "index");
        if (!where.ok() || where.out().isBlank()) {
            return null;
        }
        Path own = t.resolve(where.out().strip()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(own.getParent());
            Path source = theirs.ok() ? t.resolve(theirs.out().strip()) : null;
            if (source != null && Files.isRegularFile(source)) {
                GitService.copyIndex(source, own); // with its time: see copyIndex
            } else {
                ProcessRunner.Result read =
                        git.run(t, false, Map.of("GIT_INDEX_FILE", own.toString()), "read-tree", "--empty");
                if (!read.ok()) {
                    return null;
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not make the turn index", e);
            return null;
        }
        index = own;
        return own;
    }
}
