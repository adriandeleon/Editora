package com.editora.github;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitHubRemoteTest {

    @Test
    void recognizesGitHubHttpsAndSsh() {
        assertTrue(GitHubRemote.isGitHub("https://github.com/org/repo.git"));
        assertTrue(GitHubRemote.isGitHub("https://github.com/org/repo"));
        assertTrue(GitHubRemote.isGitHub("ssh://git@github.com/org/repo.git"));
        assertTrue(GitHubRemote.isGitHub("git@github.com:org/repo.git")); // scp-style
    }

    @Test
    void recognizesEnterpriseHosts() {
        assertTrue(GitHubRemote.isGitHub("https://github.mycorp.com/team/app.git"));
        assertTrue(GitHubRemote.isGitHub("git@github.internal.example.com:team/app.git"));
        assertTrue(GitHubRemote.isGitHub("https://acme.ghe.com/team/app.git"));
    }

    @Test
    void rejectsNonGitHubHosts() {
        assertFalse(GitHubRemote.isGitHub("https://gitlab.com/org/repo.git"));
        assertFalse(GitHubRemote.isGitHub("git@bitbucket.org:org/repo.git"));
        assertFalse(GitHubRemote.isGitHub("https://codeberg.org/org/repo.git"));
        assertFalse(GitHubRemote.isGitHub("/local/path/repo"));
        assertFalse(GitHubRemote.isGitHub(""));
        assertFalse(GitHubRemote.isGitHub(null));
    }

    @Test
    void extractsHostStrippingCredentialsAndPort() {
        assertEquals("github.com", GitHubRemote.hostOf("https://github.com/org/repo.git"));
        assertEquals("github.com", GitHubRemote.hostOf("ssh://git@github.com:22/org/repo.git"));
        assertEquals("github.com", GitHubRemote.hostOf("git@github.com:org/repo.git"));
        assertEquals("gitlab.com", GitHubRemote.hostOf("https://user:token@gitlab.com/org/repo.git"));
        assertEquals("", GitHubRemote.hostOf("relative/path"));
    }

    /** G14: the scp form needs no user. */
    @Test
    void acceptsTheScpFormWithoutAUser() {
        assertEquals("github.com", GitHubRemote.hostOf("github.com:org/repo.git"));
        assertTrue(GitHubRemote.isGitHub("github.com:org/repo.git"));
        assertEquals("ghe.corp.example", GitHubRemote.hostOf("ghe.corp.example:team/app"));
    }

    @Test
    void aLocalPathIsNotAHost() {
        assertEquals("", GitHubRemote.hostOf("C:\\repos\\app"));
        assertEquals("", GitHubRemote.hostOf("C:/repos/app"));
        assertEquals("", GitHubRemote.hostOf("./github.com:x"));
        assertEquals("", GitHubRemote.hostOf("/srv/git/github.com:x"));
        assertEquals("", GitHubRemote.hostOf("dir/sub:x"));
    }

    /** G14: when gh's hosts are known they decide — an Enterprise host needs no "github" in its name. */
    @Test
    void ghsOwnHostsDecideWhenKnown() {
        List<String> hosts = List.of("git.corp.example", "github.com");

        assertTrue(GitHubRemote.isGitHub("https://git.corp.example/team/app.git", hosts));
        assertTrue(GitHubRemote.isGitHub("git@GIT.corp.example:team/app.git", hosts));
        assertTrue(GitHubRemote.isGitHub("https://github.com/o/r", hosts));
        assertFalse(GitHubRemote.isGitHub("https://github.other.example/o/r", hosts), "gh has no account there");
        assertFalse(GitHubRemote.isGitHub("https://gitlab.com/o/r", hosts));
    }

    @Test
    void theNameHeuristicDecidesWhenGhsHostsAreUnknown() {
        assertTrue(GitHubRemote.isGitHub("https://github.mycorp.com/team/app.git", List.of()));
        assertTrue(GitHubRemote.isGitHub("https://github.com/o/r", null));
        assertFalse(GitHubRemote.isGitHub("https://git.corp.example/team/app.git", List.of()));
    }

    /** G14: any remote counts, not only origin — a fork whose GitHub remote is "upstream". */
    @Test
    void anyRemoteOnGitHubMakesTheRepositoryAGitHubOne() {
        List<String> hosts = List.of("github.com");

        assertTrue(GitHubRemote.anyGitHub(List.of("https://gitlab.com/me/fork.git", "github.com:org/repo.git"), hosts));
        assertFalse(GitHubRemote.anyGitHub(List.of("https://gitlab.com/me/fork.git", ""), hosts));
        assertFalse(GitHubRemote.anyGitHub(List.of(), hosts));
        assertFalse(GitHubRemote.anyGitHub(null, hosts));
    }

    /** G1: GitHub's SSH-over-443 endpoint is github.com when gh's hosts decide. */
    @Test
    void sshOver443IsGitHub() {
        List<String> hosts = List.of("github.com");

        assertTrue(GitHubRemote.isGitHub("ssh://git@ssh.github.com:443/o/r.git", hosts));
        assertEquals("github.com", GitHubRemote.hostAmong(List.of("ssh://git@ssh.github.com:443/o/r"), hosts));
        assertEquals("", GitHubRemote.hostAmong(List.of("https://gitlab.com/o/r"), hosts));
        assertEquals("", GitHubRemote.hostAmong(List.of("https://github.com/o/r"), List.of()));
    }

    /**
     * R3-G4: a refused token on one host stopped gh in every repository with a remote there — a fork whose
     * {@code upstream} is on a signed-in host too. Only the remote gh would use, or no usable remote at all, refuses.
     */
    @Test
    void aRefusedHostStopsGhOnlyWhereGhWouldUseIt() {
        List<String> hosts = List.of("github.com");
        List<String> rejected = List.of("ghe.corp");
        List<String> names = List.of("origin", "origin", "upstream", "upstream");
        List<String> fork = List.of(
                "git@ghe.corp:me/r.git",
                "git@ghe.corp:me/r.git",
                "https://github.com/o/r.git",
                "https://github.com/o/r.git");
        assertEquals("", GitHubRemote.refusedHost(names, fork, hosts, rejected), "gh uses upstream, on github.com");
        List<String> swapped = List.of("upstream", "upstream", "origin", "origin");
        assertEquals("ghe.corp", GitHubRemote.refusedHost(swapped, fork, hosts, rejected), "gh would use upstream");
        assertEquals(
                "ghe.corp",
                GitHubRemote.refusedHost(List.of("origin"), List.of("git@ghe.corp:me/r.git"), hosts, rejected),
                "no remote on a signed-in host");
        assertEquals("", GitHubRemote.refusedHost(names, fork, hosts, List.of()), "no refused host, nothing refused");
        assertEquals(
                "",
                GitHubRemote.refusedHost(
                        List.of("origin", "mirror"),
                        List.of("https://github.com/o/r.git", "git@ghe.corp:me/r.git"),
                        hosts,
                        rejected),
                "origin comes before any other name");
    }
}
