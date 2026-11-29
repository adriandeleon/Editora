package com.editora.vim;

/**
 * The editing keys of Vim's command line ({@code :help cmdline-editing}), for a one-line text field: what
 * {@code Ctrl-W}, {@code Ctrl-U} and {@code Ctrl-H} delete before the caret. Each answers {@code [from, to)}, empty
 * when there is nothing to delete. Pure.
 */
public final class VimLineEdits {

    private VimLineEdits() {}

    /** {@code Ctrl-W}: the word before the caret, and the blanks after it (Vim's word: a run of one class). */
    public static int[] deleteWord(String text, int caret) {
        int end = Math.clamp(caret, 0, text.length());
        int i = end;
        while (i > 0 && Scan.cls(text.charAt(i - 1), false) == 0) {
            i--;
        }
        if (i > 0) {
            int cls = Scan.cls(text.charAt(i - 1), false);
            while (i > 0 && Scan.cls(text.charAt(i - 1), false) == cls) {
                i--;
            }
        }
        return new int[] {i, end};
    }

    /** {@code Ctrl-U}: everything before the caret. */
    public static int[] deleteToStart(String text, int caret) {
        return new int[] {0, Math.clamp(caret, 0, text.length())};
    }

    /** {@code Ctrl-H}: the character before the caret (a whole surrogate pair). */
    public static int[] deleteChar(String text, int caret) {
        int end = Math.clamp(caret, 0, text.length());
        if (end == 0) {
            return new int[] {0, 0};
        }
        int from = end - 1;
        if (from > 0
                && Character.isLowSurrogate(text.charAt(from))
                && Character.isHighSurrogate(text.charAt(from - 1))) {
            from--;
        }
        return new int[] {from, end};
    }

    /** What {@code Ctrl-R} puts in a one-line field from a register: its lines joined by spaces, no last break. */
    public static String oneLine(String register) {
        String s = register.endsWith("\n") ? register.substring(0, register.length() - 1) : register;
        return s.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
    }
}
