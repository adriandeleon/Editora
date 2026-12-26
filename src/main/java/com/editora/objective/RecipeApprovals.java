package com.editora.objective;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.config.SharedConfig;
import com.editora.io.AtomicFileWrite;
import com.editora.process.BlockingTasks;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The recipes, policies and agent files the developer approved (O9, C9): per project, per file, the fingerprint of the text they read before it was
 * first used. Kept in {@code objectives/recipes.json} beside the objective store, not in the trust file: an older build
 * would set aside a trust file of a newer shape, and with it every folder's trust. Approval alone uses nothing: a recipe
 * is used only in a trusted folder ({@link RecipeLoader#gate}), so a folder no longer trusted offers none, whatever was
 * approved. Thread-safe; read once on first use, written off the caller's thread.
 */
public final class RecipeApprovals {

    /** The file, in {@link ObjectiveStore#DIRECTORY_NAME}. */
    public static final String FILE = "recipes.json";

    private static final Logger LOG = Logger.getLogger(RecipeApprovals.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;

    /** Project key → file name → fingerprint; null until read. Guarded by {@code this}. */
    private @Nullable Map<String, Map<String, String>> approved;

    /** Approvals kept in {@code configDir}'s objective folder. */
    public RecipeApprovals(Path configDir) {
        this.file = configDir.resolve(ObjectiveStore.DIRECTORY_NAME).resolve(FILE);
    }

    /** {@code shared}'s approvals, one per config. */
    public static RecipeApprovals of(SharedConfig shared) {
        return shared.kept(RecipeApprovals.class, s -> new RecipeApprovals(s.getConfigDir()));
    }

    /**
     * The name a file of {@code folder} ({@link RecipeLoader#POLICIES}, {@link RecipeLoader#AGENTS}) is approved under:
     * {@code policies/engineering.json}, so it is never taken for a recipe of the same name (C9).
     */
    public static String name(String folder, String file) {
        return folder.equals(RecipeLoader.FOLDER) ? file : folder.substring(folder.lastIndexOf('/') + 1) + "/" + file;
    }

    /** The fingerprint approved for {@code project}'s recipe {@code name}; null when none is. May block, once. */
    public synchronized @Nullable String approved(Path project, String name) {
        Map<String, String> files = loaded().get(key(project));
        return files == null ? null : files.get(name);
    }

    /**
     * Records that {@code project}'s recipe {@code name} of {@code fingerprint} may be used; written off this thread.
     * The future completes once it is written (or failed to be: it is then asked about again after a restart).
     */
    public CompletableFuture<Void> approve(Path project, String name, String fingerprint) {
        synchronized (this) {
            loaded().computeIfAbsent(key(project), k -> new TreeMap<>()).put(name, fingerprint);
        }
        return CompletableFuture.runAsync(this::write, BlockingTasks.named("recipe-approvals"));
    }

    /** The approvals, read the first time. Guarded by {@code this}. */
    private Map<String, Map<String, String>> loaded() {
        Map<String, Map<String, String>> have = approved;
        if (have != null) {
            return have;
        }
        Map<String, Map<String, String>> read = new TreeMap<>();
        try {
            if (Files.isRegularFile(file)) {
                JsonNode root = JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
                root.path("approved").properties().forEach(p -> {
                    Map<String, String> files = new TreeMap<>();
                    p.getValue().properties().forEach(f -> {
                        if (f.getValue().isTextual()) {
                            files.put(f.getKey(), f.getValue().textValue());
                        }
                    });
                    read.put(p.getKey(), files);
                });
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: nothing approved, so each recipe is asked about again (the safe side)
            LOG.log(Level.WARNING, "Could not read the recipe approvals; each recipe is asked about again", e);
            read.clear();
        }
        approved = read;
        return read;
    }

    /** Writes the approvals as they are now. */
    private synchronized void write() {
        ObjectNode root = JSON.createObjectNode();
        root.put("version", 1);
        ObjectNode all = root.putObject("approved");
        loaded().forEach((project, files) -> {
            ObjectNode f = all.putObject(project);
            files.forEach(f::put);
        });
        try {
            Files.createDirectories(file.getParent());
            AtomicFileWrite.write(file, JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(root));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not keep the recipe approvals", e);
        }
    }

    /** A project's key: its real path where it has one, so a link to it is the same project. */
    static String key(Path project) {
        try {
            return project.toRealPath().toString();
        } catch (IOException | RuntimeException e) {
            return project.toAbsolutePath().normalize().toString();
        }
    }
}
