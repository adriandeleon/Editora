package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import com.editora.command.TextInputKeymap;
import com.editora.editor.EditorBuffer;
import org.jspecify.annotations.Nullable;

/** What {@link ReviewCoordinator} needs from a window, resolved from {@link MainController} when called. */
final class ReviewOpsHost implements ReviewCoordinator.Ops {

    private final MainController mc;

    ReviewOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public void inRepositoryOf(Path file, Consumer<Path> withRoot) {
        mc.git.withRepositoryOf(file, () -> {
            Path root = mc.git.repoRoot(); // the file's repository while the action runs
            if (root != null) {
                withRoot.accept(root);
            }
        });
    }

    @Override
    public void openAndNavigate(Path file, int line) {
        mc.openAndNavigate(file, line);
    }

    @Override
    public @Nullable EditorBuffer bufferForPath(Path file) {
        return MainController.bufferOf(mc.tabForPath(file));
    }

    @Override
    public boolean agentEnabled() {
        return mc.agentCoordinator.isEnabled();
    }

    @Override
    public void sendToAgent(String prompt) {
        mc.agentCoordinator.ask(prompt, java.util.List.of()); // waits for a turn that runs, rather than racing it
    }

    @Override
    public void addToAgentPrompt(String block) {
        mc.agentCoordinator.addToPrompt(block);
    }

    @Override
    public void copyText(String text) {
        ClipboardContent c = new ClipboardContent();
        c.putString(text);
        Clipboard.getSystemClipboard().setContent(c);
    }

    @Override
    public @Nullable DiffViewerPane activeDiffPane() {
        return new DiffOpsHost(mc).activeDiffPane(); // the same lookup the diff commands use
    }

    @Override
    public void installEmacsKeys(TextInputControl control) {
        TextInputKeymap.install(control, mc.keymap);
    }
}
