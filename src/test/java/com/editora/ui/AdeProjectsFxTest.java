package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;

import com.editora.ade.AdeController;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Project;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The IDE's projects in the ADE window (docs/ade-projects.md): a project with no chats in the sidebar and New session
 * started on it from its heading, the dialog's default project, a rename in the IDE seen without a relaunch.
 */
@Tag("fx")
class AdeProjectsFxTest {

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
        Dialogs.answerWith(null);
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
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
    }

    /** Opens the ADE on the project and waits for its chats to be listed. */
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

    /** An IDE project at {@code dir/name}. FX thread. */
    private Project ideProject(String name) {
        try {
            Path root = Files.createDirectories(dir.resolve(name));
            Project p = fx.shared.projects().createOrGet(name, root);
            fx.shared.saveProjectsQueued(); // as Open Folder does: the list's listeners hear of it now
            return p;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Adds a chat in {@code folder} to the catalog, as another window would. FX thread. */
    private static SessionRecord chatIn(AdeSessions sessions, Path folder, String title, long updatedAt) {
        SessionRecord r = SessionRecord.create("claude", folder.toString(), title, updatedAt);
        sessions.catalog().add(r);
        return r;
    }

    private static AdeSessionList.@Nullable Group heading(AdeSessions sessions, String name) {
        return sessions.list().rows().stream()
                .filter(r -> r instanceof AdeSessionList.Group g && g.name().equals(name))
                .map(r -> (AdeSessionList.Group) r)
                .findFirst()
                .orElse(null);
    }

    /** The drawn row of {@code group}. FX thread, the list laid out. */
    private static ListCell<?> cellOf(AdeSessions sessions, AdeSessionList.Group group) {
        sessions.list().applyCss();
        sessions.list().layout();
        for (Node n : sessions.list().lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell
                    && cell.getItem() instanceof AdeSessionList.Group g
                    && g.key().equals(group.key())) {
                return cell;
            }
        }
        throw new AssertionError("no row drawn for " + group.name());
    }

    /** What the next New session dialog is asked for, answered with Cancel. FX thread. */
    private static List<List<Path>> cancelNewSession(AdeSessions sessions) {
        List<List<Path>> asked = new ArrayList<>();
        sessions.askNewSession = folders -> {
            asked.add(folders);
            return Optional.empty();
        };
        return asked;
    }

    @Test
    void aProjectWithNoChatsWaitsUnderAllProjectsAndItsPlusStartsASessionOnIt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            Project quiet = ideProject("quiet");
            AdeSessionList.Group all = allProjects(sessions);
            assertNotNull(all, "decision 1: a project with no chat and no window waits under All projects");
            // No project has a session yet: All projects is open, so the projects show (UI/UX review 2026-12-11, V5).
            assertFalse(all.collapsed(), "open while no project has a session");
            AdeSessionList.Group heading = heading(sessions, "quiet");
            assertNotNull(heading, "All projects opened lists it");
            assertTrue(heading.nested(), "under All projects, not among those in use");
            assertEquals(quiet.id(), heading.projectId());

            List<List<Path>> asked = cancelNewSession(sessions);
            Button plus = (Button) cellOf(sessions, heading).lookup(".ade-group-new");
            assertNotNull(plus, "the heading's +");
            plus.fire();
            assertEquals(1, asked.size(), "the + opens New session");
            assertEquals(quiet.rootPath(), asked.getFirst().getFirst(), "on that project");
            AdeNewSessionDialog.Places places = sessions.lastPlaces;
            assertNotNull(places);
            assertEquals("quiet", places.chosen().name());
            assertTrue(places.chosen().project());
            assertTrue(places.toPrompt(), "the keys go to First prompt");
        });
    }

    private static AdeSessionList.@Nullable Group allProjects(AdeSessions sessions) {
        return sessions.list().rows().stream()
                .filter(r -> r instanceof AdeSessionList.Group g && g.kind() == AdeSessionList.Kind.ALL_PROJECTS)
                .map(r -> (AdeSessionList.Group) r)
                .findFirst()
                .orElse(null);
    }

    @Test
    void newSessionOffersTheProjectsInTheSidebarsOrderAndChoosesTheFocusedRowsThenTheShownChats() throws Exception {
        start();
        AdeSessions sessions = openAde();
        long now = System.currentTimeMillis();
        Path scratch = Files.createDirectories(dir.resolve("scratch"));
        FxTestSupport.runOnFx(() -> {
            Project alpha = ideProject("alpha");
            Project beta = ideProject("beta");
            chatIn(sessions, alpha.rootPath().resolve("sub"), "in alpha", now - 60_000);
            chatIn(sessions, beta.rootPath(), "in beta", now);
            chatIn(sessions, scratch, "in scratch", now - 120_000);
        });
        Await.until(
                () -> onFx(() -> heading(sessions, "alpha") != null && heading(sessions, "beta") != null), "listed");
        FxTestSupport.runOnFx(() -> {
            cancelNewSession(sessions);
            AdeSessionList.Group beta = heading(sessions, "beta");
            assertTrue(sessions.list().selectGroup(beta.key()));
            sessions.newSession();
            AdeNewSessionDialog.Places places = sessions.lastPlaces;
            List<String> names = places.choices().stream()
                    .map(AdeNewSessionDialog.Choice::name)
                    .toList();
            assertEquals("beta", names.get(0), "the sidebar's order: the newest activity first");
            assertEquals("alpha", names.get(1));
            assertEquals(
                    AdeSessionList.folderLabel(scratch.toString()),
                    names.get(2),
                    "the other folders after the projects: " + names);
            assertEquals(AdeNewSessionDialog.Choice.none().name(), names.getLast(), "no project last: " + names);
            assertEquals("beta", places.chosen().name(), "the focused heading's project");

            SessionRecord inAlpha = sessions.catalog().list().stream()
                    .filter(r -> r.title().equals("in alpha"))
                    .findFirst()
                    .orElseThrow();
            assertTrue(sessions.list().select(inAlpha.id()));
            sessions.newSession();
            assertEquals("alpha", sessions.lastPlaces.chosen().name(), "a chat's row: its project, from a subfolder");
            assertFalse(sessions.lastPlaces.toPrompt(), "the keys go to Project when not started from a heading");
        });
    }

    @Test
    void aRenameInTheIdeRenamesTheHeadingWithoutARelaunch() throws Exception {
        start();
        AdeSessions sessions = openAde();
        long now = System.currentTimeMillis();
        FxTestSupport.runOnFx(() -> {
            Project p = ideProject("before");
            chatIn(sessions, p.rootPath(), "work", now);
        });
        Await.until(() -> onFx(() -> heading(sessions, "before") != null), "listed");
        FxTestSupport.runOnFx(() -> {
            Project p = fx.shared.projects().list().stream()
                    .filter(x -> x.name().equals("before"))
                    .findFirst()
                    .orElseThrow();
            int placings = sessions.list().placings();
            assertTrue(fx.shared.projects().rename(p.id(), "after"));
            fx.shared.saveProjectsQueued();
            assertNotNull(heading(sessions, "after"), "the heading follows the IDE's name at once");
            assertEquals(null, heading(sessions, "before"));
            assertEquals(placings + 1, sessions.list().placings(), "the chats placed once for the change");
        });
    }

    /**
     * docs/ade-projects.md, section 3: the Project combo shows a project's name and says its path; Other folder… picks
     * a project the combo lists by its folder, or adds the folder; a project whose folder is gone holds Start.
     */
    @Test
    void theProjectComboNamesProjectsSaysTheirPathAndOtherFolderAddsOne() throws Exception {
        Path editora = Files.createDirectories(dir.resolve("editora"));
        Path loose = Files.createDirectories(dir.resolve("loose"));
        Path gone = dir.resolve("gone");
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Choice ours = new AdeNewSessionDialog.Choice("Editora", editora, true);
            AdeNewSessionDialog.Choice missing = new AdeNewSessionDialog.Choice("Gone", gone, true);
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    new AdeNewSessionDialog.Places(List.of(ours, missing), ours, true),
                    com.editora.agent.AcpAgentRegistry.AgentDef.CLAUDE,
                    f -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            assertEquals(
                    List.of("Editora", "Gone", AdeNewSessionDialog.Choice.none().name()),
                    form.folder.getItems().stream()
                            .map(AdeNewSessionDialog.Choice::name)
                            .toList(),
                    "no project is always offered, last");
            assertEquals("Editora", form.folder.getConverter().toString(form.folder.getValue()));
            String where = com.editora.config.PathDisplay.collapseHome(editora.toString());
            assertEquals(
                    com.editora.i18n.Messages.tr("ade.newSession.projectNamed", "Editora", where),
                    form.folder.getAccessibleText());
            assertEquals(where, com.editora.editor.ControlNames.tipText(form.folder));
            assertEquals(form.prompt, form.firstFocus(), "opened from a heading: the keys in First prompt");
            assertEquals(editora, form.request().folder());

            form.chooseFolder = w -> editora.toFile();
            form.browse.fire();
            assertEquals(ours, form.folder.getValue(), "a project's folder picks the project");
            assertEquals(3, form.folder.getItems().size());
            form.chooseFolder = w -> loose.toFile();
            form.browse.fire();
            assertEquals(
                    AdeSessionList.folderLabel(loose.toString()),
                    form.folder.getValue().name());
            assertEquals(4, form.folder.getItems().size(), "a new folder joins the list");
            assertEquals(
                    AdeNewSessionDialog.Choice.none().name(),
                    form.folder.getItems().getLast().name(),
                    "before no project");
            assertEquals(loose, form.request().folder());
            form.chooseFolder = w -> null;
            form.browse.fire();
            assertEquals(loose, form.request().folder(), "cancelled: the choice stays");

            form.folder.setValue(missing);
            assertTrue(form.notAFolder.isVisible(), "a project whose folder is gone says so, and Start waits");
            form.folder.setValue(form.folder.getItems().getLast());
            assertFalse(form.notAFolder.isVisible());
            assertEquals(null, form.request().folder(), "no project: a private folder");
        });
    }

    /**
     * Decision 2: a chat in a folder that is no IDE project lists under Other folders, and nothing adds the folder
     * unasked; Add as Project on its heading adds it to the IDE's projects, and the chat then lists under it.
     */
    @Test
    void addAsProjectMakesTheIdesProjectListGrowAndItsChatsListUnderIt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        Path loose = Files.createDirectories(dir.resolve("loose"));
        FxTestSupport.runOnFx(() -> chatIn(sessions, loose, "loose work", System.currentTimeMillis()));
        String label = AdeSessionList.folderLabel(loose.toString());
        Await.until(() -> onFx(() -> heading(sessions, label) != null), "listed under Other folders");
        FxTestSupport.runOnFx(() -> {
            int before = fx.shared.projects().list().size();
            assertEquals(null, fx.shared.projects().find(loose), "never added unasked");
            AdeSessionList.Group folder = heading(sessions, label);
            assertEquals(AdeSessionList.Kind.FOLDER, folder.kind());
            Button add = (Button) cellOf(sessions, folder).lookup(".ade-group-add-project");
            assertNotNull(add);
            assertTrue(add.isVisible(), "a folder's heading offers Add as project");
            add.fire();

            assertEquals(before + 1, fx.shared.projects().list().size(), "the IDE's project list grew");
            Project added = fx.shared.projects().find(loose);
            assertNotNull(added);
            assertEquals("loose", added.name(), "named for its folder, as Open Folder names it");
            AdeSessionList.Group now = heading(sessions, "loose");
            assertNotNull(now);
            assertEquals(AdeSessionList.Kind.PROJECT, now.kind(), "the chat lists under the new project");
            assertEquals(null, heading(sessions, label));
            assertEquals(now.key(), sessions.list().selectedGroup().key(), "its heading is selected");
            assertTrue(sessions.list().rows().stream()
                    .noneMatch(
                            r -> r instanceof AdeSessionList.Group g && g.kind() == AdeSessionList.Kind.OTHER_FOLDERS));
        });
    }

    /** Decision 4: a project removed in the IDE keeps its chats; they list under Other folders, nothing archived. */
    @Test
    void aProjectRemovedInTheIdeKeepsItsChatsUnderOtherFolders() throws Exception {
        start();
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            Project p = ideProject("gone-soon");
            chatIn(sessions, p.rootPath(), "kept", System.currentTimeMillis());
        });
        Await.until(() -> onFx(() -> heading(sessions, "gone-soon") != null), "listed under its project");
        FxTestSupport.runOnFx(() -> {
            Project p = fx.shared.projects().find(dir.resolve("gone-soon"));
            assertTrue(fx.shared.projects().delete(p.id()));
            fx.shared.saveProjectsQueued(); // as Remove Project does
            String label = AdeSessionList.folderLabel(p.root());
            AdeSessionList.Group folder = heading(sessions, label);
            assertNotNull(folder, "the chat's folder is an Other folders heading now");
            assertEquals(AdeSessionList.Kind.FOLDER, folder.kind());
            SessionRecord kept = sessions.catalog().list().stream()
                    .filter(r -> r.title().equals("kept"))
                    .findFirst()
                    .orElseThrow();
            assertFalse(kept.archived(), "nothing archived");
            assertTrue(sessions.list().shownChats().contains(kept));
        });
    }

    /**
     * docs/ade-projects.md, section 5: Window > Open ADE (and {@code editora --ade --project X}) opens the ADE on the
     * IDE window's project: its newest chat selected, waiting for the catalog when the window is new; a project with no
     * chat gets its heading selected, from under All projects too.
     */
    @Test
    void openAdeOnAProjectSelectsItsNewestChatOrItsHeading() throws Exception {
        start();
        Path editora = Files.createDirectories(dir.resolve("editora"));
        Path quiet = Files.createDirectories(dir.resolve("quiet"));
        FxTestSupport.runOnFx(() -> {
            fx.shared.projects().createOrGet("editora", editora);
            fx.shared.projects().createOrGet("quiet", quiet);
            fx.shared.saveProjectsQueued();
        });
        long now = System.currentTimeMillis();
        SessionRecord newest = SessionRecord.create("claude", editora.toString(), "newest here", now - 60_000);
        SessionCatalogs.of(fx.shared)
                .run(c -> {
                    c.add(SessionRecord.create("claude", editora.toString(), "older here", now - 120_000));
                    c.add(newest);
                    c.add(SessionRecord.create("claude", dir.resolve("other").toString(), "newer elsewhere", now));
                })
                .get(30, java.util.concurrent.TimeUnit.SECONDS);

        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(editora)); // a new window: built, then listed
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().content() instanceof AdeSessions s
                        && s.list().selected() != null),
                "a chat selected once the catalog is listed");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> {
            assertEquals(newest.id(), sessions.list().selected().id(), "the project's newest, not the newest anywhere");
            assertEquals(newest.id(), sessions.shownId());

            fx.windowManager.openAde(quiet); // the open window, brought forward on another project
            AdeSessionList.Group heading = sessions.list().selectedGroup();
            assertNotNull(heading, "no chat: its heading");
            assertEquals("quiet", heading.name());
            assertTrue(sessions.list().allProjectsOpen(), "All projects opened to show it");
            assertEquals(newest.id(), sessions.shownId(), "the chat shown stays until another is picked");
        });
    }

    /**
     * #2255 review, P1: a remote project ({@code sftp://} root) is no heading and no New session choice: the ADE runs
     * no chat on a remote host. Its root became {@code Path.of("sftp://…")}: an exception on Windows, a "folder gone"
     * choice elsewhere.
     */
    @Test
    void aRemoteProjectIsLeftOutOfTheSidebarAndNewSession() throws Exception {
        Path config = Files.createDirectories(dir.resolve("config"));
        Files.writeString(
                config.resolve("projects.json"),
                "{\"schemaVersion\": 2, \"projects\": [{\"id\": \"remote-app\", \"name\": \"remote-app\","
                        + " \"root\": \"sftp://dev@example.invalid:22/srv/app\"}], \"activeProjectId\": \"\","
                        + " \"openProjectIds\": []}");
        start();
        assertTrue(
                FxTestSupport.callOnFx(
                        () -> fx.shared.projects().list().stream().anyMatch(Project::remote)),
                "the remote project is in the IDE's list");
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            ideProject("local");
            assertEquals(
                    List.of("local"),
                    sessions.list().projects().stream().map(Project::name).toList(),
                    "only the local project");
            sessions.list().setFolds(List.of(), true); // All projects open: every project's heading is a row
            assertEquals(null, heading(sessions, "remote-app"));
            assertNotNull(heading(sessions, "local"));
            cancelNewSession(sessions);
            sessions.newSession();
            List<String> names = sessions.lastPlaces.choices().stream()
                    .map(AdeNewSessionDialog.Choice::name)
                    .toList();
            assertFalse(names.contains("remote-app"), "no remote choice: " + names);
            assertTrue(names.contains("local"), names.toString());
        });
    }

    /** #2255 review, P4: the window manager lets go of its project-list listener when it is disposed. */
    @Test
    void theWindowManagerLetsGoOfTheProjectListWhenDisposed() throws Exception {
        start();
        int before = FxTestSupport.callOnFx(() -> fx.shared.projects().listenerCount());
        FxTestSupport.runOnFx(() -> fx.windowManager.dispose());
        assertEquals(before - 1, (int)
                FxTestSupport.callOnFx(() -> fx.shared.projects().listenerCount()));
    }

    /**
     * #2255 review, P7: an IDE window opening on a project puts it among the projects in use at once, and its closing
     * takes it back under All projects, with no focus on the ADE in between.
     */
    @Test
    void anIdeWindowOpeningOrClosingOnAProjectMovesItInAndOutOfUse() throws Exception {
        start();
        AdeSessions sessions = openAde();
        Project quiet = FxTestSupport.callOnFx(() -> ideProject("quiet"));
        // Under All projects, which is open while no project has a session (V5).
        FxTestSupport.runOnFx(() -> assertTrue(heading(sessions, "quiet").nested(), "under All projects"));
        FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(quiet));
        Await.until(
                () -> onFx(() -> {
                    AdeSessionList.Group g = heading(sessions, "quiet");
                    return g != null && !g.nested();
                }),
                "in use once an IDE window shows it");
        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.closeWindowForKey(quiet.id())));
        Await.until(
                () -> onFx(() -> {
                    AdeSessionList.Group g = heading(sessions, "quiet");
                    return g == null || g.nested();
                }),
                "back under All projects once it closed");
    }
}
