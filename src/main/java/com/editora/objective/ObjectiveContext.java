package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The files the developer pinned for an objective's runs, and those left out (C11, docs/design/ade/objectives.md). Each
 * run is told of them with its brief, so again after a compaction, and once with its next prompt when they change. A
 * pinned file is one to work from; one left out is not to be read, and Editora refuses its agents' file tools a read of
 * it. Neither takes anything out of a context that holds it already.
 *
 * @param pinned the pinned files, by path under the project's folder with {@code /}, at most {@link #MAX_PINNED}
 * @param leftOut the files left out, and the folders, whose path ends in {@code /}, at most {@link #MAX_LEFT_OUT}
 * @param untold the runs not told of the last change yet
 */
public record ObjectiveContext(List<String> pinned, List<String> leftOut, List<String> untold) {

    /** Nothing pinned, nothing left out. */
    public static final ObjectiveContext NONE = new ObjectiveContext(List.of(), List.of(), List.of());

    public static final int MAX_PINNED = 20;
    public static final int MAX_LEFT_OUT = 50;

    /** Longest path kept, in characters. */
    static final int MAX_PATH = 400;

    /** What a file is to the objective. */
    public enum Mark {
        PINNED,
        LEFT_OUT,
        /** Neither. */
        NONE
    }

    /**
     * The files agents take their rules from, by name at any depth: an objective leaves none of them out, as it lifts
     * none of the project's rules.
     */
    private static final Set<String> RULES = Set.of(
            "agents.md",
            "agents.override.md",
            "claude.md",
            "claude.local.md",
            "gemini.md",
            ".cursorrules",
            "copilot-instructions.md");

    public ObjectiveContext {
        pinned = List.copyOf(pinned);
        leftOut = List.copyOf(leftOut);
        untold = List.copyOf(untold);
    }

    /** Whether any file is pinned or left out. */
    public boolean any() {
        return !pinned.isEmpty() || !leftOut.isEmpty();
    }

    /**
     * {@code path} as it is kept: under the project's folder, with {@code /} and no {@code .} in it; null for one that is
     * empty, too long, absolute, leads out of the folder or is no path on one line.
     */
    public static @Nullable String normal(@Nullable String path) {
        if (path == null) {
            return null;
        }
        String p = path.strip().replace('\\', '/');
        if (p.isEmpty()
                || p.length() > MAX_PATH
                || p.startsWith("/")
                || p.matches("[A-Za-z]:.*")
                || p.chars().anyMatch(Character::isISOControl)) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String part : p.split("/")) {
            if (part.equals("..")) {
                return null;
            }
            if (!part.isEmpty() && !part.equals(".")) {
                parts.add(part);
            }
        }
        return parts.isEmpty() ? null : String.join("/", parts) + (p.endsWith("/") ? "/" : "");
    }

    /**
     * Whether {@code path}, a file or a folder, holds rules its agents work by: an instructions file, or anything in
     * {@code .editora} or {@code .claude}. It is not left out.
     */
    public static boolean rules(String path) {
        String p = path.toLowerCase(java.util.Locale.ROOT);
        String bare = p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
        return RULES.contains(bare.substring(bare.lastIndexOf('/') + 1))
                || List.of(".editora", ".claude").stream()
                        .anyMatch(d -> bare.equals(d) || bare.startsWith(d + "/") || bare.contains("/" + d + "/"));
    }

    /** What {@code path} is: a file in a folder left out is left out too, unless it is pinned or holds rules. */
    public Mark markOf(String path) {
        if (pinned.contains(path)) {
            return Mark.PINNED;
        }
        return !rules(path) && leftBy(path) != null ? Mark.LEFT_OUT : Mark.NONE;
    }

    /** The entry that leaves {@code path} out: itself, or a folder it is in; null for none. */
    public @Nullable String leftBy(String path) {
        return leftOut.stream()
                .filter(l -> l.equals(path) || l.endsWith("/") && path.startsWith(l))
                .findFirst()
                .orElse(null);
    }

    /**
     * It with {@code path} (as {@link #normal} gives it) marked {@code mark}, every one of {@code runs} to be told;
     * itself when nothing changes. Why it cannot be, as a reason {@link ObjectiveTransitions.Refused} gives, from
     * {@link #refusal}.
     */
    ObjectiveContext with(String path, Mark mark, List<String> runs) {
        List<String> pins = new ArrayList<>(pinned);
        List<String> left = new ArrayList<>(leftOut);
        pins.remove(path);
        left.remove(path);
        switch (mark) {
            case PINNED -> pins.add(path);
            case LEFT_OUT -> left.add(path);
            case NONE -> {}
        }
        return Set.copyOf(pins).equals(Set.copyOf(pinned)) && Set.copyOf(left).equals(Set.copyOf(leftOut))
                ? this
                : new ObjectiveContext(pins, left, runs);
    }

    /**
     * Why {@code path} cannot be marked {@code mark}: {@code contextPath} (no path of a file in the project), {@code
     * contextRules} (it holds its agents' rules), {@code contextFolder} (a folder is not pinned), {@code contextFull};
     * null when it can.
     */
    public @Nullable String refusal(@Nullable String path, Mark mark) {
        Objects.requireNonNull(mark, "mark");
        if (path == null) {
            return "contextPath";
        }
        return switch (mark) {
            case NONE -> null;
            case PINNED ->
                path.endsWith("/")
                        ? "contextFolder"
                        : pinned.size() >= MAX_PINNED && !pinned.contains(path) ? "contextFull" : null;
            case LEFT_OUT ->
                rules(path)
                        ? "contextRules"
                        : leftOut.size() >= MAX_LEFT_OUT && !leftOut.contains(path) ? "contextFull" : null;
        };
    }

    ObjectiveContext told(String runId) {
        return untold.contains(runId)
                ? new ObjectiveContext(
                        pinned,
                        leftOut,
                        untold.stream().filter(r -> !r.equals(runId)).toList())
                : this;
    }
}
