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
}
