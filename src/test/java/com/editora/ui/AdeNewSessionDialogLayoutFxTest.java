package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.text.Text;

import com.editora.agent.AcpAgentRegistry;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The New session dialog, shown at the size it opens at, with the app's styles: the worktree row's own labels
 * ({@code agent/} and "from") are drawn whole. They were elided to "a…" and "…" because the row asked for more than
 * its column had, and an {@code HBox} shrinks its labels before its text fields.
 */
@Tag("fx")
class AdeNewSessionDialogLayoutFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /**
     * M6 smoke S5: Enter in First prompt added a line and Ctrl+Enter did nothing, so the dialog's "Enter starts" held
     * only outside the text area. Enter and Ctrl+Enter start there too; Shift+Enter adds a line, as in the composer.
     */
    @Test
    void enterInFirstPromptStartsAndShiftEnterAddsALine() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            int[] started = {0};
            form.onStart = () -> started[0]++;
            form.prompt.setText("fix it");
            form.prompt.positionCaret(6);
            form.prompt.fireEvent(enter(true, false));
            assertEquals("fix it\n", form.prompt.getText(), "Shift+Enter adds a line");
            assertEquals(0, started[0]);
            form.prompt.fireEvent(enter(false, false));
            assertEquals(1, started[0], "Enter starts");
            form.prompt.fireEvent(enter(false, true));
            assertEquals(2, started[0], "Ctrl+Enter starts");
            assertEquals("fix it\n", form.prompt.getText(), "neither adds a line");
        });
    }

    /**
     * The Model and Mode rows (docs/ade-sessions.md, "Mode and model"): each agent's last offered choices after its
     * own default, set as its last new session started; another agent refills them; a mode that skips approval prompts
     * says so in its row; the request carries the choices, the default as none.
     */
    @Test
    void theModelAndModeRowsOfferEachAgentsChoicesSetAsItsLastSession() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeAgentChoices.Option ask = new AdeAgentChoices.Option("ask", "Ask", "");
            AdeAgentChoices.Option auto = new AdeAgentChoices.Option("auto", "Auto", "");
            AdeAgentChoices.Option opus = new AdeAgentChoices.Option("opus", "Opus", "");
            AdeNewSessionDialog.Offer cli =
                    new AdeNewSessionDialog.Offer(List.of(opus), "opus", List.of(ask, auto), "auto");
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(),
                    AcpAgentRegistry.AgentDef.CLAUDE_CLI,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    agent -> agent == AcpAgentRegistry.AgentDef.CLAUDE_CLI ? cli : AdeNewSessionDialog.Offer.NONE,
                    () -> null);
            assertEquals("auto", form.modes.getValue().id(), "as the agent's last session started");
            assertEquals("opus", form.models.getValue().id());
            assertEquals("", form.modes.getItems().getFirst().id(), "the agent's own default first");
            assertEquals(3, form.modes.getItems().size());
            assertEquals(
                    Messages.tr("ade.choice.riskyItem", "Auto"),
                    form.modes.getConverter().toString(auto),
                    "Auto says it skips approval prompts");
            assertEquals("Ask", form.modes.getConverter().toString(ask));
            assertTrue(!form.modes.getAccessibleText().isBlank()
                    && !form.models.getAccessibleText().isBlank());
            AdeNewSessionDialog.Request asked = form.request();
            assertEquals("auto", asked.mode());
            assertEquals("opus", asked.model());

            form.agents.setValue(AcpAgentRegistry.AgentDef.CLAUDE);
            assertEquals(1, form.modes.getItems().size(), "nothing known of this agent: its default only");
            assertEquals(null, form.request().mode());
            assertEquals(null, form.request().model());
            form.agents.setValue(AcpAgentRegistry.AgentDef.CLAUDE_CLI);
            assertEquals("auto", form.modes.getValue().id(), "back to the other agent's own");
            form.modes.setValue(form.modes.getItems().getFirst());
            assertEquals(null, form.request().mode(), "the default is no choice");
            assertEquals("opus", form.request().model());
        });
    }

    /**
     * ADE re-check 2026-12-11, F6: opened from a project's heading (New Session Here, the heading's +), the real dialog
     * starts with the keyboard in First prompt once it is on screen; opened otherwise, in Project.
     */
    @Test
    void fromAProjectsHeadingTheShownDialogHasTheKeyboardInFirstPrompt() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("proj"));
        assertEquals("prompt", focusOnceShown(repo, true), "from a heading: First prompt");
        assertEquals("folder", focusOnceShown(repo, false), "otherwise: Project");
    }

    /** Opens the real dialog, reads which field has the keyboard once it is shown, and cancels it. */
    private static String focusOnceShown(Path repo, boolean toPrompt) throws Exception {
        java.util.concurrent.CountDownLatch closed = new java.util.concurrent.CountDownLatch(1);
        javafx.application.Platform.runLater(() -> {
            com.editora.config.Settings settings = new com.editora.config.Settings();
            settings.setAiEnabled(true);
            settings.setAgentSupport(true);
            AdeNewSessionDialog.Choice here = AdeNewSessionDialog.Choice.folder(repo);
            try {
                AdeNewSessionDialog.ask(
                        null,
                        new AdeNewSessionDialog.Places(List.of(here), here, toPrompt),
                        AcpAgentRegistry.AgentDef.CLAUDE,
                        folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                        agent -> AdeNewSessionDialog.Offer.NONE,
                        new AdeFirstRun(() -> settings, () -> {}, () -> false));
            } finally {
                closed.countDown();
            }
        });
        FxTestSupport.awaitFxCondition(() -> dialogWindow() != null, "the dialog on screen");
        FxTestSupport.drainFx();
        String owner = FxTestSupport.callOnFx(() -> {
            javafx.stage.Window w = java.util.Objects.requireNonNull(dialogWindow());
            Node focused = w.getScene().getFocusOwner();
            w.hide();
            return focused instanceof javafx.scene.control.TextArea
                    ? "prompt"
                    : focused instanceof javafx.scene.control.ComboBox<?> c
                                    && !c.getItems().isEmpty()
                                    && c.getItems().getFirst() instanceof AdeNewSessionDialog.Choice
                            ? "folder"
                            : String.valueOf(focused);
        });
        assertTrue(closed.await(10, java.util.concurrent.TimeUnit.SECONDS), "the dialog closed");
        return owner;
    }

    /** The New session dialog's window while it is on screen, else null. FX thread. */
    private static javafx.stage.@org.jspecify.annotations.Nullable Window dialogWindow() {
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            if (w instanceof javafx.stage.Stage s
                    && s.isShowing()
                    && Messages.tr("ade.newSession.title").equals(s.getTitle())) {
                return w;
            }
        }
        return null;
    }

    /**
     * Windows smoke 2026-12-11, L4: before an agent had run once, Model and Mode offered only "Agent default", with
     * nothing saying more would come. A line under them says so while the agent has offered none, and goes for one
     * that has.
     */
    @Test
    void anAgentNotRunYetSaysItsModelsComeOnceItHasStarted() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeAgentChoices.Option opus = new AdeAgentChoices.Option("opus", "Opus", "");
            AdeNewSessionDialog.Offer cli = new AdeNewSessionDialog.Offer(List.of(opus), null, List.of(), null);
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    agent -> agent == AcpAgentRegistry.AgentDef.CLAUDE_CLI ? cli : AdeNewSessionDialog.Offer.NONE,
                    () -> null);
            assertEquals(1, form.models.getItems().size(), "the agent's default only");
            assertTrue(form.choicesHint.isVisible(), "says why");
            assertTrue(form.choicesHint.isManaged());
            assertEquals(Messages.tr("ade.newSession.choicesLater"), form.choicesHint.getText());
            form.agents.setValue(AcpAgentRegistry.AgentDef.CLAUDE_CLI);
            assertFalse(form.choicesHint.isVisible(), "an agent that offered models: no line");
            assertFalse(form.choicesHint.isManaged(), "and no room kept for it");
            form.agents.setValue(AcpAgentRegistry.AgentDef.CLAUDE);
            assertTrue(form.choicesHint.isVisible(), "back for one that offered none");
        });
    }

    private static KeyEvent enter(boolean shift, boolean control) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, shift, control, false, false);
    }

    /**
     * M6 Windows smoke W2: the form keeps off the dialog's left edge (its labels started on it), and the worktree row's
     * hint is a line of its own while the switch is on.
     */
    @Test
    void theFormKeepsOffTheDialogsEdgeAndShowsTheWorktreeHint() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("proj"));
        new ProcessBuilder("git", "init", "-q", "-b", "main")
                .directory(repo.toFile())
                .inheritIO()
                .start()
                .waitFor();
        FxTestSupport.runOnFx(() -> {
            Dialog<Void> dialog = Dialogs.styled(new Dialog<>());
            dialog.getDialogPane().getButtonTypes().addAll(Dialogs.cancel());
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(repo),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            dialog.getDialogPane().setContent(form.grid);
            dialog.show();
            try {
                dialog.getDialogPane().applyCss();
                dialog.getDialogPane().layout();
                Node first = form.grid.getChildren().getFirst();
                double gap = first.localToScene(0, 0).getX()
                        - dialog.getDialogPane().localToScene(0, 0).getX();
                assertTrue(gap >= 8, "the first label sits " + gap + " px from the dialog's edge");
                assertTrue(form.tree.hint.isVisible(), "the hint shows with the switch on");
                form.tree.worktree.setSelected(false);
                assertFalse(form.tree.hint.isVisible(), "and goes with it");
            } finally {
                dialog.close();
            }
        });
    }

    /**
     * Linux re-check 2026-12-10 (N2): the window kept the size it opened at when the worktree switch was flipped, so
     * the hint was cut to one elided line with the switch turned on, and an empty band stayed with it turned off. The
     * window fits its content again each time: as tall as a dialog opened in that state.
     */
    @Test
    void theDialogFitsItsContentAsTheWorktreeSwitchFlips() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("proj"));
        new ProcessBuilder("git", "init", "-q", "-b", "main")
                .directory(repo.toFile())
                .inheritIO()
                .start()
                .waitFor();
        Opened fresh = open(repo, true);
        double on = FxTestSupport.callOnFx(() -> fresh.window().getHeight());
        FxTestSupport.runOnFx(fresh.dialog()::close);
        Opened opened = open(repo, false);
        javafx.stage.Window w = opened.window();
        try {
            double off = FxTestSupport.callOnFx(w::getHeight);
            assertTrue(on > off + 1, "the hint takes room: " + off + " < " + on);
            FxTestSupport.runOnFx(() -> opened.form().tree.worktree.setSelected(true));
            FxTestSupport.awaitFxCondition(
                    () -> Math.abs(w.getHeight() - on) <= 1, "the window grew for the hint, as tall as opened so");
            FxTestSupport.runOnFx(() -> opened.form().tree.worktree.setSelected(false));
            FxTestSupport.awaitFxCondition(
                    () -> Math.abs(w.getHeight() - off) <= 1, "no empty band once the hint goes");
        } finally {
            FxTestSupport.runOnFx(opened.dialog()::close);
        }
    }

    private record Opened(Dialog<Void> dialog, AdeNewSessionDialog.Form form, javafx.stage.Window window) {}

    /** A New session dialog on {@code repo}, shown with the worktree switch {@code on} or off. */
    private static Opened open(Path repo, boolean on) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Dialog<Void> dialog = Dialogs.styled(new Dialog<>());
            dialog.getDialogPane().getButtonTypes().addAll(Dialogs.cancel());
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(repo),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> new AdeWorktreeChoice.Remembered(on, null),
                    () -> null);
            dialog.getDialogPane().setContent(form.grid);
            dialog.show();
            return new Opened(dialog, form, dialog.getDialogPane().getScene().getWindow());
        });
    }

    @Test
    void theWorktreeRowsLabelsAreDrawnWhole() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("a-project-with-a-fairly-long-folder-name"));
        new ProcessBuilder("git", "init", "-q", "-b", "main")
                .directory(repo.toFile())
                .inheritIO()
                .start()
                .waitFor();
        List<String> drawn = FxTestSupport.callOnFx(() -> {
            Dialog<Void> dialog = Dialogs.styled(new Dialog<>());
            dialog.getDialogPane().getButtonTypes().addAll(Dialogs.cancel());
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(repo),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            dialog.getDialogPane().setContent(form.grid);
            dialog.show();
            try {
                dialog.getDialogPane().applyCss();
                dialog.getDialogPane().layout();
                List<String> out = new ArrayList<>();
                for (Node n : form.tree.row.getChildren()) {
                    if (n instanceof Label l) {
                        Text text = (Text) l.lookup(".text");
                        out.add(l.getText() + " -> " + (text == null ? "" : text.getText()));
                    }
                }
                // W2: Browse… keeps its word ("B…" at 100 % on Windows).
                for (Node n : form.grid.lookupAll(".button")) {
                    if (n instanceof Button b && b.getText().equals(Messages.tr("ade.newSession.otherFolder"))) {
                        Text text = (Text) b.lookup(".text");
                        out.add(b.getText() + " -> " + (text == null ? "" : text.getText()));
                    }
                }
                // W2: a field's hint is never cut ("Optional: named fron…", "The branc…"): a field shows no hint
                // wider than itself, and the row's hint is a wrapped line under it.
                for (Node n : form.tree.row.getChildren()) {
                    if (n instanceof TextField f
                            && f.getPromptText() != null
                            && !f.getPromptText().isEmpty()) {
                        Text probe = new Text(f.getPromptText());
                        probe.setFont(f.getFont());
                        double room = f.getWidth() - f.snappedLeftInset() - f.snappedRightInset();
                        boolean whole = probe.getLayoutBounds().getWidth() <= room;
                        out.add(f.getPromptText() + " -> " + (whole ? f.getPromptText() : "cut at " + room));
                    }
                }
                return out;
            } finally {
                dialog.close();
            }
        });
        assertFalse(drawn.isEmpty(), "the row has its labels");
        assertTrue(
                drawn.stream().anyMatch(l -> l.startsWith(Messages.tr("ade.newSession.otherFolder"))),
                "Other folder… seen");
        for (String line : drawn) {
            String[] parts = line.split(" -> ", -1);
            assertEquals(parts[0], parts[1], "drawn whole: " + line);
        }
    }

    /**
     * G6: New Side Session of a Claude Code session offers "Start with this session's conversation", off by default;
     * on, the request forks the parent's agent session. Another agent picked turns it off.
     */
    @Test
    void aClaudeCodeParentsSideSessionMayStartWithItsConversation() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(),
                    AcpAgentRegistry.AgentDef.CLAUDE_CLI,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            form.side(new AdeNewSessionDialog.Side("Parent", null, "parent-session"));
            form.content();
            assertTrue(form.fork.isVisible());
            assertFalse(form.fork.isSelected(), "off by default: the brief alone, as before");
            assertEquals(Messages.tr("ade.newSideSession.fork"), form.fork.getText());
            assertFalse(form.fork.getAccessibleHelp().isBlank());
            assertEquals(null, form.request().forkFrom());

            form.fork.setSelected(true);
            assertEquals("parent-session", form.request().forkFrom());

            form.agents.setValue(AcpAgentRegistry.AgentDef.CLAUDE);
            assertTrue(form.fork.isDisable(), "only the Claude Code CLI copies its conversation");
            assertFalse(form.fork.isSelected());
            assertEquals(null, form.request().forkFrom());
        });
    }

    /** G6: a parent that cannot be forked (another agent) shows no such box. */
    @Test
    void anotherAgentsSideSessionHasNoConversationToStartWith() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            form.side(new AdeNewSessionDialog.Side("Parent", null));
            assertFalse(form.fork.isVisible());
            assertFalse(form.fork.isManaged());
            assertEquals(null, form.request().forkFrom());
        });
    }
}
