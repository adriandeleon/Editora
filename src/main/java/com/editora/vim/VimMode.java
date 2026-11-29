package com.editora.vim;

/** The modes the engine can be in. Operator-pending is not a mode here: it is a half-typed normal command. */
public enum VimMode {
    NORMAL,
    INSERT,
    REPLACE,
    VISUAL,
    VISUAL_LINE,
    VISUAL_BLOCK,
    /** The {@code :} command line or a {@code /} / {@code ?} search being typed. */
    COMMAND_LINE;

    /** Whether this is one of the three visual modes. */
    public boolean visual() {
        return this == VISUAL || this == VISUAL_LINE || this == VISUAL_BLOCK;
    }

    /** Whether typed text goes into the document in this mode (insert and replace). */
    public boolean typing() {
        return this == INSERT || this == REPLACE;
    }
}
