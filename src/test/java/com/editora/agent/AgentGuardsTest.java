package com.editora.agent;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What an agent may not run while Auto-fix is on for its chat (docs/ade-autofix.md, "Safety", D5): each refused
 * command, however it is spelled or chained, and the ordinary commands a fix needs, which stay allowed.
 */
class AgentGuardsTest {

    @AfterEach
    void reset() {
        AgentGuards.clear();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "git push --force",
                "git push -f origin agent/fix",
                "git push --force-with-lease",
                "git push --force-if-includes --force-with-lease origin HEAD",
                "git push -uf origin agent/fix",
                "git push origin +agent/fix",
                "git push origin HEAD:+refs/heads/agent/fix",
                "git -C /work/p push --force",
                "GIT_TRACE=1 git push -f",
                "env git push -f",
                "/usr/bin/git push -f",
                "git.exe push --force",
                "git commit -am fix && git push --force",
                "git fetch; git rebase origin/main",
                "git rebase -i HEAD~3",
                "echo ok | git rebase main",
                "git pull --rebase=false && gh pr merge 12 --squash",
                "gh pr merge --auto --squash",
                "gh -R o/r pr merge 12",
                "gh pr close 12",
                "glab mr merge 12",
                "glab mr close 12",
                "\"git\" 'push' \"--force\"",
                "(cd x && git push -f)",
                "git push origin --delete agent/fix",
                "git push origin :agent/fix",
                "x=$(git rebase main)"
            })
    void refusesWhatRewritesHistoryOrEndsThePullRequest(String command) {
        assertNotNull(AgentGuards.refusal(command), command);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "git push",
                "git push -u origin agent/fix",
                "git push origin HEAD",
                "git fetch origin && git merge origin/main",
                "git log --format=%H -3",
                "gh pr view 12 --json state",
                "gh pr checks 12",
                "gh run view --log-failed",
                "glab mr view 12",
                "mvn -q test -Dtest=FooTest",
                "echo 'git push --force is not allowed'",
                "git commit -m \"never rebase\"",
                "gh pr",
                "git",
                "",
                "git -C"
            })
    void allowsWhatAFixNeeds(String command) {
        assertNull(AgentGuards.refusal(command), command);
    }

    @Test
    void namesWhatItRefused() {
        assertEquals("git push --force", AgentGuards.refusal("git push -f"));
        assertEquals("git rebase", AgentGuards.refusal("git rebase main"));
        assertEquals("gh pr merge", AgentGuards.refusal("gh pr merge 1"));
        assertEquals("glab mr close", AgentGuards.refusal("glab mr close 1"));
        assertEquals("git push --delete", AgentGuards.refusal("git push origin -d x"));
    }

    @Test
    void theGuardIsKeptBySessionId() {
        assertFalse(AgentGuards.guarded("s1"));
        assertFalse(AgentGuards.guarded(null));
        AgentGuards.guard("s1", true);
        AgentGuards.guard("", true); // a chat that never ran has no id: nothing kept
        assertTrue(AgentGuards.guarded("s1"));
        assertFalse(AgentGuards.guarded("s2"));
        assertFalse(AgentGuards.guarded(""));
        AgentGuards.guard("s1", false);
        assertFalse(AgentGuards.guarded("s1"));
    }

    @Test
    void whetherTheRunningProcessHoldsTheRules() {
        assertFalse(AgentGuards.startedGuarded("s1"));
        AgentGuards.started("s1", true);
        assertTrue(AgentGuards.startedGuarded("s1"));
        assertFalse(AgentGuards.startedGuarded(null));
        AgentGuards.started("s1", false); // started again without them
        assertFalse(AgentGuards.startedGuarded("s1"));
    }

    @Test
    void theCliRulesAreBashPrefixes() {
        assertEquals(8, AgentGuards.CLI_DENY.size());
        for (String rule : AgentGuards.CLI_DENY) {
            assertTrue(rule.startsWith("Bash(") && rule.endsWith(":*)"), rule);
            String command = rule.substring(5, rule.length() - 3);
            assertNotNull(AgentGuards.refusal(command), "the Editora Agent refuses what the CLI denies: " + command);
        }
    }

    @Test
    void wordsTakeQuotesAndEscapesOff() {
        assertEquals(List.of("git", "push", "a b", "c"), AgentGuards.words("git push 'a b' c"));
        assertEquals(List.of("git", "a\"b", ""), AgentGuards.words("git a\\\"b ''"));
    }
}
