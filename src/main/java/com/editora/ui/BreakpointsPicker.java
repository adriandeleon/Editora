package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.text.Text;

import com.editora.config.Breakpoint;
import com.editora.config.MemberBreakpoint;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.editor.EditorBuffer;
import com.editora.editor.debug.BreakpointDescription;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Debug: Breakpoints — every breakpoint of the window's files (open tabs and the saved ones of closed files) in a
 * palette-style list: Enter jumps to it, Alt+E enables or disables it, Alt+D removes it, Alt+M mutes them all.
 * There was no place that listed breakpoints at all (IntelliJ's View Breakpoints, VS Code's BREAKPOINTS view).
 */
final class BreakpointsPicker {

    /**
     * One breakpoint: its file, its whole-file 0-based line, and the tab it is open in (null: closed) — or, with
     * {@code member} set, a method breakpoint or field watchpoint (the other components then mean nothing but
     * {@code breakpoint}'s enabled flag).
     */
    record Entry(
            Path file,
            String key,
            int line,
            Breakpoint breakpoint,
            @Nullable EditorBuffer buffer,
            com.editora.config.@Nullable MemberBreakpoint member,
            @Nullable String instruction,
            DapModels.@Nullable AddressWatch watch) {

        Entry(Path file, String key, int line, Breakpoint breakpoint, @Nullable EditorBuffer buffer) {
            this(file, key, line, breakpoint, buffer, null, null, null);
        }

        Entry(
                Path file,
                String key,
                int line,
                Breakpoint breakpoint,
                @Nullable EditorBuffer buffer,
                com.editora.config.@Nullable MemberBreakpoint member,
                @Nullable String instruction) {
            this(file, key, line, breakpoint, buffer, member, instruction, null);
        }

        Entry(
                Path file,
                String key,
                int line,
                Breakpoint breakpoint,
                @Nullable EditorBuffer buffer,
                com.editora.config.@Nullable MemberBreakpoint member) {
            this(file, key, line, breakpoint, buffer, member, null);
        }

        /** A method breakpoint or field watchpoint as a row of the list. */
        static Entry of(MemberBreakpoint m) {
            Breakpoint stands =
                    new Breakpoint(-1, m.condition(), "", m.enabled(), "", m.hitCondition()); // for the glyph
            return new Entry(Path.of(""), "", -1, stands, null, m);
        }

        /** An instruction breakpoint of the shown session (its {@code address}) as a row of the list. */
        static Entry ofInstruction(String address, DapModels.InstructionConditions conditions) {
            Breakpoint stands = new Breakpoint(-1, conditions.condition(), "", true, "", conditions.hitCondition());
            return new Entry(Path.of(""), "", -1, stands, null, null, address);
        }

        /** A data breakpoint on an address of the shown session as a row of the list. */
        static Entry ofWatch(DapModels.AddressWatch watch) {
            Breakpoint stands = new Breakpoint(-1, "", "", true, "", ""); // for the glyph
            return new Entry(Path.of(""), "", -1, stands, null, null, null, watch);
        }
    }

    private final CoordinatorHost host;
    private final DebugCoordinator.Ops ops;
    /** Every debug session's manager: a change is sent to each live one. */
    private final Supplier<List<DapManager>> managers;

    private final Runnable toggleMute;
    private final BooleanSupplier muted;

    /**
     * Tells live sessions of a closed file's edited breakpoints as a session start would (re-anchored, triggered ones
     * held back, lambdas aimed at): the window's. Null: they are sent as stored, to {@link #managers}.
     */
    private java.util.function.@Nullable Consumer<Map<String, List<Breakpoint>>> sendClosed;

    /** Sets {@link #sendClosed}. */
    BreakpointsPicker sendingClosed(Consumer<Map<String, List<Breakpoint>>> send) {
        this.sendClosed = send;
        return this;
    }

    private final @Nullable MemberBreakpointCommands members;

    /** The shown session's instruction breakpoints, listed after the rest; null: none listed. */
    private @Nullable InstructionBreakpoints instructions;

    /** The shown session's data breakpoints on addresses, listed last; null: none listed. */
    private @Nullable AddressWatches watches;

    /** Lists {@code watches}' data breakpoints on addresses too. */
    BreakpointsPicker watches(AddressWatches watches) {
        this.watches = watches;
        return this;
    }

    /** Lists {@code breakpoints}' instruction breakpoints too. */
    BreakpointsPicker instructions(InstructionBreakpoints breakpoints) {
        this.instructions = breakpoints;
        return this;
    }

    BreakpointsPicker(
            CoordinatorHost host,
            DebugCoordinator.Ops ops,
            DapManager dapManager,
            Runnable toggleMute,
            BooleanSupplier muted) {
        this(host, ops, dapManager, toggleMute, muted, null);
    }

    BreakpointsPicker(
            CoordinatorHost host,
            DebugCoordinator.Ops ops,
            DapManager dapManager,
            Runnable toggleMute,
            BooleanSupplier muted,
            @Nullable MemberBreakpointCommands members) {
        this(host, ops, () -> List.of(dapManager), toggleMute, muted, members);
    }

    BreakpointsPicker(
            CoordinatorHost host,
            DebugCoordinator.Ops ops,
            Supplier<List<DapManager>> managers,
            Runnable toggleMute,
            BooleanSupplier muted,
            @Nullable MemberBreakpointCommands members) {
        this.host = host;
        this.ops = ops;
        this.managers = managers;
        this.toggleMute = toggleMute;
        this.muted = muted;
        this.members = members;
    }

    void show() {
        Path root = ops.projectRoot();
        Path home = homeDir();
        var triggers = TriggeredBreakpoints.labels(lineEntries(host, ops)); // what each triggered one waits for
        QuickOpen<Entry> picker = new QuickOpen<>(
                tr("debug.breakpoints.title"),
                tr("debug.breakpoints.prompt"),
                this::entries,
                BreakpointsPicker::label,
                e -> e.watch() != null
                        ? watchDetail(e.watch(), watches != null && watches.isNotSet(e.watch()))
                        : detail(e, root, home, triggers),
                e -> label(e) + " " + groupOf(e), // typing a group's name lists its breakpoints
                this::jump);
        // The kind in the glyph's shape and colour, as in the gutter: a logpoint is a diamond.
        picker.setItemIcon(e -> glyph(e));
        // Wider than a file picker: a row carries the line's code and what the breakpoint does, and the key legend
        // has five actions — at 620 px both were cut ("Condition: lengths.size…", "esc / C-g c…").
        picker.setPreferredSize(WIDTH, 1);
        picker.addRowAction(
                new KeyCodeCombination(KeyCode.E, KeyCombination.ALT_DOWN),
                tr("debug.breakpoints.keyEnable", "Alt+E"),
                this::toggleEnabled);
        picker.addRowAction(
                new KeyCodeCombination(KeyCode.D, KeyCombination.ALT_DOWN),
                tr("debug.breakpoints.keyRemove", "Alt+D"),
                this::remove);
        picker.addRowAction(
                new KeyCodeCombination(KeyCode.G, KeyCombination.ALT_DOWN),
                tr("debug.breakpoints.keyGroup", "Alt+G"),
                e -> {
                    if (!groupOf(e).isEmpty()) {
                        toggleGroup(groupOf(e));
                    }
                });
        picker.addRowAction(
                new KeyCodeCombination(KeyCode.M, KeyCombination.ALT_DOWN),
                tr("debug.breakpoints.keyMute", "Alt+M"),
                e -> toggleMute.run());
        picker.setOverlayHost(host.overlayHost());
        if (entries().isEmpty()) {
            // Said in the list itself: the status bar is far from where the user is looking.
            picker.setPlaceholder(tr("status.debug.noBreakpoints"));
        }
        picker.show(host.window());
    }

    /**
     * Every breakpoint: those of open tabs as they are now, then the saved ones of files with no tab, then the
     * method breakpoints and field watchpoints.
     */
    List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        lineEntries(out);
        for (MemberBreakpoint m : ops.memberBreakpoints()) {
            out.add(Entry.of(m));
        }
        if (instructions != null) {
            instructions.listed().forEach((address, conditions) -> out.add(Entry.ofInstruction(address, conditions)));
        }
        if (watches != null) {
            watches.listed().forEach(w -> out.add(Entry.ofWatch(w)));
        }
        return out;
    }

    private void lineEntries(List<Entry> out) {
        lineEntries(host, ops, out);
    }

    /** Every line breakpoint of the window's files: open tabs' as they are now, then the saved ones of closed files. */
    static List<Entry> lineEntries(CoordinatorHost host, DebugCoordinator.Ops ops) {
        List<Entry> out = new ArrayList<>();
        lineEntries(host, ops, out);
        return out;
    }

    private static void lineEntries(CoordinatorHost host, DebugCoordinator.Ops ops, List<Entry> out) {
        Set<String> open = new HashSet<>();
        host.forEachBuffer(b -> {
            if (b.getPath() == null) {
                return;
            }
            String key = DebugCoordinator.key(b.getPath());
            if (!open.add(key)) {
                return; // a second tab on the same file
            }
            for (Breakpoint bp : b.getBreakpointManager().documentSnapshot()) {
                out.add(new Entry(b.getPath(), key, bp.line(), bp, b));
            }
        });
        for (Map.Entry<String, List<Breakpoint>> e : ops.breakpointMap().entrySet()) {
            if (e.getKey() == null || open.contains(e.getKey()) || e.getValue() == null) {
                continue;
            }
            Path p;
            try {
                p = Vfs.parseStorable(e.getKey());
            } catch (RuntimeException ex) {
                continue;
            }
            if (p == null) {
                continue;
            }
            for (Breakpoint bp : e.getValue()) {
                out.add(new Entry(p, e.getKey(), bp.line(), bp, null));
            }
        }
    }

    static String label(Entry e) {
        if (e.member() != null) {
            return e.member().shortName();
        }
        if (e.instruction() != null) {
            return tr("debug.breakpoints.instruction", e.instruction());
        }
        if (e.watch() != null) {
            return tr(
                    "debug.breakpoints.addressWatch",
                    e.watch().bytes(),
                    e.watch().address());
        }
        String name = e.file().getFileName() == null
                ? e.file().toString()
                : e.file().getFileName().toString();
        String text = shortCode(e.breakpoint().lineText().strip());
        return name + ":" + (e.line() + 1) + (text.isEmpty() ? "" : "  " + text);
    }

    /** The list's width (px). */
    static final double WIDTH = 820;

    /** The most of a line's code a row shows: the rest of the row is the condition or log message. */
    static final int CODE_CHARS = 48;

    /** {@code code} cut to {@link #CODE_CHARS} with an ellipsis: a long line took the room of the condition. */
    static String shortCode(String code) {
        return code.length() <= CODE_CHARS
                ? code
                : code.substring(0, CODE_CHARS - 1).stripTrailing() + "…";
    }

    /** The gutter's mark for a breakpoint: ◆ a logpoint, ● any other; hollow when disabled. */
    static String mark(Breakpoint bp) {
        boolean log = bp.isLogpoint();
        return bp.enabled() ? (log ? "◆" : "●") : (log ? "◇" : "○");
    }

    /** The gutter glyph's style class for a breakpoint (its colour), as {@code BreakpointManager} picks it. */
    static String kindClass(Breakpoint bp) {
        if (!bp.enabled()) {
            return "breakpoint-disabled";
        }
        if (bp.isLogpoint()) {
            return "breakpoint-logpoint";
        }
        return bp.isConditional() ? "breakpoint-conditional" : "breakpoint-plain";
    }

    private static Node glyph(Entry e) {
        Breakpoint bp = e.breakpoint();
        Text t = new Text(mark(e) + " ");
        t.getStyleClass().addAll("breakpoint-marker", "breakpoint-list-mark", kindClass(bp));
        return t;
    }

    /** {@link #mark(Breakpoint)}, and for a method breakpoint ◎ (a field watchpoint ◉); hollow when disabled. */
    static String mark(Entry e) {
        if (e.watch() != null) {
            return "◉";
        }
        if (e.member() == null) {
            return mark(e.breakpoint());
        }
        if (!e.member().enabled()) {
            return "○";
        }
        return e.member().kind() == MemberBreakpoint.Kind.METHOD ? "◎" : "◉";
    }

    /**
     * The row's second line: what the breakpoint does (condition, log message…) first, then its folder — relative
     * to the project, or with the home folder as {@code ~}. The whole absolute folder took the row's width, and the
     * condition was cut off.
     */
    static String detail(Entry e, @Nullable Path projectRoot, @Nullable Path home) {
        return detail(e, projectRoot, home, id -> null);
    }

    /** {@link #detail(Entry, Path, Path)}, naming the breakpoint a triggered one waits for by {@code triggers}. */
    static String detail(
            Entry e, @Nullable Path projectRoot, @Nullable Path home, Function<String, @Nullable String> triggers) {
        if (e.member() != null) {
            return memberDetail(e.member());
        }
        if (e.instruction() != null) {
            List<String> parts = new ArrayList<>(BreakpointDescription.lines(e.breakpoint(), triggers));
            parts.add(tr("debug.breakpoints.instructionDetail")); // an address is this run's: not kept
            return String.join("  ·  ", parts);
        }
        if (e.watch() != null) {
            return watchDetail(e.watch(), false);
        }
        List<String> parts = new ArrayList<>(BreakpointDescription.lines(e.breakpoint(), triggers));
        String folder = folder(e.file().getParent(), projectRoot, home);
        if (!folder.isEmpty()) {
            parts.add(folder);
        }
        return String.join("  ·  ", parts);
    }

    /**
     * A data breakpoint on an address's second line: the access it stops on, the adapter's description of it, that it
     * is this run's alone, and whether the adapter could not set it ({@code notSet}).
     */
    static String watchDetail(DapModels.AddressWatch w, boolean notSet) {
        List<String> parts = new ArrayList<>();
        parts.add(tr("debug.breakpoints.addressWatchDetail", tr("debug.breakpoints.access." + accessKey(w.access()))));
        if (!w.description().isBlank() && !w.description().equals(w.address())) {
            parts.add(w.description());
        }
        if (notSet) {
            parts.add(tr("debug.breakpoints.addressWatchNotSet"));
        }
        return String.join("  ·  ", parts);
    }

    /** The catalog key's last part for an access: {@code write}, {@code read} or {@code read_write}. Pure. */
    static String accessKey(String access) {
        return "read".equals(access) ? "read" : "readWrite".equals(access) ? "read_write" : "write";
    }

    /** A method breakpoint's or field watchpoint's second line: what it is, its class, its condition. */
    static String memberDetail(MemberBreakpoint m) {
        List<String> parts = new ArrayList<>();
        parts.add(
                m.kind() == MemberBreakpoint.Kind.METHOD
                        ? tr("debug.breakpoints.method")
                        : tr("debug.breakpoints.field", tr("debug.breakpoints.access." + m.accessKey())));
        parts.add(m.className());
        if (!m.condition().isEmpty()) {
            parts.add(tr("debug.breakpoint.condition", m.condition()));
        }
        if (!m.hitCondition().isEmpty()) {
            parts.add(tr("debug.breakpoint.hitCondition", m.hitCondition()));
        }
        if (!m.enabled()) {
            parts.add(tr("debug.breakpoint.disabled"));
        }
        if (!m.group().isEmpty()) {
            parts.add(tr("debug.breakpoint.group", m.group()));
        }
        return String.join("  ·  ", parts);
    }

    /** {@code dir} as the list shows it: project-relative ("" at the project root), else {@code ~}-shortened. */
    static String folder(@Nullable Path dir, @Nullable Path projectRoot, @Nullable Path home) {
        if (dir == null) {
            return "";
        }
        if (projectRoot != null && dir.startsWith(projectRoot)) {
            return projectRoot.relativize(dir).toString().replace('\\', '/');
        }
        if (home != null && dir.startsWith(home) && !dir.equals(home)) {
            return "~/" + home.relativize(dir).toString().replace('\\', '/');
        }
        return dir.toString();
    }

    private static @Nullable Path homeDir() {
        String home = System.getProperty("user.home");
        return home == null || home.isBlank() ? null : Path.of(home);
    }

    private void jump(Entry e) {
        if (e.watch() != null) {
            if (watches != null) {
                watches.reveal(e.watch());
            }
            return;
        }
        if (e.instruction() != null) {
            if (instructions != null) {
                instructions.reveal(e.instruction());
            }
            return;
        }
        if (e.member() != null) {
            if (members != null) {
                members.jump(e.member());
            }
            return;
        }
        ops.openPath(e.file());
        EditorBuffer b = ops.bufferForPath(e.file());
        if (b != null) {
            ops.afterBufferLoad(
                    b, () -> b.jumpToLine(e.line() - b.getBreakpointManager().regionFirstLine()));
        }
    }

    void toggleEnabled(Entry e) {
        if (e.watch() != null) {
            host.setStatus(tr("status.debug.addressWatchNoOff")); // DAP has no off state for one: remove it
            return;
        }
        if (e.instruction() != null) {
            host.setStatus(tr("status.debug.instructionBreakpointNoOff")); // DAP has no off state for one: remove it
            return;
        }
        if (e.member() != null) {
            if (members != null) {
                members.replace(e.member().withEnabled(!e.member().enabled()));
            }
            return;
        }
        if (e.buffer() != null) {
            int view = e.line() - e.buffer().getBreakpointManager().regionFirstLine();
            e.buffer().getBreakpointManager().setEnabled(view, !e.breakpoint().enabled());
            e.buffer().refreshGutterLine(view);
            return; // the manager's change persists it and tells a live session
        }
        rewriteClosed(e, e.breakpoint().withEnabled(!e.breakpoint().enabled()));
    }

    void remove(Entry e) {
        if (e.watch() != null) {
            if (watches != null) {
                watches.remove(e.watch());
            }
            return;
        }
        if (e.instruction() != null) {
            if (instructions != null) {
                instructions.remove(e.instruction());
            }
            return;
        }
        if (e.member() != null) {
            if (members != null) {
                members.remove(e.member());
            }
            return;
        }
        if (e.buffer() != null) {
            int view = e.line() - e.buffer().getBreakpointManager().regionFirstLine();
            if (e.buffer().getBreakpointManager().isBreakpoint(view)) {
                e.buffer().toggleBreakpoint(view);
            }
            return;
        }
        rewriteClosed(e, null);
    }

    // --- groups -------------------------------------------------------------------------------------------------

    /** The group {@code e}'s breakpoint is in ("" for none). */
    static String groupOf(Entry e) {
        return e.member() != null ? e.member().group() : e.breakpoint().group();
    }

    /** Whether {@code e}'s breakpoint is on. */
    static boolean enabledOf(Entry e) {
        return e.member() != null ? e.member().enabled() : e.breakpoint().enabled();
    }

    /** The groups of {@code entries}, each once, sorted as people read them (case aside). */
    static List<String> groups(List<Entry> entries) {
        TreeSet<String> out = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Entry e : entries) {
            if (!groupOf(e).isEmpty()) {
                out.add(groupOf(e));
            }
        }
        return List.copyOf(out);
    }

    /** {@code entries} in the group {@code group}. */
    static List<Entry> inGroup(List<Entry> entries, String group) {
        return entries.stream().filter(e -> groupOf(e).equals(group)).toList();
    }

    /** Puts {@code e}'s breakpoint in the group {@code group} (blank: in none). */
    void setGroup(Entry e, String group) {
        if (e.watch() != null || e.instruction() != null) {
            return; // this run's alone: in no group
        }
        if (e.member() != null) {
            if (members != null) {
                members.replace(e.member().withGroup(group));
            }
            return;
        }
        if (e.buffer() != null) {
            var mgr = e.buffer().getBreakpointManager();
            mgr.setGroup(e.line() - mgr.regionFirstLine(), group);
            return;
        }
        rewriteClosed(e, e.breakpoint().withGroup(group));
    }

    /**
     * Turns every breakpoint of {@code group} on — or, when all of them are on already, off — as IntelliJ's group
     * check box does. Returns whether they are on now; says so on the status line.
     */
    boolean toggleGroup(String group) {
        List<Entry> members = inGroup(entries(), group);
        boolean on = !members.stream().allMatch(BreakpointsPicker::enabledOf);
        for (Entry e : members) {
            if (enabledOf(e) != on) {
                toggleEnabled(e);
            }
        }
        host.setStatus(tr(on ? "status.debug.groupEnabled" : "status.debug.groupDisabled", group, members.size()));
        return on;
    }

    /** A group's row in a list: ✓ when all its breakpoints are on, – when some are, then its name and size. */
    static String groupRow(String group, List<Entry> entries) {
        List<Entry> members = inGroup(entries, group);
        long on = members.stream().filter(BreakpointsPicker::enabledOf).count();
        String mark = on == members.size() ? "✓ " : on == 0 ? "    " : "– ";
        return mark + tr("debug.breakpoints.groupRow", group, members.size());
    }

    /** A closed file's saved breakpoint replaced ({@code next}) or removed (null): saved, and sent to a session. */
    private void rewriteClosed(Entry e, @Nullable Breakpoint next) {
        rewriteClosed(e.file(), e.key(), e.line(), next);
    }

    /**
     * The saved breakpoint on {@code line} of {@code file} (a file with no open tab, stored under {@code key})
     * replaced by {@code next}, added when there was none, or removed (null): saved, and sent to a live session. A
     * Project Map card's gutter sets and removes them so too.
     */
    void rewriteClosed(Path file, String key, int line, @Nullable Breakpoint next) {
        Map<String, List<Breakpoint>> map = ops.breakpointMap();
        List<Breakpoint> list = new ArrayList<>(map.getOrDefault(key, List.of()));
        Breakpoint was =
                list.stream().filter(bp -> bp.line() == line).findFirst().orElse(null);
        list.removeIf(bp -> bp.line() == line);
        if (next == null && was != null) {
            // Removed by the user (the list's remove key, a Map card's gutter): one with a condition can come back.
            BreakpointRemovalUndo.removedInStore(host, ops, this, file, key, was);
        }
        if (next != null) {
            list.add(next);
            list.sort(Comparator.comparingInt(Breakpoint::line));
        }
        if (list.isEmpty()) {
            map.remove(key);
        } else {
            map.put(key, list);
        }
        ops.saveBreakpoints();
        ops.breakpointsStored(map, key);
        Consumer<Map<String, List<Breakpoint>>> send = sendClosed;
        if (send != null) {
            send.accept(Map.of(key, List.copyOf(list)));
        } else if (!muted.getAsBoolean()) {
            List<DapModels.LineBreakpoint> lines = new ArrayList<>();
            for (Breakpoint bp : list) {
                if (bp.enabled()) {
                    lines.add(new DapModels.LineBreakpoint(
                            bp.line(),
                            bp.condition(),
                            bp.logMessage(),
                            bp.hitCondition(),
                            0,
                            bp.records(),
                            bp.filters()));
                }
            }
            for (DapManager each : managers.get()) {
                if (each.isActive()) {
                    each.updateBreakpoints(new DapModels.FileBreakpoints(file, lines));
                }
            }
        }
    }
}
