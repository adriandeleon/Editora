package com.editora.agent;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The tools an agent session may not use now (C9, docs/design/ade/objectives.md): what its objective's recipe stage, its
 * project's policies and its agent file leave out. A chat holds its agent session to a {@link Rule}, asked before each
 * tool call: by the Claude Code CLI's hooks, which run in every permission mode, by the Editora Agent's tools, by
 * Editora's MCP tools, and for any agent where it asks for a permission or writes a file through Editora. A rule only
 * refuses: what it lets through still needs the permission it always did. Thread-safe.
 */
public final class AgentLimits {

    private static final Logger LOG = Logger.getLogger(AgentLimits.class.getName());

    /** What a tool does, as the limits name it. Reading the project is no class: no limit takes it away. */
    public enum Tool {
        /** Changes a file. */
        EDIT,
        /** Runs a command, or calls a tool of another MCP server, which may do anything. */
        RUN,
        /** Reaches the web: fetches a page, searches, drives the chat's browser tab. */
        WEB;

        /** Its name in a project's files and in the agent's words: {@code edit}, {@code run}, {@code web}. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The class {@code key} names, or null for none. */
        public static @Nullable Tool parse(@Nullable String key) {
            for (Tool t : values()) {
                if (t.key().equals(key)) {
                    return t;
                }
            }
            return null;
        }

        /** The class of a tool of ACP kind {@code kind}; null for one no limit is about (a read, a search, a thought). */
        public static @Nullable Tool ofKind(@Nullable String kind) {
            return switch (kind == null ? "" : kind) {
                case "edit", "delete", "move" -> EDIT;
                case "execute" -> RUN;
                case "fetch" -> WEB;
                default -> null;
            };
        }
    }

    /** What one agent session is held to. Asked on any thread, before each call. */
    @FunctionalInterface
    public interface Rule {
        /**
         * Why the session may not use a tool of class {@code tool} now, as its agent is told; null when it may. {@code
         * file}: the file an edit is of, null when not known.
         */
        @Nullable
        String refusal(Tool tool, @Nullable Path file);

        /**
         * Why the session may not read {@code file} now, as its agent is told; null when it may, the default (C11: a file
         * the developer left out of its objective).
         */
        default @Nullable String readRefusal(Path file) {
            return null;
        }
    }

    /**
     * Whether any session may be held from reading a file: only then does the Claude Code CLI ask before a read (C11).
     * Set once, as objectives are switched on.
     */
    private static volatile boolean readsHeld;

    private static final Map<String, Rule> HELD = new ConcurrentHashMap<>();

    private AgentLimits() {}

    /** Holds agent session {@code sessionId} to {@code rule}, or lets it go (null). */
    public static void hold(String sessionId, @Nullable Rule rule) {
        if (sessionId.isBlank()) {
            return;
        }
        if (rule == null) {
            HELD.remove(sessionId);
        } else {
            HELD.put(sessionId, rule);
        }
    }

    /**
     * Why agent session {@code sessionId} may not use a tool of class {@code tool} (on {@code file}), or null when it
     * may. A rule that fails refuses: what could not be checked is not let through.
     */
    public static @Nullable String refusal(@Nullable String sessionId, Tool tool, @Nullable Path file) {
        Rule rule = sessionId == null ? null : HELD.get(sessionId);
        if (rule == null) {
            return null;
        }
        try {
            return rule.refusal(tool, file);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Checking an agent's limits failed; the call is refused", e);
            return "Refused: Editora could not check whether this session may do that now.";
        }
    }

    /** From now on a session may be held from reading a file ({@link Rule#readRefusal}). */
    public static void holdReads() {
        readsHeld = true;
    }

    /** Whether {@link #holdReads} was called. */
    public static boolean readsHeld() {
        return readsHeld;
    }

    /** Why agent session {@code sessionId} may not read {@code file}, or null when it may; as {@link #refusal}. */
    public static @Nullable String readRefusal(@Nullable String sessionId, @Nullable Path file) {
        Rule rule = sessionId == null || file == null ? null : HELD.get(sessionId);
        if (rule == null || file == null) {
            return null;
        }
        try {
            return rule.readRefusal(file);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Checking an agent's limits failed; the read is refused", e);
            return "Refused: Editora could not check whether this session may read that now.";
        }
    }

    /** Forgets every rule (tests). */
    static void clear() {
        HELD.clear();
        readsHeld = false;
    }
}
