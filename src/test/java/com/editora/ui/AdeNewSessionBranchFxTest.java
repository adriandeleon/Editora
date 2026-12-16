package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Project;
import com.editora.github.IssueViewParser;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The New session dialog's branch and project, after the ADE UI/UX review of 2026-12-11: First prompt says what Enter
 * does (W18), the branch's name is said before Start, a non-Latin prompt's too (W11, V11), the base is a list of the
 * project's branches naming the one checked out (W18), and with nothing selected the dialog opens on the IDE's active
 * project, then the one used last (V6). From issue… attaches the issue picked and names the branch after it (round-2
 * idea 10).
 */
@Tag("fx")
class AdeNewSessionBranchFxTest {

    @TempDir
    Path dir;

    private @Nullable FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeWorktreeChoice.readBranches = AdeWorktreeChoice::branchesOf;
        FxWindowFixture f = fx;
        if (f != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = f.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            f.dispose();
        }
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private Path repo(String name) throws Exception {
        Path repo = Files.createDirectories(dir.resolve(name));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n");
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    private static AdeNewSessionDialog.Form form(Path folder) {
        return new AdeNewSessionDialog.Form(
                List.of(folder),
                AcpAgentRegistry.AgentDef.CLAUDE,
                f -> AdeWorktreeChoice.Remembered.DEFAULT,
                () -> null);
    }

    @Test
    void fromIssueAttachesTheIssueAndItsNumberNamesTheBranch() throws Exception {
        Path repo = repo("cart");
        git(repo, "branch", "agent/12-fix-the-cart-total"); // taken: the issue's branch gets -2, never a refusal
        AdeNewSessionDialog.Form form = FxTestSupport.callOnFx(() -> form(repo));
        AgentMention twelve = AdeIssues.chip(new IssueViewParser.IssueDetail(
                12, "Fix the cart total", "The total is off by a cent.", "ada", "OPEN", List.of(), "https://x/12"));
        AgentMention thirteen = AdeIssues.chip(
                new IssueViewParser.IssueDetail(13, "Slow search", "", "", "OPEN", List.of(), "https://x/13"));
        List<Path> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> assertFalse(form.fromIssue.isVisible(), "no forge to ask: no From issue…"));
        FxTestSupport.runOnFx(() -> form.issues((folder, picked) -> {
            asked.add(folder);
            picked.accept(twelve);
        }));
        Await.until(() -> onFx(form.fromIssue::isVisible), "a folder in a Git repository: From issue…");
        FxTestSupport.runOnFx(() -> {
            form.tree.worktree.setSelected(false);
            form.fromIssue.fire();
            assertEquals(1, asked.size(), "the picker was asked for the chosen folder");
            assertEquals(List.of(twelve), form.attachments);
            assertEquals(tr("ade.issue.prompt", "#12"), form.prompt.getText(), "an empty First prompt gets one");
            assertEquals(form.prompt.getText(), form.prompt.getSelectedText(), "selected, so typing replaces it");
            assertTrue(form.tree.worktree.isSelected(), "a branch named after the issue: the worktree goes on");
            assertTrue(form.attached.isVisible());
            assertEquals(1, form.attachedChips.getChildren().size());
            assertNotNull(form.attachedChips.lookup(".agent-chip-edit"), "the issue's chip has Edit");
        });
        Await.until(
                () -> onFx(() -> form.tree
                        .hintText()
                        .equals(tr("ade.newSession.branchFromPrompt", "agent/12-fix-the-cart-total-2"))),
                "the branch is named after the issue, the next free name as the start will give it");
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Request r = form.request();
            assertEquals(List.of(twelve), r.attachments());
            assertEquals("", r.branchName(), "not a name typed: a taken one is never refused");
            assertTrue(r.worktree());
            form.useIssue(thirteen);
            assertEquals(List.of(thirteen), form.attachments, "another issue takes the first one's place");
            assertEquals(tr("ade.issue.prompt", "#13"), form.prompt.getText(), "the prompt it put there follows");
            assertTrue(form.tree.hintText().contains("agent/13-slow-search"), form.tree.hintText());
            form.prompt.setText("Keep the tests green");
            form.useIssue(twelve);
            assertEquals("Keep the tests green", form.prompt.getText(), "what was typed stays");
        });
    }

    @Test
    void firstPromptSaysWhatEnterDoesAndTheBranchNameIsSaidBeforeStart() throws Exception {
        Path repo = repo("shop");
        git(repo, "branch", "agent/fix-the-parser"); // taken: the next free name is said
        AdeNewSessionDialog.Form form = FxTestSupport.callOnFx(() -> form(repo));
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.newSession.promptHint"), form.prompt.getPromptText());
            assertTrue(
                    form.prompt.getPromptText().contains("Shift+Enter"),
                    "W18: the hint says Enter starts and Shift+Enter adds a line: " + form.prompt.getPromptText());
            form.prompt.setText("Fix the parser in the #planask");
            assertTrue(form.tree.hintText().contains("agent/fix-the-parser"), form.tree.hintText());
        });
        Await.until(
                () -> onFx(() ->
                        form.tree.hintText().equals(tr("ade.newSession.branchFromPrompt", "agent/fix-the-parser-2"))),
                "the branches read: a taken name gets -2, as the start will give it");
        FxTestSupport.runOnFx(() -> {
            assertEquals("fix-the-parser-2", form.tree.branch.getPromptText(), "the empty name field shows it too");
            form.prompt.setText("Исправь ошибку в парсере");
            String day = LocalDate.now().toString();
            assertTrue(
                    form.tree.hintText().contains("agent/" + day + "-"),
                    "W11: a Russian prompt is named by the date and a short id, not chat: " + form.tree.hintText());
            form.tree.branch.setText("My Fix");
            assertEquals(tr("ade.newSession.branchTyped", "agent/my-fix"), form.tree.hintText(), "a name typed");
            assertEquals("My Fix", form.request().branchName(), "the request keeps what was typed");
        });
    }

    @Test
    void theBaseListsTheLocalBranchesWithTheOneCheckedOutNamed() throws Exception {
        Path repo = repo("shop");
        git(repo, "branch", "develop");
        git(repo, "branch", "release");
        AdeNewSessionDialog.Form form = FxTestSupport.callOnFx(() -> form(repo));
        Await.until(() -> onFx(() -> form.tree.base.getItems().size() == 3), "the branches read");
        FxTestSupport.runOnFx(() -> {
            AdeWorktreeChoice tree = form.tree;
            assertEquals(List.of("", "develop", "release"), tree.base.getItems(), "the one checked out first");
            assertEquals(tr("ade.newSession.baseCheckedOut", "main"), tree.base.getPromptText());
            assertEquals("main (checked out)", tr("ade.newSession.baseCheckedOut", "main"));
            assertEquals(List.of(tr("ade.newSession.baseCheckedOut", "main"), "develop", "release"), shown(tree));
            assertEquals("", form.request().baseBranch(), "left as it is: the branch checked out at the start");
            tree.base.getSelectionModel().select("develop");
            assertEquals("develop", form.request().baseBranch());
            tree.base.getSelectionModel().select("");
            assertEquals("", form.request().baseBranch(), "the checked-out row is the empty base again");
            tree.base.getEditor().setText(" v1.2 ");
            assertEquals("v1.2", form.request().baseBranch(), "still editable: a tag or commit");
        });
    }

    @Test
    void aSlowBranchReadForAnEarlierFolderIsDropped() throws Exception {
        Path shop = repo("shop");
        Path notes = repo("notes");
        AdeWorktreeChoice.readBranches = at -> at.equals(shop)
                ? new AdeWorktreeChoice.Branches("main", List.of("from-shop", "main"))
                : new AdeWorktreeChoice.Branches("trunk", List.of("trunk"));
        AdeNewSessionDialog.Form form = FxTestSupport.callOnFx(() -> {
            AdeNewSessionDialog.Form f = new AdeNewSessionDialog.Form(
                    List.of(shop, notes),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    p -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            f.pick(notes);
            return f;
        });
        Await.until(
                () -> onFx(() -> tr("ade.newSession.baseCheckedOut", "trunk").equals(form.tree.base.getPromptText())),
                "the folder chosen last is the one listed");
        FxTestSupport.runOnFx(() -> assertEquals(List.of(""), form.tree.base.getItems()));
    }

    /** What the base's list draws for each row. FX thread. */
    private static List<String> shown(AdeWorktreeChoice tree) {
        ListView<String> list = new ListView<>(tree.base.getItems());
        List<String> out = new ArrayList<>();
        for (String item : tree.base.getItems()) {
            ListCell<String> cell = tree.base.getCellFactory().call(list);
            cell.updateListView(list);
            cell.updateIndex(tree.base.getItems().indexOf(item));
            out.add(cell.getText());
        }
        return out;
    }

    // --- V6
    // -----------------------------------------------------------------------------------------------------------

    @Test
    void theFallbackIsTheWindowsProjectThenTheIdesActiveOneThenTheOneUsedLast() {
        Path alpha = Path.of("/work/alpha").toAbsolutePath();
        Path beta = Path.of("/work/beta").toAbsolutePath();
        Path gamma = Path.of("/work/gamma").toAbsolutePath();
        List<AdeNewSessionDialog.Choice> choices = List.of(
                new AdeNewSessionDialog.Choice("alpha", alpha, true),
                new AdeNewSessionDialog.Choice("beta", beta, true),
                AdeNewSessionDialog.Choice.folder(gamma),
                AdeNewSessionDialog.Choice.none());
        assertEquals(
                "beta",
                AdeNewSessionDialog.Places.fallback(choices, list(null, beta, gamma))
                        .name());
        assertEquals(
                AdeNewSessionDialog.Choice.folder(gamma).name(),
                AdeNewSessionDialog.Places.fallback(choices, list(null, null, gamma))
                        .name(),
                "no active project: the one used last");
        assertEquals(
                "alpha",
                AdeNewSessionDialog.Places.fallback(choices, list(null, null, null))
                        .name());
        assertEquals(
                "alpha",
                AdeNewSessionDialog.Places.fallback(choices, list(Path.of("/elsewhere"), null, null))
                        .name(),
                "a folder the combo does not list is passed over");

        SessionRecord old = SessionRecord.create("claude", alpha.toString(), "a", 1L);
        SessionRecord newer =
                SessionRecord.create("claude", gamma.toString(), "b", 1L).withUpdatedAt(9L);
        SessionRecord none = SessionRecord.create("claude", "", "c", 1L).withUpdatedAt(99L);
        assertEquals(gamma, AdeNewSessionDialog.recentFolder(List.of(old, newer, none)));
        assertNull(AdeNewSessionDialog.recentFolder(List.of(none)));
    }

    private static List<@Nullable Path> list(@Nullable Path a, @Nullable Path b, @Nullable Path c) {
        return java.util.Arrays.asList(a, b, c);
    }

    @Test
    void withNothingSelectedTheDialogOpensOnTheIdesActiveProject() throws Exception {
        // Regression (ADE UI/UX review 2026-12-11, V6): an ADE window with no project of its own opened the dialog on
        // the first project of its list, not the one the IDE had active.
        FxWindowFixture f = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        });
        fx = f;
        FxTestSupport.runOnFx(() -> f.windowManager.openAde(null));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = f.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) f.ade().content());
        Path alphaRoot = Files.createDirectories(dir.resolve("alpha"));
        Path betaRoot = Files.createDirectories(dir.resolve("beta"));
        FxTestSupport.runOnFx(() -> {
            f.shared.projects().createOrGet("alpha", alphaRoot);
            f.shared.projects().createOrGet("beta", betaRoot);
            f.shared.saveProjectsQueued();
        });
        Await.until(
                () -> onFx(() -> sessions.places(null, false).choices().stream()
                                .filter(c -> c.is(alphaRoot) || c.is(betaRoot))
                                .count()
                        == 2),
                "both projects offered");
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Places before = sessions.places(null, false);
            AdeNewSessionDialog.Choice first = before.choices().stream()
                    .filter(c -> c.is(alphaRoot) || c.is(betaRoot))
                    .findFirst()
                    .orElseThrow();
            Path other = first.is(alphaRoot) ? betaRoot : alphaRoot; // never the first: the old choice
            Project active = f.shared.projects().find(other);
            f.shared
                    .projects()
                    .setActive(java.util.Objects.requireNonNull(active).id());
            AdeNewSessionDialog.Places places = sessions.places(null, false);
            assertTrue(
                    places.chosen().is(other),
                    "the IDE's active project: " + places.chosen().name());
            assertNotEquals(first, places.chosen());
        });
    }
}
