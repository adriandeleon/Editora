package com.editora.collab;

import org.jspecify.annotations.Nullable;

/**
 * How an AI agent working through someone's Editora is named in a session: {@code "<agent> · <owner>"}, made by the
 * host from the name its owner was let in under, so an agent can never pass for another person (adl's decision 6,
 * 2026-12-04: agents take part as participants of their own).
 */
public final class AgentNames {

    /** Between an agent's name and its owner's. */
    public static final String SEPARATOR = " · ";

    /** The longest agent name kept (the MCP client's title, as {@code McpTools.agentName} reads it). */
    public static final int MAX = 64;

    private AgentNames() {}

    /** An agent's name cleaned for showing: no control characters, no separator, trimmed and cut; null if empty. */
    public static @Nullable String clean(@Nullable String agent) {
        if (agent == null) {
            return null;
        }
        StringBuilder b = new StringBuilder(agent.length());
        agent.codePoints()
                .filter(c -> !Character.isISOControl(c) && c != '·' && Character.getType(c) != Character.FORMAT)
                .forEach(b::appendCodePoint);
        String s = b.toString().strip();
        if (s.length() > MAX) {
            s = s.substring(0, MAX).strip();
        }
        return s.isEmpty() ? null : s;
    }

    /** The participant {@code owner}'s agent {@code agent} is shown as; {@code agent} already {@link #clean}ed. */
    public static String of(String agent, String owner) {
        return agent + SEPARATOR + owner;
    }

    /** Whether participant {@code name} is one of {@code owner}'s agents. */
    public static boolean isAgentOf(String name, String owner) {
        return name.endsWith(SEPARATOR + owner) && name.length() > SEPARATOR.length() + owner.length();
    }
}
