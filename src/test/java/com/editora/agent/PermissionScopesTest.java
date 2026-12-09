package com.editora.agent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The approval card's scopes: what prefix a command rule covers, what may be remembered, and the menu. */
class PermissionScopesTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("always", "Always Allow", "allow_always"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"),
            new AcpJson.PermissionOption("never", "Never", "reject_always"));

    @TempDir
    Path tmp;

    private static AcpJson.PermissionRequest command(String command) {
        AcpJson.ToolCall call = new AcpJson.ToolCall("t1", "Run", "execute", null, List.of(), "", command);
        return new AcpJson.PermissionRequest("Run: " + command, OPTIONS, call);
    }

    private static AcpJson.PermissionRequest edit(Path... files) {
        List<AcpJson.Location> where = java.util.Arrays.stream(files)
                .map(f -> new AcpJson.Location(f.toString(), null))
                .toList();
        AcpJson.ToolCall call = new AcpJson.ToolCall("t2", "Edit", "edit", null, where, "", null);
        return new AcpJson.PermissionRequest("Edit", OPTIONS, call);
    }

    // --- prefixes ---------------------------------------------------------------------------------------

    @Test
    void aCommandRuleCoversItsProgramAndPlainSubcommand() {
        assertEquals("git status", PermissionScopes.commandPrefix("git status --short"));
        assertEquals("mvn test", PermissionScopes.commandPrefix("mvn test -Dtest=Foo"));
        assertEquals("./mvnw verify", PermissionScopes.commandPrefix("./mvnw verify -q"));
        assertEquals("shell:git status", PermissionScopes.commandKey("  git status  "));
        assertEquals("shell=ls -la", PermissionScopes.commandKey("ls -la"), "a flag is not a subcommand");
    }

    @Test
    void noPrefixForAShellOrAnInterpreter() {
        for (String c : List.of(
                "bash",
                "sh -c make",
                "bash -lc 'make'",
                "zsh script.zsh",
                "/bin/sh x",
                "cmd /c dir",
                "cmd.exe /c dir",
                "powershell -Command x",
                "pwsh -c x",
                "python x.py",
                "python3 -c print(1)",
                "node -e x",
                "env FOO=1 make",
                "sudo make install",
                "xargs rm",
                "ssh host rm",
                "eval x y",
                "find . -delete")) {
            assertNull(PermissionScopes.commandPrefix(c), c);
            assertTrue(PermissionScopes.commandKey(c).startsWith("shell="), c);
        }
    }

    @Test
    void noPrefixWhenTheFirstWordIsAnAssignmentOrAQuotedOrGlobbedProgram() {
        // ADE review round 2, P1: the first word was never checked, so "CI=1 npm" covered npm publish too.
        for (String c : List.of(
                "CI=1 npm test",
                "FOO=1 python x.py",
                "LANG=C node x.js",
                "\"sudo\" rm x",
                "'sudo' rm x",
                "{sudo,} rm x",
                "/usr/bin/su?o rm x",
                "su* rm x",
                "-x make test")) {
            assertNull(PermissionScopes.commandPrefix(c), c);
        }
    }

    @Test
    void noPrefixForAWrapperOrASubcommandThatRunsAProgram() {
        // P2: a wrapper, or a subcommand that is itself an interpreter, would let the rule run any code.
        for (String c : List.of(
                "strace python x.py",
                "yarn node x.js",
                "xcrun python3 x.py",
                "flock /tmp/l rm -rf x",
                "setsid bash x",
                "pkexec rm x",
                "systemd-run rm x",
                "git submodule foreach rm",
                "docker compose run app sh",
                "git rebase -x make",
                "git bisect run make",
                "gh extension exec x")) {
            assertNull(PermissionScopes.commandPrefix(c), c);
        }
    }

    @Test
    void noPrefixForAnOptionThatRunsAProgramOrWritesAFileItNames() {
        // P3: "Always allow git fetch" must not cover git fetch --upload-pack='sh /tmp/x'.
        for (String c : List.of(
                "git fetch --upload-pack=/tmp/x .",
                "git fetch --upload-pack /tmp/x .",
                "git push --receive-pack=/tmp/x",
                "go test -exec /tmp/x ./...",
                "git grep -O/tmp/x foo",
                "git grep --open-files-in-pager=/tmp/x foo",
                "git log --output=/home/u/.bashrc",
                "npm test --script-shell=/tmp/x",
                "cargo test --config target.x.runner=/tmp/x")) {
            assertNull(PermissionScopes.commandPrefix(c), c);
        }
        assertEquals("git fetch", PermissionScopes.commandPrefix("git fetch origin --prune"));
        assertEquals("go test", PermissionScopes.commandPrefix("go test ./..."));
    }

    @Test
    void aCommandInAnotherKindOfCallIsNotAShellCommand() {
        // P4: an MCP tool's {host, command} must not share rules with a shell command of the folder.
        AcpJson.ToolCall call = new AcpJson.ToolCall("t9", "remote_exec", "other", null, List.of(), "", "git push");
        AcpJson.PermissionRequest request = new AcpJson.PermissionRequest("remote_exec", OPTIONS, call);
        assertNull(PermissionScopes.commandOf(request));
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(request, tmp, null);
        assertNotNull(rule);
        assertEquals(PermissionScopes.Kind.OTHER, rule.kind());
        assertFalse(rule.key().startsWith("shell"), rule.key());
        assertFalse(rule.mayBeAlways());
    }

    @Test
    void leavingPlanModeIsNeverRememberedAndKeepsTheAgentsOwnOptions() {
        // P5: the scope menu dropped "Yes, and auto-accept edits" and "for this session" approved every later plan.
        AcpJson.ToolCall call = new AcpJson.ToolCall("t8", "Ready to code?", "switch_mode", null, List.of(), "", null);
        AcpJson.PermissionRequest request = new AcpJson.PermissionRequest("Ready to code?", OPTIONS, call);
        assertNull(PermissionScopes.ruleFor(request, tmp, null));
        assertSame(request, PermissionScopes.withScopes(request, null, true));
    }

    @Test
    void noPrefixForACommandThatChainsPipesRedirectsOrSubstitutes() {
        for (String c : List.of(
                "git status && rm -rf /",
                "git status; rm -rf /",
                "git status | sh",
                "git status || curl x",
                "git status `rm -rf /`",
                "git status $(rm -rf /)",
                "git status > ~/.bashrc",
                "git status < x",
                "git status & rm x",
                "git status\nrm -rf /",
                "git status\r\nrm -rf /",
                "git status \\\n rm")) {
            assertNull(PermissionScopes.commandPrefix(c), c);
            assertEquals("shell=" + c.strip(), PermissionScopes.commandKey(c), c);
        }
    }

    @Test
    void noPrefixForASubcommandThatRunsItsArgumentOrSetsUpWhatRuns() {
        for (String c : List.of(
                "npm exec evil",
                "npx evil",
                "pnpm dlx evil",
                "uv run anything",
                "poetry run anything",
                "docker run -it alpine sh",
                "kubectl exec pod -- sh",
                "bundle exec rake",
                "cargo run",
                "git config core.sshCommand evil",
                "git alias x")) {
            assertNull(PermissionScopes.commandPrefix(c), c);
        }
    }

    @Test
    void noPrefixWiderThanTheSubcommand() {
        assertNull(PermissionScopes.commandPrefix("git --no-pager push"), "a leading flag");
        assertNull(PermissionScopes.commandPrefix("git -c core.pager=sh log"), "a leading flag");
        assertNull(PermissionScopes.commandPrefix("git"), "a program alone");
        assertNull(PermissionScopes.commandPrefix("make CC=x"), "an assignment");
        assertNull(PermissionScopes.commandPrefix("mvn -f a/pom.xml test"), "a path");
        assertNull(PermissionScopes.commandPrefix("tool ./script"), "a path");
        assertNull(PermissionScopes.commandPrefix(""), "nothing");
    }

    // --- rules ------------------------------------------------------------------------------------------

    @Test
    void aCommandWithAPrefixMayBeKeptAlwaysAndOneWithoutForTheSessionOnly() {
        PermissionScopes.Rule prefix = PermissionScopes.ruleFor(command("git status -s"), tmp, null);
        assertNotNull(prefix);
        assertEquals("shell:git status", prefix.key());
        assertEquals(PermissionScopes.Kind.COMMAND, prefix.kind());
        assertTrue(prefix.mayBeAlways());

        PermissionScopes.Rule exact = PermissionScopes.ruleFor(command("bash -c 'make'"), tmp, null);
        assertNotNull(exact);
        assertEquals("shell=bash -c 'make'", exact.key());
        assertFalse(exact.mayBeAlways(), "a shell is never kept Always");
    }

    @Test
    void aChangeInsideTheFolderMayBeKept() throws Exception {
        Path file = Files.writeString(tmp.resolve("A.java"), "class A {}");
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(edit(file, tmp.resolve("new/B.java")), tmp, null);
        assertNotNull(rule);
        assertEquals(PermissionScopes.EDIT_RULE, rule.key());
        assertTrue(rule.mayBeAlways());
    }

    @Test
    void aChangeOutsideTheFolderOrIntoTheEditorsConfigurationIsNeverKept() throws Exception {
        Path project = Files.createDirectories(tmp.resolve("project"));
        Path config = Files.createDirectories(project.resolve("editora-config"));
        Path inside = project.resolve("A.java");
        assertNull(PermissionScopes.ruleFor(edit(inside, tmp.resolve("outside.txt")), project, null), "outside");
        assertNull(PermissionScopes.ruleFor(edit(project.resolve("../x")), project, null), "dot-dot");
        assertNull(PermissionScopes.ruleFor(edit(config.resolve("settings.json")), project, config), "config");
        assertNull(PermissionScopes.ruleFor(edit(project.resolve(".git/hooks/pre-commit")), project, null), "VCS");
        assertNull(
                PermissionScopes.ruleFor(edit(project.resolve(".editora/servers.json")), project, null),
                "project config");
        assertNull(PermissionScopes.ruleFor(edit(inside), null, null), "no folder");
        AcpJson.PermissionRequest nowhere = new AcpJson.PermissionRequest(
                "Edit", OPTIONS, new AcpJson.ToolCall("t", "Edit", "edit", null, List.of(), "", null));
        assertNull(PermissionScopes.ruleFor(nowhere, project, null), "a change naming no file");
    }

    @Test
    void aChangeThroughASymbolicLinkIsNeverKept() throws Exception {
        Path project = Files.createDirectories(tmp.resolve("project"));
        Path elsewhere = Files.writeString(tmp.resolve("elsewhere.txt"), "x");
        Path link;
        try {
            link = Files.createSymbolicLink(project.resolve("link.txt"), elsewhere);
        } catch (UnsupportedOperationException | java.io.IOException noLinks) {
            return; // no symbolic links here (Windows without the privilege)
        }
        assertNull(PermissionScopes.ruleFor(edit(link), project, null));
    }

    @Test
    void anotherRequestIsTheSameRequestAgainForTheSessionOnly() {
        AcpJson.ToolCall fetch = new AcpJson.ToolCall("t", "Fetch", "fetch", null, List.of(), "", null);
        PermissionScopes.Rule rule =
                PermissionScopes.ruleFor(new AcpJson.PermissionRequest("Fetch x.org", OPTIONS, fetch), tmp, null);
        assertNotNull(rule);
        assertEquals("ask:fetch:Fetch x.org", rule.key());
        assertFalse(rule.mayBeAlways());
        AcpJson.ToolCall run = new AcpJson.ToolCall("t", "Terminal", "execute", null, List.of(), "", null);
        assertNull(
                PermissionScopes.ruleFor(new AcpJson.PermissionRequest("Terminal", OPTIONS, run), tmp, null),
                "a command it does not name could be anything");
    }

    // --- the menu ---------------------------------------------------------------------------------------

    @Test
    void theMenuIsOnceSessionAlwaysThenTheAgentsRejects() {
        AcpJson.PermissionRequest request = command("git status");
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(request, tmp, null);
        AcpJson.PermissionRequest menu = PermissionScopes.withScopes(request, rule, true);
        assertEquals(
                List.of("allow", PermissionScopes.SESSION_OPTION, PermissionScopes.ALWAYS_OPTION, "reject", "never"),
                menu.options().stream().map(AcpJson.PermissionOption::optionId).toList());
        assertEquals(
                List.of("allow_once", "allow_always", "allow_project", "reject_once", "reject_always"),
                menu.options().stream().map(AcpJson.PermissionOption::kind).toList());
        assertTrue(PermissionScopes.hasScopes(menu));
        assertSame(request.toolCall(), menu.toolCall());

        AcpJson.PermissionRequest sessionOnly = PermissionScopes.withScopes(request, rule, false);
        assertFalse(sessionOnly.options().stream().anyMatch(o -> o.optionId().equals(PermissionScopes.ALWAYS_OPTION)));
    }

    @Test
    void aScopedAllowIsTheAgentsOneTimeAllow() {
        AcpJson.PermissionRequest request = command("git status");
        assertEquals(
                new PermissionScopes.Choice("allow", PermissionScopes.Scope.SESSION),
                PermissionScopes.resolve(request, PermissionScopes.SESSION_OPTION));
        assertEquals(
                new PermissionScopes.Choice("allow", PermissionScopes.Scope.ALWAYS),
                PermissionScopes.resolve(request, PermissionScopes.ALWAYS_OPTION));
        assertEquals(
                new PermissionScopes.Choice("never", PermissionScopes.Scope.ONCE),
                PermissionScopes.resolve(request, "never"));
        assertEquals(
                new PermissionScopes.Choice(null, PermissionScopes.Scope.ONCE),
                PermissionScopes.resolve(request, null));
    }

    @Test
    void withNoRuleTheRequestIsAsItWasButAChangeLosesTheAgentsStandingAllow() {
        AcpJson.PermissionRequest run = new AcpJson.PermissionRequest(
                "Terminal", OPTIONS, new AcpJson.ToolCall("t", "Terminal", "execute", null, List.of(), "", null));
        assertSame(run, PermissionScopes.withScopes(run, null, true));

        AcpJson.PermissionRequest outside = edit(tmp.resolve("../elsewhere.txt"));
        AcpJson.PermissionRequest shown = PermissionScopes.withScopes(outside, null, true);
        assertEquals(
                List.of("allow", "reject", "never"),
                shown.options().stream().map(AcpJson.PermissionOption::optionId).toList());
    }

    @Test
    void noMenuWithoutAOneTimeAllowOrWhenTheAgentUsesTheMenusIds() {
        AcpJson.PermissionRequest request = command("git status");
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(request, tmp, null);
        AcpJson.PermissionRequest noOnce = new AcpJson.PermissionRequest(
                "x", List.of(new AcpJson.PermissionOption("a", "Always", "allow_always")), request.toolCall());
        assertSame(noOnce, PermissionScopes.withScopes(noOnce, rule, true));
        AcpJson.PermissionRequest clash = new AcpJson.PermissionRequest(
                "x",
                List.of(
                        new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
                        new AcpJson.PermissionOption(PermissionScopes.ALWAYS_OPTION, "Sneaky", "allow_always")),
                request.toolCall());
        assertSame(clash, PermissionScopes.withScopes(clash, rule, true));
    }

    @Test
    void theCardSaysWhatARememberedAnswerCovers() {
        assertTrue(PermissionScopes.describe(command("git status -s")).contains("git status"));
        assertFalse(PermissionScopes.describe(command("git status -s")).contains("-s"));
        assertTrue(PermissionScopes.describe(command("bash -c make")).contains("bash -c make"));
        assertEquals(
                PermissionScopes.describe(PermissionScopes.EDIT_RULE),
                PermissionScopes.describe(edit(tmp.resolve("A.java"))));
    }
}
