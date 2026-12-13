package com.editora.ui;

import java.nio.file.Path;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

/**
 * Tells the HTML preview's server of each file the chat's agent writes, while the Preview pane shows the chat
 * (docs/ade-browser.md, "Links to the rest of Editora", B5), so a page of the chat's folder it serves reloads, as the
 * IDE's live preview reloads on an edit: every edit, delete or move the agent's tool calls finish, and every file of a
 * turn's summary. What the transcript held before the pane followed it is not told again. FX thread, as the model's
 * events are.
 */
final class AdeHtmlReloads implements TranscriptView {

    private static final Set<String> WRITING_KINDS = Set.of("edit", "delete", "move");

    private final Consumer<Path> changed;
    private @Nullable TranscriptModel model;
    private @Nullable Path folder;
    private boolean replaying;

    AdeHtmlReloads(Consumer<Path> changed) {
        this.changed = changed;
    }

    /** Follows {@code next}, whose relative paths are read against {@code root}; null follows nothing. */
    void follow(@Nullable TranscriptModel next, @Nullable Path root) {
        TranscriptModel old = model;
        if (old != null) {
            old.detach(this);
        }
        model = next;
        folder = root;
        if (next != null) {
            replaying = true;
            try {
                next.attach(this);
            } finally {
                replaying = false;
            }
        }
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (replaying) {
            return;
        }
        switch (event) {
            case TranscriptEvent.ToolCall call -> {
                AcpJson.ToolCall c = call.call();
                if (c.kind() == null || !WRITING_KINDS.contains(c.kind()) || !"completed".equals(c.status())) {
                    return;
                }
                for (AcpJson.Location location : c.locations()) {
                    tell(location.path());
                }
                for (DiffPreview diff : c.diffs()) {
                    tell(diff.path());
                }
            }
            case TranscriptEvent.TurnFiles turn -> {
                for (TranscriptEvent.FileChange change : turn.files()) {
                    tell(change.file().toString());
                }
            }
            default -> {}
        }
    }

    private void tell(@Nullable String path) {
        Path file = AdeTouchedFiles.resolve(path, folder);
        if (file != null) {
            changed.accept(file);
        }
    }
}
