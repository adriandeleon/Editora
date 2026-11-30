package com.editora.vim;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Key mappings, as {@code :map} and its family define them: per mode, recursive or not, a left-hand side of keys and
 * a right-hand side of keys. {@code <leader>} is replaced by {@link #leader} when a mapping is defined, as in Vim.
 * A right-hand side may run an Editora command: {@code <Action>(edit.toggleComment)} (IdeaVim's form) or
 * {@code <Cmd>edit.toggleComment<CR>} (an ex command; an unknown name that is a command id runs it). Shared by every
 * window. Pure.
 */
public final class VimMappings {

    /**
     * The modes a mapping applies in: Vim's {@code n}, {@code x} (visual), {@code o} (operator-pending), {@code i},
     * {@code c} (the {@code :} and {@code /} command line).
     */
    public enum MapMode {
        NORMAL,
        VISUAL,
        OPERATOR,
        INSERT,
        COMMAND_LINE
    }

    /**
     * One mapping. An {@code <expr>} mapping's {@code rhs} is one element, the expression as written; its value is
     * the keys ({@link VimExpr}).
     */
    public record Mapping(List<String> lhs, List<String> rhs, boolean noremap, String source, boolean expr) {
        public Mapping(List<String> lhs, List<String> rhs, boolean noremap, String source) {
            this(lhs, rhs, noremap, source, false);
        }

        /** The command id an {@code <Action>(id)} right-hand side runs, or null. */
        public @Nullable String action() {
            if (expr) {
                return null;
            }
            String text = String.join("", rhs);
            if (text.startsWith("<Action>(") && text.endsWith(")")) {
                return text.substring("<Action>(".length(), text.length() - 1);
            }
            if (text.startsWith("<Cmd>") && text.endsWith("<CR>")) {
                String inner = text.substring("<Cmd>".length(), text.length() - "<CR>".length())
                        .strip();
                return inner.startsWith(":") ? inner.substring(1).strip() : inner;
            }
            return null;
        }
    }

    /** What the keys typed so far are, against the mappings of a mode. */
    public enum Match {
        /** No mapping starts with them. */
        NONE,
        /** A mapping starts with them, and none is exactly them yet. */
        PREFIX,
        /** One mapping is exactly them, and a longer one starts with them: wait for the next key, or a timeout. */
        AMBIGUOUS,
        /** One mapping is exactly them, and none is longer. */
        EXACT
    }

    private final Map<MapMode, Map<List<String>, Mapping>> maps = new LinkedHashMap<>();
    private String leader = "\\";

    public VimMappings() {
        for (MapMode m : MapMode.values()) {
            maps.put(m, new LinkedHashMap<>());
        }
    }

    private Map<List<String>, Mapping> table(MapMode mode) {
        return maps.computeIfAbsent(mode, m -> new LinkedHashMap<>());
    }

    public String leader() {
        return leader;
    }

    /** {@code let mapleader = …}: the key {@code <leader>} stands for in the mappings defined after it. */
    public void setLeader(String key) {
        this.leader = key.isEmpty() ? "\\" : key;
    }

    /** Defines a mapping in {@code modes}, replacing one with the same left-hand side. */
    public void map(Set<MapMode> modes, String lhs, String rhs, boolean noremap, String source) {
        map(modes, lhs, rhs, noremap, source, false);
    }

    /** As {@link #map(Set, String, String, boolean, String)}; {@code expr}: {@code rhs} is an expression. */
    public void map(Set<MapMode> modes, String lhs, String rhs, boolean noremap, String source, boolean expr) {
        List<String> left = keys(lhs);
        if (left.isEmpty()) {
            return;
        }
        Mapping m = new Mapping(left, expr ? List.of(rhs) : keys(rhs), noremap, source, expr);
        for (MapMode mode : modes) {
            table(mode).put(left, m);
        }
    }

    /** Removes the mapping of {@code lhs} in {@code modes}; false when there was none. */
    public boolean unmap(Set<MapMode> modes, String lhs) {
        List<String> left = keys(lhs);
        boolean any = false;
        for (MapMode mode : modes) {
            any |= table(mode).remove(left) != null;
        }
        return any;
    }

    /** Removes every mapping a plugin's option put in ({@code source}: {@code "easymotion"}). */
    public void removeSource(String source) {
        for (MapMode mode : MapMode.values()) {
            table(mode).values().removeIf(m -> m.source().equals(source));
        }
    }

    /** Removes every mapping in {@code modes}. */
    public void clear(Set<MapMode> modes) {
        for (MapMode mode : modes) {
            table(mode).clear();
        }
    }

    /** Removes every mapping and resets the leader, before a vimrc is read again. */
    public void reset() {
        clear(EnumSet.allOf(MapMode.class));
        leader = "\\";
    }

    /** The keys of a side of a mapping, with {@code <leader>} replaced. */
    List<String> keys(String notation) {
        List<String> out = new ArrayList<>();
        int i = 0;
        String lower = notation.toLowerCase(java.util.Locale.ROOT);
        StringBuilder rest = new StringBuilder();
        while (i < notation.length()) {
            if (lower.startsWith("<leader>", i)) {
                out.addAll(VimKeys.parse(rest.toString()));
                rest.setLength(0);
                out.addAll(VimKeys.parse(leader));
                i += "<leader>".length();
            } else {
                rest.append(notation.charAt(i));
                i++;
            }
        }
        out.addAll(VimKeys.parse(rest.toString()));
        return out;
    }

    /** How {@code typed} stands against {@code mode}'s mappings. */
    public Match match(MapMode mode, List<String> typed) {
        boolean exact = false;
        boolean longer = false;
        for (List<String> lhs : table(mode).keySet()) {
            if (lhs.size() >= typed.size() && lhs.subList(0, typed.size()).equals(typed)) {
                if (lhs.size() == typed.size()) {
                    exact = true;
                } else {
                    longer = true;
                }
            }
        }
        if (exact) {
            return longer ? Match.AMBIGUOUS : Match.EXACT;
        }
        return longer ? Match.PREFIX : Match.NONE;
    }

    /** The mapping whose left-hand side is exactly {@code typed} in {@code mode}, or null. */
    public @Nullable Mapping get(MapMode mode, List<String> typed) {
        return table(mode).get(typed);
    }

    /** Whether {@code mode} has any mapping (so typing in it need not be watched when it has none). */
    public boolean any(MapMode mode) {
        return !table(mode).isEmpty();
    }

    /** The mappings of {@code mode} that start with {@code typed} and go further: what a which-key hint lists. */
    public List<Mapping> continuations(MapMode mode, List<String> typed) {
        List<Mapping> out = new ArrayList<>();
        for (Mapping m : table(mode).values()) {
            if (m.lhs().size() > typed.size()
                    && m.lhs().subList(0, typed.size()).equals(typed)) {
                out.add(m);
            }
        }
        return out;
    }

    /** Every mapping of {@code mode}, in the order defined ({@code :map} lists them). */
    public List<Mapping> all(MapMode mode) {
        return List.copyOf(table(mode).values());
    }
}
