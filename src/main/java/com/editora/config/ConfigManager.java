package com.editora.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.config.migration.ConfigMigrations;
import com.editora.config.migration.ConfigSchema;
import com.editora.history.HistoryRevision;
import com.editora.macro.MacroStore;
import com.editora.vfs.RemoteConnection;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * The <em>per-window</em> view of the configuration. Each window owns its own session state
 * ({@link WorkspaceState} + the {@code workspace-state.json} or {@code projects/<id>.json} file it lives
 * in) but shares all global config — preferences, bookmarks, notes, breakpoints, connections, the
 * spell dictionary, and the projects index — through a {@link SharedConfig} held <strong>by
 * reference</strong>. So every window sees the same {@link Settings} object and the same stores, and a
 * {@link #save()} from one window writes settings without clobbering another window's copy.
 *
 * <p>The config directory is the {@code EDITORA_CONFIG_DIR} environment variable when set, otherwise
 * {@code ~/.editora/} ({@code ~/.editora-dev/} in {@code --dev}). Preferences are JSON in
 * {@code settings.json}; session state is JSON in the window's state file. Missing/malformed files fall
 * back to defaults. In single-window/test use a {@code ConfigManager} owns its own {@link SharedConfig}.
 */
public class ConfigManager {

    static final String APP_DIR_NAME = ".editora";
    /** Dev-mode config dir (--dev), kept separate from the production config so they don't interfere. */
    static final String APP_DIR_NAME_DEV = ".editora-dev";

    static final String SETTINGS_FILE_NAME = "settings.json";
    static final String LEGACY_SETTINGS_FILE_NAME = "settings.toml";
    static final String WORKSPACE_FILE_NAME = "workspace-state.json";
    static final String BOOKMARKS_FILE_NAME = "bookmarks.json";
    static final String BREAKPOINTS_FILE_NAME = "breakpoints.json";
    static final String NOTES_FILE_NAME = "notes.json";
    static final String REVIEWS_FILE_NAME = "reviews.json";
    static final String CONNECTIONS_FILE_NAME = "connections.json";
    static final String DICTIONARY_FILE_NAME = "dictionary.txt";
    static final String PLUGINS_FILE_NAME = "plugins.json";
    static final String PLUGINS_DIR_NAME = "plugins";
    static final String MACROS_FILE_NAME = "macros.json";
    static final String ABBREVIATIONS_FILE_NAME = "abbreviations.json";
    static final String TRUST_FILE_NAME = "trusted-folders.json";
    static final String COLLAB_KEYS_FILE_NAME = "collab-keys.json";
    static final String PROJECTS_DIR_NAME = "projects";
    /** Local File History lives under {@code history/}: a small {@code index.json} + {@code blobs/} bodies. */
    static final String HISTORY_DIR_NAME = "history";

    static final String HISTORY_INDEX_NAME = "index.json";
    static final String HISTORY_BLOBS_NAME = "blobs";

    /**
     * Pretty JSON for this window's session-state file: the shared config's mapper, not one per window. A
     * mapper caches the (de)serializers it builds per type, so a private one made every window pay the
     * {@link WorkspaceState} warm-up again, on the FX thread, while it was being built.
     */
    private final ObjectMapper json;

    /** The shared, app-wide config (preferences + cross-project stores), shared by reference. */
    private final SharedConfig shared;

    private WorkspaceState workspaceState = new WorkspaceState();
    /** The session-state file currently in use — the default, or a project's state file. */
    private Path workspaceStateFile;

    public ConfigManager() {
        this(new SharedConfig(defaultConfigDir(), false));
    }

    /** Uses the default config dir, or {@code ~/.editora-dev} when {@code dev} (the {@code --dev} flag). */
    public ConfigManager(boolean dev) {
        this(new SharedConfig(defaultConfigDir(dev), dev));
    }

    public ConfigManager(Path configDir) {
        this(new SharedConfig(configDir, false));
    }

    /** A window over {@code shared}, pointed at the default {@code workspace-state.json} (no project). */
    public ConfigManager(SharedConfig shared) {
        this(shared, shared.getConfigDir().resolve(WORKSPACE_FILE_NAME));
    }

    /** A window over {@code shared}, pointed at a specific session-state file (e.g. a project's). */
    public ConfigManager(SharedConfig shared, Path stateFile) {
        this.shared = shared;
        this.json = shared.json();
        this.workspaceStateFile = stateFile;
    }

    /** The shared, app-wide config backing this (and every other) window. */
    public SharedConfig shared() {
        return shared;
    }

    /** The shared projects index (one source of truth across all windows). */
    public ProjectManager projects() {
        return shared.projects();
    }

    // --- shared config: plain delegation ---

    public boolean isDev() {
        return shared.isDev();
    }

    public Path getConfigDir() {
        return shared.getConfigDir();
    }

    /** The personal-dictionary file (the user's added words, one per line). May not exist until a word is added. */
    public Path getDictionaryFile() {
        return getConfigDir().resolve(DICTIONARY_FILE_NAME);
    }

    public Path exportConfig() throws IOException {
        return shared.exportConfig();
    }

    public Settings getSettings() {
        return shared.getSettings();
    }

    public Path getSettingsFile() {
        return shared.getSettingsFile();
    }

    public Path getBookmarksFile() {
        return shared.getBookmarksFile();
    }

    public Path getNotesFile() {
        return shared.getNotesFile();
    }

    public Path getBreakpointsFile() {
        return shared.getBreakpointsFile();
    }

    public Path getConnectionsFile() {
        return shared.getConnectionsFile();
    }

    public Path getUserDictionaryFile() {
        return shared.getUserDictionaryFile();
    }

    /** The plugin install root ({@code <configDir>/plugins}); each plugin is a subdirectory. */
    public Path getPluginsDir() {
        return shared.getPluginsDir();
    }

    /** The shared plugin enable-state store ({@code plugins.json}). */
    public PluginStore getPluginStore() {
        return shared.getPluginStore();
    }

    /** Persists the plugin enable-state. */
    public void savePlugins() {
        shared.savePlugins();
    }

    /** The shared trusted-workspace-root store ({@code trusted-folders.json}). */
    public TrustStore getTrustStore() {
        return shared.getTrustStore();
    }

    /** Persists the trusted workspace roots. */
    public void saveTrust() {
        shared.saveTrust();
    }

    /** The guest SSH keys let in to live-collaboration sessions ({@code collab-keys.json}). */
    public CollabKeyStore getCollabKeyStore() {
        return shared.getCollabKeyStore();
    }

    /** Persists the guest keys let in. */
    public void saveCollabKeys() {
        shared.saveCollabKeys();
    }

    /** The shared keyboard-macro store ({@code macros.json}). */
    public MacroStore getMacroStore() {
        return shared.getMacroStore();
    }

    public List<Abbreviation> getAbbreviations() {
        return shared.getAbbreviations();
    }

    public void setAbbreviations(List<Abbreviation> abbreviations) {
        shared.setAbbreviations(abbreviations);
    }

    public void saveAbbreviations() {
        shared.saveAbbreviations();
    }

    /** The abbreviations as a lower-cased-key → expansion map, for {@link com.editora.editops.Abbrev}. */
    public Map<String, String> abbreviationMap() {
        return shared.abbreviationMap();
    }

    /** Persists the saved keyboard macros. */
    public void saveMacros() {
        shared.saveMacros();
    }

    public List<RemoteConnection> getConnections() {
        return shared.getConnections();
    }

    public void putConnection(RemoteConnection conn) {
        shared.putConnection(conn);
    }

    public void removeConnection(String id) {
        shared.removeConnection(id);
    }

    public boolean remoteExecAllowed(String id) {
        return shared.remoteExecAllowed(id);
    }

    public void allowRemoteExec(String id) {
        shared.allowRemoteExec(id);
    }

    public void setRemoteExecAllowed(String id, boolean allowed) {
        shared.setRemoteExecAllowed(id, allowed);
    }

    public Map<String, String> remoteTools(String id) {
        return shared.remoteTools(id);
    }

    public void setRemoteTools(String id, Map<String, String> tools) {
        shared.setRemoteTools(id, tools);
    }

    public void renameRemoteHost(String from, String to) {
        shared.renameRemoteHost(from, to);
    }

    public void setConnections(List<RemoteConnection> conns) {
        shared.setConnections(conns);
    }

    public void saveConnections() {
        shared.saveConnections();
    }

    public Set<String> getUserDictionary() {
        return shared.getUserDictionary();
    }

    public void addUserWord(String word) {
        shared.addUserWord(word);
    }

    public void removeUserWord(String word) {
        shared.removeUserWord(word);
    }

    /** See {@link SharedConfig#reloadUserDictionary}: {@code done} is told, on the FX thread, whether it changed. */
    public void reloadUserDictionary(Consumer<Boolean> done) {
        shared.reloadUserDictionary(done);
    }

    /**
     * Personal Notes (canonical file path -> notes) for <em>this window's</em> project — bucket chosen by
     * the current session file, exactly like {@link #getBookmarks()}. Persist changes with {@link #saveNotes()}.
     */
    public Map<String, List<PersonalNote>> getNotes() {
        return shared.notesBucket(currentBookmarkKey());
    }

    public void saveNotes() {
        shared.saveNotes();
    }

    /** Removes a project's entire notes bucket (called when the project is deleted) and persists. */
    public void deleteNotesForProject(String projectKey) {
        shared.deleteNotesForProject(projectKey);
    }

    /**
     * The bookmark map (absolute file path -> bookmarks) for <em>this window's</em> project — the bucket is
     * chosen by the current session file, so switching the session file ({@link #setWorkspaceStateFile} /
     * {@link #useDefaultWorkspaceStateFile}) swaps which bookmarks are visible. Persist with {@link #saveBookmarks()}.
     */
    public Map<String, List<Bookmark>> getBookmarks() {
        return shared.bookmarksBucket(currentBookmarkKey());
    }

    /** Every project's bookmark buckets ({@code projectKey → (path → bookmarks)}) — the cross-project panel view. */
    public Map<String, Map<String, List<Bookmark>>> getAllBookmarks() {
        return shared.allBookmarks();
    }

    /** Every project's note buckets ({@code projectKey → (path → notes)}) — the cross-project panel view. */
    public Map<String, Map<String, List<PersonalNote>>> getAllNotes() {
        return shared.allNotes();
    }

    /** This window's project key: {@code ""} for the global/no-project (or untitled) session, else the project id.
     *  The key the Bookmarks/Notes panels treat as "current" when grouping by project. */
    public String currentProjectKey() {
        return currentBookmarkKey();
    }

    public void saveBookmarks() {
        shared.saveBookmarks();
    }

    /** Removes a project's entire bookmark bucket (called when the project is deleted) and persists. */
    public void deleteBookmarksForProject(String projectKey) {
        shared.deleteBookmarksForProject(projectKey);
    }

    /**
     * The breakpoint map (absolute file path -> breakpoints) for <em>this window's</em> project — bucket
     * chosen by the current session file, exactly like {@link #getBookmarks()}. Persist with {@link #saveBreakpoints()}.
     */
    public Map<String, List<Breakpoint>> getBreakpoints() {
        return shared.breakpointsBucket(currentBookmarkKey());
    }

    /** This window's project's pinned values by file key (live map; persist with saveBreakpoints). */
    public Map<String, List<PinnedLine>> getPins() {
        return shared.pinsBucket(currentBookmarkKey());
    }

    /** This window's project's method breakpoints and field watchpoints (live list; persist with saveBreakpoints). */
    public List<MemberBreakpoint> getMemberBreakpoints() {
        return shared.memberBreakpoints(currentBookmarkKey());
    }

    /** This window's project's exception breakpoints (live list; persist with saveBreakpoints). */
    public List<ExceptionBreakpoint> getExceptionBreakpoints() {
        return shared.exceptionBreakpoints(currentBookmarkKey());
    }

    public void saveBreakpoints() {
        shared.saveBreakpoints();
    }

    /** Removes a project's entire breakpoint bucket (called when the project is deleted) and persists. */
    public void deleteBreakpointsForProject(String projectKey) {
        shared.deleteBreakpointsForProject(projectKey);
    }

    /**
     * The Local File History map (absolute file path -> revisions, newest-first) for <em>this window's</em>
     * project — bucket chosen by the current session file, exactly like {@link #getBookmarks()}. Persist
     * with {@link #saveHistory()}.
     */
    public Map<String, List<HistoryRevision>> getHistory() {
        return shared.historyBucket(currentBookmarkKey());
    }

    /** The whole per-project history map (across all projects) — for computing live blob hashes. */
    public Map<String, Map<String, List<HistoryRevision>>> getHistoryByProject() {
        return shared.historyByProject();
    }

    public void saveHistory() {
        shared.saveHistory();
    }

    public void saveHistory(Consumer<Boolean> completion) {
        shared.saveHistory(completion);
    }

    /** Removes a project's entire history bucket (called when the project is deleted) and persists. */
    public void deleteHistoryForProject(String projectKey) {
        shared.deleteHistoryForProject(projectKey);
    }

    /** The directory holding gzip'd Local File History revision bodies ({@code history/blobs/}). */
    public Path getHistoryBlobsDir() {
        return shared.getHistoryBlobsDir();
    }

    // --- per-window session state ---

    public Path getWorkspaceStateFile() {
        return workspaceStateFile;
    }

    /**
     * Switches the active session-state file (e.g. to a project's state) and reloads it into
     * {@link #getWorkspaceState()} — a missing/malformed file yields a fresh {@link WorkspaceState}.
     * Subsequent {@link #save()} calls write back to this file.
     */
    public void setWorkspaceStateFile(Path file) {
        this.workspaceStateFile = file;
        this.workspaceState = readWorkspaceState(file);
    }

    /** Points the session back at the default {@code workspace-state.json} (no project) and reloads it. */
    public void useDefaultWorkspaceStateFile() {
        setWorkspaceStateFile(getConfigDir().resolve(WORKSPACE_FILE_NAME));
    }

    /**
     * Reads a session file — blocking, so never on the FX thread (a window's is read by whoever opens it, off
     * that thread: see {@code WindowManager.readWindowConfig}) — reporting what could not be read as written to
     * the shared config — so the window
     * shows it (a newer or unparseable session used to open as an empty one with no message) and a file that
     * could be neither read nor backed up is not overwritten ({@link SharedConfig#isWriteProtected}).
     */
    private WorkspaceState readWorkspaceState(Path file) {
        WorkspaceState state = ConfigMigrations.readVersioned(
                file, json, new WorkspaceState(), ConfigSchema.WORKSPACE, shared::onLoadProblem);
        // The baseline a later save is compared with: a window that changed nothing writes nothing, and a
        // session another process changed meanwhile is merged with rather than replaced.
        shared.storeLoaded(file, shared.serialize(state, file));
        return state;
    }

    /** See {@link #setStartupSessionScan}. */
    private @Nullable SessionScan startupSessionScan;

    /**
     * Attaches a {@link SessionScan} of the current session's open files, made off the FX thread by the launch
     * that read this session, for {@link #takeStartupSessionScan} to hand to the restore. Harmless if the
     * session is replaced before it is taken: the scan is then of another list and is not returned.
     */
    public void setStartupSessionScan(SessionScan scan) {
        this.startupSessionScan = scan;
    }

    /**
     * The attached scan when it is of this session's current open-file list, else {@code null}; either way it
     * is detached, so a later restore scans afresh.
     */
    public @Nullable SessionScan takeStartupSessionScan() {
        SessionScan scan = startupSessionScan;
        startupSessionScan = null;
        return scan != null && scan.covers(workspaceState.getOpenFiles()) ? scan : null;
    }

    /** See {@link #setStartupProjectSettings}. */
    private @Nullable Path startupProjectRoot;

    private @Nullable ProjectSettings startupProjectSettings;

    /**
     * Attaches the project settings of {@code root}, read off the FX thread by whoever read this window's
     * session, for {@link #takeStartupProjectSettings} to hand to the window's project scope the first time it
     * asks for them.
     */
    public void setStartupProjectSettings(Path root, ProjectSettings settings) {
        this.startupProjectRoot = root;
        this.startupProjectSettings = settings;
    }

    /**
     * The attached project settings when they are of {@code root}, else {@code null}; either way they are
     * detached, so a later read (an edited file, a reload) goes to the disk.
     */
    public @Nullable ProjectSettings takeStartupProjectSettings(Path root) {
        ProjectSettings settings = startupProjectSettings;
        Path of = startupProjectRoot;
        startupProjectSettings = null;
        startupProjectRoot = null;
        return settings != null && root.equals(of) ? settings : null;
    }

    public WorkspaceState getWorkspaceState() {
        return workspaceState;
    }

    /**
     * The project key for this window's session: the project id (the {@code projects/<id>.json} base name)
     * for a project window, else {@code ""} (the no-project bucket). Crucially, an untitled "New Window"
     * session lives in {@code windows/<uuid>.json} but still maps to {@code ""} — so every no-project window
     * (the global one and any untitled ones) shares the global bookmark/note bucket. Only files directly
     * under {@code projects/} get their own bucket. The bucketed stores are keyed by this.
     */
    private String currentBookmarkKey() {
        Path name = workspaceStateFile.getFileName();
        if (name == null) {
            return "";
        }
        Path parent = workspaceStateFile.getParent();
        String dir = parent == null || parent.getFileName() == null
                ? ""
                : parent.getFileName().toString();
        if (!ProjectManager.PROJECTS_DIR.equals(dir)) {
            return ""; // the global workspace-state.json OR an untitled window's windows/<uuid>.json
        }
        String file = name.toString();
        return file.endsWith(".json") ? file.substring(0, file.length() - ".json".length()) : file;
    }

    /** Reads all config (shared + this window's session), merging stored values onto defaults. */
    public Settings load() {
        shared.load();
        workspaceState = readWorkspaceState(workspaceStateFile);
        return shared.getSettings();
    }

    /**
     * Saves preferences + this window's session state. On the FX thread it queues them and returns at once
     * (PERF-01, Pauta 6.2.0): a copy of each is taken here, and serialized and written on the shared
     * {@link ConfigWriter}'s thread, in order with every other config write. On any other thread it then waits
     * until both are on disk. The wait that makes the session durable at quit is {@code Application.stop()}'s
     * {@link SharedConfig#shutdown}, which drains the writer.
     *
     * @return whether everything queued is on disk (always true on the FX thread, which does not wait); a failed
     *     write is reported through {@link SharedConfig#setOnWriteError} either way
     */
    public boolean save() {
        saveAsync();
        if (Platform.isFxApplicationThread()) {
            return true;
        }
        return shared.flushWrites(); // durable: what failed earlier is tried again, as the quit's save does
    }

    /**
     * Queues preferences + session state, never waiting: copies are taken on the calling thread (the FX thread,
     * which is single-threaded, so this needs no locking) and serialized and written by the shared
     * {@link ConfigWriter}. Used by the frequent, coalesced in-session save ({@code MainController.requestSave}).
     */
    public void saveAsync() {
        shared.enqueueSettings(this);
        enqueueWorkspace();
    }

    /**
     * Saves this window's session state alone, not the shared preferences: for a session built on a thread other
     * than the FX thread (a generated project's), which must not copy the settings the FX thread owns. Waits for
     * the write unless called on the FX thread.
     */
    public boolean saveSession() {
        enqueueWorkspace();
        return shared.settleUnlessFx();
    }

    /** Queues this window's session state ({@code workspace-state.json}, possibly in a project sub-dir). */
    private void enqueueWorkspace() {
        Path file = workspaceStateFile;
        if (!shared.isWriteProtected(file)) {
            WorkspaceState snapshot = Snapshots.copy(workspaceState);
            shared.enqueueStore(file, () -> shared.serialize(snapshot, file), ConfigSchema.WORKSPACE);
        }
    }

    /**
     * The config directory, absolute: the {@code EDITORA_CONFIG_DIR} environment variable if set (as the config
     * folder, a relative one against the working directory), otherwise {@code ~/.editora} (or {@code ~/.editora-dev} in dev mode). Works on
     * macOS, Linux, and Windows.
     */
    static Path defaultConfigDir() {
        return defaultConfigDir(false);
    }

    static Path defaultConfigDir(boolean dev) {
        return absolute(
                resolveConfigDir(System.getenv("EDITORA_CONFIG_DIR"), System.getProperty("user.home", "."), dev));
    }

    /**
     * {@code dir} made absolute against the working directory the launch was started in, and normalized. A relative
     * {@code EDITORA_CONFIG_DIR} or {@code --config-dir} names a folder relative to where it was typed; kept relative,
     * every path derived from it (the language servers' workspaces among them) would follow whatever folder a
     * process spawned later runs in instead.
     */
    static Path absolute(Path dir) {
        return dir.toAbsolutePath().normalize();
    }

    /**
     * The config directory a launch will use, at the full documented precedence: the {@code --config-dir}
     * CLI argument &gt; {@code --dev} ({@code ~/.editora-dev}) &gt; {@code EDITORA_CONFIG_DIR} &gt;
     * {@code ~/.editora}. A flag wins over the variable: what is typed on the command line is the more
     * specific instruction.
     *
     * <p>Exists so the two places that need it share one rule: the bootstrap {@code ConfigManager} in
     * {@code App.start}, and the single-instance claim in {@code App.main} — which runs before any
     * {@code ConfigManager} exists, yet has to name the directory in order to scope an instance to it. A
     * second copy of this precedence that drifted would silently let a {@code --dev} launch hand off to the
     * production editor.
     */
    public static Path configDirFor(@Nullable String cliConfigDir, boolean dev) {
        return cliConfigDir != null && !cliConfigDir.isBlank()
                ? absolute(Path.of(cliConfigDir.trim()))
                : defaultConfigDir(dev);
    }

    static Path resolveConfigDir(String editoraHome, String userHome) {
        return resolveConfigDir(editoraHome, userHome, false);
    }

    /**
     * Pure resolver (unit-testable): {@code userHome/.editora-dev} when {@code dev} (so the {@code --dev}
     * instance never shares config with production), else {@code editoraHome} (the variable, trimmed) when set
     * and non-blank, else {@code userHome/.editora}. {@code --dev} is typed on the command line, so it wins
     * over the variable; to run a development instance on another folder, name it with {@code --config-dir}.
     * The same folder on every OS: nothing here branches on the system.
     */
    static Path resolveConfigDir(@Nullable String editoraHome, @Nullable String userHome, boolean dev) {
        String home = userHome == null || userHome.isBlank() ? "." : userHome;
        if (dev) {
            return Path.of(home, APP_DIR_NAME_DEV);
        }
        if (editoraHome != null && !editoraHome.isBlank()) {
            return Path.of(editoraHome.trim());
        }
        return Path.of(home, APP_DIR_NAME);
    }
}
