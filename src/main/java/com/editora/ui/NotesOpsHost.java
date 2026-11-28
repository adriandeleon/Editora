package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javafx.scene.control.TextInputControl;

import com.editora.command.TextInputKeymap;
import com.editora.config.PersonalNote;
import com.editora.editor.EditorBuffer;
import org.jspecify.annotations.Nullable;

/**
 * What {@link NotesCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class NotesOpsHost implements NotesCoordinator.Ops {

    private final MainController mc;

    NotesOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public void openPath(Path file) {
        mc.fileWorkflows.openPath(file);
    }

    @Override
    public void navigateToLine(int line) {
        mc.navigateToLine(line);
    }

    @Override
    public void openInProjectWindow(String projectKey, Path file, int line) {
        mc.openInProjectWindow(projectKey, file, line);
    }

    @Override
    public String noteKey(EditorBuffer buffer) {
        return MainController.noteKey(buffer);
    }

    @Override
    public @Nullable EditorBuffer bufferForKey(String fileKey) {
        return MainController.bufferOf(mc.tabForKey(fileKey));
    }

    @Override
    public @Nullable EditorBuffer bufferForPath(Path file) {
        return MainController.bufferOf(mc.tabForPath(file));
    }

    @Override
    public void installEmacsKeys(TextInputControl control) {
        TextInputKeymap.install(control, mc.keymap);
    }

    @Override
    public void setToolWindowAvailable(boolean available) {
        mc.toolWindows.setAvailable(mc.notesToolWindow, available);
    }

    @Override
    public Map<String, List<PersonalNote>> notes() {
        return mc.config.getNotes();
    }

    @Override
    public Map<String, Map<String, List<PersonalNote>>> allNotes() {
        return mc.config.getAllNotes();
    }

    @Override
    public String currentProjectKey() {
        return mc.config.currentProjectKey();
    }

    @Override
    public String projectName(String key) {
        return mc.projectDisplayName(key);
    }

    @Override
    public void saveNotes() {
        mc.config.saveNotes();
    }

    @Override
    public void notesStored(Map<String, ?> bucket, @Nullable String fileKey) {
        mc.marksStored(MarkMerge.Kind.NOTES, bucket, fileKey);
    }
}
