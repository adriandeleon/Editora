package com.editora.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import com.editora.config.migration.ConfigLoadProblem;
import com.editora.config.migration.ConfigMigrations;
import com.editora.config.migration.ConfigSchema;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/**
 * Persistent history of past AI Agent chat sessions in {@code <configDir>/agent-sessions.json}, so the
 * user can resume a conversation after starting a new one. Most-recently-used first, deduplicated by
 * {@code sessionId}, capped at {@link #MAX_ENTRIES}. Mirrors {@link SearchHistory}; the backing
 * {@link ObservableList} lets the resume picker update automatically. Stored as a versioned object
 * {@code { "schemaVersion": 2, "sessions": [ … ] }}. The app holds <b>one</b> instance, in
 * {@link SharedConfig#agentSessions()}, shared by every window.
 *
 * <p>An entry's {@code label} and {@code agentId} (derived from the session's first user prompt / the
 * active client at creation) are set once and never overwritten on later prompts, but its {@code updatedAt}
 * and list position bump on every prompt in that session (move-to-top-on-use, mirroring {@link RecentFiles}).
 */
public class AgentSessionHistory {

    /** A remembered chat session: its ACP id, the cwd it was created in (needed to resume), a one-line
     *  title from its first prompt, the epoch-seconds of its most recent prompt (ordering + display), and
     *  the agent client id that created it (which binary resume must relaunch — set once, like {@code label}). */
    public record Entry(String sessionId, String cwd, String label, long updatedAt, String agentId) {}

    /**
     * Whole conversations, not lightweight strings — a shorter cap than RecentFiles/SearchHistory, but room for a
     * few projects' worth in the AI Agent's Chats list (it shows the current project's).
     */
    public static final int MAX_ENTRIES = 40;

    public static final int SCHEMA_VERSION = 2;

    static final String FILE_NAME = "agent-sessions.json";

    /** Serialized form of {@code agent-sessions.json}: a version stamp plus the session entries. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class Stored {
        public int schemaVersion = SCHEMA_VERSION;
        public List<Entry> sessions = new ArrayList<>();
    }

    private final Path file;
    private final ConfigWriter.Sink sink;
    private final ObservableList<Entry> sessions = FXCollections.observableArrayList();
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    /** A standalone history that writes on the calling thread (tests, tools). The app uses {@link SharedConfig}. */
    public AgentSessionHistory(Path configDir) {
        this(configDir, ConfigWriter.DIRECT, problem -> {});
    }

    AgentSessionHistory(Path configDir, ConfigWriter.Sink sink, Consumer<ConfigLoadProblem> problems) {
        this.file = configDir.resolve(FILE_NAME);
        this.sink = sink;
        load(problems);
    }

    public ObservableList<Entry> getList() {
        return sessions;
    }

    /**
     * Records a prompt in {@code sessionId}: moves that session to the top and stamps {@code updatedAt}.
     * A brand-new session is inserted with {@code candidateLabel} as its title; an existing session keeps
     * its original title ({@code candidateLabel} is ignored) but refreshes its cwd/timestamp/position.
     * Trims to {@link #MAX_ENTRIES} and persists. No-ops on a null/blank {@code sessionId}.
     *
     * <p><b>FX-thread only</b> — mutates the backing {@link ObservableList}, same rule as
     * {@link RecentFiles#add}/{@link SearchHistory#add}.
     */
    public void remember(String sessionId, String cwd, String candidateLabel, long updatedAt, String agentId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        String existingLabel = null;
        String existingAgentId = null;
        for (Entry e : sessions) {
            if (sessionId.equals(e.sessionId())) {
                existingLabel = e.label();
                existingAgentId = e.agentId();
                break;
            }
        }
        sessions.removeIf(e -> sessionId.equals(e.sessionId()));
        String label = existingLabel != null ? existingLabel : candidateLabel;
        String resolvedAgentId = existingAgentId != null ? existingAgentId : agentId;
        sessions.add(0, new Entry(sessionId, cwd, label, updatedAt, resolvedAgentId));
        while (sessions.size() > MAX_ENTRIES) {
            sessions.remove(sessions.size() - 1);
        }
        save();
    }

    /** Gives chat {@code sessionId} the title {@code label} (stripped; a blank one is ignored). Its place stays. */
    public void rename(String sessionId, String label) {
        String value = label == null ? "" : label.strip();
        if (value.isEmpty()) {
            return;
        }
        for (int i = 0; i < sessions.size(); i++) {
            Entry e = sessions.get(i);
            if (e.sessionId().equals(sessionId) && !e.label().equals(value)) {
                sessions.set(i, new Entry(e.sessionId(), e.cwd(), value, e.updatedAt(), e.agentId()));
                save();
                return;
            }
        }
    }

    /** Forgets chat {@code sessionId}; true when it was there. */
    public boolean remove(String sessionId) {
        boolean removed = sessions.removeIf(e -> e.sessionId().equals(sessionId));
        if (removed) {
            save();
        }
        return removed;
    }

    public void clear() {
        if (!sessions.isEmpty()) {
            sessions.clear();
            save();
        }
    }

    private void load(Consumer<ConfigLoadProblem> problems) {
        Stored stored =
                ConfigMigrations.readVersioned(file, mapper, new Stored(), ConfigSchema.AGENT_SESSIONS, problems);
        sessions.setAll(stored.sessions.stream()
                .filter(e ->
                        e != null && e.sessionId() != null && !e.sessionId().isBlank())
                .limit(MAX_ENTRIES)
                .toList());
        Stored baseline = snapshot();
        sink.loaded(file, () -> mapper.writeValueAsBytes(baseline));
    }

    private void save() {
        Stored snapshot = snapshot();
        sink.write(file, () -> mapper.writeValueAsBytes(snapshot));
    }

    private Stored snapshot() {
        Stored snapshot = new Stored();
        snapshot.sessions = List.copyOf(sessions);
        return snapshot;
    }
}
