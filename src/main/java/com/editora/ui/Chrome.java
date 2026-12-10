package com.editora.ui;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.editora.base.Os;
import com.editora.dap.DebugLanguage;
import com.editora.dap.DebugLanguages;
import com.editora.editor.debug.LineFunctions;
import com.editora.process.ElevatedSave;
import org.jspecify.annotations.Nullable;

/**
 * Pure, unit-tested decision logic for window chrome — extracted from {@link MainController} so it can be
 * tested without the JavaFX toolkit. Two concerns:
 *
 * <ul>
 *   <li><b>Effective visibility</b> of the chrome + editor view options under the two per-window overlays,
 *       <b>Zen</b> and <b>Simple UI</b> mode. Both hide UI <em>without mutating the saved prefs</em>, so the
 *       effective value is "saved pref AND not overridden". Centralizing the truth table here keeps the Zen
 *       and Simple semantics consistent and guards against regressions (Zen used to desync — see the Zen
 *       per-window fix).
 *   <li><b>Command-palette availability</b>: which command ids are <em>actionable</em>, along two independent
 *       dimensions — the {@link PaletteGates} (a feature is switched off) and the {@link PaletteContext}
 *       (the feature is on but there is nothing to act on right now). A command failing either is still
 *       listed, but grayed out and inert; {@link #disabledReason} says why, so the row can explain itself.
 * </ul>
 *
 * <p>No JavaFX dependency — {@link MainController} evaluates the live booleans and delegates the decisions.
 */
final class Chrome {

    private Chrome() {}

    // --- Effective chrome visibility. The "focus modes" (Zen and Expert) hide most of these; Simple
    //     additionally hides the breadcrumb + tool stripes (the toolbar/status/tab/menu bar stay under
    //     Simple — the menu bar keeps a reduced set of entries instead, see MenuBarModel#menus).
    //     {@code focusMode} = Zen OR Expert. The exceptions are {@link #statusBar} and {@link #lineNumbers},
    //     which Zen hides but Expert deliberately KEEPS, so they key on real Zen. ---

    /**
     * The menu bar follows the user's preference and is suppressed by both focus modes, Zen and Expert.
     * Expert used to keep it as the discoverable command surface, but in an extended window the menu bar
     * <em>is</em> the title bar's contents, and a focus mode that leaves a row of menus across the top has
     * not stripped the chrome; every command stays reachable by its keybinding and the palette. In an
     * extended window only the menus leave the header: the title and the system window buttons stay.
     *
     * <p>Simple UI mode deliberately does <em>not</em> hide it. The menu is the browsable map of what the
     * editor can do, which a beginner-facing mode needs most; what Simple mode changes is the map's
     * <em>contents</em>, via {@link MenuBarModel#menus(boolean)}.
     */
    static boolean menuBar(boolean showMenuBar, boolean focusMode) {
        return showMenuBar && !focusMode;
    }

    static boolean toolbar(boolean showToolbar, boolean focusMode) {
        return showToolbar && !focusMode;
    }

    /** The status bar is hidden by Zen but KEPT by Expert, so it stays keyed on the real {@code zen} flag. */
    static boolean statusBar(boolean showStatusBar, boolean zen) {
        return showStatusBar && !zen;
    }

    static boolean tabBar(boolean showTabBar, boolean focusMode) {
        return showTabBar && !focusMode;
    }

    static boolean breadcrumb(boolean showBreadcrumb, boolean focusMode, boolean simple) {
        return showBreadcrumb && !focusMode && !simple;
    }

    static boolean toolStripes(boolean showToolStripe, boolean focusMode, boolean simple) {
        return showToolStripe && !focusMode && !simple;
    }

    // --- Effective editor view options. Expert keeps the whole editor view (line numbers, ruler,
    //     current-line highlight, minimap), so only Zen (not focus) hides those — Expert strips just the
    //     surrounding window chrome. Whitespace guides are the one editor decoration a focus mode still
    //     hides. Simple additionally hides line numbers + minimap and removes the whole gutter. ---

    /** The column ruler is hidden by Zen but KEPT by Expert, so it keys on the real {@code zen} flag. */
    static boolean columnRuler(boolean show, boolean zen) {
        return show && !zen;
    }

    /** Current-line highlight is hidden by Zen but KEPT by Expert, so it keys on the real {@code zen} flag. */
    static boolean lineHighlight(boolean on, boolean zen) {
        return on && !zen;
    }

    /**
     * Indent guides belong to the editor view, so Expert keeps them like the ruler; Zen hides them, and so does
     * Simple UI mode, which strips the editor down to the text.
     */
    static boolean indentGuides(boolean show, boolean zen, boolean simple) {
        return show && !zen && !simple;
    }

    static boolean whitespace(boolean show, boolean focusMode) {
        return show && !focusMode;
    }

    /** Line numbers are hidden by Zen but KEPT by Expert, so they stay keyed on the real {@code zen} flag. */
    static boolean lineNumbers(boolean show, boolean zen, boolean simple) {
        return show && !zen && !simple;
    }

    /** The minimap is hidden by Zen but KEPT by Expert, so it keys on the real {@code zen} flag (Simple also
     *  hides it). */
    static boolean minimap(boolean show, boolean zen, boolean simple) {
        return show && !zen && !simple;
    }

    /** The whole gutter strip (line numbers, fold chevrons, bookmark/note/run/breakpoint/git slots). */
    static boolean gutter(boolean simple) {
        return !simple;
    }

    // --- Command-palette visibility ---

    /**
     * The optional features whose commands are grayed out in the palette while the feature is off. Each
     * flag is the feature's <em>effective</em> enabled state (already folding in Simple-UI mode where
     * applicable), as evaluated by {@code MainController}.
     *
     * <p>Adding a feature is two edits: a component here and a {@link #FEATURE_RULES} row — the rules are a
     * table rather than a chain of ifs precisely so a new feature can't be half-added (a component with no
     * rule would be unused, which the compiler flags via the record accessor never being called).
     */
    record PaletteGates(
            boolean projects,
            boolean git,
            boolean github,
            boolean gitlab,
            boolean notes,
            boolean mermaid,
            boolean diagram,
            boolean typst,
            Set<String> disabledBuildToolIds,
            boolean lsp,
            boolean http,
            boolean htmlPreview,
            boolean localHistory,
            boolean mcp,
            boolean plugins,
            boolean externalTools,
            boolean log,
            boolean testRunner,
            boolean debug,
            boolean ai,
            boolean agent,
            boolean todo,
            boolean spell,
            boolean csv,
            boolean structured,
            boolean pomPreview,
            boolean symbolIndex,
            boolean markdownLint,
            boolean editorConfig,
            /** Simple UI mode, which forces several features off on top of their own setting. Not a gate of
             *  its own — it only redirects the tooltip to the Simple-mode toggle, which is the switch that
             *  would actually help. */
            boolean simpleMode) {}

    /**
     * One feature's palette rule: while {@code enabled} is false, every command whose id starts with
     * {@code prefix} — plus any {@code extraIds} (tool-window toggles, which live under {@code tool.}) — is
     * grayed out.
     *
     * @param toggleId the command that switches this feature back on, named in the grayed row's tooltip so
     *     the tooltip is actionable rather than merely explanatory
     * @param simpleSuppressed whether Simple UI mode forces this feature off regardless of its own setting —
     *     if so, while Simple mode is on the tooltip must point at Simple mode instead of {@code toggleId},
     *     which would be a dead end
     */
    private record FeatureRule(
            Predicate<PaletteGates> enabled,
            String prefix,
            Set<String> extraIds,
            String toggleId,
            boolean simpleSuppressed) {

        boolean covers(String id) {
            return (id.startsWith(prefix) || extraIds.contains(id)) && !SETTINGS_COMMANDS.contains(id);
        }
    }

    /**
     * Commands under a gated prefix that only change a setting the Settings page lets you change while the
     * feature is off, so the palette does not grey them out either.
     */
    private static final Set<String> SETTINGS_COMMANDS = Set.of(
            "plugins.toggleRequireSignature",
            "plugins.setRegistryUrl",
            // SettingCommands (SET-06): the rows they change stay editable while their feature is off.
            "debug.changeSetting",
            "lsp.changeSetting",
            "agent.setClientCommand",
            "github.setCommand",
            "gitlab.setCommand",
            "spell.setDefaultLanguage",
            "ai.setApiKey",
            "markdownLint.setRuleSeverity");

    private static FeatureRule rule(
            Predicate<PaletteGates> enabled, String prefix, String toggleId, String... extraIds) {
        return new FeatureRule(enabled, prefix, Set.of(extraIds), toggleId, false);
    }

    /** As {@link #rule}, for a feature that Simple UI mode forces off on top of its own setting. */
    private static FeatureRule simpleRule(
            Predicate<PaletteGates> enabled, String prefix, String toggleId, String... extraIds) {
        return new FeatureRule(enabled, prefix, Set.of(extraIds), toggleId, true);
    }

    /**
     * Every optional feature's palette rule. Master enable toggles deliberately live under the never-gated
     * {@code view.}/{@code appearance.}/{@code debug.toggle*} prefixes, so turning a feature off can never
     * gray out the command that turns it back on.
     */
    private static final List<FeatureRule> FEATURE_RULES = List.of(
            rule(PaletteGates::projects, "project.", "view.toggleProjects", "tool.project"),
            simpleRule(PaletteGates::symbolIndex, "index.", "view.toggleSymbolIndex"),
            simpleRule(PaletteGates::git, "git.", "view.toggleGit", "tool.commit", "tool.gitLog"),
            simpleRule(PaletteGates::github, "github.", "view.toggleGithub", "tool.github"),
            simpleRule(PaletteGates::gitlab, "gitlab.", "view.toggleGitlab", "tool.gitlab"),
            rule(PaletteGates::notes, "notes.", "view.toggleNotes", "tool.notes"),
            rule(PaletteGates::mermaid, "mermaid.", "view.toggleMermaid"),
            rule(PaletteGates::diagram, "diagram.", "view.toggleDiagramSupport"),
            rule(PaletteGates::typst, "typst.", "view.toggleTypstSupport"),
            simpleRule(PaletteGates::lsp, "lsp.", "view.toggleLsp", "tool.problems"),
            simpleRule(PaletteGates::http, "http.", "view.toggleHttpClient"),
            rule(PaletteGates::htmlPreview, "htmlPreview.", "view.toggleHtmlPreview"),
            simpleRule(PaletteGates::localHistory, "history.", "view.toggleLocalHistory", "tool.fileHistory"),
            simpleRule(PaletteGates::mcp, "mcp.", "view.toggleMcp"),
            simpleRule(PaletteGates::plugins, "plugins.", "view.togglePlugins"),
            // External Tools has no setting of its own — Simple UI mode is the only thing that turns it off.
            simpleRule(PaletteGates::externalTools, "externalTool.", "view.toggleSimpleMode", "tool.externalTools"),
            // Language support installs a language server and debugger, which Simple UI mode turns off (Python
            // review 2, C109); Python: Select Interpreter stays, as Run File still uses it.
            simpleRule(
                    g -> !g.simpleMode(),
                    "install.languageServer",
                    "view.toggleSimpleMode",
                    "install.javaSupport",
                    "install.pythonSupport",
                    "install.jsSupport",
                    "install.shellTools"),
            simpleRule(PaletteGates::log, "log.", "view.toggleLogViewer"),
            simpleRule(PaletteGates::testRunner, "test.", "view.toggleTestRunner", "tool.testResults"),
            simpleRule(PaletteGates::debug, "debug.", "view.toggleDebug", "tool.debug"),
            simpleRule(PaletteGates::ai, "ai.", "view.toggleAi"),
            simpleRule(PaletteGates::agent, "agent.", "view.toggleAgent", "tool.agent", "view.agentLayout"),
            rule(PaletteGates::todo, "todo.", "view.toggleTodoHighlight", "tool.todo"),
            rule(PaletteGates::spell, "spell.", "view.toggleSpellCheck"),
            rule(PaletteGates::csv, "csv.", "view.toggleCsvGrid"),
            rule(PaletteGates::structured, "structured.", "view.toggleStructuredPreview"),
            rule(PaletteGates::pomPreview, "pom.", "view.togglePomPreview"),
            rule(PaletteGates::markdownLint, "markdownLint.", "view.toggleMarkdownLint"),
            rule(PaletteGates::editorConfig, "editorConfig.", "view.toggleEditorConfig"));

    /**
     * Why a command is grayed out, as an i18n key plus an optional argument. Kept as keys rather than
     * resolved text so {@link Chrome} stays a pure decision class with no message-catalog dependency —
     * {@code CommandPalette} does the {@code tr()}.
     *
     * @param messageKey the {@code palette.disabled.*} catalog key
     * @param commandArg a command id whose <em>localized title</em> fills the message's {@code {0}} (the
     *     toggle that would re-enable the feature), or null for a message with no argument
     * @param literalArg text that fills {@code {0}} as it is (a language or debugger name), when {@code commandArg}
     *     is null
     */
    record DisabledReason(
            String messageKey,
            @Nullable String commandArg,
            @Nullable String literalArg) {

        DisabledReason(String messageKey, @Nullable String commandArg) {
            this(messageKey, commandArg, null);
        }

        /** A reason whose {@code {0}} is {@code text} as it stands: a language or debugger name, not a command. */
        static DisabledReason saying(String messageKey, String text) {
            return new DisabledReason(messageKey, null, text);
        }
    }

    /**
     * Which feature gate — if any — currently covers {@code id}, along with why. Null when no gate applies.
     * Both {@link #paletteVisible} and the tooltip read this, so a rule can never gray a command without
     * also being able to explain it.
     */
    private static @Nullable DisabledReason featureReason(String id, PaletteGates g) {
        DisabledReason os = osReason(id, Os.current());
        if (os != null) {
            return os; // what the OS cannot do comes first: no setting of Editora's would change it
        }
        for (FeatureRule r : FEATURE_RULES) {
            if (!r.enabled().test(g) && r.covers(id)) {
                // Pointing at the feature's own toggle would be a dead end while Simple UI mode is forcing
                // it off, so name Simple mode instead.
                return r.simpleSuppressed() && g.simpleMode()
                        ? new DisabledReason("palette.disabled.simpleMode", "view.toggleSimpleMode")
                        : new DisabledReason("palette.disabled.featureOff", r.toggleId());
            }
        }
        for (String buildToolId : g.disabledBuildToolIds()) {
            if (id.startsWith(buildToolId + ".") || id.equals("tool." + buildToolId)) {
                return new DisabledReason("palette.disabled.buildToolOff", null);
            }
        }
        return null;
    }

    /** The commands of Save as Administrator: the save itself and the switch that offers it. */
    private static final Set<String> ADMIN_SAVE_COMMANDS = Set.of("file.saveAsAdmin", "view.toggleAdminSave");

    /**
     * The switches for the in-window menu bar: hiding it, and drawing it in the title bar. On macOS the menu
     * belongs to the system menu bar, so neither has anything to act on.
     */
    private static final Set<String> WINDOW_MENU_BAR_COMMANDS =
            Set.of("view.toggleMenuBar", "view.toggleExtendedWindow");

    /**
     * Why operating system {@code os} cannot serve command {@code id}, or null when it can. Such a command is
     * registered and listed on every OS all the same: it is grayed where it cannot run, with this as the reason,
     * never left out. Pure.
     */
    static @Nullable DisabledReason osReason(String id, Os.Kind os) {
        if (ADMIN_SAVE_COMMANDS.contains(id) && !ElevatedSave.supportedOnOs(os)) {
            return new DisabledReason("palette.disabled.adminSaveWindows", null);
        }
        if (WINDOW_MENU_BAR_COMMANDS.contains(id) && !ExtendedWindow.supportedOn(os)) {
            return new DisabledReason("palette.disabled.systemMenuBarMac", null);
        }
        return null;
    }

    /**
     * Whether command {@code id} belongs to a feature that is currently switched off. Split out of
     * {@link #paletteEnabled} so the feature dimension can be tested independently of context.
     */
    static boolean paletteVisible(String id, PaletteGates g) {
        return featureReason(id, g) == null;
    }

    // --- Command-palette context (a command whose feature is ON but which can't act right now) ---

    /**
     * What the window can act on <em>right now</em>. Distinct from {@link PaletteGates}, which is about a
     * feature being switched off: these commands are fully enabled features that simply have nothing to
     * operate on (a Git command outside a repo, a Markdown command in a Java file, a step command with no
     * suspended debug session) and would no-op with a status message if run.
     *
     * <p>Deliberately conservative — graying a command that would in fact have worked is worse than leaving
     * one lit, so only families where <em>every</em> member needs the same context are listed in
     * {@link #contextEnabled}.
     */
    record PaletteContext(
            boolean hasBuffer,
            boolean inRepo,
            boolean markdownLike,
            boolean csvFile,
            boolean httpFile,
            boolean typstFile,
            boolean hasPreview,
            boolean debugActive,
            boolean debugSuspended,
            boolean debugRestartable,
            boolean gitOperation,
            boolean exportablePreview,
            boolean printableTab,
            boolean selection,
            boolean projectMap,
            boolean terminalOpen,
            boolean debugRunning,
            boolean debugPostMortem,
            boolean debugBackward,
            boolean debugRecordable,
            @Nullable LanguageContext language,
            @Nullable AiContext ai) {

        /**
         * A context that says nothing about what the AI menu's rows act on: the neutral value for callers that are
         * not asking about them (no AI row is grayed for it).
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview,
                boolean printableTab,
                boolean selection,
                boolean projectMap,
                boolean terminalOpen,
                boolean debugRunning,
                boolean debugPostMortem,
                boolean debugBackward,
                boolean debugRecordable,
                @Nullable LanguageContext language) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    printableTab,
                    selection,
                    projectMap,
                    terminalOpen,
                    debugRunning,
                    debugPostMortem,
                    debugBackward,
                    debugRecordable,
                    language,
                    null);
        }

        /**
         * A context that says nothing about languages: the neutral value for callers that are not asking which
         * language or debugger a Run-menu row or the Java toolchain is for (no row is grayed for it).
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview,
                boolean printableTab,
                boolean selection,
                boolean projectMap,
                boolean terminalOpen,
                boolean debugRunning,
                boolean debugPostMortem,
                boolean debugBackward,
                boolean debugRecordable) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    printableTab,
                    selection,
                    projectMap,
                    terminalOpen,
                    debugRunning,
                    debugPostMortem,
                    debugBackward,
                    debugRecordable,
                    null);
        }

        /**
         * A context whose session cannot run backward nor record: the neutral value for callers that are not asking
         * about Step Back or Record Execution.
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview,
                boolean printableTab,
                boolean selection,
                boolean projectMap,
                boolean terminalOpen,
                boolean debugRunning,
                boolean debugPostMortem) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    printableTab,
                    selection,
                    projectMap,
                    terminalOpen,
                    debugRunning,
                    debugPostMortem,
                    false,
                    false);
        }

        /**
         * A context whose session, if any, runs a program rather than showing a core dump: the neutral value for
         * callers that are not asking about core dumps.
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview,
                boolean printableTab,
                boolean selection,
                boolean projectMap,
                boolean terminalOpen,
                boolean debugRunning) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    printableTab,
                    selection,
                    projectMap,
                    terminalOpen,
                    debugRunning,
                    false);
        }

        /**
         * A context whose program runs whenever its session is live and not paused — the neutral value for callers
         * that are not asking about Pause (it is greyed while the program is paused, building or ending: review 3,
         * C206).
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview,
                boolean printableTab,
                boolean selection,
                boolean projectMap,
                boolean terminalOpen) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    printableTab,
                    selection,
                    projectMap,
                    terminalOpen,
                    debugActive && !debugSuspended);
        }

        /** A context with a terminal open: the neutral value for callers that are not asking about the terminal. */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview,
                boolean printableTab,
                boolean selection,
                boolean projectMap) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    printableTab,
                    selection,
                    projectMap,
                    true);
        }

        /**
         * A context with nothing but a buffer to print — the active tab can be printed when it is one —
         * some text selected in it, and the Project Map on screen: the neutral values for callers that
         * are not asking about printing.
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation,
                boolean exportablePreview) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    exportablePreview,
                    hasBuffer,
                    hasBuffer,
                    true);
        }

        /**
         * A context whose preview, if it has one, can be exported and printed — every preview but the
         * {@code .http} response panel (see {@code EditorBuffer.hasExportablePreview}).
         */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable,
                boolean gitOperation) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    gitOperation,
                    hasPreview);
        }

        /** A context with no merge, rebase, cherry-pick or revert in progress in its repository. */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended,
                boolean debugRestartable) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    debugRestartable,
                    false);
        }

        /** A context whose debug session, if any, can be restarted — every session but a one-shot attach. */
        PaletteContext(
                boolean hasBuffer,
                boolean inRepo,
                boolean markdownLike,
                boolean csvFile,
                boolean httpFile,
                boolean typstFile,
                boolean hasPreview,
                boolean debugActive,
                boolean debugSuspended) {
            this(
                    hasBuffer,
                    inRepo,
                    markdownLike,
                    csvFile,
                    httpFile,
                    typstFile,
                    hasPreview,
                    debugActive,
                    debugSuspended,
                    true);
        }

        /** Everything available — the neutral value for tests and for callers with no window context. */
        static PaletteContext all() {
            return new PaletteContext(
                    true, true, true, true, true, true, true, true, true, true, true, true, true, true, true);
        }
    }

    /**
     * What the AI menu's rows act on right now, beyond the selection and the repository {@link PaletteContext}
     * already knows: an AI Action needs a file whose text may be sent (not an encrypted one), a rewrite needs one it
     * may change, Explain Error a problem under the caret, Stop a turn that runs, and the agent-change rows changes to
     * review. Each fact mirrors the check the command itself makes before it says why it cannot run.
     *
     * @param sendable the active buffer's text may be sent to the AI (a buffer, not an encrypted one)
     * @param editable the active buffer may be changed
     * @param caretProblem a problem other than a faded hint is on the caret's line (AI Actions)
     * @param caretDiagnostic any diagnostic is on the caret's line of a local file (Agent: Fix Problem at Caret)
     * @param symbolAtCaret the caret is on a name (Suggest Name)
     * @param aiBusy an AI Action is generating (Cancel)
     * @param agentBusy the agent is working on a prompt (Stop)
     * @param agentAnswer the agent's transcript shows an answer (Copy Last Answer)
     * @param agentTurns an agent has changed files in this window (Review Changes, Revert Turn)
     * @param agentSinceReview an agent changed files since the last review
     * @param agentPending some file has agent changes not yet reviewed (Review Next)
     * @param agentFileChanges the active file has agent changes (next, previous, keep and undo the file's)
     * @param agentChangeAtCaret an agent change is on the caret's line (peek, keep and undo the change)
     */
    record AiContext(
            boolean sendable,
            boolean editable,
            boolean caretProblem,
            boolean caretDiagnostic,
            boolean symbolAtCaret,
            boolean aiBusy,
            boolean agentBusy,
            boolean agentAnswer,
            boolean agentTurns,
            boolean agentSinceReview,
            boolean agentPending,
            boolean agentFileChanges,
            boolean agentChangeAtCaret,
            boolean providerOwnsLogin) {

        /** A context whose AI Actions provider takes an endpoint and an API key (every one but Codex and the CLI). */
        AiContext(
                boolean sendable,
                boolean editable,
                boolean caretProblem,
                boolean caretDiagnostic,
                boolean symbolAtCaret,
                boolean aiBusy,
                boolean agentBusy,
                boolean agentAnswer,
                boolean agentTurns,
                boolean agentSinceReview,
                boolean agentPending,
                boolean agentFileChanges,
                boolean agentChangeAtCaret) {
            this(
                    sendable,
                    editable,
                    caretProblem,
                    caretDiagnostic,
                    symbolAtCaret,
                    aiBusy,
                    agentBusy,
                    agentAnswer,
                    agentTurns,
                    agentSinceReview,
                    agentPending,
                    agentFileChanges,
                    agentChangeAtCaret,
                    false);
        }
    }

    /**
     * The AI Actions settings rows for an HTTP provider: a provider that signs in on its own (Codex, the Claude Code
     * CLI) has no endpoint, no API key and no inline completion.
     */
    private static final Set<String> AI_HTTP_PROVIDER_SETTINGS =
            Set.of("ai.setEndpoint", "ai.setApiKey", "ai.setCompletionModel");

    /** The AI Actions that read the selection and answer elsewhere. */
    private static final Set<String> AI_READS_SELECTION =
            Set.of("ai.explainSelection", "ai.reviewSelection", "ai.generateTests");

    /** The AI Actions that replace the selection with their answer. */
    private static final Set<String> AI_REWRITES_SELECTION =
            Set.of("ai.rewriteSelection", "ai.simplifySelection", "ai.addTypes", "ai.convertSelection", "ai.addDocs");

    /** The agent-change rows that act on the active file's changes. */
    private static final Set<String> AGENT_FILE_CHANGES =
            Set.of("agent.nextChange", "agent.previousChange", "agent.keepFile", "agent.undoFile");

    /** The agent-change rows that act on the change on the caret's line. */
    private static final Set<String> AGENT_CHANGE_AT_CARET =
            Set.of("agent.peekChange", "agent.keepChange", "agent.undoChange");

    /**
     * Why an AI or agent row cannot act now, or null when it can (or {@code id} is not one). Pure. Rows that always
     * have something to do (a new chat, a regex or shell command from a description, the settings) are never grayed.
     */
    static @Nullable DisabledReason aiReason(String id, PaletteContext c, AiContext ai) {
        if (AI_READS_SELECTION.contains(id)) {
            return sendableReason(c, ai, c.selection(), "palette.disabled.needsSelection");
        }
        if (AI_REWRITES_SELECTION.contains(id)) {
            DisabledReason reason = editableReason(c, ai);
            return reason != null ? reason : sendableReason(c, ai, c.selection(), "palette.disabled.needsSelection");
        }
        if (AI_HTTP_PROVIDER_SETTINGS.contains(id)) {
            return ai.providerOwnsLogin() ? new DisabledReason("palette.disabled.aiProviderOwnsLogin", null) : null;
        }
        switch (id) {
            case "ai.fixSelection" -> {
                DisabledReason reason = editableReason(c, ai);
                return reason != null
                        ? reason
                        : sendableReason(
                                c, ai, c.selection() || ai.caretProblem(), "palette.disabled.needsProblemOrSelection");
            }
            case "ai.explainError" -> {
                return sendableReason(
                        c, ai, c.selection() || ai.caretProblem(), "palette.disabled.needsProblemOrSelection");
            }
            case "ai.suggestName" -> {
                return sendableReason(c, ai, ai.symbolAtCaret(), "palette.disabled.needsSymbol");
            }
            case "ai.cancel" -> {
                return ai.aiBusy() ? null : new DisabledReason("palette.disabled.needsAiRunning", null);
            }
            case "ai.generateCommitMessage",
                    "ai.generatePrDescription",
                    "agent.reviewUncommitted",
                    "agent.reviewBranch" -> {
                return c.inRepo() ? null : new DisabledReason("palette.disabled.needsRepo", null);
            }
            case "agent.addSelection" -> {
                return c.hasBuffer() ? null : new DisabledReason("palette.disabled.needsBuffer", null);
            }
            case "agent.fixProblemAtCaret" -> {
                return ai.caretDiagnostic() ? null : new DisabledReason("palette.disabled.needsProblemAtCaret", null);
            }
            case "agent.stop" -> {
                return ai.agentBusy() ? null : new DisabledReason("palette.disabled.needsAgentTurn", null);
            }
            case "agent.copyLastAnswer" -> {
                return ai.agentAnswer() ? null : new DisabledReason("palette.disabled.needsAgentAnswer", null);
            }
            case "agent.reviewChanges", "agent.revertTurn" -> {
                return ai.agentTurns() ? null : new DisabledReason("palette.disabled.needsAgentChanges", null);
            }
            case "agent.reviewSinceLastReview" -> {
                return ai.agentSinceReview() ? null : new DisabledReason("palette.disabled.needsAgentChanges", null);
            }
            case "agent.reviewNext" -> {
                return ai.agentPending() || ai.agentFileChanges()
                        ? null
                        : new DisabledReason("palette.disabled.needsAgentReview", null);
            }
            default -> {
                // fall through to the per-file change rows
            }
        }
        if (AGENT_FILE_CHANGES.contains(id)) {
            return ai.agentFileChanges() ? null : new DisabledReason("palette.disabled.needsAgentChangesInFile", null);
        }
        if (AGENT_CHANGE_AT_CARET.contains(id)) {
            return ai.agentChangeAtCaret() ? null : new DisabledReason("palette.disabled.needsAgentChangeHere", null);
        }
        return null;
    }

    /** No buffer, an encrypted one, or {@code ready} false (with {@code readyKey} as the reason): why; else null. */
    private static @Nullable DisabledReason sendableReason(
            PaletteContext c, AiContext ai, boolean ready, String readyKey) {
        if (!c.hasBuffer()) {
            return new DisabledReason("palette.disabled.needsBuffer", null);
        }
        if (!ai.sendable()) {
            return new DisabledReason("palette.disabled.encryptedNoAi", null);
        }
        return ready ? null : new DisabledReason(readyKey, null);
    }

    /** Why the active buffer cannot take a rewrite (none, or read-only), or null when it can. */
    private static @Nullable DisabledReason editableReason(PaletteContext c, AiContext ai) {
        if (!c.hasBuffer()) {
            return new DisabledReason("palette.disabled.needsBuffer", null);
        }
        return ai.editable() ? null : new DisabledReason("palette.disabled.readOnly", null);
    }

    /** What a live debug session's adapter said it can do, of what a Run-menu row needs (DAP capabilities). */
    enum DebugAbility {
        STEP_IN_TARGETS,
        INSTRUCTION_STEPPING,
        RESTART_FRAME,
        DISASSEMBLE,
        READ_MEMORY,
        LOADED_SOURCES,
        MODULES,
        LOG_POINTS
    }

    /**
     * Which language the window is working in, for the rows that serve only some languages or debuggers: the Java
     * toolchain, launching a Go, PHP, browser or native program, Java's member breakpoints, and the debugger actions
     * an adapter may not offer (Smart Step Into, Disassembly, Modules…).
     *
     * <p>A launch row is grayed only when something says which language this is — a debuggable active file or a live
     * session — and it is not the row's: with a README in front, or no tab at all, nothing does, and the row stays lit
     * (graying what would have worked is worse than leaving one lit, see {@link PaletteContext}).
     *
     * @param javaToolchain the window is the No Project window, or a project a JVM build tool was detected in
     * @param bufferLanguage the active buffer's editor language ({@code java}, {@code typescript}…), or null
     * @param bufferAdapter the debug adapter the active buffer is debugged with ({@code java}, {@code javascript},
     *     {@code cpp}…), or null when it cannot be debugged here
     * @param sessionAdapter the focused debug session's adapter once it has started, or null with none
     * @param abilities what that session's adapter offers; empty with no session
     */
    record LanguageContext(
            boolean javaToolchain,
            @Nullable String bufferLanguage,
            @Nullable String bufferAdapter,
            @Nullable String sessionAdapter,
            Set<DebugAbility> abilities) {

        /** Whether the active file or the live session is debugged with one of {@code adapters}. */
        boolean uses(Set<String> adapters) {
            return (bufferAdapter != null && adapters.contains(bufferAdapter))
                    || (sessionAdapter != null && adapters.contains(sessionAdapter));
        }

        /** Whether anything says which language the window is working in: a debuggable file or a live session. */
        boolean known() {
            return bufferAdapter != null || sessionAdapter != null;
        }
    }

    /**
     * The Run-menu rows that serve only some debuggers, with the adapter ids they serve and the language names the
     * menu shows beside them ({@link #languageTag}). Kept beside the gate, so a row's tag and its graying can never
     * disagree.
     */
    private record LanguageRow(Set<String> adapters, String tag) {}

    private static final Set<String> NATIVE = Set.of("cpp", "rust", "gdb");

    private static final Map<String, LanguageRow> LANGUAGE_ROWS = Map.ofEntries(
            Map.entry("debug.attachRemoteGo", new LanguageRow(Set.of("go"), "Go")),
            Map.entry("debug.listenXdebug", new LanguageRow(Set.of("php"), "PHP")),
            Map.entry("debug.browser", new LanguageRow(Set.of("javascript", "firefox"), "JavaScript")),
            Map.entry("debug.attachBrowser", new LanguageRow(Set.of("javascript", "firefox"), "JavaScript")),
            Map.entry("debug.attachRemote", new LanguageRow(NATIVE, "C/C++, Rust")),
            Map.entry("debug.openCoreDump", new LanguageRow(Set.of("go", "cpp", "rust", "gdb"), "Go, C/C++, Rust")),
            Map.entry("debug.toggleMethodBreakpoint", new LanguageRow(Set.of("java"), "Java")),
            Map.entry("debug.toggleFieldWatchpoint", new LanguageRow(Set.of("java"), "Java")),
            Map.entry("debug.applyCodeChanges", new LanguageRow(Set.of("java"), "Java")));

    /** The commands that need a Java file in front, whatever runs: Debug Main Class reads the class from it. */
    private static final Set<String> NEEDS_JAVA_FILE = Set.of("debug.mainClass");

    /** The commands that need a Java, JavaScript or TypeScript file: they set a breakpoint on one of its lambdas. */
    private static final Set<String> NEEDS_LAMBDA_FILE = Set.of("debug.toggleLambdaBreakpoint");

    /** A file language a row needs in front, and how its reason names that file. */
    private record FileLanguage(String language, String name) {}

    /**
     * The Spring Boot conversions, by the file each converts from: lit for any file, the palette offered "Convert
     * YAML to .properties" with a .properties file in front.
     */
    private static final Map<String, FileLanguage> NEEDS_FILE_LANGUAGE = Map.of(
            "springBoot.propertiesToYaml", new FileLanguage("properties", ".properties"),
            "springBoot.yamlToProperties", new FileLanguage("yaml", "YAML"));

    /** The breakpoint rows that act on the caret line of a file a debugger can stop in. */
    private static final Set<String> NEEDS_DEBUGGABLE_FILE = Set.of(
            "debug.toggleBreakpoint",
            "debug.toggleBreakpointEnabled",
            "debug.toggleTemporaryBreakpoint",
            "debug.toggleRecordingBreakpoint",
            "debug.addTriggeredBreakpoint",
            "debug.addLogpoint",
            "debug.editBreakpoint",
            "debug.moveBreakpointToGroup");

    /** The rows a live session's adapter has to offer, by what it has to offer. */
    private static final Map<String, DebugAbility> NEEDS_ABILITY = Map.of(
            "debug.smartStepInto", DebugAbility.STEP_IN_TARGETS,
            "debug.stepOverInstruction", DebugAbility.INSTRUCTION_STEPPING,
            "debug.stepIntoInstruction", DebugAbility.INSTRUCTION_STEPPING,
            "debug.restartFrame", DebugAbility.RESTART_FRAME,
            "debug.showDisassembly", DebugAbility.DISASSEMBLE,
            "debug.showMemory", DebugAbility.READ_MEMORY,
            "debug.loadedSources", DebugAbility.LOADED_SOURCES,
            "debug.modules", DebugAbility.MODULES,
            "debug.addLogpoint", DebugAbility.LOG_POINTS);

    /**
     * The languages a language-specific row is for, as the menu shows them beside its title ("Java", "Go, C/C++,
     * Rust"), or null for a row every language has. Language names are not translated.
     */
    static @Nullable String languageTag(String id) {
        if (NEEDS_JAVA_FILE.contains(id)) {
            return "Java";
        }
        if (NEEDS_LAMBDA_FILE.contains(id)) {
            return "Java, JavaScript";
        }
        LanguageRow row = LANGUAGE_ROWS.get(id);
        return row == null ? null : row.tag();
    }

    /** The id of every row {@link #languageTag} names a language for: for the test that keeps them on the menu. */
    static Set<String> languageTaggedIds() {
        Set<String> ids = new HashSet<>(LANGUAGE_ROWS.keySet());
        ids.addAll(NEEDS_JAVA_FILE);
        ids.addAll(NEEDS_LAMBDA_FILE);
        return ids;
    }

    /**
     * Why {@code id} does not serve the language the window is working in or the debugger it runs, or null when it
     * does (or nothing says). {@code sessionName} names the live session's debugger in the sentence.
     */
    private static @Nullable DisabledReason languageReason(String id, LanguageContext l, String sessionName) {
        if (id.startsWith("toolchain.")) {
            return l.javaToolchain() ? null : new DisabledReason("palette.disabled.needsJavaProject", null);
        }
        if (NEEDS_JAVA_FILE.contains(id)) {
            return "java".equals(l.bufferLanguage())
                    ? null
                    : DisabledReason.saying("palette.disabled.needsLanguageFile", "Java");
        }
        if (NEEDS_LAMBDA_FILE.contains(id)) {
            return LineFunctions.supports(l.bufferLanguage())
                    ? null
                    : DisabledReason.saying("palette.disabled.needsLanguageFile", "Java, JavaScript, TypeScript");
        }
        FileLanguage file = NEEDS_FILE_LANGUAGE.get(id);
        if (file != null) {
            return file.language().equals(l.bufferLanguage())
                    ? null
                    : DisabledReason.saying("palette.disabled.needsLanguageFile", file.name());
        }
        LanguageRow row = LANGUAGE_ROWS.get(id);
        if (row != null && l.known() && !l.uses(row.adapters())) {
            return DisabledReason.saying("palette.disabled.needsLanguage", row.tag());
        }
        if (NEEDS_DEBUGGABLE_FILE.contains(id) && l.bufferAdapter() == null && l.bufferLanguage() != null) {
            return new DisabledReason("palette.disabled.needsDebuggableFile", null);
        }
        DebugAbility ability = NEEDS_ABILITY.get(id);
        if (ability != null && l.sessionAdapter() != null && !l.abilities().contains(ability)) {
            return DisabledReason.saying("palette.disabled.adapterCannot", sessionName);
        }
        return null;
    }

    /** The name of the debugger {@code adapterId} is ("GDB", "Go"), for a sentence; "" for none. */
    private static String debuggerName(@Nullable String adapterId) {
        if (adapterId == null) {
            return "";
        }
        DebugLanguage l = DebugLanguages.byId(adapterId);
        if (l == null && DebugLanguages.GDB.id().equals(adapterId)) {
            l = DebugLanguages.GDB;
        }
        if (l == null && DebugLanguages.FIREFOX.id().equals(adapterId)) {
            l = DebugLanguages.FIREFOX;
        }
        return l == null ? adapterId : l.displayName();
    }

    /** Terminal commands that act on an open terminal. */
    private static final Set<String> TERMINAL_NEEDS_ONE = Set.of(
            "terminal.close",
            "terminal.find",
            "terminal.next",
            "terminal.previous",
            "terminal.rename",
            "terminal.moveTabLeft",
            "terminal.moveTabRight",
            "terminal.moveToToolWindow");

    /**
     * Debug commands that drive a live session (as opposed to starting/attaching/setting breakpoints). Apply Code
     * Changes was enabled with no session, to answer with a status line.
     */
    private static final Set<String> DEBUG_NEEDS_SESSION = Set.of(
            "debug.stop",
            "debug.stopAll",
            "debug.restart",
            "debug.pause",
            "debug.applyCodeChanges",
            "debug.loadedSources",
            "debug.modules",
            "debug.threadDump",
            "debug.parallelStacks");

    /**
     * Git commands that must stay enabled <b>outside</b> a repository, because that is where they are
     * needed: creating one ({@code git.clone}, {@code git.init}); stopping a clone, which runs before any
     * repository exists ({@code git.cancel}); pointing Editora at the git executable when it cannot find
     * one, which looks exactly like "no repository" ({@code git.setCommand}); the branch dropdown, whose
     * no-repository state offers Clone and Init ({@code git.switchBranch}); and the Commit window, which
     * shows "Not a Git repository" with a Clone button ({@code tool.commit}).
     */
    private static final Set<String> NEEDS_NO_REPO = Set.of(
            "git.clone",
            "git.init",
            "git.cancel",
            "git.setCommand",
            "git.setPullMode",
            "git.toggleAutoFetch",
            "git.setAutoFetchInterval",
            "git.switchBranch",
            "tool.commit");

    /** Git commands that act on a merge, rebase, cherry-pick or revert in progress, and need one. */
    private static final Set<String> NEEDS_GIT_OPERATION =
            Set.of("git.continueOperation", "git.skipOperation", "git.abortOperation");

    /** Preview commands that put the preview on a page, which not every preview can be. */
    private static final Set<String> PREVIEW_NEEDS_EXPORTABLE = Set.of("preview.exportPdf", "preview.print");

    /**
     * The two {@code editor.} commands that put the active tab on a page: a buffer's text, or the picture of
     * an image tab. A PDF or hex viewer tab, and the Welcome page, have neither.
     */
    private static final Set<String> PRINTS_THE_TAB = Set.of("editor.print", "editor.exportPdf");

    /** Commands outside the buffer families that do nothing without an editor in front. */
    private static final Set<String> ACTS_ON_THE_BUFFER =
            Set.of("file.save", "file.saveAs", "view.splitVertical", "view.splitHorizontal");

    /** The selection-only twins of {@link #PRINTS_THE_TAB}: a text buffer with some text selected. */
    private static final Set<String> PRINTS_THE_SELECTION =
            Set.of("editor.printSelection", "editor.exportSelectionPdf");

    /** Debug commands that run the program on, which a core dump's session cannot: its program is not running. */
    private static final Set<String> DEBUG_RUNS_PROGRAM = Set.of(
            "debug.continue",
            "debug.pause",
            "debug.stepOver",
            "debug.stepInto",
            "debug.stepOut",
            "debug.runToCursor",
            "debug.forceRunToCursor",
            "debug.jumpToLine",
            "debug.smartStepInto",
            "debug.restartFrame",
            "debug.stepBack",
            "debug.reverseContinue");

    /** Debug commands that only mean anything while a thread is suspended at a stop. */
    private static final Set<String> DEBUG_NEEDS_SUSPENDED = Set.of(
            "debug.showException",
            "debug.continue",
            "debug.stepOver",
            "debug.stepInto",
            "debug.stepOut",
            "debug.runToCursor",
            "debug.forceRunToCursor",
            "debug.jumpToLine",
            "debug.evaluate",
            // Not debug.addWatch: watches are kept between sessions and the Debug window adds them at any time,
            // so the menu and palette greying it out while idle disagreed with the window.
            "debug.setValue",
            "debug.showValue",
            "debug.smartStepInto",
            "debug.restartFrame",
            "debug.dontStepIntoFrame",
            "debug.stepBack",
            "debug.reverseContinue",
            "debug.toggleRecording");

    /**
     * Why {@code id} has nothing to act on, or null when it does. See {@link PaletteContext} for why this
     * list is short and conservative. {@link #contextEnabled} is derived from this, so a command can never
     * be grayed for a reason the tooltip can't state.
     */
    private static @Nullable DisabledReason contextReason(String id, PaletteContext c) {
        AiContext ai = c.ai();
        if (ai != null && (id.startsWith("ai.") || id.startsWith("agent."))) {
            DisabledReason reason = aiReason(id, c, ai);
            if (reason != null) {
                return reason;
            }
        }
        // File-type families: every member edits or exports the active buffer of that type.
        if (id.startsWith("markdown.")) {
            // The Markdown editing commands serve Typst buffers too.
            return c.markdownLike() ? null : new DisabledReason("palette.disabled.needsMarkdown", null);
        }
        if (id.startsWith("csv.")) {
            return c.csvFile() ? null : new DisabledReason("palette.disabled.needsCsv", null);
        }
        // Import cURL works anywhere: outside a .http file it opens the request in a new requests.http tab.
        if (id.startsWith("http.") && !"http.importCurl".equals(id)) {
            return c.httpFile() ? null : new DisabledReason("palette.disabled.needsHttp", null);
        }
        if (id.startsWith("typst.")) {
            return c.typstFile() ? null : new DisabledReason("palette.disabled.needsTypst", null);
        }
        if (id.startsWith("preview.")) {
            if (!c.hasPreview()) {
                return new DisabledReason("palette.disabled.needsPreview", null);
            }
            // A preview that is a live panel rather than a document (an .http response) has nothing to put
            // on a page: lit, these two only reported that after the Save dialog had been answered.
            return PREVIEW_NEEDS_EXPORTABLE.contains(id) && !c.exportablePreview()
                    ? new DisabledReason("palette.disabled.needsExportablePreview", null)
                    : null;
        }
        // Git acts on the repo the active file lives in — except cloning and init, which are exactly what
        // you run when you have no repo yet. Gating those on inRepo() would grey them out in the only
        // situation they exist for.
        if (id.startsWith("git.") || id.equals("tool.commit") || id.equals("tool.gitLog")) {
            if (!c.inRepo() && !NEEDS_NO_REPO.contains(id)) {
                return new DisabledReason("palette.disabled.needsRepo", null);
            }
            return NEEDS_GIT_OPERATION.contains(id) && !c.gitOperation()
                    ? new DisabledReason("palette.disabled.needsGitOperation", null)
                    : null;
        }
        LanguageContext language = c.language();
        if (language != null) {
            DisabledReason reason = languageReason(id, language, debuggerName(language.sessionAdapter()));
            if (reason != null) {
                return reason;
            }
        }
        if (c.debugPostMortem() && DEBUG_RUNS_PROGRAM.contains(id)) {
            return new DisabledReason("status.debug.coreCannotRun", null);
        }
        if ((id.equals("debug.stepBack") || id.equals("debug.reverseContinue"))
                && c.debugSuspended()
                && !c.debugBackward()) {
            return new DisabledReason("palette.disabled.needsBackward", null);
        }
        if (id.equals("debug.toggleRecording") && c.debugSuspended() && !c.debugRecordable()) {
            return new DisabledReason("palette.disabled.needsGdbSession", null);
        }
        if (DEBUG_NEEDS_SUSPENDED.contains(id)) {
            return c.debugSuspended() ? null : new DisabledReason("palette.disabled.needsSuspended", null);
        }
        if (DEBUG_NEEDS_SESSION.contains(id)) {
            if (!c.debugActive()) {
                return new DisabledReason("palette.disabled.needsDebugSession", null);
            }
            // Pause does nothing unless the program runs: lit while it was paused, it disagreed with the Debug
            // window's own Pause.
            if (id.equals("debug.pause") && !c.debugRunning()) {
                return new DisabledReason("palette.disabled.needsRunning", null);
            }
            // A session attached to a build or test run cannot be restarted from here; the same sentence the
            // command itself reports when it is reached by its key chord.
            return id.equals("debug.restart") && !c.debugRestartable()
                    ? new DisabledReason("status.debug.cannotRestartAttached", null)
                    : null;
        }
        // Printing and exporting are listed in the File menu, so they are grayed there too — with a reason
        // that fits a tab holding a PDF or a hex dump, where "no file is open" would be plainly untrue.
        if (PRINTS_THE_TAB.contains(id)) {
            return c.printableTab() ? null : new DisabledReason("palette.disabled.needsPrintableTab", null);
        }
        if (PRINTS_THE_SELECTION.contains(id)) {
            if (!c.hasBuffer()) {
                return new DisabledReason("palette.disabled.needsPrintableTab", null);
            }
            return c.selection() ? null : new DisabledReason("palette.disabled.needsSelection", null);
        }
        // Find, Rename Tab and the rest act on an open terminal: lit without one, "find" ran the terminal's Find over
        // Find in Files. New Terminal and the tool-window toggle open one.
        if (TERMINAL_NEEDS_ONE.contains(id)) {
            return c.terminalOpen() ? null : new DisabledReason("palette.disabled.needsTerminal", null);
        }
        // Print and PDF need a Map on screen; Reveal Active File is what opens one.
        if (id.startsWith("projectMap.") && !id.equals("projectMap.revealActiveFile")) {
            return c.projectMap() ? null : new DisabledReason("palette.disabled.needsProjectMap", null);
        }
        // Whole-family buffer requirements: these do nothing on the Welcome page or an image/hex/PDF tab. So do
        // Save, Save As and the splits, which the toolbar offers: its buttons take this answer (TBAR-17).
        if (id.startsWith("edit.")
                || id.startsWith("nav.")
                || id.startsWith("markwhen.")
                || ACTS_ON_THE_BUFFER.contains(id)) {
            return c.hasBuffer() ? null : new DisabledReason("palette.disabled.needsBuffer", null);
        }
        return null;
    }

    /**
     * Whether command {@code id} can act on the current context, assuming its feature is enabled. See
     * {@link PaletteContext} for why this list is short and conservative.
     */
    static boolean contextEnabled(String id, PaletteContext c) {
        return contextReason(id, c) == null;
    }

    /**
     * The command palette's enabled predicate: a command is actionable when its feature is on <em>and</em>
     * it has something to act on. A command failing either test is still listed — grayed out and inert —
     * so the user sees that it exists and what its keybinding is (#532).
     */
    static boolean paletteEnabled(String id, PaletteGates g, PaletteContext c) {
        return paletteVisible(id, g) && contextEnabled(id, c);
    }

    /**
     * Why the palette is graying {@code id}, or null when it is actionable. The feature gate is reported in
     * preference to the context: a switched-off feature is the more fundamental reason, and telling someone
     * to open a Markdown file when the Markdown-lint feature is off would send them nowhere.
     */
    static @Nullable DisabledReason disabledReason(String id, PaletteGates g, PaletteContext c) {
        DisabledReason feature = featureReason(id, g);
        return feature != null ? feature : contextReason(id, c);
    }
}
