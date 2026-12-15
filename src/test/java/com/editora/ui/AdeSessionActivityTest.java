package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.activity.ProcSample;
import com.editora.activity.ProcessNode;
import com.editora.activity.ProcessTree;
import com.editora.browser.ChatBrowsers;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What each ADE session costs (T6 of docs/ade-ide-tools.md): one sample of Editora's processes grouped by session, by
 * the session id on the agent's label, else by the label's root under the session's folder, a process two sessions
 * match listed in both, marked shared, and counted once.
 */
class AdeSessionActivityTest {

    private static final long MB = 1024 * 1024;
    private static final Path PROJECT = Path.of("/work/editora").toAbsolutePath();
    private static final Path WORKTREE = PROJECT.resolve(".claude/worktrees/fix-login");

    private static ProcessNode node(
            long pid, @Nullable ProcessLabel label, String command, double cpu, long rssMb, ProcessNode... children) {
        double totalCpu = cpu;
        long totalRss = rssMb * MB;
        for (ProcessNode c : children) {
            totalCpu += c.totalCpuPercent();
            totalRss += c.totalRssBytes();
        }
        ProcSample sample = new ProcSample(pid, 1, command, 0, 0, rssMb * MB);
        return new ProcessNode(sample, label, cpu, List.of(children), totalCpu, totalRss);
    }

    private static ProcessLabel agent(Path root, String session) {
        return ProcessLabel.of(ProcessKind.AGENT, "claude", root).withSession(session);
    }

    private static ProcessLabel server(String id, Path root) {
        return new ProcessLabel(ProcessKind.LANGUAGE_SERVER, id, root, id);
    }

    private static List<String> names(AdeSessionActivity.Usage u) {
        List<String> out = new ArrayList<>();
        for (AdeSessionActivity.Row r : u.rows()) {
            out.add(r.role() + ":" + r.name() + (r.shared() ? "*" : ""));
        }
        return out;
    }

    @Test
    void groupsByTheSessionIdOnTheAgentAndByTheRootUnderEachSessionsFolder() {
        ProcessNode relay = node(11, null, "/opt/editora/bin/editora mcp", 0.5, 40);
        ProcessNode tool = node(12, null, "bash -c ls", 0, 2);
        ProcessTree tree = new ProcessTree(
                List.of(
                        node(10, agent(WORKTREE, "a"), "claude --print", 3, 300, relay, tool),
                        node(20, agent(PROJECT, "b"), "claude --print", 1, 250),
                        // The jdtls of the worktree is the worktree session's, not that of the session on the project
                        // the worktree sits in: the deepest folder wins.
                        node(30, server("jdtls", WORKTREE), "java -jar jdtls", 5, 700),
                        node(40, ProcessLabel.of(ProcessKind.RUN, "spring-boot:run", PROJECT), "mvn", 2, 400),
                        // An agent of a session in another window: not one of these, whatever its folder.
                        node(50, agent(PROJECT, "elsewhere"), "claude", 1, 280),
                        // No session id and no root: nobody's.
                        node(60, ProcessLabel.of(ProcessKind.DEBUG_ADAPTER, "js-debug", null), "node", 0, 90)),
                List.of(node(70, null, "/bin/zsh -i", 0, 5), node(80, null, "/usr/bin/stray", 0, 9)));
        List<AdeSessionActivity.Session> sessions =
                List.of(new AdeSessionActivity.Session("a", WORKTREE), new AdeSessionActivity.Session("b", PROJECT));

        AdeSessionActivity.Result result = AdeSessionActivity.group(tree, sessions, Map.of(70L, PROJECT), Set.of());

        AdeSessionActivity.Usage a = result.of("a");
        assertEquals(List.of("LANGUAGE_SERVER:jdtls", "AGENT:claude"), names(a), "heaviest first");
        AdeSessionActivity.Row agentRow = a.rows().get(1);
        assertEquals(300 * MB, agentRow.rssBytes(), "the agent's own row counts the agent alone");
        assertEquals(
                List.of(AdeSessionActivity.Role.RELAY, AdeSessionActivity.Role.OTHER),
                agentRow.parts().stream().map(AdeSessionActivity.Row::role).toList(),
                "its MCP relay and the commands it runs are its parts");
        assertEquals((300 + 40 + 2 + 700) * MB, a.ownBytes());
        assertEquals(-1, a.sharedBytes(), "it shares nothing");

        AdeSessionActivity.Usage b = result.of("b");
        assertEquals(List.of("APP:spring-boot:run", "AGENT:claude", "TERMINAL:zsh"), names(b));
        assertEquals((400 + 250 + 5) * MB, b.ownBytes(), "the Terminal pane's shell of its folder is its");

        assertEquals(
                List.of("a", "b"),
                result.sessions().stream()
                        .map(AdeSessionActivity.Usage::sessionId)
                        .toList());
        assertEquals(a.ownBytes() + b.ownBytes(), result.totalBytes(), "nobody's processes are counted in no total");
        assertFalse(result.of("elsewhere").holds());
    }

    @Test
    void aLanguageServerTwoSessionsShareIsListedInBothMarkedSharedAndCountedOnce() {
        ProcessTree tree = new ProcessTree(
                List.of(
                        node(10, agent(PROJECT, "a"), "claude", 2, 300),
                        node(20, agent(PROJECT, "c"), "claude", 1, 200),
                        node(30, server("jdtls", PROJECT.resolve("module")), "java", 4, 900)),
                List.of());
        List<AdeSessionActivity.Session> sessions =
                List.of(new AdeSessionActivity.Session("a", PROJECT), new AdeSessionActivity.Session("c", PROJECT));

        AdeSessionActivity.Result result = AdeSessionActivity.group(tree, sessions, Map.of(), Set.of());

        for (String id : List.of("a", "c")) {
            AdeSessionActivity.Usage u = result.of(id);
            assertTrue(names(u).contains("LANGUAGE_SERVER:jdtls*"), id + " lists it, marked shared: " + names(u));
            assertEquals(900 * MB, u.sharedBytes());
        }
        assertEquals(300 * MB, result.of("a").ownBytes(), "its own figure leaves the shared server out");
        assertEquals(1, result.shared().size(), "the shared server is listed once for the window");
        assertEquals(List.of("a", "c"), result.shared().get(0).sessions());
        assertEquals((300 + 200 + 900) * MB, result.totalBytes(), "and counted once in the total");
        assertEquals(2 + 1 + 4, result.totalCpu(), 1e-9);
    }

    @Test
    void theBrowserIsSharedByTheSessionsWithATab() {
        ProcessLabel browser =
                new ProcessLabel(ProcessKind.OTHER, "Browser (ADE preview)", null, ChatBrowsers.PROCESS_ID);
        ProcessTree tree = new ProcessTree(
                List.of(node(90, browser, "chromium", 6, 350, node(91, null, "chromium --type=renderer", 2, 150))),
                List.of());
        List<AdeSessionActivity.Session> sessions = List.of(
                new AdeSessionActivity.Session("a", PROJECT),
                new AdeSessionActivity.Session("b", WORKTREE),
                new AdeSessionActivity.Session("c", null));

        AdeSessionActivity.Result one = AdeSessionActivity.group(tree, sessions, Map.of(), Set.of("b", "gone"));
        assertEquals(List.of("BROWSER:Browser (ADE preview)"), names(one.of("b")));
        assertEquals(500 * MB, one.of("b").ownBytes(), "one tab: the browser and its renderers are that session's");
        assertFalse(one.of("a").holds());

        AdeSessionActivity.Result two = AdeSessionActivity.group(tree, sessions, Map.of(), Set.of("a", "b"));
        assertTrue(two.of("a").rows().get(0).shared());
        assertEquals(500 * MB, two.totalBytes());
    }

    @Test
    void theWindowListsTheSessionsByTheirOwnMemoryHeaviestFirst() {
        ProcessTree tree = new ProcessTree(
                List.of(
                        node(10, agent(PROJECT, "light"), "claude", 9, 100),
                        node(20, agent(PROJECT, "heavy"), "claude", 0, 900),
                        node(30, agent(PROJECT, "middle"), "claude", 1, 400)),
                List.of());
        List<AdeSessionActivity.Session> sessions = List.of(
                new AdeSessionActivity.Session("light", PROJECT),
                new AdeSessionActivity.Session("heavy", PROJECT),
                new AdeSessionActivity.Session("middle", PROJECT),
                new AdeSessionActivity.Session("idle", PROJECT));

        AdeSessionActivity.Result result = AdeSessionActivity.group(tree, sessions, Map.of(), Set.of());

        assertEquals(
                List.of("heavy", "middle", "light"),
                result.sessions().stream()
                        .map(AdeSessionActivity.Usage::sessionId)
                        .toList(),
                "a session that runs nothing is not listed");
    }

    @Test
    void theRelayIsEditorasMcpCommand() {
        assertTrue(AdeSessionActivity.isRelay("/opt/Editora/bin/Editora mcp --root /work"));
        assertTrue(AdeSessionActivity.isRelay("/usr/bin/java -cp editora.jar com.editora.Launcher mcp"));
        assertFalse(AdeSessionActivity.isRelay("npx some-mcp-server"));
        assertFalse(AdeSessionActivity.isRelay("/opt/editora/bin/editora --wait file.txt"));
    }
}
