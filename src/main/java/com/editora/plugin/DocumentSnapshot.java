package com.editora.plugin;

/**
 * A file's text at one moment, as a {@link Decorator} decorates it. The text does not change under it: the user
 * may type on, and then this snapshot is {@linkplain #cancelled() cancelled} and its answer dropped.
 */
public interface DocumentSnapshot extends DocumentInfo {

    /** The whole text, lines ended by {@code \n}. */
    String text();

    /** How many lines the text has (at least 1). */
    int lineCount();

    /** Line {@code line} (0-based), without its {@code \n}. */
    String line(int line);

    /** This text's version: a later text of the same file has a higher one. */
    long version();

    /** Whether the text has moved on, so this answer will be dropped: a long pass can return early. */
    boolean cancelled();
}
