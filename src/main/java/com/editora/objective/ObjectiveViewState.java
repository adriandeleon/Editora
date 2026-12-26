package com.editora.objective;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.io.AtomicFileWrite;
import com.editora.process.BlockingTasks;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * How the developer left the objectives' views (C1, docs/design/ade/comparison-plan.md): which cards were open, and
 * Mission Control's filter and its dense list. Kept in {@code objectives/view.json} beside the store, not in the
 * store's index: it is no part of an objective, and an older build reads the index without it. Read once, written off
 * the caller's thread; an unreadable file is the defaults. Thread-safe.
 */
public final class ObjectiveViewState {

    /** The file, in {@link ObjectiveStore#DIRECTORY_NAME}. */
    public static final String FILE = "view.json";

    /** The filter Mission Control opens with when none was kept. */
    public static final String ALL = "ALL";

    private static final Logger LOG = Logger.getLogger(ObjectiveViewState.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper();

    /** What is kept. */
    public record View(Set<String> open, String filter, boolean dense) {

        /** Nothing open, every objective listed, one row each of two lines. */
        public static final View DEFAULT = new View(Set.of(), ALL, false);

        public View {
            open = Set.copyOf(new LinkedHashSet<>(open));
            filter = filter.isBlank() ? ALL : filter;
        }

        /** With {@code open} for the open cards. */
        public View withOpen(Set<String> open) {
            return new View(open, filter, dense);
        }

        /** With Mission Control's {@code filter} and {@code dense}. */
        public View withMission(String filter, boolean dense) {
            return new View(open, filter, dense);
        }
    }

    private final Path file;

    /** What was read, then what was last kept; null until read. Guarded by {@code this}. */
    private @Nullable View view;

    /** The view kept in {@code configDir}'s objective folder; the window's is {@link ObjectiveStores#view}. */
    public ObjectiveViewState(Path configDir) {
        this.file = configDir.resolve(ObjectiveStore.DIRECTORY_NAME).resolve(FILE);
    }

    /** The view as last kept; the defaults when nothing was, or it cannot be read. May block, once. */
    public synchronized View get() {
        View have = view;
        if (have == null) {
            have = read(file);
            view = have;
        }
        return have;
    }

    /** Keeps {@code next}; written off this thread. The future completes once it is written, or failed to be. */
    public CompletableFuture<Void> set(View next) {
        synchronized (this) {
            if (next.equals(view)) {
                return CompletableFuture.completedFuture(null);
            }
            view = next;
        }
        return CompletableFuture.runAsync(this::write, BlockingTasks.named("objective-view"));
    }

    /** {@code file}'s view; the defaults when it is not there or cannot be read. */
    static View read(Path file) {
        try {
            if (!Files.isRegularFile(file)) {
                return View.DEFAULT;
            }
            JsonNode root = JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
            Set<String> open = new LinkedHashSet<>();
            for (JsonNode n : root.path("open")) {
                if (n.isTextual() && !n.textValue().isBlank()) {
                    open.add(n.textValue());
                }
            }
            JsonNode filter = root.path("missionFilter");
            return new View(
                    open,
                    filter.isTextual() ? filter.textValue() : ALL,
                    root.path("missionDense").asBoolean(false));
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not read how the objectives' views were left; they open as new", e);
            return View.DEFAULT;
        }
    }

    /** Writes the view as it is now. */
    private synchronized void write() {
        View now = view;
        if (now == null) {
            return;
        }
        ObjectNode root = JSON.createObjectNode();
        root.put("version", 1);
        ArrayNode open = root.putArray("open");
        now.open().stream().sorted().forEach(open::add);
        root.put("missionFilter", now.filter());
        root.put("missionDense", now.dense());
        try {
            Files.createDirectories(file.getParent());
            AtomicFileWrite.write(file, JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(root));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not keep how the objectives' views were left", e);
        }
    }
}
