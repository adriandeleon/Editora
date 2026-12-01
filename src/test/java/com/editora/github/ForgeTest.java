package com.editora.github;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import com.editora.config.Settings;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What differs per forge: its keys, its client, its setting, and how its repositories are recognised. */
class ForgeTest {

    @Test
    void gitlabKeysAreGithubsWithTheWordChanged() {
        assertEquals("status.gitlab.noPrs", Forge.mappedKey("status.github.noPrs"));
        assertEquals("statusbar.tip.gitlabDisabled", Forge.mappedKey("statusbar.tip.githubDisabled"));
        assertEquals("gitlab.dialog.createPr.title", Forge.mappedKey("dialog.createPr.title"));
        assertEquals("status.github.noPrs", Forge.GITHUB.key("status.github.noPrs"));
        assertEquals("status.gitlab.noPrs", Forge.GITLAB.key("status.github.noPrs"));
        assertEquals(
                "gitlab.dialog.createPr.title", Forge.GITLAB.key("dialog.createPr.title"), "names a merge request");
        assertEquals(
                "dialog.createPr.titleLabel",
                Forge.GITLAB.key("dialog.createPr.titleLabel"),
                "shared when it names no forge: \"Title\"");
        assertTrue(Messages.tr("status.gitlab.noPrs").contains("merge request"));
    }

    @Test
    void gitlabIsOffByDefaultAndHasItsOwnClient() {
        Settings s = new Settings();
        assertTrue(Forge.GITHUB.enabled(s));
        assertFalse(Forge.GITLAB.enabled(s), "an alpha: off until switched on");
        Forge.GITLAB.setEnabled(s, true);
        assertTrue(s.isGitlabSupport());
        s.setGlabPath("/opt/glab");
        assertEquals("/opt/glab", Forge.GITLAB.configuredPath(s));
        assertEquals("glab", Forge.GITLAB.command());
        assertEquals("1", Forge.GITLAB.env().get("GLAB_NO_PROMPT"), "glab never stops to ask");
        assertEquals("false", Forge.GITLAB.env().get("GLAB_SEND_TELEMETRY"));
        assertEquals("gitlab.refresh", Forge.GITLAB.cmd("refresh"));
        assertFalse(Forge.GITLAB.supportsViewedFiles());
    }

    @Test
    void gitlabRemotesAreRecognised() {
        List<String> urls = List.of("git@gitlab.com:group/sub/proj.git", "https://github.com/o/r.git");
        assertTrue(GitHubRemote.anyOn(Forge.GITLAB, urls, List.of()));
        assertTrue(GitHubRemote.anyOn(Forge.GITHUB, urls, List.of()));
        assertFalse(GitHubRemote.anyOn(Forge.GITLAB, List.of("git@git.corp.example:g/p.git"), List.of()));
        assertTrue(
                GitHubRemote.anyOn(Forge.GITLAB, List.of("git@git.corp.example:g/p.git"), List.of("git.corp.example")),
                "an instance whose name does not say GitLab is found once glab has an account on it");
        assertTrue(GitHubRemote.anyOn(Forge.GITLAB, List.of("ssh://git@altssh.gitlab.com:443/g/p.git"), List.of()));
    }

    @Test
    void theDefaultMergeRequestTemplateIsRead(@TempDir java.nio.file.Path root) throws IOException {
        assertEquals("", PrDraft.gitlabTemplate(root));
        Files.createDirectories(root.resolve(".gitlab/merge_request_templates"));
        Files.writeString(root.resolve(".gitlab/merge_request_templates/Bug.md"), "bug");
        assertEquals("", PrDraft.gitlabTemplate(root), "only the default one is chosen");
        Files.writeString(root.resolve(".gitlab/merge_request_templates/Default.md"), "## What\n\n");
        assertEquals("## What", PrDraft.gitlabTemplate(root));
    }
}
