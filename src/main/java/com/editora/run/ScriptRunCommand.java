package com.editora.run;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * The launch argv for a run configuration that is <b>not</b> a Java main class.
 *
 * <p>Java configurations go through jdtls to resolve a classpath, which is why they need a project and a
 * language server. Everything else Editora can already run — a Python script, a shell script, a make target —
 * needs none of that: an interpreter and a path is the whole story. Keeping those in a pure builder means the
 * argv is unit-testable, and that a script configuration launches with no project, no language server and no
 * open Java file anywhere. NPM configurations name a package script and forward optional arguments after
 * npm's {@code --} separator.
 *
 * <p>Mirrors what {@code RunCoordinator.buildRunCommand} does for the active file, but takes its target from
 * the configuration rather than from whatever is on screen.
 */
public final class ScriptRunCommand {

    /** Configuration types this builder handles. Java is deliberately absent — it takes the jdtls path. */
    public static final String PYTHON = "python";

    /** A Python module run as {@code python -m <target>} (packages, {@code __main__.py}, relative imports). */
    public static final String PYTHON_MODULE = "python-module";

    public static final String SHELL = "shell";
    public static final String MAKE = "make";
    public static final String NPM = "npm";

    /** A Node.js script ({@code .js/.mjs/.cjs/.ts/.mts/.cts}), planned by {@link NodeRunPlan}. */
    public static final String NODE = "node";

    /** A Groovy script, run by {@code groovy} on the configuration's JDK ({@link JvmScriptRun}). */
    public static final String GROOVY = "groovy";

    /** A Scala file or {@code .sc} script, run by Scala CLI on the configuration's JDK ({@link JvmScriptRun}). */
    public static final String SCALA = "scala";

    /**
     * A Kotlin file: a script ({@code .kts}) run by {@code kotlinc -script}, or a program ({@code .kt}) compiled by
     * {@code kotlinc} and run by {@code java -jar}, both on the configuration's JDK ({@link KotlinRun}).
     */
    public static final String KOTLIN = "kotlin";

    /**
     * A Clojure file, run by the Clojure CLI, Leiningen or Babashka ({@link ClojureRun}) on the configuration's
     * JDK.
     */
    public static final String CLOJURE = "clojure";

    /**
     * A C source file: built as Debug File builds it (its CMake project, its Make project, else the file alone by
     * {@code cc}), then the program that made is run.
     */
    public static final String C = "c";

    /** A C++ source file: as {@link #C}, a lone file compiled by {@code c++}. */
    public static final String CPP = "cpp";

    /** A Go file: its package when it is in a module, else the file alone, built by {@code go} and run. */
    public static final String GO = "go";

    /** A Rust file of a Cargo package: Cargo builds it, and the program (or test binary) for the file is run. */
    public static final String RUST = "rust";

    /**
     * A Dart file: run by {@code dart run} in its package's folder, or — a Flutter app's — by {@code flutter run} on a
     * device ({@link DartRun}), decided at launch.
     */
    public static final String DART = "dart";

    public static final String JAVA = "java";

    /**
     * A Spring Boot app: a Java main class, launched (and debugged) as {@link #JAVA} is, with its active profiles in
     * the target field and the options live data needs ({@code build.SpringBootRun}).
     */
    public static final String SPRING_BOOT = "spring-boot";

    private ScriptRunCommand() {}

    /** Whether {@code type} is a script type this builder can launch (i.e. anything but {@code java}). */
    public static boolean isScript(String type) {
        return isPython(type)
                || SHELL.equals(type)
                || MAKE.equals(type)
                || NPM.equals(type)
                || NODE.equals(type)
                || isJvmScript(type)
                || isCompiled(type);
    }

    /**
     * Whether {@code type} names a source file that is built into a program first ({@link #C}, {@link #CPP},
     * {@link #GO}, {@link #RUST}), or run by its SDK's tool, which builds it ({@link #DART}): its target is that file,
     * and what is built and run for it is decided where it is launched, as Debug File decides it.
     */
    public static boolean isCompiled(@Nullable String type) {
        return C.equals(type) || CPP.equals(type) || GO.equals(type) || RUST.equals(type) || DART.equals(type);
    }

    /**
     * Whether {@code type} is a JVM language's file run through its own tool on the configuration's JDK
     * ({@link #GROOVY}, {@link #KOTLIN}, {@link #SCALA}, {@link #CLOJURE}): its type is its language id in {@link JvmScriptRun}.
     */
    public static boolean isJvmScript(String type) {
        return JvmScriptRun.supports(type);
    }

    /**
     * An npm configuration's argv under the project's own package manager ({@code manager}: its argv prefix,
     * e.g. {@code [pnpm]}): {@code <manager> run <script>}, then the arguments — after {@code --} for npm, which
     * would otherwise read them as its own; yarn, pnpm and bun hand what follows the script name to it as is.
     */
    public static List<String> npm(List<String> manager, String script, List<String> args) {
        List<String> argv = new ArrayList<>(manager);
        argv.add("run");
        argv.add(script.strip());
        if (args != null && !args.isEmpty()) {
            String exe = manager.isEmpty() ? "npm" : manager.get(0).replace('\\', '/');
            String base = exe.substring(exe.lastIndexOf('/') + 1).replaceFirst("\\.(cmd|exe|bat)$", "");
            if (base.equals("npm")) {
                argv.add("--");
            }
            argv.addAll(args);
        }
        return argv;
    }

    /** Whether {@code type} is a Python script or module (launched through {@code PythonRunPlan}). */
    public static boolean isPython(String type) {
        return PYTHON.equals(type) || PYTHON_MODULE.equals(type);
    }

    /**
     * Whether {@code type} needs a target to be launchable.
     *
     * <p>Make is the exception: a blank target means the default goal, which is exactly what a bare
     * {@code make} does, so it is a valid configuration rather than an incomplete one.
     */
    public static boolean needsTarget(String type) {
        return isPython(type)
                || SHELL.equals(type)
                || NPM.equals(type)
                || NODE.equals(type)
                || isJvmScript(type)
                || isCompiled(type);
    }

    /**
     * Builds the argv.
     *
     * @param type one of {@link #PYTHON}, {@link #SHELL}, {@link #MAKE}, or {@link #NPM}
     * @param target the script path, make target ({@code ""} = make's default goal), or NPM script name
     * @param args already-tokenized program arguments
     * @return the argv, or an empty list when the type is unknown or a required target is missing — the
     *     caller reports that rather than launching something arbitrary
     */
    public static List<String> build(String type, String target, List<String> args) {
        return build(type, target, args, null);
    }

    /**
     * As {@link #build(String, String, List)}, with a shell script's interpreter decided by
     * {@link ShellCommand#launch} (its shebang, or the configuration's Interpreter). {@code null} — or any
     * non-shell type — uses the default: {@code bash}, or {@code zsh} for a {@code .zsh} file.
     */
    public static List<String> build(
            String type, String target, List<String> args, ShellCommand.@Nullable Launch shell) {
        String t = target == null ? "" : target.strip();
        List<String> argv = new ArrayList<>();
        switch (type == null ? "" : type) {
            case PYTHON, PYTHON_MODULE -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                // The shape only — whether the configuration is complete. The real interpreter, flags and
                // environment come from PythonRunPlan (the project's venv, the configuration's Interpreter …).
                argv.add("python3");
                if (PYTHON_MODULE.equals(type)) {
                    argv.add("-m");
                }
                argv.add(t);
            }
            case SHELL -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                argv.addAll(shell == null ? List.of(ShellCommand.defaultInterpreter(t)) : shell.interpreter());
                argv.add(t);
            }
            case GROOVY, SCALA -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                // The shape only: the real tool and JDK come from JvmTools and the configuration's JDK.
                return JvmScriptRun.launch(type, JvmScriptRun.tool(type), t, List.of(), args, Map.of(), Map.of())
                        .argv();
            }
            case KOTLIN -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                // The shape only: a program's compile and `java -jar` are planned by KotlinRun at launch.
                argv.addAll(
                        KotlinRun.shape(t) == KotlinRun.Shape.PROGRAM
                                ? List.of(KotlinRun.TOOL, t)
                                : KotlinRun.scriptArgv(KotlinRun.TOOL, t, null));
            }
            case CLOJURE -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                // The shape only: the real tool (clojure, lein or bb) comes from the file and its project.
                argv.add(JvmScriptRun.tool(CLOJURE));
                argv.add("-M");
                argv.add(t);
            }
            case MAKE -> {
                argv.add("make");
                if (!t.isEmpty()) {
                    argv.add(t);
                }
            }
            case NODE -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                // The shape only; the real Node, its flags and environment come from NodeRunPlan.
                argv.add("node");
                argv.add(t);
            }
            case C, CPP, GO, RUST, DART -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                // The shape only: what is built for the file, and the program that makes, are decided at launch.
                argv.addAll(
                        switch (type) {
                            case C -> List.of("cc");
                            case CPP -> List.of("c++");
                            case GO -> List.of("go", "run");
                            case DART -> List.of("dart", "run"); // or flutter run: decided at launch
                            default -> List.of("cargo", "run");
                        });
                argv.add(t);
            }
            case NPM -> {
                if (t.isEmpty()) {
                    return List.of();
                }
                argv.add("npm");
                argv.add("run");
                argv.add(t);
                if (args != null && !args.isEmpty()) {
                    argv.add("--");
                }
            }
            default -> {
                return List.of();
            }
        }
        if (args != null) {
            argv.addAll(args);
        }
        return argv;
    }
}
