package com.editora.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.editor.MenuChords;
import com.editora.process.ListeningProcess;
import com.editora.process.ListeningScan;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.terminal.TerminalPalette;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Run pane's Running section (docs/ade-side-panes.md): the apps of the chat's folder from the scan and the IDE's
 * runs, one row per process with where it came from; Open, Show Log and Stop, which asks first for a process Editora
 * did not start; the commands on the row the keyboard is in; and a scan that runs one at a time, only while the pane
 * shows in a window on screen, and stops when it hides. The last test finds a real server a child JVM runs.
 */
@Tag("fx")
class AdeRunningSectionFxTest {

    @TempDir
    Path tmp;

    private Path folder;
    private final Host host = new Host();
    private final List<Stage> stages = new ArrayList<>();
    private final List<Process> started = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws IOException {
        folder = Files.createDirectories(tmp.toRealPath().resolve("app"));
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        started.forEach(Process::destroyForcibly);
    }

    /** A host whose scan, IDE runs and agents a test sets; whose scans wait in a queue the test runs. */
    static final class Host implements AdePaneHost {
        volatile List<ListeningProcess> found = List.of();
        volatile @Nullable ListeningScan real;
        final List<AdeRunningApps.IdeRun> ide = new CopyOnWriteArrayList<>();
        volatile Set<Long> agents = Set.of();
        final ConcurrentLinkedQueue<Runnable> queued = new ConcurrentLinkedQueue<>();
        /** Run scans at once on the calling thread instead of queueing them. */
        volatile boolean direct;

        final List<String> urls = new ArrayList<>();
        final List<String> opened = new ArrayList<>();
        final List<String> questions = new ArrayList<>();
        boolean answer;
        final List<Long> stopped = new ArrayList<>();
        int scansRun;

        @Override
        public ListeningScan listening() {
            ListeningScan r = real;
            return r != null
                    ? r
                    : where -> {
                        scansRun++;
                        return found;
                    };
        }

        @Override
        public List<AdeRunningApps.IdeRun> ideRuns(Path folder) {
            return List.copyOf(ide);
        }

        @Override
        public Set<Long> agentPids(Path folder) {
            return agents;
        }

        @Override
        public List<AdeRunningApps.Parent> parents(long pid) {
            return real != null ? AdeRunningApps.parentsOf(pid) : List.of();
        }

        @Override
        public List<String> argv(long pid) {
            return List.of("java", "-jar", "ide.jar");
        }

        @Override
        public boolean confirmStop(String title, String question) {
            questions.add(question);
            return answer;
        }

        final List<java.time.@Nullable Instant> stoppedStarts = new ArrayList<>();

        @Override
        public java.time.@Nullable Instant startOf(long pid) {
            return java.time.Instant.ofEpochSecond(pid);
        }

        @Override
        public void stopProcess(long pid, java.time.@Nullable Instant started) {
            stopped.add(pid);
            stoppedStarts.add(started);
        }

        @Override
        public Executor scans() {
            return task -> {
                if (direct) {
                    task.run();
                } else {
                    queued.add(task);
                }
            };
        }

        /** Runs the scans waiting, off the FX thread as the app does. */
        void runQueued() throws Exception {
            CompletableFuture.runAsync(() -> {
                        Runnable task;
                        while ((task = queued.poll()) != null) {
                            task.run();
                        }
                    })
                    .get(60, TimeUnit.SECONDS);
        }

        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {
            opened.add(file + ":" + line);
        }

        @Override
        public void showInIde(Path folder, String toolWindow) {
            opened.add("tool " + toolWindow);
        }

        @Override
        public boolean ideWindowOn(Path folder) {
            return false;
        }

        @Override
        public void openUrl(String url) {
            urls.add(url);
        }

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

    private AdePanes panes() {
        AdePanes panes = new AdePanes(new KeymapManager(), host);
        Stage stage = new Stage();
        stage.setScene(new Scene(panes.view(), 560, 700));
        stage.show();
        stages.add(stage);
        return panes;
    }

    /** The Run pane on screen for {@code chat}, and its section, after its first scan ran and was drawn. */
    private AdeRunningSection shown(AdePanes panes, TranscriptModel chat) throws Exception {
        FxTestSupport.runOnFx(() -> {
            panes.follow(chat, folder);
            panes.show("runTest");
        });
        AdeRunningSection section = FxTestSupport.callOnFx(() -> ((AdeRunTestPane) panes.pane("runTest")).apps());
        FxTestSupport.awaitFxCondition(() -> !host.queued.isEmpty() || section.apps() != null, "the first scan");
        host.runQueued();
        FxTestSupport.awaitFxCondition(() -> section.apps() != null, "the first scan drawn");
        // Open goes to the Preview pane (B5): here a list, so the Run pane stays on screen; AdePanesFxTest has the real
        // one.
        FxTestSupport.runOnFx(() -> section.setPreview(url -> host.urls.add("preview " + url)));
        return section;
    }

    private static TranscriptEvent.ToolCall bash(String id, String command) {
        return new TranscriptEvent.ToolCall(
                new AcpJson.ToolCall(id, "Run " + command, "execute", "completed", List.of(), "", command));
    }

    @Test
    void theRunPaneListsTheFoldersAppsWithWhereEachCameFrom() throws Exception {
        Path log = Files.writeString(folder.resolve("server.log"), "listening\n");
        AdeRunningApps.IdeRun run = new AdeRunningApps.IdeRun(500, folder, () -> {}, () -> {});
        host.ide.add(run);
        host.agents = Set.of(42L);
        host.found = List.of(
                new ListeningProcess(10, List.of(8081), List.of("node", "/x/server.js"), folder),
                new ListeningProcess(11, List.of(8000), List.of("python3", "-m", "http.server"), folder),
                new ListeningProcess(500, List.of(8080), List.of("java", "-jar", "ide.jar"), folder));
        TranscriptModel chat = new TranscriptModel();
        chat.add(bash("c1", "node server.js > server.log 2>&1 &"));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, chat);
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of("node server.js > server.log 2>&1 &"), section.commands(), "the chat's commands");
            List<AdeRunningApps.App> apps = Objects.requireNonNull(section.apps());
            assertEquals(
                    List.of(11L, 500L, 10L),
                    apps.stream().map(AdeRunningApps.App::pid).toList(),
                    "by port");
            assertEquals("", section.emptyText(), "something runs");
            assertEquals(
                    tr(
                            "ade.running.row",
                            "java -jar ide.jar",
                            tr("ade.running.detail", ":8080", tr("ade.running.byIde"), 500)),
                    section.rowText(500),
                    "an IDE run, deduplicated with its listening process");
            assertEquals(
                    tr(
                            "ade.running.row",
                            "node server.js",
                            tr("ade.running.detail", ":8081", tr("ade.running.byAgent"), 10)),
                    section.rowText(10));
            assertEquals(
                    tr(
                            "ade.running.row",
                            "python -m http.server",
                            tr("ade.running.detail", ":8000", tr("ade.running.outside"), 11)),
                    section.rowText(11));
            List<Button> ide = Objects.requireNonNull(section.buttons(500));
            List<Button> agent = Objects.requireNonNull(section.buttons(10));
            List<Button> outside = Objects.requireNonNull(section.buttons(11));
            assertTrue(ide.get(1).isVisible(), "an IDE run has its Run window as its log");
            assertTrue(agent.get(1).isVisible(), "the agent's command named a file");
            assertFalse(outside.get(1).isVisible(), "no log known: no Log button");
            assertTrue(outside.get(0).isVisible(), "it listens: Open");
            for (Button b : agent) {
                assertFalse(
                        b.getAccessibleText() == null || b.getAccessibleText().isBlank(), "named: " + b.getText());
            }
            assertTrue(agent.get(0)
                    .getAccessibleText()
                    .startsWith(tr("ade.running.openTip", "node server.js", "http://localhost:8081")));

            agent.get(0).fire();
            assertEquals(List.of("preview http://localhost:8081"), host.urls, "Open: the port in the Preview pane");
            agent.get(1).fire();
            AdeRunLog shown = section.log();
            assertNotNull(shown, "Show Log: the file the agent's command wrote, under its row (T9, D9)");
            assertEquals(log, shown.file());
            assertEquals(List.of(), host.opened, "not in the IDE window");
            shown.openInIdeButton().fire();
            assertEquals(List.of(log + ":0"), host.opened, "Open in IDE: the IDE window, as before");
            shown.closeButton().fire();
        });
    }

    @Test
    void manyAppsScrollInsideThePaneAndLeaveTheTestsOnScreen() throws Exception {
        // 2026-12-11: fifty listening processes made the section taller than the window: the pane drew over the title
        // bar and the tests went off the bottom. The rows now scroll, capped at a share of the pane.
        List<ListeningProcess> many = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            many.add(new ListeningProcess(
                    1000 + i, List.of(30000 + i), List.of("node", "/x/server" + i + ".js"), folder));
        }
        host.found = many;
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            Scene scene = section.view.getScene();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals(50, Objects.requireNonNull(section.apps()).size());
            Scene scene = section.view.getScene();
            AdeRunTestPane pane = (AdeRunTestPane) panes.pane("runTest");
            double paneHeight = pane.root.getHeight();
            javafx.scene.control.ScrollPane scroller = section.scroller();
            assertTrue(scroller.isVisible(), "the rows show");
            assertTrue(
                    scroller.getHeight() <= paneHeight * AdeRunningSection.SHARE + 1,
                    "the rows take at most their share: " + scroller.getHeight() + " of " + paneHeight);
            javafx.scene.Node list = pane.root.lookup(".ade-run-list");
            assertNotNull(list);
            javafx.geometry.Bounds tests = list.localToScene(list.getBoundsInLocal());
            assertTrue(tests.getMaxY() <= scene.getHeight() + 1, "the tests stay in the window: " + tests);
            javafx.geometry.Bounds column =
                    panes.view().localToScene(panes.view().getBoundsInLocal());
            assertTrue(column.getMinY() >= -1, "nothing draws above the window: " + column);
            assertNotNull(panes.view().getClip(), "the column clips a pane taller than itself");
        });
        // The keyboard reaching the last row scrolls it into sight.
        FxTestSupport.runOnFx(() -> {
            javafx.scene.Node last = section.view.lookupAll(".ade-running-name").stream()
                    .reduce((a, b) -> b)
                    .orElseThrow();
            last.requestFocus();
        });
        FxTestSupport.awaitFxCondition(() -> section.scroller().getVvalue() > 0.9, "the focused last row scrolled in");
    }

    @Test
    void stopAsksFirstForAProcessEditoraDidNotStartAndNeverForAnIdeRun() throws Exception {
        int[] ideStops = {0};
        int[] ideLogs = {0};
        host.ide.add(new AdeRunningApps.IdeRun(500, folder, () -> ideStops[0]++, () -> ideLogs[0]++));
        host.found = List.of(
                new ListeningProcess(2716091, List.of(8080), List.of("/usr/bin/java", "-jar", "a.jar"), folder));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            Button stop = Objects.requireNonNull(section.buttons(2716091)).get(2);
            host.answer = false;
            stop.fire();
            assertEquals(
                    List.of(tr("ade.running.stopQuestion", "java", 2716091L, ":8080")), host.questions, "asked first");
            assertTrue(host.questions.getFirst().contains("wasn't started by Editora"), host.questions.getFirst());
            assertEquals(List.of(), host.stopped, "no: nothing is stopped");
            host.answer = true;
            stop.fire();
            assertEquals(List.of(2716091L), host.stopped, "yes: stopped");
            assertEquals(
                    List.of(java.time.Instant.ofEpochSecond(2716091L)),
                    host.stoppedStarts,
                    "the start the scan saw goes with the Stop, so a reused id is refused");
            assertTrue(section.waiting(), "a scan follows soon, so the row goes");

            List<Button> ide = Objects.requireNonNull(section.buttons(500));
            ide.get(2).fire();
            assertEquals(1, ideStops[0], "the IDE's own Stop");
            assertEquals(2, host.questions.size(), "not asked");
            ide.get(1).fire();
            assertEquals(1, ideLogs[0], "the IDE window's Run tool window");
            assertFalse(ide.get(0).isVisible(), "it listens on nothing: no Open");
            assertFalse(section.open(section.apps().getLast()), "Open has no port to open");
            assertFalse(section.showLog(null));
            assertFalse(section.stopApp(null));
        });
        assertEquals(tr("ade.running.stopQuestionNoPort", "sh", 7L), FxTestSupport.callOnFx(() -> {
            host.questions.clear();
            section.stopApp(new AdeRunningApps.App(7, "x", "sh", List.of(), AdeRunningApps.Source.OUTSIDE, null, null));
            return host.questions.getFirst();
        }));
    }

    /**
     * ADE re-check 2026-12-11, F3: the row of an app the chat's agent started says so, but Stop's question said "It
     * wasn't started by Editora." It names the agent now; an app from outside keeps its wording.
     */
    @Test
    void stopsQuestionForAnAppTheAgentStartedSaysTheAgentStartedIt() throws Exception {
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            host.answer = false;
            section.stopApp(
                    new AdeRunningApps.App(8, "x", "python", List.of(8765), AdeRunningApps.Source.AGENT, null, null));
            section.stopApp(new AdeRunningApps.App(9, "x", "sh", List.of(), AdeRunningApps.Source.AGENT, null, null));
            assertEquals(
                    List.of(
                            tr("ade.running.stopQuestionAgent", "python", 8L, ":8765"),
                            tr("ade.running.stopQuestionAgentNoPort", "sh", 9L)),
                    host.questions);
            assertTrue(host.questions.stream().noneMatch(q -> q.contains("Editora")), host.questions.toString());
            assertTrue(host.questions.stream().allMatch(q -> q.contains("agent")), host.questions.toString());
        });
    }

    /** Whether the keyboard is in {@code pid}'s row. */
    private static boolean owns(AdeRunningSection section, long pid) {
        javafx.scene.control.Label name = Objects.requireNonNull(section.rowName(pid));
        return name.getScene() != null && name.getScene().getFocusOwner() == name;
    }

    /**
     * CI, 2026-12-11: the rows are the scroller's content (#2300), which joins the scene only once the scroller has its
     * skin, at the pulse after it first shows. A focus asked before that pulse (the Run pane's focus right after the
     * first scan drew) went nowhere, and {@link #theCommandsActOnTheRowTheKeyboardIsInElseTheFirst} timed out on every
     * CI try. Taking the skin away puts the scroller back in that state.
     */
    private AdeRunningApps.IdeRun adeRun(long pid, AdeRunningApps.Restart restart, java.time.Instant started) {
        return new AdeRunningApps.IdeRun(pid, folder, () -> host.stopped.add(pid), () -> {}, "Serve", restart, started);
    }

    /** Runs the scan the section asked for and waits until it is drawn. */
    private void rescan(AdeRunningSection section) throws Exception {
        FxTestSupport.runOnFx(section::tick);
        FxTestSupport.awaitFxCondition(() -> !host.queued.isEmpty(), "a scan");
        host.runQueued();
        FxTestSupport.awaitFxCondition(() -> !section.inFlight(), "the scan drawn");
    }

    @Test
    void aRowSaysHowManyFilesChangedSinceItsAppStarted() throws Exception {
        java.time.Instant start = java.time.Instant.now().minusSeconds(60);
        host.ide.add(adeRun(700, done -> {}, start));
        host.found = List.of(new ListeningProcess(11, List.of(8000), List.of("node", "a.js"), folder));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        assertEquals("", FxTestSupport.callOnFx(() -> section.changedText(700)), "nothing changed");
        String before = FxTestSupport.callOnFx(() -> section.rowText(700));

        for (int i = 0; i < 7; i++) {
            Files.writeString(folder.resolve("F" + i + ".java"), "x");
        }
        FxTestSupport.runOnFx(() -> section.countWith(new AdeSourceChanges()));
        rescan(section);
        FxTestSupport.runOnFx(() -> {
            String said = tr("ade.running.changed", 7);
            assertEquals(said, section.changedText(700));
            assertEquals(tr("ade.running.rowChanged", before, said), section.rowText(700), "spoken too");
            assertEquals(said, section.changedText(11), "an app from elsewhere says it too");
            AdeRunningApps.App app = Objects.requireNonNull(section.apps()).stream()
                    .filter(a -> a.pid() == 700)
                    .findFirst()
                    .orElseThrow();
            assertTrue(AdeRunningSection.changedTip(app.changes()).endsWith(tr("ade.running.changedMore", 2)));
            assertTrue(Objects.requireNonNull(section.restartButton(700)).isVisible());
            assertFalse(
                    Objects.requireNonNull(section.restartButton(11)).isVisible(),
                    "Editora does not know how it was started");
            assertFalse(section.restartApp(Objects.requireNonNull(section.apps()).stream()
                    .filter(a -> a.pid() == 11)
                    .findFirst()
                    .orElseThrow()));
        });
    }

    @Test
    void restartSaysWhatItDoesAndGivesTheKeyboardBackToTheAppsNewRow() throws Exception {
        List<java.util.function.Consumer<@Nullable String>> asked = new ArrayList<>();
        host.ide.add(adeRun(700, asked::add, java.time.Instant.now()));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            section.focus();
            Button restart = Objects.requireNonNull(section.restartButton(700));
            restart.requestFocus();
            restart.fire();
            restart.fire();
            assertEquals(1, asked.size(), "a second press while it restarts does nothing");
            assertEquals(tr("ade.running.restarting", "Serve"), section.noteText());
            assertTrue(section.note().isFocused(), "the row goes with its process: the keyboard waits here");
        });
        host.ide.clear();
        rescan(section);
        assertEquals(
                tr("ade.running.restarting", "Serve"), FxTestSupport.callOnFx(section::noteText), "gone, not back yet");

        host.ide.add(adeRun(701, asked::add, java.time.Instant.now()));
        FxTestSupport.runOnFx(() -> asked.getFirst().accept(null));
        rescan(section);
        FxTestSupport.runOnFx(() -> {
            assertEquals("", section.noteText());
            assertTrue(Objects.requireNonNull(section.rowName(701)).isFocused(), "the keyboard is on the app again");
        });
    }

    @Test
    void aRestartThatFailsSaysWhyAndCanBeTriedAgain() throws Exception {
        List<java.util.function.Consumer<@Nullable String>> asked = new ArrayList<>();
        host.ide.add(adeRun(700, asked::add, java.time.Instant.now()));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            AdeRunningApps.App app = section.target();
            assertTrue(section.restartApp(app));
            asked.getFirst().accept("no such program");
            assertEquals("no such program", section.noteText());
            assertFalse(section.note().isFocused(), "the keyboard was elsewhere: it stays there");
            assertTrue(section.restartApp(app), "again");
            assertEquals(2, asked.size());
        });
    }

    @Test
    void theFirstRowTakesTheKeyboardBeforeItsScrollerHasItsSkin() throws Exception {
        host.found = List.of(new ListeningProcess(1, List.of(3000), List.of("node", "a.js"), folder));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            // As before the scroller's first pulse: no skin, its rows not in the scene. The content leaves the old
            // skin first: dropped with the content still in it, the disposed skin's view kept it as a child, and the
            // next skin taking it asked the disposed one for its ScrollPane, now null (an NPE, when no pulse had come
            // between: a flake).
            javafx.scene.Node content = section.scroller().getContent();
            section.scroller().setContent(null);
            section.scroller().setSkin(null);
            section.scroller().setContent(content);
            assertNull(Objects.requireNonNull(section.rowName(1)).getScene(), "the row is out of the scene");
            assertTrue(section.focus());
            assertTrue(owns(section, 1), "the first row has the keyboard at once");
        });
    }

    @Test
    void theCommandsActOnTheRowTheKeyboardIsInElseTheFirst() throws Exception {
        host.found = List.of(
                new ListeningProcess(1, List.of(3000), List.of("node", "a.js"), folder),
                new ListeningProcess(2, List.of(4000), List.of("node", "b.js"), folder));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            panes.register(registry);
            registry.run(AdeRunningSection.OPEN);
            assertEquals(List.of("preview http://localhost:3000"), host.urls, "no row has the keyboard: the first");
            registry.run(AdeRunningSection.OPEN_IN_BROWSER);
            assertEquals("http://localhost:3000", host.urls.getLast(), "the system browser's Open");
            panes.pane("runTest").focus();
        });
        FxTestSupport.awaitFxCondition(() -> owns(section, 1), "Focus: the first app's row");
        FxTestSupport.runOnFx(() -> Objects.requireNonNull(section.rowName(2)).requestFocus());
        FxTestSupport.awaitFxCondition(() -> owns(section, 2), "the second row");
        FxTestSupport.runOnFx(() -> {
            registry.run(AdeRunningSection.OPEN);
            assertEquals("preview http://localhost:4000", host.urls.getLast(), "the row the keyboard is in");
            host.answer = false;
            registry.run(AdeRunningSection.STOP);
            assertEquals(List.of(tr("ade.running.stopQuestion", "node", 2L, ":4000")), host.questions);
            registry.run(AdeRunningSection.SHOW_LOG); // no log known: nothing
            assertEquals(List.of(), host.opened);

            ContextMenu menu = Objects.requireNonNull(section.menu(2));
            List<String> tags =
                    menu.getItems().stream().map(MenuChords::commandOf).toList();
            assertEquals(
                    List.of(AdeRunningSection.OPEN, AdeRunningSection.OPEN_IN_BROWSER, AdeRunningSection.STOP),
                    tags,
                    "each row tagged (MENU-05)");
            for (MenuItem item : menu.getItems()) {
                assertFalse(item.getText().isBlank());
                assertNotNull(item.getGraphic(), item.getText() + " has an icon");
            }
            menu.getItems().getFirst().fire();
            assertEquals("preview http://localhost:4000", host.urls.getLast());
            menu.getItems().get(1).fire();
            assertEquals("http://localhost:4000", host.urls.getLast(), "the menu's system browser row");
        });
    }

    @Test
    void oneScanRunsAtATimeOnlyWhileShownAndOnScreenAndHidingStopsIt() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        host.found = List.of(new ListeningProcess(1, List.of(3000), List.of("node", "a.js"), folder));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, chat);
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, section.scans());
            assertTrue(section.waiting(), "the next scan waits its interval");
            assertEquals(1, chat.viewCount(), "the section follows the chat's commands while it shows");
            section.tick();
            assertEquals(2, section.scans(), "the interval ended: one more scan");
            assertTrue(section.inFlight());
            section.tick();
            section.tick();
            assertEquals(2, section.scans(), "one scan at a time: none while one is under way");
            assertFalse(section.waiting(), "the scan under way schedules the next");
        });
        host.runQueued();
        FxTestSupport.awaitFxCondition(() -> !section.inFlight() && section.waiting(), "the scan ended; next waits");

        // The window off screen: the step passes without a scan.
        Stage stage = stages.getFirst();
        FxTestSupport.runOnFx(() -> {
            stage.hide();
            section.tick();
            assertEquals(2, section.scans(), "the window hidden: no scan");
            assertTrue(section.waiting(), "it looks again later");
            stage.show();
        });

        // A scan under way when the pane hides is dropped, and nothing scans after.
        FxTestSupport.runOnFx(() -> {
            section.tick();
            assertEquals(3, section.scans());
            panes.show(null);
            assertFalse(section.active(), "hidden: the section scans nothing");
            assertFalse(section.waiting(), "and waits for nothing");
            assertEquals(0, chat.viewCount(), "nor follows the transcript");
            section.tick();
            assertEquals(3, section.scans(), "a step after hiding does nothing");
        });
        int before = host.scansRun;
        host.runQueued();
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(before + 1, host.scansRun, "the scan under way ran to its end");
            assertNull(section.apps(), "its result is dropped");
            assertFalse(section.waiting(), "and schedules nothing");
            assertTrue(host.queued.isEmpty());
        });
    }

    @Test
    void aChatSwitchedWhileAScanRunsIsScannedOnceItEnds() throws Exception {
        host.found = List.of();
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        Path other = Files.createDirectories(tmp.resolve("other"));
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.running.none"), section.emptyText(), "the empty state, one sentence");
            section.tick();
            panes.follow(new TranscriptModel(), other); // a scan of the old folder is under way
            assertEquals(tr("ade.running.looking"), section.emptyText());
        });
        host.runQueued(); // the old folder's scan ends: dropped, and the new folder is scanned
        FxTestSupport.awaitFxCondition(() -> !host.queued.isEmpty(), "the new folder's scan");
        host.runQueued();
        FxTestSupport.awaitFxCondition(() -> section.apps() != null, "drawn");
        FxTestSupport.runOnFx(() -> panes.follow(null, null));
        FxTestSupport.runOnFx(() -> assertFalse(section.active(), "no chat: nothing to scan"));
    }

    @Test
    void aRealServerAChildJvmRunsInTheFolderIsFoundAsTheAgents() throws Exception {
        Path source = folder.resolve("Listen.java");
        Files.writeString(source, """
                public class Listen {
                    public static void main(String[] args) throws Exception {
                        try (var socket = new java.net.ServerSocket(0)) {
                            System.out.println(socket.getLocalPort());
                            System.out.flush();
                            System.in.read();
                        }
                    }
                }
                """);
        Process child = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(), source.toString())
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .start();
        started.add(child);
        BufferedReader out = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8));
        String line = CompletableFuture.supplyAsync(() -> {
                    try {
                        return out.readLine();
                    } catch (IOException e) {
                        return null;
                    }
                })
                .get(120, TimeUnit.SECONDS);
        assertNotNull(line, "the child printed its port");
        int port = Integer.parseInt(line.strip());
        host.real = ListeningScan.forThisOs();
        host.agents = Set.of(ProcessHandle.current().pid()); // this JVM started it: as the agent would have
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        AdeRunningSection section = shown(panes, new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            AdeRunningApps.App app = Objects.requireNonNull(section.apps()).stream()
                    .filter(a -> a.pid() == child.pid())
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("not listed: " + section.apps()));
            assertEquals(List.of(port), app.ports());
            assertEquals("java Listen.java", app.name());
            assertEquals(AdeRunningApps.Source.AGENT, app.source(), "it descends from the agent");
            Objects.requireNonNull(section.buttons(child.pid())).getFirst().fire();
            assertEquals(List.of("preview http://localhost:" + port), host.urls);
        });
    }
}
