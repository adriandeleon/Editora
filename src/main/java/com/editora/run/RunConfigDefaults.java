package com.editora.run;

import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.editora.config.RunConfiguration;
import org.jspecify.annotations.Nullable;

/**
 * What a newly added run configuration starts out as.
 *
 * <p>Run Configurations → <b>Add</b> used to create a wholly blank Java configuration, which is
 * unrunnable until you fill the main class in — and running it before you did reported a language-server
 * stack trace (#795). It now starts from whatever the window can tell about the active file, which is usually
 * the configuration you wanted.
 *
 * <p>Pure, so the naming rules are unit-testable; the caller supplies the suggestion.
 */
public final class RunConfigDefaults {

    private RunConfigDefaults() {}

    /**
     * The configuration Run Configurations → <b>Add</b> creates.
     *
     * @param suggestedMainClass the active Java file's main class, or null when there is nothing to suggest
     * @param existingNames the names already in the list, so the new one does not collide with them
     * @param fallbackName the localized "New Configuration", used when there is nothing to name it after
     */
    public static RunConfiguration newConfiguration(
            @Nullable String suggestedMainClass, Collection<String> existingNames, String fallbackName) {
        String name = uniqueName(nameFor(suggestedMainClass, fallbackName), existingNames);
        return new RunConfiguration(name, suggestedMainClass == null ? "" : suggestedMainClass.strip(), "", "", "", "");
    }

    /**
     * A configuration for a Python or shell script — what Add and Save as Run Configuration propose when such
     * a script is the active file, instead of an empty Java configuration. Named after the file; the target is
     * its path relative to {@code projectRoot} when the script is inside it (a configuration's run resolves it
     * against the project), else absolute. Null when {@code type} is not a script type or there is no script.
     *
     * <p>The working directory is written out too — the script's own folder, the one its gutter ▶ runs it in —
     * so the saved configuration behaves exactly like ▶, and the field shows where it runs instead of a blank
     * that means something else. Blank when that folder is the project root (blank means the root).
     *
     * <p>A C, C++, Go or Rust source file is proposed the same way, with a blank working directory: blank is
     * where Debug File runs its program (the file's folder, or its CMake, Make or Cargo project's), which is only
     * known once the file's project has been looked for.
     */
    public static com.editora.config.@Nullable RunConfiguration forScript(
            String type, Path script, java.nio.file.@Nullable Path projectRoot) {
        if (script == null
                || !(ScriptRunCommand.PYTHON.equals(type)
                        || ScriptRunCommand.SHELL.equals(type)
                        || ScriptRunCommand.NODE.equals(type)
                        || ScriptRunCommand.isJvmScript(type)
                        || ScriptRunCommand.isCompiled(type))
                || script.getFileName() == null
                || ScriptRunCommand.KOTLIN.equals(type)
                        && KotlinRun.shape(script.getFileName().toString()) == KotlinRun.Shape.NONE) {
            return null; // (a Gradle build script is Gradle's to run)
        }
        String target = script.toString();
        Path folder = script.normalize().getParent();
        String workingDir = folder == null ? "" : folder.toString();
        if (projectRoot != null
                && script.getFileSystem() == projectRoot.getFileSystem()
                && script.normalize().startsWith(projectRoot.normalize())) {
            Path root = projectRoot.normalize();
            target = root.relativize(script.normalize()).toString();
            workingDir = folder == null || folder.equals(root)
                    ? ""
                    : root.relativize(folder).toString();
        }
        if (ScriptRunCommand.NODE.equals(type) || ScriptRunCommand.isCompiled(type)) {
            // Blank: the package root (nearest package.json) as the gutter ▶ runs a Node script; where Debug File
            // runs a built program.
            workingDir = "";
        }
        return new RunConfiguration(
                script.getFileName().toString(), type, target, "", "", "", "", workingDir, "", "", "");
    }

    /**
     * The configuration Add and Save as Run Configuration propose for a web app's file: its development server
     * ({@link PythonWebApps#serve}). Django's {@code manage.py} is a Python configuration with {@code runserver};
     * a Flask or FastAPI app a Python module one ({@code flask}, {@code uvicorn}) in the folder its module is named
     * from. Paths relative to {@code projectRoot} when inside it, as {@link #forScript} writes them.
     */
    public static RunConfiguration forWebApp(
            PythonWebApps.Server server, Path file, java.nio.file.@Nullable Path projectRoot) {
        Path name = file.getFileName();
        String label = (name == null ? file.toString() : name.toString()) + " ("
                + switch (server.framework()) {
                    case DJANGO -> "Django";
                    case FLASK -> "Flask";
                    case FASTAPI -> "FastAPI";
                }
                + ")";
        String args = RunService.commandLine(server.args());
        if (server.module() == null) {
            RunConfiguration script = forScript(ScriptRunCommand.PYTHON, file, projectRoot);
            String target = script == null ? file.toString() : script.target();
            String workingDir = script == null ? "" : script.workingDir();
            return new RunConfiguration(
                    label, ScriptRunCommand.PYTHON, target, "", "", args, "", workingDir, "", "", "");
        }
        Path folder = server.folder().normalize();
        String workingDir = folder.toString();
        if (projectRoot != null
                && folder.getFileSystem() == projectRoot.getFileSystem()
                && folder.startsWith(projectRoot.normalize())) {
            workingDir = projectRoot.normalize().relativize(folder).toString();
        }
        return new RunConfiguration(
                label, ScriptRunCommand.PYTHON_MODULE, server.module(), "", "", args, "", workingDir, "", "", "");
    }

    /**
     * A Spring Boot app configuration for the application class {@code mainClass}, named after it (and not as one of
     * {@code existingNames}): what a Spring Boot project that has none is given, and what Add makes in one. Profiles,
     * working directory and build step blank: the project's defaults.
     */
    public static RunConfiguration springBootApp(String mainClass, Collection<String> existingNames) {
        String fqn = mainClass.strip();
        return new RunConfiguration(
                uniqueName(nameFor(fqn, fqn), existingNames),
                ScriptRunCommand.SPRING_BOOT,
                "",
                fqn,
                "",
                "",
                "",
                "",
                "",
                "");
    }

    /**
     * The run configuration type that launches a file named {@code fileName} written in {@code language}, or
     * null when no type does (a Markdown note, a C# file). {@code package.json} is npm's, a makefile is make's,
     * and a script goes by its language — so a script with no extension, or one not saved yet, still counts —
     * as a C, C++, Go or Rust source file does. A Gradle build script is not a Kotlin file to run.
     */
    public static @Nullable String typeFor(@Nullable String fileName, @Nullable String language) {
        if (fileName != null && fileName.equalsIgnoreCase("package.json")) {
            return ScriptRunCommand.NPM;
        }
        if (language == null) {
            return null;
        }
        if (ScriptRunCommand.KOTLIN.equals(language)) {
            return fileName != null && KotlinRun.shape(fileName) == KotlinRun.Shape.NONE
                    ? null
                    : ScriptRunCommand.KOTLIN;
        }
        if (NodeRunPlan.isNodeLanguage(language)) {
            return ScriptRunCommand.NODE;
        }
        return switch (language) {
            case "java" -> ScriptRunCommand.JAVA;
            case "python" -> ScriptRunCommand.PYTHON;
            case "shell" -> ScriptRunCommand.SHELL;
            case "makefile" -> ScriptRunCommand.MAKE;
            case "c" -> ScriptRunCommand.C;
            case "cpp" -> ScriptRunCommand.CPP;
            case "go" -> ScriptRunCommand.GO;
            case "rust" -> ScriptRunCommand.RUST;
            case "dart" -> ScriptRunCommand.DART;
            default -> ScriptRunCommand.isJvmScript(language) ? language : null;
        };
    }

    /**
     * An unnamed configuration of {@code type} with nothing to launch filled in: what Add starts from when the
     * active file says which type is wanted but is not itself the thing to run — a makefile (the target is
     * still to be chosen), a {@code package.json} (so is the script), a script that has no file yet.
     *
     * <p>A make or npm configuration runs in {@code file}'s folder, so that is written out as the working
     * directory: relative to {@code projectRoot} when inside it, and blank when it is the root itself.
     */
    public static RunConfiguration blankOfType(
            String type, java.nio.file.@Nullable Path file, java.nio.file.@Nullable Path projectRoot) {
        String workingDir = "";
        Path folder = file == null ? null : file.normalize().getParent();
        if (folder != null && (ScriptRunCommand.MAKE.equals(type) || ScriptRunCommand.NPM.equals(type))) {
            workingDir = folder.toString();
            if (projectRoot != null
                    && folder.getFileSystem() == projectRoot.getFileSystem()
                    && folder.startsWith(projectRoot.normalize())) {
                workingDir = projectRoot.normalize().relativize(folder).toString();
            }
        }
        return new RunConfiguration("", type, "", "", "", "", "", workingDir, "", "", "");
    }

    /**
     * The main class a {@code .java} file picked with Run Configurations → Main class → <b>Browse…</b> launches,
     * so nobody has to work a fully qualified name out by hand. A {@code static void main} the file declares
     * wins (the one in the class named after the file first); otherwise the file's package plus its name — a
     * Java 25 instance {@code void main()} or a multi-line signature the scanner does not see still runs as
     * that class. Null when {@code fileName} is not a {@code .java} file.
     */
    public static @Nullable String mainClassForSource(String source, String fileName) {
        if (fileName == null || !fileName.endsWith(".java") || fileName.length() == ".java".length()) {
            return null;
        }
        String stem = fileName.substring(0, fileName.length() - ".java".length());
        List<MainMethodScanner.MainMethod> mains = MainMethodScanner.scan(source);
        for (MainMethodScanner.MainMethod main : mains) {
            if (nameFor(main.fqn(), "").equals(stem)) {
                return main.fqn();
            }
        }
        if (!mains.isEmpty()) {
            return mains.get(0).fqn();
        }
        String pkg = MainMethodScanner.packageOf(source);
        return pkg.isEmpty() ? stem : pkg + "." + stem;
    }

    /**
     * The name a configuration gets when its main class changes from {@code oldMainClass} to
     * {@code newMainClass}: still named after nothing in particular — blank, "New Configuration" or the old
     * class ({@code (2)}-suffixed or not) — it is renamed after the new class, as Add would have named it;
     * a name the user typed is kept.
     */
    public static String renamedForMainClass(
            String currentName,
            String oldMainClass,
            String newMainClass,
            String fallbackName,
            Collection<String> otherNames) {
        String stem = currentName == null ? "" : currentName.strip().replaceFirst(" \\(\\d+\\)$", "");
        boolean placeholder = stem.isEmpty()
                || stem.equalsIgnoreCase(fallbackName)
                || stem.equalsIgnoreCase(nameFor(oldMainClass, fallbackName));
        return placeholder ? uniqueName(nameFor(newMainClass, fallbackName), otherNames) : currentName;
    }

    /** {@code cfg} renamed with a {@link #uniqueName} among {@code existingNames}. */
    public static RunConfiguration uniquelyNamed(RunConfiguration cfg, Collection<String> existingNames) {
        // A copy of every field but the name: rebuilding it field by field dropped the ones added later
        // (Run in Terminal, the deployment).
        return cfg.withName(uniqueName(cfg.name(), existingNames));
    }

    /**
     * A name for a configuration launching {@code mainClass} — its simple name ({@code com.example.App} →
     * {@code App}), or {@code fallback} when there is nothing to name it after.
     *
     * <p>Named after the class rather than left as "New configuration" for the same reason IDEs do it: the
     * list is read at a glance, and three entries all reading "New configuration" tell you nothing.
     */
    public static String nameFor(@Nullable String mainClass, String fallback) {
        if (mainClass == null || mainClass.isBlank()) {
            return fallback;
        }
        String fqn = mainClass.strip();
        int dot = fqn.lastIndexOf('.');
        // A trailing dot leaves an empty simple name, which the isBlank check below turns into the fallback
        // — returning the whole string would name the configuration "com.example.".
        String simple = dot < 0 ? fqn : fqn.substring(dot + 1);
        return simple.isBlank() ? fallback : simple;
    }

    /**
     * {@code base}, or {@code base (2)}, {@code base (3)}… until it collides with nothing in {@code existing}.
     *
     * <p><b>Not cosmetic.</b> Each configuration is registered as synthetic {@code run.config.<slug>} and
     * {@code debug.config.<slug>} commands so it can be found in the palette and given a keybinding, and the
     * slug comes from the name — so two configurations sharing a name share both ids, and the second
     * silently overwrites the first's commands.
     * Adding twice from the same file would otherwise produce that collision every time, since both would be
     * named after the same class.
     *
     * <p>Compared case-insensitively, because the slug is: {@code App} and {@code app} both slug to
     * {@code app} and would collide just the same.
     */
    public static String uniqueName(String base, Collection<String> existing) {
        Set<String> taken = new HashSet<>();
        if (existing != null) {
            for (String e : existing) {
                if (e != null) {
                    taken.add(e.strip().toLowerCase(Locale.ROOT));
                }
            }
        }
        String stem = base == null ? "" : base.strip();
        if (!taken.contains(stem.toLowerCase(Locale.ROOT))) {
            return stem;
        }
        // Bounded so a pathological list cannot spin; past the cap the caller gets a colliding name, which is
        // the behaviour it had before this existed rather than a hang.
        for (int n = 2; n < 1000; n++) {
            String candidate = stem + " (" + n + ")";
            if (!taken.contains(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
        }
        return stem;
    }
}
