package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.text.Text;

import com.editora.agent.AcpAgentRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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
                return out;
            } finally {
                dialog.close();
            }
        });
        assertFalse(drawn.isEmpty(), "the row has its labels");
        for (String line : drawn) {
            String[] parts = line.split(" -> ", -1);
            assertEquals(parts[0], parts[1], "drawn whole: " + line);
        }
    }
}
