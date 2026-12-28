package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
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
     * folder's own debugger, and an npm script too; Java, the JVM languages and the compiled languages debug in an IDE window; a shell
     * script or a Make target has no debugger.
     */
    @Test
    void whichConfigurationsDebugAndWhere() {
        assertTrue(AdeConfigRuns.debugsHere(config("Py", "python", "app.py")));
        assertTrue(AdeConfigRuns.debugsHere(config("Mod", "python-module", "app")));
        assertTrue(AdeConfigRuns.debugsHere(config("Js", "node", "index.js")));
        assertFalse(AdeConfigRuns.debugsHere(config("App", "java", "")), "Java debugs in an IDE window");
        assertTrue(
                AdeConfigRuns.debugsHere(config("Npm", "npm", "start")),
                "an npm script: the package manager under js-debug, as the IDE window runs it");
        for (String type : List.of("python", "node", "java", "npm")) {
            assertTrue(AdeConfigRuns.debuggable(config("X", type, "x")), type);
        }
        assertFalse(AdeConfigRuns.debuggable(config("Serve", "shell", "serve.sh")));
        assertFalse(AdeConfigRuns.debuggable(config("Build", "make", "all")));
    }

    /**
     * A run's start time is read before its process is there. Read after, a source saved while the app started had an
     * earlier time than the run and did not count as changed, though the app might have read the old one.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // the script needs a POSIX sh
    void aRunsStartTimeIsFromBeforeItsProcess() throws Exception {
        Path folder = Files.createDirectories(tmp.resolve("app")).toRealPath();
        Files.writeString(folder.resolve("serve.sh"), "#!/bin/sh\nexec sleep 60\n");
        Path logs = tmp.resolve("logs");
        Instant time = Instant.parse("2026-12-28T10:00:00Z");
        List<Boolean> logThere = new ArrayList<>(); // the log is written before the process starts
        AdeConfigRuns runs = new AdeConfigRuns(logs, (f, log) -> {}, (r, again, done) -> {}, () -> {
            logThere.add(Files.exists(logs.resolve(AdeConfigRuns.logName(folder, "Serve"))));
            return time;
        });
        try {
            AdeConfigRuns.Run run = runs.start(config("Serve", "shell", "serve.sh"), folder, folder);
            assertEquals(time, run.started());
            assertEquals(List.of(false), logThere, "read once, before anything of the run is there");
        } finally {
            runs.stopAll();
        }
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
        AdeConfigRuns runs =
                new AdeConfigRuns(tmp.resolve("logs"), (f, log) -> shownLogs.add(log), (r, again, done) -> {});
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

    /**
     * Restart: a run knows what starts it again, and its end is waited for with what it started, even a child that
     * ignores a polite stop: the next start needs its port. Nothing starts once the window closed.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aRunEndsWithItsChildrenBeforeItStartsAgain() throws Exception {
        Path folder = Files.createDirectories(tmp.resolve("proj")).toRealPath();
        Files.writeString(
                folder.resolve("serve.sh"),
                "#!/bin/sh\nsh -c 'trap \"\" TERM; echo child $$; while :; do sleep 0.1; done' &\necho up\nwait\n");
        List<AdeConfigRuns.Again> asked = new ArrayList<>();
        AdeConfigRuns runs =
                new AdeConfigRuns(tmp.resolve("logs"), (f, log) -> {}, (r, again, done) -> asked.add(again));
        RunConfiguration cfg = config("Serve", "shell", "serve.sh");
        AdeConfigRuns.Run run = runs.start(cfg, folder, folder);
        List<ProcessHandle> children = new ArrayList<>();
        try {
            Await.until(() -> read(run.log()).matches("(?s).*child \\d+.*"), "the child runs");
            children.addAll(run.process().descendants().toList());
            assertFalse(children.isEmpty());

            AdeRunningApps.IdeRun listed = runs.runs(folder).getFirst();
            assertEquals(run.started(), listed.started());
            AdeRunningApps.Restart restart = listed.restart();
            assertNotNull(restart);
            restart.run(failed -> {});
            assertEquals(List.of(new AdeConfigRuns.Again(cfg, folder)), asked);

            assertTrue(AdeConfigRuns.end(run), "all of it ended");
            assertFalse(run.process().isAlive());
            assertTrue(children.stream().noneMatch(ProcessHandle::isAlive), "the child too");

            AdeConfigRuns.Run second = runs.start(cfg, folder, folder);
            runs.stopAll();
            children.addAll(second.process().descendants().toList());
            assertTrue(second.process().waitFor(10, TimeUnit.SECONDS));
            assertThrows(IOException.class, () -> runs.start(cfg, folder, folder), "the window closed");
        } finally {
            children.forEach(ProcessHandle::destroyForcibly);
            run.process().destroyForcibly();
        }
    }

    /** A worktree's setup command has no Restart, and its row says nothing of changed files. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aSetupCommandHasNoRestart() throws Exception {
        Path folder = Files.createDirectories(tmp.resolve("proj")).toRealPath();
        AdeConfigRuns runs = new AdeConfigRuns(tmp.resolve("logs"), (f, log) -> {}, (r, again, done) -> {});
        AdeConfigRuns.Run run = runs.startCommand("Setup", List.of("sleep", "60"), folder, Map.of());
        try {
            AdeRunningApps.IdeRun listed = runs.runs(folder).getFirst();
            assertNull(listed.restart());
            assertNull(listed.started());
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

    /**
     * A project that saved no run configuration gets the run its build file names: a JavaFX or Spring Boot pom's goal,
     * a Gradle build's {@code bootRun} or {@code run}; a build that names none gets nothing.
     */
    @Test
    void theRunABuildFileNamesIsFound() {
        Path folder = tmp.resolve("brisa");
        Map<Path, String> files = new java.util.HashMap<>();
        java.util.function.Function<Path, String> read = files::get;
        assertNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""), "no build file");

        files.put(folder.resolve("pom.xml"), pom("org.openjfx", "javafx-maven-plugin"));
        AdeConfigRuns.Found fx = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(fx);
        assertEquals("pom.xml", fx.file());
        assertEquals("mvn javafx:run", fx.config().name());
        assertEquals(AdeConfigRuns.MAVEN, fx.config().type());
        assertEquals("javafx:run", fx.config().target());
        assertNull(AdeConfigRuns.ideOnly(fx.config()), "the ADE starts it itself");
        assertTrue(AdeConfigRuns.debuggable(fx.config()), "its JVM can wait for the debugger");
        assertEquals("Maven", AdeConfigRuns.kindName(fx.config().type()));

        files.put(folder.resolve("pom.xml"), pom("org.springframework.boot", "spring-boot-maven-plugin"));
        assertEquals(
                "spring-boot:run",
                java.util.Objects.requireNonNull(
                                AdeConfigRuns.detect(folder, files::containsKey, read, "/opt/mvn/bin/mvn", ""))
                        .config()
                        .target());
        files.put(folder.resolve("pom.xml"), pom("org.apache.maven.plugins", "maven-jar-plugin"));
        assertNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""), "a library: nothing to run");
        files.remove(folder.resolve("pom.xml"));

        files.put(folder.resolve("build.gradle.kts"), "plugins {\n    application\n}\n");
        AdeConfigRuns.Found app = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(app);
        assertEquals("gradle run", app.config().name());
        assertEquals("build.gradle.kts", app.file());
        files.put(
                folder.resolve("build.gradle.kts"), "plugins { id(\"org.openjfx.javafxplugin\") version \"0.1.0\" }\n");
        assertEquals(
                "run",
                java.util.Objects.requireNonNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""))
                        .config()
                        .target());
        files.remove(folder.resolve("build.gradle.kts"));
        files.put(folder.resolve("build.gradle"), "plugins {\n  id 'org.springframework.boot' version '3.5.0'\n}\n");
        assertEquals(
                "bootRun",
                java.util.Objects.requireNonNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""))
                        .config()
                        .target());
        files.put(folder.resolve("build.gradle"), "apply plugin: 'application'\n");
        assertEquals(
                "run",
                java.util.Objects.requireNonNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""))
                        .config()
                        .target());
        files.put(folder.resolve("build.gradle"), "plugins { id 'java-library' }\n");
        assertNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""), "a Gradle library: nothing to run");
    }

    /**
     * A Node.js or Python project that saved no run configuration gets its run too: the {@code dev} script, else
     * {@code start}, by the folder's package manager; Django's {@code runserver}; a Flask or FastAPI app served; any
     * other main file run as a script.
     */
    @Test
    void aNodeOrPythonProjectsRunIsFound() {
        Path folder = tmp.resolve("web");
        Map<Path, String> files = new java.util.HashMap<>();
        java.util.function.Function<Path, String> read = files::get;

        files.put(folder.resolve("package.json"), "{\"scripts\": {\"start\": \"node server.js\", \"test\": \"jest\"}}");
        AdeConfigRuns.Found start = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(start);
        assertEquals("npm run start", start.config().name());
        assertEquals("start", start.config().target());
        assertEquals("package.json", start.file());
        assertNull(AdeConfigRuns.ideOnly(start.config()), "the ADE starts it itself");
        assertEquals(
                List.of("npm", "run", "start"),
                AdeConfigRuns.plan(
                                start.config(), folder, folder, new AdeConfigRuns.Machine(p -> false, p -> null, false))
                        .argv());

        files.put(
                folder.resolve("package.json"),
                "{\"scripts\": {\"start\": \"next start\", \"dev\": \"next dev\", \"build\": \"next build\"}}");
        files.put(folder.resolve("pnpm-lock.yaml"), "");
        AdeConfigRuns.Found dev = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(dev);
        assertEquals("pnpm run dev", dev.config().name(), "dev before start, by the folder's package manager");
        files.put(folder.resolve("package.json"), "{\"scripts\": {\"build\": \"tsc\"}}");
        assertNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""), "a library: nothing to run");
        files.put(folder.resolve("package.json"), "{ not json");
        assertNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""), "malformed: nothing");
        files.clear();

        files.put(
                folder.resolve("manage.py"),
                "import django\nfrom django.core.management import execute_from_command_line\n");
        files.put(folder.resolve("main.py"), "print('hi')\n");
        AdeConfigRuns.Found django = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(django);
        assertEquals("python manage.py runserver", django.config().name());
        assertEquals("manage.py", django.file());
        AdeConfigRuns.Machine venv =
                new AdeConfigRuns.Machine(p -> p.equals(folder.resolve(".venv/bin/python")), p -> null, false);
        assertEquals(
                List.of(
                        folder.resolve(".venv/bin/python").toString(),
                        folder.resolve("manage.py").toString(),
                        "runserver"),
                AdeConfigRuns.plan(django.config(), folder, folder, venv).argv(),
                "the folder's virtual environment");
        files.remove(folder.resolve("manage.py"));

        AdeConfigRuns.Found script = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(script);
        assertEquals("python main.py", script.config().name());
        files.remove(folder.resolve("main.py"));

        files.put(folder.resolve("app.py"), "from flask import Flask\napp = Flask(__name__)\n");
        AdeConfigRuns.Found flask = AdeConfigRuns.detect(folder, files::containsKey, read, "", "");
        assertNotNull(flask);
        assertEquals("flask run", flask.config().name());
        assertEquals(
                List.of("python3", "-m", "flask", "--app", "app:app", "run", "--reload"),
                AdeConfigRuns.plan(
                                flask.config(), folder, folder, new AdeConfigRuns.Machine(p -> false, p -> null, false))
                        .argv(),
                "served as Run File serves it");
        files.put(folder.resolve("app.py"), "from fastapi import FastAPI\napi = FastAPI()\n");
        assertEquals(
                "uvicorn app:api",
                java.util.Objects.requireNonNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""))
                        .config()
                        .name());

        files.put(folder.resolve("pom.xml"), pom("org.openjfx", "javafx-maven-plugin"));
        assertEquals(
                "mvn javafx:run",
                java.util.Objects.requireNonNull(AdeConfigRuns.detect(folder, files::containsKey, read, "", ""))
                        .config()
                        .name(),
                "the build tool's run comes first");
    }

    /** A found Maven or Gradle run starts with the project's wrapper, else the Settings command, else the tool. */
    @Test
    void aFoundRunStartsWithTheWrapperElseTheTool() {
        Path folder = tmp.resolve("brisa");
        AdeConfigRuns.Machine none = new AdeConfigRuns.Machine(p -> false, p -> null, false);
        RunConfiguration fx = mavenRun("");
        assertEquals(
                List.of("mvn", "javafx:run"),
                AdeConfigRuns.plan(fx, folder, folder, none).argv());
        assertEquals(folder, AdeConfigRuns.plan(fx, folder, folder, none).dir());
        assertEquals(
                List.of("/opt/maven/bin/mvn", "-q", "javafx:run"),
                AdeConfigRuns.plan(mavenRun("/opt/maven/bin/mvn -q"), folder, folder, none)
                        .argv(),
                "the Settings command");
        Path worktree = tmp.resolve("brisa-wt");
        AdeConfigRuns.Machine wrapped =
                new AdeConfigRuns.Machine(p -> p.equals(worktree.resolve("mvnw")), p -> null, false);
        assertEquals(
                List.of(worktree.resolve("mvnw").toString(), "javafx:run"),
                AdeConfigRuns.plan(fx, folder, worktree, wrapped).argv(),
                "the worktree's own wrapper, in the worktree");
        AdeConfigRuns.Machine windows = new AdeConfigRuns.Machine(p -> false, p -> null, true);
        RunConfiguration gradle = new RunConfiguration(
                "gradle run", AdeConfigRuns.GRADLE, "run", "", "", "", "", "", "", "", "", "", "", false, "");
        assertEquals(
                List.of("cmd.exe", "/c", "gradle", "run"),
                AdeConfigRuns.plan(gradle, folder, folder, windows).argv());
    }

    private static RunConfiguration mavenRun(String command) {
        return new RunConfiguration(
                "mvn javafx:run",
                AdeConfigRuns.MAVEN,
                "javafx:run",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                command,
                "",
                false,
                "");
    }

    private static String pom(String group, String artifact) {
        return "<project><modelVersion>4.0.0</modelVersion><groupId>x</groupId><artifactId>brisa</artifactId>"
                + "<version>1</version><build><plugins><plugin><groupId>" + group + "</groupId><artifactId>"
                + artifact + "</artifactId><version>1.0</version></plugin></plugins></build></project>";
    }

    /**
     * A Maven or Gradle run read off the project's files debugs with its app's JVM waiting for the debugger:
     * javafx:run through a java script with the agent (it takes no JVM option on the command line), spring-boot:run
     * with the agent in its jvmArguments, a Gradle task with --debug-jvm. Another Maven goal has no Debug.
     */
    @Test
    void aFoundMavenOrGradleRunDebugsWithItsJvmWaiting() {
        Path folder = tmp.resolve("brisa");
        AdeConfigRuns.Machine none = new AdeConfigRuns.Machine(p -> false, p -> null, false);
        Path script = tmp.resolve("java-debug.sh");
        RunConfiguration fx = mavenRun("");
        assertTrue(AdeConfigRuns.debugsBuildRun(fx));
        assertTrue(AdeConfigRuns.debugsHere(fx), "on the folder's own debugger");
        assertTrue(AdeConfigRuns.debuggable(fx));
        assertEquals(
                List.of("mvn", "-Djavafx.executable=" + script, "javafx:run"),
                AdeConfigRuns.debugPlan(fx, folder, folder, none, 40123, script).argv());

        RunConfiguration boot = new RunConfiguration(
                "mvn spring-boot:run",
                AdeConfigRuns.MAVEN,
                "spring-boot:run",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                false,
                "");
        assertEquals(
                List.of(
                        "mvn",
                        "-Dspring-boot.run.jvmArguments=-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,"
                                + "address=127.0.0.1:40123",
                        "spring-boot:run"),
                AdeConfigRuns.debugPlan(boot, folder, folder, none, 40123, null).argv());

        RunConfiguration gradle = new RunConfiguration(
                "gradle bootRun", AdeConfigRuns.GRADLE, "bootRun", "", "", "", "", "", "", "", "", "", "", false, "");
        AdeConfigRuns.Machine wrapped =
                new AdeConfigRuns.Machine(p -> p.equals(folder.resolve("gradlew")), p -> null, false);
        assertEquals(
                List.of(folder.resolve("gradlew").toString(), "bootRun", "--debug-jvm"),
                AdeConfigRuns.debugPlan(gradle, folder, folder, wrapped, -1, null)
                        .argv(),
                "Gradle's own debug option; the port is the one its JVM names");

        RunConfiguration exec = new RunConfiguration(
                "mvn exec:java", AdeConfigRuns.MAVEN, "exec:java", "", "", "", "", "", "", "", "", "", "", false, "");
        assertFalse(AdeConfigRuns.debugsBuildRun(exec));
        assertFalse(AdeConfigRuns.debuggable(exec), "no Debug for a goal whose JVM the ADE cannot make wait");
        assertThrows(
                IllegalArgumentException.class, () -> AdeConfigRuns.debugPlan(exec, folder, folder, none, 1, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> AdeConfigRuns.debugPlan(fx, folder, folder, none, 1, null),
                "javafx:run needs its java script");
    }

    /** The java script javafx:run runs under the debugger: the agent on the port, then the plugin's arguments. */
    @Test
    void theJavaScriptCarriesTheAgentAndTheArguments() {
        String sh = AdeConfigRuns.javaWrapperScript(40123, false);
        assertTrue(sh.startsWith("#!/bin/sh\n"), sh);
        assertTrue(sh.contains("$JAVA_HOME/bin/java"), "the Java Maven runs on");
        assertTrue(
                sh.contains(
                        "exec \"$JAVA\" -agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:40123"
                                + " \"$@\""),
                sh);
        String cmd = AdeConfigRuns.javaWrapperScript(40123, true);
        assertTrue(cmd.contains("address=127.0.0.1:40123 %*"), cmd);
        assertTrue(cmd.contains("%JAVA_HOME%\\bin\\java.exe"), cmd);
    }

    /**
     * A real javafx:run under the debugger, without Maven: the script the ADE writes runs java with the agent, and the
     * JVM waits on the port (as a JavaFX app's JVM would before its window).
     */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void theJavaScriptStartsAJvmThatWaitsForTheDebugger() throws Exception {
        int port = com.editora.test.JdwpAttachRetry.freeLoopbackPort();
        Path script = tmp.resolve("java-debug.sh");
        Files.writeString(script, AdeConfigRuns.javaWrapperScript(port, false));
        assertTrue(script.toFile().setExecutable(true, true));
        Path log = tmp.resolve("out.log");
        ProcessBuilder pb = new ProcessBuilder(script.toString(), "-version");
        pb.redirectErrorStream(true);
        pb.redirectOutput(log.toFile());
        Process p = pb.start();
        try {
            Await.until(
                    () -> com.editora.test.JdwpAttachRetry.probe("127.0.0.1", port, 200)
                            == com.editora.test.JdwpAttachRetry.Probe.ACCEPTING,
                    "the JVM listens for the debugger on " + port);
            assertTrue(p.isAlive(), "and waits there: suspend=y");
            assertEquals(port, WindowlessDebugLaunches.bannerPort(log), "its banner names the port");
        } finally {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            p.waitFor(10, TimeUnit.SECONDS);
        }
    }
}
