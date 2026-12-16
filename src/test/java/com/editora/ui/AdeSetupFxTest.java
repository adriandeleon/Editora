package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.base.PathDisplay;
import com.editora.config.Project;
import com.editora.config.Settings;
import com.editora.session.SessionRecord;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's setup (ADE vs Claude Code Desktop, G14 and G18): the branch prefix changed from the ADE's palette, and
 * refused when it cannot start a Git branch name; the first-run screen's recent projects, most recent first, up to
 * eight, with their folder and branch, a gone one left out, the digits and Other folder… opening New session on the
 * folder, and the list gone once a session exists.
 */
@Tag("fx")
class AdeSetupFxTest {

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

    private AdeSessions openAde(java.util.function.Consumer<com.editora.config.SharedConfig> more) throws Exception {
        project = Files.createDirectories(dir.resolve("calc"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(true);
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
            more.accept(shared);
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

    private static @Nullable Node find(Node root, String styleClass) {
        if (root.getStyleClass().contains(styleClass)) {
            return root;
        }
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Node hit = find(child, styleClass);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static void all(Node root, String styleClass, List<Button> out) {
        if (root instanceof Button b && root.getStyleClass().contains(styleClass)) {
            out.add(b);
        }
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                all(child, styleClass, out);
            }
        }
    }

    private static List<Button> rows(AdeSessions sessions) {
        List<Button> out = new ArrayList<>();
        all(sessions.center(), "ade-recent-row", out);
        return out;
    }

    private static Path git(Path repo, String branch) throws Exception {
        Process p = new ProcessBuilder("git", "init", "-q", "-b", branch)
                .directory(repo.toFile())
                .redirectErrorStream(true)
                .start();
        p.getInputStream().readAllBytes();
        assertEquals(0, p.waitFor());
        return repo;
    }

    @Test
    void theBranchPrefixIsTypedInTheAdesPaletteAndABadOneIsRefused() throws Exception {
        AdeSessions sessions = openAde(shared -> {});
        List<String> initial = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            sessions.switches.pickSetting = names -> {
                assertTrue(names.contains(tr("settings.adeArchiveOnMerge")), names.toString());
                return tr("settings.adeBranchPrefix");
            };
            sessions.switches.typeValue = now -> {
                initial.add(now);
                return " me/ ";
            };
            ade.registry().run(AdeController.CHANGE_SETTING);
            assertEquals(List.of("agent/"), initial, "the value in force filled in");
            assertEquals("me/", fx.shared.getSettings().getAdeBranchPrefix());

            sessions.switches.typeValue = now -> "a..b";
            ade.registry().run(AdeController.CHANGE_SETTING);
            assertEquals(tr("settings.adeBranchPrefix.invalid", "a..b"), ade.echoText(), "says why");
            assertEquals("me/", fx.shared.getSettings().getAdeBranchPrefix(), "kept");

            sessions.switches.typeValue = now -> "";
            ade.registry().run(AdeController.CHANGE_SETTING);
            assertEquals("", fx.shared.getSettings().getAdeBranchPrefix(), "none at all");

            sessions.switches.typeValue = now -> null; // Escape
            ade.registry().run(AdeController.CHANGE_SETTING);
            assertEquals("", fx.shared.getSettings().getAdeBranchPrefix());

            sessions.switches.pickSetting = names -> tr("settings.adeArchiveOnMerge");
            ade.registry().run(AdeController.CHANGE_SETTING);
            assertFalse(fx.shared.getSettings().isAdeArchiveOnMerge(), "the switch flipped");
        });
    }

    @Test
    void theFirstRunListsRecentProjectsAndADigitStartsASessionInOne() throws Exception {
        Path alpha = git(Files.createDirectories(dir.resolve("alpha")), "trunk");
        Path beta = Files.createDirectories(dir.resolve("beta"));
        Path gone = Files.createDirectories(dir.resolve("gone"));
        AdeSessions sessions = openAde(shared -> {
            shared.projects().createOrGet("alpha", alpha);
            shared.projects().createOrGet("beta", beta);
            shared.getTrustStore().trust(beta);
            shared.projects().createOrGet("gone", gone);
            shared.recentFiles().add(gone.resolve("g.txt"));
            shared.recentFiles().add(alpha.resolve("a.txt"));
            shared.recentFiles().add(beta.resolve("b.txt")); // the newest: beta first
            try {
                Files.delete(gone); // a project whose folder went since
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        Await.until(() -> onFx(() -> rows(sessions).size() >= 3), "the recent projects were read");
        List<Path> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            Node section = find(sessions.center(), "ade-recent");
            assertNotNull(section);
            List<Button> rows = rows(sessions);
            Button first = rows.get(0);
            Button second = rows.get(1);
            String home = System.getProperty("user.home", "");
            assertEquals(beta, first.getUserData(), "most recent first");
            assertEquals(
                    tr("ade.recent.accessible", "beta", PathDisplay.collapseHome(beta.toString(), home)),
                    first.getAccessibleText());
            assertEquals(alpha, second.getUserData());
            assertEquals(
                    tr(
                            "ade.recent.accessibleBranch",
                            "alpha",
                            PathDisplay.collapseHome(alpha.toString(), home),
                            "trunk"),
                    second.getAccessibleText(),
                    "its branch");
            assertTrue(rows.stream().noneMatch(b -> gone.equals(b.getUserData())), "a gone folder is left out");
            Button other = rows.get(rows.size() - 2);
            assertEquals(tr("ade.recent.otherAccessible"), other.getAccessibleText());
            assertEquals(
                    tr("ade.recent.newProjectAccessible"), rows.getLast().getAccessibleText(), "then New project…");
            assertTrue(rows.stream().allMatch(Node::isFocusTraversable), "Tab reaches every row");

            sessions.askNewSession = folders -> {
                asked.add(folders.getFirst());
                return Optional.empty();
            };
            Event.fireEvent(
                    first, new KeyEvent(KeyEvent.KEY_TYPED, "2", "", KeyCode.UNDEFINED, false, true, false, false));
            assertTrue(asked.isEmpty(), "a chord is left alone");
            Event.fireEvent(
                    first, new KeyEvent(KeyEvent.KEY_TYPED, "2", "", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals(List.of(alpha), asked, "2 presses the second row: New session on its folder");
            assertNotNull(sessions.lastPlaces);
            assertTrue(sessions.lastPlaces.toPrompt(), "the keys go to First prompt");

            Path picked = dir.resolve("elsewhere");
            sessions.chooseFolder = w -> picked.toFile();
            other.fire();
            assertEquals(picked, asked.getLast(), "Other folder… then New session on it");
            assertEquals(picked, sessions.lastPlaces.chosen().folder());
        });

        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(beta, AcpAgentRegistry.AgentDef.CLAUDE, "hi #echo"));
            rows(sessions).getFirst().fire();
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "a session started in beta");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        // The record, not the chat: "no chat yet" is true at once under load, and archiving a session whose agent is
        // still starting let the start show it again after the empty state.
        Await.until(
                () -> onFx(() -> sessions.catalog()
                        .find(id)
                        .map(x -> x.status() == SessionRecord.Status.DONE && x.acpSessionId() != null)
                        .orElse(false)),
                "its first turn ran");
        SessionRecord r = sessions.catalog().find(id).orElseThrow();
        FxTestSupport.runOnFx(() -> sessions.archive(r, true));
        // The empty state is made again in a scroll pane, whose content is a child once its skin is: wait for it.
        Await.until(
                () -> onFx(() -> sessions.shownId() == null && find(sessions.center(), "ade-start-title") != null),
                "archived: the start screen again (P5)");
        FxTestSupport.runOnFx(
                () -> assertNull(find(sessions.center(), "ade-recent"), "a session exists, archived: no first run"));
    }

    @Test
    void theListIsTheMostRecentSevenWithAGoneFolderLeftOut() {
        List<Project> projects = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            projects.add(new Project("p" + i, "p" + i, dir.resolve("p" + i).toString()));
        }
        List<Path> recent = List.of(dir.resolve("p9/x"), dir.resolve("p3/x"), dir.resolve("p5/y"));
        List<Project> listed = AdeRecentProjects.recent(projects, recent, p -> !p.endsWith("p3"));
        assertEquals(AdeRecentProjects.MAX, listed.size());
        assertEquals(
                List.of("p9", "p5", "p0", "p1", "p2", "p4", "p6"),
                listed.stream().map(Project::name).toList());
        assertTrue(AdeRecentProjects.recent(List.of(), recent, p -> true).isEmpty());
    }

    @Test
    void theSectionNumbersItsRowsAndTheDigitsPressThem() throws Exception {
        List<Path> picked = new ArrayList<>();
        List<String> others = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            VBox section = AdeRecentProjects.section(
                    List.of(new AdeRecentProjects.Row("one", dir.resolve("one"), "main")),
                    picked::add,
                    () -> others.add("other"),
                    () -> others.add("new project"));
            List<Button> rows = new ArrayList<>();
            all(section, "ade-recent-row", rows);
            assertEquals(3, rows.size(), "the project, then Other folder… and New project…");
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "1", "", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals(List.of(dir.resolve("one")), picked);
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "2", "", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals(List.of("other"), others, "Other folder… takes the next digit");
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "3", "", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals(List.of("other", "new project"), others, "New project… takes the one after it");
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "4", "", KeyCode.UNDEFINED, false, false, false, false));
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "0", "", KeyCode.UNDEFINED, false, false, false, false));
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "a", "", KeyCode.UNDEFINED, false, false, false, false));
            Event.fireEvent(
                    section, new KeyEvent(KeyEvent.KEY_TYPED, "1", "", KeyCode.UNDEFINED, false, false, true, false));
            assertEquals(1, picked.size(), "no row, a letter, or a chord: nothing");
            assertEquals(2, others.size());
        });
    }
}
