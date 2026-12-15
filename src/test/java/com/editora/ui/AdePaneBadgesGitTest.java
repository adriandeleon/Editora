package com.editora.ui;

import java.util.List;

import com.editora.git.GitOperation;
import com.editora.git.GitStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rail's Git badge ({@link AdePaneBadges#git}): what the session's repository waits for, from its status. */
class AdePaneBadgesGitTest {

    private static GitStatus status(
            String branch, String upstream, int ahead, int behind, GitStatus.FileEntry... files) {
        return new GitStatus(true, branch, upstream, ahead, behind, List.of(files));
    }

    private static AdePaneBadges.Badge badge(GitStatus status, GitOperation operation) {
        AdePaneBadges.Badge b = AdePaneBadges.git(status, operation);
        assertNotNull(b);
        return b;
    }

    @Test
    void conflictsComeFirstAsARedCount() {
        AdePaneBadges.Badge b = badge(
                status("main", "origin/main", 2, 0, new GitStatus.FileEntry("a.txt", 'U', 'U', null)),
                new GitOperation(GitOperation.Kind.MERGE, 0, 0, ""));
        assertEquals("1", b.text());
        assertEquals(AdePaneBadges.Tone.RED, b.tone());
        assertEquals("Conflicts: 1", b.said(), "in words, not by its colour alone");
    }

    @Test
    void anOperationInProgressIsAnAmberDot() {
        AdePaneBadges.Badge b =
                badge(status("main", "origin/main", 2, 0), new GitOperation(GitOperation.Kind.REBASE, 2, 5, ""));
        assertTrue(b.dot());
        assertEquals(AdePaneBadges.Tone.AMBER, b.tone());
        assertEquals("Rebase in progress: commit 2 of 5", b.said());
    }

    @Test
    void commitsToPushAndToPullAreCountedWithArrows() {
        AdePaneBadges.Badge push = badge(status("main", "origin/main", 3, 0), GitOperation.NONE);
        assertEquals("↑3", push.text());
        assertEquals(AdePaneBadges.Tone.ACCENT, push.tone());
        assertEquals("3 commits to push to origin/main", push.said());
        AdePaneBadges.Badge both = badge(status("main", "origin/main", 1, 2), GitOperation.NONE);
        assertEquals("↑1↓2", both.text());
        assertEquals(AdePaneBadges.Tone.AMBER, both.tone(), "diverged: a push alone will not do");
        AdePaneBadges.Badge pull = badge(status("main", "origin/main", 0, 120), GitOperation.NONE);
        assertEquals("↓99+", pull.text());
        assertEquals(AdePaneBadges.Tone.MUTED, pull.tone());
    }

    @Test
    void nothingToSayIsNoBadge() {
        assertNull(AdePaneBadges.git(status("main", "origin/main", 0, 0), GitOperation.NONE), "up to date");
        assertNull(AdePaneBadges.git(status("main", "", 0, 0), GitOperation.NONE), "tracks no branch");
        assertNull(AdePaneBadges.git(status("(detached)", "", 0, 0), GitOperation.NONE), "a detached HEAD");
        assertNull(AdePaneBadges.git(GitStatus.NOT_A_REPO, GitOperation.NONE), "no repository");
        assertNull(
                AdePaneBadges.git(
                        status("main", "origin/main", 0, 0, new GitStatus.FileEntry("a.txt", 'M', '.', null)),
                        GitOperation.NONE),
                "uncommitted files are the Diff badge's: the Git badge says what waits on the branch");
    }
}
