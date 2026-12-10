package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.editor.EditorBuffer;
import com.editora.process.ExecTargets;
import com.editora.process.ProgramArgs;
import com.editora.run.PythonWebApps;
import com.editora.run.RunConfigDefaults;
import com.editora.run.ScriptRunCommand;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * What a window suggests when a run configuration is made from the active file: a configuration for a script or a
 * web app's development server, a blank one of the file's type, the main class, and the program arguments
 * remembered for a file. It lived inside {@code MainController}; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class WindowRunSuggestions {

    private final MainController mc;

    WindowRunSuggestions(MainController mc) {
        this.mc = mc;
    }

    /** The remembered program-arguments string for {@code path} ("" when none); shared with debug launches. */
    String programArgsFor(@Nullable Path path) {
        String s = path == null
                ? null
                : mc.config.getWorkspaceState().getProgramArgs().get(path.toString());
        return s == null ? "" : s;
    }

    /** A configuration for the active Python, shell, Groovy or Kotlin file (Add / Save as Run Configuration), or null. */
    com.editora.config.@Nullable RunConfiguration suggestedScriptConfiguration() {
        EditorBuffer b = mc.activeBuffer();
        Path file = b == null ? null : b.getPath();
        if (b == null || file == null) {
            return null;
        }
        String type = runConfigTypeOf(b);
        if (ScriptRunCommand.PYTHON.equals(type)) {
            // A web app's file: its development server (manage.py runserver, flask, uvicorn). Packages looked
            // for on this machine only.
            boolean here = ExecTargets.runsHere(file) && !Vfs.isRemote(file);
            PythonWebApps.Server web = PythonWebApps.serve(
                    file,
                    b.getContent(),
                    ProgramArgs.tokenize(programArgsFor(file)), // Flask's and uvicorn's go after
                    d -> here && Files.isRegularFile(d.resolve("__init__.py")));
            if (web != null) {
                return RunConfigDefaults.forWebApp(web, file, mc.windowProjectRoot());
            }
        }
        // (forScript answers null for the types that launch no script file: Java, make, npm.)
        return type == null ? null : RunConfigDefaults.forScript(type, file, mc.windowProjectRoot());
    }

    /**
     * A blank configuration of the type that launches the active file, or null when no type does: what Run
     * Configurations → Add starts from when the file is not itself something to launch (a makefile, a
     * {@code package.json}, a script not saved yet), so its Type is not Java whatever is open.
     */
    com.editora.config.@Nullable RunConfiguration suggestedBlankConfiguration() {
        EditorBuffer b = mc.activeBuffer();
        if (b == null) {
            return null;
        }
        String type = runConfigTypeOf(b);
        return type == null ? null : RunConfigDefaults.blankOfType(type, b.getPath(), mc.windowProjectRoot());
    }

    private static @Nullable String runConfigTypeOf(EditorBuffer b) {
        Path name = b.getPath() == null ? null : b.getPath().getFileName();
        return RunConfigDefaults.typeFor(name == null ? null : name.toString(), b.getLanguage());
    }

    /**
     * The main class a new run configuration should start from: the one the active Java file's project
     * declares, else the first {@code main} in that file. Null when there is nothing to suggest.
     *
     * <p>Shared by {@code run.saveConfig} and Run Configurations → Add, so the two cannot disagree
     * about what "the obvious main class here" is.
     */
    @Nullable
    String suggestedMainClass() {
        return mc.mainClassSuggestions.suggest(mc.activeBuffer()); // worked out off the FX thread (PERF-01)
    }
}
