package com.editora.session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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
import org.jspecify.annotations.Nullable;

/**
 * Every agent chat, in {@code <configDir>/sessions/index.json}: what the ADE sidebar and the AI Agent panel's Chats
 * list show — grouped by project, archived or not, with each chat's status. It replaces the flat, 40-entry
 * {@code agent-sessions.json}: there is no cap, and an archived chat stays until it is deleted. Each chat also has a
 * transcript file, {@code sessions/<id>.jsonl} ({@link #transcriptFile}), and may have a continuity file beside it
 * ({@link #continuityFile}); the catalog only names them and deletes them with their chat.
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
 * <p><b>Side sessions</b> (schema 2, docs/ade-side-sessions.md): a chat may name the chat that started it
 * ({@link SessionRecord#parentId}). {@link #add} and {@link #update} keep the links whole and refuse, with a
 * {@link FamilyRefused}, a link to a chat that is not here or is archived, a cycle, and a family more than
 * {@link #MAX_DEPTH} levels deep (D6). Deleting a chat makes its children top-level unless they go too (D9). An index
 * read with broken links (edited by hand, or written by a build with a bug) keeps every chat and drops only the
 * links that break a rule. {@link #children} and {@link #family} answer from an index rebuilt with each change.
 *
 * <p><b>Schema 1 → 2</b> adds nothing to a chat: every chat in a schema-1 index is top-level, and the index is
 * written as schema 2 at its next change. A build that only knows schema 1 copies a schema-2 index to {@code
 * index.json.v2.bak} before it writes it without the links (see above), so a downgrade loses no chat. When this build
 * then reads a schema-1 index beside such a copy, it gives the chats still here their links back from it and renames
 * the copy {@code index.json.v2.bak.restored}. Any other copy (one with no links, an unreadable one, or one an older
 * build made and never wrote over) is renamed {@code index.json.v2.bak.stale} at this build's first write: from then on
 * the index holds links the copy lacks, and the older build copies afresh only when no copy is there.
 *
 * <p><b>Schema 2 → 3</b> adds {@link SessionRecord#markedDone}, written only when set. An older build copies a schema-3
 * index to {@code index.json.v3.bak} and writes it without the marks; back here, a chat still in the index gets its
 * mark back from that copy unless it had a turn since (its {@code updatedAt} is newer than the copy's). Both copies,
 * {@code .v2.bak} and {@code .v3.bak}, are read newest first and retired as above.
 *
 * <p>Thread-safe. The app holds one catalog for every window. Listeners are called on the thread that made the
 * change, after it is written, with the whole list as it then is; a UI hands that to its own thread.
 */
public final class SessionCatalog {

    public static final String DIRECTORY_NAME = "sessions";
    public static final String INDEX_FILE_NAME = "index.json";
    public static final String TRANSCRIPT_SUFFIX = ".jsonl";
    /** The suffix of a chat's {@link SessionContinuity} file, beside its log. */
    public static final String CONTINUITY_SUFFIX = ".continuity.json";
    /** The old resume history in the config directory, imported by {@link #importLegacy}. */
    public static final String LEGACY_FILE_NAME = "agent-sessions.json";

    /**
     * 3: a chat marked done ({@code markedDone}, G11 of docs/ade-ccd-gaps-2026-12-11.md). 2: side sessions' links
     * ({@code parentId}, {@code startedBy}, {@code notesSeenAt}).
     */
    public static final int SCHEMA_VERSION = 3;

    /** The oldest schema whose downgrade copy ({@code index.json.v<n>.bak}) this build reads back: 2, the links. */
    static final int FIRST_COPIED_SCHEMA = 2;

    /**
     * How many levels a family has below its top chat: a side session may start its own, which may not (D6). A chat
     * whose parent is {@code MAX_DEPTH} levels down is refused.
     */
    public static final int MAX_DEPTH = 2;

    /** Why a link to a parent is refused ({@link FamilyRefused}). */
    public enum Refusal {
        /** The parent is not in the catalog. */
        PARENT_MISSING("the parent chat is not in the catalog"),
        /** The parent is archived: an archived chat starts no side session. */
        PARENT_ARCHIVED("the parent chat is archived"),
        /** The chat would be its own ancestor. */
        CYCLE("a chat cannot be its own ancestor"),
        /** The family would be more than {@link #MAX_DEPTH} levels deep (D6). */
        TOO_DEEP("a side session of a side session cannot start its own");

        private final String reason;

        Refusal(String reason) {
            this.reason = reason;
        }

        /** Why, in a sentence an agent or a log can read. */
        public String reason() {
            return reason;
        }
    }

    /** A chat's link to its parent broke a rule of the catalog; nothing was changed. */
    public static final class FamilyRefused extends IllegalArgumentException {

        private static final long serialVersionUID = 1L;

        private final Refusal refusal;

        FamilyRefused(String id, String parentId, Refusal refusal) {
            super("Session " + id + " cannot be a side session of " + parentId + ": " + refusal.reason());
            this.refusal = refusal;
        }

        public Refusal refusal() {
            return refusal;
        }
    }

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
     * {@link #records} as {@link #list}, {@link #find}, {@link #children} and {@link #family} give them, set under the
     * lock as they change and read without it: a reader on the FX thread never waits for a write's fsync (ADE review
     * 2026-12 round 2, L5).
     */
    private volatile View view = View.EMPTY;

    /**
     * The catalog as it now is: the list, newest first; each chat by id; and each parent's children, newest first.
     * Built once per change. A catalog with no side sessions has no children map to build.
     */
    private record View(
            List<SessionRecord> list, Map<String, SessionRecord> byId, Map<String, List<SessionRecord>> children) {

        static final View EMPTY = new View(List.of(), Map.of(), Map.of());

        static View of(List<SessionRecord> sorted) {
            Map<String, SessionRecord> byId = HashMap.newHashMap(sorted.size());
            Map<String, List<SessionRecord>> children = null;
            for (SessionRecord r : sorted) {
                byId.put(r.id(), r);
                String parent = r.parentId();
                if (parent != null) {
                    if (children == null) {
                        children = new HashMap<>();
                    }
                    children.computeIfAbsent(parent, k -> new ArrayList<>(2)).add(r);
                }
            }
            if (children == null) {
                return new View(sorted, Collections.unmodifiableMap(byId), Map.of());
            }
            children.replaceAll((k, v) -> Collections.unmodifiableList(v));
            return new View(sorted, Collections.unmodifiableMap(byId), Collections.unmodifiableMap(children));
        }
    }

    private boolean legacyImported;

    /**
     * When the index was last written before this catalog read it (epoch milliseconds; 0 with no index): an old
     * history entry stamped after it was made or used by a build without the catalog, after a downgrade.
     */
    private long indexWrittenAt;

    /** True when the index on disk could be neither read nor kept: then it is never written over. */
    private boolean readOnly;

    /**
     * Whether this catalog has written the index yet: the first write retires a downgrade's copy ({@link
     * #retireBackup}), as {@code .restored} when {@link #restoredFrom} gave something back, else as {@code .stale}.
     */
    private boolean wrote;

    /** The downgrade's copies this load restored links or done marks from; empty for none. */
    private Set<Path> restoredFrom = Set.of();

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
     * Where chat {@code id}'s Decisions, queued prompts and prompt recall live: {@code sessions/<id>.continuity.json},
     * beside its log ({@link SessionContinuity}, H9), and removed with the chat.
     *
     * @throws IllegalArgumentException when {@code id} is not a valid session id
     */
    public Path continuityFile(String id) {
        if (!SessionRecord.isValidId(id)) {
            throw new IllegalArgumentException("Not a session id: " + id);
        }
        return directory.resolve(id + CONTINUITY_SUFFIX);
    }

    /**
     * Where chat {@code id}'s pictures live: {@code sessions/<id>.images}, beside its log ({@link TranscriptImageStore}),
     * and removed with the chat.
     *
     * @throws IllegalArgumentException when {@code id} is not a valid session id
     */
    public Path imagesFolder(String id) {
        return TranscriptImageStore.folderOf(transcriptFile(id));
    }

    /**
     * Every chat, archived ones included, most recently updated first. Never waits for a write under way: a change
     * shows as soon as it is made, before it is on disk.
     */
    public List<SessionRecord> list() {
        return view.list();
    }

    /** The chat with catalog id {@code id}. Never waits for a write under way. */
    public Optional<SessionRecord> find(String id) {
        return Optional.ofNullable(view.byId().get(id));
    }

    /**
     * The side sessions chat {@code id} started, archived ones included, most recently updated first; empty for a
     * chat with none or no chat {@code id}. Never waits for a write under way.
     */
    public List<SessionRecord> children(String id) {
        return view.children().getOrDefault(id, List.of());
    }

    /**
     * Chat {@code id}'s family: the top chat it descends from (itself, for a top-level chat) first, then everyone
     * under it, each child followed by its own children, siblings most recently updated first. Archived chats are
     * included. Empty when there is no chat {@code id}. Never waits for a write under way.
     */
    public List<SessionRecord> family(String id) {
        View v = view;
        SessionRecord r = v.byId().get(id);
        if (r == null) {
            return List.of();
        }
        if (v.children().isEmpty()) {
            return List.of(r);
        }
        SessionRecord top = r;
        for (int steps = 0; top.parentId() != null && steps <= MAX_DEPTH; steps++) {
            SessionRecord up = v.byId().get(top.parentId());
            if (up == null) {
                break;
            }
            top = up;
        }
        List<SessionRecord> out = new ArrayList<>();
        addTree(v, top, 0, out);
        return Collections.unmodifiableList(out);
    }

    private static void addTree(View v, SessionRecord r, int depth, List<SessionRecord> out) {
        out.add(r);
        if (depth < MAX_DEPTH) {
            for (SessionRecord child : v.children().getOrDefault(r.id(), List.of())) {
                addTree(v, child, depth + 1, out);
            }
        }
    }

    /**
     * Why chat {@code parentId} cannot start a side session now, or empty when it can: it is not here, it is archived,
     * or it is a side session's side session already (D6). Never waits for a write under way; {@link #add} checks
     * again.
     */
    public Optional<Refusal> refusalForChildOf(String parentId) {
        View v = view;
        SessionRecord parent = v.byId().get(parentId);
        if (parent == null) {
            return Optional.of(Refusal.PARENT_MISSING);
        }
        if (parent.archived()) {
            return Optional.of(Refusal.PARENT_ARCHIVED);
        }
        int depth = 0;
        for (SessionRecord a = parent; a.parentId() != null && depth <= MAX_DEPTH; depth++) {
            SessionRecord up = v.byId().get(a.parentId());
            if (up == null) {
                break;
            }
            a = up;
        }
        return depth >= MAX_DEPTH ? Optional.of(Refusal.TOO_DEEP) : Optional.empty();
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
     * @throws FamilyRefused when its {@link SessionRecord#parentId} breaks a rule of the catalog
     */
    public void add(SessionRecord record) {
        List<SessionRecord> snapshot;
        synchronized (this) {
            if (records.containsKey(record.id())) {
                throw new IllegalArgumentException("Session already in the catalog: " + record.id());
            }
            checkLink(record.id(), record.parentId());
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
     * @throws FamilyRefused when {@code change} gives the chat a new parent that breaks a rule of the catalog; a
     *     change that keeps its parent, or makes it top-level, is never refused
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
            if (!Objects.equals(updated.parentId(), current.parentId())) {
                checkLink(id, updated.parentId());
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

    /**
     * Removes chat {@code id} and its transcript file. Its side sessions stay, as top-level chats (D9). True when it
     * was there.
     */
    public boolean delete(String id) {
        return deleteAll(List.of(id)) > 0;
    }

    /**
     * Removes the chats {@code ids} and their transcript files, in one write. A side session whose parent goes and
     * which is not in {@code ids} itself stays, as a top-level chat (D9); its own children stay under it.
     *
     * @return how many of {@code ids} were there
     */
    public int deleteAll(Collection<String> ids) {
        List<SessionRecord> snapshot;
        Set<String> removed = new LinkedHashSet<>();
        synchronized (this) {
            Map<String, List<SessionRecord>> children = view.children();
            boolean orphans = false;
            for (String id : ids) {
                if (records.remove(id) != null) {
                    removed.add(id);
                    orphans |= children.containsKey(id);
                }
            }
            if (removed.isEmpty()) {
                return 0;
            }
            if (orphans) {
                records.replaceAll((k, r) -> {
                    String parent = r.parentId();
                    return parent != null && removed.contains(parent) ? r.withParent(null, r.startedBy()) : r;
                });
            }
            snapshot = snapshot();
            boolean saved = save();
            // Only once the index no longer lists the chat: else a restart would show it without its transcript.
            if (saved) {
                for (String id : removed) {
                    try {
                        files.deleteIfExists(transcriptFile(id));
                        files.deleteIfExists(continuityFile(id)); // its Decisions, queue and recall (H9)
                        TranscriptImageStore.deleteFolder(imagesFolder(id)); // its pictures go with it
                    } catch (IOException e) {
                        saveFailures.accept(e);
                    }
                }
            }
        }
        notifyListeners(snapshot);
        return removed.size();
    }

    /**
     * Brings in the chats of the old {@code agent-sessions.json}: all of them the first time the file is found, and
     * after that the ones an older build made or used since this build last wrote the index (a downgrade and back,
     * which "data survives releases" covers). A chat already in the catalog (by id or agent session id) is not added
     * again, so a chat deleted here does not come back unless an older build used it later. A missing or unreadable
     * old file imports nothing and is tried again next time. The old file is never changed.
     *
     * @return how many chats were added
     */
    public int importLegacy() {
        List<SessionRecord> snapshot;
        int added = 0;
        synchronized (this) {
            boolean again = legacyImported;
            Path legacy = configDir.resolve(LEGACY_FILE_NAME);
            if (again && !touchedSince(legacy, indexWrittenAt)) {
                return 0;
            }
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
                        if (again && r.updatedAt() <= indexWrittenAt) {
                            continue; // seen at the first import, or written here as the mirror
                        }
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
            if (again && added == 0) {
                return 0; // nothing new: the index is not even rewritten
            }
            legacyImported = true;
            snapshot = saveAndSnapshot();
        }
        notifyListeners(snapshot);
        return added;
    }

    /** Whether {@code file} was written after {@code millis}. A file that cannot be read is taken as touched. */
    private static boolean touchedSince(Path file, long millis) {
        try {
            return Files.getLastModifiedTime(file).toMillis() > millis;
        } catch (IOException e) {
            return Files.exists(file);
        }
    }

    /** True once the old history has been imported (and the index says so). */
    public synchronized boolean legacyImported() {
        return legacyImported;
    }

    /**
     * Refuses chat {@code id}'s link to {@code parentId} when it breaks a rule: the parent is here and not archived, it
     * does not descend from {@code id}, and {@code id}'s deepest descendant stays within {@link #MAX_DEPTH}. Under the
     * lock, where {@link #view} matches {@link #records}.
     */
    private void checkLink(String id, @Nullable String parentId) {
        if (parentId == null) {
            return;
        }
        Refusal refusal = linkRefusal(id, parentId);
        if (refusal != null) {
            throw new FamilyRefused(id, parentId, refusal);
        }
    }

    private @Nullable Refusal linkRefusal(String id, String parentId) {
        if (parentId.equals(id)) {
            return Refusal.CYCLE;
        }
        SessionRecord parent = records.get(parentId);
        if (parent == null) {
            return Refusal.PARENT_MISSING;
        }
        int parentDepth = 0;
        for (String up = parent.parentId(); up != null; parentDepth++) {
            if (up.equals(id)) {
                return Refusal.CYCLE;
            }
            SessionRecord ancestor = records.get(up);
            if (ancestor == null || parentDepth > records.size()) {
                break; // the links are whole (see dropBrokenLinks); this only stops a walk that could not end
            }
            up = ancestor.parentId();
        }
        if (parent.archived()) {
            return Refusal.PARENT_ARCHIVED;
        }
        return parentDepth + 1 + height(id, 0) > MAX_DEPTH ? Refusal.TOO_DEEP : null;
    }

    /** How many levels of side sessions are under chat {@code id}: 0 for none. */
    private int height(String id, int depth) {
        List<SessionRecord> kids = view.children().get(id);
        if (kids == null || depth > MAX_DEPTH) {
            return 0;
        }
        int most = 0;
        for (SessionRecord k : kids) {
            most = Math.max(most, 1 + height(k.id(), depth + 1));
        }
        return most;
    }

    /**
     * Makes top-level every chat whose link breaks a rule: its parent is not here, it is its own ancestor, or it is
     * more than {@link #MAX_DEPTH} levels down. Only the breaking link goes: in a cycle, one link; in a chain too
     * deep, the link of the first chat past the limit, so the chats under it keep theirs. An archived parent keeps
     * its children (it was archived after it started them). Under the lock, on {@link #records}.
     *
     * @return how many links were dropped
     */
    private int dropBrokenLinks() {
        int dropped = 0;
        for (SessionRecord r : List.copyOf(records.values())) {
            String parent = r.parentId();
            if (parent != null && (parent.equals(r.id()) || !records.containsKey(parent))) {
                records.put(r.id(), r.withParent(null, r.startedBy()));
                dropped++;
            }
        }
        // Cycles: walking up from a chat in one comes back to it; its own link goes, which opens the cycle.
        for (String id : List.copyOf(records.keySet())) {
            String first = parentOf(id);
            if (first == null) {
                continue;
            }
            Set<String> seen = new HashSet<>();
            for (String up = first; up != null; up = parentOf(up)) {
                if (up.equals(id)) {
                    SessionRecord r = Objects.requireNonNull(records.get(id));
                    records.put(id, r.withParent(null, r.startedBy()));
                    dropped++;
                    break;
                }
                if (!seen.add(up)) {
                    break; // a cycle above this chat, not through it: its own walk drops it
                }
            }
        }
        // Too deep: drop the shallowest chat past the limit, then look again, as that lifts everything under it.
        for (boolean again = true; again; ) {
            again = false;
            for (SessionRecord r : records.values()) {
                if (r.hasParent() && depthOf(r) == MAX_DEPTH + 1) {
                    records.put(r.id(), r.withParent(null, r.startedBy()));
                    dropped++;
                    again = true;
                    break;
                }
            }
        }
        return dropped;
    }

    /** How many ancestors {@code r} has in {@link #records}, whose links have no cycle. */
    private int depthOf(SessionRecord r) {
        int depth = 0;
        for (String up = r.parentId(); up != null && depth <= records.size(); up = parentOf(up)) {
            depth++;
        }
        return depth;
    }

    /** The parent of chat {@code id} in {@link #records}; null for a top-level chat or no chat {@code id}. */
    private @Nullable String parentOf(String id) {
        SessionRecord r = records.get(id);
        return r == null ? null : r.parentId();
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

    /** The list as it now is, which {@link #list} gives from now on (and the {@link View} with it). Under the lock. */
    private List<SessionRecord> snapshot() {
        List<SessionRecord> now = records.values().stream().sorted(RECENT_FIRST).toList();
        view = View.of(now);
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
            boolean written = AtomicFileWrite.writeIf(index, bytes, () -> true, files);
            if (written && !wrote) {
                wrote = true;
                retireBackup();
            }
            return written;
        } catch (IOException e) {
            saveFailures.accept(e);
            return false;
        }
    }

    /**
     * After this build's first write: moves each downgrade copy ({@code index.json.v2.bak}, {@code .v3.bak}) out of the
     * way, so that the next downgrade's older build makes a fresh copy (it copies only when none is there) instead of
     * leaving one that lacks the links and done marks made since. A copy this load restored from becomes {@code
     * .restored}, any other {@code .stale}; both stay on disk, never read again.
     */
    private void retireBackup() {
        for (int v = SCHEMA_VERSION; v >= FIRST_COPIED_SCHEMA; v--) {
            Path backup = directory.resolve(INDEX_FILE_NAME + ".v" + v + ".bak");
            if (!Files.exists(backup, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            String suffix = restoredFrom.contains(backup) ? ".restored" : ".stale";
            try {
                Files.move(
                        backup, directory.resolve(backup.getFileName() + suffix), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Could not rename " + backup + " after writing the index", e);
            }
        }
    }

    private synchronized void load() {
        if (!Files.exists(index)) {
            return;
        }
        JsonNode root;
        try {
            indexWrittenAt = Files.getLastModifiedTime(index).toMillis();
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
        boolean links = false;
        for (SessionRecord r : parsed.records()) {
            // No agent runs before the catalog is read: a chat stored as working was cut off, and one stored as
            // needing you asked something that died with its agent (ADE review round 2, S2).
            boolean cutOff = r.status() == SessionRecord.Status.WORKING || r.status() == SessionRecord.Status.NEEDS_YOU;
            records.put(r.id(), cutOff ? r.withStatus(SessionRecord.Status.IDLE) : r);
            links |= r.hasParent();
        }
        legacyImported = parsed.legacyImported();
        // An older schema: the chats come as they are (all top-level, none done); the next change writes the current
        // one. A downgrade's copies give back what the older build dropped.
        restoredFrom = parsed.schemaVersion() < SCHEMA_VERSION ? restoreFromCopies() : Set.of();
        links |= !restoredFrom.isEmpty();
        if (links) {
            int dropped = dropBrokenLinks();
            if (dropped > 0) {
                LOG.warning(() ->
                        "Made " + dropped + " side sessions top-level in " + index + ": their links broke a rule");
            }
        }
        snapshot();
        if (!restoredFrom.isEmpty()) {
            save(); // written as the current schema at once; the first write renames the copy .restored
        }
    }

    /**
     * After a downgrade: an older build kept the newer index as {@code index.json.v<n>.bak} (its {@code keepNewer}) and
     * wrote this one without what it did not know. Reads each copy, the newest schema first, and gives each chat still
     * here what it had in the copy:
     *
     * <ul>
     *   <li>its side session link ({@code parentId}, {@code startedBy} and {@code notesSeenAt}), when it has none now (a
     *       link whose parent went is dropped by {@link #dropBrokenLinks});
     *   <li>its done mark, when it has had no activity since the copy ({@code updatedAt} not newer): a turn in the older
     *       build clears it, as it would have here.
     * </ul>
     *
     * Chats the older build deleted stay deleted. An unreadable copy restores nothing.
     *
     * @return the copies that gave something back (renamed {@code .restored} once the index is written); any other
     *     copy is renamed {@code .stale} at the first write
     */
    private Set<Path> restoreFromCopies() {
        Set<Path> used = new LinkedHashSet<>();
        int links = 0;
        int done = 0;
        for (int v = SCHEMA_VERSION; v >= FIRST_COPIED_SCHEMA; v--) {
            Path backup = directory.resolve(INDEX_FILE_NAME + ".v" + v + ".bak");
            if (!Files.isRegularFile(backup)) {
                continue;
            }
            JsonNode root;
            try {
                root = mapper.readTree(Files.readAllBytes(backup));
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Not restoring from " + backup, e);
                continue;
            }
            if (root == null || !root.isObject()) {
                continue;
            }
            int before = links + done;
            for (SessionRecord kept : SessionCatalogJson.read(root).records()) {
                SessionRecord now = records.get(kept.id());
                if (now == null) {
                    continue;
                }
                if (!now.hasParent()
                        && (kept.hasParent() || kept.startedBy() != now.startedBy() || kept.notesSeenAt() > 0)) {
                    now = now.withParent(kept.parentId(), kept.startedBy()).withNotesSeenAt(kept.notesSeenAt());
                    links++;
                }
                if (kept.markedDone() && !now.markedDone() && now.updatedAt() <= kept.updatedAt()) {
                    now = now.withMarkedDone(true);
                    done++;
                }
                records.put(now.id(), now);
            }
            if (links + done > before) {
                used.add(backup);
            }
        }
        if (!used.isEmpty()) {
            int l = links;
            int d = done;
            LOG.info(() -> "Restored " + l + " side session links and " + d + " done marks after a downgrade");
        }
        return used;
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
