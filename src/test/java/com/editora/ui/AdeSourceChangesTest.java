package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.editora.git.GitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The files changed since an app started: which files count, from when, for which apps, and how often it looks. */
class AdeSourceChangesTest {

    private static final Instant START = Instant.parse("2026-12-27T10:00:00Z");

    @TempDir
    Path tmp;

    private Path folder;
    private long now;

    @BeforeEach
    void setUp() throws Exception {
        folder = Files.createDirectories(tmp.toRealPath().resolve("app"));
    }

    private void file(String name, long secondsAfterStart) throws Exception {
        Path f = folder.resolve(name);
        Files.createDirectories(f.getParent());
        Files.writeString(f, name);
        Files.setLastModifiedTime(f, FileTime.from(START.plusSeconds(secondsAfterStart)));
    }

    private static AdeRunningApps.App app(long pid, AdeRunningApps.Source source, Instant started) {
        return new AdeRunningApps.App(pid, "app", "java", List.of(), source, null, null).withStarted(started);
    }

    private AdeSourceChanges.Changes changes(AdeRunningApps.App app) {
        return new AdeSourceChanges().stamp(folder, List.of(app)).getFirst().changes();
    }

    @Test
    void onlySourcesChangedAfterTheStartCount() throws Exception {
        file("src/Before.java", -5);
        file("src/App.java", 5);
        file("web/site.css", 9);
        file("README.md", 5);
        file("src/test/java/AppTest.java", 5);
        file("package-lock.json", 5);
        file("server.log", 5);
        file(".idea/workspace.xml", 5);
        file("node_modules/x/index.js", 5);

        AdeSourceChanges.Changes c = changes(app(1, AdeRunningApps.Source.ADE, START));
        assertEquals(new AdeSourceChanges.Changes(2, List.of("web/site.css", "src/App.java")), c, "the latest first");
        assertNull(changes(app(1, AdeRunningApps.Source.ADE, START.plusSeconds(60))), "started after them all");
    }

    @Test
    void inARepositoryWhatGitIgnoresDoesNotCountAndADeletedFileDoes() throws Exception {
        assertTrue(GitService.runBackground(folder, false, "init", "-q").ok());
        file(".gitignore", -50);
        Files.writeString(folder.resolve(".gitignore"), "generated/\n");
        file("generated/Made.java", 5);
        file("src/New.java", 5);
        file("lib/Gone.java", -50);
        assertTrue(GitService.runBackground(folder, false, "add", "-A").ok());
        assertEquals(
                List.of("src/New.java"),
                changes(app(1, AdeRunningApps.Source.ADE, START)).latest());

        Files.delete(folder.resolve("lib/Gone.java"));
        Files.setLastModifiedTime(folder.resolve("lib"), FileTime.from(START.plusSeconds(7)));
        assertEquals(
                List.of("lib/Gone.java", "src/New.java"),
                changes(app(1, AdeRunningApps.Source.ADE, START)).latest());
    }

    @Test
    void eachAppIsCountedFromItsOwnStart() throws Exception {
        for (int i = 1; i <= 8; i++) {
            file("src/F" + i + ".java", i * 10L);
        }
        List<AdeRunningApps.App> stamped = new AdeSourceChanges()
                .stamp(
                        folder,
                        List.of(
                                app(1, AdeRunningApps.Source.ADE, START),
                                app(2, AdeRunningApps.Source.AGENT, START.plusSeconds(65))));
        assertEquals(8, stamped.get(0).changes().count());
        assertEquals(AdeSourceChanges.NAMES, stamped.get(0).changes().latest().size(), "only the latest are named");
        assertEquals(
                List.of("src/F8.java", "src/F7.java"), stamped.get(1).changes().latest());
    }

    /** Linux tells a process's start up to a second early: a file saved just before it must not look newer. */
    @Test
    void aScannedProcessGetsASecondOfSlackAndTheAdesOwnRunNone() {
        assertEquals(START, AdeSourceChanges.since(app(1, AdeRunningApps.Source.ADE, START)));
        assertEquals(START.plusSeconds(1), AdeSourceChanges.since(app(1, AdeRunningApps.Source.OUTSIDE, START)));
        assertNull(AdeSourceChanges.since(app(1, AdeRunningApps.Source.ADE, null)), "no start known: nothing said");
    }

    @Test
    void anAppThatReloadsItselfIsNotCountedAndNothingIsRead() {
        List<Path> listed = new ArrayList<>();
        AdeSourceChanges counter = new AdeSourceChanges(
                f -> {
                    listed.add(f);
                    return List.of();
                },
                () -> now);
        List<AdeRunningApps.App> apps =
                List.of(app(1, AdeRunningApps.Source.ADE, START).withReloads(true));
        assertSame(apps, counter.stamp(folder, apps));
        assertEquals(List.of(), listed);
    }

    /** A count that took a while is not made again at once, unless an app started or the folder is another one. */
    @Test
    void itRestsAfterASlowCount() {
        int[] lists = {0};
        AdeSourceChanges counter = new AdeSourceChanges(
                f -> {
                    lists[0]++;
                    now += 1_000; // each count takes this long
                    return List.of();
                },
                () -> now);
        List<AdeRunningApps.App> one = List.of(app(1, AdeRunningApps.Source.ADE, START));
        counter.stamp(folder, one);
        counter.stamp(folder, one);
        assertEquals(1, lists[0], "resting");
        now += 1_000L * AdeSourceChanges.REST;
        counter.stamp(folder, one);
        assertEquals(2, lists[0], "rested");
        counter.stamp(folder, List.of(app(2, AdeRunningApps.Source.ADE, START.plusSeconds(3))));
        assertEquals(3, lists[0], "restarted: counted at once");
    }

    @Test
    void aFolderTooLargeSaysNothing() {
        List<String> many = java.util.Collections.nCopies(AdeSourceChanges.MAX_FILES + 1, "src/A.java");
        AdeSourceChanges counter = new AdeSourceChanges(f -> many, () -> now);
        assertNull(counter.stamp(folder, List.of(app(1, AdeRunningApps.Source.ADE, START)))
                .getFirst()
                .changes());
    }

    @Test
    void programsThatReloadThemselvesAreTold() {
        for (String line : List.of(
                "node /p/node_modules/.bin/vite",
                "node /p/node_modules/vite/bin/vite.js --port 5173",
                "node /p/node_modules/.bin/next dev",
                "node C:\\p\\node_modules\\nodemon\\bin\\nodemon.js app.js",
                "node --watch server.js",
                "python -m uvicorn app:app --reload",
                "python manage.py runserver",
                "python -m flask --app web run --debug",
                "python3 -m http.server",
                "mvn quarkus:dev",
                "dotnet watch run",
                "npx react-scripts start")) {
            assertTrue(AdeReloaders.reloads(List.of(line.split(" "))), line);
        }
        for (String line : List.of(
                "node server.js",
                "node /p/node_modules/.bin/vite preview",
                "node /p/node_modules/.bin/next start",
                "python manage.py runserver --noreload",
                "python -m flask run",
                "java -jar app.jar --debug",
                "mvn javafx:run",
                "mvn spring-boot:run",
                "npm run dev")) {
            assertFalse(AdeReloaders.reloads(List.of(line.split(" "))), line);
        }
    }
}
