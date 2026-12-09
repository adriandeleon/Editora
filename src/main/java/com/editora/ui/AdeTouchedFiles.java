package com.editora.ui;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

/**
 * The files a chat's agent touched, read from its transcript (docs/ade-side-panes.md): every path of a tool call that
 * edits, deletes or moves (its locations and its diffs), and every file of a turn's summary. The Files pane marks them
 * and the Problems pane lists their diagnostics.
 *
 * <p>Attached to the chat's model only while its pane shows. Attaching replays the transcript: the set is rebuilt
 * from it in one go and {@code onChange} hears nothing per replayed event; after that it hears each newly touched file
 * (and {@code null} when the chat is cleared). FX thread, as the model's events are.
 */
final class AdeTouchedFiles implements TranscriptView {

    /** The ACP tool kinds that change a file on disk. */
    private static final Set<String> WRITING_KINDS = Set.of("edit", "delete", "move");

    private final Set<Path> files = new LinkedHashSet<>();
    private final Consumer<@Nullable Path> onChange;
    private @Nullable TranscriptModel model;
    private @Nullable Path folder;
    private boolean replaying;

    /** {@code onChange} hears each file touched after the replay, and null when the set was emptied. */
    AdeTouchedFiles(Consumer<@Nullable Path> onChange) {
        this.onChange = onChange;
    }

    /**
     * Follows {@code next}, whose relative paths are read against {@code root}: detaches from the model it followed,
     * then rebuilds the set from {@code next}'s transcript. Null follows nothing and empties the set.
     */
    void follow(@Nullable TranscriptModel next, @Nullable Path root) {
        TranscriptModel old = model;
        if (old != null) {
            old.detach(this);
        }
        model = next;
        folder = root;
        files.clear();
        if (next != null) {
            replaying = true;
            try {
                next.attach(this);
            } finally {
                replaying = false;
            }
        }
    }

    /** The touched files, in the order they were first touched (normalized absolute paths). */
    Set<Path> files() {
        return files;
    }

    boolean contains(Path file) {
        return files.contains(file);
    }

    @Override
    public void apply(TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.ToolCall call -> {
                AcpJson.ToolCall c = call.call();
                if (c.kind() == null || !WRITING_KINDS.contains(c.kind())) {
                    return;
                }
                for (AcpJson.Location location : c.locations()) {
                    add(location.path());
                }
                for (DiffPreview diff : c.diffs()) {
                    add(diff.path());
                }
            }
            case TranscriptEvent.TurnFiles turn -> {
                for (TranscriptEvent.FileChange change : turn.files()) {
                    add(change.file().toString());
                }
            }
            case TranscriptEvent.Cleared _ -> {
                files.clear();
                if (!replaying) {
                    onChange.accept(null);
                }
            }
            default -> {}
        }
    }

    private void add(@Nullable String path) {
        Path file = resolve(path, folder);
        if (file != null && files.add(file) && !replaying) {
            onChange.accept(file);
        }
    }

    /** {@code path} as a normalized absolute path, relative ones read against {@code root}; null when it is none. */
    static @Nullable Path resolve(@Nullable String path, @Nullable Path root) {
        if (path == null || path.isBlank()) {
            return null;
        }
        try {
            Path p = Path.of(path);
            if (!p.isAbsolute()) {
                if (root == null) {
                    return null;
                }
                p = root.resolve(p);
            }
            return p.toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }
}
