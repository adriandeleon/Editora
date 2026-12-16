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
 * @param line the 1-based line of a symbol or a selection (0 for none); an issue's number
 * @param text the text it carries when made (the selection, an issue's text), null when it is worked out when sent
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
        UPLOAD,
        /**
         * Text from the ADE's Terminal pane (Attach Selection to Prompt): the selection, or the last command and its
         * output, sent as a fenced block ({@code text}).
         */
        TERMINAL,
        /**
         * A forge issue a session was started from (Start from an issue, {@link AdeIssues}): its number as {@code line},
         * its address as {@code detail}, and its text as {@code text}, which the user may edit before it is sent. Sent
         * marked as the issue's text, not the user's instructions ({@link AdeIssues#sent}).
         */
        ISSUE
    }

    /** The most characters a terminal attachment's chip names of its first line. */
    static final int TERMINAL_LABEL_CHARS = 48;

    /**
     * The chip of terminal text the user attached, "Terminal: <first line>", sent as {@code text} in a fenced block;
     * {@code where} (the tab and folder) is its detail. Null for blank text.
     */
    static @Nullable AgentMention terminal(String text, String where) {
        String body = text.strip();
        if (body.isEmpty()) {
            return null;
        }
        String first = body.lines()
                .map(String::strip)
                .filter(l -> !l.isEmpty())
                .findFirst()
                .orElse("");
        if (first.length() > TERMINAL_LABEL_CHARS) {
            first = first.substring(0, TERMINAL_LABEL_CHARS - 1) + "…";
        }
        StringBuilder fenced = new StringBuilder(where.isBlank() ? "" : where.strip() + "\n");
        String fence = "```";
        while (body.contains(fence)) {
            fence += "`";
        }
        fenced.append(fence).append("console\n").append(body).append('\n').append(fence);
        return new AgentMention(
                Kind.TERMINAL,
                com.editora.i18n.Messages.tr("ade.terminal.attachChip", first),
                where,
                null,
                0,
                fenced.toString());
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
