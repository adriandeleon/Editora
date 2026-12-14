package com.editora.agent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The user's standing instructions for every ADE session's agent (docs/ade-harness-wants.md, H2): the user's own
 * ({@value #FILE} in Editora's config folder, every project), then the project's ({@value #PROJECT_FILE} in the
 * session's folder, committed with it), and, for an agent that does not read {@code AGENTS.md} by itself, a pointer to
 * it. The Claude Code CLI gets them in its system prompt, the Editora Agent in its own, and any other agent before its
 * first prompt. Read off the FX thread. Pure but for the files read.
 */
public final class StandingInstructions {

    /** The user's file, in Editora's config folder. */
    public static final String FILE = "agent.md";

    /** The project's file, relative to the session's folder. */
    public static final String PROJECT_FILE = ".editora/agent.md";

    /** At most this many characters of each file are given. */
    public static final int MAX_CHARS = 10_000;

    /** HTML comments, which the template's explanation is written in: left out of what the agent gets. */
    private static final Pattern COMMENTS = Pattern.compile("(?s)<!--.*?-->");

    private StandingInstructions() {}

    /**
     * What {@code configDir}'s and {@code folder}'s instruction files say, for an agent working in {@code folder} (null:
     * a private folder, which has no project file), with a pointer to {@code AGENTS.md} when {@code pointAtAgentsMd}
     * and the folder has one but no {@code CLAUDE.md}; null when there is nothing to say.
     */
    public static @Nullable String read(@Nullable Path configDir, @Nullable Path folder, boolean pointAtAgentsMd) {
        String user = configDir == null ? "" : text(configDir.resolve(FILE));
        String project = folder == null ? "" : text(folder.resolve(PROJECT_FILE));
        boolean pointer = pointAtAgentsMd
                && folder != null
                && Files.isRegularFile(folder.resolve("AGENTS.md"))
                && !Files.isRegularFile(folder.resolve("CLAUDE.md"));
        return compose(user, project, pointer);
    }

    /**
     * The instructions given to the agent: {@code user}'s, {@code project}'s, then the {@code AGENTS.md} pointer, each
     * under a line saying whose they are; null when all are empty. Pure.
     */
    static @Nullable String compose(String user, String project, boolean agentsMdPointer) {
        StringBuilder sb = new StringBuilder();
        if (!user.isBlank()) {
            sb.append("The user's standing instructions for every session follow. Follow them where they apply.\n\n")
                    .append(user.strip())
                    .append('\n');
        }
        if (!project.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append("This project's instructions for agents (")
                    .append(PROJECT_FILE)
                    .append(") follow. Where they and the user's differ, the user's win.\n\n")
                    .append(project.strip())
                    .append('\n');
        }
        if (agentsMdPointer) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append("This project keeps its instructions for coding agents in AGENTS.md at its root. Read it before"
                    + " you change anything, and follow it.\n");
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    /** {@code text} without its HTML comments, cut at {@link #MAX_CHARS}, stripped. Pure. */
    static String clean(String text) {
        String t = COMMENTS.matcher(text).replaceAll("").strip();
        return t.length() <= MAX_CHARS
                ? t
                : t.substring(0, MAX_CHARS).strip() + "\n[… cut at " + MAX_CHARS + " characters]";
    }

    /** The file's text, cleaned; empty when it is missing, unreadable or not UTF-8. */
    private static String text(Path file) {
        if (!Files.isRegularFile(file)) {
            return "";
        }
        try {
            return clean(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
