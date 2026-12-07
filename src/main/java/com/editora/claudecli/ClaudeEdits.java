package com.editora.claudecli;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * What a file will hold after one of the CLI's file tools runs, worked out from the tool's input and the file's text
 * now, for the diff a permission request shows. Pure. Null when it cannot be told (a notebook, an edit whose old text
 * is not in the file): the request then shows no diff, and the CLI itself reports the failure.
 */
public final class ClaudeEdits {

    private ClaudeEdits() {}

    /** The text after {@code tool} runs with {@code input} on a file that holds {@code before} (null: none yet). */
    public static @Nullable String after(String tool, JsonNode input, @Nullable String before) {
        return switch (tool) {
            case "Write" ->
                input.path("content").isTextual() ? input.path("content").asText() : null;
            case "Edit" ->
                before == null
                        ? null
                        : replace(
                                before,
                                input.path("old_string").asText(""),
                                input.path("new_string").asText(""),
                                input.path("replace_all").asBoolean(false));
            case "MultiEdit" -> {
                String text = before;
                for (JsonNode e : input.path("edits")) {
                    if (text == null) {
                        break;
                    }
                    text = replace(
                            text,
                            e.path("old_string").asText(""),
                            e.path("new_string").asText(""),
                            e.path("replace_all").asBoolean(false));
                }
                yield text;
            }
            default -> null;
        };
    }

    private static @Nullable String replace(String text, String old, String replacement, boolean all) {
        if (old.isEmpty()) {
            return text.isEmpty() ? replacement : null;
        }
        int at = text.indexOf(old);
        if (at < 0) {
            return null;
        }
        if (all) {
            return text.replace(old, replacement);
        }
        return text.substring(0, at) + replacement + text.substring(at + old.length());
    }
}
