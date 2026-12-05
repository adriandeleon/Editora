package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import com.editora.agent.AcpJson;
import com.editora.config.AgentSessionHistory;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.text.LspDiagnostic;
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
 * The coordinator's side of the agent in the IDE: inserting code, asking about a problem or a test, the empty panel's
 * offers, the @ list's fixed entries and the / commands, with no agent process started (the panel is kept busy, so
 * what is asked waits as its queued prompt).
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class AgentCoordinatorIdeFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<String> statuses = new ArrayList<>();
        EditorBuffer active;

        Host() {
            settings.setAiEnabled(true);
            settings.setAgentSupport(true);
        }

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public boolean isLocalBuffer(EditorBuffer buffer) {
            return true;
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }

        String lastStatus() {
            return statuses.isEmpty() ? "" : statuses.get(statuses.size() - 1);
        }
    }

    private final class Ops implements AgentCoordinator.Ops {
        int toolWindowOpened;

        @Override
        public boolean trustForAgent(Path root) {
            return true;
        }

        @Override
        public Path projectRoot() {
            return dir;
        }

        @Override
        public EditorBuffer bufferForPath(String path) {
            return null;
        }

        @Override
        public void toggleToolWindow() {}

        @Override
        public void openToolWindow(boolean focus) {
            toolWindowOpened++;
        }

        @Override
        public void closeToolWindow() {}

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public void refreshProjectTree() {}

        @Override
        public void openBackgroundBuffer(Path target) {}

        @Override
        public void openPath(Path file) {}

        @Override
        public void rememberSession(
                String sessionId, String cwd, String candidateLabel, long updatedAt, String agentId) {}

        @Override
        public ObservableList<AgentSessionHistory.Entry> sessionHistory() {
            return FXCollections.observableArrayList();
        }
    }

    private final Host host = new Host();
    private final Ops ops = new Ops();
    private final AgentCoordinator coordinator = new AgentCoordinator(host, ops);

    /**
     * A buffer built on the FX thread: its area lays out text, and JavaFX's text layout is not safe to use from two
     * threads at once (built off FX it raced the FX thread with a ConcurrentModificationException, a
     * NoSuchElementException or "number of TextRuns in a TextLine cannot be less than one").
     */
    private EditorBuffer buffer(String name, String text) throws Exception {
        Path file = Files.writeString(dir.resolve(name), text);
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(text);
            b.setPath(file);
            return b;
        });
    }

    @Test
    void codeIsInsertedAtTheCaretOfAnEditableFileOrTheStatusSaysWhyNot() throws Exception {
        EditorBuffer b = buffer("A.java", "class A {}\n");
        FxTestSupport.runOnFx(() -> {
            coordinator.insertCode("int x;");
            assertEquals(tr("status.agent.noEditorToInsert"), host.lastStatus());
            host.active = b;
            b.getArea().moveTo(0);
            coordinator.insertCode("// one\n// two\n");
            assertTrue(
                    b.getArea().getText().startsWith("// one\n// two\nclass A"),
                    b.getArea().getText());
            assertEquals(tr("status.agent.codeInserted", 2L, b.getTitle()), host.lastStatus());
        });
    }

    @Test
    void theProblemAtTheCaretIsAskedAboutOrTheStatusSaysThereIsNone() throws Exception {
        EditorBuffer b = buffer("B.java", "class B {\n  int x = ;\n}\n");
        FxTestSupport.runOnFx(() -> {
            coordinator.panel().setBusy(true); // what is asked waits: no agent is started
            coordinator.fixProblemAtCaret();
            assertEquals(tr("status.agent.noProblemAtCaret"), host.lastStatus(), "no file");
            host.active = b;
            b.getArea().moveTo(1, 0);
            coordinator.fixProblemAtCaret();
            assertEquals(tr("status.agent.noProblemAtCaret"), host.lastStatus(), "no problem on the line");
            b.setLspActive(true); // a language server serves it: its problems are kept
            b.setLspDiagnostics(List.of(new LspDiagnostic(
                    1, 10, 1, 11, LspDiagnostic.Severity.ERROR, "illegal start of expression", "S1", "javac")));
            coordinator.fixProblemAtCaret();
            AgentPanel.Outgoing asked = coordinator.panel().queued();
            assertNotNull(asked);
            assertTrue(asked.text().contains("illegal start of expression [S1]"), asked.text());
            assertTrue(asked.text().contains("B.java"), asked.text());
            assertEquals(AgentMention.Kind.FILE, asked.mentions().get(0).kind());
            assertEquals(1, ops.toolWindowOpened, "the panel opens");
        });
    }

    @Test
    void askingWhileTheAgentIsOffSaysSo() throws Exception {
        host.settings.setAgentSupport(false);
        FxTestSupport.runOnFx(() -> {
            assertFalse(coordinator.ask("hi", List.of()));
            assertEquals(tr("status.agent.disabled"), host.lastStatus());
            assertEquals(0, ops.toolWindowOpened);
        });
    }

    @Test
    void aFailedTestIsAskedAboutWithWhatItHas() throws Exception {
        TestNode bare = new TestNode(TestNodeKind.TEST, null, null);
        assertEquals(tr("agent.ask.testFailure", "", "null"), AgentCoordinator.testPrompt(bare));
        TestNode message = new TestNode(TestNodeKind.TEST, "t", "t()");
        message.setFailureMessage("boom");
        assertTrue(AgentCoordinator.testPrompt(message).endsWith("\n\nboom"), AgentCoordinator.testPrompt(message));
        TestNode longTrace = new TestNode(TestNodeKind.TEST, "t", "t()");
        longTrace.setStackTrace("x".repeat(AgentCoordinator.MAX_TRACE_CHARS + 10));
        assertTrue(AgentCoordinator.testPrompt(longTrace).contains("…\n```"), "a long trace is cut");
        FxTestSupport.runOnFx(() -> {
            coordinator.panel().setBusy(true);
            coordinator.askAboutTest(message);
            assertTrue(coordinator.panel().queued().text().contains("boom"));
        });
    }

    @Test
    void theEmptyPanelOffersSetUpWithoutAKeyAndStartersWithOne() throws Exception {
        EditorBuffer b = buffer("C.java", "class C {}\n");
        host.settings.setAgentClient("editora");
        host.settings.setAgentApiKey("");
        FxTestSupport.runOnFx(() -> {
            host.active = b;
            AgentPanel panel = coordinator.panel();
            assertNotNull(panel.setupMessage(), "no key: the Set Up card");
            host.settings.setAgentApiKey("sk-test");
            coordinator.activeBufferChanged();
            assertNull(panel.setupMessage());
            List<String> labels =
                    panel.starters().stream().map(AgentPanel.Starter::label).toList();
            assertEquals(
                    List.of(
                            tr("agent.starter.explain", "C.java"),
                            tr("agent.starter.fix", "C.java"),
                            tr("agent.starter.review")),
                    labels);
            host.active = null;
            coordinator.activeBufferChanged();
            assertEquals(
                    List.of(tr("agent.starter.review")),
                    panel.starters().stream().map(AgentPanel.Starter::label).toList(),
                    "no file: the project's only");
        });
    }

    @Test
    void theAtListOffersTheSelectionProblemsAndGitChangesAsTheyMatch() throws Exception {
        EditorBuffer b = buffer("D.java", "class D {\n  int y;\n}\n");
        FxTestSupport.runOnFx(() -> {
            host.active = b;
            b.getArea().selectRange(1, 2, 1, 8);
            List<List<AgentMention>> got = new ArrayList<>();
            coordinator.searchMentions("", got::add);
            List<AgentMention.Kind> kinds =
                    got.get(0).stream().map(AgentMention::kind).toList();
            assertEquals(
                    List.of(
                            AgentMention.Kind.SELECTION,
                            AgentMention.Kind.PROBLEMS_FILE,
                            AgentMention.Kind.PROBLEMS_PROJECT,
                            AgentMention.Kind.GIT_DIFF),
                    kinds);
            assertEquals("int y;", got.get(0).get(0).text());
            assertEquals(2, got.get(0).get(0).line());
            coordinator.searchMentions("git", got::add);
            assertEquals(
                    List.of(AgentMention.Kind.GIT_DIFF),
                    got.get(1).stream().map(AgentMention::kind).toList(),
                    "the query filters by name");
        });
    }

    @Test
    void theSlashListHasThePanelsCommandsAndTheAgents() throws Exception {
        FxTestSupport.runOnFx(() -> {
            coordinator.panel();
            coordinator.onAvailableCommands(
                    null,
                    List.of(
                            new AcpJson.AvailableCommand("compact", "Compact", null),
                            new AcpJson.AvailableCommand("review", "agent's own review", null)));
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            List<AgentPanel.SlashCommand> cmds = coordinator.slashCommands();
            List<String> names =
                    cmds.stream().map(AgentPanel.SlashCommand::name).toList();
            assertEquals(
                    List.of("new", "model", "mode", "agent", "history", "review", "undo", "copy", "compact"),
                    names,
                    "the panel's review wins over the agent's");
            assertNull(cmds.get(8).run(), "the agent's own is typed out");
            cmds.get(5).run().run(); // review: nothing changed yet
            assertEquals(tr("status.agent.noChanges"), host.lastStatus());
            host.statuses.clear();
            cmds.get(6).run().run(); // undo: nothing changed yet
            assertEquals(tr("status.agent.noChanges"), host.lastStatus());
            cmds.get(7).run().run(); // copy: no answer yet
            assertEquals(tr("status.agent.noAnswer"), host.lastStatus());
        });
    }

    @Test
    void problemsAndGitChangesWithNothingToSaySayThat() throws Exception {
        List<AcpJson.Attachment> atts = coordinator.attachments(
                List.of(
                        new AgentMention(
                                AgentMention.Kind.PROBLEMS_FILE,
                                "Problems in E.java",
                                "",
                                dir.resolve("E.java"),
                                0,
                                null),
                        new AgentMention(AgentMention.Kind.GIT_DIFF, "Git changes", "", null, 0, null),
                        new AgentMention(AgentMention.Kind.SELECTION, "Selection", "", null, 0, null)),
                dir);
        assertEquals(tr("agent.mention.noProblems"), atts.get(0).text());
        assertEquals(tr("agent.mention.noGitChanges"), atts.get(1).text(), "not a repository");
        assertEquals("editora:selection", atts.get(2).uri());
        assertEquals("", atts.get(2).text());
    }
}
