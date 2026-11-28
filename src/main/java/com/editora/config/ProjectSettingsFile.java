package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.perf.BlockingSites;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Writes one value of a project's {@code .editora/settings.json} — what Settings' Project scope does when a row
 * changes — without rewriting the rest of the file. The file is committed and edited by hand by anyone on the
 * team, so it is changed as a JSON tree: keys this Editora does not know, the template's {@code _description}
 * and {@code _examples}, and the order of what is there all stay as they were. Only the one key changes, a
 * section left empty is removed, and {@code version} is raised to {@link ProjectSettings#VERSION}.
 *
 * <p>A legacy {@code settings.toml} is converted first ({@link ProjectSettings#migrateLegacyForEditing}). A file
 * that cannot be read as JSON is not overwritten (that would lose the team's settings): the write fails with
 * {@link IOException} and the caller says so. A file from a newer Editora ({@code version} above ours) is not
 * written either: {@link NewerFileException}.
 */
public final class ProjectSettingsFile {

    /** The file was written by a newer Editora; writing it here could drop what that version keeps in it. */
    public static final class NewerFileException extends IOException {
        public NewerFileException(int version) {
            super("version " + version);
        }
    }

    private ProjectSettingsFile() {}

    /**
     * The one thread project settings files are written on, in the order the writes were asked for (PERF-01,
     * Pauta 6.2.0: a Settings row in Project scope, a toggle, Edit Project Settings are FX handlers).
     */
    private static final ExecutorService WRITES = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("project-settings-write").factory());

    /**
     * {@link #set} on the project settings writer's thread; {@code done} is told on the FX thread, with the
     * failure or {@code null}.
     */
    public static void setLater(
            Path projectRoot,
            String section,
            String key,
            @Nullable Object value,
            Consumer<@Nullable IOException> done) {
        later(() -> set(projectRoot, section, key, value), done);
    }

    /** File work on a project's settings, which may fail. */
    @FunctionalInterface
    public interface Work {
        void run() throws IOException;
    }

    /**
     * Runs {@code work} on the project settings writer's thread, after every write asked for before it, and tells
     * {@code done} on the FX thread, with the failure or {@code null}.
     */
    public static void later(Work work, Consumer<@Nullable IOException> done) {
        writes.execute(() -> {
            IOException failure = null;
            try {
                work.run();
            } catch (IOException e) {
                failure = e;
            } catch (RuntimeException e) {
                failure = new IOException(e.getMessage(), e);
            }
            IOException result = failure;
            if (Platform.isFxApplicationThread()) {
                done.accept(result); // written in place (a test's seam)
            } else {
                Platform.runLater(() -> done.accept(result));
            }
        });
    }

    /** Where {@link #later} runs its work: the writer thread, or in place for a test. */
    private static volatile Executor writes = WRITES;

    /** TEST SEAM — {@code true} writes project settings files in place (on the caller's thread); false restores. */
    public static void writeInPlaceForTest(boolean inPlace) {
        writes = inPlace ? Runnable::run : WRITES;
    }

    /**
     * Sets {@code section.key} (or the top-level {@code key} when {@code section} is null) to {@code value} —
     * a String, Boolean, Integer, List of Integers or Map of language → List of Integers — or removes it when
     * {@code value} is null, then writes the file atomically. Creates the file (and {@code .editora/}) when absent.
     */
    public static void set(Path projectRoot, String section, String key, @Nullable Object value) throws IOException {
        BlockingSites.enter("ProjectSettingsFile.set");
        Path file = ProjectSettings.migrateLegacyForEditing(projectRoot);
        ObjectNode root = read(file);
        JsonNode v = root.get("version");
        if (v != null && v.canConvertToInt() && v.asInt() > ProjectSettings.VERSION) {
            throw new NewerFileException(v.asInt());
        }
        ObjectNode target = root;
        if (section != null) {
            JsonNode existing = root.get(section);
            target = existing instanceof ObjectNode o ? o : root.putObject(section);
        }
        if (value == null) {
            target.remove(key);
        } else {
            target.set(key, ProjectSettings.JSON.valueToTree(value));
        }
        if (section != null && target.isEmpty()) {
            root.remove(section);
        }
        root.put("version", ProjectSettings.VERSION);
        Files.createDirectories(file.getParent());
        ConfigWriter.writeAtomic(file, ProjectSettings.JSON, root);
    }

    private static ObjectNode read(Path file) throws IOException {
        if (!Files.exists(file)) {
            return ProjectSettings.JSON.createObjectNode();
        }
        JsonNode node = ProjectSettings.JSON.readTree(file.toFile()); // throws on malformed JSON: keep the file
        if (node == null || node.isMissingNode() || node.isNull()) {
            return ProjectSettings.JSON.createObjectNode();
        }
        if (!(node instanceof ObjectNode object)) {
            throw new IOException("not a JSON object");
        }
        return object;
    }
}
