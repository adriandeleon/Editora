package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

import com.editora.editops.LineEndings;
import org.jspecify.annotations.Nullable;

/**
 * Mark as reviewed in the ADE's Diff pane (docs/ade-side-panes.md, "Mark as reviewed"): a file is marked with a
 * fingerprint of its text as you saw it, kept in the chat's {@code SessionRecord.reviewedFiles}. A file whose text is
 * no longer the one marked is not reviewed any more: the agent (or you) changed it again. Pure.
 */
final class AdeReviewed {

    /** The fingerprint of a file that is not there (deleted). */
    static final String GONE = "-";

    private AdeReviewed() {}

    /**
     * The fingerprint of a file's {@code text}: the first 16 hex digits of the SHA-256 of its UTF-8 bytes, line ends
     * made {@code \n} first (a buffer and the file on disk agree). {@link #GONE} for no text.
     */
    static String fingerprint(@Nullable String text) {
        if (text == null) {
            return GONE;
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(LineEndings.toLf(text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e); // every JDK has it
        }
    }

    /**
     * How {@code file} is named in the marks: its path relative to the chat's {@code folder} with forward slashes when
     * it is inside it (the marks survive a worktree made again in another place), else its absolute path.
     */
    static String key(@Nullable Path folder, Path file) {
        Path f = file.toAbsolutePath().normalize();
        if (folder != null) {
            Path root = folder.toAbsolutePath().normalize();
            if (f.startsWith(root) && !f.equals(root)) {
                return root.relativize(f).toString().replace('\\', '/');
            }
        }
        return f.toString();
    }

    /** Whether {@code key} is marked as reviewed with the text that has {@code fingerprint} now. */
    static boolean reviewed(Map<String, String> marks, String key, String fingerprint) {
        return fingerprint.equals(marks.get(key));
    }

    /** Whether {@code key} was marked, but its text changed since: the mark is to be dropped. */
    static boolean stale(Map<String, String> marks, String key, String fingerprint) {
        String marked = marks.get(key);
        return marked != null && !marked.equals(fingerprint);
    }
}
