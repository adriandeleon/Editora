package com.editora.objective;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * An objective's event log, {@code objectives/<id>.events.jsonl}: one JSON object per line, {@code "v":1}, appended
 * and never rewritten. Made readable and writable by the owner alone on a POSIX file system, as a chat's transcript
 * log is. The index, not the log, is what the objective is; the log is its history, in {@code seq} order. Off the FX
 * thread.
 */
final class ObjectiveEventLog {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ObjectiveEventLog() {}

    /** Appends {@code events} to {@code file}, making it if it is new. */
    static void append(Path file, List<ObjectiveEvent> events) throws IOException {
        if (events.isEmpty()) {
            return;
        }
        Files.createDirectories(file.getParent());
        if (!Files.exists(file)) {
            try {
                if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                    Files.createFile(
                            file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
                } else {
                    Files.createFile(file);
                }
            } catch (FileAlreadyExistsException e) {
                // made meanwhile: appended to below
            }
        }
        StringBuilder sb = new StringBuilder();
        for (ObjectiveEvent e : events) {
            sb.append(MAPPER.writeValueAsString(ObjectiveStoreJson.writeEvent(e)))
                    .append('\n');
        }
        Files.writeString(file, sb, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    /** The events in {@code file}, in the order written; unreadable lines skipped; empty when there is no log. */
    static List<ObjectiveEvent> read(Path file) throws IOException {
        List<ObjectiveEvent> out = new ArrayList<>();
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank()) {
                    continue;
                }
                try {
                    out.add(ObjectiveStoreJson.readEvent(MAPPER.readTree(l)));
                } catch (JacksonException | IllegalArgumentException e) {
                    // a torn last line, or a newer build's line this one cannot read: skipped
                }
            }
        } catch (NoSuchFileException e) {
            return List.of();
        }
        return out;
    }
}
