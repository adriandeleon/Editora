package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javafx.scene.Scene;
import javafx.scene.control.TreeItem;
import javafx.stage.Stage;

import com.editora.command.KeymapManager;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's Git pane (docs/ade-side-panes.md, "Git") on a real repository: it shows the branch, what is uncommitted and
 * the repository's sections, reads again when the agent's turn ends, opens what a row names, moves to the next chat's
 * folder, and holds no lease and no transcript listener while it is hidden.
 */
@Tag("fx")
@Tag("windows-fx")
class AdeGitPaneFxTest {

    @TempDir
    Path tmp;

    private final AdeFolderPanesFxTest.FakeHost host = new AdeFolderPanesFxTest.FakeHost();
    private final List<Stage> stages = new ArrayList<>();
    private GitTestRepo repo;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        tmp = tmp.toRealPath();
        repo = GitTestRepo.init(tmp);
        repo.write("a.txt", "one\n");
        repo.commitAll("first commit");
        repo.git("branch", "feature");
        repo.git("tag", "v1");
        repo.write("a.txt", "two\n");
        repo.git("add", "a.txt");
        repo.write("b.txt", "new\n");
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        host.registry.closeAll();
    }

    private AdePanes panes() {
        AdePanes panes = new AdePanes(new KeymapManager(), host);
        Stage stage = new Stage();
        stage.setScene(new Scene(panes.view(), 500, 700));
        stage.show();
        stages.add(stage);
        return panes;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** The titles of the tree's sections, as drawn. */
    private static List<String> sections(AdeGitPane pane) {
        List<String> out = new ArrayList<>();
        for (TreeItem<Object> section : pane.tree().getRoot().getChildren()) {
            out.add(((AdeGitInfo.Part) section.getValue()).title());
        }
        return out;
    }

    private static TreeItem<Object> row(AdeGitPane pane, AdeGitInfo.Section section, String title) {
        for (TreeItem<Object> s : pane.tree().getRoot().getChildren()) {
            if (((AdeGitInfo.Part) s.getValue()).section() == section) {
                for (TreeItem<Object> r : s.getChildren()) {
                    if (((AdeGitInfo.Row) r.getValue()).title().equals(title)) {
                        return r;
                    }
                }
            }
        }
        throw new AssertionError("no row " + title + " in " + section);
    }

    @Test
    void theGitPaneShowsTheRepositoryAndReadsItAgainWhenTheTurnEnds() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.show("git");
            p.follow(chat, repo.root);
            return p;
        });
        AdeGitPane pane = FxTestSupport.callOnFx(() -> assertInstanceOf(AdeGitPane.class, panes.pane("git")));
        Await.until(() -> onFx(() -> pane.info() != null), "the first reading is drawn");
        FxTestSupport.runOnFx(() -> {
            assertEquals("On branch main", pane.headText());
            assertEquals("Tracks no remote branch: not pushed yet", pane.upstreamText());
            assertEquals("Staged: 1 · Untracked: 1", pane.changesText());
            assertEquals("", pane.operationText());
            assertEquals(
                    List.of("Uncommitted (2)", "Recent Commits (1)", "Branches (2)", "Tags (1)"),
                    sections(pane),
                    "no remotes, stashes or second work tree: no section for them");
            assertTrue(host.registry.leaseCount(repo.root) > 0, "it reads through the folder's services");
            assertFalse(pane.busy().get(), "nothing under way once drawn");
        });

        // Enter on a file opens it in the IDE window on the folder; Open in IDE shows that window's Git Log.
        FxTestSupport.runOnFx(() -> {
            pane.tree().getSelectionModel().select(row(pane, AdeGitInfo.Section.CHANGES, "a.txt"));
            pane.openSelected();
            pane.openInIde();
            assertEquals(List.of("file repo a.txt:0", "tool repo gitLog"), host.opened);
            assertTrue(pane.copySelected(), "Copy copies the selected row's path");
        });

        // The agent commits from its shell; the end of its turn reads the repository again.
        repo.commitAll("second commit");
        int before = FxTestSupport.callOnFx(pane::reads);
        FxTestSupport.runOnFx(() -> chat.add(new TranscriptEvent.Busy(false)));
        Await.until(
                () -> onFx(() -> pane.info() != null && pane.info().commits().size() == 2), "the new commit shows");
        FxTestSupport.runOnFx(() -> {
            assertEquals("No uncommitted changes", pane.changesText());
            assertEquals("second commit", pane.info().commits().getFirst().subject());
            assertEquals(List.of("Recent Commits (2)", "Branches (2)", "Tags (1)"), sections(pane));
            assertTrue(pane.reads() > before, "the turn's end read the repository");
        });

        // Hidden, it lets go of the lease and the transcript: an ended turn reaches nothing.
        FxTestSupport.runOnFx(() -> {
            int views = chat.viewCount();
            panes.show(null); // the column hidden: no pane follows the chat
            assertFalse(pane.leased(), "no lease while hidden");
            assertEquals(0, host.registry.leaseCount(repo.root), "the folder's services are free");
            assertEquals(views - 1, chat.viewCount(), "the pane no longer listens to the transcript");
        });
    }

    @Test
    void theGitPaneMovesToTheNextChatsFolderAndSaysWhenItIsNoRepository() throws Exception {
        Path plain = Files.createDirectories(tmp.resolve("plain"));
        TranscriptModel first = new TranscriptModel();
        TranscriptModel second = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.show("git");
            p.follow(first, repo.root);
            return p;
        });
        AdeGitPane pane = FxTestSupport.callOnFx(() -> (AdeGitPane) panes.pane("git"));
        Await.until(() -> onFx(() -> pane.info() != null), "the repository is read");
        FxTestSupport.runOnFx(() -> panes.follow(second, plain));
        Await.until(
                () -> onFx(() -> pane.info() != null && pane.info().kind() == AdeGitInfo.Kind.NOT_A_REPO),
                "the next folder is read");
        FxTestSupport.runOnFx(() -> {
            assertEquals("This folder is not in a Git repository.", pane.headText());
            assertEquals(List.of(), sections(pane));
            assertEquals(0, host.registry.leaseCount(repo.root), "the old folder's lease was let go");
            assertEquals(0, first.viewCount(), "the old chat's transcript reaches the pane no more");
            assertEquals(1, second.viewCount(), "the new chat's does");
        });
    }

    @Test
    void theRefreshCommandAndAFileChangeReadTheRepositoryAgain() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.show("git");
            p.follow(chat, repo.root);
            return p;
        });
        AdeGitPane pane = FxTestSupport.callOnFx(() -> (AdeGitPane) panes.pane("git"));
        Await.until(() -> onFx(() -> pane.info() != null), "the repository is read");
        repo.git("checkout", "-q", "feature");
        FxTestSupport.runOnFx(pane::refresh);
        Await.until(() -> onFx(() -> "On branch feature".equals(pane.headText())), "Refresh reads the new branch");
        repo.git("stash", "push", "-q", "-u", "-m", "park it");
        FxTestSupport.runOnFx(pane::filesChanged);
        Await.until(
                () -> onFx(() -> sections(pane).contains("Stashes (1)")),
                "a change no transcript event tells of reads again");
        FxTestSupport.runOnFx(() -> {
            assertEquals("No uncommitted changes", pane.changesText());
            TreeItem<Object> stash = row(pane, AdeGitInfo.Section.STASHES, "park it");
            assertEquals("stash@{0} · on feature", ((AdeGitInfo.Row) stash.getValue()).detail());
        });
    }
}
