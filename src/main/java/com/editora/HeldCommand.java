package com.editora;

import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.editora.ipc.SingleInstance;
import com.editora.ipc.SingleInstance.HoldResult;
import com.editora.process.Relaunch;
import com.editora.ui.MainController;
import org.jspecify.annotations.Nullable;

/**
 * {@code editora --wait FILE} and {@code command | editora -}: launches whose process stays behind, connected to the
 * editor, until the file's tab is closed or the input has been read. The process is never the editor itself: with none
 * running it starts one on its own first, so {@code git commit} gets its answer when the tab is closed, not when the
 * user quits Editora.
 */
final class HeldCommand {

    /** How long a started editor may take until it accepts launches. */
    private static final long START_MILLIS = 60_000;

    private HeldCommand() {}

    /** Whether {@code args} ask for such a launch. */
    static boolean asked(List<String> args) {
        return App.waitFlag(args) || App.stdinArg(args);
    }

    /** Why the launch cannot be done as asked, for the terminal, or null when it can. Pure but for {@code isFolder}. */
    static @Nullable String problem(List<String> args) {
        String option = App.waitFlag(args) ? "--wait" : "-";
        if (App.newInstanceFlag(args) || App.disablePluginsFlag(args)) {
            return option + " cannot be used with --new-instance or --disable-plugins";
        }
        if (App.fileTargets(args).isEmpty() && !App.diffUiFlag(args) && !App.stdinArg(args)) {
            return "--wait needs a FILE, --diff-ui LEFT RIGHT or - to wait for";
        }
        return null;
    }

    /** Runs the launch and returns the exit status: 0 when it is over, 1 when the editor did not do it. */
    static int run(List<String> given, List<String> args, Path configDir, Path cwd, InputStream in, PrintStream err) {
        for (MainController.OpenTarget t : App.fileTargets(args)) {
            Path folder = cwd.resolve(t.file()).toAbsolutePath().getParent();
            if (App.waitFlag(args) && folder != null && !Files.isDirectory(folder)) {
                err.println("Editora: no such folder: " + folder); // the tab would fail to open, and never close
                return 1;
            }
        }
        InputStream input = App.stdinArg(args) ? in : null;
        List<String> request = App.forwardArgs(args, cwd);
        return run(
                () -> SingleInstance.hold(configDir, request, input),
                () -> Relaunch.startSeparate(given, editorArgs(args, configDir)),
                START_MILLIS,
                err);
    }

    /** The arguments of the editor to start: which configuration and how much of a session, never what to open. */
    static List<String> editorArgs(List<String> args, Path configDir) {
        List<String> out = new ArrayList<>();
        out.add("--config-dir=" + configDir.toAbsolutePath());
        if (App.devFlag(args)) {
            out.add("--dev");
        }
        if (App.noSessionFlag(args)) {
            out.add("--no-session");
        }
        return out;
    }

    /** What {@link #run} needs of the running editor. */
    interface Hold {
        HoldResult hold();
    }

    static int run(Hold hold, BooleanSupplier startEditor, long startMillis, PrintStream err) {
        HoldResult result = hold.hold();
        if (result == HoldResult.NOT_RUNNING) {
            if (!startEditor.getAsBoolean()) {
                err.println("Editora: could not start the editor. Start Editora, then run this again.");
                return 1;
            }
            long end = System.nanoTime() + startMillis * 1_000_000;
            while (result == HoldResult.NOT_RUNNING && System.nanoTime() - end < 0) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return 1;
                }
                result = hold.hold();
            }
        }
        switch (result) {
            case DONE -> {
                return 0;
            }
            case NOT_RUNNING -> err.println("Editora: the editor did not start.");
            case TOO_OLD ->
                err.println("Editora: the editor that is running is an older version. Quit it, then run this again.");
            case FAILED -> err.println("Editora: the file could not be opened.");
            case LOST -> err.println("Editora: the editor ended before the file was closed.");
        }
        return 1;
    }
}
