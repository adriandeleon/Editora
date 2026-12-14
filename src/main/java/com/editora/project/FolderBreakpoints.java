package com.editora.project;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import com.editora.dap.DapModels;
import org.jspecify.annotations.Nullable;

/**
 * A folder's breakpoints as the folder debugger reads and writes them (docs/ade-debugger.md §2c): the app's one
 * breakpoint store, in the bucket of the project that holds the folder, shared with every IDE window. The app
 * implements it over the store and the windows' broadcast; tests hand in a map.
 */
public interface FolderBreakpoints {

    /** One line breakpoint: its file, its 1-based line, whether it is on, and its condition ("" for none). */
    record Line(Path file, int line, boolean enabled, String condition) {}

    /**
     * What a starting session is told: every enabled line breakpoint of the folder, re-anchored against each file's
     * text on disk now. Reads the disk: call it off the FX thread.
     */
    List<DapModels.FileBreakpoints> forAdapter();

    /** {@code file}'s breakpoints as a live session is told them after a change, re-anchored. Off the FX thread. */
    DapModels.FileBreakpoints of(Path file);

    /** The line breakpoints of {@code file}, or of the whole folder with null, by file then line. */
    List<Line> list(@Nullable Path file);

    /**
     * Sets a line breakpoint at {@code line} (1-based) of {@code file}, which must be inside the folder; nothing when
     * one is there. Null once it is stored (and every IDE window was told), else why not. Off the FX thread.
     */
    @Nullable
    String set(Path file, int line);

    /** Removes the line breakpoint at {@code line} (1-based) of {@code file}. False when there was none. */
    boolean remove(Path file, int line);

    /**
     * Has {@code changed} hear a change to the folder's breakpoints made anywhere (an IDE window, another chat): the
     * file whose set changed, or null when several did. Any thread. Running the returned handle stops it.
     */
    Runnable watch(Consumer<@Nullable Path> changed);
}
