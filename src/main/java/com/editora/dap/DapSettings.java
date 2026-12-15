package com.editora.dap;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

/**
 * What every debug session of a window shares: the Debugging settings, where detection found each adapter, the
 * exception filters chosen per language, the window's breakpoints. One {@link DapManager} debugs one session; the
 * window's managers share one of these ({@link DapManager#newSession}), so a session started while another runs
 * starts with the same settings, and a setting changed reaches every one's next session. Mutable, package-private:
 * {@link DapManager} reads and writes it; fields are FX-thread unless volatile.
 */
final class DapSettings {

    boolean enabled;
    String pluginPath = "";
    List<String> bundlePaths = List.of();

    // Python (debugpy, stdio) + JavaScript (vscode-js-debug, socket) — the standalone adapters.
    boolean pythonEnabled;
    /** The interpreter ("" ⇒ python3 on the PATH). */
    String pythonCommand = "";
    /** The resolved PYTHONPATH folder for debugpy (null ⇒ rely on the interpreter). */
    @Nullable
    Path debugpyDir;

    boolean pythonAvailable;

    /** A Python program's subprocesses are debugged, each in a session of its own (debugpy's {@code subProcess}). */
    boolean pythonSubprocesses = true;

    boolean jsEnabled;
    /** The configured dapDebugServer.js path or folder ("" ⇒ found by itself). */
    String jsPath = "";
    /** The resolved dapDebugServer.js (null ⇒ not found). */
    @Nullable
    Path jsServer;

    boolean jsAvailable;

    /**
     * The external adapters detection found, by adapter language: the executable each is started with (a configured
     * path, or the command found on the PATH). See {@link DapManager#configureExternal}.
     */
    final Map<String, String> externalLocated = new ConcurrentHashMap<>();

    /**
     * Folders put first on an external adapter's PATH, by adapter language: the Go toolchain Settings names, which
     * Delve builds the program with. Empty: the adapter finds its tools on the PATH Editora's processes get.
     */
    final Map<String, List<String>> externalPathDirs = new ConcurrentHashMap<>();

    /** The Debugging setting's Node.js ("" = automatic), see {@link com.editora.toolchain.NodeRuntimes}. */
    volatile String nodePath = "";

    /** Whether a Java launch asks the adapter to let Editora start the program (see {@link DapManager#setProgramConsole}). */
    boolean programConsole;

    /** Where a program Editora starts runs instead of the Debug console (a Terminal tab); null for the console. */
    @Nullable
    ProgramTerminal programTerminal;

    /** The window's breakpoints in open and closed files, sent to the adapter on the {@code initialized} event. */
    Supplier<List<DapModels.FileBreakpoints>> breakpointsSupplier = List::of;

    /** The exception filters chosen per adapter language; a language with none starts with the adapter's defaults. */
    final Map<String, List<String>> exceptionChoices = new HashMap<>();

    /**
     * The conditions given to adapter exception filters, per adapter language: filter id → condition, sent as
     * {@code filterOptions} where the adapter takes them. Read by a session's reader thread as it configures.
     */
    final Map<String, Map<String, String>> exceptionConditions = new java.util.concurrent.ConcurrentHashMap<>();

    /** Mute Breakpoints also mutes the exception stops, as IntelliJ's Mute does. */
    boolean exceptionsMuted;

    /**
     * Language → exception filters turned on for its exception breakpoints, beyond the user's choice: the adapter
     * must stop on thrown exceptions for Editora to check their type ({@link DapClient#setExtraExceptionFilters}).
     */
    final Map<String, List<String>> exceptionExtras = new HashMap<>();

    /**
     * Language → the exception types its exception breakpoints name, when its adapter can be told them in place of
     * {@link #exceptionExtras} ({@link PythonExceptionTypes}; {@link DapClient#setExtraExceptionFilters(List, List)}).
     */
    final Map<String, List<String>> exceptionTypes = new HashMap<>();

    /** Don't step into: every language's filters, as Settings keeps them ({@link StepFilters}). */
    volatile List<StepFilter> stepFilters = List.of();

    /** The evaluation time limit in seconds, 0 for none ({@link EvaluationLimits}): told to each session as it starts. */
    volatile int evaluationTimeLimit = EvaluationLimits.DEFAULT_SECONDS;

    /** Go: which goroutines Delve lists and how it names them ({@link GoGoroutines}); told to each Go session. */
    volatile GoGoroutines.Options goGoroutines = GoGoroutines.Options.DEFAULT;

    /** Python: breakpoints in Django and Jinja templates ({@link PythonTemplates}); told to each Python session. */
    volatile PythonTemplates.Mode pythonTemplates = PythonTemplates.Mode.AUTO;

    /**
     * Set when the running jdtls already advertises the java-debug commands — some distributions (e.g. Homebrew's
     * jdtls) ship and auto-load the plugin, so there is no jar to find and nothing to inject, yet debugging works.
     * Pushed by the controller from the LSP capabilities (#711).
     */
    volatile boolean serverProvidesJavaDebug;

    /** What java-debug is told before each Java session (step filters, statics, exception types). */
    JavaDebugSettings javaDebugSettings = JavaDebugSettings.defaults();

    /** Numbers are shown in hexadecimal. */
    volatile boolean hexValues;

    /** The method breakpoints and field watchpoints in force; empty while breakpoints are muted. */
    volatile List<DapModels.MemberBreakpoint> memberBreakpoints = List.of();
}
