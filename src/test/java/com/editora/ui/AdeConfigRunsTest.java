package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import com.editora.config.RunConfiguration;
import com.editora.process.ListeningProcess;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Run pane's Start (gap G13): which configurations the ADE starts and which need an IDE window, how each starts in
 * the chat's folder (a worktree runs its own copy), and a real run's log, Running row and Stop.
 */
class AdeConfigRunsTest {

    @TempDir
    Path tmp;

    private static RunConfiguration config(String name, String type, String target) {
        return new RunConfiguration(name, type, target, "", "", "", "", "", "", "", "", "", "", false, "");
    }

    /**
     * Debug in the Run pane (docs/ade-debugger.md §2f): a Python or Node.js program the ADE starts debugs on the
     * folder's own debugger; Java, the JVM languages, npm and the compiled languages debug in an IDE window; a shell
     * script or a Make target has no debugger.
     */
    @Test
    void whichConfigurationsDebugAndWhere() {
        assertTrue(AdeConfigRuns.debugsHere(config("Py", "python", "app.py")));
        assertTrue(AdeConfigRuns.debugsHere(config("Mod", "python-module", "app")));
        assertTrue(AdeConfigRuns.debugsHere(config("Js", "node", "index.js")));
        assertFalse(AdeConfigRuns.debugsHere(config("App", "java", "")), "Java debugs in an IDE window");
        assertFalse(AdeConfigRuns.debugsHere(config("Npm", "npm", "start")), "an npm script too");
        for (String type : List.of("python", "node", "java", "npm")) {
            assertTrue(AdeConfigRuns.debuggable(config("X", type, "x")), type);
        }
        assertFalse(AdeConfigRuns.debuggable(config("Serve", "shell", "serve.sh")));
        assertFalse(AdeConfigRuns.debuggable(config("Build", "make", "all")));
    }

    private static RunConfiguration with(RunConfiguration c, String args, String env, String dir) {
        return new RunConfiguration(
                c.name(),
                c.type(),
                c.target(),
                c.mainClass(),
                c.projectName(),
                args,
                c.vmArgs(),
                dir,
                env,
                c.beforeLaunch(),
                c.jdkHome(),
                c.interpreter(),
                c.interpreterOptions(),
                c.runInTerminal(),
                c.deployment());
    }

    /** A row names each kind as the IDE's run configurations do; an unknown one is its own name, capitalized. */
    @Test
    void eachKindHasItsName() {
        java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
        for (String type : List.of(
                "java",
                "spring-boot",
                "shell",
                "make",
                "npm",
                "node",
                "python",
                "python-module",
                "c",
                "cpp",
                "go",
                "rust",
                "dart",
                "zig",
                "")) {
            names.put(type, AdeConfigRuns.kindName(type));
        }
        assertEquals(
                List.of(
                        "Java",
                        "Spring Boot",
                        "Shell",
                        "Make",
                        "npm",
                        "Node.js",
                        "Python",
                        "Python",
                        "C",
                        "C++",
                        "Go",
                        "Rust",
                        "Dart",
                        "Zig",
                        "?"),
                List.copyOf(names.values()));
    }

    @Test
    void javaAndOtherKindsNeedAnIdeWindowAndSayWhy() {
        assertEquals(tr("ade.configs.ideOnly.java"), AdeConfigRuns.ideOnly(config("App", "java", "")));
        assertEquals(tr("ade.configs.ideOnly.java"), AdeConfigRuns.ideOnly(config("Boot", "spring-boot", "")));
        assertEquals(tr("ade.configs.ideOnly.kind", "Go"), AdeConfigRuns.ideOnly(config("Srv", "go", "main.go")));
        RunConfiguration remote =
                new RunConfiguration("Remote", "shell", "run.sh", "", "", "", "", "", "", "", "", "", "", false, "box");
        assertEquals(tr("ade.configs.ideOnly.deployment"), AdeConfigRuns.ideOnly(remote));
        RunConfiguration term =
                new RunConfiguration("Top", "shell", "top.sh", "", "", "", "", "", "", "", "", "", "", true, "");
        assertEquals(tr("ade.configs.ideOnly.terminal"), AdeConfigRuns.ideOnly(term));
        RunConfiguration built =
                new RunConfiguration("Built", "npm", "dev", "", "", "", "", "", "", "make gen", "", "", "", false, "");
        assertEquals(tr("ade.configs.ideOnly.beforeLaunch"), AdeConfigRuns.ideOnly(built));
        assertEquals(tr("ade.configs.ideOnly.incomplete"), AdeConfigRuns.ideOnly(config("Half", "npm", "")));
        for (String type : List.of("shell", "make", "npm", "node", "python", "python-module")) {
            assertNull(AdeConfigRuns.ideOnly(config("X", type, "t")), type);
        }
        assertNull(AdeConfigRuns.ideOnly(config("Default goal", "make", "")), "make's default goal needs no target");
    }

    @Test
    void eachKindStartsInTheFolderAndAWorktreeRunsItsOwnCopy() {
        Path project = tmp.resolve("app");
        Path worktree = tmp.resolve("wt");
        Set<Path> files =
                Set.of(worktree.resolve("pnpm-lock.yaml"), worktree.resolve(".venv/bin/python"), Path.of("/bin/sh"));
        AdeConfigRuns.Machine m = new AdeConfigRuns.Machine(files::contains, p -> "#!/bin/sh -e", false);

        AdeConfigRuns.Plan npm = AdeConfigRuns.plan(
                with(config("Dev", "npm", "dev"), "--port 5173", "NODE_ENV=dev", ""), project, worktree, m);
        assertEquals(List.of("pnpm", "run", "dev", "--port", "5173"), npm.argv(), "the folder's own package manager");
        assertEquals(worktree, npm.dir());
        assertEquals(Map.of("NODE_ENV", "dev"), npm.env());

        AdeConfigRuns.Plan sh = AdeConfigRuns.plan(
                config("Serve", "shell", project.resolve("bin/serve.sh").toString()), project, worktree, m);
        assertEquals(
                List.of("/bin/sh", "-e", worktree.resolve("bin/serve.sh").toString()),
                sh.argv(),
                "the shebang's interpreter, on the worktree's copy of an absolute target");

        AdeConfigRuns.Plan py = AdeConfigRuns.plan(config("Api", "python-module", "app.main"), project, worktree, m);
        assertEquals(List.of(worktree.resolve(".venv/bin/python").toString(), "-m", "app.main"), py.argv());
        assertEquals("1", py.env().get("PYTHONUNBUFFERED"));

        assertEquals(
                List.of("make", "serve"),
                AdeConfigRuns.plan(config("M", "make", "serve"), project, project, m)
                        .argv());
        AdeConfigRuns.Machine windows = new AdeConfigRuns.Machine(p -> false, p -> null, true);
        assertEquals(
                List.of("cmd.exe", "/c", "npm", "run", "dev"),
                AdeConfigRuns.plan(config("Dev", "npm", "dev"), project, project, windows)
                        .argv());
        assertEquals(
                List.of("node", project.resolve("server.js").toString()),
                AdeConfigRuns.plan(config("N", "node", "server.js"), project, project, windows)
                        .argv());

        assertThrows(
                IllegalArgumentException.class,
                () -> AdeConfigRuns.plan(config("App", "java", ""), project, project, m),
                "never started here");
    }

    @Test
    void theLogNameIsSafeAndPerFolder() {
        String a = AdeConfigRuns.logName(tmp.resolve("a"), "Dev server: 5173/");
        assertTrue(a.endsWith("-Dev-server-5173.log"), a);
        assertFalse(a.equals(AdeConfigRuns.logName(tmp.resolve("b"), "Dev server: 5173/")));
    }

    /** A real run: its output goes to its log, the Running section lists it as started from the ADE, Stop ends it. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aStartedRunIsLoggedListedAndStopped() throws Exception {
        Path folder = Files.createDirectories(tmp.resolve("proj")).toRealPath();
        Files.writeString(folder.resolve("serve.sh"), "#!/bin/sh\necho \"serving $GREETING\"\nexec sleep 60\n");
        List<Path> shownLogs = new ArrayList<>();
        AdeConfigRuns runs = new AdeConfigRuns(tmp.resolve("logs"), (f, log) -> shownLogs.add(log));
        AdeConfigRuns.Run run =
                runs.start(with(config("Serve", "shell", "serve.sh"), "", "GREETING=ada", ""), folder, folder);
        try {
            Await.until(() -> read(run.log()).contains("serving ada"), "its output in its log");
            assertTrue(read(run.log()).startsWith("$ /bin/sh "), "the log starts with the command line");

            List<AdeRunningApps.IdeRun> listed = runs.runs(folder);
            assertEquals(1, listed.size());
            List<AdeRunningApps.App> apps = AdeRunningApps.merge(
                    folder, List.<ListeningProcess>of(), Map.of(), listed, Map.of(), Set.of(), Set.of(), List.of());
            AdeRunningApps.App app = apps.getFirst();
            assertEquals(AdeRunningApps.Source.ADE, app.source());
            assertEquals("Serve", app.name());
            assertEquals(tr("ade.running.byAde"), AdeRunningSection.sourceWords(app.source()));
            assertTrue(runs.runs(tmp).isEmpty(), "another folder's runs are not listed");

            AdeRunningApps.IdeRun ide = app.ide();
            assertNotNull(ide);
            ide.showLog().run();
            assertEquals(List.of(run.log()), shownLogs);
            ide.stop().run();
            assertTrue(run.process().waitFor(10, TimeUnit.SECONDS), "Stop ended it");
            Await.until(() -> runs.runs(folder).isEmpty(), "gone from Running");
        } finally {
            run.process().destroyForcibly();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return "";
        }
    }
}
