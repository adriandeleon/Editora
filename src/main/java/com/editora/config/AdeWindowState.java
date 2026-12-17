package com.editora.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * The ADE window's own state, kept in {@code ade-state.json} beside the IDE's session files (docs/ade-launch.md):
 * where the window was and how big, the widths of its sessions sidebar and side pane, its split view, and which of the
 * sidebar's headings are folded. Read when the ADE window
 * opens (never at an IDE-only launch), written when it closes and at a quit. Schema-versioned through
 * {@link com.editora.config.migration.ConfigSchema#ADE_STATE}; {@link #sanitize} clamps a hand-edited file into
 * values the window can use (SET-09, SET-11, Pauta 6.2.0).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class AdeWindowState {

    public static final int SCHEMA_VERSION = 7;

    /** The window's size when nothing was saved, and the bounds a saved size is clamped to. */
    public static final double DEFAULT_WIDTH = 1280;

    public static final double DEFAULT_HEIGHT = 800;
    public static final double MIN_WIDTH = 640;
    public static final double MIN_HEIGHT = 400;
    public static final double MAX_SIZE = 20_000;

    /** The sessions sidebar's width (ade-ui-design.md: 260 px), and its bounds. */
    public static final double DEFAULT_SIDEBAR_WIDTH = 260;

    public static final double MIN_SIDEBAR_WIDTH = 160;
    public static final double MAX_SIDEBAR_WIDTH = 520;

    /** The side pane's width (ade-ui-design.md: 420–560 px), and its bounds. */
    public static final double DEFAULT_PANE_WIDTH = 480;

    public static final double MIN_PANE_WIDTH = 280;
    public static final double MAX_PANE_WIDTH = 900;

    /**
     * The side panes, in stripe order, which is also their {@code Ctrl+Alt+1…9} order, the tenth (Debug, docs/ade-debugger.md §2e) with no digit (ade-ui-design.md; ADE UI/UX
     * review 2026-12-11, W20; History, docs/ade-history.md); {@link #pane} is one of them. An older build reads a pane
     * it does not know as the first.
     */
    public static final List<String> PANES = List.of(
            "diff", "plan", "terminal", "files", "runTest", "problems", "pr", "preview", "history", "git", "debug");

    /**
     * The Tasks pane, merged into the Plan pane (ADE UI/UX review 2026-12-11, W19): a saved {@link #pane} naming it
     * shows the Plan pane.
     */
    public static final String OLD_TASKS_PANE = "tasks";

    /**
     * Below this window width (unzoomed px) the side pane lies over the transcript from the right instead of taking
     * its room; at or above it, it docks beside the transcript (P7 of docs/ade-redesign-proposals-2026-12-12.md).
     */
    public static final double OVERLAY_BELOW = 1100;

    /** The most sessions whose side pane is remembered ({@link #sessionPanes}); past it the oldest are dropped. */
    public static final int MAX_SESSION_PANES = 500;

    /**
     * One session's side pane as it was left (P7): which pane, whether it was open, and its width. Unknown fields are
     * ignored, so a later build may add to it.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SessionPane {
        /** The pane: one of {@link #PANES}. */
        public String pane = PANES.get(0);

        /** Whether the pane was open when the session was left. */
        public boolean open;

        /** The pane's width, unzoomed. */
        public double width = DEFAULT_PANE_WIDTH;

        public SessionPane() {}

        public SessionPane(String pane, boolean open, double width) {
            this.pane = pane;
            this.open = open;
            this.width = width;
        }
    }

    /** Where the split view's divider sits, as a share of the middle column (docs/ade-sessions.md), and its bounds. */
    public static final double DEFAULT_SPLIT_DIVIDER = 0.5;

    public static final double MIN_SPLIT_DIVIDER = 0.15;

    /**
     * The narrowest a side of the open split view gets, so its transcript, header and composer's row (agent, model and
     * mode chips, Send) fit; the side pane, then the sidebar, narrows to make room, and the side pane hides when that
     * is not enough (M6 smoke S2). 320 squeezed the composers at the default window size: the chips read "Mod…" and
     * Send "…" (ADE review 2026-12-10, U3).
     */
    public static final double MIN_SPLIT_SIDE_WIDTH = 400;

    public static final double MAX_SPLIT_DIVIDER = 0.85;

    public int schemaVersion = SCHEMA_VERSION;

    /** The window's top-left corner; {@code null} until it has been placed (the window is then centred). */
    public @Nullable Double x;

    public @Nullable Double y;
    public double width = DEFAULT_WIDTH;
    public double height = DEFAULT_HEIGHT;
    public boolean maximized;

    public double sidebarWidth = DEFAULT_SIDEBAR_WIDTH;
    public boolean sidebarVisible = true;
    public double paneWidth = DEFAULT_PANE_WIDTH;
    /**
     * Whether the side pane column showed when the window was saved: the shown session's, kept for an older build.
     * The window opens with the column closed and each session shows its own pane ({@link #sessionPanes}); the pane
     * never opens by itself (P7, decision D3 of docs/ade-redesign-proposals-2026-12-12.md).
     */
    public boolean paneVisible;
    /** Whether the status bar, and its echo area, shows (WIN-01: on by default, the user may hide it). */
    public boolean statusBarVisible = true;
    /** The side pane last shown: one of {@link #PANES}; the one a pane key or the stripe opens first. */
    public String pane = PANES.get(0);

    /** Whether the middle column shows two chats side by side. */
    public boolean split;
    /** The split's divider, a share of the middle column. */
    public double splitDivider = DEFAULT_SPLIT_DIVIDER;
    /**
     * The chats the split's left and right sides show, by catalog record id; {@code ""} for an empty side. With the
     * split closed, the first is the chat the window shows (Pauta WIN-08).
     */
    public List<String> splitChats = List.of("", "");
    /** The side the sidebar fills: 0 left, 1 right. */
    public int splitFocus;

    /** The most folded headings kept; past it the oldest are dropped (a hand-edited file stays small). */
    public static final int MAX_COLLAPSED_GROUPS = 500;

    /**
     * The sidebar's folded headings, by key: {@code p:<project id>}, {@code f:<folder>}, {@code none} for No project
     * (docs/ade-projects.md, section 1). A project removed since is kept, harmlessly, until the list is cut.
     */
    public List<String> collapsedGroups = List.of();
    /** Whether the sidebar's All projects heading is open; it starts folded (decision 1). */
    public boolean allProjectsOpen;

    /**
     * Whether the sidebar's Hide done switch is on: sessions marked done leave the list (G11). Optional, with no schema
     * bump: an older build ignores it, and a file without it reads as off.
     */
    public boolean hideDoneSessions;

    /**
     * Each session's side pane as it was left, by catalog record id, oldest first (P7 of
     * docs/ade-redesign-proposals-2026-12-12.md): switching to a session shows its pane, open or closed, at its width;
     * a session not in it starts with the pane closed. Schema 6, additive: an older build ignores it, and a file without
     * it ({@code null} as read) seeds the chat it kept from {@link #pane}, {@link #paneVisible} and
     * {@link #paneWidth} in {@link #sanitize}, so the pane an older build left open stays open.
     */
    public @Nullable Map<String, SessionPane> sessionPanes;

    /**
     * The rail's buttons, top to bottom: every one of {@link #PANES}, each once (docs/ade-side-panes.md, "Moving and
     * hiding"). The user reorders them by dragging; {@link #sanitize} drops an unknown pane and puts a missing one at
     * its default place. Schema 7, additive.
     */
    public List<String> railOrder = PANES;

    /** The panes whose rail button the user hid; each still opens by its key, the menu and the palette. Schema 7. */
    public List<String> railHidden = List.of();

    /** Whether the rail of pane buttons shows. Schema 7. */
    public boolean railVisible = true;

    /**
     * Whether the side pane column and its rail are at the window's left edge, the sessions sidebar then at its right.
     * Schema 7.
     */
    public boolean panesLeft;

    /**
     * Brings every value into the range the window can use: a size or width outside its bounds is clamped, a
     * position that is not a finite number is dropped (the window is centred), the merged Tasks pane is the Plan pane,
     * an unknown pane is the first. Called after every read.
     */
    public AdeWindowState sanitize() {
        schemaVersion = SCHEMA_VERSION;
        x = finiteOrNull(x);
        y = finiteOrNull(y);
        if (x == null || y == null) {
            x = null;
            y = null;
        }
        width = clamp(width, MIN_WIDTH, MAX_SIZE, DEFAULT_WIDTH);
        height = clamp(height, MIN_HEIGHT, MAX_SIZE, DEFAULT_HEIGHT);
        sidebarWidth = clamp(sidebarWidth, MIN_SIDEBAR_WIDTH, MAX_SIDEBAR_WIDTH, DEFAULT_SIDEBAR_WIDTH);
        paneWidth = clamp(paneWidth, MIN_PANE_WIDTH, MAX_PANE_WIDTH, DEFAULT_PANE_WIDTH);
        if (OLD_TASKS_PANE.equals(pane)) {
            pane = "plan"; // its task lists are the Plan pane's now (W19)
        } else if (pane == null || !PANES.contains(pane)) {
            pane = PANES.get(0);
        }
        splitDivider = clamp(splitDivider, MIN_SPLIT_DIVIDER, MAX_SPLIT_DIVIDER, DEFAULT_SPLIT_DIVIDER);
        splitChats = sides(splitChats);
        splitFocus = splitFocus == 1 ? 1 : 0;
        collapsedGroups = keys(collapsedGroups);
        sessionPanes = sessionPanes(sessionPanes);
        railOrder = railOrder(railOrder);
        railHidden = railHidden(railHidden);
        return this;
    }

    /**
     * Every pane once, in {@code read}'s order: an unknown or repeated one dropped, the merged Tasks pane read as Plan,
     * and a pane {@code read} lacks (one a later build added, or a hand-edited file) put back after the pane before it in
     * {@link #PANES}, so a new pane lands where it would be by default.
     */
    public static List<String> railOrder(@Nullable List<String> read) {
        List<String> out = new ArrayList<>();
        if (read != null) {
            for (String pane : read) {
                String name = OLD_TASKS_PANE.equals(pane) ? "plan" : pane;
                if (name != null && PANES.contains(name) && !out.contains(name)) {
                    out.add(name);
                }
            }
        }
        for (int i = 0; i < PANES.size(); i++) {
            String pane = PANES.get(i);
            if (!out.contains(pane)) {
                out.add(i == 0 ? 0 : out.indexOf(PANES.get(i - 1)) + 1, pane);
            }
        }
        return List.copyOf(out);
    }

    /** The known panes of {@code read}, each once, in {@link #PANES} order. */
    private static List<String> railHidden(@Nullable List<String> read) {
        if (read == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String pane : PANES) {
            if (read.contains(pane)) {
                out.add(pane);
            }
        }
        return List.copyOf(out);
    }

    /**
     * {@code read}'s entries with a known session id, each pane known and width in bounds, the newest
     * {@link #MAX_SESSION_PANES}; for a file that had none, the chat it kept seeded with the window's pane.
     */
    private Map<String, SessionPane> sessionPanes(@Nullable Map<String, SessionPane> read) {
        Map<String, SessionPane> out = new LinkedHashMap<>();
        if (read == null) {
            String kept = splitChats.get(0);
            if (!kept.isEmpty()) {
                out.put(kept, new SessionPane(pane, paneVisible, paneWidth)); // an older build's file (P7)
            }
            return out;
        }
        for (Map.Entry<String, SessionPane> e : read.entrySet()) {
            SessionPane p = e.getValue();
            if (e.getKey() == null || e.getKey().isBlank() || p == null) {
                continue;
            }
            String name = OLD_TASKS_PANE.equals(p.pane) ? "plan" : p.pane;
            out.put(
                    e.getKey(),
                    new SessionPane(
                            name != null && PANES.contains(name) ? name : PANES.get(0),
                            p.open,
                            clamp(p.width, MIN_PANE_WIDTH, MAX_PANE_WIDTH, DEFAULT_PANE_WIDTH)));
        }
        while (out.size() > MAX_SESSION_PANES) {
            out.remove(out.keySet().iterator().next());
        }
        return out;
    }

    /**
     * Remembers session {@code id}'s side pane, as the newest entry (P7). The list is cut to {@link
     * #MAX_SESSION_PANES}, the oldest first.
     */
    public void rememberPane(String id, String pane, boolean open, double width) {
        Map<String, SessionPane> all = sessionPanes;
        if (all == null) {
            all = new LinkedHashMap<>();
            sessionPanes = all;
        }
        all.remove(id); // re-added last: the newest
        all.put(id, new SessionPane(pane, open, clamp(width, MIN_PANE_WIDTH, MAX_PANE_WIDTH, DEFAULT_PANE_WIDTH)));
        while (all.size() > MAX_SESSION_PANES) {
            all.remove(all.keySet().iterator().next());
        }
    }

    /** Session {@code id}'s side pane as it was left, or null when it has none remembered (it starts closed). */
    public @Nullable SessionPane paneOf(String id) {
        Map<String, SessionPane> all = sessionPanes;
        return all == null ? null : all.get(id);
    }

    /** Exactly two record ids, {@code ""} for a missing one; the same chat twice keeps the left one only. */
    private static List<String> sides(@Nullable List<String> read) {
        String l = read != null && !read.isEmpty() && read.get(0) != null ? read.get(0) : "";
        String r = read != null && read.size() > 1 && read.get(1) != null ? read.get(1) : "";
        return List.of(l, !r.isEmpty() && r.equals(l) ? "" : r);
    }

    /** The non-blank keys of {@code read}, each once, the newest {@link #MAX_COLLAPSED_GROUPS}. */
    private static List<String> keys(@Nullable List<String> read) {
        if (read == null) {
            return List.of();
        }
        LinkedHashSet<String> kept = new LinkedHashSet<>();
        for (String key : read) {
            if (key != null && !key.isBlank()) {
                kept.add(key);
            }
        }
        List<String> out = new ArrayList<>(kept);
        return List.copyOf(out.subList(Math.max(0, out.size() - MAX_COLLAPSED_GROUPS), out.size()));
    }

    private static @Nullable Double finiteOrNull(@Nullable Double value) {
        return value == null || !Double.isFinite(value) ? null : value;
    }

    /** {@code value} inside {@code [min, max]}; {@code fallback} when it is not a number. Pure. */
    static double clamp(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }
}
