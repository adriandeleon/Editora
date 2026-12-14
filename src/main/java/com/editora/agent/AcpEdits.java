package com.editora.agent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * The files a tool call is about to change, or has changed, as the agent announces it: an agent that writes the disk
 * itself rather than through the client's {@code fs/write_text_file} (Claude Code ACP, Codex and OpenCode do, and
 * every ACP v2 agent will) leaves the client only these to keep a copy of each file before the write (docs/ade-acp-v2.md
 * §2, "The before-write layers"). Pure.
 */
public final class AcpEdits {

    private AcpEdits() {}

    /** The tool call kinds that change files. */
    static final Set<String> CHANGING = Set.of("edit", "delete", "move");

    /** Most changes one hint carries, as {@link AcpJson#MAX_DIFFS} for the panel. */
    static final int MAX_EDITS = AcpJson.MAX_DIFFS;

    /**
     * A {@code diff} content block: {@code oldText} is null for a file the call creates. The texts are whole files or
     * just the changed part, as the agent chose; {@link #before} copes with both.
     */
    public record Edit(Path file, @Nullable String oldText, String newText) {}

    /**
     * A tool call that changes files.
     *
     * @param status {@code pending}, {@code in_progress}, {@code completed} or {@code failed}; null when the update
     *     left it out
     * @param files every file it names, resolved inside the session folder, in order
     * @param edits its diff blocks, at most {@link #MAX_EDITS}
     */
    public record Hint(String toolCallId, @Nullable String status, List<Path> files, List<Edit> edits) {

        public Hint {
            files = List.copyOf(files);
            edits = List.copyOf(edits);
        }

        /** Whether the call is over: what it changed is on disk already. */
        public boolean done() {
            return "completed".equals(status) || "failed".equals(status);
        }
    }

    /**
     * Reads a {@code tool_call}, {@code tool_call_update}, or a permission request's {@code toolCall}: a hint when the
     * call changes files (its kind says so, or it carries a diff), or when it ended (an update that only says so names
     * no files, and tells that the files announced earlier are now as the call left them), else null. {@code resolve} turns the agent's path
     * into the file it means inside the session folder, or null for one outside it or refused, which is left out.
     */
    public static @Nullable Hint of(@Nullable JsonNode call, Function<String, @Nullable Path> resolve) {
        if (call == null || !call.isObject()) {
            return null;
        }
        JsonNode id = call.get("toolCallId");
        if (id == null || !id.isTextual() || id.asText().isBlank()) {
            return null;
        }
        Set<Path> files = new LinkedHashSet<>();
        List<Edit> edits = new ArrayList<>();
        boolean diffs = false;
        JsonNode content = call.get("content");
        if (content != null && content.isArray()) {
            for (JsonNode block : content) {
                if (!"diff".equals(block.path("type").asText())
                        || !block.path("path").isTextual()) {
                    continue;
                }
                diffs = true;
                Path file = resolve.apply(block.path("path").asText());
                if (file == null) {
                    continue;
                }
                files.add(file);
                if (edits.size() < MAX_EDITS && block.path("newText").isTextual()) {
                    JsonNode old = block.get("oldText");
                    edits.add(new Edit(
                            file,
                            old != null && old.isTextual() ? old.asText() : null,
                            block.path("newText").asText()));
                }
            }
        }
        String kind = call.path("kind").isTextual() ? call.path("kind").asText() : null;
        String status = call.path("status").isTextual() ? call.path("status").asText() : null;
        boolean ended = "completed".equals(status) || "failed".equals(status);
        if (!diffs && (kind == null || !CHANGING.contains(kind))) {
            // A read, a search, a command, or a status update of any call: only its end matters.
            return ended ? new Hint(id.asText(), status, List.of(), List.of()) : null;
        }
        JsonNode locations = call.get("locations");
        if (locations != null && locations.isArray()) {
            for (JsonNode l : locations) {
                if (l.path("path").isTextual()) {
                    Path file = resolve.apply(l.path("path").asText());
                    if (file != null) {
                        files.add(file);
                    }
                }
            }
        }
        if (files.isEmpty() && !ended) {
            return null;
        }
        return new Hint(id.asText(), status, List.copyOf(files), edits);
    }

    /**
     * The text a file had before an edit, worked out backwards from its text now: {@code oldText} when the edit
     * replaced the whole file ({@code current} is {@code newText}), else {@code current} with the one place that reads
     * {@code newText} put back to {@code oldText}. Null when that cannot be known: the new text is not there, or is
     * there more than once, or the edit created the file ({@code oldText} null and the file not wholly new text). A
     * file with CRLF line ends matches an edit written with LF ones, and keeps its CRLF.
     */
    public static @Nullable String before(String current, @Nullable String oldText, String newText) {
        if (current.equals(newText)) {
            return oldText;
        }
        if (oldText == null || newText.isEmpty()) {
            return null;
        }
        String found = putBack(current, oldText, newText);
        if (found != null || !current.contains("\r\n")) {
            return found;
        }
        String lf =
                putBack(current.replace("\r\n", "\n"), oldText.replace("\r\n", "\n"), newText.replace("\r\n", "\n"));
        return lf == null ? null : lf.replace("\n", "\r\n");
    }

    private static @Nullable String putBack(String current, String oldText, String newText) {
        int at = current.indexOf(newText);
        if (at < 0 || current.indexOf(newText, at + 1) >= 0) {
            return null;
        }
        return current.substring(0, at) + oldText + current.substring(at + newText.length());
    }
}
