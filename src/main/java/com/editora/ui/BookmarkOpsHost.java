package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.editora.config.Bookmark;
import com.editora.editor.EditorBuffer;
import org.jspecify.annotations.Nullable;

/**
 * What {@link BookmarkCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class BookmarkOpsHost implements BookmarkCoordinator.Ops {

    private final MainController mc;

    BookmarkOpsHost(MainController mc) {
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
    public @Nullable EditorBuffer bufferForPath(Path file) {
        return MainController.bufferOf(mc.tabForPath(file));
    }

    @Override
    public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
        mc.promptText(title, label, initial, onAccept);
    }

    @Override
    public Map<String, List<Bookmark>> bookmarks() {
        return mc.config.getBookmarks();
    }

    @Override
    public Map<String, Map<String, List<Bookmark>>> allBookmarks() {
        return mc.config.getAllBookmarks();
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
    public void saveBookmarks() {
        mc.config.saveBookmarks();
    }

    @Override
    public void bookmarksStored(Map<String, ?> bucket, @Nullable String fileKey) {
        mc.marksStored(MarkMerge.Kind.BOOKMARKS, bucket, fileKey);
    }
}
