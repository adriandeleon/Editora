package com.editora.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import com.editora.agent.AcpFsGuard;
import com.editora.diff.BinaryDiff;
import com.editora.editops.LineEndings;
import com.editora.editorconfig.EditorConfigCharset;
import org.jspecify.annotations.Nullable;

/**
 * What an agent's {@code fs/write_text_file} does to a file that has no open buffer: the bytes that go to disk
 * and the text that is kept in Local History first.
 *
 * <p>An open buffer has a recovery path of its own — the edit is undoable and nothing reaches the disk until
 * the user saves. A file with no tab has neither, and the write used to be {@code content.getBytes(UTF_8)}
 * over whatever was there: the previous bytes were gone, and a Latin-1, UTF-16, BOM-marked or CRLF file came
 * back as BOM-less UTF-8 with the agent's line endings. The replacement is now written the way the editor
 * itself would save that file, and the text it replaces is handed to the caller to record beforehand.
 *
 * <p>Pure apart from reading the target; unit-tested against a temp directory.
 */
public final class AgentFileWrites {

    /**
     * A replacement ready to be written.
     *
     * @param existing the bytes the write is conditional on, or {@code null} when the file does not exist
     * @param previousText {@code existing} as the editor would show it ({@code \n} line ends) — the Local
     *     History pre-image — or {@code null} when the file does not exist
     * @param currentText {@code existing} decoded with its own line terminators — what a read would have
     *     served the agent — or {@code null} when the file does not exist
     * @param replacement the bytes to write
     * @param replacementText {@code replacement} as a later read will serve it
     */
    public record Plan(
            byte @Nullable [] existing,
            @Nullable String previousText,
            @Nullable String currentText,
            byte[] replacement,
            String replacementText) {}

    private AgentFileWrites() {}

    /** The text of {@code bytes} as the editor would read the file: BOM, {@code .editorconfig}, UTF-8, stand-in. */
    public static String decode(byte[] bytes, @Nullable String editorConfigCharset) {
        return EditorConfigCharset.decodeLossless(bytes, editorConfigCharset).text();
    }

    /**
     * Prepares replacing {@code file} with {@code content}, or explains why the editor will not do it.
     *
     * @param editorConfigCharset the {@code .editorconfig} charset for the file, or {@code null}
     */
    public static Plan plan(Path file, String content, @Nullable String editorConfigCharset) throws IOException {
        String body = content == null ? "" : content;
        byte[] existing = null;
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Refused: not a regular file: " + file);
            }
            if (!Files.isWritable(file)) {
                // The replacement is a rename over the target, which its own permission bits do not stop.
                throw new IOException("Refused: " + file + " is read-only");
            }
            if (Files.size(file) > AcpFsGuard.MAX_READ_BYTES) {
                throw new IOException("Refused: " + file + " is too large to replace through the editor ("
                        + (AcpFsGuard.MAX_READ_BYTES / (1024 * 1024)) + " MB limit)");
            }
            existing = Files.readAllBytes(file);
            if (BinaryDiff.isProbablyBinary(existing)) {
                throw new IOException(
                        "Refused: " + file + " is not a text file; replacing it with text would" + " destroy it");
            }
        }
        byte[] replacement = restoredBytes(body, existing, editorConfigCharset);
        String current = existing == null ? null : decode(existing, editorConfigCharset);
        return new Plan(
                existing,
                current == null ? null : LineEndings.toLf(current),
                current,
                replacement,
                decode(replacement, editorConfigCharset));
    }

    /**
     * The bytes that write {@code text} the way the file at the path is written: its charset (a BOM, else
     * {@code .editorconfig}, else UTF-8), its byte-order mark and its dominant line terminator. A file that no longer
     * exists (or has no line break to learn from) keeps the text's own terminators. UTF-8 is used only when the text
     * has a character the charset cannot hold. Shared with Local History's restore.
     *
     * @param existing the bytes currently at the path, or {@code null} when there is no file
     */
    public static byte[] restoredBytes(String text, byte @Nullable [] existing, @Nullable String editorConfigCharset) {
        String name = EditorConfigCharset.resolveName(existing, editorConfigCharset);
        String body = text;
        if (existing != null) {
            EditorConfigCharset.Decoded current = EditorConfigCharset.decodeLossless(existing, editorConfigCharset);
            name = current.charset();
            if (current.text().indexOf('\n') >= 0 || current.text().indexOf('\r') >= 0) {
                body = LineEndings.apply(LineEndings.toLf(text), LineEndings.dominant(current.text()));
            }
        }
        if (!EditorConfigCharset.canEncode(body, name)) {
            name = EditorConfigCharset.UTF_8;
        }
        if (existing != null) {
            // The mark as the file has it: a BOM-less UTF-16 file (its charset from .editorconfig) used to come
            // back with one, which every tool that read it without a mark then saw as two stray bytes.
            return EditorConfigCharset.encode(body, name, EditorConfigCharset.detectByBom(existing) != null);
        }
        return EditorConfigCharset.encode(body, name);
    }
}
