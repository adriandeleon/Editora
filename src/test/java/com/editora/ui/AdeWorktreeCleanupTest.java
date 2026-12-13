package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What Clean Up Worktrees… lists and decides (G15 of docs/ade-ccd-gaps-2026-12-11.md; docs/ade-worktrees.md,
 * "Cleaning up"), against real repositories: every agent worktree of every repository the catalog or the IDE knows,
 * with its session or none; which are ticked when the list opens; which can never be ticked and why; the sizes, and a
 * measuring that stops when cancelled. {@link AdeWorktreeCleanupFxTest} drives the dialog.
 */
class AdeWorktreeCleanupTest {

    @TempDir
    Path dir;

    private static final AdeWorktrees.State CLEAN = new AdeWorktrees.State(true, false, 0, 0);
    private static final AdeWorktrees.State DIRTY = new AdeWorktrees.State(true, false, 2, 0);
    private static final AdeWorktrees.State GONE = new AdeWorktrees.State(true, true, 0, 0);

    private Path repo(String name) throws Exception {
        Path repo = Files.createDirectories(dir.resolve(name));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    /** A session worktree of {@code repo} named {@code name}, and its record. */
    private static SessionRecord session(Path repo, String name, long updated) {
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, name, name, null).made();
        assertNotNull(made, name);
        return SessionRecord.create("claude", repo.toString(), name, updated)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }

    private static AdeWorktreeCleanup.@Nullable Found named(List<AdeWorktreeCleanup.Found> found, String name) {
        return found.stream()
                .filter(f -> f.top().getFileName().toString().equals(name))
                .findFirst()
                .orElse(null);
    }

    private static AdeWorktreeCleanup.Found found(@Nullable SessionRecord r) {
        Path p = Path.of("/tmp/x-agent-y");
        return new AdeWorktreeCleanup.Found(p, Path.of("/tmp/x"), "agent/y", r, p, "main");
    }

    private static SessionRecord record() {
        return SessionRecord.create("claude", "/tmp/x", "t", 1).withWorktree("/tmp/x-agent-y", "agent/y", "main");
    }

    @Test
    void everyAgentWorktreeOfEveryKnownRepositoryIsListedOnceWithItsSessionOrNone() throws Exception {
        Path repo = repo("repo");
        Path other = repo("other"); // known only as an IDE project
        SessionRecord kept = session(repo, "kept", 10);
        SessionRecord older = SessionRecord.create("claude", repo.toString(), "older", 5)
                .withWorktree(kept.worktreeFolder(), kept.branch(), "main"); // the same worktree, an older record
        SessionRecord deleted = session(repo, "deleted", 20); // its record is gone from the catalog
        Path orphan = Path.of(deleted.worktreeFolder());
        AdeWorktrees.Made ide = AdeWorktrees.create(AdeWorktrees.SYSTEM, other, "ide", "ide", null)
                .made();
        assertNotNull(ide);
        git(
                repo,
                "worktree",
                "add",
                "-q",
                "-b",
                "feature",
                dir.resolve("repo-feature").toString());
        SessionRecord vanished = session(repo, "vanished", 30);
        git(repo, "worktree", "remove", "--force", vanished.worktreeFolder());

        List<AdeWorktreeCleanup.Found> found = AdeWorktreeCleanup.find(
                AdeWorktrees.SYSTEM, List.of(older, kept, vanished), List.of(other, repo), () -> false);

        AdeWorktreeCleanup.Found k = named(found, "repo-agent-kept");
        assertNotNull(k, "a session's worktree: " + found);
        assertEquals(kept, k.record(), "the newest record that works there");
        assertEquals("agent/kept", k.branch());
        assertEquals(AdeWorktrees.real(repo), k.repo());
        AdeWorktreeCleanup.Found o = named(found, orphan.getFileName().toString());
        assertNotNull(o, "an agent worktree with no session");
        assertNull(o.record());
        assertEquals("main", o.base(), "measured against the branch the repository is on");
        assertTrue(
                AdeWorktreeCleanup.read(AdeWorktrees.SYSTEM, o).state().clean(),
                "a fresh agent branch with no session holds nothing: main's commits are not its work");
        AdeWorktreeCleanup.Found i = named(found, "other-agent-ide");
        assertNotNull(i, "a repository known only as an IDE project is looked in too");
        assertNull(named(found, "repo-feature"), "a worktree Editora did not make is not listed");
        AdeWorktreeCleanup.Found v = named(found, "repo-agent-vanished");
        assertNotNull(v, "a session's worktree whose folder is gone is listed, to drop it from the record");
        assertEquals(vanished, v.record());
        assertEquals(4, found.size(), "each once: " + found);

        assertTrue(AdeWorktreeCleanup.read(AdeWorktrees.SYSTEM, v).state().gone());
        AdeWorktreeCleanup.Read read = AdeWorktreeCleanup.read(AdeWorktrees.SYSTEM, k);
        assertTrue(read.state().clean());
        assertTrue(read.lastChange() >= 1000, "the HEAD commit's time");

        assertEquals(
                List.of(),
                AdeWorktreeCleanup.find(AdeWorktrees.SYSTEM, List.of(kept), List.of(repo), () -> true),
                "cancelled before the first repository: nothing");
    }

    @Test
    void theListingIsParsedFromGitsPorcelainOutput() {
        List<AdeWorktreeCleanup.Entry> entries = AdeWorktreeCleanup.parse("""
                worktree /r
                HEAD 1111
                branch refs/heads/main

                worktree /r-agent-a
                HEAD 2222
                branch refs/heads/agent/a

                worktree /r-agent-b
                HEAD 3333
                detached
                """);
        assertEquals(3, entries.size());
        assertEquals("main", entries.get(0).branch());
        assertEquals("agent/a", entries.get(1).branch());
        assertNull(entries.get(2).branch(), "a detached HEAD has no branch");
    }

    @Test
    void onlyAnArchivedOrGoneSessionsWorktreeThatHoldsNothingIsTickedForYou() {
        SessionRecord active = record();
        SessionRecord archived = record().withArchived(true);
        AdeWorktreeCleanup.Read clean = new AdeWorktreeCleanup.Read(CLEAN, 0);
        AdeWorktreeCleanup.Read dirty = new AdeWorktreeCleanup.Read(DIRTY, 0);
        AdeWorktreeCleanup.Read gone = new AdeWorktreeCleanup.Read(GONE, 0);
        assertTrue(AdeWorktreeCleanup.preselected(found(archived), clean, null));
        assertTrue(AdeWorktreeCleanup.preselected(found(null), clean, null), "no session: deleted");
        assertTrue(AdeWorktreeCleanup.preselected(found(archived), gone, null), "nothing left to lose");
        assertFalse(AdeWorktreeCleanup.preselected(found(archived), dirty, null), "work is never ticked for you");
        assertFalse(AdeWorktreeCleanup.preselected(found(active), clean, null), "a session in the list keeps it");
        assertFalse(AdeWorktreeCleanup.preselected(found(null), null, null), "not read yet");
        assertFalse(AdeWorktreeCleanup.preselected(found(archived), clean, AdeWorktreeCleanup.Blocked.UNSAVED));
        assertFalse(
                AdeWorktreeCleanup.preselected(
                        found(archived),
                        new AdeWorktreeCleanup.Read(new AdeWorktrees.State(true, false, 0, 0, 0, true), 0),
                        null),
                "off its branch: never");
    }

    @Test
    void aPinnedRunningBusyOrIdeHeldWorktreeCannotBeTicked() {
        SessionRecord r = record();
        AdeWorktreeFlow.Uses none = AdeWorktreeFlow.Uses.NONE;
        assertNull(AdeWorktreeCleanup.blocked(found(r), Set.of(), none, Set.of()));
        assertNull(AdeWorktreeCleanup.blocked(found(null), Set.of(), none, Set.of()));
        assertEquals(
                AdeWorktreeCleanup.Blocked.PINNED,
                AdeWorktreeCleanup.blocked(found(r.withPinned(true)), Set.of(), none, Set.of()));
        assertEquals(
                AdeWorktreeCleanup.Blocked.RUNNING,
                AdeWorktreeCleanup.blocked(found(r), Set.of(r.id()), none, Set.of()),
                "its agent is live in a window");
        assertEquals(
                AdeWorktreeCleanup.Blocked.RUNNING,
                AdeWorktreeCleanup.blocked(
                        found(r.withStatus(SessionRecord.Status.WORKING)), Set.of(), none, Set.of()));
        assertEquals(
                AdeWorktreeCleanup.Blocked.BUSY, AdeWorktreeCleanup.blocked(found(r), Set.of(), none, Set.of(r.id())));
        AdeWorktreeFlow.Uses ide = new AdeWorktreeFlow.Uses() {
            @Override
            public boolean ideWindowOn(Path folder) {
                return true;
            }
        };
        assertEquals(
                AdeWorktreeCleanup.Blocked.IDE_WINDOW,
                AdeWorktreeCleanup.blocked(found(null), Set.of(), ide, Set.of()));
        AdeWorktreeFlow.Uses unsaved = new AdeWorktreeFlow.Uses() {
            @Override
            public List<Path> unsaved(Path folder) {
                return List.of(folder.resolve("a.txt"));
            }
        };
        assertEquals(
                AdeWorktreeCleanup.Blocked.UNSAVED,
                AdeWorktreeCleanup.blocked(found(null), Set.of(), unsaved, Set.of()));
        for (AdeWorktreeCleanup.Blocked b : AdeWorktreeCleanup.Blocked.values()) {
            assertFalse(b.reason().startsWith("ade."), "a tooltip that says why: " + b);
        }
        assertEquals(AdeWorktreeCleanup.Session.PINNED, AdeWorktreeCleanup.sessionOf(r.withPinned(true), Set.of()));
        assertEquals(AdeWorktreeCleanup.Session.ARCHIVED, AdeWorktreeCleanup.sessionOf(r.withArchived(true), Set.of()));
        assertEquals(AdeWorktreeCleanup.Session.ACTIVE, AdeWorktreeCleanup.sessionOf(r, Set.of()));
        assertEquals(AdeWorktreeCleanup.Session.NONE, AdeWorktreeCleanup.sessionOf(null, Set.of()));
    }

    @Test
    void theSizeCountsEveryFileAndStopsWhenCancelled() throws Exception {
        Path top = Files.createDirectories(dir.resolve("wt/sub"));
        Files.write(top.resolve("a.bin"), new byte[1500]);
        Files.write(dir.resolve("wt/b.bin"), new byte[500]);
        assertEquals(2000, AdeWorktreeCleanup.size(dir.resolve("wt"), () -> false));
        assertEquals(0, AdeWorktreeCleanup.size(dir.resolve("gone"), () -> false), "a folder that is gone");
        AtomicInteger asked = new AtomicInteger();
        assertEquals(-1, AdeWorktreeCleanup.size(dir.resolve("wt"), () -> asked.incrementAndGet() > 2));
        assertEquals("2.0 KB", AdeWorktreeCleanup.bytes(2000));
        assertEquals("999 B", AdeWorktreeCleanup.bytes(999));
        assertEquals("340 MB", AdeWorktreeCleanup.bytes(340_000_000L));
        assertEquals("1.2 GB", AdeWorktreeCleanup.bytes(1_200_000_000L));
        assertEquals("…", AdeWorktreeCleanup.bytes(-1));
    }

    @Test
    void whatWouldGoNamesTheWorkAndUpToThreeIgnoredFiles() {
        assertEquals("", AdeWorktreeCleanup.wouldGo(CLEAN));
        assertEquals(tr("ade.cleanup.gone"), AdeWorktreeCleanup.wouldGo(GONE));
        assertEquals(AdeWorktreeFlow.holds(DIRTY), AdeWorktreeCleanup.wouldGo(DIRTY));
        AdeWorktrees.State ignored =
                new AdeWorktrees.State(true, false, 0, 0, 0, false, List.of(".env", "build/", "x.log", "y.log"));
        assertEquals(tr("ade.cleanup.ignored", ".env, build/, x.log, …"), AdeWorktreeCleanup.wouldGo(ignored));
        assertTrue(ignored.clean(), "ignored files alone do not stop the tick");
    }

    @Test
    void aWorktreeWithNoSessionGoesThroughARecordMadeForIt() {
        AdeWorktreeCleanup.Found f = found(null);
        SessionRecord r = AdeWorktreeCleanup.recordFor(f, 7);
        assertEquals(f.folder().toString(), r.worktreeFolder());
        assertEquals("agent/y", r.branch());
        SessionRecord own = record();
        assertEquals(own, AdeWorktreeCleanup.recordFor(found(own), 7));
    }
}
