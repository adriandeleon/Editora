package com.editora.objective;

import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * How a project wants one kind of agent to work (C9): an {@code .editora/agents/<name>.json}, read and checked. It adds
 * instructions to what a run of that role is told, and may permit it fewer tools. It names no agent, model or mode: those
 * cost money or widen what an agent may do, and stay the developer's. Used only once its folder is trusted and this very
 * file approved, as a {@link Recipe} is. Pure.
 *
 * @param name what the menus list it as, on one line
 * @param description what it is for; empty for none
 * @param role the role it is for; null for the lead ({@code implementer} in the file)
 * @param instructions what a run of it is told, beside its role
 * @param tools the tools it permits
 */
public record AgentProfile(
        String name, String description, Role.@Nullable Kind role, String instructions, ToolLimit tools) {

    /** The version of the file this build reads. */
    public static final int VERSION = 1;

    /** The lead's role in a file. */
    static final String LEAD = "implementer";

    /** Longest {@link #instructions}, in characters. */
    public static final int MAX_INSTRUCTIONS = 4000;

    /** The fields an agent's file has; any other refuses it. */
    static final List<String> FIELDS = List.of("version", "name", "description", "role", "instructions", "tools");

    /** A file the developer chose: its name in {@code .editora/agents/} and the fingerprint approved. */
    public record Chosen(String file, String fingerprint, AgentProfile profile) {}

    /**
     * One as an objective keeps it, for its lead or a role.
     *
     * @param file the file's name; empty for {@link #NONE}
     */
    public record Use(String file, String fingerprint, String name, String instructions, ToolLimit tools) {

        /** None. */
        public static final Use NONE = new Use("", "", "", "", ToolLimit.NONE);

        /** Whether there is one. */
        public boolean exists() {
            return !file.isEmpty();
        }

        /** {@code c} as it is kept; {@link #NONE} for null. */
        public static Use of(@Nullable Chosen c) {
            return c == null
                    ? NONE
                    : new Use(
                            c.file(),
                            c.fingerprint(),
                            c.profile().name(),
                            c.profile().instructions(),
                            c.profile().tools());
        }
    }

    /** {@code text} as an agent's file, or what is wrong with it. */
    static AgentProfile parse(String text) throws ProjectJson.Wrong {
        JsonNode root = ProjectJson.root(text);
        ProjectJson.unknown(root, FIELDS, "");
        ProjectJson.version(root, VERSION);
        String role = ProjectJson.text(root, "role", "role", 40, true).toLowerCase(Locale.ROOT);
        Role.Kind kind = Role.Kind.parse(role);
        if (kind == null && !role.equals(LEAD)) {
            throw new ProjectJson.Wrong("role", role);
        }
        return new AgentProfile(
                ProjectJson.line(root, "name", "name", Recipe.MAX_NAME, true),
                ProjectJson.text(root, "description", "description", Recipe.MAX_DESCRIPTION, false),
                kind,
                ProjectJson.text(root, "instructions", "instructions", MAX_INSTRUCTIONS, true),
                ProjectJson.tools(root, "tools"));
    }
}
