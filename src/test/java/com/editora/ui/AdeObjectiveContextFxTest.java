package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Button;
import javafx.scene.control.TreeItem;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveContext;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C11 in a real window, with the fake agent: an objective's context over the Files pane; a file pinned and one left
 * out, from the view and from the tree; the agent told with its next prompt and refused the file left out.
 */
@Tag("fx")
class AdeObjectiveContextFxTest {

    private static final String KEY = "q7Zk2LmP9xRt4VbN";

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
        Files.writeString(project.resolve("AGENTS.md"), "Rules.\n");
        Files.writeString(project.resolve("keys.env"), "API_TOKEN=" + KEY + "\n");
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

    private static AdeObjectiveContext view(AdeSessions sessions) throws Exception {
        FxTestSupport.runOnFx(() -> sessions.objectiveCard()
                .workspace()
                .button(AdeObjectiveWorkspace.View.CONTEXT)
                .fire());
        Await.until(() -> onFx(() -> "files".equals(sessions.sidePanes().shown())), "the Files pane shows");
        return fxGet(
                () -> sessions.objectiveView(AdeObjectiveWorkspace.View.CONTEXT).context());
    }

    private static List<String> lines(AdeObjectiveContext v) {
        return fxGet(v::lines);
    }

    /** What the view says under {@code path}; empty when it has no row. */
    private static String meta(AdeObjectiveContext v, String path) {
        List<String> all = lines(v);
        int at = all.indexOf(path);
        return at < 0 ? "" : all.get(at + 1);
    }

    private static @Nullable Button button(AdeObjectiveContext v, ObjectiveContext.Mark mark, String path) {
        return fxGet(() -> v.buttons().stream()
                .filter(b -> (mark + " " + path).equals(b.getUserData()))
                .findFirst()
                .orElse(null));
    }

    private static void press(AdeObjectiveContext v, ObjectiveContext.Mark mark, String path) throws Exception {
        Await.until(() -> button(v, mark, path) != null, "the button for " + path);
        Button b = button(v, mark, path);
        FxTestSupport.runOnFx(b::fire);
    }

    private static String lastReply(AdeSessions sessions, String id) {
        String reply = fxGet(() -> sessions.chat(id).transcript().lastReply());
        return reply == null ? "" : reply;
    }

    @Test
    void theViewSaysWhatFillsTheContextAndWhatIsMarkedReachesTheAgent() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        turn(sessions, id, "look #looks[src/Retry.java|keys.env]");

        AdeObjectiveContext v = view(sessions);
        Await.until(() -> !meta(v, "keys.env").isEmpty(), "the files it read are listed: " + lines(v));
        String read = tr("ade.objective.context.meta.read", "2");
        assertTrue(meta(v, "src/Retry.java").startsWith(read), meta(v, "src/Retry.java"));
        Await.until(
                () -> meta(v, "keys.env").contains(tr("ade.objective.context.meta.secrets", 1)),
                "a value in it looks like a secret");
        assertTrue(lines(v).stream().noneMatch(l -> l != null && l.contains(KEY)), "which is never shown");
        assertTrue(lines(v).contains(tr("ade.objective.context.rules", "AGENTS.md")), lines(v).toString());
        assertTrue(lines(v).contains(tr("ade.objective.context.cost", "$0.42")), lines(v).toString());
        assertTrue(lines(v).contains(tr("ade.objective.context.compactions.none")));
        assertTrue(
                lines(v).stream().anyMatch(l -> l != null && l.startsWith("Of its messages, by estimate")),
                lines(v).toString());

        // pinned and left out from the view: kept, said in its row, and what the button does now is the way back
        press(v, ObjectiveContext.Mark.PINNED, "src/Retry.java");
        press(v, ObjectiveContext.Mark.LEFT_OUT, "keys.env");
        Await.until(
                () -> find(oid).context().pinned().equals(List.of("src/Retry.java"))
                        && find(oid).context().leftOut().equals(List.of("keys.env")),
                "both kept");
        Await.until(
                () -> meta(v, "keys.env").startsWith(tr("ade.objective.context.meta.leftOut")),
                "said in its row: " + lines(v));
        assertTrue(meta(v, "src/Retry.java").startsWith(tr("ade.objective.context.meta.pinned")));
        assertEquals(
                tr("ade.objective.context.unpin"),
                fxGet(() -> button(v, ObjectiveContext.Mark.PINNED, "src/Retry.java")
                        .getText()));

        // told once, with the next prompt, and said under it
        assertEquals(List.of(id), find(oid).context().untold());
        turn(sessions, id, "go on #echo");
        String told = lastReply(sessions, id);
        assertTrue(told.contains("pinned, to work from: src/Retry.java."), told);
        assertTrue(told.contains("left out: keys.env."), told);
        assertFalse(told.contains(KEY), told);
        Await.until(() -> find(oid).context().untold().isEmpty(), "told");
        turn(sessions, id, "and on #echo");
        assertFalse(lastReply(sessions, id).contains("left out: keys.env"), "told once");

        // and refused the file, not another
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("#read " + project.resolve("keys.env"));
            sessions.composer().submit();
        });
        Await.until(() -> lastReply(sessions, id).contains("REFUSED["), "the read is answered");
        assertTrue(lastReply(sessions, id).contains("left keys.env out"), lastReply(sessions, id));
        assertFalse(lastReply(sessions, id).contains(KEY));
    }

    /** What a session not open here read is not known: the view does not say that it read nothing. */
    @Test
    void aClosedSessionsViewClaimsNothingOfItsTranscriptUntilItOpens() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "look around #echo");
        awaitTurn(first, id, "look around #echo");
        String oid = makeObjective(first, id);
        turn(first, id, "look #looks[src/Retry.java]");
        press(view(first), ObjectiveContext.Mark.PINNED, "src/Retry.java");
        Await.until(() -> find(oid).context().any(), "pinned");
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE window closed");

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the session");
        Await.until(() -> onFx(() -> second.objectiveCard() != null), "its card shows");
        assertTrue(fxGet(() -> second.chat(id) == null), "the session is closed after the restart");
        AdeObjectiveContext v = view(second);
        Await.until(() -> lines(v).contains(tr("ade.objective.context.closed")), "said to be closed: " + lines(v));
        assertTrue(meta(v, "src/Retry.java").startsWith(tr("ade.objective.context.meta.pinned")), "its pins show");
        assertFalse(lines(v).contains(tr("ade.objective.context.files.none")), lines(v).toString());
        assertFalse(lines(v).contains(tr("ade.objective.context.compactions.none")), lines(v).toString());

        turn(second, id, "go on #echo");
        Await.until(
                () -> lines(v).contains(tr("ade.objective.context.compactions.none")),
                "open again, it says what its transcript does: " + lines(v));
    }

    @Test
    void theTreesSelectedFileIsMarkedByItsCommandsAndWhatCannotBeSaysWhy() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        AdeObjectiveContext v = view(sessions);
        AdeFilesPane files = fxGet(() -> (AdeFilesPane) sessions.sidePanes().pane("files"));

        select(files, "README.md");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.PIN_FILE));
        Await.until(() -> find(oid).context().pinned().equals(List.of("README.md")), "pinned");
        Await.until(() -> !meta(v, "README.md").isEmpty(), "its row shows, though no tool named it");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.PIN_FILE));
        Await.until(() -> !find(oid).context().any(), "unpinned");

        select(files, "src");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.LEAVE_OUT_FILE));
        Await.until(() -> find(oid).context().leftOut().equals(List.of("src/")), "a folder left out");
        FxTestSupport.runOnFx(() -> {
            assertNotNull(sessions.chat(id));
            String why = sessions.objectives().leftOut(id, project, project.resolve("src/Retry.java"));
            assertNotNull(why, "its files too");
            fx.ade().registry().run(AdeObjectives.PIN_FILE);
        });

        // the rules its agents work by stay in
        select(files, "AGENTS.md");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.LEAVE_OUT_FILE));
        turn(sessions, id, "go on #echo"); // what was asked for before it has been answered by then
        assertEquals(
                new ObjectiveContext(List.of(), List.of("src/"), List.of()),
                find(oid).context(),
                "no folder pinned, no rules left out");
    }

    private static void select(AdeFilesPane files, String name) throws Exception {
        Await.until(
                () -> onFx(() -> files.tree().getRoot() != null && child(files, name) != null),
                name + " is in the tree");
        FxTestSupport.runOnFx(() -> files.tree().getSelectionModel().select(child(files, name)));
        assertNotNull(fxGet(files::selectedPath));
    }

    private static @Nullable TreeItem<Path> child(AdeFilesPane files, String name) {
        return files.tree().getRoot().getChildren().stream()
                .filter(c -> c.getValue() != null && c.getValue().endsWith(name))
                .findFirst()
                .orElse(null);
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
