package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;

import com.editora.command.CommandRegistry;
import com.editora.github.Forge;
import com.editora.github.GlabCliTodosTest;
import com.editora.github.NotificationListParser.Notification;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A GitLab window's To-Do List (the Notifications segment), against a stand-in {@code glab}: a shell script in the
 * temp folder that answers the To-Do endpoints from files the test writes; nothing reaches the network.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GitLabTodosFxTest {

    /**
     * {@code glab api todos?…} answers {@code todos.json} (or fails with {@code fail.todos}); a POST answers
     * {@code {}} (or fails with {@code fail.post}); anything else {@code []}. Every call is logged.
     */
    private static final String FAKE_GLAB = """
            #!/bin/sh
            D="$(dirname "$0")"
            printf '%s\\n' "$*" >> "$D/glab.log"
            case "$1" in
              --version) echo "glab 1.134.0 (test stand-in)"; exit 0;;
              auth) cat "$D/auth.json"; exit 0;;
              api) ;;
              *) exit 0;;
            esac
            case "$*" in
              *"--method POST todos/"*)
                if [ -f "$D/fail.post" ]; then cat "$D/fail.post" >&2; exit 1; fi
                echo '{}';;
              *"todos?"*)
                if [ -f "$D/fail.todos" ]; then cat "$D/fail.todos" >&2; exit 1; fi
                cat "$D/todos.json";;
              *) echo '[]';;
            esac
            exit 0
            """;

    private Path base;
    private Path bin;
    private Path file;
    private AsyncTestScope async;
    private GitFeatureFx w;
    private GitHubCoordinator gitlab;
    private GitHubPanel panel;

    @BeforeAll
    void setUp() throws Exception {
        Assumptions.assumeFalse(GitTestRepo.windows(), "the glab stand-in is a POSIX shell script");
        FxTestSupport.bootToolkit();
        base = Files.createTempDirectory("editora-glab-todos").toRealPath();
        bin = Files.createDirectories(base.resolve("bin"));
        Files.writeString(bin.resolve("fakeglab"), FAKE_GLAB);
        Files.writeString(
                bin.resolve("auth.json"),
                "{\"hosts\":[{\"host\":\"gitlab.example.com\",\"state\":\"success\",\"user\":\"alice\","
                        + "\"token_source\":\"keyring\"}]}");

        GitTestRepo testRepo = GitTestRepo.init(base);
        file = testRepo.write("a.txt", "a1\n");
        testRepo.commitAll("first");
        testRepo.git("remote", "add", "origin", "https://gitlab.example.com/g/p.git");

        async = new AsyncTestScope();
        String command = "sh " + bin.resolve("fakeglab");
        FxWindowFixture fx = async.own(FxWindowFixture.create(Files.createDirectories(base.resolve("cfg")), shared -> {
            shared.getSettings().setGitSupport(true);
            shared.getSettings().setGitlabSupport(true);
            shared.getSettings().setGlabPath(command);
        }));
        w = GitFeatureFx.attach(fx);
        gitlab = FxTestSupport.field(fx.controller, "gitlab");
        w.open(file);
        OverlayTestKit.await(
                async,
                "glab to be detected",
                () -> gitlab.service().availability() != null
                        && gitlab.service().availability().ready());
        panel = FxTestSupport.callOnFx(fx.controller::gitlabPanel);
    }

    @AfterAll
    void tearDown() throws Exception {
        if (async != null) {
            async.close();
        }
        if (base != null) {
            try (var paths = Files.walk(base)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    @BeforeEach
    void reset() throws Exception {
        for (String name : List.of("glab.log", "fail.todos", "fail.post")) {
            Files.deleteIfExists(bin.resolve(name));
        }
        Files.writeString(bin.resolve("todos.json"), GlabCliTodosTest.FOUR);
        FxTestSupport.runOnFx(() -> OverlayTestKit.cancelPicker(w.scene()));
        w.open(file);
        w.clearStatus();
    }

    private List<String> calls(String prefix) throws Exception {
        Path log = bin.resolve("glab.log");
        if (!Files.exists(log)) {
            return List.of();
        }
        return Files.readAllLines(log).stream()
                .filter(line -> line.startsWith(prefix))
                .toList();
    }

    private void awaitMessage(String message) throws Exception {
        OverlayTestKit.await(async, "\"" + message + "\"", () -> message.equals(w.status()));
    }

    /** The GitLab window's panel on its To-Do List, fetched as the segment's own button fetches it. */
    private void showToDos() throws Exception {
        FxTestSupport.runOnFx(() -> {
            ToggleButton button = FxTestSupport.field(panel, "notificationsToggle");
            button.fire();
        });
        OverlayTestKit.await(
                async,
                "the to-do items to be listed",
                () -> panel.mode() == GitHubPanel.Mode.NOTIFICATIONS && panel.placeholderText() != null);
    }

    /** Leaves the panel on Merge Requests, so a later reload does not ask for To-Dos. */
    private void leave() throws Exception {
        FxTestSupport.runOnFx(() -> panel.select(GitHubPanel.Mode.PRS));
    }

    private Notification row(int i) throws Exception {
        return (Notification) FxTestSupport.callOnFx(() -> panel.rows().get(i));
    }

    /** The texts row {@code i} shows and its menu, built by the list's own cell factory. */
    @SuppressWarnings("unchecked")
    private List<List<String>> rendered(int i) throws Exception {
        ListView<Object> list = FxTestSupport.field(panel, "list");
        return FxTestSupport.callOnFx(() -> {
            ListCell<Object> cell = list.getCellFactory().call(list);
            cell.updateListView(list);
            cell.updateIndex(i);
            List<String> labels = new ArrayList<>();
            collect(cell.getGraphic(), labels);
            ContextMenu menu = cell.getContextMenu();
            List<String> items = new ArrayList<>();
            if (menu != null) {
                menu.getItems().stream().map(MenuItem::getText).forEach(items::add);
            }
            return List.of(labels, items);
        });
    }

    private static void collect(javafx.scene.Node node, List<String> out) {
        if (node instanceof Label l) {
            out.add(l.getText());
        }
        if (node instanceof javafx.scene.Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, out));
        }
    }

    @Test
    void theToDoListShowsTheProjectsToDosAndAMergeRequestOpensItsReview() throws Exception {
        try {
            showToDos();
            assertEquals(4, FxTestSupport.callOnFx(() -> panel.rows().size()));
            assertEquals(List.of("api todos?project_id=:id&state=pending&per_page=50&page=1"), calls("api todos"));
            ToggleButton segment = FxTestSupport.field(panel, "notificationsToggle");
            assertEquals(tr("gitlab.notifications.panel.segment"), FxTestSupport.callOnFx(segment::getText));

            List<List<String>> mr = rendered(0);
            assertTrue(mr.get(0).contains(tr("notifications.type.MergeRequest")), mr.toString());
            assertTrue(mr.get(0).contains("Add the thing"), mr.toString());
            assertTrue(
                    mr.get(0).stream().anyMatch(t -> t.startsWith(tr("notifications.reason.review_requested"))),
                    mr.toString());
            assertEquals(tr("gitlab.notifications.menu.markRead"), mr.get(1).get(0), "Mark as Done, first");
            List<List<String>> design = rendered(3);
            assertTrue(design.get(0).contains(tr("notifications.type.Design")), design.toString());
            assertTrue(
                    design.get(0).stream().anyMatch(t -> t.startsWith(tr("notifications.reason.directly_addressed"))),
                    design.toString());
            assertEquals(2, rendered(1).get(1).size(), "a done one has nothing to mark");

            // Enter on a merge request's To-Do opens its review as its Merge Requests row does, and marks it done.
            FxTestSupport.runOnFx(() -> {
                panel.selectRow(0);
                panel.activate();
            });
            awaitMessage(Forge.GITLAB.tr("status.github.prDiffEmpty", 7));
            assertTrue(
                    calls("api").stream().anyMatch(c -> c.contains("merge_requests/7/diffs")),
                    calls("api").toString());
            OverlayTestKit.await(async, "the row to be shown done", () -> !row(0).unread());
            assertEquals(List.of("api --method POST todos/101/mark_as_done"), calls("api --method POST"));
        } finally {
            leave();
        }
    }

    @Test
    void markAsDoneAndMarkAllActOnThisProjectsToDosOnly() throws Exception {
        try {
            showToDos();
            FxTestSupport.runOnFx(() -> panel.selectRow(2));
            FxTestSupport.runOnFx(() -> panel.perform(GitHubPanel.RowAction.MARK_READ));
            awaitMessage(tr("gitlab.status.notifications.markedRead"));
            assertEquals(List.of("api --method POST todos/103/mark_as_done"), calls("api --method POST"));
            assertFalse(row(2).unread());
            assertEquals(
                    GitHubPanel.RowAnswer.ALREADY_READ,
                    FxTestSupport.callOnFx(() -> panel.rowAnswer(GitHubPanel.RowAction.MARK_READ, true)));

            Files.deleteIfExists(bin.resolve("glab.log"));
            FxTestSupport.runOnFx(gitlab::markAllNotificationsRead);
            awaitMessage(tr("gitlab.status.notifications.allRead"));
            List<String> posts = calls("api --method POST");
            assertTrue(
                    posts.containsAll(List.of(
                            "api --method POST todos/101/mark_as_done",
                            "api --method POST todos/103/mark_as_done",
                            "api --method POST todos/104/mark_as_done")),
                    posts.toString());
            assertEquals(3, posts.size(), "the done one is not marked again: " + posts);
            assertFalse(posts.contains("api --method POST todos/mark_as_done"), "never every project's");
            assertTrue(calls("api todos?").contains("api todos?project_id=:id&state=pending&per_page=100&page=1"));
            OverlayTestKit.await(
                    async,
                    "the list to be fetched again",
                    () -> calls("api todos?project_id=:id&state=pending&per_page=50")
                                            .size()
                                    == 1
                            && panel.placeholderText() != null
                            && panel.rows().size() == 4);
        } finally {
            leave();
        }
    }

    @Test
    void aTokenWithoutTheScopeIsToldToSignInAgainAndAnEmptyListSaysSo() throws Exception {
        try {
            Files.writeString(bin.resolve("fail.todos"), "glab: 403 Forbidden: insufficient_scope\n");
            showToDos();
            String scope = tr("gitlab.notifications.scopeNeeded", "glab auth login");
            assertEquals(scope, FxTestSupport.callOnFx(panel::placeholderText));

            Files.delete(bin.resolve("fail.todos"));
            Files.writeString(bin.resolve("todos.json"), "[]");
            showToDos();
            assertEquals(tr("gitlab.notifications.panel.noUnread"), FxTestSupport.callOnFx(panel::placeholderText));

            Files.writeString(bin.resolve("todos.json"), GlabCliTodosTest.FOUR);
            Files.writeString(bin.resolve("fail.post"), "glab: 500 Internal Server Error\n");
            AtomicReference<OverlayTestKit.Shown> error = new AtomicReference<>();
            String header = tr("gitlab.status.notifications.markAllFailed");
            CountDownLatch shown = OverlayTestKit.answerDialog(
                    async, pane -> header.equals(pane.getHeaderText()), ButtonBar.ButtonData.OK_DONE, error);
            FxTestSupport.runOnFx(gitlab::markAllNotificationsRead);
            async.await(shown, "the error dialog");
            assertTrue(error.get().content().contains("500"), error.get().content());
        } finally {
            leave();
        }
    }

    @Test
    void theCommandsAreRegisteredWithGitLabTitles() throws Exception {
        CommandRegistry registry = FxTestSupport.field(w.fx.controller, "registry");
        for (String id : List.of("showNotifications", "markNotificationRead", "markAllNotificationsRead")) {
            assertTrue(registry.get("gitlab." + id).isPresent(), "gitlab." + id);
            assertTrue(tr("command.gitlab." + id).startsWith("GitLab: "), tr("command.gitlab." + id));
        }
    }
}
