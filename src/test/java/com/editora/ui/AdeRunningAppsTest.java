package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

import com.editora.process.ListeningProcess;
import com.editora.process.ListeningScan;
import com.editora.project.ProjectServicesRegistry;
import com.editora.terminal.TerminalPalette;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Running section's rows: the IDE's runs and the listening processes merged by process id, where each came from,
 * and the log a shell command of the chat named.
 */
class AdeRunningAppsTest {

    @TempDir
    Path folder;

    private static final Runnable NOTHING = () -> {};

    private static ListeningProcess listening(long pid, List<Integer> ports, String... argv) {
        return new ListeningProcess(pid, ports, List.of(argv), null);
    }

    private List<AdeRunningApps.App> merge(
            List<ListeningProcess> found,
            Map<Long, List<AdeRunningApps.Parent>> parents,
            List<AdeRunningApps.IdeRun> ide,
            Set<Long> agents,
            List<String> commands) {
        return AdeRunningApps.merge(
                folder,
                found,
                parents,
                ide,
                Map.of(500L, List.of("/bin/sh", "./mvnw", "spring-boot:run")),
                agents,
                Set.of(900L),
                commands);
    }

    @Test
    void ideRunsAreListedAndTakeThePortsOfTheirOwnProcessOrADescendant() {
        AdeRunningApps.IdeRun run = new AdeRunningApps.IdeRun(500, folder, NOTHING, NOTHING);
        List<AdeRunningApps.App> apps = merge(
                List.of(
                        listening(500, List.of(5005), "/bin/sh", "./mvnw", "spring-boot:run"),
                        listening(501, List.of(8080), "java", "-cp", "spring-boot.jar", "com.example.Demo")),
                Map.of(501L, List.of(new AdeRunningApps.Parent(500, List.of("sh")))),
                List.of(run),
                Set.of(),
                List.of());
        assertEquals(1, apps.size(), () -> "one row per IDE run, its process and its child deduplicated: " + apps);
        AdeRunningApps.App app = apps.getFirst();
        assertEquals(500, app.pid());
        assertEquals(AdeRunningApps.Source.IDE, app.source());
        assertEquals("mvn spring-boot:run", app.name());
        assertEquals("sh", app.program());
        assertEquals(List.of(5005, 8080), app.ports());
        assertEquals(run, app.ide());
        assertNull(app.log(), "an IDE run's log is its Run window");

        List<AdeRunningApps.App> idle = merge(List.of(), Map.of(), List.of(run), Set.of(), List.of());
        assertEquals(List.of(), idle.getFirst().ports(), "an IDE run that listens on nothing is listed still");
    }

    @Test
    void aProcessIsListedOnceWhateverTheScanSaid() {
        List<AdeRunningApps.App> apps = merge(
                List.of(listening(7, List.of(3000), "node", "a.js"), listening(7, List.of(3001), "node", "a.js")),
                Map.of(),
                List.of(),
                Set.of(),
                List.of());
        assertEquals(1, apps.size());
        assertEquals(List.of(3000, 3001), apps.getFirst().ports());
    }

    @Test
    void anAppDescendingFromTheAgentOrMatchingItsCommandIsTheAgents() throws IOException {
        Path log = Files.writeString(folder.resolve("app.log"), "started\n");
        List<AdeRunningApps.App> apps = merge(
                List.of(
                        listening(10, List.of(8081), "java", "-jar", "app.jar"),
                        listening(11, List.of(3000), "node", "/x/server.js"),
                        listening(12, List.of(8000), "python3", "-m", "http.server"),
                        listening(42, List.of(9999), "claude"),
                        listening(900, List.of(1234), "jdtls")),
                Map.of(
                        10L,
                        List.of(
                                new AdeRunningApps.Parent(20, List.of("bash")),
                                new AdeRunningApps.Parent(42, List.of("claude")))),
                List.of(),
                Set.of(42L),
                List.of("node server.js > app.log 2>&1 &"));
        assertEquals(
                List.of(3000L, 8000L, 8081L),
                apps.stream().map(a -> (long) a.ports().getFirst()).toList());
        AdeRunningApps.App node = apps.get(0);
        assertEquals(AdeRunningApps.Source.AGENT, node.source(), "its command is in the chat");
        assertEquals(log, node.log(), "the file the command sent its output to, in the folder");
        assertEquals("node server.js", node.name());
        AdeRunningApps.App python = apps.get(1);
        assertEquals(AdeRunningApps.Source.OUTSIDE, python.source());
        AdeRunningApps.App jar = apps.get(2);
        assertEquals(AdeRunningApps.Source.AGENT, jar.source(), "the agent is its ancestor");
        assertNull(jar.log(), "no command named a file");
        assertFalse(apps.stream().anyMatch(a -> a.pid() == 42), "the agent itself is not an app");
        assertFalse(apps.stream().anyMatch(a -> a.pid() == 900), "nor is Editora's own helper");
    }

    @Test
    void aLogFileIsReadInTheFolderOrTheHomeFolder() {
        assertEquals(folder.resolve("logs/a.log"), AdeRunningApps.resolve(folder, "logs/../logs/a.log"));
        Path absolute = folder.getRoot().resolve("tmp").resolve("a.log"); // /tmp/a.log, or C:\tmp\a.log on Windows
        assertEquals(absolute, AdeRunningApps.resolve(folder, absolute.toString()));
        assertEquals(Path.of(System.getProperty("user.home"), "a.log"), AdeRunningApps.resolve(folder, "~/a.log"));
        assertEquals(":8080, :8081", AdeRunningApps.ports(List.of(8080, 8081)));
        assertEquals("?", AdeRunningApps.program(List.of()));
    }

    @Test
    void theProbeKeepsALogOnlyWhenItsFileIsThere() throws IOException {
        Files.writeString(folder.resolve("here.log"), "x");
        ListeningScan scan = where ->
                List.of(listening(1, List.of(3000), "node", "a.js"), listening(2, List.of(3001), "node", "b.js"));
        Host host = new Host(scan);
        List<AdeRunningApps.App> apps = AdeRunningApps.probe(
                host,
                new AdeRunningApps.Ask(folder, List.of(), List.of("node a.js > here.log", "node b.js > gone.log")));
        assertEquals(folder.resolve("here.log"), apps.get(0).log());
        assertNull(apps.get(1).log(), "the file is not there");
        assertEquals(List.of(1L, 2L), host.parentsAsked, "each process's ancestors were read");
    }

    @Test
    void agentProgramsAndEditorasHelpersAreNotApps() {
        // 2026-12-11: Claude Code sessions and another Editora's js-debug servers filled the section as "outside".
        List<AdeRunningApps.App> apps = merge(
                List.of(
                        listening(1, List.of(41131), "/home/u/.config/Claude/claude-code/2.1.335/x/claude", "-p"),
                        listening(2, List.of(41132), "node", "/usr/lib/node_modules/@anthropic-ai/claude-code/cli.js"),
                        listening(
                                3,
                                List.of(34535),
                                "/home/u/.nvm/versions/node/v24/bin/node",
                                "/home/u/.editora/plugins/dap/javascript/js-debug/src/dapDebugServer.js",
                                "0",
                                "127.0.0.1"),
                        listening(
                                4,
                                List.of(5036),
                                "java",
                                "-jar",
                                "C:\\Users\\u\\.editora-dev\\plugins\\lsp\\java\\x.jar"),
                        listening(5, List.of(3000), "node", "/x/claude-server.js"),
                        listening(6, List.of(3001), "node", "/x/.editora-notes/server.js")),
                Map.of(),
                List.of(),
                Set.of(),
                List.of());
        assertEquals(List.of(5L, 6L), apps.stream().map(AdeRunningApps.App::pid).toList(), "only the apps");
        assertTrue(AdeRunningApps.agentCli(List.of("C:\\tools\\codex.exe")));
        assertFalse(AdeRunningApps.agentCli(List.of()));
        // Claude Code's ACP adapter under its new name and package, and Codex's, are agents, not apps.
        assertTrue(AdeRunningApps.agentCli(List.of("/usr/local/bin/claude-agent-acp")));
        assertTrue(AdeRunningApps.agentCli(
                List.of("node", "/usr/lib/node_modules/@agentclientprotocol/claude-agent-acp/dist/index.js")));
        assertTrue(AdeRunningApps.agentCli(
                List.of("node", "/usr/lib/node_modules/@agentclientprotocol/codex-acp/dist/index.js")));
        assertFalse(AdeRunningApps.editoraHelper(List.of("node", "/x/plugins/dap/server.js")));
    }

    @Test
    void theProbeLeavesOutWhatRunsInAnotherWorktreeBelowTheFolder() throws IOException {
        Path worktree = Files.createDirectories(folder.resolve(".claude/worktrees/x"));
        Files.writeString(worktree.resolve(".git"), "gitdir: " + folder + "/.git/worktrees/x\n");
        Path web = Files.createDirectories(worktree.resolve("web"));
        Path module = Files.createDirectories(folder.resolve("sub"));
        Files.writeString(module.resolve(".git"), "gitdir: ../.git/modules/sub\n");
        ListeningScan scan = where -> List.of(
                new ListeningProcess(1, List.of(3000), List.of("node", "a.js"), folder),
                new ListeningProcess(2, List.of(3001), List.of("node", "b.js"), web),
                new ListeningProcess(3, List.of(3002), List.of("node", "c.js"), worktree),
                new ListeningProcess(4, List.of(3003), List.of("node", "d.js"), module),
                new ListeningProcess(5, List.of(3004), List.of("node", "e.js"), null));
        List<AdeRunningApps.App> apps =
                AdeRunningApps.probe(new Host(scan), new AdeRunningApps.Ask(folder, List.of(), List.of()));
        assertEquals(
                List.of(1L, 4L, 5L),
                apps.stream().map(AdeRunningApps.App::pid).toList(),
                "the folder's own and a submodule's, not another worktree's");
        assertFalse(AdeRunningApps.inOtherWorktree(worktree, worktree), "a worktree chat's own folder is its own");
        assertTrue(AdeRunningApps.worktreeGitFile("gitdir: C:\\r\\.git\\worktrees\\x"));
        assertFalse(AdeRunningApps.worktreeGitFile(null));
    }

    @Test
    void theRealAncestryOfThisJvmIsReadable() {
        long self = ProcessHandle.current().pid();
        List<AdeRunningApps.Parent> parents = AdeRunningApps.parentsOf(self);
        assertTrue(parents.size() <= AdeRunningApps.MAX_PARENTS);
        parents.forEach(p -> assertTrue(p.pid() > 1));
        assertFalse(AdeRunningApps.argvOf(self).isEmpty(), "this JVM's own command line");
        assertEquals(List.of(), AdeRunningApps.argvOf(Long.MAX_VALUE), "no such process");
    }

    @Test
    void anIdeRunIsEqualByProcessAndFolder() {
        AdeRunningApps.IdeRun a = new AdeRunningApps.IdeRun(1, folder, () -> {}, () -> {});
        AdeRunningApps.IdeRun b = new AdeRunningApps.IdeRun(1, folder, () -> {}, () -> {});
        assertEquals(a, b, "a scan that finds it again changes no row");
        assertEquals(a.hashCode(), b.hashCode());
        assertFalse(a.equals(new AdeRunningApps.IdeRun(2, folder, NOTHING, NOTHING)));
        assertFalse(a.equals("x"));
    }

    /** A host whose scan is given, and which notes whose ancestors were asked. */
    private static final class Host implements AdePaneHost {
        final ListeningScan scan;
        final List<Long> parentsAsked = new ArrayList<>();

        Host(ListeningScan scan) {
            this.scan = scan;
        }

        @Override
        public ListeningScan listening() {
            return scan;
        }

        @Override
        public List<AdeRunningApps.Parent> parents(long pid) {
            parentsAsked.add(pid);
            return List.of();
        }

        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {}

        @Override
        public void showInIde(Path folder, String toolWindow) {}

        @Override
        public boolean ideWindowOn(Path folder) {
            return false;
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return AdePaneHost.NONE.shells();
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return TerminalPanel.Config.defaults();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return AdePaneHost.NONE.terminalPalette();
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.of();
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }
    }
}
