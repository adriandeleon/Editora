package com.editora.mcp;

import org.jspecify.annotations.Nullable;

/**
 * The text a proposed edit leaves a file with: {@code edit_buffer}'s arguments applied to the file's text, or why they
 * cannot be. What an ADE chat's proposal card shows ({@link McpChats.Sessions#reviewEdit}); the refusals are an IDE
 * window's own ({@code WindowMcpBridge.propose}), so the agent reads the same words in both. Pure.
 *
 * @param next the file's text after the edit; null when refused
 * @param refusal why the edit cannot be made; null when it can
 */
record ProposedText(@Nullable String next, @Nullable String refusal) {

    /** {@code text} (LF line ends) with {@code oldText} replaced by {@code newText}, or the whole of it replaced. */
    static ProposedText of(
            String text, @Nullable String oldText, String newText, boolean replaceAll, boolean wholeBuffer) {
        String replacement = toLf(newText);
        String next;
        if (wholeBuffer) {
            next = replacement;
        } else {
            if (oldText == null || oldText.isEmpty()) {
                return refused("old_text is required unless replace_whole_buffer is true.");
            }
            String old = toLf(oldText);
            int first = text.indexOf(old);
            if (first < 0) {
                return refused("old_text not found in the buffer.");
            }
            if (!replaceAll && text.indexOf(old, first + 1) >= 0) {
                return refused("old_text occurs more than once; pass replace_all or a longer, unique old_text.");
            }
            next = replaceAll
                    ? text.replace(old, replacement)
                    : text.substring(0, first) + replacement + text.substring(first + old.length());
        }
        if (next.equals(text)) {
            return refused("The proposed text is the buffer's text: there is nothing to change.");
        }
        return new ProposedText(next, null);
    }

    private static ProposedText refused(String why) {
        return new ProposedText(null, why);
    }

    /** {@code s} with CRLF and lone CR line ends made LF, as the buffers keep them. */
    static String toLf(String s) {
        return s.indexOf('\r') < 0 ? s : s.replace("\r\n", "\n").replace('\r', '\n');
    }
}
