package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What Clean Up Worktrees… lists (G15 of docs/ade-ccd-gaps-2026-12-11.md; docs/ade-worktrees.md, "Cleaning up"):
 * every agent worktree Editora made, across projects, with its session, what it holds and how much disk it takes, and
 * which may be removed. The finding and measuring are blocking ({@link #find}, {@link #read}, {@link #size}), for a
 * thread off FX; the decisions are pure.
 *
 * <p>An agent worktree is one {@code git worktree list} names beside a repository the catalog or the IDE knows, in a
 * {@code <repository>-agent-<name>} folder ({@link AgentWorktrees#placeNamed}) or on an {@code agent/…} branch, and
 * every worktree folder a session record names, even when its folder is gone.
 */
final class AdeWorktreeCleanup {

    /** What a worktree's session is doing, as the list's State column says it. */
    enum Session {
        /** No session in the catalog works there: it was deleted, or the worktree is an IDE worktree chat's. */
        NONE,
        /** Its session is archived. */
        ARCHIVED,
        /** Its session is pinned: listed, never ticked. */
        PINNED,
        /** Its session runs (a turn, a question, or its agent live in a window): listed, never ticked. */
        RUNNING,
        /** Its session is in the list, not running. */
        ACTIVE;

        /** The words the list shows. */
        String label() {
            return tr("ade.cleanup.session." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /**
     * A worktree found: its own top folder, the repository it belongs to (its main working tree, or the project folder
     * when git could not say), its branch (null on a detached HEAD or unknown), and the session that works there
     * (null for none). {@code folder} is where the session works: {@code top}, or a folder in it for a project that is a
     * subfolder of its repository. {@code base} is the branch its work is measured against: its session's base, or,
     * for a worktree with no session, the branch the repository's main working tree is on (else every commit of the
     * branch would count as unpushed work); null when neither is known.
     */
    record Found(
            Path top,
            Path repo,
            @Nullable String branch,
            @Nullable SessionRecord record,
            Path folder,
            @Nullable String base) {}

    /** One worktree's git side: what removing it would lose, and when it last changed (epoch ms; 0 unknown). */
    record Read(AdeWorktrees.State state, long lastChange) {}

    /** Why a worktree cannot be ticked, or null when it can. */
    enum Blocked {
        PINNED,
        RUNNING,
        IDE_WINDOW,
        UNSAVED,
        BUSY;

        /** The tooltip that says why. */
        String reason() {
            return tr("ade.cleanup.blocked." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private AdeWorktreeCleanup() {}

    /**
     * The agent worktrees of the repositories {@code records} and {@code roots} (the IDE's projects) are in, each once,
     * newest record first where two name one. Stops early, with what it has, once {@code cancelled}. Blocking: a {@code
     * git worktree list} per repository, and a few {@code stat}s per folder.
     */
    static List<Found> find(
            AdeWorktrees.Git git, List<SessionRecord> records, Collection<Path> roots, BooleanSupplier cancelled) {
        Set<Path> folders = new LinkedHashSet<>();
        for (SessionRecord r : records) {
            Path p = AdeProjects.pathOf(r.projectFolder());
            if (p != null) {
                folders.add(p.toAbsolutePath().normalize());
            }
        }
        for (Path root : roots) {
            folders.add(root.toAbsolutePath().normalize());
        }
        Map<SessionRecord, Path> worktrees = worktreesOf(records);
        Map<Path, Found> out = new LinkedHashMap<>();
        Set<Path> listedRepos = new LinkedHashSet<>();
        for (Path folder : folders) {
            if (cancelled.getAsBoolean()) {
                return List.copyOf(out.values());
            }
            if (!Files.isDirectory(folder) || !AdeWorktrees.inGitRepo(folder)) {
                continue;
            }
            ProcessRunner.Result list = git.run(folder, false, "worktree", "list", "--porcelain");
            if (!list.ok()) {
                continue;
            }
            List<Entry> entries = parse(list.out());
            if (entries.isEmpty() || !listedRepos.add(entries.getFirst().path())) {
                continue; // a second folder of a repository listed already
            }
            Path main = AdeWorktrees.real(entries.getFirst().path());
            String mainBranch = entries.getFirst().branch();
            String agentPrefix = (main.getFileName() == null ? "repo" : main.getFileName()) + "-agent-";
            for (Entry e : entries.subList(1, entries.size())) {
                Path top = AdeWorktrees.real(e.path());
                String name = top.getFileName() == null ? "" : top.getFileName().toString();
                SessionRecord r = owner(worktrees, top);
                if (r != null || name.startsWith(agentPrefix) || AgentWorktrees.isAgentBranch(e.branch())) {
                    out.putIfAbsent(top, found(top, main, e.branch(), r, mainBranch));
                }
            }
        }
        // A session's worktree no listing named: its folder is gone, or its repository was not reached.
        for (Map.Entry<SessionRecord, Path> e : worktrees.entrySet()) {
            SessionRecord r = e.getKey();
            Path w = e.getValue();
            if (out.keySet().stream().noneMatch(w::startsWith)) {
                Path repo = AdeProjects.pathOf(r.projectFolder());
                out.putIfAbsent(w, new Found(w, repo == null ? w : repo, r.branch(), r, w, r.baseBranch()));
            }
        }
        return List.copyOf(out.values());
    }

    private static Found found(
            Path top, Path repo, @Nullable String branch, @Nullable SessionRecord r, @Nullable String mainBranch) {
        Path folder = top;
        if (r != null && r.worktreeFolder() != null) {
            Path p = AdeProjects.pathOf(r.worktreeFolder());
            if (p != null) {
                folder = p.toAbsolutePath().normalize();
            }
        }
        return new Found(
                top,
                repo,
                branch != null ? branch : r == null ? null : r.branch(),
                r,
                folder,
                r != null ? r.baseBranch() : mainBranch);
    }

    /**
     * Each record's worktree folder that has one, as a real path (macOS's {@code /var} is {@code /private/var} to
     * git), resolved once. Blocking.
     */
    static Map<SessionRecord, Path> worktreesOf(List<SessionRecord> records) {
        Map<SessionRecord, Path> out = new LinkedHashMap<>();
        for (SessionRecord r : records) {
            String wt = r.worktreeFolder();
            Path p = wt == null || wt.isBlank() ? null : AdeProjects.pathOf(wt);
            if (p != null) {
                out.put(r, AdeWorktrees.real(p));
            }
        }
        return out;
    }

    /** The newest record whose worktree ({@link #worktreesOf}) is {@code top} or a folder in it; null for none. */
    static @Nullable SessionRecord owner(Map<SessionRecord, Path> worktrees, Path top) {
        SessionRecord best = null;
        for (Map.Entry<SessionRecord, Path> e : worktrees.entrySet()) {
            SessionRecord r = e.getKey();
            if (e.getValue().startsWith(top) && (best == null || r.updatedAt() > best.updatedAt())) {
                best = r;
            }
        }
        return best;
    }

    /** A {@code git worktree list --porcelain} entry: its folder and branch (null when detached or bare). */
    record Entry(Path path, @Nullable String branch) {}

    /** The entries of {@code git worktree list --porcelain}, the main working tree first. Pure. */
    static List<Entry> parse(String porcelain) {
        List<Entry> out = new ArrayList<>();
        Path path = null;
        String branch = null;
        for (String line : (porcelain + "\n\n").split("\n", -1)) {
            String l = line.strip();
            if (l.isEmpty()) {
                if (path != null) {
                    out.add(new Entry(path, branch));
                }
                path = null;
                branch = null;
            } else if (l.startsWith("worktree ")) {
                Path p = AdeProjects.pathOf(l.substring("worktree ".length()));
                path = p == null ? null : p.toAbsolutePath().normalize();
            } else if (l.startsWith("branch ")) {
                String ref = l.substring("branch ".length());
                branch = ref.startsWith("refs/heads/") ? ref.substring("refs/heads/".length()) : ref;
            }
        }
        return out;
    }

    /**
     * What {@code f} holds and when it last changed: its session's last turn, or its HEAD's commit time, whichever is
     * newer. Blocking: {@link AdeWorktrees#state} and one {@code git log}.
     */
    static Read read(AdeWorktrees.Git git, Found f) {
        String branch = f.branch() == null ? "HEAD" : f.branch();
        SessionRecord r = f.record();
        AdeWorktrees.State state = AdeWorktrees.state(git, f.folder(), branch, f.base());
        long last = r == null ? 0 : r.updatedAt();
        if (!state.gone()) {
            ProcessRunner.Result log = git.run(f.top(), false, "log", "-1", "--format=%ct", "HEAD");
            if (log.ok()) {
                try {
                    last = Math.max(last, Long.parseLong(log.out().strip()) * 1000);
                } catch (NumberFormatException e) {
                    // no commit time: the session's is all there is
                }
            }
        }
        return new Read(state, last);
    }

    /**
     * The bytes of the files under {@code top}, links not followed; -1 once {@code cancelled}, checked at every file,
     * and 0 for a folder that is gone. A file that cannot be read counts as nothing. Blocking.
     */
    static long size(Path top, BooleanSupplier cancelled) {
        if (!Files.isDirectory(top)) {
            return 0;
        }
        long[] total = {0};
        boolean[] stopped = {false};
        try {
            Files.walkFileTree(top, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    return stop() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (stop()) {
                        return FileVisitResult.TERMINATE;
                    }
                    if (attrs.isRegularFile()) {
                        total[0] += attrs.size();
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return stop() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                }

                private boolean stop() {
                    if (cancelled.getAsBoolean()) {
                        stopped[0] = true;
                    }
                    return stopped[0];
                }
            });
        } catch (IOException e) {
            return total[0];
        }
        return stopped[0] ? -1 : total[0];
    }

    /** What {@code r}'s session is doing; {@code live}: the ids of chats whose agent runs in a window. Pure. */
    static Session sessionOf(@Nullable SessionRecord r, Set<String> live) {
        if (r == null) {
            return Session.NONE;
        }
        if (AdeWorktreeCap.running(r, live)) {
            return Session.RUNNING;
        }
        if (r.pinned()) {
            return Session.PINNED;
        }
        return r.archived() ? Session.ARCHIVED : Session.ACTIVE;
    }

    /**
     * Why {@code f} cannot be ticked: its session is pinned or running, an IDE window is open on it or holds unsaved
     * edits in it, or a removal or restore of it runs; null when it can. Pure but for {@code uses}.
     */
    static @Nullable Blocked blocked(Found f, Set<String> live, AdeWorktreeFlow.Uses uses, Set<String> working) {
        SessionRecord r = f.record();
        Session s = sessionOf(r, live);
        if (s == Session.RUNNING || (r != null && uses.back(r, f.folder()))) {
            return Blocked.RUNNING;
        }
        if (s == Session.PINNED) {
            return Blocked.PINNED;
        }
        if (r != null && working.contains(r.id())) {
            return Blocked.BUSY;
        }
        if (uses.ideWindowOn(f.top())) {
            return Blocked.IDE_WINDOW;
        }
        if (!uses.unsaved(f.top()).isEmpty()) {
            return Blocked.UNSAVED;
        }
        return null;
    }

    /**
     * Whether {@code f} is ticked when the list opens: it can be ticked, its session is archived or gone, and removing
     * it loses nothing ({@link AdeWorktrees.State#clean}: no uncommitted file, no commit only it has, HEAD on its
     * branch). A worktree that holds work is never ticked for you. Pure.
     */
    static boolean preselected(Found f, @Nullable Read read, @Nullable Blocked blocked) {
        if (blocked != null || read == null) {
            return false;
        }
        SessionRecord r = f.record();
        boolean noSession = r == null || r.archived();
        return noSession && (read.state().gone() || read.state().clean());
    }

    /**
     * What removing {@code f} in {@code state} would take that its snapshot does not keep, or that only the snapshot
     * keeps: uncommitted files, commits only it has, commits off its branch, a state git could not read, and the
     * ignored files (up to three named). "" for nothing. Pure.
     */
    static String wouldGo(AdeWorktrees.State state) {
        if (state.gone()) {
            return tr("ade.cleanup.gone");
        }
        String holds = AdeWorktreeFlow.holds(state);
        List<String> ignored = state.ignored();
        if (ignored.isEmpty()) {
            return holds;
        }
        String names =
                String.join(", ", ignored.subList(0, Math.min(3, ignored.size()))) + (ignored.size() > 3 ? ", …" : "");
        String ign = tr("ade.cleanup.ignored", names);
        return holds.isEmpty() ? ign : holds + "; " + ign;
    }

    /** {@code bytes} as the list shows it (1.2 GB, 340 MB, 12 KB); "…" while not known (negative). Pure. */
    static String bytes(long bytes) {
        if (bytes < 0) {
            return "…";
        }
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        double v = bytes;
        int u = 0;
        while (v >= 1000 && u < units.length - 1) {
            v /= 1000;
            u++;
        }
        return u == 0 || v >= 100
                ? String.format(java.util.Locale.ROOT, "%d %s", Math.round(v), units[u])
                : String.format(java.util.Locale.ROOT, "%.1f %s", v, units[u]);
    }

    /**
     * The record a removal goes through for {@code f}: its session's, or, for a worktree with no session, one made for
     * it (a fresh id names its snapshot ref; nothing can reopen it, so the echo area names the ref). Pure.
     */
    static SessionRecord recordFor(Found f, long now) {
        SessionRecord r = f.record();
        if (r != null) {
            return r;
        }
        return SessionRecord.create("none", f.repo().toString(), "", now)
                .withWorktree(f.folder().toString(), f.branch(), f.base());
    }
}
