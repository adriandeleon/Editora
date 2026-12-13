package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.git.GitSafety;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Commit…'s pure parts and its plan (docs/ade-worktrees.md, "Commit"; gap G3 of docs/ade-ccd-gaps-2026-12-11.md): the
 * message drafted from the session's title and last turn, the git it runs (never amend, never skip the hooks, literal
 * paths), and what the plan reads and refuses in real repositories.
 */
class AdeCommitTest {

    @TempDir
    Path dir;

    @Test
    void theDraftIsTheTitleThenTheLastTurnWrappedAndCutWithTheAgentsCommentGone() {
        String reply = "## Summary\n\nI fixed the **parser** so that a trailing comma no longer throws, and added a"
                + " regression test for it in ParserTest.\n\n```java\nint x = 1;\n```\n\n- one\n- two\n\n"
                + "<!-- editora:ask {\"question\": \"Commit?\", \"buttons\": []} -->";
        String draft = AdeCommit.draft("Fix the trailing comma in the parser", reply);
        String[] lines = draft.split("\n");
        assertEquals("Fix the trailing comma in the parser", lines[0]);
        assertEquals("", lines[1], "a blank line after the subject");
        for (String line : lines) {
            assertTrue(line.length() <= AdeCommit.SUBJECT, "wrapped: " + line);
        }
        assertFalse(draft.contains("editora:ask"), draft);
        assertFalse(draft.contains("**") || draft.contains("```") || draft.contains("## "), draft);
        assertTrue(draft.contains("Summary") && draft.contains("- one\n- two"), draft);
    }

    @Test
    void aLongTitleIsCutToSeventyTwoAndNoTitleTakesTheFirstSentence() {
        String title = "Make the very long session title that the user typed in the sidebar fit on the first line of"
                + " a commit";
        String draft = AdeCommit.draft(title, null);
        assertTrue(draft.length() <= AdeCommit.SUBJECT, draft);
        assertTrue(draft.endsWith("…"), draft);
        assertFalse(draft.contains("\n"), "no body without a summary");

        String untitled = AdeCommit.draft("  ", "Renamed the flag. Then updated the docs to match.");
        assertEquals("Renamed the flag.\n\nThen updated the docs to match.", untitled);
        assertEquals(tr("ade.back.commitMessage"), AdeCommit.draft("", null), "neither: the default message");
        assertEquals("Same", AdeCommit.draft("Same", "same"), "a body that only repeats the subject is left out");
        assertEquals("Fix it", AdeCommit.subject("  Fix it\n\nbody"));
    }

    @Test
    void theCommandsAddThenCommitOnlyThePathsLiterallyAndNeverAmendOrSkipHooks() {
        List<String[]> steps = AdeCommit.commands(List.of("a[1].txt", "-n.txt"), "Fix it");
        assertEquals(
                List.of(GitSafety.LITERAL_PATHSPECS, "add", "-A", "--", "a[1].txt", "-n.txt"), List.of(steps.get(0)));
        assertEquals(
                List.of(
                        GitSafety.LITERAL_PATHSPECS,
                        "commit",
                        "-q",
                        "-m",
                        "Fix it",
                        "--only",
                        "--",
                        "a[1].txt",
                        "-n.txt"),
                List.of(steps.get(1)));
        for (String[] step : steps) {
            List<String> args = List.of(step);
            assertFalse(args.contains("--amend") || args.contains("--no-verify") || args.contains("push"));
        }
    }

    @Test
    void aFailuresOutputKeepsBothStreams() {
        assertEquals(
                "error: hook\nlint: bad",
                AdeCommit.output(new ProcessRunner.Result(1, "lint: bad\n", "error: hook\n")));
        assertEquals("git exit 1", AdeCommit.output(new ProcessRunner.Result(1, "", "")));
    }

    @Test
    void thePlanListsNewChangedDeletedAndRenamedFilesAndRefusesWhatItCannotCommit() throws Exception {
        Path repo = repo();
        assertEquals(
                tr("ade.commit.nothing", "main"),
                AdeCommit.plan(AdeWorktrees.SYSTEM, repo).refusal(),
                "nothing to commit");
        write(repo, "a.txt", "changed\n");
        write(repo, "new dir/n.txt", "new\n");
        git(repo, "mv", "b.txt", "c.txt");
        AdeCommit.Plan plan = AdeCommit.plan(AdeWorktrees.SYSTEM, repo.resolve("new dir"));
        assertNull(plan.refusal());
        assertEquals("main", plan.branch());
        assertEquals(repo.toRealPath(), plan.top().toRealPath());
        assertEquals(
                List.of("a.txt", "b.txt", "c.txt", "new dir/n.txt"),
                plan.paths().stream().sorted().toList(),
                "a rename is its two paths, so both are committed");
        for (AdeCommit.Change c : plan.changes()) {
            String what = switch (c.path()) {
                case "a.txt" -> tr("ade.commit.modified");
                case "b.txt" -> tr("ade.commit.deleted");
                default -> tr("ade.commit.added");
            };
            assertEquals(what, c.what(), c.toString());
        }
        assertNull(AdeCommit.changedSince(AdeWorktrees.SYSTEM, plan, List.of("a.txt")));
        git(repo, "checkout", "-q", "--", "a.txt");
        assertEquals(
                tr("ade.commit.changedSinceAsked", "main"),
                AdeCommit.changedSince(AdeWorktrees.SYSTEM, plan, List.of("a.txt")),
                "a.txt is no longer changed");

        git(repo, "switch", "-q", "--detach");
        assertEquals(
                tr("ade.commit.noBranch", repo.toRealPath().toString()),
                AdeCommit.plan(AdeWorktrees.SYSTEM, repo).refusal());
        Path outside = Files.createDirectories(dir.resolve("plain"));
        assertNotNull(AdeCommit.plan(AdeWorktrees.SYSTEM, outside).refusal(), "no repository");
    }

    @Test
    void aConflictToResolveRefuses() throws Exception {
        Path repo = repo();
        git(repo, "switch", "-q", "-c", "other");
        write(repo, "a.txt", "other\n");
        git(repo, "commit", "-q", "-am", "other");
        git(repo, "switch", "-q", "main");
        write(repo, "a.txt", "main\n");
        git(repo, "commit", "-q", "-am", "main");
        new ProcessBuilder("git", "merge", "-q", "other")
                .directory(repo.toFile())
                .start()
                .waitFor();
        String why = AdeCommit.plan(AdeWorktrees.SYSTEM, repo).refusal();
        assertEquals(tr("ade.commit.conflicts", "a.txt"), why);
    }

    private Path repo() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        write(repo, "a.txt", "one\n");
        write(repo, "b.txt", "b\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    static void write(Path root, String rel, String text) throws Exception {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text, StandardCharsets.UTF_8);
    }
}
