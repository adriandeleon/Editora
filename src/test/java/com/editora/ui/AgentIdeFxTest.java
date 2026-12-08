package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.layout.VBox;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.text.LspDiagnostic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The agent reaches into the IDE: code blocks to the editor, problems and failed tests to the agent, the status bar. */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class AgentIdeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AgentPanel panel() {
        AgentPanel panel = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
        new Scene(panel, 500, 600);
        return panel;
    }

    private static VBox transcript(AgentPanel panel) {
        return FxTestSupport.field(panel, "transcriptBox");
    }

    @Test
    void aReplysCodeBlockCanBeInsertedOrOpenedInANewTab() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            List<String> inserted = new ArrayList<>();
            List<String> tabs = new ArrayList<>();
            panel.setOnInsertCode(inserted::add);
            panel.setOnCodeToTab((code, language) -> tabs.add(language + ":" + code));
            panel.appendChunk("Use this:\n\n```java\nint x = 1;\n```\n");
            panel.setBusy(false);
            List<Button> actions = new ArrayList<>();
            for (Node n : transcript(panel).lookupAll(".agent-code-action")) {
                actions.add((Button) n);
            }
            assertEquals(
                    List.of(tr("agent.code.insert"), tr("agent.code.newTab")),
                    actions.stream().map(Button::getText).toList());
            // AGENTUI-7: Tab reaches them (faded out until then, not invisible, which Tab skips).
            assertTrue(actions.get(0).isFocusTraversable() && actions.get(0).isVisible());
            assertEquals(0.0, actions.get(0).getOpacity(), "hidden until the pointer or the keyboard is there");
            Node copy = transcript(panel).lookup(".agent-copy-button");
            assertTrue(copy.isFocusTraversable() && copy.isVisible(), "a reply's Copy too");
            actions.get(0).fire();
            actions.get(1).fire();
            assertEquals(
                    List.of("int x = 1;"), inserted.stream().map(String::strip).toList());
            assertEquals(
                    List.of("java:int x = 1;"), tabs.stream().map(String::strip).toList());
        });
    }

    @Test
    void aSnippetsTabIsNamedForItsLanguage() {
        String name = tr("agent.code.snippetName");
        assertEquals(name + ".java", AgentCoordinator.snippetName("java"));
        assertEquals(name + ".py", AgentCoordinator.snippetName("Python"));
        assertEquals(name + ".sh", AgentCoordinator.snippetName("bash"));
        assertEquals(name + ".txt", AgentCoordinator.snippetName(""));
        assertEquals(name + ".txt", AgentCoordinator.snippetName("not a language"));
    }

    @Test
    void aFailedTurnIsACardWhoseRetryRunsOnce() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            int[] retried = {0};
            panel.appendError("model overloaded", () -> retried[0]++);
            Node card = transcript(panel).getChildren().get(0);
            assertTrue(card.getStyleClass().contains("agent-error"));
            Button retry = (Button) card.lookup(".button");
            retry.fire();
            retry.fire();
            assertEquals(1, retried[0]);
            assertTrue(retry.isDisabled());
        });
    }

    @Test
    void theEmptyTranscriptOffersWaysToStartOrTheSetUpCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            List<String> sent = new ArrayList<>();
            panel.setOnSend(sent::add);
            VBox empty = FxTestSupport.field(panel, "emptyState");
            assertTrue(empty.isVisible());
            panel.setStarters(List.of(new AgentPanel.Starter("Explain Foo.java", "Explain Foo.java.", List.of())));
            Button starter = (Button) empty.lookup(".agent-starter");
            starter.fire();
            assertEquals(List.of("Explain Foo.java."), sent, "a starter sends its prompt");

            panel.clearTranscript();
            int[] setUp = {0};
            panel.setSetupNeeded("Add a key", () -> setUp[0]++);
            assertTrue(empty.isVisible());
            assertTrue(empty.lookupAll(".agent-starter").isEmpty(), "nothing to start until it can answer");
            for (Node n : empty.lookupAll(".button")) {
                ((Button) n).fire();
            }
            assertEquals(1, setUp[0]);
        });
    }

    @Test
    void aFailedTestIsAskedAboutWithItsFailureAndTrace() {
        TestNode t = new TestNode(TestNodeKind.TEST, "id", "addsTwo()");
        t.setFailureType("org.opentest4j.AssertionFailedError");
        t.setFailureMessage("expected: <4> but was: <5>");
        t.setStackTrace("at app.CalcTest.addsTwo(CalcTest.java:12)");
        String prompt = AgentCoordinator.testPrompt(t);
        assertTrue(prompt.startsWith(tr("agent.ask.testFailure", "", "addsTwo()")), prompt);
        assertTrue(prompt.contains("AssertionFailedError: expected: <4> but was: <5>"), prompt);
        assertTrue(prompt.contains("```\nat app.CalcTest.addsTwo(CalcTest.java:12)\n```"), prompt);
    }

    @Test
    void aProblemCanBeSentToTheAgentFromItsMenu() throws Exception {
        List<String> fixed = new ArrayList<>();
        LspDiagnostic d = new LspDiagnostic(4, 0, 4, 3, LspDiagnostic.Severity.ERROR, "boom", null, "javac");
        ProblemsPanel.Actions actions = new ProblemsPanel.Actions() {
            @Override
            public void open(Path file, int line, int col) {}

            @Override
            public boolean agentAvailable() {
                return true;
            }

            @Override
            public void fixWithAgent(Path file, LspDiagnostic diag) {
                fixed.add(file + ":" + (diag.startLine() + 1));
            }
        };
        ContextMenu menu =
                FxTestSupport.callOnFx(() -> new ProblemsPanel(actions).contextMenuFor(Path.of("/p/A.java"), d));
        assertEquals(
                tr("problems.menu.fixWithAgent"),
                FxTestSupport.callOnFx(() -> menu.getItems().get(0).getText()));
        FxTestSupport.runOnFx(() -> menu.getItems().get(0).fire());
        assertEquals(List.of(Path.of("/p/A.java") + ":5"), fixed);
        ProblemsPanel.Actions off = (file, line, col) -> {};
        assertEquals(
                null,
                FxTestSupport.callOnFx(() -> new ProblemsPanel(off).contextMenuFor(Path.of("/p/A.java"), d)),
                "no agent: no row");
    }

    @Test
    void theStatusBarSaysWhatTheAgentDoesAndWhenItWaits() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            Settings settings = new Settings();
            StatusBar bar = new StatusBar(() -> buffer, new com.editora.command.CommandRegistry(), () -> settings);
            assertEquals("", bar.agentText());
            bar.setAgentActivity(tr("statusbar.agent.step", "Read Foo.java"), false);
            assertEquals(tr("statusbar.agent.step", "Read Foo.java"), bar.agentText());
            bar.setAgentActivity(tr("statusbar.agent.waiting"), true);
            Node seg = bar.lookup(".status-agent");
            assertTrue(seg.getStyleClass().contains("needs-you"));
            bar.setAgentActivity(null, false);
            assertEquals("", bar.agentText());
            assertFalse(seg.getStyleClass().contains("needs-you"));
        });
    }

    @Test
    void aPastedPictureIsWrittenAsAPngOfItsOwn() throws Exception {
        java.nio.file.Path[] saved = new java.nio.file.Path[1];
        FxTestSupport.runOnFx(() -> {
            javafx.scene.image.WritableImage image = new javafx.scene.image.WritableImage(3, 2);
            image.getPixelWriter().setArgb(1, 1, 0xFF336699);
            AgentCoordinator.savePicture(image, file -> saved[0] = file);
        });
        FxTestSupport.drainFx();
        java.awt.image.BufferedImage back = javax.imageio.ImageIO.read(saved[0].toFile());
        assertEquals(3, back.getWidth());
        assertEquals(2, back.getHeight());
        assertEquals(0xFF336699, back.getRGB(1, 1));
        assertTrue(saved[0].getFileName().toString().endsWith(".png"));
    }
}
