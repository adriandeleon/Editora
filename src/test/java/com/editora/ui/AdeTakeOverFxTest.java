package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AgentLimits;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C12 in real windows, with the fake agent: Take Over stops the agent, refuses its writes and opens its folder in the
 * IDE window under the objective's strip; Resume tells it what changed; the IDE | ADE | Hybrid switch shows windows and
 * stops nothing.
 */
@Tag("fx")
class AdeTakeOverFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void switchOn() {
        System.setProperty(ObjectiveStores.SWITCH, "true");
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        FxTestSupport.runOnFx(() -> Confirm.answerWith(null));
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

    private void start() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Retry.java"), "v0\n");
        Files.writeString(project.resolve("README.md"), "readme\n");
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "init");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
    }

    private AdeSessions openAde() throws Exception {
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

    private static <T> T fxGet(Callable<T> get) {
        try {
            return FxTestSupport.callOnFx(get);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private static void awaitTurn(AdeSessions sessions, String id, String prompt) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    String reply = chat == null ? null : chat.transcript().lastReply();
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && !chat.transcript().busy()
                            && reply != null
                            && reply.endsWith(prompt + "]]");
                }),
                "the turn of '" + prompt + "' is done");
    }

    private static void turn(AdeSessions sessions, String id, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(prompt);
            sessions.composer().submit();
        });
        awaitTurn(sessions, id, prompt);
    }

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Objective find(String objectiveId) {
        return store().find(objectiveId).orElseThrow();
    }

    /** Makes an objective of chat {@code id}, with two criteria; returns its id. */
    private String makeObjective(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Retry payments", List.of("retries work", "docs updated")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    private void submit(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
    }

    private void awaitState(String oid, ObjectiveState state) throws InterruptedException {
        Await.until(
                () -> find(oid).state() == state, state + ", not " + find(oid).state());
    }

    /** The IDE window whose folder is {@code folder}. */
    private MainController ide(Path folder) {
        return fxGet(() -> fx.windowManager.liveControllers().stream()
                .filter(mc -> folder.equals(mc.windowProjectRoot()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no IDE window on " + folder)));
    }

    private static AdeHybridStrip strip(MainController mc) {
        return fxGet(() -> {
            WindowPerspective p = mc.perspective();
            Node n = p == null ? null : p.strip();
            return n instanceof AdeHybridStrip s ? s : null;
        });
    }

    private void awaitStrip(Path folder) throws InterruptedException {
        Await.until(
                () -> onFx(() -> fx.windowManager.liveControllers().stream()
                        .anyMatch(mc -> folder.equals(mc.windowProjectRoot())
                                && mc.perspective().strip() instanceof AdeHybridStrip)),
                "the IDE window on " + folder + " shows the strip");
    }

    /** Takes {@code oid}, whose agent works, over from its card, and waits until the files are the developer's. */
    private void takeOver(AdeSessions sessions, String oid) throws Exception {
        submit(sessions, "work on it #hang");
        awaitState(oid, ObjectiveState.RUNNING);
        FxTestSupport.runOnFx(() -> sessions.objectiveCard().takeOverButton().fire());
        Await.until(() -> find(oid).handover().ready(), "the files are the developer's");
        awaitStrip(project);
    }

    @Test
    void takeOverStopsTheAgentAndResumeTellsItWhatChanged() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        assertNull(fxGet(() -> limited(sessions, id, AgentLimits.Tool.EDIT)));
        takeOver(sessions, oid);

        Objective taken = find(oid);
        assertEquals(ObjectiveState.PAUSED, taken.state());
        assertEquals(Objective.Reasons.TAKEN_OVER, taken.stateReason());
        assertEquals(
                taken.handover().taken().tree(),
                git(project, "rev-parse", "refs/editora/objectives/" + oid + "/taken")
                        .strip());

        // its agent writes and runs nothing, and what is sent to it waits
        assertNotNull(fxGet(() -> limited(sessions, id, AgentLimits.Tool.EDIT)));
        assertNotNull(fxGet(() -> limited(sessions, id, AgentLimits.Tool.RUN)));
        assertNull(fxGet(() -> limited(sessions, id, AgentLimits.Tool.WEB)), "reading is not refused");
        submit(sessions, "more #echo");
        assertEquals("more #echo", fxGet(() -> sessions.composer().text()), "kept in the composer");
        awaitState(oid, ObjectiveState.PAUSED);

        // the IDE window is on its folder, with the strip; the card says who has the files
        AdeHybridStrip strip = strip(ide(project));
        assertEquals(tr("ade.takeOver.on"), fxGet(strip::noteShown));
        assertEquals(tr("ade.hybrid.place.project", "project"), fxGet(strip::placeText));
        assertEquals(
                tr("ade.hybrid.place.project", "project"),
                fxGet(() -> sessions.objectiveCard().placeText()));
        assertTrue(fxGet(() -> strip.steering().isDisabled()));
        assertEquals(3, fxGet(() -> sessions.objectiveCard().handoverButtons().size()));
        assertFalse(fxGet(() -> sessions.objectiveCard().resumeButton().isVisible()), "one Resume, not two");

        // beside an open pane the card's line still names the outcome and the place
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveCard narrow = new AdeObjectiveCard(sessions.objectives());
            Scene scene = new Scene(narrow, 480, 500);
            scene.getStylesheets().addAll(fx.ade().stage().getScene().getStylesheets());
            narrow.show(find(oid));
            narrow.applyCss();
            narrow.layout();
            assertFalse(narrow.lookup(".ade-objective-label").isVisible());
            assertTrue(((Label) narrow.lookup(".ade-objective-outcome")).getWidth() >= 80, "the outcome is readable");
            assertTrue(((Label) narrow.lookup(".ade-objective-place")).getWidth() >= 40, "and so is the place");
        });

        // changed by hand: shown, then told to the agent, which goes on
        Files.writeString(project.resolve("src/Retry.java"), "by hand\n");
        Files.writeString(project.resolve("#echo.txt"), "its name has the fake agent say what it was told\n");
        FxTestSupport.runOnFx(() -> strip.changesButton().fire());
        Await.until(
                () -> onFx(() -> sessions.sidePanes().pane("diff") instanceof AdeDiffPane diff
                        && diff.rows().stream()
                                        .filter(AdeDiffPane.FileRow.class::isInstance)
                                        .count()
                                == 2),
                "what the developer changed, alone");
        FxTestSupport.runOnFx(() -> strip.resumeButton().fire());
        Await.until(() -> !find(oid).handover().on(), "given back");
        Await.until(
                () -> onFx(() -> {
                    String reply = sessions.chat(id).transcript().lastReply();
                    return reply != null && reply.contains("src/Retry.java") && reply.contains("gave them back");
                }),
                "the agent goes on, told what changed");
        assertEquals(
                List.of("#echo.txt", "src/Retry.java"),
                find(oid).handover().returned().files());
        Await.until(() -> find(oid).handover().returned().untold().isEmpty(), "told once");
        assertNull(fxGet(() -> limited(sessions, id, AgentLimits.Tool.EDIT)), "it may write again");
        Await.until(
                () -> quiet(() -> git(project, "for-each-ref", "refs/editora/objectives/" + oid + "/taken"))
                        .isBlank(),
                "the kept files are let go of");
        assertSame(strip, strip(ide(project)), "the strip stays, and steers again");
        Await.until(() -> onFx(() -> !strip.steering().isDisabled()), "it steers again");
    }

    @Test
    void itStaysTakenOverThroughARestart() throws Exception {
        start();
        AdeSessions before = openAde();
        String id = startChat(before, "look around #echo");
        awaitTurn(before, id, "look around #echo");
        String oid = makeObjective(before, id);
        takeOver(before, oid);
        FxTestSupport.runOnFx(() -> {
            fx.ade().saveForQuit();
            fx.ade().stage().close();
        });
        Await.until(() -> onFx(() -> fx.ade() == null || fx.ade().isClosed()), "the ADE closed");
        assertNull(strip(ide(project)), "the strip goes with the window that runs the agents");
        assertEquals(
                PerspectiveSwitch.View.IDE,
                fxGet(() -> ide(project).perspective().control().shown()));

        Files.writeString(project.resolve("README.md"), "by hand, with the ADE closed\n");
        // Hybrid in the IDE window opens the ADE, and the strip comes once the objectives are read
        MainController mc = ide(project);
        FxTestSupport.runOnFx(() ->
                mc.perspective().control().side(PerspectiveSwitch.View.HYBRID).fire());
        awaitStrip(project);
        AdeSessions after = openAde();
        assertTrue(find(oid).handover().ready(), "still the developer's");
        assertNotNull(fxGet(() -> limited(after, id, AgentLimits.Tool.EDIT)));
        AdeHybridStrip strip = strip(mc);
        FxTestSupport.runOnFx(() -> strip.resumeButton().fire());
        Await.until(() -> !find(oid).handover().on(), "given back");
        assertEquals(List.of("README.md"), find(oid).handover().returned().files());
    }

    @Test
    void theSwitchShowsWindowsAndStopsNothing() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");

        // no objective: Hybrid says so, in each window
        PerspectiveSwitch ade = adeSwitch();
        assertTrue(fxGet(
                () -> ade.side(PerspectiveSwitch.View.HYBRID).getStyleClass().contains("unavailable")));
        String oid = makeObjective(sessions, id);
        Await.until(
                () -> onFx(() ->
                        !ade.side(PerspectiveSwitch.View.HYBRID).getStyleClass().contains("unavailable")),
                "Hybrid once it has an objective");
        submit(sessions, "work on it #hang");
        awaitState(oid, ObjectiveState.RUNNING);
        long revision = find(oid).revision();

        FxTestSupport.runOnFx(() -> ade.side(PerspectiveSwitch.View.HYBRID).fire());
        awaitStrip(project);
        MainController mc = ide(project);
        assertEquals(PerspectiveSwitch.View.ADE, fxGet(ade::shown), "the ADE window is still the ADE");
        assertEquals(
                PerspectiveSwitch.View.HYBRID,
                fxGet(() -> mc.perspective().control().shown()));
        int tabs = fxGet(() -> mc.tabPane.getTabs().size());
        FxTestSupport.runOnFx(() ->
                mc.perspective().control().side(PerspectiveSwitch.View.ADE).fire());
        FxTestSupport.runOnFx(() ->
                mc.perspective().control().side(PerspectiveSwitch.View.IDE).fire());
        assertNull(strip(mc), "IDE: the editor alone");
        FxTestSupport.runOnFx(() ->
                mc.perspective().control().side(PerspectiveSwitch.View.HYBRID).fire());
        awaitStrip(project);
        assertEquals(tabs, fxGet(() -> mc.tabPane.getTabs().size()));
        assertEquals(ObjectiveState.RUNNING, find(oid).state());
        assertEquals(revision, find(oid).revision(), "the objective heard of none of it");
        assertTrue(fxGet(() -> sessions.chat(id).transcript().busy()), "its turn runs on");
        assertSame(sessions, fxGet(() -> fx.ade().content()));

        // what is typed in the strip goes to the agent
        FxTestSupport.runOnFx(sessions::stop);
        awaitState(oid, ObjectiveState.PAUSED);
        AdeHybridStrip strip = strip(mc);
        FxTestSupport.runOnFx(() -> {
            strip.steering().setText("from the editor #echo");
            strip.sendButton().fire();
        });
        awaitTurn(sessions, id, "from the editor #echo");
        assertEquals("", fxGet(() -> strip.steering().getText()));
    }

    @Test
    void withoutObjectivesThereIsNoSwitch() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        start();
        openAde();
        assertNull(fx.controller.perspective());
        assertNull(fxGet(() -> fx.ade().stage().getScene().lookup(".perspective-switch")));
        assertNull(fxGet(() -> fx.controller.registry.get("window.showHybrid").orElse(null)));
    }

    private String limited(AdeSessions sessions, String id, AgentLimits.Tool tool) {
        return sessions.objectives().limited(id, tool, project.resolve("src/Retry.java"), project);
    }

    private PerspectiveSwitch adeSwitch() {
        return fxGet(() -> (PerspectiveSwitch) fx.ade().stage().getScene().lookup(".perspective-switch"));
    }

    private static String quiet(Callable<String> get) {
        try {
            return get.call();
        } catch (Exception e) {
            return "";
        }
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
