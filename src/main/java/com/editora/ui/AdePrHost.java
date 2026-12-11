package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrWatchAnswer;
import com.editora.github.PrWatchMemo;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * What the ADE's PR pane, banner and Open PR need from git and the Forge layer (docs/ade-side-panes.md, "The PR
 * pane"). {@link AdePrServices} is the app's: git as the ADE's worktrees run it, the folder's {@code GitService} for
 * the push, and a {@link com.editora.github.GitHubService} per forge for the rest. Tests hand in a fake and never reach
 * a remote. Every answer arrives on the FX thread; every call is made on it.
 */
interface AdePrHost {

    /**
     * The branch checked out in {@code folder} against {@code base} (blank or null: the branch the repository's
     * default remote calls its default, else none). {@code branch} is the chat's own when it has a worktree; null
     * reads the one checked out.
     */
    void branch(Path folder, @Nullable String branch, @Nullable String base, Consumer<AdePr.Branch> done);

    /** Which forge {@code folder}'s repository is on, and whether its client is installed and signed in. */
    void where(Path folder, Consumer<AdePr.Where> done);

    /**
     * Pull request {@code number} on {@code forge} (0: the one of the branch checked out in {@code folder}), its
     * checks, and with {@code threads} its review threads.
     */
    void status(Path folder, Forge forge, int number, boolean threads, Consumer<AdePr.Status> done);

    /**
     * One Auto-fix poll of pull request {@code number} on {@code forge} at {@code url} ({@link
     * com.editora.github.ForgeCli#prWatch}): read-only, silent, answered on the FX thread. {@code memo} is the watch's.
     */
    void watch(
            Path folder,
            Forge forge,
            @Nullable String url,
            int number,
            PrWatchMemo memo,
            Consumer<PrWatchAnswer> done);

    /** Pushes {@code branch} from {@code folder}, setting its upstream when it has none. */
    void push(Path folder, String branch, Consumer<ProcessRunner.Result> done);

    /** Opens a pull request on {@code forge} from the branch checked out in {@code folder}; its address on stdout. */
    void create(Path folder, Forge forge, PrCreateArgs.Request request, Consumer<ProcessRunner.Result> done);

    /** The end of the failing checks' logs, as the forge gives them ({@code ""} when it gives none). */
    void failedLog(Path folder, Forge forge, List<ChecksParser.CheckRun> failing, Consumer<String> done);

    /** Opens pull request {@code number} in the IDE's review view, in the IDE window on {@code folder}. */
    void openPrInIde(Path folder, Forge forge, int number);

    /** Opens {@code file} at {@code line} (1-based) in the IDE window on {@code folder}. */
    void openInIde(Path folder, Path file, int line);

    /** Stops what the host keeps (the forge services' threads). */
    default void dispose() {}
}
