package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.agent.AcpJson;
import com.editora.agent.PermissionScopes;
import com.editora.config.PathKeys;
import com.editora.config.Settings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** What an answer on the scope menu keeps: once nothing, this session the session's rule, always the project's. */
class AgentPermissionGrantsTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("always", "Always Allow", "allow_always"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"),
            new AcpJson.PermissionOption("never", "Never", "reject_always"));

    @TempDir
    Path project;

    private final Settings settings = new Settings();
    private final AtomicInteger saves = new AtomicInteger();

    private static AcpJson.PermissionRequest command(String command) {
        AcpJson.ToolCall call = new AcpJson.ToolCall("t", "Run", "execute", null, List.of(), "", command);
        return new AcpJson.PermissionRequest("Run: " + command, OPTIONS, call);
    }

    private static AcpJson.PermissionRequest edit(Path file) {
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "t", "Edit", "edit", null, List.of(new AcpJson.Location(file.toString(), null)), "", null);
        return new AcpJson.PermissionRequest("Edit " + file.getFileName(), OPTIONS, call);
    }

    private AgentPermissionGrants.Asked ask(AcpJson.PermissionRequest request) {
        return AgentPermissionGrants.ask(request, project, project, null);
    }

    private String answer(AgentPermissionGrants grants, AcpJson.PermissionRequest request, String chosen) {
        return grants.answered(ask(request), chosen, settings, saves::incrementAndGet);
    }

    @Test
    void aChatInAnotherProjectNeitherUsesNorAddsToThisProjectsRules() throws Exception {
        // ADE review round 2, P6: a chat resumed from "All chats" runs in project A in a window on project B.
        Path other = Files.createTempDirectory("editora-other-project");
        try {
            settings.addAgentAllowRule(PathKeys.key(project), "shell:git status");
            AgentPermissionGrants.Asked asked = AgentPermissionGrants.ask(command("git status"), other, project, null);
            assertNull(asked.project(), "no \"Always\" for this project from a chat working elsewhere");
            assertNull(new AgentPermissionGrants().allowedByRule(asked, settings), "B's rule does not answer A");
        } finally {
            Files.deleteIfExists(other);
        }
    }

    @Test
    void aWorktreeOfTheProjectStillGetsItsRules() throws Exception {
        Path worktree = Files.createTempDirectory("editora-worktree");
        try {
            Path admin = Files.createDirectories(project.resolve(".git/worktrees/wt"));
            Files.writeString(worktree.resolve(".git"), "gitdir: " + admin + "\n");
            assertTrue(AgentPermissionGrants.belongsTo(worktree, project));
            assertTrue(AgentPermissionGrants.belongsTo(project.resolve("sub"), project));
            assertEquals(
                    PathKeys.key(project),
                    AgentPermissionGrants.ask(command("git status"), worktree, project, null)
                            .project());
        } finally {
            Files.deleteIfExists(worktree.resolve(".git"));
            Files.deleteIfExists(worktree);
        }
    }

    @Test
    void aFolderNotThereYetInAProjectReachedThroughALinkBelongsToIt() throws Exception {
        // macOS's temp folder is /var, a link to /private/var: the root resolves, a folder not made yet did not, and
        // the two compared as unrelated. Windows' RUNNER~1 short name did the same.
        Path real = Files.createDirectories(project.resolve("real"));
        Path link = project.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "symbolic links unavailable: " + e);
        }
        assertTrue(AgentPermissionGrants.belongsTo(link.resolve("sub"), real));
        assertTrue(AgentPermissionGrants.belongsTo(real.resolve("sub"), link));
        assertFalse(AgentPermissionGrants.belongsTo(project.resolve("elsewhere"), link));
    }

    @Test
    void onceKeepsNothing() {
        AgentPermissionGrants grants = new AgentPermissionGrants();
        assertEquals("allow", answer(grants, command("git status"), "allow"));
        assertNull(grants.allowedByRule(ask(command("git status")), settings));
        assertTrue(settings.getAgentAllowRules().isEmpty());
    }

    @Test
    void thisSessionAllowsTheSamePrefixUnaskedAndNothingElse() {
        AgentPermissionGrants grants = new AgentPermissionGrants();
        assertEquals("allow", answer(grants, command("git status"), PermissionScopes.SESSION_OPTION));
        assertEquals("allow", grants.allowedByRule(ask(command("git status --short")), settings));
        assertNull(grants.allowedByRule(ask(command("git push")), settings));
        assertNull(grants.allowedByRule(ask(command("git status && rm -rf /")), settings), "a chain is asked");
        assertTrue(settings.getAgentAllowRules().isEmpty(), "this session is not written anywhere");
        assertEquals(0, saves.get());
    }

    @Test
    void thisSessionDoesNotLeakToAnotherSession() {
        AgentPermissionGrants one = new AgentPermissionGrants();
        AgentPermissionGrants other = new AgentPermissionGrants();
        answer(one, command("mvn test"), PermissionScopes.SESSION_OPTION);
        answer(one, edit(project.resolve("A.java")), PermissionScopes.SESSION_OPTION);
        assertEquals("allow", one.allowedByRule(ask(command("mvn test -q")), settings));
        assertNull(other.allowedByRule(ask(command("mvn test -q")), settings));
        assertNull(other.allowedByRule(ask(edit(project.resolve("B.java"))), settings));

        one.clear(); // the agent session ended
        assertNull(one.allowedByRule(ask(command("mvn test -q")), settings));
    }

    @Test
    void alwaysIsKeptForTheProjectAndSaved() {
        AgentPermissionGrants grants = new AgentPermissionGrants();
        assertEquals("allow", answer(grants, command("mvn verify"), PermissionScopes.ALWAYS_OPTION));
        String key = PathKeys.key(project);
        assertEquals(List.of("shell:mvn verify"), settings.getAgentAllowRules().get(key));
        assertEquals(1, saves.get());
        assertEquals(
                "allow",
                new AgentPermissionGrants().allowedByRule(ask(command("mvn verify -o")), settings),
                "a new session in the project is allowed by the kept rule");

        answer(grants, command("mvn verify"), PermissionScopes.ALWAYS_OPTION);
        assertEquals(1, saves.get(), "kept already: nothing to save");
    }

    @Test
    void alwaysIsNotAnotherProjects() throws Exception {
        AgentPermissionGrants grants = new AgentPermissionGrants();
        answer(grants, command("mvn verify"), PermissionScopes.ALWAYS_OPTION);
        Path elsewhere = Files.createDirectories(project.resolveSibling(project.getFileName() + "-other"));
        AgentPermissionGrants.Asked there =
                AgentPermissionGrants.ask(command("mvn verify"), elsewhere, elsewhere, null);
        assertNull(new AgentPermissionGrants().allowedByRule(there, settings));
    }

    @Test
    void alwaysIsNotOfferedForAShellNorWithoutAProject() {
        AgentPermissionGrants.Asked shell = ask(command("bash -c make"));
        assertFalse(
                shell.shown().options().stream().anyMatch(o -> o.optionId().equals(PermissionScopes.ALWAYS_OPTION)));
        assertNull(shell.project());
        AgentPermissionGrants grants = new AgentPermissionGrants();
        // An "Always" the card did not offer (a stale or forged answer) keeps nothing.
        grants.answered(shell, PermissionScopes.ALWAYS_OPTION, settings, saves::incrementAndGet);
        assertTrue(settings.getAgentAllowRules().isEmpty());
        assertTrue(grants.sessionRules().isEmpty());

        AgentPermissionGrants.Asked noProject = AgentPermissionGrants.ask(command("git status"), project, null, null);
        assertNull(noProject.project());
        assertFalse(noProject.shown().options().stream()
                .anyMatch(o -> o.optionId().equals(PermissionScopes.ALWAYS_OPTION)));
    }

    @Test
    void alwaysForChangesNeverCoversAFileOutsideTheProject() throws Exception {
        // The chat works in a folder beside the project (a worktree): a change there may be kept for the session,
        // never always.
        Path worktree = Files.createDirectories(project.resolveSibling(project.getFileName() + "-wt"));
        AgentPermissionGrants.Asked inWorktree =
                AgentPermissionGrants.ask(edit(worktree.resolve("A.java")), worktree, project, null);
        assertTrue(PermissionScopes.hasScopes(inWorktree.shown()));
        assertNull(inWorktree.project(), "no Always for a change outside the project");

        Path config = Files.createDirectories(project.resolve("cfg"));
        AgentPermissionGrants.Asked intoConfig =
                AgentPermissionGrants.ask(edit(config.resolve("settings.json")), project, project, config);
        assertNull(intoConfig.rule());
        assertFalse(PermissionScopes.hasScopes(intoConfig.shown()));

        AgentPermissionGrants grants = new AgentPermissionGrants();
        answer(grants, edit(project.resolve("A.java")), PermissionScopes.ALWAYS_OPTION);
        assertEquals("allow", grants.allowedByRule(ask(edit(project.resolve("B.java"))), settings));
        assertNull(
                grants.allowedByRule(
                        AgentPermissionGrants.ask(edit(config.resolve("keymap.json")), project, project, config),
                        settings),
                "the kept rule does not reach the editor's own configuration");
        assertNull(grants.allowedByRule(ask(edit(project.resolve("../outside.txt"))), settings));
    }

    @Test
    void aDenyIsNeverRemembered() {
        AgentPermissionGrants grants = new AgentPermissionGrants();
        assertEquals("reject", answer(grants, command("git push"), "reject"));
        assertEquals("never", answer(grants, command("git push"), "never"), "the agent's own, picked by hand");
        assertNull(answer(grants, command("git push"), null));
        assertTrue(grants.sessionRules().isEmpty());
        assertTrue(settings.getAgentAllowRules().isEmpty());
        assertNull(grants.allowedByRule(ask(command("git push")), settings));
    }

    @Test
    void anUnansweredRequestKeepsNothingEvenOnTheSessionOption() {
        // An agent with no one-time allow gets no menu, so a stale session answer resolves to nothing to send.
        AcpJson.PermissionRequest onlyAlways = new AcpJson.PermissionRequest(
                "x",
                List.of(new AcpJson.PermissionOption("a", "Always", "allow_always")),
                command("git status").toolCall());
        AgentPermissionGrants grants = new AgentPermissionGrants();
        assertNull(grants.answered(ask(onlyAlways), PermissionScopes.SESSION_OPTION, settings, saves::incrementAndGet));
        assertTrue(grants.sessionRules().isEmpty());
    }
}
