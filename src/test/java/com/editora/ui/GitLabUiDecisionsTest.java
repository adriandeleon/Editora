package com.editora.ui;

import java.util.List;

import com.editora.github.Forge;
import com.editora.github.GitHubService;
import com.editora.github.PrReviewArgs;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The GitLab integration's choices that need no window: the review form, the settings and Doctor rows, ids. */
class GitLabUiDecisionsTest {

    @Test
    void aGitlabReviewOffersCommentAndApproveOnly() {
        assertEquals(
                List.of(PrReviewArgs.ReviewAction.APPROVE, PrReviewArgs.ReviewAction.COMMENT),
                GitHubCoordinator.reviewActions(Forge.GITLAB));
        assertEquals(3, GitHubCoordinator.reviewActions(Forge.GITHUB).size());
    }

    @Test
    void theCancelQuestionNamesAPipeline() {
        Confirm.Question q = GitHubCoordinator.cancelRunQuestion(Forge.GITLAB, 42);
        assertEquals(Messages.tr("dialog.gitlab.title"), q.title());
        assertTrue(q.message().contains("42"));
        assertTrue(q.message().toLowerCase().contains("pipeline"), q.message());
    }

    @Test
    void settingsSayWhatTheProbeFound() {
        GitHubService.Availability in = new GitHubService.Availability(
                true, true, "glab 1.134.0", GitHubService.AuthState.SIGNED_IN, List.of("gitlab.com"), "");
        assertEquals("settings-git-found", SettingsGitPages.gitlabStatus(in, "")[0]);
        assertTrue(SettingsGitPages.gitlabStatus(in, "")[1].contains("glab 1.134.0"));
        GitHubService.Availability out = new GitHubService.Availability(
                true, false, "glab 1.134.0", GitHubService.AuthState.SIGNED_OUT, List.of(), "");
        assertEquals("settings-git-missing", SettingsGitPages.gitlabStatus(out, "")[0]);
        assertTrue(SettingsGitPages.gitlabStatus(GitHubService.Availability.UNKNOWN, "/opt/glab")[1].contains(
                "/opt/glab"));
    }

    @Test
    void theCommandIdsOfEachForge() {
        assertEquals("gitlab.openOnGitLab", WindowCommandRegistrar.openOnForgeId(Forge.GITLAB));
        assertEquals("github.openOnGitHub", WindowCommandRegistrar.openOnForgeId(Forge.GITHUB));
        assertEquals("view.toggleGitlab", WindowCommandRegistrar.toggleForgeId(Forge.GITLAB));
        assertFalse(Messages.tr("command.gitlab.openOnGitLab").startsWith("command."), "titled in the catalog");
    }
}
