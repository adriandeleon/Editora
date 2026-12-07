package com.editora.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * Persisted workspace/session state (not user preferences): collapsed fold regions and tool-window
 * layout. Serialized as JSON to {@code workspace-state.json} (data stays JSON; preferences are TOML —
 * see {@link Settings}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkspaceState {

    /**
     * Current on-disk schema version of {@code workspace-state.json} / {@code projects/<id>.json}.
     *
     * <p>v1 → v2 added the editor-group layout ({@link #getEditorLayout()} plus {@code OpenFile.group}). Both
     * are additive with defaults that reproduce the old single-group behaviour, so the migration is identity.
     *
     * <p>v2 → v3 added {@code type}/{@code target} to {@link RunConfiguration}; {@code type} defaults to
     * {@code java}, which is what every pre-existing configuration was, so this is identity too.
     *
     * <p>v3 → v4 added {@code selectedRunConfig} (the toolbar selection); blank by default, identity.
     *
     * <p>v6 → v7 <em>removed</em> {@code kind} from {@link RunConfiguration}. Identity all the same: an
     * unknown field is ignored on load and dropped on the next write, and running or debugging is now the
     * caller's choice rather than something the entry declares.
     *
     * <p>v10 → v11 added {@code projectMapFlow}; right-to-left is the default canvas layout. v11 → v12
     * added the optional per-run-configuration Maven JDK override.
     *
     * <p>v12 → v13 added {@code projectViewMode}, {@code projectMapKeepZoom} and {@code projectMapFocusNewColumn}
     * (the Project panel's Tree/Map choice and the Map's two navigation options). Additive, with defaults that
     * are what every window did before (Tree, both options on), so the migration is identity. The same step
     * changed the default of {@code projectMapFlow} to left-to-right; a file that already stores a flow keeps it.
     *
     * <p>v13 → v14 added {@code collapsedBranchSections} (the branch dropdown's folded sections). Additive;
     * empty means every section open, as before.
     *
     * <p>v15 → v16 added {@code fileEncodings} (the encoding chosen for a file with Reopen or Save with
     * Encoding). Additive; absent means the encoding is detected, as before.
     *
     * <p>v16 → v17 added {@code interpreter} / {@code interpreterOptions} to {@link RunConfiguration} (a shell
     * configuration's override of the script's shebang). Additive; blank keeps the shebang, as before.
     *
     * <p>v17 → v18 added {@code pythonInterpreter} (the Python picked for this project in the status bar).
     * Additive; blank means detected (activated environment, project venv, setting, PATH), as before.
     *
     * <p>v18 → v19 added {@code debugExceptionFilters} (the exception breakpoints chosen per debug adapter
     * language). Additive; absent means the adapter's defaults, as before.
     *
     * <p>v19 → v20 added {@code debugBreakpointsMuted} (Mute Breakpoints, kept per project). Additive; absent
     * means not muted, as before.
     *
     * <p>v20 → v21 added {@code runInTerminal} to a run configuration (run it in a Terminal tab). Additive; absent
     * means the Run console, as before.
     *
     * <p>v21 → v22 added {@code deployments} (where a project is copied to run on another machine) and a run
     * configuration's {@code deployment} ("Run on"). Additive; absent means none, and every configuration runs
     * here, as before.
     *
     * <p>v22 → v23 added {@code buildCustomHistory} (the last freeform build-tool task strings, per tool). Additive;
     * absent means an empty prompt, as before.
     *
     * <p>v23 → v24 added {@code projectMapWindowBounds}: the Project Map now always opens in a window of its own,
     * and this is where that window was. Additive; absent means a large window centred on the editor window.
     * {@code projectViewMode} keeps its values, but "MAP" now means the Map window was open — so a workspace that
     * last showed the Map shows it again, in its window.
     *
     * <p>v24 → v25 added {@code projectMapHideUnmatched} (the Map's "Hide unmatched": rows the filters do not
     * match are taken off the map rather than faded). Additive; absent means off, the fading every Map did before.
     *
     * <p>v25 → v26 resets a stored right-to-left {@code projectMapFlow} to left-to-right, once. Right-to-left was
     * the default written into every file from v11 to v12, and v13 kept it, so most of those stored values were
     * never chosen. Every workspace starts left-to-right after the step; another flow is still remembered.
     *
     * <p>v26 → v27 added {@code projectMapWindowMaximized} (the Map window was maximized; its bounds stay the
     * restore size), {@code projectMapSingleClickOpens}, {@code projectMapCompactChains} and
     * {@code projectMapFollowActiveFile} (three ⋯ options of the Map). Additive; absent means a normal window,
     * a single click opening a file, compacted folder chains and no following of the active file.
     *
     * <p>v27 → v28 added {@code projectMapState} (what the Project Map keeps of an exploration across restarts: its
     * open folders, selection, Back/Forward places, zoom and pan, and open cards — Project Map review 3 B6) and three
     * ⋯ options of the Map: {@code projectMapCompactRows}, {@code projectMapHideIgnored} and
     * {@code projectMapOverviewSeen} (the Overview card was shown once). Additive; absent means a Map that starts
     * afresh, with normal rows, ignored and generated entries dimmed rather than hidden, and the Overview card not
     * yet shown.
     *
     * <p>v28 → v29 added {@code projectMapWorkingSets} (the Project Map's named views: ⋯ → Working sets),
     * {@code projectMapShowRecentChanges} (the Map's ⋯ "Show recent changes") and a code card's {@code pinned} in
     * {@code projectMapState}. Additive; absent means no sets, no recent-changes tint and unpinned cards.
     *
     * <p>v29 → v30 added {@code debugAttachTargets} (the addresses Debug ▸ Attach reached, most recent first).
     * Additive; absent means none, as before.
     *
     * <p>v30 → v31 added a {@code projectMapState} card's {@code caretLine}, {@code caretColumn}, {@code topLine} and
     * {@code answers} (the answers asked from it, with their edges: Map code browser gap 9), in the restart state and
     * in working sets. Additive; absent means a card at its top with no answers, as before.
     *
     * <p>v31 → v32 added {@code runCompounds} (run configurations debugged together, see {@link RunCompound}).
     * Additive; absent means none, as before.
     *
     * <p>v32 → v33 added {@code debugPausedWatches} (watches the user paused: shown, not evaluated at each stop) and
     * {@code debugEvaluateHistory} (the expressions evaluated, oldest first, for the evaluate fields' Up / Down and
     * history list). Additive; absent means every watch is evaluated and an empty history, as before.
     *
     * <p>v33 → v34 added {@code projectMapShowDependencies} (the Map's ⋯ "Show dependencies of the selection").
     * Additive; absent means off, as before.
     *
     * <p>v34 → v35 added {@code projectMapIgnoreDebugger} (the Map's ⋯ "Follow the Debugger" turned off). Additive;
     * absent means the Map follows the debugger, its default.
     *
     * <p>v35 → v36 added {@code debugBrowserUrls} (the pages Debug in Browser opened, most recent first). Additive.
     *
     * <p>v36 → v37 added {@code logViews} (per file: shown as a log or not, and its level floor and filter).
     * Additive; absent means a file is shown as its name or first lines decide, unfiltered.
     *
     * <p>v38 → v39 added {@code debugExceptionConditions} (per debug-adapter language, the condition given to each of
     * its exception filters, sent as {@code filterOptions}). Additive; absent means no conditions, as before.
     *
     * <p>v39 → v40 added {@code projectMapNoPushAside} (the Map's ⋯ "Push cards aside" turned off). Additive; absent
     * means cards push aside, its default.
     *
     * <p>v40 → v41 added {@code projectMapNoCallerCards} (the Map's ⋯ "Show Callers as Cards" turned off). Additive;
     * absent means a debugger stop opens its callers' cards too, its default.
     *
     * <p>v41 → v42 added {@code projectMapCardLimit} (the Map's ⋯ "Most Open Cards"). Additive; absent or 0 means the
     * default bound of eight cards.
     *
     * <p>v42 → v43 added card groups on the Map's canvas (Map gaps round 4, item 5): {@code group} on each saved
     * card, {@code groupColours} on the Map's state, and {@code colour} on each working set. Additive; absent means
     * no group, and a colour the Map picks.
     *
     * <p>v43 → v44 added {@code agentLayout} (View: Agent Layout is on in this window). Additive; absent means off.
     *
     * <p>v44 → v45 added a run configuration's {@code noLiveData} (a Spring Boot app started without live data) and
     * {@code springBootRunConfigMade} (this project was given its Spring Boot app configuration once). Additive;
     * absent means live data on, and not made yet.
     */
    public static final int SCHEMA_VERSION = 45;

    /** {@link #getProjectViewMode()} values. */
    public static final String PROJECT_VIEW_TREE = "TREE";

    public static final String PROJECT_VIEW_MAP = "MAP";
    private static final String DEFAULT_PROJECT_MAP_FLOW = "LEFT_TO_RIGHT";

    private int schemaVersion = SCHEMA_VERSION;

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    // --- Tool window layout state (id of the open window per side, or "" if none) ---
    private String openLeftToolWindow = "";
    private String openRightToolWindow = "";
    private String openBottomToolWindow = "";
    /**
     * The tool windows open on each side: side name ("LEFT"/"RIGHT"/"BOTTOM") -> ids, in the order they
     * are stacked. Additive in schema v8, which is when a side stopped being able to hold only one.
     *
     * <p>The three single-id fields above are still written, carrying each side's <em>first</em> window, so
     * a v7 build reading a v8 file restores a sensible single-window layout rather than an empty one.
     */
    private Map<String, List<String>> openToolWindows = new LinkedHashMap<>();
    /**
     * Where the divider sits <em>inside</em> a split side: side name -> fraction. Distinct from
     * {@code toolWindowSizes}, which is how much of the editor the whole side takes — this is how the side
     * divides between the two windows sharing it, so it belongs to the side rather than to either window.
     */
    private Map<String, Double> toolWindowSplitDividers = new LinkedHashMap<>();

    /** Tool windows that were open in their own floating stage. Additive in schema v9. */
    private List<String> floatingToolWindows = new ArrayList<>();
    /** Where each floating tool window was last left: id -> [x, y, width, height]. Additive in schema v9. */
    private Map<String, List<Double>> floatingToolWindowBounds = new LinkedHashMap<>();
    /**
     * How each tool window was last presented: id -> "DOCKED"|"MAXIMIZED"|"FLOATING". Missing means
     * docked for compatibility with sessions written before schema v10. Unlike the open-window lists,
     * this survives closing the tool window so its next explicit open returns to the same presentation.
     */
    private Map<String, String> toolWindowPresentationModes = new LinkedHashMap<>();

    private double leftDividerPosition = 0.22;
    private double rightDividerPosition = 0.78;
    private double bottomDividerPosition = 0.72;
    /**
     * Per-tool-window size: id -> the split fraction it was last left at. Additive in schema v6; a window
     * absent here falls back to its side's value above, which is also kept up to date — so a window opened
     * for the first time still inherits a sensible width rather than a hardcoded default.
     */
    private Map<String, Double> toolWindowSizes = new LinkedHashMap<>();
    /**
     * Per-tool-window size in pixels across the split: id -> width (or height, along the bottom). Additive in
     * schema v38. A docked panel keeps its pixel size when the window grows or shrinks — the editor takes the
     * difference — so this, not the fraction above, is what a reopen restores; the fraction stays the
     * fallback for a window sized before v38, and for an older build reading this file.
     */
    private Map<String, Double> toolWindowPixelSizes = new LinkedHashMap<>();
    /** Per-tool-window side preference: id -> "LEFT"|"RIGHT"|"BOTTOM". Overrides the default side. */
    private Map<String, String> toolWindowSides = new LinkedHashMap<>();
    /** Per-tool-window visibility: id -> true/false. Missing = visible. */
    private Map<String, Boolean> toolWindowVisible = new LinkedHashMap<>();
    /** Tool-window stripe order: ids in display order. Ids absent here fall back to registration order. */
    private List<String> toolWindowOrder = new ArrayList<>();
    /** Persisted collapsed fold regions: absolute file path -> header line indices (0-based). */
    private Map<String, List<Integer>> foldedRegions = new LinkedHashMap<>();

    /** Per-file manual fold ranges as flattened {@code [s1, e1, s2, e2, …]} line pairs (see
     *  {@code editor/ManualFolds}); additive in schema v5, absent = none. */
    private Map<String, List<Integer>> manualFoldRegions = new LinkedHashMap<>();
    /** Persisted Markdown view mode per file: absolute path -> "EDITOR"|"SPLIT"|"PREVIEW". */
    private Map<String, String> markdownViewModes = new LinkedHashMap<>();
    /** Persisted preview zoom and Split divider per file: absolute path -> {@code "<zoom>;<divider>"} (see
     *  {@code editor/PreviewLayout}); additive in schema v15, absent = 100% and the middle. */
    private Map<String, String> markdownPreviewLayouts = new LinkedHashMap<>();
    /** Persisted Markwhen preview renderer per file: absolute path -> "TIMELINE"|"CALENDAR". */
    private Map<String, String> markwhenViews = new LinkedHashMap<>();
    /** The log viewer's state per file (absolute path), see {@link LogViewState}. Additive in schema v37. */
    private Map<String, LogViewState> logViews = new LinkedHashMap<>();
    /** Per-file spell-check dictionary override: absolute path -> language id (e.g. "en_GB"). */
    private Map<String, String> spellLanguages = new LinkedHashMap<>();
    /**
     * Encodings the user chose per file (absolute path -> charset name, see {@code io/TextEncodings}). Read on
     * the file-load worker as well as the FX thread, so it is a concurrent map.
     */
    private Map<String, String> fileEncodings = new ConcurrentHashMap<>();
    /** Files the user pinned read-only ("View mode"): absolute paths. */
    private List<String> readOnlyFiles = new ArrayList<>();
    /** Debugger watch expressions (the Debug window's Watches node), re-evaluated on every stop. */
    private List<String> debugWatches = new ArrayList<>();
    /** Watch expressions paused (shown, not evaluated at each stop): a subset of {@link #debugWatches} (v33). */
    private List<String> debugPausedWatches = new ArrayList<>();
    /** The expressions evaluated in the debugger's evaluate fields, oldest first (v33). */
    private List<String> debugEvaluateHistory = new ArrayList<>();
    /** Program arguments per runnable file (absolute path -> raw args string), shared by Run + Debug. */
    private Map<String, String> programArgs = new LinkedHashMap<>();
    /** Saved run/debug configurations for project main classes (this window's project). */
    private List<RunConfiguration> runConfigurations = new ArrayList<>();

    /** Run configurations debugged together, each in a session of its own (v32). */
    private List<RunCompound> runCompounds = new ArrayList<>();

    /** This project's deployments: the hosts and folders its run configurations can run on (v22). */
    private List<Deployment> deployments = new ArrayList<>();

    /** Name of the configuration selected in the toolbar, so the choice survives a restart. */
    private String selectedRunConfig = "";

    /**
     * Whether this Spring Boot project was given a run configuration for its application class when it opened with
     * none (v45): made once, so one the user removed is not made again.
     */
    private boolean springBootRunConfigMade;
    /** Last Project Map flow direction; blank/unknown values fall back to left-to-right. Additive in v11. */
    private String projectMapFlow = DEFAULT_PROJECT_MAP_FLOW;
    /**
     * "MAP" while the Project Map's window is open, else "TREE" (v24; before it, which view the Project tool
     * window showed). Additive in v13; missing means Tree.
     */
    private String projectViewMode = PROJECT_VIEW_TREE;
    /** Where the Project Map's window was: x, y, width, height. Additive in v24; empty means not yet placed. */
    private List<Double> projectMapWindowBounds = new ArrayList<>();
    /** Project Map "Keep current zoom" when a column opens. Additive in v13; on by default. */
    private boolean projectMapKeepZoom = true;
    /** Project Map "Focus new column". Additive in v13; on by default. */
    private boolean projectMapFocusNewColumn = true;
    /** Project Map "Hide unmatched": filtered-out rows hidden instead of faded. Additive in v25; off by default. */
    private boolean projectMapHideUnmatched;
    /** The Project Map's window was maximized; {@link #projectMapWindowBounds} is its restore size. v27. */
    private boolean projectMapWindowMaximized;
    /** Project Map "Single-click opens files". Additive in v27; on by default (what every Map did before). */
    private boolean projectMapSingleClickOpens = true;
    /** Project Map "Compact folder chains". Additive in v27; on by default. */
    private boolean projectMapCompactChains = true;
    /** Project Map "Always select opened file". Additive in v27; off by default. */
    private boolean projectMapFollowActiveFile;
    /** Project Map "Compact rows" (denser rows). Additive in v28; off by default. */
    private boolean projectMapCompactRows;
    /** Project Map "Hide ignored and generated" (dimmed otherwise). Additive in v28; off by default. */
    private boolean projectMapHideIgnored;
    /** The Project Map's Overview card was shown for this workspace. Additive in v28. */
    private boolean projectMapOverviewSeen;
    /** What the Project Map keeps of the exploration across restarts; null for none. v28. */
    private @Nullable ProjectMapState projectMapState;
    /** The Project Map's named views (⋯ → Working sets), in the order they were saved. Additive in v29. */
    private List<ProjectMapWorkingSet> projectMapWorkingSets = new ArrayList<>();
    /** Project Map "Show recent changes" (rows tinted by recent commits). Additive in v29; off by default. */
    private boolean projectMapShowRecentChanges;
    /** Project Map "Show dependencies of the selection" (rows it uses and that use it, tinted). v34; off by default. */
    private boolean projectMapShowDependencies;
    /** Project Map "Follow the Debugger" turned off. v35; absent means it follows. */
    private boolean projectMapIgnoreDebugger;

    private boolean projectMapNoPushAside;

    private boolean projectMapNoCallerCards;

    /** The Map's ⋯ "Most Open Cards", or 0 for its default. Additive in v42. */
    private int projectMapCardLimit;
    /** Branch dropdown sections shown folded ("local", "remote", "remote:<name>", "actions"). Additive in v14. */
    private List<String> collapsedBranchSections = new ArrayList<>();
    /** The active HTTP Client environment name (for {@code .http} {@code {{var}}} resolution), or "". */
    private String httpEnvironment = "";

    /** The last "Run custom…" strings per build tool id ({@code maven}, {@code gradle}, …), newest first. */
    private Map<String, List<String>> buildCustomHistory = new LinkedHashMap<>();
    /**
     * The Python interpreter picked for this project (an absolute path, or one relative to the project root,
     * optionally with arguments), or "" to detect it — see {@code run.PythonInterpreters}. Additive in v18.
     */
    private String pythonInterpreter = "";
    /**
     * The exception breakpoints chosen per debug-adapter language ({@code java} → {@code [caught, uncaught]}); a
     * language not listed uses its adapter's defaults. Additive in v19.
     */
    private Map<String, List<String>> debugExceptionFilters = new LinkedHashMap<>();
    /**
     * The conditions given to adapter exception filters, per debug-adapter language ({@code javascript} →
     * {@code {all: "error.name == 'TypeError'"}}). Additive in v39.
     */
    private Map<String, Map<String, String>> debugExceptionConditions = new LinkedHashMap<>();
    /** Mute Breakpoints: the debug adapter is told none of this project's breakpoints. Additive in v20. */
    private boolean debugBreakpointsMuted;
    /** The {@code host:port} addresses Debug ▸ Attach reached in this project, most recent first. Additive in v30. */
    private List<String> debugAttachTargets = new ArrayList<>();

    /** The pages Debug in Browser opened in this project, most recent first. */
    private List<String> debugBrowserUrls = new ArrayList<>();

    // --- Zen (distraction-free) mode (per window). zenMode is a per-window effective overlay folded into
    //     the chrome/view-settings application (MainController.zenActive) — it hides chrome WITHOUT mutating
    //     the shared Settings prefs, so leaving Zen restores them untouched. Entering Zen also closes the
    //     open tool windows, snapshotting their ids into preZenToolWindows to reopen on exit. ---
    private boolean zenMode;
    private List<String> preZenToolWindows = new ArrayList<>();

    // --- Expert mode (per window): like Zen, but keeps the line-number gutter and the status bar. Same
    //     per-window effective-overlay model (folded in via MainController.expertActive); mutually exclusive
    //     with Zen. Entering it closes the open tool windows, snapshotting them into preExpertToolWindows. ---
    private boolean expertMode;
    private List<String> preExpertToolWindows = new ArrayList<>();

    // --- The agent layout (per window): the AI Agent's chat holds the window, files and tool windows open beside it
    //     on demand. A per-window chrome overlay like Zen; it never touches the shared Settings. ---
    private boolean agentLayout;

    /** Files open at last exit, in tab order. */
    private List<OpenFile> openFiles = new ArrayList<>();

    /** The editor-area split tree; null when unsplit (and for any session saved before groups existed). */
    private @Nullable EditorGroupLayout editorLayout;
    /** Absolute path of the tab that was active at last exit ("" if none/untitled). */
    private String activeFile = "";

    // --- Main window bounds (0 width/height = "unset", use defaults). When maximized, the bounds
    //     hold the last non-maximized geometry so un-maximizing restores a sensible size. ---
    private double windowX;
    private double windowY;
    private double windowWidth;
    private double windowHeight;
    private boolean windowMaximized;

    /**
     * How the log viewer last showed one file. Only what differs from a fresh open is kept: a file with
     * nothing to remember has no entry.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LogViewState {
        /** True: shown as a log although its name is not a log's; false: the user turned a sniffed log off;
         *  null: the name and first lines decide. */
        private @Nullable Boolean viewAsLog;
        /** The level floor's {@code LogLevel} name, or null for every level. */
        private @Nullable String minLevel;

        private @Nullable String include;
        private @Nullable String exclude;
        private boolean matchCase;

        public LogViewState() {}

        public LogViewState(
                @Nullable Boolean viewAsLog,
                @Nullable String minLevel,
                @Nullable String include,
                @Nullable String exclude,
                boolean matchCase) {
            this.viewAsLog = viewAsLog;
            this.minLevel = minLevel;
            this.include = include;
            this.exclude = exclude;
            this.matchCase = matchCase;
        }

        public @Nullable Boolean getViewAsLog() {
            return viewAsLog;
        }

        public void setViewAsLog(@Nullable Boolean viewAsLog) {
            this.viewAsLog = viewAsLog;
        }

        public @Nullable String getMinLevel() {
            return minLevel;
        }

        public void setMinLevel(@Nullable String minLevel) {
            this.minLevel = minLevel;
        }

        public @Nullable String getInclude() {
            return include;
        }

        public void setInclude(@Nullable String include) {
            this.include = include;
        }

        public @Nullable String getExclude() {
            return exclude;
        }

        public void setExclude(@Nullable String exclude) {
            this.exclude = exclude;
        }

        public boolean isMatchCase() {
            return matchCase;
        }

        public void setMatchCase(boolean matchCase) {
            this.matchCase = matchCase;
        }

        @Override
        public boolean equals(@Nullable Object o) {
            return o instanceof LogViewState v
                    && Objects.equals(viewAsLog, v.viewAsLog)
                    && Objects.equals(minLevel, v.minLevel)
                    && Objects.equals(include, v.include)
                    && Objects.equals(exclude, v.exclude)
                    && matchCase == v.matchCase;
        }

        @Override
        public int hashCode() {
            return Objects.hash(viewAsLog, minLevel, include, exclude, matchCase);
        }
    }

    /**
     * One persisted open file: its absolute path, the caret offset to restore, whether it was pinned, and
     * which editor group held it.
     */
    public static class OpenFile {
        private String path = "";
        private int caret;
        private boolean pinned;
        private int group;

        public OpenFile() {}

        public OpenFile(String path, int caret, boolean pinned) {
            this(path, caret, pinned, 0);
        }

        public OpenFile(String path, int caret, boolean pinned, int group) {
            this.path = path;
            this.caret = caret;
            this.pinned = pinned;
            this.group = Math.max(0, group);
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path == null ? "" : path;
        }

        public int getCaret() {
            return caret;
        }

        public void setCaret(int caret) {
            this.caret = caret;
        }

        public boolean isPinned() {
            return pinned;
        }

        public void setPinned(boolean pinned) {
            this.pinned = pinned;
        }

        /**
         * Which editor group holds this file, as the group's ordinal in depth-first order over
         * {@link WorkspaceState#getEditorLayout()}. Defaults to 0, so a session written before editor groups
         * existed — or one saved while unsplit — restores into the single group with no special case.
         */
        public int getGroup() {
            return group;
        }

        public void setGroup(int group) {
            this.group = Math.max(0, group);
        }
    }

    public String getOpenLeftToolWindow() {
        return openLeftToolWindow;
    }

    public void setOpenLeftToolWindow(String openLeftToolWindow) {
        this.openLeftToolWindow = openLeftToolWindow == null ? "" : openLeftToolWindow;
    }

    public String getOpenRightToolWindow() {
        return openRightToolWindow;
    }

    public void setOpenRightToolWindow(String openRightToolWindow) {
        this.openRightToolWindow = openRightToolWindow == null ? "" : openRightToolWindow;
    }

    public String getOpenBottomToolWindow() {
        return openBottomToolWindow;
    }

    public void setOpenBottomToolWindow(String openBottomToolWindow) {
        this.openBottomToolWindow = openBottomToolWindow == null ? "" : openBottomToolWindow;
    }

    public List<String> getFloatingToolWindows() {
        return floatingToolWindows;
    }

    public void setFloatingToolWindows(List<String> floatingToolWindows) {
        this.floatingToolWindows = floatingToolWindows == null ? new ArrayList<>() : floatingToolWindows;
    }

    public Map<String, List<Double>> getFloatingToolWindowBounds() {
        return floatingToolWindowBounds;
    }

    public void setFloatingToolWindowBounds(Map<String, List<Double>> floatingToolWindowBounds) {
        this.floatingToolWindowBounds =
                floatingToolWindowBounds == null ? new LinkedHashMap<>() : floatingToolWindowBounds;
    }

    public Map<String, String> getToolWindowPresentationModes() {
        return toolWindowPresentationModes;
    }

    public void setToolWindowPresentationModes(Map<String, String> toolWindowPresentationModes) {
        this.toolWindowPresentationModes =
                toolWindowPresentationModes == null ? new LinkedHashMap<>() : toolWindowPresentationModes;
    }

    public Map<String, List<String>> getOpenToolWindows() {
        return openToolWindows;
    }

    public void setOpenToolWindows(Map<String, List<String>> openToolWindows) {
        this.openToolWindows = openToolWindows == null ? new LinkedHashMap<>() : openToolWindows;
    }

    public Map<String, Double> getToolWindowSplitDividers() {
        return toolWindowSplitDividers;
    }

    public void setToolWindowSplitDividers(Map<String, Double> toolWindowSplitDividers) {
        this.toolWindowSplitDividers =
                toolWindowSplitDividers == null ? new LinkedHashMap<>() : toolWindowSplitDividers;
    }

    public Map<String, Double> getToolWindowSizes() {
        return toolWindowSizes;
    }

    public void setToolWindowSizes(Map<String, Double> toolWindowSizes) {
        this.toolWindowSizes = toolWindowSizes == null ? new LinkedHashMap<>() : toolWindowSizes;
    }

    public Map<String, Double> getToolWindowPixelSizes() {
        return toolWindowPixelSizes;
    }

    public void setToolWindowPixelSizes(Map<String, Double> toolWindowPixelSizes) {
        this.toolWindowPixelSizes = toolWindowPixelSizes == null ? new LinkedHashMap<>() : toolWindowPixelSizes;
    }

    public double getLeftDividerPosition() {
        return leftDividerPosition;
    }

    public void setLeftDividerPosition(double leftDividerPosition) {
        this.leftDividerPosition = leftDividerPosition;
    }

    public double getRightDividerPosition() {
        return rightDividerPosition;
    }

    public void setRightDividerPosition(double rightDividerPosition) {
        this.rightDividerPosition = rightDividerPosition;
    }

    public double getBottomDividerPosition() {
        return bottomDividerPosition;
    }

    public void setBottomDividerPosition(double bottomDividerPosition) {
        this.bottomDividerPosition = bottomDividerPosition;
    }

    public Map<String, String> getToolWindowSides() {
        return toolWindowSides;
    }

    public void setToolWindowSides(Map<String, String> toolWindowSides) {
        this.toolWindowSides = toolWindowSides == null ? new LinkedHashMap<>() : toolWindowSides;
    }

    public Map<String, Boolean> getToolWindowVisible() {
        return toolWindowVisible;
    }

    public void setToolWindowVisible(Map<String, Boolean> toolWindowVisible) {
        this.toolWindowVisible = toolWindowVisible == null ? new LinkedHashMap<>() : toolWindowVisible;
    }

    public List<String> getToolWindowOrder() {
        return toolWindowOrder;
    }

    public void setToolWindowOrder(List<String> toolWindowOrder) {
        this.toolWindowOrder = toolWindowOrder == null ? new ArrayList<>() : toolWindowOrder;
    }

    public Map<String, List<Integer>> getFoldedRegions() {
        return foldedRegions;
    }

    public void setFoldedRegions(Map<String, List<Integer>> foldedRegions) {
        this.foldedRegions = foldedRegions == null ? new LinkedHashMap<>() : foldedRegions;
    }

    public Map<String, List<Integer>> getManualFoldRegions() {
        return manualFoldRegions;
    }

    public void setManualFoldRegions(Map<String, List<Integer>> manualFoldRegions) {
        this.manualFoldRegions = manualFoldRegions == null ? new LinkedHashMap<>() : manualFoldRegions;
    }

    public Map<String, String> getMarkdownViewModes() {
        return markdownViewModes;
    }

    public Map<String, String> getMarkwhenViews() {
        return markwhenViews;
    }

    public Map<String, String> getMarkdownPreviewLayouts() {
        return markdownPreviewLayouts;
    }

    public void setMarkdownPreviewLayouts(Map<String, String> markdownPreviewLayouts) {
        this.markdownPreviewLayouts = markdownPreviewLayouts == null ? new LinkedHashMap<>() : markdownPreviewLayouts;
    }

    public Map<String, LogViewState> getLogViews() {
        return logViews;
    }

    public void setLogViews(@Nullable Map<String, LogViewState> logViews) {
        this.logViews = logViews == null ? new LinkedHashMap<>() : new LinkedHashMap<>(logViews);
    }

    public void setMarkwhenViews(Map<String, String> markwhenViews) {
        this.markwhenViews = markwhenViews == null ? new LinkedHashMap<>() : markwhenViews;
    }

    public void setMarkdownViewModes(Map<String, String> markdownViewModes) {
        this.markdownViewModes = markdownViewModes == null ? new LinkedHashMap<>() : markdownViewModes;
    }

    public Map<String, String> getSpellLanguages() {
        return spellLanguages;
    }

    public void setSpellLanguages(Map<String, String> spellLanguages) {
        this.spellLanguages = spellLanguages == null ? new LinkedHashMap<>() : spellLanguages;
    }

    public Map<String, String> getFileEncodings() {
        return fileEncodings;
    }

    public void setFileEncodings(Map<String, String> fileEncodings) {
        this.fileEncodings = fileEncodings == null ? new ConcurrentHashMap<>() : new ConcurrentHashMap<>(fileEncodings);
    }

    public List<String> getReadOnlyFiles() {
        return readOnlyFiles;
    }

    public void setReadOnlyFiles(List<String> readOnlyFiles) {
        this.readOnlyFiles = readOnlyFiles == null ? new ArrayList<>() : readOnlyFiles;
    }

    public List<String> getCollapsedBranchSections() {
        return collapsedBranchSections;
    }

    public void setCollapsedBranchSections(List<String> collapsedBranchSections) {
        this.collapsedBranchSections = collapsedBranchSections == null ? new ArrayList<>() : collapsedBranchSections;
    }

    public List<String> getDebugWatches() {
        return debugWatches;
    }

    public List<String> getDebugPausedWatches() {
        return debugPausedWatches;
    }

    public void setDebugPausedWatches(List<String> debugPausedWatches) {
        this.debugPausedWatches = debugPausedWatches == null ? new ArrayList<>() : debugPausedWatches;
    }

    public List<String> getDebugEvaluateHistory() {
        return debugEvaluateHistory;
    }

    public void setDebugEvaluateHistory(List<String> debugEvaluateHistory) {
        this.debugEvaluateHistory = debugEvaluateHistory == null ? new ArrayList<>() : debugEvaluateHistory;
    }

    public List<RunConfiguration> getRunConfigurations() {
        return runConfigurations;
    }

    public void setRunConfigurations(List<RunConfiguration> runConfigurations) {
        this.runConfigurations = runConfigurations == null ? new ArrayList<>() : runConfigurations;
    }

    public List<RunCompound> getRunCompounds() {
        return runCompounds;
    }

    public void setRunCompounds(List<RunCompound> runCompounds) {
        this.runCompounds = runCompounds == null ? new ArrayList<>() : new ArrayList<>(runCompounds);
    }

    public List<Deployment> getDeployments() {
        return deployments;
    }

    public void setDeployments(List<Deployment> deployments) {
        this.deployments = deployments == null ? new ArrayList<>() : deployments;
    }

    /** The deployment called {@code name}, or null. */
    public @Nullable Deployment deployment(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (Deployment d : deployments) {
            if (d.name().equals(name.strip())) {
                return d;
            }
        }
        return null;
    }

    public String getSelectedRunConfig() {
        return selectedRunConfig;
    }

    public void setSelectedRunConfig(String selectedRunConfig) {
        this.selectedRunConfig = selectedRunConfig == null ? "" : selectedRunConfig;
    }

    public boolean isSpringBootRunConfigMade() {
        return springBootRunConfigMade;
    }

    public void setSpringBootRunConfigMade(boolean made) {
        this.springBootRunConfigMade = made;
    }

    public String getProjectMapFlow() {
        return projectMapFlow == null ? DEFAULT_PROJECT_MAP_FLOW : projectMapFlow;
    }

    public void setProjectMapFlow(String projectMapFlow) {
        this.projectMapFlow = projectMapFlow == null ? DEFAULT_PROJECT_MAP_FLOW : projectMapFlow;
    }

    public String getProjectViewMode() {
        return PROJECT_VIEW_MAP.equals(projectViewMode) ? PROJECT_VIEW_MAP : PROJECT_VIEW_TREE;
    }

    public void setProjectViewMode(String projectViewMode) {
        this.projectViewMode = PROJECT_VIEW_MAP.equals(projectViewMode) ? PROJECT_VIEW_MAP : PROJECT_VIEW_TREE;
    }

    public List<Double> getProjectMapWindowBounds() {
        return projectMapWindowBounds;
    }

    public void setProjectMapWindowBounds(List<Double> projectMapWindowBounds) {
        this.projectMapWindowBounds =
                projectMapWindowBounds == null ? new ArrayList<>() : new ArrayList<>(projectMapWindowBounds);
    }

    public boolean isProjectMapKeepZoom() {
        return projectMapKeepZoom;
    }

    public void setProjectMapKeepZoom(boolean projectMapKeepZoom) {
        this.projectMapKeepZoom = projectMapKeepZoom;
    }

    public boolean isProjectMapFocusNewColumn() {
        return projectMapFocusNewColumn;
    }

    public void setProjectMapFocusNewColumn(boolean projectMapFocusNewColumn) {
        this.projectMapFocusNewColumn = projectMapFocusNewColumn;
    }

    public boolean isProjectMapHideUnmatched() {
        return projectMapHideUnmatched;
    }

    public void setProjectMapHideUnmatched(boolean projectMapHideUnmatched) {
        this.projectMapHideUnmatched = projectMapHideUnmatched;
    }

    public boolean isProjectMapWindowMaximized() {
        return projectMapWindowMaximized;
    }

    public void setProjectMapWindowMaximized(boolean projectMapWindowMaximized) {
        this.projectMapWindowMaximized = projectMapWindowMaximized;
    }

    public boolean isProjectMapSingleClickOpens() {
        return projectMapSingleClickOpens;
    }

    public void setProjectMapSingleClickOpens(boolean projectMapSingleClickOpens) {
        this.projectMapSingleClickOpens = projectMapSingleClickOpens;
    }

    public boolean isProjectMapCompactChains() {
        return projectMapCompactChains;
    }

    public void setProjectMapCompactChains(boolean projectMapCompactChains) {
        this.projectMapCompactChains = projectMapCompactChains;
    }

    public boolean isProjectMapFollowActiveFile() {
        return projectMapFollowActiveFile;
    }

    public void setProjectMapFollowActiveFile(boolean projectMapFollowActiveFile) {
        this.projectMapFollowActiveFile = projectMapFollowActiveFile;
    }

    public boolean isProjectMapCompactRows() {
        return projectMapCompactRows;
    }

    public void setProjectMapCompactRows(boolean projectMapCompactRows) {
        this.projectMapCompactRows = projectMapCompactRows;
    }

    public boolean isProjectMapHideIgnored() {
        return projectMapHideIgnored;
    }

    public void setProjectMapHideIgnored(boolean projectMapHideIgnored) {
        this.projectMapHideIgnored = projectMapHideIgnored;
    }

    /**
     * Whether the Map's Overview card was once shown in this workspace. Written up to 0.27; since 0.28 the card opens
     * on every session's first Map open, so nothing reads this. Kept so a file that has it round-trips.
     */
    public boolean isProjectMapOverviewSeen() {
        return projectMapOverviewSeen;
    }

    public void setProjectMapOverviewSeen(boolean projectMapOverviewSeen) {
        this.projectMapOverviewSeen = projectMapOverviewSeen;
    }

    public @Nullable ProjectMapState getProjectMapState() {
        return projectMapState;
    }

    public void setProjectMapState(@Nullable ProjectMapState projectMapState) {
        this.projectMapState = projectMapState;
    }

    public boolean isProjectMapShowRecentChanges() {
        return projectMapShowRecentChanges;
    }

    public void setProjectMapShowRecentChanges(boolean projectMapShowRecentChanges) {
        this.projectMapShowRecentChanges = projectMapShowRecentChanges;
    }

    public boolean isProjectMapShowDependencies() {
        return projectMapShowDependencies;
    }

    public void setProjectMapShowDependencies(boolean projectMapShowDependencies) {
        this.projectMapShowDependencies = projectMapShowDependencies;
    }

    public boolean isProjectMapIgnoreDebugger() {
        return projectMapIgnoreDebugger;
    }

    public void setProjectMapIgnoreDebugger(boolean projectMapIgnoreDebugger) {
        this.projectMapIgnoreDebugger = projectMapIgnoreDebugger;
    }

    /** Whether the Map's ⋯ "Push cards aside" is off: cards then stay where they are when another opens over them. */
    public boolean isProjectMapNoPushAside() {
        return projectMapNoPushAside;
    }

    public void setProjectMapNoPushAside(boolean projectMapNoPushAside) {
        this.projectMapNoPushAside = projectMapNoPushAside;
    }

    /**
     * Whether the Map's ⋯ "Show Callers as Cards" is off: a debugger stop then marks only the card of the frame shown,
     * not its callers' cards too.
     */
    public boolean isProjectMapNoCallerCards() {
        return projectMapNoCallerCards;
    }

    public void setProjectMapNoCallerCards(boolean projectMapNoCallerCards) {
        this.projectMapNoCallerCards = projectMapNoCallerCards;
    }

    /** The most code and note cards the Project Map keeps open (its ⋯ "Most Open Cards"), or 0 for its default. */
    public int getProjectMapCardLimit() {
        return projectMapCardLimit;
    }

    public void setProjectMapCardLimit(int projectMapCardLimit) {
        this.projectMapCardLimit = Math.max(0, projectMapCardLimit);
    }

    public List<ProjectMapWorkingSet> getProjectMapWorkingSets() {
        return projectMapWorkingSets;
    }

    public void setProjectMapWorkingSets(@Nullable List<ProjectMapWorkingSet> projectMapWorkingSets) {
        this.projectMapWorkingSets =
                projectMapWorkingSets == null ? new ArrayList<>() : new ArrayList<>(projectMapWorkingSets);
    }

    public Map<String, String> getProgramArgs() {
        return programArgs;
    }

    public void setProgramArgs(Map<String, String> programArgs) {
        this.programArgs = programArgs == null ? new LinkedHashMap<>() : programArgs;
    }

    public void setDebugWatches(List<String> debugWatches) {
        this.debugWatches = debugWatches == null ? new ArrayList<>() : debugWatches;
    }

    public List<String> getDebugAttachTargets() {
        return debugAttachTargets == null ? new ArrayList<>() : debugAttachTargets;
    }

    public List<String> getDebugBrowserUrls() {
        return debugBrowserUrls == null ? new ArrayList<>() : debugBrowserUrls;
    }

    public void setDebugBrowserUrls(@Nullable List<String> debugBrowserUrls) {
        this.debugBrowserUrls = debugBrowserUrls == null ? new ArrayList<>() : new ArrayList<>(debugBrowserUrls);
    }

    public void setDebugAttachTargets(@Nullable List<String> debugAttachTargets) {
        this.debugAttachTargets = debugAttachTargets == null ? new ArrayList<>() : new ArrayList<>(debugAttachTargets);
    }

    public boolean isDebugBreakpointsMuted() {
        return debugBreakpointsMuted;
    }

    public void setDebugBreakpointsMuted(boolean debugBreakpointsMuted) {
        this.debugBreakpointsMuted = debugBreakpointsMuted;
    }

    public Map<String, List<String>> getDebugExceptionFilters() {
        return debugExceptionFilters == null ? new LinkedHashMap<>() : debugExceptionFilters;
    }

    public void setDebugExceptionFilters(Map<String, List<String>> debugExceptionFilters) {
        this.debugExceptionFilters =
                debugExceptionFilters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(debugExceptionFilters);
    }

    public Map<String, Map<String, String>> getDebugExceptionConditions() {
        return debugExceptionConditions == null ? new LinkedHashMap<>() : debugExceptionConditions;
    }

    public void setDebugExceptionConditions(Map<String, Map<String, String>> conditions) {
        this.debugExceptionConditions = conditions == null ? new LinkedHashMap<>() : new LinkedHashMap<>(conditions);
    }

    public String getPythonInterpreter() {
        return pythonInterpreter == null ? "" : pythonInterpreter;
    }

    public void setPythonInterpreter(String pythonInterpreter) {
        this.pythonInterpreter = pythonInterpreter == null ? "" : pythonInterpreter.strip();
    }

    public String getHttpEnvironment() {
        return httpEnvironment == null ? "" : httpEnvironment;
    }

    public void setHttpEnvironment(String httpEnvironment) {
        this.httpEnvironment = httpEnvironment == null ? "" : httpEnvironment;
    }

    /** How many custom build strings are kept per tool. */
    public static final int BUILD_CUSTOM_HISTORY_SIZE = 10;

    public Map<String, List<String>> getBuildCustomHistory() {
        return buildCustomHistory;
    }

    public void setBuildCustomHistory(Map<String, List<String>> buildCustomHistory) {
        this.buildCustomHistory = buildCustomHistory == null ? new LinkedHashMap<>() : buildCustomHistory;
    }

    /** The remembered custom strings of {@code toolId}, newest first (never null). */
    public List<String> buildCustomHistory(String toolId) {
        List<String> list = buildCustomHistory.get(toolId);
        return list == null ? List.of() : List.copyOf(list);
    }

    /** Moves {@code text} to the front of {@code toolId}'s history (deduplicated, capped). */
    public void rememberBuildCustom(String toolId, String text) {
        if (toolId == null || text == null || text.isBlank()) {
            return;
        }
        List<String> list = new ArrayList<>(buildCustomHistory(toolId));
        list.remove(text);
        list.add(0, text);
        while (list.size() > BUILD_CUSTOM_HISTORY_SIZE) {
            list.remove(list.size() - 1);
        }
        buildCustomHistory.put(toolId, list);
    }

    public boolean isZenMode() {
        return zenMode;
    }

    public void setZenMode(boolean zenMode) {
        this.zenMode = zenMode;
    }

    public List<String> getPreZenToolWindows() {
        return preZenToolWindows;
    }

    public void setPreZenToolWindows(List<String> preZenToolWindows) {
        this.preZenToolWindows = preZenToolWindows == null ? new ArrayList<>() : preZenToolWindows;
    }

    public boolean isExpertMode() {
        return expertMode;
    }

    public void setExpertMode(boolean expertMode) {
        this.expertMode = expertMode;
    }

    public boolean isAgentLayout() {
        return agentLayout;
    }

    public void setAgentLayout(boolean agentLayout) {
        this.agentLayout = agentLayout;
    }

    public List<String> getPreExpertToolWindows() {
        return preExpertToolWindows;
    }

    public void setPreExpertToolWindows(List<String> preExpertToolWindows) {
        this.preExpertToolWindows = preExpertToolWindows == null ? new ArrayList<>() : preExpertToolWindows;
    }

    public List<OpenFile> getOpenFiles() {
        return openFiles;
    }

    public void setOpenFiles(List<OpenFile> openFiles) {
        this.openFiles = openFiles == null ? new ArrayList<>() : openFiles;
    }

    /**
     * The editor area's split layout, or {@code null} when it was a single group — which is also what an
     * older session file yields, so the unsplit case needs no migration. See {@link EditorGroupLayout}.
     */
    public @Nullable EditorGroupLayout getEditorLayout() {
        return editorLayout;
    }

    public void setEditorLayout(@Nullable EditorGroupLayout editorLayout) {
        this.editorLayout = editorLayout;
    }

    public String getActiveFile() {
        return activeFile;
    }

    public void setActiveFile(String activeFile) {
        this.activeFile = activeFile == null ? "" : activeFile;
    }

    public double getWindowX() {
        return windowX;
    }

    public void setWindowX(double windowX) {
        this.windowX = windowX;
    }

    public double getWindowY() {
        return windowY;
    }

    public void setWindowY(double windowY) {
        this.windowY = windowY;
    }

    public double getWindowWidth() {
        return windowWidth;
    }

    public void setWindowWidth(double windowWidth) {
        this.windowWidth = windowWidth;
    }

    public double getWindowHeight() {
        return windowHeight;
    }

    public void setWindowHeight(double windowHeight) {
        this.windowHeight = windowHeight;
    }

    public boolean isWindowMaximized() {
        return windowMaximized;
    }

    public void setWindowMaximized(boolean windowMaximized) {
        this.windowMaximized = windowMaximized;
    }
}
