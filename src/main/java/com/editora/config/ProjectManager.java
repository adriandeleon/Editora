package com.editora.config;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.config.migration.ConfigLoadProblem;
import com.editora.config.migration.ConfigMigrations;
import com.editora.config.migration.ConfigSchema;
import com.editora.perf.BlockingSites;
import com.editora.vfs.Vfs;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.jspecify.annotations.Nullable;

/**
 * Tracks the user's projects and the active one, persisted as JSON in {@code <configDir>/projects.json}.
 * Each project's session state ({@link WorkspaceState}) lives in its own
 * {@code <configDir>/projects/<id>.json} (see {@link #stateFile(Project)}); this class only manages the
 * index. Missing/malformed input falls back to "no project" (the default global session).
 */
public class ProjectManager {

    static final String INDEX_FILE_NAME = "projects.json";
    static final String PROJECTS_DIR = "projects";

    /** The serialized index: the known projects, the last-focused one, and the open-window set. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Index {
        /** Current on-disk schema version of {@code projects.json}. v1→v2 added {@code openProjectIds}. */
        public static final int SCHEMA_VERSION = 2;

        private int schemaVersion = SCHEMA_VERSION;
        private List<Project> projects = new ArrayList<>();
        /** The last-focused project ("" = the no-project/global window). Drives focus on restore. */
        private String activeProjectId = "";
        /** Project ids whose windows were open at last quit ("" = the global window). Empty ⇒ open global. */
        private List<String> openProjectIds = new ArrayList<>();

        public int getSchemaVersion() {
            return schemaVersion;
        }

        public void setSchemaVersion(int schemaVersion) {
            this.schemaVersion = schemaVersion;
        }

        public List<Project> getProjects() {
            return projects;
        }

        public void setProjects(List<Project> projects) {
            this.projects = projects == null ? new ArrayList<>() : projects;
        }

        public String getActiveProjectId() {
            return activeProjectId;
        }

        public void setActiveProjectId(String activeProjectId) {
            this.activeProjectId = activeProjectId == null ? "" : activeProjectId;
        }

        public List<String> getOpenProjectIds() {
            return openProjectIds;
        }

        public void setOpenProjectIds(List<String> openProjectIds) {
            this.openProjectIds = openProjectIds == null ? new ArrayList<>() : openProjectIds;
        }
    }

    private static final Logger LOG = Logger.getLogger(ProjectManager.class.getName());

    private final ObjectMapper json = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final Path configDir;
    private Index index = new Index();
    /** What {@link #load()} could not read as written (see {@link #loadProblems()}). */
    private final List<ConfigLoadProblem> loadProblems = new ArrayList<>();
    /** Keeps a save from undoing what another process wrote to the index (see {@link StoreSync}). */
    private final StoreSync sync;
    /**
     * True from {@link #load()} until the user changes the project list, when the index on disk could not be
     * read (unparseable, empty, or written by a newer build — now or in an earlier launch whose set-aside
     * copy is still there). See {@link #loadedIntact()}.
     */
    private boolean holdingFailedIndex;
    /**
     * The shared writer the index is written on, once {@link SharedConfig} attaches it; {@code null} for an index
     * used on its own (a test, a tool), which writes on the calling thread.
     */
    private @Nullable ConfigWriter writer;
    /** Told of a failed {@link #save()}; the default only logs. */
    private BiConsumer<Path, IOException> onWriteError =
            (file, e) -> LOG.log(Level.SEVERE, "Failed to write " + file, e);

    /** Told after the project list changes ({@link #addListener}). */
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    /**
     * Projects made for one window and never written: an ADE session's worktree opened in an IDE window
     * ({@link #createTemporary}). Not in {@link #list()}, the open-window set or the active project; gone with
     * {@link #delete}, which the window's close calls (ADE review round 2, K5).
     */
    private final List<Project> temporary = new ArrayList<>();

    public ProjectManager(Path configDir) {
        this.configDir = configDir;
        this.sync = new StoreSync(configDir, json);
        load();
    }

    private Path indexFile() {
        return configDir.resolve(INDEX_FILE_NAME);
    }

    private void load() {
        index = ConfigMigrations.readVersioned(
                indexFile(), json, new Index(), ConfigSchema.PROJECTS, loadProblems::add);
        holdingFailedIndex = loadProblems.stream()
                        .anyMatch(p -> p.kind() == ConfigLoadProblem.Kind.UNREADABLE
                                || p.kind() == ConfigLoadProblem.Kind.NEWER_VERSION)
                || (!Files.exists(indexFile()) && newerCopySetAside());
        try {
            sync.loaded(indexFile(), json.writeValueAsBytes(index));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not record the loaded projects index", e);
        }
    }

    /**
     * Whether a {@code projects.json.v<n>.bak} newer than this build sits beside the index: an earlier launch
     * of this (older) build moved the real index aside, so a missing index now is not a first run.
     */
    private boolean newerCopySetAside() {
        String prefix = INDEX_FILE_NAME + ".v";
        try (DirectoryStream<Path> copies = Files.newDirectoryStream(configDir, prefix + "*.bak*")) {
            for (Path copy : copies) {
                String rest = copy.getFileName().toString().substring(prefix.length());
                int end = rest.indexOf('.');
                try {
                    if (end > 0 && Integer.parseInt(rest.substring(0, end)) > Index.SCHEMA_VERSION) {
                        return true;
                    }
                } catch (NumberFormatException notACopy) {
                    // some other file
                }
            }
        } catch (IOException | RuntimeException e) {
            return false; // no config dir yet: a first run
        }
        return false;
    }

    /**
     * Whether the index in memory is the one the user's last session wrote. False when {@code projects.json}
     * could not be read — unparseable, empty (a write the OS never flushed), or from a newer build — and the
     * user has not rebuilt the project list since.
     *
     * <p>While false, the open-window set here is the empty default, <b>not</b> "every window was closed":
     * nothing may be cleaned up on the strength of it (the launch-time sweep of untitled-window session files
     * used to delete all of them), and {@link #save()} leaves the file on disk alone so the damaged or newer
     * index is not replaced by an empty one behind the user's back.
     */
    public boolean loadedIntact() {
        return !holdingFailedIndex;
    }

    /**
     * Whether the open-window set here can be trusted to name <em>every</em> window session worth keeping —
     * the condition for deleting the session files of windows that are not in it. Not while the index failed
     * to load, and not while a copy of an index that could not be read ({@code projects.json.corrupt.bak},
     * {@code projects.json.v<n>.bak}) is still beside it: the windows that copy lists have their sessions on
     * disk too, and restoring the copy must find them there.
     */
    public boolean openSetIsComplete() {
        if (holdingFailedIndex) {
            return false;
        }
        BlockingSites.enter("ProjectManager.openSetIsComplete");
        try (DirectoryStream<Path> copies = Files.newDirectoryStream(configDir, INDEX_FILE_NAME + ".*bak*")) {
            return !copies.iterator().hasNext();
        } catch (IOException | RuntimeException e) {
            return !Files.isDirectory(configDir); // no config dir: a first run, nothing to sweep anyway
        }
    }

    /**
     * What could not be read from {@code projects.json} as written: an unparseable index, one written by a
     * newer build, or values that kept their default. {@link SharedConfig} reports these with its own.
     */
    List<ConfigLoadProblem> loadProblems() {
        return List.copyOf(loadProblems);
    }

    /** From here on {@link #save()} and {@link #delete} queue their file work on {@code writer}. */
    void useWriter(ConfigWriter writer) {
        this.writer = writer;
    }

    /** Routes a failed {@link #save()} to {@code handler} instead of the log alone. */
    void setOnWriteError(BiConsumer<Path, IOException> handler) {
        this.onWriteError = handler;
    }

    /** True when the index on disk holds content that was neither loaded nor copied aside. */
    private boolean writeProtected() {
        return loadProblems.stream().anyMatch(ConfigLoadProblem::mustNotOverwrite);
    }

    /**
     * Writes the index to {@code projects.json}.
     *
     * <p>Never throws: this runs inside window open/close/focus handlers, where an exception from a full disk
     * or a read-only config dir used to abort the rest of the handler with nothing shown. A failure is
     * reported through the write-error handler instead. An index that could be neither read nor backed up is
     * left alone — the one in memory is the defaults loaded in its place. So is one that could not be read at
     * all, until the user adds or deletes a project (see {@link #loadedIntact()}): window focus, open and
     * close call this constantly, and none of them is a reason to write an empty index over a damaged one.
     *
     * <p>Another process's changes to the file are kept: only what this process changed is written
     * ({@link StoreSync}), and nothing at all when it changed nothing.
     *
     * <p>With the shared writer attached (the app) the index is copied here and serialized, merged and written on
     * the writer's thread ({@link #saveQueued}): window open, close and focus call this on the FX thread
     * (PERF-01, Pauta 6.2.0). A caller that is not the FX thread then waits for the write.
     *
     * @return whether the index in memory is now the one on disk (queued, for an FX caller)
     */
    public boolean save() {
        try {
            return write();
        } finally {
            heardChange(); // after the write, or its queueing: a listener never sees a list not yet saved (P4)
        }
    }

    private boolean write() {
        if (writeProtected() || holdingFailedIndex) {
            return false;
        }
        ConfigWriter queue = writer;
        if (queue != null) {
            enqueue(queue);
            if (Platform.isFxApplicationThread() || queue.onWriterThread()) {
                return true;
            }
            queue.awaitQueued();
            return !queue.hasFailedWrite(indexFile());
        }
        saveGeneration.incrementAndGet(); // this save is newer than any queued one still waiting
        try {
            Files.createDirectories(configDir);
            sync.write(indexFile(), json.writeValueAsBytes(index), ConfigSchema.PROJECTS, null);
        } catch (IOException e) {
            onWriteError.accept(indexFile(), e);
            return false;
        }
        return true;
    }

    /**
     * Counts saves, queued and direct, so a queued write that a later {@link #save} overtook writes nothing:
     * the two run on different threads, and the older bytes must not land after the newer ones.
     */
    private final AtomicLong saveGeneration = new AtomicLong();

    /**
     * As {@link #save()}, with the write queued on {@code writer} instead of done here: the index is copied now,
     * on the calling thread ({@link Snapshots#copy}), and serialized and written (with the same merge rules) on
     * the writer's thread. A failure is reported and retried by the writer like any queued store.
     */
    public void saveQueued(ConfigWriter writer) {
        try {
            enqueue(writer);
        } finally {
            heardChange();
        }
    }

    private void enqueue(ConfigWriter writer) {
        if (writeProtected() || holdingFailedIndex) {
            return;
        }
        Index snapshot = Snapshots.copy(index);
        long generation = saveGeneration.incrementAndGet();
        Path file = indexFile();
        writer.enqueue(file, () -> {
            if (generation != saveGeneration.get()) {
                return ConfigWriter.UNCHANGED; // a newer save already wrote (or will write) the index
            }
            BlockingSites.enter("json " + INDEX_FILE_NAME);
            byte[] mine = json.writeValueAsBytes(snapshot);
            Files.createDirectories(configDir);
            return sync.write(file, mine, ConfigSchema.PROJECTS, null) ? null : ConfigWriter.UNCHANGED;
        });
    }

    public List<Project> list() {
        return List.copyOf(index.getProjects());
    }

    /**
     * Runs {@code listener} after each change to the project list: a project added ({@link #createOrGet} of a new
     * root), removed ({@link #delete}) or renamed ({@link #rename}). Not for the active project or the open-window
     * set, which change on every focus. It runs once the change is saved or its save queued ({@link #save},
     * {@link #saveQueued}, which every caller of those calls), on the thread that saves, the FX thread in the app; it
     * only reads. Changes made before one save are heard once. The ADE's sidebar and New session dialog and the IDE windows' project menus
     * listen (docs/ade-projects.md, section 4). Returns what stops it listening, for a window that closes.
     */
    public Runnable addListener(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** Whether the project list changed since the listeners last heard: told at the next save (#2255 review, P4). */
    private final java.util.concurrent.atomic.AtomicBoolean unheard = new java.util.concurrent.atomic.AtomicBoolean();

    /** Marks the project list changed; the listeners hear of it once the change is saved or queued. */
    private void changed() {
        unheard.set(true);
    }

    /** How many listeners hear the project list (tests: a closed window or manager lets go of its own). */
    public int listenerCount() {
        return listeners.size();
    }

    /** Tells every listener of a change not heard yet; one that throws is logged and the rest still run. */
    private void heardChange() {
        if (!unheard.getAndSet(false)) {
            return;
        }
        for (Runnable l : listeners) {
            try {
                l.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A project-list listener failed", e);
            }
        }
    }

    /**
     * Gives project {@code projectId} the name {@code name} (stripped; a blank name is refused). Its id, root and the
     * data kept under its id stay as they are. Returns whether the name changed. Callers persist via {@link #save()}.
     */
    public boolean rename(String projectId, String name) {
        String next = name == null ? "" : name.strip();
        List<Project> all = index.getProjects();
        for (int i = 0; i < all.size(); i++) {
            Project p = all.get(i);
            if (p.id().equals(projectId)) {
                if (next.isEmpty() || next.equals(p.name())) {
                    return false;
                }
                all.set(i, new Project(p.id(), next, p.root()));
                holdingFailedIndex = false; // the user is rebuilding the list; what could not be read is in its .bak
                changed();
                return true;
            }
        }
        return false;
    }

    /**
     * The project with id {@code projectId}, listed or {@linkplain #createTemporary temporary}; {@code null} when
     * there is none.
     */
    public @Nullable Project byId(String projectId) {
        for (Project p : index.getProjects()) {
            if (p.id().equals(projectId)) {
                return p;
            }
        }
        return temporaryById(projectId);
    }

    /** Whether {@code projectId} names a {@linkplain #createTemporary temporary} project. */
    public boolean isTemporary(String projectId) {
        return temporaryById(projectId) != null;
    }

    private @Nullable Project temporaryById(@Nullable String projectId) {
        for (Project p : temporary) {
            if (p.id().equals(projectId)) {
                return p;
            }
        }
        return null;
    }

    /** The active project, or {@code null} when none is open (the default global session). */
    public @Nullable Project active() {
        String id = index.getActiveProjectId();
        if (id.isEmpty()) {
            return null;
        }
        return index.getProjects().stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .orElse(null);
    }

    /** Makes {@code projectId} the active project; a {@linkplain #createTemporary temporary} one never is. */
    public void setActive(String projectId) {
        if (isTemporary(projectId)) {
            return; // never written, so never the project a launch starts in
        }
        index.setActiveProjectId(projectId == null ? "" : projectId);
    }

    /** The project keys whose windows were open ({@code ""} = the global window). Callers persist via {@link #save()}. */
    public List<String> openProjectIds() {
        return List.copyOf(index.getOpenProjectIds());
    }

    /** Records that a window for {@code projectKey} ({@code ""} = global) is open. Callers persist via {@link #save()}. */
    public void markOpen(String projectKey) {
        String key = projectKey == null ? "" : projectKey;
        if (isTemporary(key)) {
            return; // a temporary project's window does not come back next launch
        }
        if (!index.getOpenProjectIds().contains(key)) {
            index.getOpenProjectIds().add(key);
        }
    }

    /** Records that the window for {@code projectKey} ({@code ""} = global) has closed. Callers persist via {@link #save()}. */
    public void markClosed(String projectKey) {
        index.getOpenProjectIds().remove(projectKey == null ? "" : projectKey);
    }

    /**
     * Replaces the open-window set with exactly {@code keys} (order preserved, de-duplicated, {@code null}
     * → {@code ""}). Used to reconcile the persisted set to the live set of open windows. Persist via
     * {@link #save()}.
     */
    public void setOpenWindows(Collection<String> keys) {
        List<String> list = new ArrayList<>();
        for (String k : keys) {
            String key = k == null ? "" : k;
            if (!list.contains(key) && !isTemporary(key)) {
                list.add(key);
            }
        }
        index.setOpenProjectIds(list);
    }

    /** True if a window for {@code projectKey} ({@code ""} = global) is recorded as open. */
    public boolean isOpen(String projectKey) {
        return index.getOpenProjectIds().contains(projectKey == null ? "" : projectKey);
    }

    /**
     * Removes the project from the index and deletes its per-project session-state file. The project's
     * folder and its files on disk are left untouched. Clears the active project if it was the one
     * removed. Callers persist via {@link #save()}.
     */
    public boolean delete(String projectId) {
        if (projectId == null || projectId.isEmpty()) {
            return false;
        }
        if (temporary.removeIf(p -> p.id().equals(projectId))) {
            deleteStateFile(projectId); // never listed: the list and the index on disk are as they were
            return true;
        }
        boolean removed = index.getProjects().removeIf(p -> p.id().equals(projectId));
        if (removed) {
            holdingFailedIndex = false; // the user is rebuilding the list; what could not be read is in its .bak
        }
        if (projectId.equals(index.getActiveProjectId())) {
            index.setActiveProjectId("");
        }
        index.getOpenProjectIds().remove(projectId); // a deleted project can't have an open window
        deleteStateFile(projectId);
        if (removed) {
            changed();
        }
        return removed;
    }

    /** Deletes project {@code projectId}'s session-state file, after any write of it still queued. */
    private void deleteStateFile(String projectId) {
        Path stateFile = configDir.resolve(PROJECTS_DIR).resolve(projectId + ".json");
        ConfigWriter queue = writer;
        if (queue == null) {
            deleteQuietly(stateFile);
        } else {
            // On the writer thread, after (and in place of) any write of the session still queued, which would
            // otherwise bring the file back.
            queue.cancel(stateFile);
            queue.run(() -> deleteQuietly(stateFile));
        }
    }

    private static void deleteQuietly(Path file) {
        BlockingSites.enter("ProjectManager.delete");
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // best effort — a leftover state file is harmless
        }
    }

    /**
     * The project whose root is {@code root} (matched by absolute, normalized path), listed or
     * {@linkplain #createTemporary temporary}, or {@code null}.
     */
    public @Nullable Project find(Path root) {
        String absRoot = storedRoot(root);
        for (Project p : index.getProjects()) {
            if (p.root().equals(absRoot)) {
                return p;
            }
        }
        for (Project p : temporary) {
            if (p.root().equals(absRoot)) {
                return p;
            }
        }
        return null;
    }

    /**
     * How a root is written in the index: a local folder as its absolute path (as always), a remote one as
     * its {@code sftp://} URI, which says which host it is on. Two hosts' {@code /srv/app} are two projects.
     */
    private static String storedRoot(Path root) {
        return Vfs.toStorableString(root.toAbsolutePath().normalize());
    }

    /**
     * Returns the existing project for {@code root} (matched by absolute path), or creates and stores a
     * new one named {@code name}. Does not change the active project or persist; callers do that.
     */
    public Project createOrGet(String name, Path root) {
        Project existing = find(root);
        if (existing != null && temporary.remove(existing)) {
            index.getProjects().add(existing); // opened as a project of yours: listed from now on, under its id
            holdingFailedIndex = false;
            changed();
            return existing;
        }
        if (existing != null) {
            return existing;
        }
        String absRoot = storedRoot(root);
        Project project = new Project(uniqueId(idFor(name, absRoot)), name, absRoot);
        index.getProjects().add(project);
        holdingFailedIndex = false; // the user is rebuilding the list; what could not be read is in its .bak
        changed();
        return project;
    }

    /**
     * The project for {@code root} when there is one, listed or not; else a new one named {@code name} that only this
     * run knows: never in {@link #list()}, never written to the index, never the active project or in the open-window
     * set. An ADE session's worktree opened in an IDE window is one, so a folder the ADE removes later is not in your
     * Projects list for good (ADE review round 2, K5). {@link #delete} drops it, and {@link #createOrGet} of its root
     * makes it a listed project.
     */
    public Project createTemporary(String name, Path root) {
        Project existing = find(root);
        if (existing != null) {
            return existing;
        }
        String absRoot = storedRoot(root);
        Project project = new Project(uniqueId(idFor(name, absRoot)), name, absRoot);
        temporary.add(project);
        return project;
    }

    /**
     * {@code id}, or {@code id-2}, {@code id-3}, … when another project already has it. The id names the
     * project's session file and its bookmark/note/breakpoint buckets, and {@link #idFor} hashes the root to
     * only 32 bits: two folders with the same name whose paths collide would otherwise share all of them.
     */
    private String uniqueId(String id) {
        String candidate = id;
        for (int n = 2; idInUse(candidate); n++) {
            candidate = id + "-" + n;
        }
        return candidate;
    }

    private boolean idInUse(String id) {
        return index.getProjects().stream().anyMatch(p -> p.id().equals(id)) || temporaryById(id) != null;
    }

    /** Per-project session-state file: {@code <configDir>/projects/<id>.json}. */
    public Path stateFile(Project project) {
        return configDir.resolve(PROJECTS_DIR).resolve(project.id() + ".json");
    }

    /** A filesystem-safe id: a name slug plus a short hash of the root path. Unique only via {@link #uniqueId}. */
    private static String idFor(String name, String absRoot) {
        String slug =
                name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (slug.isEmpty()) {
            slug = "project";
        }
        String hash = Integer.toHexString(absRoot.hashCode());
        return slug + "-" + hash;
    }
}
