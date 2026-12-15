package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AgentSessionHistory;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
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
 * The agent chat end to end, against {@link FakeAcpAgent} — a child JVM that speaks the protocol and never
 * reaches a model: starting a session on the first prompt, what a turn shows, stopping and failing, the
 * model/mode/agent/resume pickers, the pop-out window, and the file requests an agent makes during a turn.
 */
@Tag("fx")
@Tag("windows-fx")
class AgentCoordinatorSessionFxTest {

    private static final long WAIT_SECONDS = 30;

    /** What the transcript listener reports when the agent's reply starts to arrive. */
    private static final String STREAMING = "\u0000streaming";

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    // ---- the Chats column -------------------------------------------------------------------------------

    @Test
    void theChatsColumnListsThisProjectsChatsAndRenamesAndDeletesThem(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Path config = Files.createDirectories(root.resolve("config"));
            Path saved = Files.createDirectories(config.resolve(com.editora.harness.EditoraAgent.CHATS_FOLDER));
            Files.writeString(saved.resolve("e1.json"), "{}");
            rig.host.configDir = config;
            FxTestSupport.runOnFx(() -> rig.ops.history.setAll(
                    new AgentSessionHistory.Entry("c1", root.toString(), "Fix the parser", 100, "claude"),
                    new AgentSessionHistory.Entry("e1", root.toString(), "Add a cache", 200, "editora"),
                    new AgentSessionHistory.Entry("x", "/elsewhere", "Other project", 300, "claude")));
            FxTestSupport.runOnFx(() -> {
                AgentSessionsSidebar chats = rig.panel.chats();
                assertEquals(List.of("e1", "c1"), ids(chats.shown()), "this project's, newest first");
                chats.search().setText("PARSER");
                assertEquals(List.of("c1"), ids(chats.shown()));
                chats.search().setText("");

                rig.host.promptAnswer = "  A cache for lookups  ";
                chats.list().getSelectionModel().select(0);
                chats.list().fireEvent(key(javafx.scene.input.KeyCode.F2));
                assertEquals("A cache for lookups", chats.shown().get(0).label());

                chats.list().getSelectionModel().select(0);
                chats.list().fireEvent(key(javafx.scene.input.KeyCode.DELETE));
                Button ok = (Button) rig.overlayRoot.lookupAll(".button").stream()
                        .filter(n -> n instanceof Button b
                                && tr("agent.chats.deleteOk").equals(b.getText()))
                        .findFirst()
                        .orElseThrow();
                ok.fire();
                assertEquals(List.of("c1"), ids(chats.shown()));
            });
            com.editora.testkit.Await.until(
                    () -> !Files.exists(saved.resolve("e1.json")), "the Editora Agent chat's saved copy deleted");
        }
    }

    @Test
    void deletingAClaudeCodeCliChatDeletesTheCopyOfItsTranscript(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Path config = Files.createDirectories(root.resolve("config"));
            Path kept = Files.createDirectories(config.resolve(com.editora.claudecli.ClaudeTranscript.FOLDER));
            Files.writeString(kept.resolve("cli-1.jsonl"), "{}\n");
            Files.writeString(kept.resolve("cli-2.jsonl"), "{}\n");
            rig.host.configDir = config;
            FxTestSupport.runOnFx(() -> rig.ops.history.setAll(
                    new AgentSessionHistory.Entry("cli-1", root.toString(), "Tidy the build", 100, "claude-cli"),
                    new AgentSessionHistory.Entry("cli-2", root.toString(), "Keep this one", 50, "claude-cli")));
            FxTestSupport.runOnFx(() -> {
                AgentSessionsSidebar chats = rig.panel.chats();
                assertEquals(List.of("cli-1", "cli-2"), ids(chats.shown()));
                chats.list().getSelectionModel().select(0);
                chats.list().fireEvent(key(javafx.scene.input.KeyCode.DELETE));
                Button ok = (Button) rig.overlayRoot.lookupAll(".button").stream()
                        .filter(n -> n instanceof Button b
                                && tr("agent.chats.deleteOk").equals(b.getText()))
                        .findFirst()
                        .orElseThrow();
                ok.fire();
                assertEquals(List.of("cli-2"), ids(chats.shown()));
            });
            com.editora.testkit.Await.until(
                    () -> !Files.exists(kept.resolve("cli-1.jsonl")), "the deleted chat's transcript copy deleted");
            assertTrue(Files.exists(kept.resolve("cli-2.jsonl")), "the other chat's is kept");
        }
    }

    @Test
    void aWorktreeChatIsListedWithItsBranchAndStateAndIsOpenedMergedAndRemovedThere(@TempDir Path dir)
            throws Exception {
        Path root = Files.createDirectories(dir.resolve("shop"));
        Path tree = Files.createDirectories(dir.resolve("shop-agent-add-a-cache"));
        try (Rig rig = new Rig(root, "ok")) {
            rig.ops.trees = List.of(
                    new com.editora.git.GitWorktrees.Worktree(
                            root.toString(), "h", "main", true, false, false, false, false),
                    new com.editora.git.GitWorktrees.Worktree(
                            tree.toString(), "h", "agent/add-a-cache", false, false, false, false, false));
            FxTestSupport.runOnFx(() -> rig.ops.history.setAll(
                    new AgentSessionHistory.Entry("w1", tree.toString(), "Add a cache", 200, "editora"),
                    new AgentSessionHistory.Entry("c1", root.toString(), "Fix the parser", 100, "claude")));
            FxTestSupport.runOnFx(() -> {
                AgentSessionsSidebar chats = rig.panel.chats();
                assertEquals(List.of("w1", "c1"), ids(chats.shown()), "its worktree's chat is listed here too");
                AgentActivity.set(tree, AgentActivity.State.WORKING); // the chat runs in its own window
                java.util.function.Function<AgentSessionHistory.Entry, String> rowText =
                        FxTestSupport.field(chats, "detail");
                String detail = rowText.apply(chats.shown().get(0));
                assertTrue(detail.startsWith("⎇ agent/add-a-cache · " + tr("agent.chats.working")), detail);

                chats.list().getSelectionModel().select(0);
                chats.list().fireEvent(key(javafx.scene.input.KeyCode.ENTER));
                assertEquals(List.of("open shop-agent-add-a-cache"), rig.ops.worktreeCalls, "opened in its window");

                rig.coordinator.panel(); // the row's menu: merge refused while it works, then done
                AgentSessionsSidebar.Actions actions = FxTestSupport.field(chats, "actions");
                assertTrue(actions.inWorktree(chats.shown().get(0)), "the worktree chat can be merged");
                assertFalse(actions.inWorktree(chats.shown().get(1)), "this folder's own chat cannot");
                assertEquals(
                        tr("agent.chats.merge", "main"),
                        actions.mergeLabel(chats.shown().get(0)));
                actions.merge(chats.shown().get(0));
                assertEquals(tr("status.agent.worktreeBusy", "agent/add-a-cache"), rig.host.lastStatus());
                AgentActivity.set(tree, null);
                // Unsaved edits in the worktree's window would be left out of the commit: refused, said why.
                rig.ops.unsavedIn.put(tree, 3);
                actions.merge(chats.shown().get(0));
                assertEquals(tr("status.agent.mergeUnsaved", "agent/add-a-cache", "3"), rig.host.lastStatus());
                assertEquals(1, rig.ops.worktreeCalls.size(), "not merged");
                rig.ops.unsavedIn.clear();
                actions.merge(chats.shown().get(0));
                assertEquals(1, rig.ops.worktreeCalls.size(), "asked first");
                Button merge = (Button) rig.overlayRoot.lookupAll(".button").stream()
                        .filter(n ->
                                n instanceof Button b && tr("agent.merge.ok").equals(b.getText()))
                        .findFirst()
                        .orElseThrow();
                merge.fire();
                actions.removeWorktree(chats.shown().get(0));
                assertEquals(
                        List.of(
                                "open shop-agent-add-a-cache",
                                "merge agent/add-a-cache: Add a cache",
                                "remove agent/add-a-cache"),
                        rig.ops.worktreeCalls);

                // A new one: the task names its branch and folder, beside the repository.
                rig.host.promptAnswer = "Fix the parser's NPE";
                rig.coordinator.newChatInWorktree();
                assertEquals(
                        "start agent/fix-the-parser-s-npe shop-agent-fix-the-parser-s-npe: Fix the parser's NPE",
                        rig.ops.worktreeCalls.get(3));

                // Remove Worktree keeps the branch: a new chat of the same name takes the next free one.
                rig.ops.localBranches = java.util.Set.of("main", "agent/fix-the-parser-s-npe");
                rig.coordinator.newChatInWorktree();
                assertEquals(
                        "start agent/fix-the-parser-s-npe-2 shop-agent-fix-the-parser-s-npe-2: Fix the parser's NPE",
                        rig.ops.worktreeCalls.get(4));
            });
        }
    }

    /**
     * Agent: Move Chat to Worktree (docs/harness-ui-comparison-2026-12-06.md, item 6): the open Editora Agent chat
     * moves to a new worktree named for it, its history entry follows, and this window starts afresh. What cannot
     * move is said, not tried.
     */
    @Test
    void theOpenChatMovesToAWorktreeOfItsOwnAndThisWindowStartsAfresh(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("shop"));
        try (com.editora.harness.FakeModelServer model = new com.editora.harness.FakeModelServer();
                Rig rig = new Rig(root, "ok")) {
            FxTestSupport.runOnFx(rig.coordinator::moveChatToWorktree);
            assertEquals(tr("status.agent.moveNoChat"), rig.host.lastStatus(), "nothing to move yet");

            rig.prompt("Add a cache #echo"); // an external agent cannot reopen its chat elsewhere
            FxTestSupport.runOnFx(rig.coordinator::moveChatToWorktree);
            assertEquals(tr("status.agent.moveOnlyEditora", "Claude Code"), rig.host.lastStatus());
        }
        try (com.editora.harness.FakeModelServer model = new com.editora.harness.FakeModelServer();
                Rig rig = new Rig(root, "ok")) {
            model.reply(com.editora.harness.FakeModelServer.Reply.sse(
                    com.editora.harness.FakeModelServer.answer("A cache it is.", 10, 2)));
            rig.host.settings.setAgentClient("editora");
            rig.host.settings.setAgentEndpoint(model.endpoint());
            rig.host.settings.setAgentApiKey("sk-FAKE");
            rig.prompt("Add a cache");
            String sid = rig.ops.remembered.get(0).sessionId();

            rig.ops.unsaved = 2;
            FxTestSupport.runOnFx(rig.coordinator::moveChatToWorktree);
            assertEquals(tr("status.agent.moveUnsaved", "2"), rig.host.lastStatus(), "only what is on disk moves");
            rig.ops.unsaved = 0;
            rig.ops.branch = "agent/other";
            FxTestSupport.runOnFx(rig.coordinator::moveChatToWorktree);
            assertEquals(tr("status.agent.moveAlready", "agent/other"), rig.host.lastStatus());
            rig.ops.branch = "main";

            FxTestSupport.runOnFx(() -> {
                rig.coordinator.moveChatToWorktree();
                assertEquals(List.of(), rig.ops.worktreeCalls, "asked first");
                Button ok = (Button) rig.overlayRoot.lookupAll(".button").stream()
                        .filter(n ->
                                n instanceof Button b && tr("agent.move.ok").equals(b.getText()))
                        .findFirst()
                        .orElseThrow();
                ok.fire();
            });
            assertEquals(List.of("move agent/add-a-cache shop-agent-add-a-cache"), rig.ops.worktreeCalls);
            Remembered last = rig.ops.remembered.get(rig.ops.remembered.size() - 1);
            assertEquals(sid, last.sessionId(), "the same chat");
            assertEquals(dir.resolve("shop-agent-add-a-cache").toString(), last.cwd(), "now in the worktree");
            assertEquals("editora", last.agentId());
            assertEquals(tr("status.agent.moved", "Add a cache", "agent/add-a-cache"), rig.host.lastStatus());
            assertEquals(List.of(), rig.transcript(), "this window starts a new chat");
            assertEquals("", FxTestSupport.callOnFx(rig.panel::sessionTitle));
        }
    }

    /**
     * Agent: Next Chat / Previous Chat (docs/harness-ui-comparison-2026-12-06.md, item 3) walk the Chats list. A
     * worktree chat opens in its own window, so this window's open chat stays: the next step goes on from the row it
     * opened, not back to the same one.
     */
    @Test
    void nextAndPreviousChatWalkTheChatsListThroughWorktreeChats(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("shop"));
        Path one = Files.createDirectories(dir.resolve("shop-agent-one"));
        Path two = Files.createDirectories(dir.resolve("shop-agent-two"));
        try (Rig rig = new Rig(root, "ok")) {
            rig.ops.trees = List.of(
                    new com.editora.git.GitWorktrees.Worktree(
                            root.toString(), "h", "main", true, false, false, false, false),
                    new com.editora.git.GitWorktrees.Worktree(
                            one.toString(), "h", "agent/one", false, false, false, false, false),
                    new com.editora.git.GitWorktrees.Worktree(
                            two.toString(), "h", "agent/two", false, false, false, false, false));
            FxTestSupport.runOnFx(() -> rig.ops.history.setAll(
                    new AgentSessionHistory.Entry("w1", one.toString(), "One", 200, "editora"),
                    new AgentSessionHistory.Entry("w2", two.toString(), "Two", 100, "editora")));
            FxTestSupport.runOnFx(() -> {
                rig.coordinator.stepChat(1);
                rig.coordinator.stepChat(1);
                assertEquals(List.of("open shop-agent-one", "open shop-agent-two"), rig.ops.worktreeCalls);
                rig.coordinator.stepChat(1);
                assertEquals(tr("status.agent.noNextChat"), rig.host.lastStatus(), "the oldest is the last");
                rig.coordinator.stepChat(-1);
                assertEquals("open shop-agent-one", rig.ops.worktreeCalls.get(2));
                rig.coordinator.stepChat(-1);
                assertEquals(tr("status.agent.noPreviousChat"), rig.host.lastStatus());
                assertEquals(3, rig.ops.worktreeCalls.size());
            });
        }
    }

    private static List<String> ids(List<AgentSessionHistory.Entry> entries) {
        return entries.stream().map(AgentSessionHistory.Entry::sessionId).toList();
    }

    private static javafx.scene.input.KeyEvent key(javafx.scene.input.KeyCode code) {
        return new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    // ---- a prompt turn ----------------------------------------------------------------------------------

    @Test
    void theFirstPromptStartsASessionAndShowsWhatTheAgentSends(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("say hi #stream");

            List<String> lines = rig.transcript();
            assertEquals("❯ say hi #stream", lines.get(0));
            assertEquals("Hello, world.", lines.get(1).strip(), "neighbouring chunks are one message");
            assertTrue(lines.get(2).startsWith("▸" + tr("agent.thoughtFor", "")), "a closed thought: " + lines.get(2));
            assertEquals("⚙ ls -la", lines.get(3), "a call with no id is a plain line");
            assertEquals("⚙ ✗ " + tr("agent.toolFailed"), lines.get(4), "only a failed tool update adds a line");
            assertEquals("Done.", lines.get(5).strip());
            assertEquals(6, lines.size(), "unknown updates are not shown: " + lines);

            assertEquals(List.of("☑ Read the file", "◐ Change it", "☐ Run the tests"), rig.plan());
            assertEquals(tr("agent.clientLabel", "Claude Code"), rig.label("agentLabel"));
            assertEquals(tr("agent.modelLabel", "Model One"), rig.label("modelLabel"));
            assertEquals(tr("agent.modeLabel", "Code"), rig.label("modeLabel"), "the agent changed mode mid-turn");
            assertEquals(tr("agent.idle"), rig.label("status"));

            Remembered r = rig.ops.remembered.get(0);
            assertEquals("sess-1", r.sessionId());
            assertEquals(root.toString(), r.cwd());
            assertEquals("say hi #stream", r.label());
            assertEquals("claude", r.agentId());
        }
    }

    /** The Editora Agent through the real coordinator and panel: in-process, its answer streamed, its cost shown. */
    @Test
    void theEditoraAgentAnswersInThePanelAndShowsWhatTheChatCost(@TempDir Path root) throws Exception {
        try (com.editora.harness.FakeModelServer model = new com.editora.harness.FakeModelServer();
                Rig rig = new Rig(root, "ok")) {
            model.reply(com.editora.harness.FakeModelServer.Reply.sse(
                    com.editora.harness.FakeModelServer.answer("Hello from DeepSeek.", 2_000, 10)));
            rig.host.settings.setAgentClient("editora");
            rig.host.settings.setAgentEndpoint(model.endpoint());
            rig.host.settings.setAgentApiKey("sk-FAKE");

            rig.prompt("Hi");

            assertEquals(
                    List.of("❯ Hi", "Hello from DeepSeek."),
                    rig.transcript().stream().map(String::strip).toList());
            assertEquals(tr("agent.clientLabel", "Editora Agent"), rig.label("agentLabel"));
            assertEquals(tr("agent.modelLabel", "DeepSeek Chat"), rig.label("modelLabel"));
            String usage = FxTestSupport.callOnFx(rig.panel::usageText);
            assertTrue(usage.startsWith("$0.0006 · "), usage);
            assertTrue(rig.agents().isEmpty(), "no process: the agent runs inside the editor");
            assertEquals("Bearer sk-FAKE", model.authorizations.get(0));
        }
    }

    /** An Editora Agent edit goes through the coordinator's own write path: the file changes, the row says so. */
    @Test
    void theEditoraAgentsEditGoesThroughTheCoordinatorsWritePath(@TempDir Path root) throws Exception {
        Path file = Files.writeString(root.resolve("a.txt"), "old text\n");
        try (com.editora.harness.FakeModelServer model = new com.editora.harness.FakeModelServer();
                Rig rig = new Rig(root, "ok")) {
            model.reply(com.editora.harness.FakeModelServer.Reply.sse(com.editora.harness.FakeModelServer.toolCall(
                            "c1", "edit_file", "{\"path\":\"a.txt\",\"old_text\":\"old\",\"new_text\":\"new\"}")))
                    .reply(com.editora.harness.FakeModelServer.Reply.sse(
                            com.editora.harness.FakeModelServer.answer("Changed it.", 10, 2)));
            rig.host.settings.setAgentClient("editora");
            rig.host.settings.setAgentEndpoint(model.endpoint());
            rig.host.settings.setAgentApiKey("sk-FAKE");

            rig.prompt("Change old to new");

            assertEquals("new text\n", Files.readString(file));
            String tool = model.requests
                    .get(1)
                    .path("messages")
                    .get(3)
                    .path("content")
                    .asText();
            assertTrue(tool.startsWith("Edited a.txt: 1 replacement."), tool);
        }
    }

    @Test
    void laterPromptsReuseTheSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("one #echo");
            rig.prompt("two #nostop");
            assertEquals(2, rig.ops.remembered.size());
            assertEquals("sess-1", rig.ops.remembered.get(1).sessionId());
            assertEquals("two #nostop", rig.ops.remembered.get(1).label());
            assertEquals(
                    List.of("❯ one #echo", "PROMPT[[one #echo]]", "❯ two #nostop"),
                    rig.transcript().stream().map(String::strip).toList());
        }
    }

    @Test
    void theActiveBufferIsSentAsContextButNotMergedIntoTheEchoedPrompt(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Path file = Files.createDirectories(root.resolve("src")).resolve("a.txt");
            rig.host.active = rig.buffer(file, "one\ntwo\nthree\n");
            FxTestSupport.runOnFx(() -> rig.host.active.getArea().selectRange(2, 0, 2, 5));

            rig.prompt("explain #echo");

            String header = tr("agent.context.header", Path.of("src", "a.txt").toString(), 3)
                    + tr("agent.context.selected", "three");
            List<String> lines = rig.transcript();
            assertEquals("❯ explain #echo", lines.get(0));
            assertEquals(header, lines.get(1));
            assertEquals("PROMPT[[" + header + "⏎⏎explain #echo]]", lines.get(2).strip());

            // Turned off, nothing is prefixed.
            rig.host.settings.setAgentIncludeContext(false);
            rig.prompt("again #echo");
            assertEquals("PROMPT[[again #echo]]", rig.transcript().get(4).strip());
        }
    }

    @Test
    void aBufferOutsideTheSessionFolderIsNamedByItsFullPathAndAnUnsavedOneByItsTitle(
            @TempDir Path root, @TempDir Path elsewhere) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Path outside = elsewhere.resolve("other.txt");
            rig.host.active = rig.buffer(outside, "x");
            rig.prompt("#echo");
            assertEquals(
                    tr("agent.context.header", outside.toString(), 1),
                    rig.transcript().get(1));

            EditorBuffer untitled = rig.buffer(null, "draft");
            String title = FxTestSupport.callOnFx(untitled::getTitle);
            rig.host.active = untitled;
            rig.prompt("#echo");
            assertEquals(tr("agent.context.header", title, 1), rig.transcript().get(4));

            // A remote buffer has a path, but not one the agent could resolve.
            EditorBuffer remote = rig.buffer(root.resolve("r.txt"), "r");
            String remoteTitle = FxTestSupport.callOnFx(remote::getTitle);
            rig.host.active = remote;
            rig.host.local = false;
            rig.prompt("#echo");
            assertEquals(
                    tr("agent.context.header", remoteTitle, 1), rig.transcript().get(7));
        }
    }

    /**
     * MCP review 2026-11-29, finding 27: with no project and no file, the agent started in the home folder, and its
     * file requests were confined to all of it ({@code ~/.ssh}, {@code ~/.bashrc}). It starts in a private, empty
     * folder of its own instead, which goes with the session. With a file, it starts in the file's folder.
     */
    @Test
    void withoutAProjectTheSessionRunsInTheActiveFilesFolderElseAPrivateEmptyFolder(
            @TempDir Path dir, @TempDir Path outside) throws Exception {
        try (Rig rig = new Rig(null, "ok")) {
            rig.prompt("#nostop");
            Path folder = Path.of(rig.ops.remembered.get(0).cwd());
            assertTrue(AgentCoordinator.isPrivateFolder(folder), "not the home folder: " + folder);
            assertTrue(Files.isDirectory(folder));
            try (var entries = Files.list(folder)) {
                assertEquals(0, entries.count(), "an empty folder");
            }
            if (folder.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                assertEquals(
                        java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"),
                        Files.getPosixFilePermissions(folder),
                        "only you may open it");
            }
            Path secret = Files.writeString(outside.resolve("secret.txt"), "not for the agent");
            rig.prompt("#read " + secret);
            assertTrue(rig.lastLine().strip().startsWith("REFUSED["), "confined to its folder: " + rig.lastLine());

            FxTestSupport.runOnFx(rig.coordinator::newSession);
            Await.until(() -> !Files.exists(folder), "the private folder is deleted with its session");
        }
        try (Rig rig = new Rig(null, "ok")) {
            rig.host.active = rig.buffer(dir.resolve("f.txt"), "x");
            rig.prompt("#nostop");
            assertEquals(
                    dir.toAbsolutePath().toString(), rig.ops.remembered.get(0).cwd());
        }
    }

    /**
     * MCP review 2026-11-29, finding 26: after the window's project changed, the session went on in the old project
     * (its folder and file confinement) while its context was named against the new one. The change ends it, and the
     * next prompt starts one in the new project, after asking about that folder.
     */
    @Test
    void anotherProjectEndsTheSessionAndTheNextPromptStartsOneThere(@TempDir Path a, @TempDir Path b) throws Exception {
        try (Rig rig = new Rig(a, "ok")) {
            rig.prompt("one #nostop");
            assertFalse(rig.agents().isEmpty(), "the agent runs");

            rig.ops.root = b; // Projects switched off and on in Settings, say
            FxTestSupport.runOnFx(rig.coordinator::applySupport);
            Await.until(() -> rig.agents().isEmpty(), "the old project's agent is stopped");
            assertEquals(tr("status.agent.projectChanged"), rig.host.lastStatus());
            assertEquals(tr("status.agent.projectChanged"), rig.lastLine(), "the panel says so too");

            rig.prompt("two #nostop");
            assertEquals(b.toString(), rig.ops.remembered.get(1).cwd(), "a new session in the new project");
            assertEquals(List.of(a, b), rig.ops.trustAsked, "its folder was asked about");

            rig.ops.root = a; // seen at the next prompt even without a settings apply
            rig.prompt("three #nostop");
            assertEquals(a.toString(), rig.ops.remembered.get(2).cwd());
            assertEquals(List.of(a, b, a), rig.ops.trustAsked);
        }
    }

    @Test
    void stoppingATurnCancelsItAndKeepsTheSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            FxTestSupport.runOnFx(rig.coordinator::stopTurn); // nothing is running: nothing happens
            assertEquals(List.of(), rig.transcript());

            rig.send("long job #hang");
            rig.awaitReplyStarted(); // the agent has the prompt, so a cancel now is for this turn
            assertEquals(tr("agent.running"), rig.label("status"));
            FxTestSupport.runOnFx(rig.coordinator::stopTurn);
            rig.awaitIdle();

            List<String> lines = rig.transcript();
            assertEquals(tr("agent.turnCancelled"), lines.get(lines.size() - 1));
            assertEquals("working", lines.get(1).strip());
            TextArea input = FxTestSupport.field(rig.panel, "input");
            assertEquals("long job #hang", FxTestSupport.callOnFx(input::getText), "the stopped prompt is back");
            FxTestSupport.runOnFx(input::clear);

            rig.prompt("still there #echo");
            assertEquals("sess-1", rig.ops.remembered.get(1).sessionId());
        }
    }

    @Test
    void thePromptFieldSendsOnEnterAndTheSendButtonBecomesStopWhileATurnRuns(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            TextArea input = FxTestSupport.field(rig.panel, "input");
            Button send = FxTestSupport.field(rig.panel, "sendButton");

            // Nothing typed, or Shift+Enter (a new line): nothing is sent.
            FxTestSupport.runOnFx(() -> {
                rig.key(input, KeyCode.ENTER, false);
                input.setText("  \n ");
                rig.key(input, KeyCode.ENTER, false);
                input.setText("typed #echo");
                rig.key(input, KeyCode.ENTER, true);
                rig.key(input, KeyCode.ESCAPE, false); // idle: Esc is not "stop"
            });
            assertEquals(List.of(), rig.transcript());
            assertEquals("typed #echo", FxTestSupport.callOnFx(input::getText));

            rig.idle.clear();
            FxTestSupport.runOnFx(() -> rig.key(input, KeyCode.ENTER, false));
            rig.awaitIdle();
            assertEquals("", FxTestSupport.callOnFx(input::getText), "the field is cleared once sent");
            assertEquals("PROMPT[[typed #echo]]", rig.lastLine().strip());

            // While a turn runs the same button stops it, and so does Esc in the field.
            assertEquals(tr("agent.send"), FxTestSupport.callOnFx(send::getText));
            rig.lines.clear();
            FxTestSupport.runOnFx(() -> {
                input.setText("#hang one");
                send.fire();
            });
            rig.awaitReplyStarted();
            assertEquals(tr("agent.stop"), FxTestSupport.callOnFx(send::getText));
            // Enter during a turn queues the prompt; it is sent when the turn ends.
            FxTestSupport.runOnFx(() -> {
                input.setText("queued #echo");
                rig.key(input, KeyCode.ENTER, false);
            });
            assertEquals("", FxTestSupport.callOnFx(input::getText));
            assertEquals(
                    "queued #echo",
                    FxTestSupport.callOnFx(() -> rig.panel.queued().text()));
            rig.idle.clear();
            FxTestSupport.runOnFx(send::fire);
            rig.awaitIdle(); // the stopped turn
            rig.awaitIdle(); // the queued one, sent as the first ended
            List<String> all = rig.transcript();
            assertTrue(all.contains(tr("agent.turnCancelled")), all.toString());
            assertEquals("PROMPT[[queued #echo]]", rig.lastLine().strip());
            assertEquals(tr("agent.send"), FxTestSupport.callOnFx(send::getText));

            rig.lines.clear();
            FxTestSupport.runOnFx(() -> {
                input.setText("#hang two");
                send.fire();
            });
            rig.awaitReplyStarted();
            rig.idle.clear();
            FxTestSupport.runOnFx(() -> rig.key(input, KeyCode.ESCAPE, false));
            rig.awaitIdle();
            assertEquals(tr("agent.turnCancelled"), rig.lastLine());
            assertEquals(
                    4,
                    rig.transcript().stream().filter(l -> l.startsWith("❯ ")).count(),
                    "the busy Enter's prompt was sent once, after the turn it waited for");
        }
    }

    @Test
    void aTurnTheAgentRefusesIsShownAndReported(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("#fail");
            assertEquals("✗ model overloaded", rig.lastLine());
            assertEquals(tr("status.agent.failed", "model overloaded"), rig.host.lastStatus());

            rig.prompt("#fail-bare");
            assertEquals("✗ agent error", rig.lastLine(), "an error without a message still says something");
        }
    }

    @Test
    void anAgentThatDiesMidTurnIsReportedAndTheNextPromptStartsAnother(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.send("#die");
            String exited = rig.awaitLine(line -> line.startsWith("(agent exited"));
            assertNotNull(exited);
            assertTrue(
                    rig.transcript().contains("✗ Agent process exited"),
                    rig.transcript().toString());
            assertEquals(tr("agent.idle"), rig.label("status"));

            rig.prompt("back #echo");
            assertEquals("PROMPT[[back #echo]]", rig.lastLine().strip());
            assertEquals(2, rig.ops.remembered.size());
        }
    }

    // ---- sessions that do not start ---------------------------------------------------------------------

    @Test
    void aCommandThatCannotBeStartedIsNamed(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            String missing = root.resolve("no-such-agent").toString();
            rig.host.settings.setAgentCommand(missing);
            rig.prompt("hello");
            String message = tr("status.agent.startFailed", missing);
            assertEquals("✗ " + message, rig.lastLine());
            assertEquals(tr("status.agent.failed", message), rig.host.lastStatus());
            assertEquals(List.of(), rig.ops.remembered, "no session, nothing to resume");
        }
    }

    @Test
    void theClaudeCodeCliChatRunsTheProgramTheSettingNamesAndReloadsWhatItWrote(@TempDir Path root) throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                com.editora.base.Os.isWindows(), "the stand-in claude is a shell script");
        Path fixture = Path.of(AgentCoordinatorSessionFxTest.class
                .getResource("/com/editora/claudecli/write-accept.jsonl")
                .toURI());
        Path claude = root.resolve("bin").resolve("claude");
        Files.createDirectories(claude.getParent());
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Files.writeString(
                claude,
                "#!/bin/sh\n"
                        + "if [ \"$1\" = auth ]; then echo '{\"loggedIn\": true}'; exit 0; fi\n"
                        + "exec '" + java + "' -cp '" + System.getProperty("java.class.path")
                        + "' com.editora.claudecli.FakeClaudeCli '" + fixture + "' \"$@\"\n");
        assertTrue(claude.toFile().setExecutable(true));
        try (Rig rig = new Rig(root, "ok")) {
            rig.host.configDir = Files.createDirectories(root.resolve("config"));
            rig.host.settings.setAgentClient("claude-cli");
            rig.host.settings.setClaudeCliAgentCommand(claude.toString());
            rig.prompt("Write notes/new.txt");
            assertEquals("written", rig.lastLine().strip());
            Path written = root.toRealPath().resolve("notes").resolve("new.txt");
            com.editora.testkit.Await.until(() -> !rig.ops.reloaded.isEmpty(), "the window told about the write");
            // Compared under the root's real path: on macOS the temp folder is /var/..., a link to /private/var/...,
            // and the path told may not be on disk to resolve by then.
            Path realRoot = root.toRealPath();
            assertEquals(
                    List.of(written),
                    rig.ops.reloaded.stream()
                            .map(p -> p.toAbsolutePath().normalize())
                            .map(p -> p.startsWith(root) ? realRoot.resolve(root.relativize(p)) : p)
                            .toList());
            assertEquals("claude-cli", rig.ops.remembered.get(0).agentId());
            try (var kept = Files.list(rig.host.configDir.resolve(com.editora.claudecli.ClaudeTranscript.FOLDER))) {
                assertEquals(1, kept.count(), "the chat's transcript is kept");
            }
        }
    }

    @Test
    void aCodexAdapterThatCannotBeStartedExplainsItsSetup(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.host.settings.setAgentClient("codex");
            rig.host.settings.setCodexAgentCommand(root.resolve("no-codex").toString());
            rig.prompt("hello");
            assertEquals("✗ " + tr("status.ai.codexSetup"), rig.lastLine());
        }
    }

    @Test
    void theLocalModelAgentNeedsAModelBeforeAnythingIsStarted(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.host.settings.setAgentClient("lmstudio");
            rig.host.settings.setLmstudioAgentCommand(FakeAcpAgent.commandLine("ok"));
            rig.host.settings.setAiLmStudioModel("");
            rig.prompt("hello");
            assertEquals("✗ " + tr("status.agent.lmstudioModelRequired"), rig.lastLine());

            // With a model configured the same command starts and answers.
            rig.host.settings.setAiLmStudioModel("local-model");
            rig.prompt("hello #echo");
            assertEquals("PROMPT[[hello #echo]]", rig.lastLine().strip());
            assertEquals("lmstudio", rig.ops.remembered.get(0).agentId());
        }
    }

    @Test
    void anAgentThatCreatesNoSessionOrRefusesOneIsReported(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "nosession")) {
            rig.prompt("hello");
            assertEquals("✗ " + tr("status.agent.noSession"), rig.lastLine());
            assertEquals(List.of(), rig.ops.remembered);
        }
        try (Rig rig = new Rig(root, "newfail")) {
            rig.prompt("hello");
            assertEquals("✗ not logged in", rig.lastLine());
        }
        try (Rig rig = new Rig(root, "exit")) {
            rig.prompt("hello");
            assertTrue(
                    rig.transcript().stream().anyMatch(l -> l.startsWith("✗ Agent process")),
                    rig.transcript().toString());
        }
    }

    /**
     * MCP review 2026-11-29, finding 2: a session still starting when the user picked New Session (or turned AI off,
     * or closed the window) was adopted when it came up, and the prompt ran in it, unseen. It is stopped instead.
     */
    @Test
    void aSessionGivenUpWhileItStartsIsStoppedAndItsPromptNeverRuns(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "slownew")) {
            rig.send("hello #echo");
            Await.until(() -> !rig.agents().isEmpty(), "the agent started");
            FxTestSupport.runOnFx(rig.coordinator::newSession);
            Files.createFile(root.resolve(FakeAcpAgent.GATE)); // now its session comes up
            Await.until(() -> rig.agents().isEmpty(), "the agent given up is stopped once its session comes up");
            FxTestSupport.drainFx();
            assertFalse(rig.coordinator.session().hasClient(), "no session was adopted");
            assertTrue(
                    rig.transcript().stream().noneMatch(l -> l.contains("PROMPT[[")),
                    "the prompt never reached an agent: " + rig.transcript());
        }
    }

    /**
     * ADE re-check 2026-12-11, observation 9, in the IDE's agent panel: #2288 made {@code AgentSession.cancel} stop a
     * turn whose agent is still starting, but the panel's Stop asked for a session id first, so it still did nothing
     * and the prompt ran. The prompt is now dropped once the session comes up, and comes back to the composer.
     */
    @Test
    void stoppingWhileTheAgentStartsDropsThePromptAndKeepsTheSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "slownew")) {
            rig.send("hello #echo");
            Await.until(() -> !rig.agents().isEmpty(), "the agent started");
            FxTestSupport.runOnFx(rig.coordinator::stopTurn);
            Files.createFile(root.resolve(FakeAcpAgent.GATE)); // now its session comes up
            rig.awaitIdle();
            List<String> lines = rig.transcript();
            assertEquals(tr("agent.turnCancelled"), lines.get(lines.size() - 1), lines.toString());
            assertTrue(lines.stream().noneMatch(l -> l.contains("PROMPT[[")), "the prompt never ran: " + lines);
            TextArea input = FxTestSupport.field(rig.panel, "input");
            assertEquals("hello #echo", FxTestSupport.callOnFx(input::getText), "the stopped prompt is back");
            assertTrue(rig.coordinator.session().hasClient(), "the session stays");
        }
    }

    /** MCP review 2026-11-29, finding 12: the agent started in an untrusted project folder without a word. */
    @Test
    void anAgentStartsInAProjectFolderOnlyOnceItIsTrusted(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.ops.trusts = false;
            FxTestSupport.runOnFx(() -> rig.coordinator.sendPrompt("hello #echo"));
            FxTestSupport.drainFx();
            assertEquals(List.of(root), rig.ops.trustAsked, "asked about the project folder");
            assertEquals(tr("status.agent.untrusted", root.toString()), rig.host.lastStatus());
            assertTrue(rig.agents().isEmpty(), "no agent started");
            assertEquals(List.of(), rig.transcript(), "the prompt was not sent");

            rig.ops.trusts = true; // trusted when asked again
            rig.prompt("hello #echo");
            assertTrue(
                    rig.transcript().stream().anyMatch(l -> l.contains("PROMPT[[hello #echo]]")),
                    rig.transcript().toString());
            rig.prompt("again #echo");
            assertEquals(2, rig.ops.trustAsked.size(), "a running session is not asked about again");
        }
    }

    @Test
    void aDisabledAgentDoesNothingButSaySo(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.host.settings.setAgentSupport(false);
            assertFalse(rig.coordinator.isEnabled());
            FxTestSupport.runOnFx(() -> rig.coordinator.sendPrompt("hello"));
            assertEquals(tr("status.agent.disabled"), rig.host.lastStatus());
            assertEquals(List.of(), rig.transcript());

            rig.host.statuses.clear();
            FxTestSupport.runOnFx(() -> {
                rig.coordinator.newSession();
                rig.coordinator.pickModel();
                rig.coordinator.pickMode();
                rig.coordinator.pickAgentClient();
                rig.coordinator.resumeSessionPicker();
                rig.coordinator.toggleToolWindow();
            });
            // Each command answers with the same explanation; none of them acts.
            assertEquals(Collections.nCopies(6, tr("status.agent.disabled")), new ArrayList<>(rig.host.statuses));
            assertNull(rig.picker());
            assertEquals(0, rig.ops.toggles.get());

            // The master AI switch and Simple mode turn it off as well.
            rig.host.settings.setAgentSupport(true);
            assertTrue(rig.coordinator.isEnabled());
            rig.host.settings.setAiEnabled(false);
            assertFalse(rig.coordinator.isEnabled());
            rig.host.settings.setAiEnabled(true);
            rig.host.simple = true;
            assertFalse(rig.coordinator.isEnabled());
        }
    }

    // ---- model and mode ---------------------------------------------------------------------------------

    @Test
    void theModelAndModePickersSwitchTheRunningSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(tr("status.agent.noModels"), rig.host.lastStatus(), "no session yet");
            FxTestSupport.runOnFx(rig.coordinator::pickMode);
            assertEquals(tr("status.agent.noModes"), rig.host.lastStatus());

            rig.prompt("#nostop");
            assertEquals(tr("agent.modelLabel", "Model One"), rig.label("modelLabel"));
            assertEquals(tr("agent.modeLabel", "Ask"), rig.label("modeLabel"));

            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(List.of("Model One", "Model Two", "Broken"), rig.pickerRows());
            rig.choose(1);
            rig.awaitLabel("modelLabel", tr("agent.modelLabel", "Model Two"));

            FxTestSupport.runOnFx(rig.coordinator::pickMode);
            assertEquals(List.of("Ask", "Code", "Locked"), rig.pickerRows());
            rig.choose(1);
            rig.awaitLabel("modeLabel", tr("agent.modeLabel", "Code"));

            // A switch the agent refuses leaves the header alone and is reported.
            rig.host.statuses.clear();
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            rig.choose(2);
            assertEquals(tr("status.agent.failed", "no such model"), rig.host.awaitStatus());
            assertEquals(tr("agent.modelLabel", "Model Two"), rig.label("modelLabel"));
            FxTestSupport.runOnFx(rig.coordinator::pickMode);
            rig.choose(2);
            // Not "Agent failed": the session goes on, in the mode it kept (ADE re-check 2026-12-11, observation 5).
            assertEquals(
                    tr(
                            "status.agent.modeKept",
                            AcpAgentRegistry.AgentDef.CLAUDE.displayName(),
                            "Code",
                            "mode is locked"),
                    rig.host.awaitStatus());
            assertEquals(tr("agent.modeLabel", "Code"), rig.label("modeLabel"));
        }
    }

    @Test
    void aSessionWithoutCatalogsHasNothingToPick(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "bare")) {
            rig.prompt("#nostop");
            assertEquals(tr("agent.modelLabel", "—"), rig.label("modelLabel"));
            assertEquals(tr("agent.modeLabel", "—"), rig.label("modeLabel"));
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(tr("status.agent.noModels"), rig.host.lastStatus());
            assertNull(rig.picker());
        }
    }

    @Test
    void modelsOfferedAsConfigOptionsAreSwitchedThroughThem(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "configopts")) {
            rig.prompt("#nostop");
            assertEquals(tr("agent.modelLabel", "Model One"), rig.label("modelLabel"));
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(List.of("Model One", "Model Two"), rig.pickerRows());
            rig.choose(1);
            rig.awaitLabel("modelLabel", tr("agent.modelLabel", "Model Two"));
            FxTestSupport.runOnFx(rig.coordinator::pickMode);
            rig.choose(1);
            rig.awaitLabel("modeLabel", tr("agent.modeLabel", "Code"));
        }
    }

    @Test
    void aConfigChangeTheAgentAnnouncesUpdatesTheHeaderForItsOwnSessionOnly(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("#config-other");
            assertEquals(tr("agent.modelLabel", "Model One"), rig.label("modelLabel"));
            assertEquals(tr("agent.modeLabel", "Ask"), rig.label("modeLabel"));

            rig.prompt("#config");
            assertEquals(tr("agent.modelLabel", "Model Two"), rig.label("modelLabel"));
            assertEquals(tr("agent.modeLabel", "Code"), rig.label("modeLabel"));
        }
    }

    // ---- which agent, and resuming ----------------------------------------------------------------------

    @Test
    void pickingAnotherAgentSavesTheChoiceAndEndsTheSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("#nostop");
            FxTestSupport.runOnFx(rig.coordinator::pickAgentClient);
            assertEquals(
                    AcpAgentRegistry.all().stream()
                            .map(AcpAgentRegistry.AgentDef::displayName)
                            .toList(),
                    rig.pickerRows());
            rig.choose(2); // Gemini CLI

            assertEquals("gemini", rig.host.settings.getAgentClient());
            assertEquals(1, rig.host.saves.get());
            assertEquals(tr("status.agent.switched", "Gemini CLI"), rig.host.lastStatus());
            assertEquals(tr("agent.clientLabel", "Gemini CLI"), rig.label("agentLabel"));
            assertEquals(List.of(), rig.transcript(), "the old conversation is gone with its agent");
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(tr("status.agent.noModels"), rig.host.lastStatus(), "the session was ended");

            // Choosing the agent already in use, or none, changes nothing.
            rig.host.statuses.clear();
            FxTestSupport.runOnFx(() -> {
                rig.coordinator.switchAgentClient(AcpAgentRegistry.AgentDef.GEMINI);
                rig.coordinator.switchAgentClient(null);
            });
            assertEquals(1, rig.host.saves.get());
            assertEquals(List.of(), new ArrayList<>(rig.host.statuses));
        }
    }

    @Test
    void resumingAPastSessionRestartsItsAgentWithThatSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            FxTestSupport.runOnFx(rig.coordinator::resumeSessionPicker);
            assertEquals(tr("status.agent.noHistory"), rig.host.lastStatus());

            rig.host.settings.setGeminiAgentCommand(FakeAcpAgent.commandLine("ok"));
            long now = Instant.now().getEpochSecond();
            FxTestSupport.runOnFx(() -> rig.ops.history.setAll(
                    new AgentSessionHistory.Entry("old-9", root.toString(), "Fix the parser", now - 7200, "gemini"),
                    new AgentSessionHistory.Entry("old-3", root.toString(), " ", now - 60, "claude")));

            String savedDefault = rig.host.settings.getAgentClient();
            rig.prompt("first #nostop");
            FxTestSupport.runOnFx(rig.coordinator::resumeSessionPicker);
            assertEquals(List.of("Fix the parser", tr("agent.untitledSession")), rig.pickerRows());
            rig.host.statuses.clear();
            rig.choose(0);
            assertEquals(tr("status.agent.resumed", "Fix the parser"), rig.host.awaitStatus());

            // The session's own agent runs it, for this conversation only: the saved default is unchanged.
            assertEquals(tr("agent.clientLabel", "Gemini CLI"), rig.label("agentLabel"));
            assertEquals(savedDefault, rig.host.settings.getAgentClient());
            assertEquals(0, rig.host.saves.get());
            assertEquals(List.of(), rig.transcript(), "a resumed chat starts with an empty transcript");
            Remembered resumed = rig.ops.remembered.get(rig.ops.remembered.size() - 1);
            assertEquals("old-9", resumed.sessionId());
            assertEquals("Fix the parser", resumed.label());
            assertEquals("gemini", resumed.agentId());

            // The next prompt goes to the resumed session.
            rig.prompt("go on #echo");
            assertEquals(
                    "old-9",
                    rig.ops.remembered.get(rig.ops.remembered.size() - 1).sessionId());

            // Resuming the session that is already running starts nothing.
            int before = rig.ops.remembered.size();
            FxTestSupport.runOnFx(rig.coordinator::resumeSessionPicker);
            rig.host.statuses.clear();
            rig.choose(0);
            assertEquals(tr("status.agent.resumed", "Fix the parser"), rig.host.lastStatus());
            assertEquals(before, rig.ops.remembered.size());
            assertEquals(2, rig.transcript().size(), "the running conversation is left alone");
        }
    }

    @Test
    void aSessionTheAgentNoLongerKnowsIsReportedAndLeavesNoSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "resumefail")) {
            FxTestSupport.runOnFx(() -> rig.ops.history.setAll(
                    new AgentSessionHistory.Entry("gone-1", root.toString(), "Old chat", 1_000L, "claude")));
            FxTestSupport.runOnFx(rig.coordinator::resumeSessionPicker);
            rig.choose(0);
            assertEquals(tr("status.agent.failed", "unknown session"), rig.host.awaitStatus());
            assertEquals(List.of(), rig.ops.remembered);
            assertEquals(tr("agent.idle"), rig.label("status"));
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(tr("status.agent.noModels"), rig.host.lastStatus());
        }
    }

    @Test
    void newSessionClearsTheChatAndForgetsTheSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("one #echo");
            FxTestSupport.runOnFx(rig.coordinator::newSession);
            assertEquals(tr("status.agent.newSession"), rig.host.lastStatus());
            assertEquals(List.of(), rig.transcript());
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(tr("status.agent.noModels"), rig.host.lastStatus());

            // The agent the editor itself stopped is not reported as having exited, in the new chat or at all.
            rig.prompt("two #echo");
            assertEquals(
                    List.of("❯ two #echo", "PROMPT[[two #echo]]"),
                    rig.transcript().stream().map(String::strip).toList());
            rig.prompt("three #echo");
            assertEquals(3, rig.ops.remembered.size());
            assertEquals(4, rig.transcript().size());
        }
    }

    @Test
    void turningTheFeatureOffEndsTheSession(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            rig.prompt("one #nostop");
            rig.host.settings.setFontFamily("Monospaced");
            rig.host.settings.setFontSize(20);
            FxTestSupport.runOnFx(rig.coordinator::applySupport); // still on: only the font follows the settings
            rig.prompt("two #nostop");
            assertEquals(2, rig.ops.remembered.size());
            Label line = (Label) FxTestSupport.callOnFx(
                    () -> rig.transcriptBox().getChildren().get(1).lookup(".agent-user-text"));
            assertEquals(20.0, line.getFont().getSize(), 0.01);

            rig.host.settings.setAgentSupport(false);
            FxTestSupport.runOnFx(rig.coordinator::applySupport);
            rig.host.settings.setAgentSupport(true);
            FxTestSupport.runOnFx(rig.coordinator::pickModel);
            assertEquals(tr("status.agent.noModels"), rig.host.lastStatus(), "the session went with the feature");
        }
    }

    // ---- the pop-out window -----------------------------------------------------------------------------

    @Test
    void thePanelPopsOutIntoItsOwnWindowAndBack(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Button detach = FxTestSupport.field(rig.panel, "detachButton");
            FxTestSupport.runOnFx(rig.coordinator::toggleToolWindow);
            assertEquals(1, rig.ops.toggles.get());

            FxTestSupport.runOnFx(detach::fire);
            assertTrue(rig.coordinator.isDetached());
            assertEquals(1, rig.ops.closed.get(), "the docked slot gives the panel up first");
            assertEquals(List.of(false), rig.ops.available);
            Stage floating =
                    FxTestSupport.callOnFx(() -> (Stage) rig.panel.getScene().getWindow());
            assertTrue(FxTestSupport.callOnFx(floating::isShowing));
            assertEquals(tr("toolwindow.agent"), FxTestSupport.callOnFx(floating::getTitle));
            assertFalse(FxTestSupport.callOnFx(
                    () -> floating.getScene().getStylesheets().isEmpty()));

            // While floating, the tool-window command brings that window forward instead of docking.
            FxTestSupport.runOnFx(rig.coordinator::toggleToolWindow);
            assertEquals(1, rig.ops.toggles.get());

            // No main window to return to (it is closing): the panel is released but not re-docked.
            FxTestSupport.runOnFx(detach::fire);
            assertFalse(rig.coordinator.isDetached());
            assertFalse(FxTestSupport.callOnFx(floating::isShowing));
            assertNull(FxTestSupport.callOnFx(rig.panel::getScene));
            assertEquals(List.of(false, false), rig.ops.available);
            assertEquals(List.of(), rig.ops.opened);
            assertEquals(List.of(), rig.ops.openedDocked);
        }
    }

    @Test
    void closingTheFloatingWindowDocksThePanelAgainWhileTheMainWindowLives(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Stage main = FxTestSupport.callOnFx(() -> {
                Stage s = new Stage();
                s.setScene(new Scene(new StackPane(), 200, 100));
                s.show();
                return s;
            });
            rig.host.window = main;
            try {
                Button detach = FxTestSupport.field(rig.panel, "detachButton");
                FxTestSupport.runOnFx(detach::fire);
                Stage floating = FxTestSupport.callOnFx(
                        () -> (Stage) rig.panel.getScene().getWindow());
                assertEquals(main, FxTestSupport.callOnFx(floating::getOwner));

                FxTestSupport.runOnFx(floating::hide); // the user closes the floating window
                assertFalse(rig.coordinator.isDetached());
                assertEquals(List.of(false, true), rig.ops.available);
                // Docked whatever it was last left as: a plain open would float it out again when the tool window
                // was last left floating in the manager's own stage, with no way back to the dock.
                assertEquals(List.of(true), rig.ops.openedDocked, "re-docked, with the focus");
                assertEquals(List.of(), rig.ops.opened);

                // Detached again, but the feature is switched off before it comes back: it stays out of the dock.
                FxTestSupport.runOnFx(detach::fire);
                rig.host.settings.setAgentSupport(false);
                FxTestSupport.runOnFx(detach::fire);
                assertEquals(List.of(false, true, false, false), rig.ops.available);
                assertEquals(List.of(true), rig.ops.openedDocked);
            } finally {
                FxTestSupport.runOnFx(main::hide);
            }
        }
    }

    /**
     * Floated by the tool-window manager (View: Float Tool Window, or restored floating), the panel's own detach
     * button docks it. It used to pop the panel out into a second window, whose redock floated it straight back out.
     */
    @Test
    void theDetachButtonDocksAToolWindowFloatingInTheManagersStage(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Button detach = FxTestSupport.field(rig.panel, "detachButton");
            rig.ops.floating = true;
            FxTestSupport.runOnFx(rig.coordinator::toolWindowFloatingChanged);
            assertTrue(FxTestSupport.<Boolean>field(rig.panel, "detached"), "the button offers to dock");

            FxTestSupport.runOnFx(detach::fire);

            assertEquals(1, rig.ops.docks.get());
            assertFalse(rig.coordinator.isDetached(), "no second window of its own");
            assertEquals(0, rig.ops.closed.get());
            assertEquals(List.of(), rig.ops.available);
            assertFalse(FxTestSupport.<Boolean>field(rig.panel, "detached"), "docked: the button offers to pop out");
        }
    }

    // ---- paths the agent mentions, files it asks for -----------------------------------------------------

    @Test
    void aPathInAReplyOpensWhenItExistsAndSaysSoWhenItDoesNot(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            Path file = Files.writeString(
                    Files.createDirectories(root.resolve("src")).resolve("Main.java"), "x");
            FxTestSupport.runOnFx(() ->
                    FxTestSupport.invokeWith(rig.coordinator, "openPathCandidate", String.class, "src/Main.java"));
            // Whether it exists is looked at off the FX thread: the answer lands after the click.
            SettingsListPagesFxTest.waitFor(() -> !rig.ops.openedPaths.isEmpty(), "the path opens");
            assertEquals(List.of(file), rig.ops.openedPaths);

            FxTestSupport.runOnFx(() ->
                    FxTestSupport.invokeWith(rig.coordinator, "openPathCandidate", String.class, "src/Gone.java"));
            SettingsListPagesFxTest.waitFor(
                    () -> tr("status.agent.pathNotFound", "src/Gone.java").equals(rig.host.lastStatus()),
                    "the missing path is said");
            assertEquals(List.of(file), rig.ops.openedPaths);
            assertEquals(tr("status.agent.pathNotFound", "src/Gone.java"), rig.host.lastStatus());
        }
    }

    // ---- a request the agent withdraws ($/cancel_request, docs/ade-acp-v2.md §4) -------------------------------

    @Test
    void aPermissionCardClosesUnansweredWhenTheAgentWithdrawsItsRequest(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root.toRealPath(), "ok")) {
            com.editora.session.TranscriptModel transcript =
                    rig.coordinator.session().transcript();
            AcpJson.PermissionRequest request = new AcpJson.PermissionRequest(
                    "rm -rf build", List.of(new AcpJson.PermissionOption("once", "Allow", "allow_once")), null);
            java.util.concurrent.CompletableFuture<String> answer =
                    rig.coordinator.session().requestPermission(request);
            SettingsRig.awaitFx("the card is shown", () -> transcript.pendingPermissions() == 1);

            answer.cancel(false); // what AcpClient does on $/cancel_request
            SettingsRig.awaitFx("the card closed", () -> transcript.pendingPermissions() == 0);
            assertTrue(
                    FxTestSupport.callOnFx(() -> transcript.entries().stream()
                            .anyMatch(e -> e instanceof TranscriptEvent.PermissionSettled settled
                                    && settled.optionId() == null)),
                    "settled unanswered, so every view closes it");
        }
    }

    @Test
    void aRequestWithdrawnBeforeItsCardShowedShowsNone(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root.toRealPath(), "ok")) {
            com.editora.session.TranscriptModel transcript =
                    rig.coordinator.session().transcript();
            AcpJson.PermissionRequest request = new AcpJson.PermissionRequest(
                    "rm -rf build", List.of(new AcpJson.PermissionOption("once", "Allow", "allow_once")), null);
            FxTestSupport.runOnFx(() -> {
                // Asked and withdrawn in one FX turn: the card would be built on the next.
                rig.coordinator.session().requestPermission(request).cancel(false);
            });
            FxTestSupport.drainFx();
            assertEquals(0, transcript.pendingPermissions());
            assertTrue(FxTestSupport.callOnFx(
                    () -> transcript.entries().stream().noneMatch(e -> e instanceof TranscriptEvent.Permission)));
        }
    }

    @Test
    void anAgentThatWithdrawsItsQuestionGetsItAnsweredCancelledAndTheTurnEnds(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root.toRealPath(), "ok")) {
            rig.prompt("#withdraw"); // before: no answer ever came, and the turn never ended
            assertEquals(
                    "ANSWER:{\"outcome\":{\"outcome\":\"cancelled\"}}",
                    rig.lastLine().strip());
            assertEquals(0, rig.coordinator.session().transcript().pendingPermissions(), "no card left open");
        }
    }

    // ---- agents that write the disk themselves (docs/ade-acp-v2.md §2) ------------------------------------------

    /** The files the chat's newest turn changed, each with its text before the turn (null: it did not exist). */
    private static java.util.Map<Path, String> lastTurn(Rig rig) {
        AgentChangeSets changes = rig.coordinator.session().changes();
        assertNotNull(changes);
        List<AgentChangeSets.Turn> turns = changes.turns();
        return turns.isEmpty() ? java.util.Map.of() : turns.get(0).before();
    }

    @Test
    void anEditTheAgentAnnouncedAndWroteItselfJoinsTheTurnWithACopyFirst(@TempDir Path root) throws Exception {
        Path realRoot = root.toRealPath();
        try (Rig rig = new Rig(realRoot, "ok", true)) {
            Path file = Files.writeString(realRoot.resolve("notes.txt"), "original\n");
            rig.prompt("#diskedit " + file);
            assertEquals("edited on disk\n", Files.readString(file), "the agent wrote the disk itself");
            assertEquals(java.util.Map.of(file, "original\n"), lastTurn(rig), "Undo and Review know the text before");
            assertEquals(List.of(java.util.Map.entry(file, "original\n")), rig.ops.histories, "Local History has it");
            assertTrue(rig.ops.reloaded.contains(file), "an unmodified open buffer of it is reloaded");
        }
    }

    @Test
    void anAnnouncedEditThatFailedLeavesNoTrace(@TempDir Path root) throws Exception {
        Path realRoot = root.toRealPath();
        try (Rig rig = new Rig(realRoot, "ok", true)) {
            Path file = Files.writeString(realRoot.resolve("notes.txt"), "original\n");
            rig.prompt("#diskreject " + file);
            assertEquals("original\n", Files.readString(file));
            assertEquals(java.util.Map.of(), lastTurn(rig), "a call that changed nothing is not a change");
            assertEquals(List.of(), rig.ops.histories);
        }
    }

    @Test
    void anEditReportedOnlyOnceWrittenIsWorkedOutBackwardsFromItsDiff(@TempDir Path root) throws Exception {
        Path realRoot = root.toRealPath();
        try (Rig rig = new Rig(realRoot, "ok", true)) {
            Path file = Files.writeString(realRoot.resolve("notes.txt"), "one\nbefore\nthree\n");
            rig.prompt("#diskedit-late " + file);
            assertEquals("one\nafter\nthree\n", Files.readString(file));
            assertEquals(java.util.Map.of(file, "one\nbefore\nthree\n"), lastTurn(rig));
            assertEquals(List.of(java.util.Map.entry(file, "one\nbefore\nthree\n")), rig.ops.histories);
        }
    }

    @Test
    void aFileTheAgentCreatedItselfIsInTheTurnAsNew(@TempDir Path root) throws Exception {
        Path realRoot = root.toRealPath();
        try (Rig rig = new Rig(realRoot, "ok", true)) {
            Path file = realRoot.resolve("made.txt");
            rig.prompt("#diskcreate " + file);
            assertEquals("made on disk\n", Files.readString(file));
            java.util.Map<Path, String> turn = lastTurn(rig);
            assertEquals(java.util.Set.of(file), turn.keySet());
            assertNull(turn.get(file), "it did not exist before the turn");
        }
    }

    @Test
    void aFileAWorktreeSessionChangedWithNothingAnnouncedJoinsTheTurnFromItsBaseline(@TempDir Path root)
            throws Exception {
        Path repo = Files.createDirectories(root.toRealPath().resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "committed\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "s1", "s1", null).made();
        assertNotNull(made);
        Path tree = made.folder().toRealPath();
        Path file = Files.writeString(tree.resolve("a.txt"), "before the turn\n");
        try (Rig rig = new Rig(tree, "ok", true)) {
            rig.ops.ownWorktree = true;
            rig.prompt("#diskquiet " + file);
            assertEquals("changed by a command\n", Files.readString(file));
            assertEquals(java.util.Map.of(file, "before the turn\n"), lastTurn(rig));
            assertEquals(List.of(java.util.Map.entry(file, "before the turn\n")), rig.ops.histories);
        }
    }

    @Test
    void outsideASessionsOwnWorktreeAFileChangedWithNothingAnnouncedIsNotTheAgents(@TempDir Path root)
            throws Exception {
        Path repo = Files.createDirectories(root.toRealPath().resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Path mine = Files.writeString(repo.resolve("a.txt"), "yours\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        try (Rig rig = new Rig(repo, "ok", true)) {
            rig.ops.ownWorktree = true; // even said so: your own checkout is never a baseline
            rig.prompt("#diskquiet " + mine);
            assertEquals(java.util.Map.of(), lastTurn(rig), "your own edits would pass for the agent's (D4)");
        }
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "s1", "s1", null).made();
        assertNotNull(made);
        Path tree = made.folder().toRealPath();
        Path file = tree.resolve("a.txt");
        try (Rig rig = new Rig(tree, "ok", true)) {
            rig.prompt("#diskquiet " + file); // a linked worktree opened as a project in an IDE window: yours too
            assertEquals(java.util.Map.of(), lastTurn(rig));
        }
    }

    private static void git(Path dir, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
    }

    @Test
    void theAgentReadsAndWritesFilesOfTheSessionFolderThroughTheEditor(@TempDir Path root) throws Exception {
        Path realRoot = root.toRealPath();
        try (Rig rig = new Rig(realRoot, "ok")) {
            Path notes = Files.writeString(realRoot.resolve("notes.txt"), "hello from disk");
            rig.prompt("#read " + notes);
            assertEquals(
                    "ANSWER:{\"content\":\"hello from disk\"}", rig.lastLine().strip());

            rig.prompt("#read " + realRoot.resolve("missing.txt"));
            assertTrue(rig.lastLine().strip().startsWith("REFUSED[-32603]:"), rig.lastLine());

            Path created = realRoot.resolve("out").resolve("new.txt");
            rig.prompt("#write " + created);
            assertEquals("ANSWER:null", rig.lastLine().strip());
            assertEquals("written by the agent\n", Files.readString(created));
            FxTestSupport.drainFx();
            assertEquals(List.of(created), rig.ops.backgroundOpened, "a file nobody had open gets a tab");
            assertEquals(1, rig.ops.treeRefreshes.get());

            // A request the editor does not implement is refused, not left hanging.
            rig.prompt("#terminal");
            assertTrue(rig.lastLine().strip().startsWith("REFUSED[-32601]:"), rig.lastLine());
        }
    }

    // ---- which agents are installed ---------------------------------------------------------------------

    @Test
    void detectionProbesTheConfiguredCommandOnceUntilInvalidated(@TempDir Path root) throws Exception {
        try (Rig rig = new Rig(root, "ok")) {
            assertTrue(rig.detect("claude"), "an absolute path to an executable");

            // Cached: a changed command is not seen until the cache is cleared.
            rig.host.settings.setAgentCommand(root.resolve("nope").toString());
            assertTrue(rig.detect("claude"));
            rig.coordinator.invalidateDetection();
            assertFalse(rig.detect("claude"));

            rig.host.settings.setGeminiAgentCommand("editora-no-such-agent-binary --acp");
            assertFalse(rig.detect("gemini"), "a bare name that is not on PATH");
        }
    }

    // ---- the rig ----------------------------------------------------------------------------------------

    private record Remembered(String sessionId, String cwd, String label, String agentId) {}

    private static final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final BlockingQueue<String> statuses = new LinkedBlockingQueue<>();
        final AtomicInteger saves = new AtomicInteger();
        final OverlayHost overlay = new OverlayHost();
        volatile String last;
        volatile EditorBuffer active;
        volatile boolean local = true;
        volatile boolean simple;
        volatile Window window;

        Host() {
            settings.setAiEnabled(true);
            settings.setAgentSupport(true);
        }

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public boolean simpleModeActive() {
            return simple;
        }

        @Override
        public void setStatus(String message) {
            last = message;
            if (message != null) { // null clears the status line
                statuses.add(message);
            }
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public boolean isLocalBuffer(EditorBuffer buffer) {
            return local;
        }

        @Override
        public void requestSave() {
            saves.incrementAndGet();
        }

        @Override
        public OverlayHost overlayHost() {
            return overlay;
        }

        /** The configuration folder (the Editora Agent's chats live in it); null for none. */
        volatile Path configDir;

        /** What a text prompt is answered with; null: it is cancelled. */
        volatile String promptAnswer;

        @Override
        public Path configDir() {
            return configDir;
        }

        @Override
        public void promptText(
                String title, String label, String initial, java.util.function.Consumer<String> onAccept) {
            String answer = promptAnswer;
            if (answer != null) {
                onAccept.accept(answer);
            }
        }

        @Override
        public Window window() {
            return window;
        }

        String lastStatus() {
            return last;
        }

        /** The next status message, waiting for it if it has not been set yet. */
        String awaitStatus() throws InterruptedException {
            String status = statuses.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            assertNotNull(status, "no status message arrived");
            return status;
        }
    }

    private static final class Ops implements AgentCoordinator.Ops {
        /** This window's project; a test may switch it. */
        volatile Path root;

        final List<Remembered> remembered = new CopyOnWriteArrayList<>();
        final ObservableList<AgentSessionHistory.Entry> history = FXCollections.observableArrayList();
        final AtomicInteger toggles = new AtomicInteger();
        final AtomicInteger closed = new AtomicInteger();
        final AtomicInteger treeRefreshes = new AtomicInteger();
        final List<Boolean> available = new CopyOnWriteArrayList<>();
        final List<Boolean> opened = new CopyOnWriteArrayList<>();
        /** Opens that asked for the dock whatever the window was last left as (the redock from the own window). */
        final List<Boolean> openedDocked = new CopyOnWriteArrayList<>();
        /** Whether the tool window floats in the manager's own stage; how often it was docked from there. */
        volatile boolean floating;

        final AtomicInteger docks = new AtomicInteger();
        final List<Path> openedPaths = new CopyOnWriteArrayList<>();
        final List<Path> backgroundOpened = new CopyOnWriteArrayList<>();
        final List<Path> reloaded = new CopyOnWriteArrayList<>();
        /** Whether the chat's folder is its session's own worktree, as an ADE chat's is. */
        volatile boolean ownWorktree;

        @Override
        public boolean ownWorktree() {
            return ownWorktree;
        }

        /** The window's change sets, or null for a host with none (most of these tests). */
        volatile @org.jspecify.annotations.Nullable AgentChangeSets changes;

        @Override
        public @org.jspecify.annotations.Nullable AgentChangeSets agentChanges() {
            return changes;
        }

        /** The Local History copies asked for: each file and the text kept. */
        final List<java.util.Map.Entry<Path, String>> histories = new CopyOnWriteArrayList<>();
        /** Whether a folder is trusted (or the user trusts it when asked); the folders asked about. */
        volatile boolean trusts = true;

        final List<Path> trustAsked = new CopyOnWriteArrayList<>();

        Ops(Path root) {
            this.root = root;
        }

        @Override
        public void reloadUnmodified(Path file) {
            reloaded.add(file);
        }

        @Override
        public void recordHistory(
                Path file,
                @org.jspecify.annotations.Nullable String content,
                java.util.function.Consumer<Boolean> completion) {
            histories.add(java.util.Map.entry(file, String.valueOf(content)));
            completion.accept(true);
        }

        @Override
        public boolean trustForAgent(Path folder) {
            trustAsked.add(folder);
            return trusts;
        }

        @Override
        public Path projectRoot() {
            return root;
        }

        @Override
        public EditorBuffer bufferForPath(String path) {
            return null;
        }

        @Override
        public void toggleToolWindow() {
            toggles.incrementAndGet();
        }

        @Override
        public void openToolWindow(boolean focus) {
            opened.add(focus);
        }

        @Override
        public void openToolWindowDocked(boolean focus) {
            openedDocked.add(focus);
        }

        @Override
        public boolean toolWindowFloating() {
            return floating;
        }

        @Override
        public void dockToolWindow() {
            floating = false;
            docks.incrementAndGet();
        }

        @Override
        public void closeToolWindow() {
            closed.incrementAndGet();
        }

        @Override
        public void setToolWindowAvailable(boolean nowAvailable) {
            available.add(nowAvailable);
        }

        @Override
        public void refreshProjectTree() {
            treeRefreshes.incrementAndGet();
        }

        @Override
        public void openBackgroundBuffer(Path target) {
            backgroundOpened.add(target);
        }

        @Override
        public void openPath(Path file) {
            openedPaths.add(file);
        }

        @Override
        public void rememberSession(String sessionId, String cwd, String label, long updatedAt, String agentId) {
            remembered.add(new Remembered(sessionId, cwd, label, agentId));
        }

        @Override
        public ObservableList<AgentSessionHistory.Entry> sessionHistory() {
            return history;
        }

        @Override
        public void renameSession(String sessionId, String label) {
            history.replaceAll(e -> e.sessionId().equals(sessionId)
                    ? new AgentSessionHistory.Entry(e.sessionId(), e.cwd(), label, e.updatedAt(), e.agentId())
                    : e);
        }

        @Override
        public void forgetSession(String sessionId) {
            history.removeIf(e -> e.sessionId().equals(sessionId));
        }

        /** The repository's work trees, as git would list them; what the worktree actions were asked to do. */
        volatile List<com.editora.git.GitWorktrees.Worktree> trees = List.of();

        final List<String> worktreeCalls = new CopyOnWriteArrayList<>();

        @Override
        public void worktrees(Path at, java.util.function.Consumer<List<com.editora.git.GitWorktrees.Worktree>> found) {
            found.accept(trees);
        }

        @Override
        public void startWorktreeChat(Path at, AgentWorktrees.Place place, String task) {
            worktreeCalls.add("start " + place.branch() + " " + place.folder().getFileName() + ": " + task);
        }

        @Override
        public void openWorktreeChat(Path folder) {
            worktreeCalls.add("open " + folder.getFileName());
        }

        volatile int unsaved;
        volatile String branch = "main";

        @Override
        public void moveChatToWorktree(Path at, AgentWorktrees.Place place, Runnable moved) {
            worktreeCalls.add("move " + place.branch() + " " + place.folder().getFileName());
            moved.run(); // the worktree and the changes are there: the chat goes
        }

        @Override
        public int unsavedFiles() {
            return unsaved;
        }

        /** Unsaved files in other windows, by project folder; the repository's local branches. */
        final java.util.Map<Path, Integer> unsavedIn = new java.util.concurrent.ConcurrentHashMap<>();

        volatile java.util.Set<String> localBranches = java.util.Set.of();

        @Override
        public int unsavedFilesIn(Path folder) {
            return unsavedIn.getOrDefault(folder, 0);
        }

        @Override
        public void localBranches(Path at, java.util.function.Consumer<java.util.Set<String>> found) {
            found.accept(localBranches);
        }

        @Override
        public void mergeWorktreeChat(Path at, com.editora.git.GitWorktrees.Worktree tree, String message) {
            worktreeCalls.add("merge " + tree.branch() + ": " + message);
        }

        @Override
        public void removeWorktreeChat(Path at, com.editora.git.GitWorktrees.Worktree tree) {
            worktreeCalls.add("remove " + tree.branch());
        }

        @Override
        public String currentBranch() {
            return branch;
        }
    }

    /** A coordinator with its panel, a host and window services that record what they are asked. */
    private static final class Rig implements AutoCloseable {
        final Host host = new Host();
        final Ops ops;
        final AgentCoordinator coordinator;
        final AgentPanel panel;
        final StackPane overlayRoot = new StackPane();
        private final BlockingQueue<Boolean> idle = new LinkedBlockingQueue<>();
        private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        private final List<EditorBuffer> buffers = new ArrayList<>();
        /** The programs already running when the rig was made: none of them is its agent. */
        private final Set<Long> before =
                ProcessHandle.current().descendants().map(ProcessHandle::pid).collect(Collectors.toSet());

        Rig(Path root, String scenario) throws Exception {
            this(root, scenario, false);
        }

        /** With {@code changeSets}, the chat keeps its turns' change sets, as a window's panel does. */
        Rig(Path root, String scenario, boolean changeSets) throws Exception {
            ops = new Ops(root);
            if (changeSets) {
                ops.changes = new AgentChangeSets(System::currentTimeMillis);
            }
            host.settings.setAgentCommand(FakeAcpAgent.commandLine(scenario));
            coordinator = new AgentCoordinator(host, ops);
            panel = FxTestSupport.callOnFx(() -> {
                host.overlay.install(overlayRoot);
                AgentPanel p = coordinator.panel();
                Button stop = FxTestSupport.field(p, "stopButton");
                stop.disableProperty().addListener((obs, was, disabled) -> {
                    if (disabled) {
                        idle.add(Boolean.TRUE); // a turn ended
                    }
                });
                VBox box = FxTestSupport.field(p, "transcriptBox");
                box.getChildren().addListener((ListChangeListener<Node>) change -> {
                    while (change.next()) {
                        for (Node added : change.getAddedSubList()) {
                            // A plain line, the user's prompt, or the start of a message the agent is streaming.
                            if (added instanceof Label label) {
                                lines.add(label.getText());
                            } else if (added.getStyleClass().contains("agent-user-entry")) {
                                lines.add("❯ " + ((Label) added.lookup(".agent-user-text")).getText());
                            } else if (added.getStyleClass().contains("agent-error")) {
                                lines.add("✗ " + ((Label) added.lookup(".agent-error-text")).getText());
                            } else if (added.getStyleClass().contains("agent-message-entry")) {
                                lines.add(STREAMING);
                            }
                        }
                    }
                });
                return p;
            });
        }

        /** This rig's agent processes that are running. */
        List<ProcessHandle> agents() {
            return ProcessHandle.current()
                    .descendants()
                    .filter(p -> !before.contains(p.pid()) && p.isAlive())
                    .toList();
        }

        VBox transcriptBox() {
            return FxTestSupport.field(panel, "transcriptBox");
        }

        EditorBuffer buffer(Path path, String content) throws Exception {
            EditorBuffer b = FxTestSupport.callOnFx(() -> {
                EditorBuffer created = new EditorBuffer();
                if (path != null) {
                    created.setPath(path);
                }
                created.setContent(content);
                created.markClean();
                return created;
            });
            buffers.add(b);
            return b;
        }

        /** Starts a turn without waiting for it. */
        void send(String text) throws Exception {
            idle.clear();
            lines.clear();
            FxTestSupport.runOnFx(() -> coordinator.sendPrompt(text));
        }

        /** Runs a whole turn. */
        void prompt(String text) throws Exception {
            send(text);
            awaitIdle();
        }

        void awaitIdle() throws Exception {
            assertNotNull(idle.poll(WAIT_SECONDS, TimeUnit.SECONDS), "the turn did not end");
            FxTestSupport.drainFx();
        }

        /** Waits until the agent's reply has started to arrive: the turn is under way on its side. */
        void awaitReplyStarted() throws Exception {
            awaitLine(STREAMING::equals);
        }

        /** The first plain transcript line matching {@code wanted}, waiting for it to be appended. */
        String awaitLine(Predicate<String> wanted) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (true) {
                String line = lines.poll(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                if (line == null) {
                    throw new AssertionError("the transcript line never appeared; transcript: " + transcript());
                }
                if (wanted.test(line)) {
                    FxTestSupport.drainFx();
                    return line;
                }
            }
        }

        /** Waits for a header label to read {@code text}. */
        void awaitLabel(String field, String text) throws Exception {
            BlockingQueue<String> seen = new LinkedBlockingQueue<>();
            Label label = FxTestSupport.field(panel, field);
            ChangeListener<String> listener = (obs, was, now) -> seen.add(now);
            String current = FxTestSupport.callOnFx(() -> {
                label.textProperty().addListener(listener);
                return label.getText();
            });
            try {
                while (!text.equals(current)) {
                    current = seen.poll(WAIT_SECONDS, TimeUnit.SECONDS);
                    assertNotNull(current, field + " never became \"" + text + "\"");
                }
            } finally {
                FxTestSupport.runOnFx(() -> label.textProperty().removeListener(listener));
            }
        }

        String label(String field) throws Exception {
            Label label = FxTestSupport.field(panel, field);
            return FxTestSupport.callOnFx(label::getText);
        }

        /** The transcript entries, each as its visible text. */
        List<String> transcript() throws Exception {
            // A reply is parsed off the FX thread (PERF-01): read the transcript once it has landed.
            SettingsRig.awaitFx("the replies rendered", () -> !panel.rendering());
            return FxTestSupport.callOnFx(this::entries);
        }

        private List<String> entries() {
            List<String> out = new ArrayList<>();
            for (Node entry : transcriptBox().getChildren()) {
                if (entry.getStyleClass().contains("agent-error")) {
                    out.add("✗ " + ((Label) entry.lookup(".agent-error-text")).getText()); // a failed turn's card
                    continue;
                }
                if (entry.getStyleClass().contains("agent-user-entry")) {
                    // A prompt reads as "❯ text", and the context sent with it as the line after it.
                    for (Node part : ((Parent) entry.lookup(".agent-user-turn")).getChildrenUnmodifiable()) {
                        if (part.getStyleClass().contains("agent-user-text")) {
                            out.add("❯ " + ((Labeled) part).getText());
                        } else if (part.getStyleClass().contains("agent-user-context")) {
                            out.add(((Labeled) part).getText());
                        }
                    }
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                collect(entry, sb);
                out.add(sb.toString());
            }
            return out;
        }

        String lastLine() throws Exception {
            List<String> all = transcript();
            return all.get(all.size() - 1);
        }

        List<String> plan() throws Exception {
            VBox box = FxTestSupport.field(panel, "planBox");
            return FxTestSupport.callOnFx(() -> {
                List<String> out = new ArrayList<>();
                for (Node n : box.getChildren()) {
                    out.add(((Label) n).getText());
                }
                return box.isVisible() ? out : List.of();
            });
        }

        /** The picker card on show, or null. */
        Node picker() throws Exception {
            return FxTestSupport.callOnFx(() -> overlayRoot.lookup(".command-palette"));
        }

        /** The picker's rows, by the name each is listed under. */
        List<String> pickerRows() throws Exception {
            Node card = picker();
            assertNotNull(card, "no picker is showing");
            return FxTestSupport.callOnFx(() -> {
                List<String> out = new ArrayList<>();
                for (Object item : ((ListView<?>) card.lookup(".list-view")).getItems()) {
                    out.add(
                            switch (item) {
                                case AcpJson.ModelInfo model -> model.name();
                                case AcpJson.ModeInfo mode -> mode.name();
                                case AcpAgentRegistry.AgentDef agent -> agent.displayName();
                                case AgentSessionHistory.Entry entry -> AgentCoordinator.displayLabel(entry);
                                default -> String.valueOf(item);
                            });
                }
                return out;
            });
        }

        /** Selects row {@code index} of the picker on show and presses Enter in its query field. */
        void choose(int index) throws Exception {
            Node card = picker();
            assertNotNull(card, "no picker is showing");
            FxTestSupport.runOnFx(() -> {
                ListView<?> list = (ListView<?>) card.lookup(".list-view");
                list.getSelectionModel().select(index);
                TextField input = (TextField) card.lookup(".text-field");
                Event.fireEvent(
                        input, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            });
        }

        /** FX thread: a key press delivered to {@code target}. */
        void key(Node target, KeyCode code, boolean shift) {
            Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false));
        }

        boolean detect(String agentId) throws Exception {
            BlockingQueue<Boolean> result = new LinkedBlockingQueue<>();
            coordinator.detect(agentId, result::add);
            Boolean found = result.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            assertNotNull(found, "the probe never reported");
            return found;
        }

        @Override
        public void close() throws Exception {
            coordinator.shutdown();
            FxTestSupport.runOnFx(() -> {
                host.overlay.hide();
                for (EditorBuffer b : buffers) {
                    b.dispose();
                }
            });
            FxTestSupport.drainFx();
            assertAgentsEnded();
        }

        /**
         * Every agent the rig's coordinator started has ended once it is shut down. One whose session/new or
         * session/resume failed used to be left running, past shutdown.
         */
        private void assertAgentsEnded() throws Exception {
            for (ProcessHandle agent : ProcessHandle.current()
                    .descendants()
                    .filter(p -> !before.contains(p.pid()))
                    .toList()) {
                try {
                    agent.onExit().get(10, TimeUnit.SECONDS);
                } catch (TimeoutException stillRunning) {
                    agent.destroyForcibly();
                    throw new AssertionError("the agent " + agent.pid() + " was left running after shutdown");
                }
            }
        }
    }

    private static void collect(Node node, StringBuilder out) {
        if (node.getStyleClass().contains(ChatMessageBar.STYLE)) {
            return; // the message's hover row (its time, its buttons): not its text
        }
        if (node instanceof Text text) {
            out.append(text.getText());
        } else if (node instanceof Labeled labeled) {
            out.append(labeled.getText());
        } else if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }
}
