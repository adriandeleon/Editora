package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.Region;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The side panes in the ADE window (docs/ade-side-panes.md): the {@code tool.ade*} commands show and hide them and
 * the choice is kept in {@code ade-state.json}; the Window menu lists them; the region cycle reaches them; and the pane
 * on screen follows the chat the sidebar shows.
 */
@Tag("fx")
class AdeSidePanesFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        Confirm.answerWith(null);
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde() throws Exception {
        return openAde(s -> {});
    }

    private AdeSessions openAde(java.util.function.Consumer<com.editora.config.Settings> more) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            more.accept(s);
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static <T> @Nullable T onFxValue(Callable<@Nullable T> read) {
        try {
            return FxTestSupport.callOnFx(read);
        } catch (Exception e) {
            return null;
        }
    }

    private AdeController ade() {
        return fx.ade();
    }

    private @Nullable Node focusOwner() {
        return ade().stage().getScene().getFocusOwner();
    }

    private static boolean inside(Region region, @Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    @Test
    void thePaneCommandsShowAndHideAPaneAndTheChoiceIsKept() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = ade();
            // A first launch: closed until a session shows (UI/UX review 2026-12-11, V5).
            assertNull(ade.paneShown(), "closed on a first launch");
            assertNull(sessions.sidePanes().shown());
            for (String pane : AdeWindowState.PANES) {
                assertTrue(ade.registry().get(AdeWindow.paneCommand(pane)).isPresent(), pane);
            }
            assertEquals("tool.adeRunTest", AdeWindow.paneCommand("runTest"));

            ade.registry().run("tool.adePlan");
            assertEquals("plan", ade.paneShown());
            assertEquals("plan", sessions.sidePanes().shown());
            assertTrue(inside(sessions.sidePanes().view(), focusOwner()), "the pane shown takes the focus");

            ade.registry().run("tool.adePlan");
            assertNull(ade.paneShown(), "its command again hides the column");
            assertNull(sessions.sidePanes().shown(), "and the pane stops following the chat");
            assertTrue(
                    inside((Region) ade.content().center(), focusOwner()),
                    "the focus goes back to the transcript column (TABS-19)");

            ade.registry().run("tool.adeTasks");
            assertEquals(
                    "plan", ade.paneShown(), "W19: the old Tasks command shows the Plan pane, which has the lists");
            ade.close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertEquals("plan", saved.pane);
        assertTrue(saved.paneVisible);
    }

    /**
     * ADE UI/UX review 2026-12-11, W21: the pane's title row has a hide button, named with the pane's chord, which
     * hides the column as the chord does from inside the pane; the focus goes back to the transcript.
     */
    @Test
    void theHideButtonHidesTheColumn() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = ade();
            ade.registry().run("tool.adeFiles");
            AdePanes panes = sessions.sidePanes();
            javafx.scene.control.Button hide = panes.hideButton();
            assertTrue(hide.isVisible());
            assertFalse(hide.isFocusTraversable(), "the chord does it from the keyboard");
            String tip = hide.getTooltip() == null
                    ? hide.getAccessibleText()
                    : hide.getTooltip().getText();
            assertTrue(tip.startsWith(tr("ade.pane.hide")), tip);
            hide.fire();
            assertNull(ade.paneShown(), "the column is hidden");
            assertNull(panes.shown(), "and its pane follows nothing");
            assertTrue(inside((Region) ade.content().center(), focusOwner()), "the focus goes to the transcript");
            ade.registry().run("tool.adeFiles");
            assertEquals("files", ade.paneShown(), "its chord shows it again");
        });
    }

    /**
     * W19: an ade-state.json saved with the Tasks pane shown opens on the Plan pane. P7: a file an older build wrote
     * (schema 5, no {@code sessionPanes}) still loads, and the chat it kept shows the pane it left open.
     */
    @Test
    void aStateSavedOnTheTasksPaneOpensOnThePlanPane() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look");
        Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "the first turn ended");
        FxTestSupport.runOnFx(() -> ade().close());
        assertTrue(fx.shared.flushWrites());
        Path state = fx.shared.getAdeStateFile();
        String json = Files.readString(state);
        assertTrue(json.contains("\"sessionPanes\""), json);
        // As an older build wrote it: schema 5, no sessionPanes, the Tasks pane shown.
        Files.writeString(
                state,
                json.replaceAll("(?s),?\\s*\"sessionPanes\"\\s*:\\s*\\{.*?\\}\\s*\\}", "")
                        .replaceAll("\"schemaVersion\"\\s*:\\s*\\d+", "\"schemaVersion\": 5")
                        .replaceAll("\"pane\"\\s*:\\s*\"[a-zA-Z]+\"", "\"pane\": \"tasks\"")
                        .replaceAll("\"paneVisible\"\\s*:\\s*false", "\"paneVisible\": true"));
        assertFalse(Files.readString(state).contains("sessionPanes"), Files.readString(state));
        AdeWindowState read = fx.shared.readAdeState();
        assertEquals("plan", read.pane);
        assertTrue(read.paneVisible);
        assertEquals(id, read.splitChats.getFirst(), "the chat it kept");
        assertNotNull(read.paneOf(id), "the kept chat gets the window's pane");
        assertTrue(read.paneOf(id).open);
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(() -> onFx(() -> ade() != null && ade().isBuilt()), "the ADE opened again");
        Await.until(() -> onFx(() -> "plan".equals(ade().paneShown())), "the kept chat shows the Plan pane");
    }

    @Test
    void aHiddenColumnStaysHiddenOnTheNextOpen() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> {
            ade().registry().run("tool.adeFiles");
            ade().registry().run("tool.adeFiles");
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(() -> onFx(() -> ade() != null && ade().isBuilt()), "the ADE opened again");
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown());
            AdeSessions sessions = (AdeSessions) ade().content();
            assertNull(sessions.sidePanes().shown(), "no pane works while the column is hidden");
            ade().registry().run("tool.adeFiles");
            assertEquals("files", ade().paneShown(), "the pane last chosen");
        });
    }

    @Test
    void theWindowMenuListsEveryPane() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> {
            MenuBar bar = (MenuBar) ade().stage().getScene().getRoot().lookup(".ade-menu-bar");
            assertNotNull(bar);
            Menu window = bar.getMenus().stream() // Help comes after it
                    .filter(m -> m.getText()
                            .replace("_", "")
                            .equals(tr("menubar.window").replace("_", "")))
                    .findFirst()
                    .orElseThrow();
            if (window.getOnShowing() != null) {
                window.getOnShowing().handle(new Event(Menu.ON_SHOWING)); // what opening it does: rows built
            }
            Menu panes = window.getItems().stream()
                    .filter(i -> i instanceof Menu m && m.getText().equals(tr("ade.menu.panes")))
                    .map(Menu.class::cast)
                    .findFirst()
                    .orElseThrow();
            // A row's title, without the chord the shared menu bar lays out beside it (MENU-02).
            List<String> rows = panes.getItems().stream()
                    .map(i -> MainMenuBar.displayTextOf(i).split(" {3}")[0])
                    .toList();
            List<String> expected = new java.util.ArrayList<>(
                    AdeWindowState.PANES.stream().map(p -> tr("ade.pane." + p)).toList());
            // Then the layout's rows (docs/ade-side-panes.md, "Moving and hiding"), after a separator.
            expected.add("");
            for (String id : List.of(
                    AdeWindow.PANES_OTHER_SIDE,
                    AdeWindow.TOGGLE_RAIL,
                    AdeWindow.TOGGLE_RAIL_BUTTON,
                    AdeWindow.RESET_PANE_LAYOUT)) {
                expected.add(tr("ade.menutitle." + id));
            }
            assertEquals(expected, rows);
            panes.getItems().get(1).fire();
            assertEquals("plan", ade().paneShown(), "a row runs its pane's command (TBAR-08)");
        });
    }

    @Test
    void theRegionCycleReachesThePaneAndSkipsItWhenHidden() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = ade();
            ade.registry().run("tool.adePlan");
            Region sidebar = sessions.sidebar();
            Region center = sessions.center();
            Region pane = sessions.sidePanes().view();

            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sidebar, focusOwner()), "from the pane, the cycle wraps to the sidebar");
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(center, focusOwner()), "then the transcript column");
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(pane, focusOwner()), "then the side pane");
            ade.registry().run(AdeController.PREVIOUS_REGION);
            assertTrue(inside(center, focusOwner()), "and back");

            ade.registry().run("tool.adePlan"); // from the transcript: it focuses the pane shown (W21)
            assertEquals("plan", ade.paneShown(), "a shown pane the focus is not in is focused, not hidden");
            assertTrue(inside(pane, focusOwner()));
            ade.registry().run("tool.adePlan"); // from inside it: hidden
            assertNull(ade.paneShown());
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sidebar, focusOwner()), "a hidden pane is skipped");
            assertEquals(tr("ade.pane.plan"), pane.getAccessibleText(), "the column is named for its pane");
        });
    }

    @Test
    void thePaneFollowsTheChatTheSidebarShows() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adePlan"));
        String first = startChat(sessions, "first");
        TranscriptModel firstModel =
                FxTestSupport.callOnFx(() -> sessions.chat(first).transcript());
        AdePlanPane pane =
                FxTestSupport.callOnFx(() -> (AdePlanPane) sessions.sidePanes().pane("plan"));
        assertNotNull(pane);
        FxTestSupport.runOnFx(() -> {
            firstModel.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("first's task", "in_progress"))));
            assertEquals("first's task", pane.plan().getFirst().content(), "the shown chat's plan, live");
        });

        String second = startChat(sessions, "second");
        // A new session starts with the pane closed (P7): it is opened on it.
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown(), "the new session starts closed");
            ade().registry().run("tool.adePlan");
        });
        TranscriptModel secondModel =
                FxTestSupport.callOnFx(() -> sessions.chat(second).transcript());
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    pane.plan().isEmpty() || !pane.plan().getFirst().content().equals("first's task"),
                    "the pane switched to the second chat");
            firstModel.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("stale", "pending"))));
            assertTrue(pane.plan().stream().noneMatch(e -> e.content().equals("stale")), "no stale update");
            secondModel.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("second's task", "pending"))));
            assertEquals("second's task", pane.plan().getFirst().content());

            sessions.show(sessions.catalog().find(first).orElseThrow());
            assertEquals("stale", pane.plan().getFirst().content(), "back on the first chat, its plan as it is now");
        });
    }

    @Test
    void theFolderPanesFollowTheChatsFolderAndOpenItsFilesInTheIdeWindowOnIt() throws Exception {
        AdeSessions sessions = openAde();
        Path hello = Files.writeString(project.resolve("Hello.txt"), "hi\n");
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeFiles"));
        startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        assertEquals(folder, FxTestSupport.callOnFx(() -> sessions.sidePanes().folder()), "the chat's folder");
        AdeFilesPane pane =
                FxTestSupport.callOnFx(() -> (AdeFilesPane) sessions.sidePanes().pane("files"));
        assertNotNull(pane);
        Await.until(
                () -> onFx(() -> pane.tree().getRoot() != null
                        && pane.tree().getRoot().getChildren().stream().anyMatch(c -> hello.equals(c.getValue()))),
                "the Files pane lists the chat's folder");
        FxTestSupport.runOnFx(() -> {
            AdeController ade = ade();
            Region paneView = sessions.sidePanes().view();
            for (int i = 0; i < 3 && !inside(paneView, focusOwner()); i++) {
                ade.registry().run(AdeController.NEXT_REGION);
            }
            assertTrue(
                    inside(paneView, focusOwner()),
                    "the region cycle still reaches the side pane, not " + focusOwner());
            assertEquals(tr("ade.pane.files"), paneView.getAccessibleText());
            for (var c : pane.tree().getRoot().getChildren()) {
                if (hello.equals(c.getValue())) {
                    pane.tree().getSelectionModel().select(c);
                }
            }
            ade.registry().run(AdePanes.OPEN_SELECTED);
        });
        Await.until(
                () -> onFx(() -> fx.windowManager.liveControllers().stream().anyMatch(c -> {
                    Path root = c.windowProjectRoot();
                    var buffer = c.activeBuffer();
                    return root != null
                            && root.toAbsolutePath().normalize().equals(folder)
                            && buffer != null
                            && hello.equals(buffer.getPath());
                })),
                "the file opens in the IDE window on the chat's folder");
        assertTrue(FxTestSupport.callOnFx(() -> fx.windowManager.ideWindowOn(folder)));
    }

    /**
     * The Run pane starts a configuration that needs an IDE window (here: one with a before-launch step) in the Run
     * console of the IDE window on the chat's folder, which opens for it: its program then shows under Running from the
     * IDE, the agent's note says it runs with its pid, a second Start while it runs is refused with why, and once it is
     * stopped the note says so.
     */
    @Test
    void aConfigurationThatNeedsAnIdeWindowStartsInTheIdeWindowAndTheAgentIsTold() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                System.getProperty("os.name", "")
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains("win"),
                "the script and its before-launch step need a POSIX sh");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        Files.writeString(folder.resolve("serve.sh"), "#!/bin/sh\nexec sleep 120\n");
        var cfg = new com.editora.config.RunConfiguration(
                "demo", "shell", "serve.sh", "", "", "", "", "", "", "true", "", "", "", false, "");
        assertNotNull(AdeConfigRuns.ideOnly(cfg), "a before-launch step: an IDE window's");
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        assertFalse(FxTestSupport.callOnFx(() -> host.ideWindowOn(folder)));

        List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(
                () -> host.startConfiguration(cfg, folder, folder, why -> heard.add(String.valueOf(why))));
        Await.until(() -> heard.size() == 1, "the start is answered");
        assertEquals("null", heard.get(0), "started");
        Await.until(
                () -> onFx(
                        () -> host.ideWindowOn(folder) && !host.ideRuns(folder).isEmpty()),
                "an IDE window opened on the folder, and its Run console runs the program");
        long pid = FxTestSupport.callOnFx(() -> host.ideRuns(folder).getFirst().pid());
        String note = FxTestSupport.callOnFx(() -> sessions.runNotes().noteFor(id, folder));
        assertNotNull(note);
        assertTrue(note.contains("demo") && note.contains(Long.toString(pid)), "the agent hears it runs: " + note);

        FxTestSupport.runOnFx(
                () -> host.startConfiguration(cfg, folder, folder, why -> heard.add(String.valueOf(why))));
        Await.until(() -> heard.size() == 2, "the second start is answered");
        assertEquals(tr("ade.configs.ideBusy", "demo"), heard.get(1), "the console already runs it");

        // Restart: the same configuration again in the same window, before-launch step and all.
        FxTestSupport.runOnFx(() -> java.util.Objects.requireNonNull(
                        host.ideRuns(folder).getFirst().restart())
                .run(why -> heard.add(String.valueOf(why))));
        Await.until(() -> heard.size() == 3, "the restart is answered");
        assertEquals("null", heard.get(2), "restarted");
        Await.until(
                () -> onFx(() -> !host.ideRuns(folder).isEmpty()
                        && host.ideRuns(folder).getFirst().pid() != pid),
                "a new process runs it");
        long again =
                FxTestSupport.callOnFx(() -> host.ideRuns(folder).getFirst().pid());
        String restarted = FxTestSupport.callOnFx(() -> sessions.runNotes().noteFor(id, folder));
        assertNotNull(restarted);
        assertTrue(restarted.contains(Long.toString(again)), "the agent hears the new pid: " + restarted);

        // apply_changes through that window's own bridge: its console's run, before-launch step and all.
        Files.writeString(folder.resolve("serve.sh"), "#!/bin/sh\necho changed\nexec sleep 120\n");
        Files.setLastModifiedTime(
                folder.resolve("serve.sh"),
                java.nio.file.attribute.FileTime.from(java.time.Instant.now().plusSeconds(2)));
        var window = java.util.Objects.requireNonNull(fx.windowManager.windowBridgeOn(folder));
        String applied = applyChanges(window);
        assertTrue(applied.startsWith("Restarted ") && applied.contains(", before " + again + ")"), applied);
        assertTrue(applied.contains("the Run console of its IDE window"), applied);

        FxTestSupport.runOnFx(() -> host.ideRuns(folder).getFirst().stop().run());
        Await.until(() -> onFx(() -> host.ideRuns(folder).isEmpty()), "stopped");
        String after = FxTestSupport.callOnFx(() -> sessions.runNotes().noteFor(id, folder));
        assertNotNull(after);
        String stopped = tr("ade.runNotes.ended", "demo", "Shell");
        stopped = stopped.substring(0, stopped.length() - 1); // with or without its exit code
        assertTrue(after.contains(stopped), "the agent hears it stopped: " + after);
        assertFalse(after.contains(Long.toString(pid)), "no longer said to run: " + after);
    }

    /**
     * The Run pane's Restart on a run it started itself: a source the agent changed shows on the app's row, Restart ends
     * the program and starts it again from the files as they are now, the row says nothing of changes any more, and the
     * agent hears of the new process.
     */
    @Test
    void restartRunsTheChangedSourceAndTheRowForgetsTheChange() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                System.getProperty("os.name", "")
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains("win"),
                "the script needs a POSIX sh");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        Path script = folder.resolve("serve.sh");
        Files.writeString(script, "#!/bin/sh\necho version one\nexec sleep 120\n");
        var cfg = new com.editora.config.RunConfiguration(
                "demo", "shell", "serve.sh", "", "", "", "", "", "", "", "", "", "", false, "");
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeRunTest"));
        AdeRunningSection section = FxTestSupport.callOnFx(
                () -> ((AdeRunTestPane) sessions.sidePanes().pane("runTest")).apps());
        FxTestSupport.runOnFx(
                () -> host.startConfiguration(cfg, folder, folder, why -> heard.add(String.valueOf(why))));
        Await.until(() -> heard.equals(List.of("null")), "started");
        long first =
                FxTestSupport.callOnFx(() -> host.ideRuns(folder).getFirst().pid());
        Await.until(
                () -> {
                    FxTestSupport.runOnFxUnchecked(section::tick);
                    return onFx(() -> section.restartButton(first) != null
                            && section.changedText(first).isEmpty());
                },
                "its row shows, with nothing changed");

        Files.writeString(script, "#!/bin/sh\necho version two\nexec sleep 120\n");
        Await.until(
                () -> {
                    FxTestSupport.runOnFxUnchecked(section::tick);
                    return onFx(() -> tr("ade.running.changed", 1).equals(section.changedText(first)));
                },
                "the row says a file changed");

        FxTestSupport.runOnFx(() ->
                java.util.Objects.requireNonNull(section.restartButton(first)).fire());
        Await.until(
                () -> onFx(() -> !host.ideRuns(folder).isEmpty()
                        && host.ideRuns(folder).getFirst().pid() != first),
                "it runs again");
        long second =
                FxTestSupport.callOnFx(() -> host.ideRuns(folder).getFirst().pid());
        assertFalse(ProcessHandle.of(first).map(ProcessHandle::isAlive).orElse(false), "the old one ended");
        Await.until(
                () -> onFx(() -> section.restartButton(second) != null
                        && section.restartButton(first) == null
                        && section.noteText().isEmpty()),
                "its new row shows and the restart is over");
        assertEquals("", FxTestSupport.callOnFx(() -> section.changedText(second)), "it runs what is there now");
        try (var logs = Files.list(dir.resolve("config").resolve("ade-runs"))) {
            Path log = logs.filter(f -> f.toString().endsWith("-demo.log"))
                    .findFirst()
                    .orElseThrow();
            Await.until(() -> read(log).contains("version two"), "the changed script ran");
        }
        String note = FxTestSupport.callOnFx(() -> sessions.runNotes().noteFor(id, folder));
        assertNotNull(note);
        assertTrue(note.contains(Long.toString(second)), "the agent hears of the new process: " + note);
        FxTestSupport.runOnFx(() -> host.ideRuns(folder).getFirst().stop().run());
        Await.until(() -> onFx(() -> host.ideRuns(folder).isEmpty()), "stopped");
    }

    /**
     * {@code apply_changes} on the folder's own bridge, as an ADE chat's agent calls it (docs/ade-apply-changes.md): an
     * app started from the Run pane that is not behind is left alone; once its script changed it is restarted and runs
     * the new script; and one that no longer comes up is an error with its exit code and output.
     */
    @Test
    void applyChangesRestartsTheAppThatIsBehindAndTellsOfOneThatDoesNotComeUp() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                System.getProperty("os.name", "")
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains("win"),
                "the script needs a POSIX sh");
        AdeSessions sessions = openAde();
        startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        Path script = folder.resolve("serve.sh");
        Files.writeString(script, "#!/bin/sh\necho version one\nexec sleep 120\n");
        var cfg = new com.editora.config.RunConfiguration(
                "demo", "shell", "serve.sh", "", "", "", "", "", "", "", "", "", "", false, "");
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(
                () -> host.startConfiguration(cfg, folder, folder, why -> heard.add(String.valueOf(why))));
        Await.until(() -> heard.equals(List.of("null")), "started");
        long first =
                FxTestSupport.callOnFx(() -> host.ideRuns(folder).getFirst().pid());

        try (var lease = fx.windowManager.projectServices().acquire(folder, "test")) {
            WindowlessMcpBridge bridge = fx.windowManager.windowlessBridge(lease.services());
            String nothing = applyChanges(bridge);
            assertTrue(nothing.contains("no source file changed since it started"), nothing);
            assertTrue(ProcessHandle.of(first).map(ProcessHandle::isAlive).orElse(false), "left alone");

            edit(script, "#!/bin/sh\necho version two\nexec sleep 120\n");
            String said = applyChanges(bridge);
            long second =
                    FxTestSupport.callOnFx(() -> host.ideRuns(folder).getFirst().pid());
            assertTrue(said.startsWith("Restarted demo (process " + second + ", before " + first + ")"), said);
            assertFalse(ProcessHandle.of(first).map(ProcessHandle::isAlive).orElse(false), "the old one ended");

            // The user's Restart and an agent's at once: one of them restarts it, the other is told so.
            heard.clear();
            FxTestSupport.runOnFx(() -> {
                var run = host.ideRuns(folder).getFirst();
                var restart = java.util.Objects.requireNonNull(run.restart());
                restart.run(why -> heard.add(String.valueOf(why)));
                restart.run(why -> heard.add(String.valueOf(why)));
            });
            Await.until(() -> heard.size() == 2, "both are answered");
            assertEquals(List.of(tr("ade.running.restarting", "demo"), "null"), heard);
            assertEquals(1, FxTestSupport.callOnFx(() -> host.ideRuns(folder).size()), "one copy runs");

            // The new copy's sh may not have read the script yet: it would run the broken one and end by itself.
            Path log = Path.of(said.substring(said.lastIndexOf(" to ") + 4, said.length() - 1));
            Await.until(() -> read(log).contains("version two"), "the copy started last runs its script");
            edit(script, "#!/bin/sh\necho it is broken\nexit 3\n");
            String broken = applyChanges(bridge);
            assertTrue(broken.startsWith("demo was restarted and ended with exit code 3"), broken);
            assertTrue(broken.contains("it is broken"), "with its output: " + broken);
            assertFalse(broken.contains("version two"), "and not the run's before: " + broken);
            String gone = applyChanges(bridge);
            assertTrue(gone.startsWith("No app runs from this folder"), gone);
        }
    }

    /**
     * The same in a project opened through a symbolic link, as macOS's temporary folder is one: the agent's bridge knows
     * the folder by its real path and the Run pane by the link, and the tool said that no app runs there.
     */
    @Test
    void applyChangesFindsTheAppOfAProjectOpenedThroughALink() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                System.getProperty("os.name", "")
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains("win"),
                "a symbolic link needs a right on Windows, and the script a POSIX sh");
        Files.createSymbolicLink(dir.resolve("project"), Files.createDirectories(dir.resolve("real")));
        applyChangesRestartsTheAppThatIsBehindAndTellsOfOneThatDoesNotComeUp();
    }

    /**
     * Saves {@code script}, its time read from the clock: Linux gives a written file the time of the last timer tick,
     * up to 4 ms ago, which can be before the start of an app that was started just now.
     */
    private static void edit(Path script, String text) throws Exception {
        Files.writeString(script, text);
        Files.setLastModifiedTime(script, java.nio.file.attribute.FileTime.from(java.time.Instant.now()));
    }

    /** The tool's answer, or why it refused, as an agent's worker thread hears it. */
    private static String applyChanges(com.editora.mcp.McpBridge bridge) {
        try {
            return com.editora.mcp.AppCalls.apply(
                    bridge,
                    null,
                    false,
                    30,
                    new com.editora.mcp.DebugCalls.Caller() {
                        @Override
                        public boolean stopped() {
                            return false;
                        }

                        @Override
                        public String relative(String path) {
                            return path;
                        }

                        @Override
                        public String testRun(com.editora.mcp.McpBridge.TestSummary run) {
                            return "";
                        }
                    },
                    app -> {});
        } catch (com.editora.mcp.DebugCalls.Refused e) {
            return e.why();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (java.io.IOException e) {
            return "";
        }
    }

    /**
     * Phase 4 (docs/ade-debugger.md §2f): with no IDE window on the folder, the app's host plans a Run pane Debug on the
     * folder's own debugger, off the FX thread, and a start it cannot make is answered with why, on the FX thread, with
     * no session and no lease left behind.
     */
    @Test
    void theAppsHostRefusesADebugStartItCannotMakeWithWhyAndLeavesNothing() throws Exception {
        AdeSessions sessions = openAde(s -> s.setDebugSupport(true));
        startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        Files.writeString(folder.resolve("notes.txt"), "x\n");
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
        List<Boolean> onFx = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.function.Consumer<@Nullable String> done = why -> {
            onFx.add(javafx.application.Platform.isFxApplicationThread());
            heard.add(String.valueOf(why));
        };
        FxTestSupport.runOnFx(() -> {
            host.debugTest(folder, folder.resolve("notes.txt"), 1, done);
            host.debugTests(folder, done);
            host.debugConfiguration(
                    new com.editora.config.RunConfiguration(
                            "Gone", "python", "gone.py", "", "", "", "", "", "", "", "", "", "", false, ""),
                    folder,
                    folder,
                    done);
        });
        Await.until(() -> heard.size() == 3, "each start is answered");
        assertEquals(List.of(true, true, true), onFx, "on the FX thread");
        assertEquals(WindowlessDebugLaunches.NOT_A_TEST_LANGUAGE, heard.get(0));
        assertEquals(tr("ade.debugStart.noJavaTests"), heard.get(1), "Debug Tests: no Maven or Gradle Java tests");
        assertTrue(heard.get(2).contains("gone.py"), heard.get(2));
        com.editora.project.ProjectServices live =
                fx.windowManager.projectServices().live(folder);
        assertTrue(
                live == null
                        || live.debuggerIfBuilt() == null
                        || live.debuggerIfBuilt().sessions().isEmpty(),
                "no session");
    }

    /**
     * Phase 4 (§2d, §2f): a configuration the folder's debugger does not launch is debugged in the IDE window on the
     * folder, which opens for it; with that window open, Debug Tests sends the user to its Tests window and a test's
     * Debug goes to the window's own bridge (whose status line says what it could not start), each answered on the FX
     * thread.
     */
    @Test
    void withAnIdeWindowOnTheFolderTheAppsHostDebugsThere() throws Exception {
        AdeSessions sessions = openAde(s -> s.setDebugSupport(true));
        startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        Files.writeString(folder.resolve("notes.txt"), "x\n");
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        assertFalse(FxTestSupport.callOnFx(() -> host.ideWindowOn(folder)));
        assertNull(FxTestSupport.callOnFx(() -> host.windowDebugState(folder)), "no window: nothing to mirror");
        assertFalse(FxTestSupport.callOnFx(() -> host.windowDebugControl(folder, "continue")), "no window to act on");
        var shell = new com.editora.config.RunConfiguration(
                "serve", "shell", "serve.sh", "", "", "", "", "", "", "", "", "", "", false, "");
        List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.function.Consumer<@Nullable String> done = why -> {
            assertTrue(javafx.application.Platform.isFxApplicationThread(), "answered on the FX thread");
            heard.add(String.valueOf(why));
        };
        FxTestSupport.runOnFx(() -> host.debugConfiguration(shell, folder, folder, done));
        Await.until(() -> heard.size() == 1, "the IDE window's Debug was asked");
        assertEquals("null", heard.get(0), "asked in the window, which says itself what it cannot debug");
        Await.until(() -> onFx(() -> host.ideWindowOn(folder)), "an IDE window opened on the folder");

        com.editora.mcp.McpBridge.DebugState mirrored = FxTestSupport.callOnFx(() -> host.windowDebugState(folder));
        assertNotNull(mirrored, "the window's debugger is mirrored");
        assertEquals("INACTIVE", mirrored.state());
        assertFalse(
                FxTestSupport.callOnFx(() -> host.windowDebugControl(folder, "continue")),
                "nothing runs in the window: the action is refused");
        FxTestSupport.runOnFx(() -> host.debugConfiguration(shell, folder, folder, done)); // the window is open now
        Await.until(() -> heard.size() == 2, "asked again, in the open window");
        FxTestSupport.runOnFx(() -> host.debugTests(folder, done));
        Await.until(() -> heard.size() == 3, "Debug Tests answered");
        assertEquals(tr("ade.debugStart.testsInIde"), heard.get(2), "the window's Tests window debugs a suite");
        FxTestSupport.runOnFx(() -> host.debugTest(folder, folder.resolve("notes.txt"), 1, done));
        Await.until(() -> heard.size() == 4, "a test's Debug answered once the window took it");
    }

    /**
     * Phase 5 (§2c): a breakpoint set from the Files viewer's breakpoint column shows in the gutter of an IDE window open
     * on the same file, and one set in that gutter shows in the column: both are the app's one store.
     */
    @Test
    void aBreakpointSetInTheFilesViewerShowsInTheIdeWindowsGutterAndTheReverse() throws Exception {
        AdeSessions sessions = openAde(s -> s.setDebugSupport(true));
        Path folder = project.toAbsolutePath().normalize();
        Path app = Files.writeString(folder.resolve("app.py"), "a = 1\nb = 2\nc = 3\n");
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeFiles"));
        startChat(sessions, "look");
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        AdeFilesPane files =
                FxTestSupport.callOnFx(() -> (AdeFilesPane) sessions.sidePanes().pane("files"));
        FxTestSupport.runOnFx(() -> files.reveal(app, 1));
        Await.until(
                () -> onFx(() -> files.breakpoints().active()),
                "a Python file, debugging on: the viewer's column shows");
        AdeViewerBreakpoints column = files.breakpoints();

        FxTestSupport.runOnFx(() -> host.openInIde(folder, app, 1));
        Await.until(() -> buffer(app) != null, "the file opens in an IDE window on the folder");
        com.editora.editor.EditorBuffer b = java.util.Objects.requireNonNull(buffer(app));
        Await.until(
                () -> onFx(() -> fx.windowManager.liveControllers().stream()
                        .anyMatch(c -> c.buffersAtOrUnderLocal(app).contains(b)
                                && c.config.getBreakpoints()
                                        == fx.shared.breakpointsBucket(StoreBreakpoints.bucketKey(
                                                folder, fx.shared.projects().list())))),
                "the IDE window has opened the folder's project, whose breakpoints it shows");

        assertTrue(FxTestSupport.callOnFx(() -> column.toggle(2)));
        Await.until(
                () -> onFx(() -> b.getBreakpointManager().isBreakpoint(1)),
                "the IDE window's gutter shows the breakpoint set in the ADE");

        FxTestSupport.runOnFx(() -> b.toggleBreakpoint(2)); // a click in the IDE gutter on line 3
        Await.until(
                () -> onFx(() -> column.lines().containsKey(3)),
                "the column shows the breakpoint set in the IDE window");
        FxTestSupport.runOnFx(() -> column.toggle(3));
        Await.until(
                () -> onFx(() -> !b.getBreakpointManager().isBreakpoint(2)),
                "removed in the ADE: gone from the IDE gutter");
    }

    /** The IDE buffer of {@code file} in a live window, or null. */
    private com.editora.editor.@Nullable EditorBuffer buffer(Path file) {
        return onFxValue(() -> {
            for (MainController c : fx.windowManager.liveControllers()) {
                for (com.editora.editor.EditorBuffer b : c.buffersAtOrUnderLocal(file)) {
                    if (file.equals(b.getPath())) {
                        return b;
                    }
                }
            }
            return null;
        });
    }

    @Test
    void theAppsPaneHostStartsATerminalInTheChatsFolderAndShowsTheIdesToolWindows() throws Exception {
        AdeSessions sessions = openAde();
        startChat(sessions, "look");
        Path folder = project.toAbsolutePath().normalize();
        AdePaneHost host = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        assertInstanceOf(AdePaneServices.class, host, "the app's host, not the empty one");
        assertTrue(
                host.terminalConfig().ideCommands().containsAll(AdePaneServices.ADE_TERMINAL_COMMANDS),
                "an ADE terminal lets the region cycle out");
        assertNotNull(host.terminalPalette());
        assertTrue(host.liveFolders().contains(folder), "the chat's folder is live");
        assertSame(host.io(), host.io(), "one reader thread");
        ProjectServicesRegistry.Lease lease = host.lease(folder);
        assertNotNull(lease);
        lease.close();

        // The Terminal pane starts a real shell in the chat's folder through the host.
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeTerminal"));
        AdeTerminalPane terminal = FxTestSupport.callOnFx(
                () -> (AdeTerminalPane) sessions.sidePanes().pane("terminal"));
        Await.until(
                () -> onFx(() -> terminal.shownTerminal() != null
                        && terminal.shownTerminal().activeView() != null),
                "a shell starts in the chat's folder");
        assertEquals(
                Set.of(folder),
                FxTestSupport.callOnFx(() -> terminal.terminals().keySet()));

        // Each Open in IDE target opens its tool window in the IDE window on the folder.
        assertFalse(FxTestSupport.callOnFx(() -> host.ideWindowOn(folder)));
        for (String tool :
                List.of(AdePaneHost.TERMINAL, AdePaneHost.TEST_RESULTS, AdePaneHost.PROBLEMS, AdePaneHost.PROJECT)) {
            FxTestSupport.runOnFx(() -> host.showInIde(folder, tool));
            // CI's macOS lane, 2026-12-13: Problems did not open in 30 s, once, and passed on a rerun. It would not
            // fail again here or on Linux, so the failure says what each window had open, and what the check threw.
            Throwable[] threw = new Throwable[1];
            boolean open = Await.holdsWithin(
                    () -> {
                        try {
                            return FxTestSupport.callOnFx(() -> fx.windowManager.liveControllers().stream()
                                    .anyMatch(c -> host.ideWindowOn(folder)
                                            && toolWindow(c, tool) != null
                                            && c.toolWindows.isOpen(toolWindow(c, tool))));
                        } catch (Exception | AssertionError e) {
                            threw[0] = e;
                            return false;
                        }
                    },
                    Await.DEFAULT_TIMEOUT);
            if (!open) {
                throw new AssertionError(
                        tool + " did not open in the IDE window on the folder: "
                                + FxTestSupport.callOnFx(() -> windowsOpen(folder, host)),
                        threw[0]);
            }
        }
    }

    private static @Nullable ToolWindow toolWindow(MainController c, String tool) {
        return switch (tool) {
            case AdePaneHost.TERMINAL -> c.terminalToolWindow;
            case AdePaneHost.TEST_RESULTS -> c.testResultsToolWindow;
            case AdePaneHost.PROBLEMS -> c.problemsToolWindow;
            default -> c.projectToolWindow;
        };
    }

    /** Each live window's project root and open tool windows, for a failure message. FX thread. */
    private String windowsOpen(Path folder, AdePaneHost host) {
        StringBuilder out = new StringBuilder("ideWindowOn=" + host.ideWindowOn(folder));
        for (MainController c : fx.windowManager.liveControllers()) {
            out.append("; window on ").append(c.windowProjectRoot()).append(" has ");
            out.append(
                    c.toolWindows == null
                            ? "no tool windows yet"
                            : c.toolWindows.getOpenToolWindows().stream()
                                    .map(ToolWindow::getId)
                                    .toList());
        }
        return out.toString();
    }

    /**
     * ADE review 2026-12 round 2, K1: a program running in the Terminal pane was ended with no question when the
     * window closed or quit, or when its chat (the only one in that folder) was archived or deleted.
     */
    @Test
    void aBusyPaneTerminalIsAskedAboutBeforeTheWindowOrItsChatEndsIt() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look");
        Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "the first turn ended");
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeTerminal"));
        AdeTerminalPane terminal = FxTestSupport.callOnFx(
                () -> (AdeTerminalPane) sessions.sidePanes().pane("terminal"));
        Await.until(
                () -> onFx(() -> terminal.shownTerminal() != null
                        && terminal.shownTerminal().activeView() != null),
                "a shell starts in the chat's folder");
        Path folder = project.toAbsolutePath().normalize();
        com.editora.terminal.FakeConnector program = new com.editora.terminal.FakeConnector();
        // A shell just started can still run its rc files' children: busy for a moment, as in the IDE.
        Await.until(() -> onFx(() -> sessions.busyTerminals().isEmpty()), "an idle shell asks nothing");
        FxTestSupport.callOnFx(() -> {
            return terminal.terminals().get(folder).runProgram("Build", null, (c, r) -> program, code -> {});
        });
        List<Confirm.Question> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            // No to ending the terminal, and to the quit that names it (L7: one quit question, as the IDE's).
            return !q.title().equals(tr("terminal.close.title")) && !q.title().equals(tr("dialog.quit.title"));
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of("Build (Build)"), sessions.busyTerminals());
            assertTrue(fx.windowManager.busyTerminals().contains("Build (Build)"), "the IDE's quit question lists it");
            assertFalse(sessions.mayClose(), "closing the window asks first");
            assertFalse(fx.windowManager.adeWindows().mayQuit(), "so does a quit with only the ADE open");
            sessions.list().select(id);
            ade().registry().run(AdeSessions.ARCHIVE_SESSION);
            assertFalse(sessions.catalog().find(id).orElseThrow().archived(), "archive asks first");
            sessions.delete(sessions.catalog().find(id).orElseThrow());
            assertTrue(sessions.catalog().find(id).isPresent(), "so does delete");
            assertFalse(program.wasClosed(), "the program still runs");
        });
        assertTrue(
                asked.stream().anyMatch(q -> String.valueOf(q.message()).contains("Build (Build)")),
                "the question names what runs: " + asked);
        // Merge rehearsal 2026-12-09 (#2200 × #2207): archiving a chat because its pull request merged ended the
        // terminal without the question.
        int before = asked.size();
        FxTestSupport.runOnFx(() -> {
            sessions.archiveOnMerge(sessions.catalog().find(id).orElseThrow());
            assertNotNull(sessions.chat(id), "archive on merge asks first, and No keeps the chat");
            assertFalse(program.wasClosed(), "the program still runs");
        });
        assertEquals(before + 1, asked.size(), "archive on merge asked: " + asked);

        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> sessions.catalog().find(id).orElseThrow().archived(), "archived once agreed");
        Await.until(program::wasClosed, "the program ends with its folder's last chat");
    }

    /**
     * F4 of the 2026-12-11 re-check, adl's decision: the chat chords reach the window from the Terminal pane, so
     * Ctrl+Shift+N (New session in the CUA keymap; ⇧⌘U on macOS) opens New Session there instead of going to the shell.
     */
    @Test
    void ctrlShiftNInTheTerminalPaneOpensNewSession() throws Exception {
        AdeSessions sessions = openAde();
        assertEquals(1, newSessionsAskedFromTheTerminal(sessions), "Ctrl+Shift+N opened New Session");
    }

    /**
     * F4: a {@code -agent.newSession} entry in Settings → Terminal → Commands that reach Editora keeps it with the shell,
     * on macOS too, where every other Cmd chord reaches Editora.
     */
    @Test
    void aMinusEntryKeepsCtrlShiftNWithTheShell() throws Exception {
        AdeSessions sessions = openAde(s -> {
            List<String> commands = new java.util.ArrayList<>(s.getTerminalIdeCommands());
            commands.add("-" + AdeSessions.NEW_SESSION);
            s.setTerminalIdeCommands(commands);
        });
        assertEquals(0, newSessionsAskedFromTheTerminal(sessions), "the chord stayed with the shell");
    }

    /**
     * Starts a chat, shows its Terminal pane, presses New Session's chord in the shell (Ctrl+Shift+N, ⇧⌘U on macOS) and
     * counts New Session's dialogs.
     */
    private int newSessionsAskedFromTheTerminal(AdeSessions sessions) throws Exception {
        startChat(sessions, "look");
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeTerminal"));
        AdeTerminalPane terminal = FxTestSupport.callOnFx(
                () -> (AdeTerminalPane) sessions.sidePanes().pane("terminal"));
        Await.until(
                () -> onFx(() -> terminal.shownTerminal() != null
                        && terminal.shownTerminal().activeView() != null),
                "a shell starts in the chat's folder");
        java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> {
                asked.incrementAndGet();
                return Optional.empty();
            };
            Node shell = terminal.shownTerminal().activeView();
            // New Session's chord in the cua keymap: Ctrl+Shift+N, and ⇧⌘U on macOS (cua.mac.json).
            boolean mac = com.editora.command.KeymapManager.isMac();
            Event.fireEvent(
                    shell,
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            "",
                            "",
                            mac ? javafx.scene.input.KeyCode.U : javafx.scene.input.KeyCode.N,
                            true,
                            !mac,
                            false,
                            mac));
        });
        FxTestSupport.drainFx();
        return asked.get();
    }

    /** Starts a chat in the project through the New session command; returns its record id. */
    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(() -> onFx(() -> sessions.chat(id) != null), "the chat runs");
        return id;
    }
}
