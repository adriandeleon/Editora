package com.editora.objective;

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
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.io.AtomicFileWrite;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.jspecify.annotations.Nullable;

/**
 * Every objective, kept in {@code <config dir>/objectives/}: the index ({@code index.json}, rewritten whole and
 * atomically on each change), one event log per objective ({@code <id>.events.jsonl}, appended), and the end of its
 * checks' output ({@code <id>.output/}, {@link ObjectiveOutputs}), and its roles' reports ({@code <id>.artifacts/}, C8). The index is what an objective is; the log is how it
 * got there.
 *
 * <p>It follows the session catalog's rules (docs/ade-sessions.md): reads never wait for a write (a snapshot set
 * under the lock), an index that cannot be read is moved aside and never written over, and an index from a newer
 * build is copied to {@code index.json.v<n>.bak} before this build writes it without the newer fields. Every change
 * goes through {@link ObjectiveTransitions}. Thread-safe; writes block, so callers run them off the FX thread
 * ({@link ObjectiveStores#run}). Listeners are told on the writing thread.
 */
public final class ObjectiveStore {

    /** The index's shape; one more for each change a downgrade could lose. */
    public static final int SCHEMA_VERSION = 17;

    public static final String DIRECTORY_NAME = "objectives";
    static final String INDEX_FILE_NAME = "index.json";

    /** Told every objective, most recently changed first, after each change. */
    @FunctionalInterface
    public interface Listener {
        void objectivesChanged(List<Objective> objectives);
    }

    /** Most recently changed first, then by id. */
    public static final Comparator<Objective> RECENT_FIRST =
            Comparator.comparingLong(Objective::updatedAt).reversed().thenComparing(Objective::id);

    private static final Logger LOG = Logger.getLogger(ObjectiveStore.class.getName());

    private final Path directory;
    private final Path index;
    private final AtomicFileWrite.FileOperations files;
    private final Consumer<IOException> saveFailures;
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    /** By id, in the order they were made. Guarded by {@code this}. */
    private final Map<String, Objective> objectives = new LinkedHashMap<>();

    /** {@link #objectives}, newest first, as readers see it without the lock. */
    private volatile List<Objective> view = List.of();

    /** True when the index could be neither read nor set aside: then it is never written over. */
    private boolean readOnly;

    /** The store in {@code configDir}, read now; save failures are logged. */
    public ObjectiveStore(Path configDir) {
        this(configDir, AtomicFileWrite.systemFileOperations(), e -> LOG.log(Level.WARNING, e.getMessage(), e));
    }

    ObjectiveStore(Path configDir, AtomicFileWrite.FileOperations files, Consumer<IOException> saveFailures) {
        this.directory = configDir.resolve(DIRECTORY_NAME);
        this.index = directory.resolve(INDEX_FILE_NAME);
        this.files = files;
        this.saveFailures = saveFailures;
        load();
    }

    /** {@code <configDir>/objectives}. */
    public Path directory() {
        return directory;
    }

    /** Objective {@code id}'s event log. */
    public Path eventLog(String id) {
        return directory.resolve(id + ".events.jsonl");
    }

    /** Every objective, most recently changed first. */
    public List<Objective> list() {
        return view;
    }

    /** Objective {@code id}. */
    public Optional<Objective> find(String id) {
        for (Objective o : view) {
            if (o.id().equals(id)) {
                return Optional.of(o);
            }
        }
        return Optional.empty();
    }

    /** The objective that chat {@code runId} works on and that has not ended, if there is one. */
    public Optional<Objective> openFor(String runId) {
        for (Objective o : view) {
            if (!o.state().terminal() && o.runIds().contains(runId)) {
                return Optional.of(o);
            }
        }
        return Optional.empty();
    }

    /** Tells {@code listener} of each change until the returned action is run. */
    public Runnable observe(Listener listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * Makes an objective on chat {@code runId} (docs/design/ade/gap-analysis.md §8).
     *
     * @throws IllegalArgumentException when the outcome is blank
     * @throws IllegalStateException when the chat already works on an objective that has not ended
     */
    public Objective create(String projectFolder, String outcome, List<String> criteria, String runId, long now) {
        return create(null, projectFolder, ObjectiveSpec.of(outcome, criteria), runId, now);
    }

    /**
     * Makes objective {@code id} (null: a new id) as {@code spec} asks, on chat {@code runId}: the composer names it
     * before the chat's first prompt, so that prompt carries its brief.
     *
     * @throws IllegalArgumentException when the outcome is blank
     * @throws IllegalStateException when the chat already works on an objective that has not ended, or {@code id} is
     *     taken
     */
    public Objective create(@Nullable String id, String projectFolder, ObjectiveSpec spec, String runId, long now) {
        List<Objective> snapshot;
        ObjectiveTransitions.Changed made;
        synchronized (this) {
            if (openFor(runId).isPresent()) {
                throw new IllegalStateException("Chat " + runId + " already works on an objective");
            }
            if (id != null && objectives.containsKey(id)) {
                throw new IllegalStateException("Objective " + id + " exists");
            }
            String given = id;
            if (given == null) {
                do {
                    given = Objective.newId(now);
                } while (objectives.containsKey(given));
            }
            made = ObjectiveTransitions.create(given, projectFolder, spec, runId, now);
            objectives.put(given, made.objective());
            snapshot = saveAndSnapshot(made);
        }
        notifyListeners(snapshot);
        return made.objective();
    }

    /**
     * Makes objective {@code id}, a fork on chat {@code runId} of objective {@code sourceId} at {@code point} of its
     * timeline (C10), and logs it in both.
     *
     * @throws IllegalStateException when there is no such objective, the chat already works on one that has not ended,
     *     or {@code id} is taken
     */
    public Objective fork(String id, String sourceId, String runId, Timeline.Point point, long now) {
        List<Objective> snapshot;
        ObjectiveTransitions.Changed made;
        synchronized (this) {
            Objective source = objectives.get(sourceId);
            if (source == null) {
                throw new IllegalStateException("No objective " + sourceId);
            }
            if (openFor(runId).isPresent()) {
                throw new IllegalStateException("Chat " + runId + " already works on an objective");
            }
            if (objectives.containsKey(id)) {
                throw new IllegalStateException("Objective " + id + " exists");
            }
            made = ObjectiveTransitions.fork(source, id, runId, point, now);
            objectives.put(id, made.objective());
            snapshot = saveAndSnapshot(made);
        }
        notifyListeners(snapshot);
        apply(sourceId, new ObjectiveCommand.Forked(point.id(), id), now);
        return made.objective();
    }

    /**
     * Makes draft {@code id} (null: a new id) as {@code spec} asks (C2): no run until it is started.
     *
     * @throws IllegalArgumentException when the outcome is blank
     * @throws IllegalStateException when {@code id} is taken
     */
    public Objective createDraft(@Nullable String id, String projectFolder, ObjectiveSpec spec, long now) {
        List<Objective> snapshot;
        ObjectiveTransitions.Changed made;
        synchronized (this) {
            if (id != null && objectives.containsKey(id)) {
                throw new IllegalStateException("Objective " + id + " exists");
            }
            String given = id;
            if (given == null) {
                do {
                    given = Objective.newId(now);
                } while (objectives.containsKey(given));
            }
            made = ObjectiveTransitions.createDraft(given, projectFolder, spec, now);
            objectives.put(given, made.objective());
            snapshot = saveAndSnapshot(made);
        }
        notifyListeners(snapshot);
        return made.objective();
    }

    /**
     * Applies {@code command} to objective {@code id} at {@code now}, and writes the index and logs the events when it
     * changed anything.
     *
     * @return what it did; {@link ObjectiveTransitions.Refused} with reason {@code unknown} for no such objective
     */
    public ObjectiveTransitions.Result apply(String id, ObjectiveCommand command, long now) {
        List<Objective> snapshot;
        ObjectiveTransitions.Result result;
        synchronized (this) {
            Objective current = objectives.get(id);
            if (current == null) {
                return new ObjectiveTransitions.Refused("unknown");
            }
            result = ObjectiveTransitions.apply(current, command, now);
            if (!(result instanceof ObjectiveTransitions.Changed changed)) {
                return result;
            }
            objectives.put(id, changed.objective());
            snapshot = saveAndSnapshot(changed);
            if (command instanceof ObjectiveCommand.RecordEvidence recorded && !readOnly) {
                keepOutput(changed.objective(), recorded.output());
            }
            if (command instanceof ObjectiveCommand.KeepReport report && !readOnly) {
                keepArtifact(changed.objective(), report.text());
            }
        }
        notifyListeners(snapshot);
        return result;
    }

    /** Objective {@code id}'s events, oldest first; empty when it has none. Reads the log: off the FX thread. */
    public List<ObjectiveEvent> events(String id) throws IOException {
        return ObjectiveEventLog.read(eventLog(id));
    }

    /**
     * The end of the output of objective {@code id}'s evidence {@code evidenceId} (C4), as it was given: redacted and
     * bounded; empty when none is kept. Reads a file: off the FX thread.
     */
    public String output(String id, String evidenceId) throws IOException {
        return ObjectiveOutputs.read(outputs(id), evidenceId);
    }

    private Path outputs(String id) {
        return directory.resolve(id + ".output");
    }

    /** The text of objective {@code id}'s artifact {@code artifactId} (C8); empty when none is kept. Reads a file. */
    public String artifact(String id, String artifactId) throws IOException {
        return ObjectiveOutputs.read(artifacts(id), artifactId);
    }

    private Path artifacts(String id) {
        return directory.resolve(id + ".artifacts");
    }

    /** Under the lock: keeps {@code text} as {@code o}'s newest artifact, and no text of an artifact gone (C8). */
    private void keepArtifact(Objective o, String text) {
        try {
            ObjectiveOutputs.writeWhole(
                    artifacts(o.id()),
                    o.artifacts().getLast().id(),
                    text.length() <= Artifact.MAX_CHARS ? text : text.substring(0, Artifact.MAX_CHARS) + "\n…");
            ObjectiveOutputs.keepOnly(
                    artifacts(o.id()), o.artifacts().stream().map(Artifact::id).toList());
        } catch (IOException e) {
            saveFailures.accept(e);
        }
    }

    /** Under the lock: keeps {@code text} as {@code o}'s newest evidence's output, and no output of evidence gone. */
    private void keepOutput(Objective o, String text) {
        try {
            List<String> kept = new ArrayList<>();
            for (Evidence e : o.evidence()) {
                if (e.output()) {
                    kept.add(e.id());
                }
            }
            Evidence newest = o.evidence().getLast();
            if (newest.output()) {
                ObjectiveOutputs.write(outputs(o.id()), newest.id(), text);
            }
            ObjectiveOutputs.keepOnly(outputs(o.id()), kept);
        } catch (IOException e) {
            saveFailures.accept(e);
        }
    }

    /** Under the lock: writes the index, then logs {@code changed}'s events, then takes the new snapshot. */
    private List<Objective> saveAndSnapshot(ObjectiveTransitions.Changed changed) {
        if (save()) {
            try {
                ObjectiveEventLog.append(eventLog(changed.objective().id()), changed.events());
            } catch (IOException e) {
                saveFailures.accept(e);
            }
        }
        return snapshot();
    }

    private List<Objective> snapshot() {
        List<Objective> now = objectives.values().stream().sorted(RECENT_FIRST).toList();
        view = now;
        return now;
    }

    private void notifyListeners(List<Objective> snapshot) {
        for (Listener l : listeners) {
            try {
                l.objectivesChanged(snapshot);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "An objective listener failed", e);
            }
        }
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
                    ObjectiveStoreJson.write(SCHEMA_VERSION, new ArrayList<>(objectives.values())));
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
            setAside("not an objective index");
            return;
        }
        ObjectiveStoreJson.Parsed parsed = ObjectiveStoreJson.read(root);
        if (parsed.schemaVersion() > SCHEMA_VERSION) {
            keepNewer(parsed.schemaVersion());
        }
        if (parsed.skipped() > 0) {
            LOG.warning(() -> "Skipped " + parsed.skipped() + " unreadable objectives in " + index);
        }
        for (Objective o : parsed.objectives()) {
            objectives.putIfAbsent(o.id(), o);
        }
        snapshot();
    }

    /** Moves an unreadable index aside so the next write cannot destroy it; never writes over it if that fails. */
    private void setAside(String reason) {
        Path aside = directory.resolve(INDEX_FILE_NAME + ".corrupt-" + System.currentTimeMillis());
        try {
            Files.move(index, aside);
            LOG.warning(() -> "Objective index " + reason + "; moved to " + aside.getFileName() + ", starting empty");
        } catch (IOException e) {
            readOnly = true;
            LOG.log(Level.WARNING, "Objective index " + reason + ", and it could not be set aside; not writing it", e);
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
            LOG.log(Level.WARNING, "Objective index from a newer build could not be backed up; not writing it", e);
        }
    }
}
