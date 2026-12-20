package com.editora.objective;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * The end of the output of an objective's checks (C4), one file per piece of evidence: {@code
 * objectives/<id>.output/<evidence id>.txt}. Beside the index, not in it: the index is written whole on each change.
 * Each is readable and writable by the owner alone on a POSIX file system, at most {@link #MAX_CHARS} characters, and
 * goes when its evidence does. What is written was redacted by the caller. Off the FX thread.
 */
final class ObjectiveOutputs {

    /** Most characters kept of one check's output: its end. */
    static final int MAX_CHARS = 8_000;

    private ObjectiveOutputs() {}

    /** Keeps the end of {@code text} as evidence {@code id}'s output in {@code folder}. */
    static void write(Path folder, String id, String text) throws IOException {
        writeWhole(folder, id, end(text));
    }

    /** Keeps {@code text}, as long as the caller lets it be, as {@code id}'s in {@code folder} (C8: a report). */
    static void writeWhole(Path folder, String id, String text) throws IOException {
        Files.createDirectories(folder);
        Path file = file(folder, id);
        Files.deleteIfExists(file);
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    /** Evidence {@code id}'s output in {@code folder}; empty when none is there. */
    static String read(Path folder, String id) throws IOException {
        try {
            return Files.readString(file(folder, id), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return "";
        }
    }

    /** Deletes every output in {@code folder} but those of {@code ids}. */
    static void keepOnly(Path folder, Collection<String> ids) throws IOException {
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = list.toList();
        }
        for (Path f : files) {
            String name = String.valueOf(f.getFileName());
            if (name.endsWith(".txt") && !ids.contains(name.substring(0, name.length() - 4))) {
                Files.deleteIfExists(f);
            }
        }
    }

    /** The last {@link #MAX_CHARS} characters of {@code text}, from a line's start where there is one. */
    static String end(String text) {
        if (text.length() <= MAX_CHARS) {
            return text;
        }
        int from = text.length() - MAX_CHARS;
        int line = text.indexOf('\n', from);
        return text.substring(line >= 0 && line < text.length() - 1 ? line + 1 : from);
    }

    /** {@code id}'s file: an id is this store's own ({@code e12}), and only its letters and digits name a file. */
    private static Path file(Path folder, String id) {
        return folder.resolve(id.replaceAll("[^A-Za-z0-9]", "_") + ".txt");
    }
}
