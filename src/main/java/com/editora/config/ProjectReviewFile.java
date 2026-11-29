package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.config.migration.ConfigMigrations;
import com.editora.config.migration.ConfigSchema;
import com.editora.config.migration.NewerThanSupportedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * A repository's review threads kept in the repository itself, {@code .editora/reviews.json}, when the user chose to
 * keep them in the project (the {@code reviewsInProject} setting): the file can be committed and shared. The same
 * shape as {@code reviews.json} ({@link ReviewStore}), with the one repository under the key {@value #KEY}. Reads
 * and writes the disk: call it off the FX thread.
 */
public final class ProjectReviewFile {

    private static final Logger LOG = Logger.getLogger(ProjectReviewFile.class.getName());

    /** The repository's key inside the file: the repository itself. */
    public static final String KEY = ".";

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private ProjectReviewFile() {}

    /** The mapper the file is read and written with (indented, so a committed file diffs well). */
    static ObjectMapper json() {
        return JSON;
    }

    /** Where {@code root}'s threads are kept. */
    public static Path file(Path root) {
        return root.resolve(".editora").resolve("reviews.json");
    }

    /**
     * The root of the repository above {@code file} whose {@code .editora/reviews.json} exists (the nearest), or null.
     */
    public static @Nullable Path rootAbove(Path file) {
        for (Path dir = file.toAbsolutePath().getParent(); dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(file(dir))) {
                return dir;
            }
        }
        return null;
    }

    /** {@code root}'s threads; none when the file is missing or cannot be read (that is logged). */
    public static List<ReviewThread> read(Path root) {
        return readChecked(root).threads();
    }

    /**
     * What a read of a repository's file found: its threads, the bytes it held ({@code null}: no file), and why it
     * could not be used ({@code null}: it could). A file with a problem must not be written over: it may be a Git
     * merge with conflict markers, or a newer Editora's, and holds threads that are not in {@code threads}.
     */
    public record Read(
            List<ReviewThread> threads,
            byte @Nullable [] raw,
            @Nullable String problem) {

        public Read {
            threads = List.copyOf(threads);
        }

        /** Nothing there: a repository with no threads yet. */
        public static Read none() {
            return new Read(List.of(), null, null);
        }
    }

    /**
     * {@code root}'s file, migrated from an older version; a file that cannot be parsed, is not a store, or was
     * written by a newer Editora comes back with no threads and its {@link Read#problem}. Reads the disk.
     */
    public static Read readChecked(Path root) {
        Path f = file(root);
        byte[] raw;
        try {
            raw = Files.isRegularFile(f) ? Files.readAllBytes(f) : null;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not read " + f, e);
            return new Read(List.of(), new byte[0], String.valueOf(e.getMessage()));
        }
        if (raw == null) {
            return Read.none();
        }
        return parse(f, raw);
    }

    /** {@code raw}, the bytes of {@code f}, as a {@link Read}. Pure apart from the log line of a problem. */
    static Read parse(Path f, byte[] raw) {
        try {
            JsonNode tree = JSON.readTree(ConfigMigrations.decodeText(raw));
            if (tree == null || !tree.isObject()) {
                throw new IOException("not a JSON object");
            }
            ObjectNode migrated = ConfigMigrations.upgrade(ConfigSchema.REVIEWS, tree, JSON);
            ReviewStore store = JSON.treeToValue(migrated, ReviewStore.class);
            return new Read(store == null ? List.of() : store.threads(KEY), raw, null);
        } catch (NewerThanSupportedException newer) {
            LOG.log(Level.WARNING, "{0} was written by a newer Editora; not writing it", f);
            return new Read(List.of(), raw, "written by a newer Editora (schema " + newer.storedVersion() + ")");
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not read " + f, e);
            return new Read(List.of(), raw, e.getClass().getSimpleName() + ": " + firstLine(e.getMessage()));
        }
    }

    private static String firstLine(@Nullable String message) {
        if (message == null) {
            return "";
        }
        int nl = message.indexOf('\n');
        return nl < 0 ? message : message.substring(0, nl);
    }

    /** The store that holds {@code threads} as the repository's file holds them. */
    static ReviewStore storeOf(List<ReviewThread> threads) {
        ReviewStore store = new ReviewStore();
        store.setThreads(KEY, threads);
        return store;
    }

    /** {@code tree}, a written project file, as its threads. */
    static List<ReviewThread> threadsOf(JsonNode tree) throws IOException {
        ReviewStore store = JSON.treeToValue(tree, ReviewStore.class);
        return store == null ? List.of() : store.threads(KEY);
    }

    /** Writes {@code root}'s threads (atomically); with none left the file is removed. */
    public static void write(Path root, List<ReviewThread> threads) {
        Path f = file(root);
        try {
            if (threads.isEmpty()) {
                Files.deleteIfExists(f);
                return;
            }
            Files.createDirectories(f.getParent());
            ReviewStore store = new ReviewStore();
            store.setThreads(KEY, threads);
            ConfigWriter.writeAtomic(f, JSON, store);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not write " + f, e);
        }
    }
}
