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
        GIT_DIFF
    }
}
