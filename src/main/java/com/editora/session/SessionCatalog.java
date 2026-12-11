package com.editora.session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.io.AtomicFileWrite;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/**
 * Every agent chat, in {@code <configDir>/sessions/index.json}: what the ADE sidebar and the AI Agent panel's Chats
 * list show — grouped by project, archived or not, with each chat's status. It replaces the flat, 40-entry
 * {@code agent-sessions.json}: there is no cap, and an archived chat stays until it is deleted. Each chat also has a
 * transcript file, {@code sessions/<id>.jsonl} ({@link #transcriptFile}); the catalog only names it and deletes it
 * with its chat.
 *
 * <p>Every change is written at once, whole, with {@link AtomicFileWrite}: a failed write leaves the previous index
 * on disk as it was. The change stays in memory, the failure goes to the {@code saveFailures} consumer, and the next
 * change writes the whole index again.
 *
 * <p>An index that cannot be read is set aside as {@code index.json.corrupt-<millis>} before anything writes over it,
 * and the catalog starts empty (and imports the old history again). One from a newer build is copied to
 * {@code index.json.v<n>.bak} first and then read as far as this build understands it.
 *
 * <p>{@link #importLegacy} brings in the chats of the old {@code agent-sessions.json} once (see
 * {@link LegacySessionImport}); the old file is left as it is, for a downgrade.
 *
 * <p>Thread-safe. The app holds one catalog for every window. Listeners are called on the thread that made the
 * change, after it is written, with the whole list as it then is; a UI hands that to its own thread.
 */
public final class SessionCatalog {

    public static final String DIRECTORY_NAME = "sessions";
    public static final String INDEX_FILE_NAME = "index.json";
    public static final String TRANSCRIPT_SUFFIX = ".jsonl";
    /** The old resume history in the config directory, imported by {@link #importLegacy}. */
    public static final String LEGACY_FILE_NAME = "agent-sessions.json";

    public static final int SCHEMA_VERSION = 1;

    /** Told the whole catalog, as {@link #list} gives it, after each change. */
    @FunctionalInterface
    public interface Listener {
        void catalogChanged(List<SessionRecord> records);
    }

    /** Most recently updated first; then most recently created; then by id, so the order is total. */
    public static final Comparator<SessionRecord> RECENT_FIRST = Comparator.comparingLong(SessionRecord::updatedAt)
            .thenComparingLong(SessionRecord::createdAt)
            .reversed()
            .thenComparing(SessionRecord::id);

    private static final Logger LOG = Logger.getLogger(SessionCatalog.class.getName());

    private final Path configDir;
    private final Path directory;
    private final Path index;
    private final AtomicFileWrite.FileOperations files;
    private final Consumer<IOException> saveFailures;
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    /** Told of each failed write, besides {@code saveFailures} (the log): {@link #watchSaveFailures}. */
    private final List<Consumer<IOException>> failureWatchers = new CopyOnWriteArrayList<>();

    /** By id, in the order they were added. Guarded by {@code this}. */
    private final Map<String, SessionRecord> records = new LinkedHashMap<>();

    /**
     * {@link #records} as {@link #list} gives it, set under the lock as they change and read without it: a reader on
     * the FX thread never waits for a write's fsync (ADE review 2026-12 round 2, L5).
     */
    private volatile List<SessionRecord> latest = List.of();

    private boolean legacyImported;

    /** True when the index on disk could be neither read nor kept: then it is never written over. */
    private boolean readOnly;

    /** The catalog in {@code configDir}, read now; save failures are logged. */
    public SessionCatalog(Path configDir) {
        this(configDir, AtomicFileWrite.systemFileOperations(), e -> LOG.log(Level.WARNING, e.getMessage(), e));
    }

    SessionCatalog(Path configDir, AtomicFileWrite.FileOperations files, Consumer<IOException> saveFailures) {
        this.configDir = configDir;
        this.directory = configDir.resolve(DIRECTORY_NAME);
        this.index = directory.resolve(INDEX_FILE_NAME);
        this.files = files;
        this.saveFailures = e -> {
            saveFailures.accept(e);
            for (Consumer<IOException> w : failureWatchers) {
                w.accept(e);
            }
        };
        load();
    }

    /** The catalog in {@code configDir} with the old history imported (once; see {@link #importLegacy}). */
    public static SessionCatalog open(Path configDir) {
        SessionCatalog catalog = new SessionCatalog(configDir);
        catalog.importLegacy();
        return catalog;
    }

    /**
     * Tells {@code watcher} of each write of the index (or a transcript's delete) that fails, on the thread that
     * wrote, until the returned action is run: the ADE says so once instead of only the log (ADE full review
     * 2026-12-10, L8).
     */
    public Runnable watchSaveFailures(Consumer<IOException> watcher) {
        failureWatchers.add(watcher);
        return () -> failureWatchers.remove(watcher);
    }

    /** {@code <configDir>/sessions}. */
    public Path directory() {
        return directory;
    }

    /** {@code <configDir>/sessions/index.json}. */
    public Path indexFile() {
        return index;
    }

    /**
     * Where chat {@code id}'s transcript log lives: {@code sessions/<id>.jsonl}, written by the ADE window that runs the
     * chat ({@link TranscriptLog}) and removed with the chat.
     *
     * @throws IllegalArgumentException when {@code id} is not a valid session id
     */
    public Path transcriptFile(String id) {
        if (!SessionRecord.isValidId(id)) {
            throw new IllegalArgumentException("Not a session id: " + id);
        }
        return directory.resolve(id + TRANSCRIPT_SUFFIX);
    }

    /**
     * Every chat, archived ones included, most recently updated first. Never waits for a write under way: a change
     * shows as soon as it is made, before it is on disk.
     */
    public List<SessionRecord> list() {
        return latest;
    }

    /** The chat with catalog id {@code id}. */
    public synchronized Optional<SessionRecord> find(String id) {
        return Optional.ofNullable(records.get(id));
    }

    /** The chat the agent knows as {@code acpSessionId}. */
    public synchronized Optional<SessionRecord> findByAcpSessionId(String acpSessionId) {
        return records.values().stream()
                .filter(r -> acpSessionId.equals(r.acpSessionId()))
                .findFirst();
    }

    /** Calls {@code listener} after every change from now on. Run the returned action to stop. */
    public Runnable observe(Listener listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * Adds a new chat.
     *
     * @throws IllegalArgumentException when a chat with that id is already in the catalog
     */
    public void add(SessionRecord record) {
        List<SessionRecord> snapshot;
        synchronized (this) {
            if (records.containsKey(record.id())) {
                throw new IllegalArgumentException("Session already in the catalog: " + record.id());
            }
            records.put(record.id(), record);
            snapshot = saveAndSnapshot();
        }
        notifyListeners(snapshot);
    }

    /**
     * Replaces chat {@code id} with what {@code change} makes of it, and writes the catalog when that differs.
     *
     * @return the chat as it now is; empty when there is no chat {@code id}
     * @throws IllegalArgumentException when {@code change} returns a record with another id
     */
    public Optional<SessionRecord> update(String id, UnaryOperator<SessionRecord> change) {
        List<SessionRecord> snapshot;
        SessionRecord updated;
        synchronized (this) {
            SessionRecord current = records.get(id);
            if (current == null) {
                return Optional.empty();
            }
            updated = change.apply(current);
            if (!updated.id().equals(id)) {
                throw new IllegalArgumentException("A session's id cannot change: " + id + " → " + updated.id());
            }
            if (updated.equals(current)) {
                return Optional.of(current);
            }
            records.put(id, updated);
            snapshot = saveAndSnapshot();
        }
        notifyListeners(snapshot);
        return Optional.of(updated);
    }

    /** Gives chat {@code id} the title {@code title}, stripped; a blank one is ignored. True when it changed. */
    public boolean rename(String id, String title) {
        String value = title.strip();
        if (value.isEmpty()) {
            return false;
        }
        return changes(id, r -> r.withTitle(value));
    }

    /** Archives chat {@code id}, or brings it back when {@code archived} is false. True when it changed. */
    public boolean archive(String id, boolean archived) {
        return changes(id, r -> r.withArchived(archived));
    }

    /** Removes chat {@code id} and its transcript file. True when it was there. */
    public boolean delete(String id) {
        List<SessionRecord> snapshot;
        synchronized (this) {
            if (records.remove(id) == null) {
                return false;
            }
            snapshot = snapshot();
            boolean saved = save();
            // Only once the index no longer lists the chat: else a restart would show it without its transcript.
            if (saved) {
                try {
                    files.deleteIfExists(transcriptFile(id));
                } catch (IOException e) {
                    saveFailures.accept(e);
                }
            }
        }
        notifyListeners(snapshot);
        return true;
    }

    /**
     * Brings in the chats of the old {@code agent-sessions.json}, once: after an import that found the file, later
     * calls do nothing. A chat already in the catalog (by id or agent session id) is not added again. A missing or
     * unreadable old file imports nothing and is tried again next time. The old file is never changed.
     *
     * @return how many chats were added
     */
    public int importLegacy() {
        List<SessionRecord> snapshot;
        int added = 0;
        synchronized (this) {
            if (legacyImported) {
                return 0;
            }
            Path legacy = configDir.resolve(LEGACY_FILE_NAME);
            switch (LegacySessionImport.read(legacy)) {
                case LegacySessionImport.Result.Missing missing -> {
                    return 0;
                }
                case LegacySessionImport.Result.Unreadable unreadable -> {
                    LOG.warning(() -> "Not importing " + legacy + ": " + unreadable.reason());
                    return 0;
                }
                case LegacySessionImport.Result.Found found -> {
                    for (SessionRecord r : found.records()) {
                        String acpId = r.acpSessionId();
                        boolean known = records.containsKey(r.id())
                                || (acpId != null
                                        && records.values().stream().anyMatch(e -> acpId.equals(e.acpSessionId())));
                        if (!known) {
                            records.put(r.id(), r);
                            added++;
                        }
                    }
                }
            }
            legacyImported = true;
            snapshot = saveAndSnapshot();
        }
        notifyListeners(snapshot);
        return added;
    }

    /** True once the old history has been imported (and the index says so). */
    public synchronized boolean legacyImported() {
        return legacyImported;
    }

    private boolean changes(String id, UnaryOperator<SessionRecord> change) {
        SessionRecord before = find(id).orElse(null);
        return before != null
                && update(id, change).map(after -> !after.equals(before)).orElse(false);
    }

    private void notifyListeners(List<SessionRecord> snapshot) {
        for (Listener l : listeners) {
            try {
                l.catalogChanged(snapshot);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Session catalog listener failed", e);
            }
        }
    }

    /** Writes the whole index (under the lock, so writes land in order) and returns the list as it now is. */
    private List<SessionRecord> saveAndSnapshot() {
        List<SessionRecord> now = snapshot();
        save();
        return now;
    }

    /** The list as it now is, which {@link #list} gives from now on. Under the lock. */
    private List<SessionRecord> snapshot() {
        List<SessionRecord> now = records.values().stream().sorted(RECENT_FIRST).toList();
        latest = now;
        return now;
    }

    /** Writes the whole index; true when it is on disk. A failure goes to {@code saveFailures}. */
    private boolean save() {
        if (readOnly) {
            saveFailures.accept(new IOException("Not writing " + index + ": it could not be read or set aside"));
            return false;
        }
        try {
            files.createDirectories(directory);
            byte[] bytes = mapper.writeValueAsBytes(
                    SessionCatalogJson.write(SCHEMA_VERSION, legacyImported, new ArrayList<>(records.values())));
            return AtomicFileWrite.writeIf(index, bytes, () -> true, files);
        } catch (IOException e) {
            saveFailures.accept(e);
            return false;
        }
    }

    private synchronized void load() {
        if (!Files.exists(index)) {
            return;
        }
        JsonNode root;
        try {
            root = mapper.readTree(new String(Files.readAllBytes(index), StandardCharsets.UTF_8));
        } catch (JacksonException e) {
            setAside("not JSON: " + e.getOriginalMessage());
            return;
        } catch (IOException e) {
            setAside("cannot read: " + e.getMessage());
            return;
        }
        if (root == null || !root.isObject()) {
            setAside("not a session index");
            return;
        }
        SessionCatalogJson.Parsed parsed = SessionCatalogJson.read(root);
        if (parsed.schemaVersion() > SCHEMA_VERSION) {
            keepNewer(parsed.schemaVersion());
        }
        if (parsed.skipped() > 0) {
            LOG.warning(() -> "Skipped " + parsed.skipped() + " unreadable entries in " + index);
        }
        for (SessionRecord r : parsed.records()) {
            // No agent runs before the catalog is read: a chat stored as working was cut off, and one stored as
            // needing you asked something that died with its agent (ADE review round 2, S2).
            boolean cutOff = r.status() == SessionRecord.Status.WORKING || r.status() == SessionRecord.Status.NEEDS_YOU;
            records.put(r.id(), cutOff ? r.withStatus(SessionRecord.Status.IDLE) : r);
        }
        legacyImported = parsed.legacyImported();
        snapshot();
    }

    /** Moves an unreadable index aside so the next write cannot destroy it; never writes over it if that fails. */
    private void setAside(String reason) {
        Path aside = directory.resolve(INDEX_FILE_NAME + ".corrupt-" + System.currentTimeMillis());
        try {
            Files.move(index, aside);
            LOG.warning(() -> "Session index " + reason + "; moved to " + aside.getFileName() + ", starting empty");
        } catch (IOException e) {
            readOnly = true;
            LOG.log(Level.WARNING, "Session index " + reason + ", and it could not be set aside; not writing it", e);
        }
    }

    /** Keeps a copy of an index written by a newer build, which this one will write without the newer fields. */
    private void keepNewer(int version) {
        Path backup = directory.resolve(INDEX_FILE_NAME + ".v" + version + ".bak");
        try {
            if (!Files.exists(backup)) {
                Files.copy(index, backup, StandardCopyOption.COPY_ATTRIBUTES);
            }
        } catch (IOException e) {
            readOnly = true;
            LOG.log(Level.WARNING, "Session index from a newer build could not be backed up; not writing it", e);
        }
    }
}
