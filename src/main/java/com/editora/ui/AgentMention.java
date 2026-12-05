package com.editora.ui;

import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

/**
 * Something the user attached to a prompt with {@code @}: a file, a symbol, the selection, the problems of a file or
 * the project, or the working tree's Git changes. Shown as a chip over the prompt; sent with it, as a link the agent
 * reads ({@link Kind#FILE}, {@link Kind#SYMBOL}) or as text the editor has ({@code text}, or worked out when sent).
 *
 * @param label the chip's text
 * @param detail what the suggestion list says under the label (a folder, a kind)
 * @param path the file, for a file, a symbol, a selection or a file's problems
 * @param line the 1-based line of a symbol or a selection (0 for none)
 * @param text the text it carries when made (the selection), null when it is worked out when sent
 */
record AgentMention(
        Kind kind,
        String label,
        String detail,
        @Nullable Path path,
        int line,
        @Nullable String text) {

    enum Kind {
        FILE,
        SYMBOL,
        SELECTION,
        PROBLEMS_FILE,
        PROBLEMS_PROJECT,
        GIT_DIFF,
        /** A file from anywhere on disk the user attached (📎, dropped or pasted): its text, or an image. */
        UPLOAD
    }

    /** The file extensions sent as images (to an agent that takes them). */
    static final java.util.Set<String> IMAGE_EXTENSIONS = java.util.Set.of("png", "jpg", "jpeg", "gif", "webp");

    /** Whether {@code file} is sent as an image: by its extension. Pure. */
    static boolean isImage(Path file) {
        Path name = file.getFileName();
        String n = name == null ? "" : name.toString().toLowerCase(java.util.Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot >= 0 && IMAGE_EXTENSIONS.contains(n.substring(dot + 1));
    }

    /** The chip of a file the user attached: "📎 name" (🖼 for an image), its folder as the detail. */
    static AgentMention upload(Path file) {
        Path name = file.getFileName();
        Path parent = file.getParent();
        String label = (isImage(file) ? "🖼 " : "📎 ") + (name == null ? file.toString() : name.toString());
        return new AgentMention(Kind.UPLOAD, label, parent == null ? "" : parent.toString(), file, 0, null);
    }
}
