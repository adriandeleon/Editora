package com.editora.objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.editora.agent.AgentLimits.Tool;
import org.jspecify.annotations.Nullable;

/**
 * The tools a project's file permits (C9): the classes it lists, besides reading, which is never taken away. It only
 * narrows: two limits together permit what both do, and a tool it permits still needs the permission it always did.
 *
 * @param set whether it limits anything; false for a file that names no tools
 * @param allowed the classes it permits; empty with {@code set} for reading only
 */
public record ToolLimit(boolean set, Set<Tool> allowed) {

    /** No limit. */
    public static final ToolLimit NONE = new ToolLimit(false, Set.of());

    public ToolLimit {
        EnumSet<Tool> kept = EnumSet.noneOf(Tool.class);
        kept.addAll(allowed);
        allowed = Collections.unmodifiableSet(set ? kept : EnumSet.noneOf(Tool.class)); // in their own order
    }

    /** Only {@code tools}, besides reading. */
    public static ToolLimit to(Collection<Tool> tools) {
        return new ToolLimit(true, Set.copyOf(tools));
    }

    /** Whether a tool of class {@code tool} may be used. */
    public boolean permits(Tool tool) {
        return !set || allowed.contains(tool);
    }

    /** What both permit. */
    public ToolLimit and(ToolLimit other) {
        if (!set) {
            return other;
        }
        if (!other.set) {
            return this;
        }
        EnumSet<Tool> both = EnumSet.noneOf(Tool.class);
        both.addAll(allowed);
        both.retainAll(other.allowed);
        return new ToolLimit(true, both);
    }

    /** The classes it permits by name, in their order ({@code edit}, {@code run}); empty for reading only. */
    public List<String> keys() {
        return allowed.stream().map(Tool::key).toList();
    }

    /** The limit {@link #keys} wrote; {@code keys} null for {@link #NONE}. A name this build does not know permits nothing. */
    static ToolLimit ofKeys(@Nullable List<String> keys) {
        if (keys == null) {
            return NONE;
        }
        List<Tool> tools = new ArrayList<>();
        for (String k : keys) {
            Tool t = Tool.parse(k);
            if (t != null) {
                tools.add(t);
            }
        }
        return to(tools);
    }

    /** As the agent is told it: {@code reading only}, or {@code reading, edit, run}. */
    String words() {
        return allowed.isEmpty() ? "reading only" : "reading, " + String.join(", ", keys());
    }
}
