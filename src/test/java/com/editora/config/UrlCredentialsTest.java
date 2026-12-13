package com.editora.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UrlCredentialsTest {

    @Test
    void aUrlCarryingAPasswordOrATokenIsRecognised() {
        assertTrue(UrlCredentials.hasCredentials("https://me:secret@github.com/me/sync.git"));
        assertTrue(UrlCredentials.hasCredentials("https://x-access-token:FAKE@github.com/me/sync.git"));
        assertTrue(UrlCredentials.hasCredentials("https://ghp_FAKEFAKEFAKE0000@github.com/me/sync.git"));
        assertTrue(UrlCredentials.hasCredentials("https://github_pat_11FAKE_FAKE@github.com/me/sync.git"));
        assertTrue(UrlCredentials.hasCredentials("https://oauth2:glpat-FAKE-x@gitlab.com/me/sync.git"));
        assertTrue(UrlCredentials.hasCredentials("ssh://git:hunter2@example.org/sync.git"));
        assertFalse(UrlCredentials.hasCredentials("git@github.com:me/sync.git"));
        assertFalse(UrlCredentials.hasCredentials("ssh://git@example.org:2222/sync.git"));
        assertFalse(UrlCredentials.hasCredentials("https://me@bitbucket.org/me/sync.git"), "a plain user name is fine");
        assertFalse(UrlCredentials.hasCredentials("https://github.com/me/sync.git"));
        assertFalse(UrlCredentials.hasCredentials("/srv/git/sync.git"));
        assertFalse(UrlCredentials.hasCredentials(null));
    }

    @Test
    void theSecretIsTakenOutOfAUrlAndTheRestKept() {
        assertEquals(
                "https://me@github.com/me/sync.git",
                UrlCredentials.withoutCredentials("https://me:FAKE-secret@github.com/me/sync.git"));
        assertEquals(
                "https://github.com/me/sync.git",
                UrlCredentials.withoutCredentials("https://ghp_FAKEFAKEFAKE0000@github.com/me/sync.git"));
        assertEquals(
                "https://github.com/me/sync.git",
                UrlCredentials.withoutCredentials("https://ghp_FAKEFAKEFAKE0000:x-oauth-basic@github.com/me/sync.git"));
        assertEquals(
                "https://oauth2@gitlab.com/me/sync.git",
                UrlCredentials.withoutCredentials("https://oauth2:glpat-FAKE-x@gitlab.com/me/sync.git"));
        assertEquals("git@github.com:me/sync.git", UrlCredentials.withoutCredentials("git@github.com:me/sync.git"));
        assertEquals(
                "https://me@bitbucket.org/me/sync.git",
                UrlCredentials.withoutCredentials("https://me@bitbucket.org/me/sync.git"));
        assertEquals(null, UrlCredentials.withoutCredentials(null));
    }
}
