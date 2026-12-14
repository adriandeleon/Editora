package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.application.Platform;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.editor.RowReasons;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H8 of docs/ade-harness-wants.md, Outside the task in the ship track, through the real ADE window on a real Git
 * worktree: the header's reading of the branch lists the files that look unrelated to the task with their reasons
 * (the project's risk list, a lockfile, a formatting-only change) and not an ordinary change; Keep hides a row for the
 * session; Undo File puts a file back as the base has it; a new file's Undo says why it cannot; no Git on the FX thread.
 */
@Tag("fx")
class AdeOutsideTaskFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    /** Git commands run on the FX thread: none may. */
    private final List<String> onFxThread = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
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
        assertEquals(List.of(), onFxThread, "no git on the FX thread");
    }

    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    /** A trusted Git project with a risk list, and the ADE open on it, its git watched for the FX thread. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        AdeWaysBackTest.git(project, "init", "-q", "-b", "main");
        AdeWaysBackTest.git(project, "config", "core.autocrlf", "false");
        AdeWaysBackTest.git(project, "config", "user.email", "editora-test@example.invalid");
        AdeWaysBackTest.git(project, "config", "user.name", "Editora Test");
        AdeWaysBackTest.git(project, "config", "commit.gpgsign", "false");
        write(project.resolve("a.txt"), "one\ntwo\n");
        write(project.resolve("b.txt"), "x\n");
        write(project.resolve("package-lock.json"), "{}\n");
        write(project.resolve("secret/key.txt"), "k1\n");
        write(project.resolve(".github/risk-paths.txt"), "[secrets]\nsecret/**\n");
        AdeWaysBackTest.git(project, "add", ".");
        AdeWaysBackTest.git(project, "commit", "-q", "-m", "first");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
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
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        AdeWorktrees.Git watched = (at, slow, env, args) -> {
            if (Platform.isFxApplicationThread()) {
                onFxThread.add(String.join(" ", args));
            }
            return AdeWorktrees.SYSTEM.run(at, slow, env, args);
        };
        FxTestSupport.runOnFx(() -> {
            sessions.waysBack.git = watched;
            sessions.worktrees.git = watched;
        });
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a chat with no prompt (its agent does not start) in a worktree {@code agent/<name>}. */
    private SessionRecord start(AdeSessions sessions, String name) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "", true, name));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the chat started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> recordOf(sessions, id) != null), "the chat recorded");
        return recordOf(sessions, id);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElse(null);
    }

    /** The paths of the track's rows now; empty when they could not be read. */
    private static List<String> paths(AdeShipTrack track) {
        try {
            return FxTestSupport.callOnFx(() ->
                    track.outside().stream().map(AdeOutsideTask.Item::path).toList());
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return "";
        }
    }

    /** The menu's submenu for {@code path}. */
    private static Menu row(ContextMenu menu, String path) {
        return menu.getItems().stream()
                .filter(i -> i instanceof Menu m && m.getText().startsWith(path + " · "))
                .map(Menu.class::cast)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + path));
    }

    private static MenuItem action(Menu row, String key) {
        return row.getItems().stream()
                .filter(i -> tr(key).equals(i.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + key + " in " + row.getText()));
    }

    @Test
    void rowsShowWithTheirReasonsKeepHidesOneAndUndoFilePutsAFileBack() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "outside");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        AdeShipTrack track = FxTestSupport.callOnFx(header::track);
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "nothing changed yet");
        assertEquals(List.of(), paths(track));

        Path tree = Path.of(r.worktreeFolder());
        write(tree.resolve("a.txt"), "one \n  two\n"); // formatting only
        write(tree.resolve("b.txt"), "y\n"); // an ordinary change
        write(tree.resolve("package-lock.json"), "{ \"lockfileVersion\": 3 }\n");
        write(tree.resolve("secret/key.txt"), "k2\n");
        write(tree.resolve("Dockerfile"), "FROM scratch\n"); // new on the branch, and build config
        FxTestSupport.runOnFx(header::refresh);
        Await.until(() -> paths(track).size() == 4, "the four rows read");

        assertEquals(List.of("Dockerfile", "a.txt", "package-lock.json", "secret/key.txt"), paths(track));
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.track.outside", 4), track.outsideChip().getText());
            assertTrue(track.compact() || track.outsideChip().isVisible(), "the chip shows unless the track is narrow");
            ContextMenu menu = track.outsideMenu();
            assertEquals(4, menu.getItems().size());
            assertTrue(row(menu, "a.txt").getText().contains(tr("ade.outside.reason.formatting")));
            assertTrue(row(menu, "package-lock.json").getText().contains(tr("ade.outside.reason.lockfile")));
            assertTrue(row(menu, "secret/key.txt").getText().contains(tr("ade.outside.reason.risk", "secrets")));
            assertTrue(row(menu, "Dockerfile").getText().contains(tr("ade.outside.reason.config")));
            assertEquals(
                    tr("ade.outside.undo.newFile"),
                    RowReasons.reasonOf(action(row(menu, "Dockerfile"), "ade.outside.undo")),
                    "a new file's Undo says why it cannot");
            assertNull(RowReasons.reasonOf(action(row(menu, "a.txt"), "ade.outside.undo")));

            action(row(menu, "package-lock.json"), "ade.outside.keep").fire();
        });
        assertEquals(List.of("Dockerfile", "a.txt", "secret/key.txt"), paths(track), "Keep hid the row at once");
        FxTestSupport.runOnFx(() ->
                assertEquals(tr("ade.track.outside", 3), track.outsideChip().getText()));
        FxTestSupport.runOnFx(header::refresh);
        Await.until(() -> onFx(header::idle), "read again");
        Await.until(
                () -> paths(track).equals(List.of("Dockerfile", "a.txt", "secret/key.txt")),
                "a kept row stays hidden for the session");

        FxTestSupport.runOnFx(() ->
                action(row(track.outsideMenu(), "a.txt"), "ade.outside.undo").fire());
        Await.until(
                () -> "one\ntwo\n".equals(read(tree.resolve("a.txt"))), "Undo File put a.txt back as the base has it");
        Await.until(
                () -> paths(track).equals(List.of("Dockerfile", "secret/key.txt")),
                "the header read again after the undo");
        assertEquals("y\n", Files.readString(tree.resolve("b.txt"), StandardCharsets.UTF_8), "nothing else touched");
    }
}
