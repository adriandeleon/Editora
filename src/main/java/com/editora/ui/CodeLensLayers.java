package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.editor.EditorBuffer;
import com.editora.lsp.SpringBootLenses;
import org.jspecify.annotations.Nullable;

/**
 * The code lenses each open file shows, in three layers drawn together: the code-lens request's last answer, the
 * Spring Boot server's upgrade offer on a pom ({@link LspSpringBoot}), and its live notes ({@code sts/highlight}),
 * which arrive on their own and each replace the file's notes. Keyed by the file's absolute, normalized path. FX
 * thread.
 */
final class CodeLensLayers {

    private final Map<Path, List<EditorBuffer.CodeLens>> requested = new HashMap<>();
    private final Map<Path, List<EditorBuffer.CodeLens>> offers = new HashMap<>();
    private final Map<Path, List<EditorBuffer.CodeLens>> live = new HashMap<>();

    /** The key {@code file} is kept under. */
    static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    /** Replaces {@code file}'s live notes (none takes them away). */
    void setLive(Path file, List<SpringBootLenses.Lens> lenses) {
        List<EditorBuffer.CodeLens> notes = new ArrayList<>(lenses.size());
        for (SpringBootLenses.Lens lens : lenses) {
            notes.add(new EditorBuffer.CodeLens(lens.line(), lens.title(), lens));
        }
        if (notes.isEmpty()) {
            live.remove(key(file));
        } else {
            live.put(key(file), List.copyOf(notes));
        }
    }

    /** Replaces {@code file}'s offered lenses (none takes them away). */
    void setOffers(Path file, List<EditorBuffer.CodeLens> lenses) {
        if (lenses.isEmpty()) {
            offers.remove(key(file));
        } else {
            offers.put(key(file), List.copyOf(lenses));
        }
    }

    /** The code-lens request's last answer for {@code file}, or null. */
    @Nullable
    List<EditorBuffer.CodeLens> requested(Path file) {
        return requested.get(key(file));
    }

    /**
     * Keeps {@code lenses} as {@code path}'s requested lenses (null: none), and answers what the file draws: them
     * followed by its live notes, or null when it has neither.
     */
    @Nullable
    List<EditorBuffer.CodeLens> draw(@Nullable Path path, @Nullable List<EditorBuffer.CodeLens> lenses) {
        Path k = path == null ? null : key(path);
        if (k != null) {
            if (lenses == null) {
                requested.remove(k);
            } else {
                requested.put(k, lenses);
            }
        }
        List<EditorBuffer.CodeLens> offered = k == null ? null : offers.get(k);
        List<EditorBuffer.CodeLens> notes = k == null ? null : live.get(k);
        if (notes == null && offered == null && lenses == null) {
            return null;
        }
        List<EditorBuffer.CodeLens> all = new ArrayList<>();
        for (List<EditorBuffer.CodeLens> layer : java.util.Arrays.asList(lenses, offered, notes)) {
            if (layer != null) {
                all.addAll(layer);
            }
        }
        return all;
    }

    /** {@code file} closed: its lenses and live notes go with it. */
    void forget(Path file) {
        requested.remove(key(file));
        offers.remove(key(file));
        live.remove(key(file));
    }
}
