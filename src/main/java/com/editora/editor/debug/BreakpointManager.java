package com.editora.editor.debug;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.LongSupplier;

import com.editora.config.Breakpoint;
import com.editora.config.MemberBreakpoint;
import com.editora.config.StopFilters;
import com.editora.editor.BookmarkManager;
import com.editora.editor.LineMarkTracker;
import com.editora.editor.LineMarks;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.jspecify.annotations.Nullable;

/**
 * Tracks the breakpoints of a single {@link CodeArea}, keyed by 0-based line. Mirrors
 * {@link BookmarkManager}: it owns the per-buffer breakpoint state, supplies the gutter a cheap
 * {@code isBreakpoint} test, and keeps breakpoint lines pinned to their text as the document is edited
 * (lines inserted/deleted above a breakpoint shift it; deleting a breakpoint's line drops it).
 *
 * <p>The line-shift arithmetic ({@link #shift}) and re-anchoring ({@link #reanchor}) are pure static
 * methods so they can be unit-tested without a JavaFX toolkit.
 */
public final class BreakpointManager implements LineMarks.Carrier {

    public static final int MAX_REANCHOR_SCAN = 2000;

    private final CodeArea area;
    /** line -> breakpoint, sorted; at most one breakpoint per line. */
    private NavigableMap<Integer, Breakpoint> byLine = new TreeMap<>();

    private Runnable onChanged = () -> {};
    private Consumer<Collection<Integer>> onLinesRepaint = c -> {};
    private boolean restoring;
    /** The change being reported came from a text edit moving / re-texting marks, not from the user's own action. */
    private boolean editDriven;
    /** True while a narrow/widen text swap runs: the swap is not an edit, so nothing is shifted through it. */
    private boolean swapping;
    /** A marked line's text changed since the last {@link #snapshot()} (reported once, not per keystroke). */
    private boolean textStale;
    /** While narrowed, the breakpoints outside the region (in whole-document lines); {@code null} otherwise. */
    private LineMarks.@Nullable Held<Breakpoint> held;

    private static final LineMarks.Kind<Breakpoint> KIND = new LineMarks.Kind<>() {
        @Override
        public int line(Breakpoint mark) {
            return mark.line();
        }

        @Override
        public String lineText(Breakpoint mark) {
            return mark.lineText();
        }

        @Override
        public Breakpoint withLine(Breakpoint mark, int line) {
            return mark.withLine(line);
        }

        @Override
        public Breakpoint withLineText(Breakpoint mark, String lineText) {
            return mark.withLineText(lineText);
        }
    };

    public BreakpointManager(CodeArea area) {
        this.area = area;
        area.multiPlainChanges().subscribe(this::onTextChanges);
    }

    /** See {@link #setLive}. */
    private java.util.@Nullable Map<Integer, Live> live;

    /** Notified after any change (toggle/edit-driven shift) for persistence + live re-send to a session. */
    public void setOnChanged(Runnable onChanged) {
        this.onChanged = onChanged == null ? () -> {} : onChanged;
    }

    private Runnable onColumnsChanged = () -> {};

    /**
     * Notified after any change that may move an inline position (a toggle, an edit on a breakpoint's line, a
     * restore): what draws them reads {@link #inlineBreakpoints()} again.
     */
    public void setOnColumnsChanged(Runnable cb) {
        this.onColumnsChanged = cb == null ? () -> {} : cb;
    }

    /** Line → the breakpoint there, for those with inline positions ({@link Breakpoint#columns()}). */
    public java.util.Map<Integer, Breakpoint> inlineBreakpoints() {
        java.util.Map<Integer, Breakpoint> out = null;
        for (var e : byLine.entrySet()) {
            if (e.getValue().hasColumns()) {
                if (out == null) {
                    out = new TreeMap<>();
                }
                out.put(e.getKey(), e.getValue());
            }
        }
        return out == null ? java.util.Map.of() : out;
    }

    /**
     * Makes the breakpoint on {@code line} stop at the inline positions {@code columns} of its line (0-based), as
     * well as on the line or ({@code only}) instead of it. None (and no lambda): it stops on the line alone.
     */
    public void setColumns(int line, List<Integer> columns, boolean only) {
        Breakpoint bp = byLine.get(line);
        if (bp == null) {
            return;
        }
        Breakpoint next = bp.withColumns(columns, only);
        if (!next.columns().equals(bp.columns()) || next.lambdasOnly() != bp.lambdasOnly()) {
            byLine.put(line, next);
            fireChanged();
        }
    }

    /**
     * Pure: inline positions {@code columns} after an edit on their line at {@code startCol} that removed
     * {@code removed} characters and inserted {@code inserted}, neither with a line break. One before the edit stays,
     * one after it moves by the difference, one in what was removed goes to the edit's start.
     */
    public static List<Integer> shiftColumns(List<Integer> columns, int startCol, int removed, int inserted) {
        List<Integer> out = new ArrayList<>(columns.size());
        for (int c : columns) {
            if (c < startCol) {
                out.add(c);
            } else if (c >= startCol + removed) {
                out.add(c + inserted - removed);
            } else {
                out.add(startCol);
            }
        }
        return out;
    }

    /** Notified when an <em>edit</em> moves breakpoints, with the lines (old ∪ new) to repaint. */
    public void setOnLinesRepaint(Consumer<Collection<Integer>> cb) {
        this.onLinesRepaint = cb == null ? c -> {} : cb;
    }

    public boolean isBreakpoint(int line) {
        return byLine.containsKey(line);
    }

    /** How a live debug session regards a breakpoint — the gutter draws anything but {@link #VERIFIED} hollow. */
    public enum LiveState {
        /** The adapter bound it: it will stop here. */
        VERIFIED,
        /** Not bound (yet): its code is not loaded, or the adapter has not answered. */
        PENDING,
        /** The adapter refused it, or could not evaluate its condition. */
        REJECTED
    }

    /** A breakpoint's {@link LiveState} with the text to show on hover (may be empty). */
    public record Live(LiveState state, String tooltip) {}

    /**
     * What the live debug session says about this buffer's breakpoints, by <em>whole-document</em> line
     * (as {@link #documentSnapshot()} numbers them); {@code null} when no session is live, which is when a
     * breakpoint simply looks like itself. An enabled breakpoint with no entry is {@link LiveState#PENDING}.
     */
    public void setLive(java.util.@Nullable Map<Integer, Live> byDocumentLine) {
        Map<Integer, Live> next = byDocumentLine == null ? null : Map.copyOf(byDocumentLine);
        if (!Objects.equals(live, next)) {
            live = next;
            onLinesRepaint.accept(new ArrayList<>(byLine.keySet()));
        }
    }

    /** The live-session state of the breakpoint on (view) {@code line}; null with no session or none to tell. */
    public @Nullable Live live(int line) {
        Breakpoint bp = byLine.get(line);
        if (live == null || bp == null || !bp.enabled()) {
            return null; // a disabled breakpoint is never sent to the adapter
        }
        Live known = live.get(line + regionFirstLine());
        return known == null ? UNANSWERED : known;
    }

    private static final Live UNANSWERED = new Live(LiveState.PENDING, "");

    /** A breakpoint id → where that breakpoint is ("Main.java:12"), or null when there is none; see {@link #waitsFor}. */
    private Function<String, @Nullable String> triggerLabels = id -> null;

    /**
     * Where the breakpoints a triggered breakpoint waits for are found, by id ({@link Breakpoint#triggeredBy}): the
     * glyph and its hover say what it waits for, and one whose trigger is gone waits for none.
     */
    public void setTriggerLabels(Function<String, @Nullable String> labels) {
        triggerLabels = labels == null ? id -> null : labels;
    }

    /** Where the breakpoint {@code bp} waits for is ("Main.java:12"); null when it waits for none, or that is gone. */
    public @Nullable String waitsFor(@Nullable Breakpoint bp) {
        return bp == null || !bp.isTriggered() ? null : triggerLabels.apply(bp.triggeredBy());
    }

    /** Repaints the triggered breakpoints' glyphs: a breakpoint they wait for was set, moved or removed. */
    public void repaintTriggered() {
        List<Integer> lines = new ArrayList<>();
        byLine.forEach((line, bp) -> {
            if (bp.isTriggered()) {
                lines.add(line);
            }
        });
        if (!lines.isEmpty()) {
            onLinesRepaint.accept(lines);
        }
    }

    /** While Mute Breakpoints is on: the line every glyph's hover starts with; null when not muted. */
    private @Nullable String mutedText;

    /**
     * Mute Breakpoints turned on ({@code hoverText}: what each glyph's hover says first) or off ({@code null}):
     * every glyph is drawn dimmed while it is on, so the gutter shows that none of them will stop the program.
     */
    public void setMuted(String hoverText) {
        String next = hoverText == null || hoverText.isBlank() ? null : hoverText;
        if (!Objects.equals(mutedText, next)) {
            mutedText = next;
            List<Integer> lines = new ArrayList<>(byLine.keySet());
            lines.addAll(memberMarks.keySet());
            onLinesRepaint.accept(lines);
        }
    }

    public boolean isMuted() {
        return mutedText != null;
    }

    /**
     * The gutter glyph's extra CSS classes for the breakpoint on {@code line}, space-separated and without
     * the {@code breakpoint-} prefix: its kind (disabled / logpoint / conditional, temporary, lambda) and, while a session is
     * live, {@code unverified} or {@code unverified rejected}. Null for a plain breakpoint.
     */
    public @Nullable String styleClasses(int line) {
        Breakpoint bp = byLine.get(line);
        if (bp == null) {
            return null;
        }
        String kind = kindClasses(bp, waitsFor(bp) != null);
        Live state = live(line);
        String classes = kind;
        if (state != null && state.state() != LiveState.VERIFIED) {
            String unverified = state.state() == LiveState.REJECTED ? "unverified rejected" : "unverified";
            classes = kind == null ? unverified : kind + " " + unverified;
        }
        if (mutedText != null) {
            classes = classes == null ? "muted" : classes + " muted";
        }
        return classes;
    }

    /**
     * The glyph classes {@code bp} itself calls for — disabled, logpoint or conditional, then temporary, recording,
     * lambda and triggered ({@code waits}: it waits for another breakpoint) — or null for a plain one. What a live
     * session says of it and muting come on top (see {@link #styleClasses}); a Project Map card draws a closed file's
     * stored breakpoints with these alone.
     */
    public static @Nullable String kindClasses(Breakpoint bp, boolean waits) {
        String kind =
                !bp.enabled() ? "disabled" : bp.isLogpoint() ? "logpoint" : bp.isConditional() ? "conditional" : null;
        if (bp.temporary() && !bp.isLogpoint()) {
            kind = kind == null ? "temporary" : kind + " temporary"; // a logpoint never stops, so is never removed
        }
        if (bp.records() && bp.enabled()) { // a disabled one is grey like any other
            kind = kind == null ? "recording" : kind + " recording";
        }
        if (bp.hasLambdas() || bp.hasColumns()) {
            kind = kind == null ? "lambda" : kind + " lambda";
        }
        if (waits) {
            kind = kind == null ? "triggered" : kind + " triggered";
        }
        return kind;
    }

    // --- method breakpoints and field watchpoints, marked on their declaration lines ----------------------

    /**
     * The method breakpoints or field watchpoints whose member is declared on a line: {@code members} (a method
     * breakpoint holds every overload, so several lines can carry the same one) and the glyph's hover text.
     */
    public record MemberMark(List<MemberBreakpoint> members, String tooltip) {
        public MemberMark {
            members = List.copyOf(members);
            tooltip = tooltip == null ? "" : tooltip;
        }

        /** Whether it marks a field watchpoint (else a method breakpoint). */
        public boolean field() {
            return !members.isEmpty() && members.getFirst().kind() == MemberBreakpoint.Kind.FIELD;
        }

        /** Whether any of them is on. */
        public boolean enabled() {
            return members.stream().anyMatch(MemberBreakpoint::enabled);
        }
    }

    private Map<Integer, MemberMark> memberMarks = Map.of();

    /** Sets the member marks, by (view) line, and repaints the lines that gained, lost or changed one. */
    public void setMemberMarks(Map<Integer, MemberMark> byLine) {
        Map<Integer, MemberMark> next = byLine == null ? Map.of() : Map.copyOf(byLine);
        if (next.equals(memberMarks)) {
            return;
        }
        Set<Integer> lines = new TreeSet<>(memberMarks.keySet());
        lines.addAll(next.keySet());
        lines.removeIf(l -> Objects.equals(memberMarks.get(l), next.get(l)));
        memberMarks = next;
        onLinesRepaint.accept(lines);
    }

    /** The member mark on (view) {@code line}, or null. */
    public @Nullable MemberMark memberMark(int line) {
        return memberMarks.get(line);
    }

    /** Every member mark, by (view) line. */
    public Map<Integer, MemberMark> memberMarks() {
        return memberMarks;
    }

    /** Whether the gutter draws a glyph on {@code line}: a line breakpoint, or else a member mark. */
    public boolean hasGlyph(int line) {
        return byLine.containsKey(line) || memberMarks.containsKey(line);
    }

    /**
     * The glyph's extra CSS classes on {@code line}: a line breakpoint's ({@link #styleClasses}), or a member mark's
     * — {@code method} or {@code field}, with {@code conditional}, {@code disabled} and {@code muted} as they apply.
     */
    public @Nullable String glyphClasses(int line) {
        if (byLine.containsKey(line)) {
            return styleClasses(line);
        }
        MemberMark mark = memberMarks.get(line);
        if (mark == null) {
            return null;
        }
        StringBuilder classes = new StringBuilder(mark.field() ? "field" : "method");
        if (!mark.enabled()) {
            classes.append(" disabled");
        } else if (mark.members().stream()
                .anyMatch(m -> m.enabled()
                        && !(m.condition().isEmpty() && m.hitCondition().isEmpty()))) {
            classes.append(" conditional");
        }
        if (mutedText != null) {
            classes.append(" muted");
        }
        return classes.toString();
    }

    /** The glyph's hover text on {@code line}: a line breakpoint's ({@link #tooltip}), or a member mark's. */
    public @Nullable String glyphTooltip(int line) {
        if (byLine.containsKey(line)) {
            return tooltip(line);
        }
        MemberMark mark = memberMarks.get(line);
        if (mark == null) {
            return null;
        }
        return mutedText == null ? mark.tooltip() : mutedText + "\n" + mark.tooltip();
    }

    /** The hover text of the breakpoint on {@code line}: its condition / log message / hit count / disabled state
     *  and what the debug session says about it; null for a plain breakpoint the session has nothing to say on. */
    public @Nullable String tooltip(int line) {
        Live state = live(line);
        String text =
                BreakpointDescription.tooltip(byLine.get(line), state == null ? null : state.tooltip(), triggerLabels);
        if (mutedText == null || !byLine.containsKey(line)) {
            return text;
        }
        return text == null || text.isBlank() ? mutedText : mutedText + "\n" + text;
    }

    /**
     * Moves the breakpoint on document line {@code from} to {@code to} — the line the debug adapter actually
     * bound it to. Returns false (and changes nothing) when there is none to move, {@code to} already has
     * one, or either line is outside the narrowed region.
     */
    public boolean moveDocumentLine(int from, int to) {
        int first = regionFirstLine();
        int viewFrom = from - first;
        int viewTo = to - first;
        Breakpoint bp = byLine.get(viewFrom);
        if (bp == null || viewTo < 0 || viewTo >= area.getParagraphs().size() || byLine.containsKey(viewTo)) {
            return false;
        }
        byLine.remove(viewFrom);
        byLine.put(viewTo, bp.withLine(viewTo).withLineText(captureLineText(viewTo)));
        onLinesRepaint.accept(List.of(viewFrom, viewTo));
        fireChanged();
        return true;
    }

    /**
     * The adapter bound the breakpoint on document line {@code from} to {@code to}, which has a breakpoint of
     * its own: the two are one breakpoint in the program, so the moved one is removed and the one already there
     * (its condition, log message, enabled state) is what stays. Left in place, the moved one was drawn on a
     * line where nothing can stop, while the adapter held it on {@code to} without the condition shown there —
     * a conditional breakpoint then stopped on every pass. Returns whether it was removed.
     */
    public boolean mergeDocumentLine(int from, int to) {
        int first = regionFirstLine();
        int viewFrom = from - first;
        int viewTo = to - first;
        if (from == to || !byLine.containsKey(viewFrom) || !byLine.containsKey(viewTo)) {
            return false;
        }
        byLine.remove(viewFrom);
        onLinesRepaint.accept(List.of(viewFrom, viewTo));
        fireChanged();
        return true;
    }

    public @Nullable Breakpoint get(int line) {
        return byLine.get(line);
    }

    public NavigableSet<Integer> lines() {
        return byLine.navigableKeySet();
    }

    /** Adds (capturing the line's text) or removes the breakpoint on {@code line}; returns the new state. */
    public boolean toggle(int line) {
        boolean nowOn;
        if (byLine.containsKey(line)) {
            byLine.remove(line);
            nowOn = false;
        } else {
            byLine.put(line, Breakpoint.plain(line, captureLineText(line)));
            nowOn = true;
        }
        fireChanged();
        return nowOn;
    }

    public void add(Breakpoint bp) {
        if (bp == null) {
            return;
        }
        byLine.put(bp.line(), bp);
        fireChanged();
    }

    public void remove(int line) {
        if (byLine.remove(line) != null) {
            fireChanged();
        }
    }

    public void setCondition(int line, String condition) {
        Breakpoint bp = byLine.get(line);
        if (bp != null) {
            byLine.put(line, bp.withCondition(condition == null ? "" : condition));
            fireChanged();
        }
    }

    public void setLogMessage(int line, String log) {
        Breakpoint bp = byLine.get(line);
        if (bp != null) {
            byLine.put(line, bp.withLogMessage(log == null ? "" : log));
            fireChanged();
        }
    }

    /** Sets where the hits of the breakpoint on {@code line} count: its thread, caller and instance filters. */
    public void setFilters(int line, StopFilters filters) {
        Breakpoint bp = byLine.get(line);
        StopFilters value = StopFilters.of(filters);
        if (bp != null && !bp.filters().equals(value)) {
            byLine.put(line, bp.withFilters(value));
            fireChanged();
        }
    }

    /** Sets the hit condition of the breakpoint on {@code line} (blank: stop on every hit). */
    public void setHitCondition(int line, String hitCondition) {
        Breakpoint bp = byLine.get(line);
        String value = hitCondition == null ? "" : hitCondition;
        if (bp != null && !bp.hitCondition().equals(value)) {
            byLine.put(line, bp.withHitCondition(value));
            fireChanged();
        }
    }

    /**
     * Makes the breakpoint on {@code line} a recording one (Debug History keeps the stop and the program goes on), or
     * one that stops.
     */
    public void setRecording(int line, boolean recording) {
        Breakpoint bp = byLine.get(line);
        if (bp != null && bp.recording() != recording) {
            byLine.put(line, bp.withRecording(recording));
            fireChanged();
        }
    }

    /** Gives the breakpoint on {@code line} the id {@code id} (another breakpoint is made to wait for it). */
    public void setId(int line, String id) {
        Breakpoint bp = byLine.get(line);
        if (bp != null && !bp.id().equals(id)) {
            byLine.put(line, bp.withId(id));
            fireChanged();
        }
    }

    /**
     * Makes the breakpoint on {@code line} wait, in each debug session, until the breakpoint with id {@code trigger}
     * is hit; blank: it waits for none.
     */
    public void setTriggeredBy(int line, String trigger) {
        Breakpoint bp = byLine.get(line);
        if (bp == null) {
            return;
        }
        Breakpoint next = bp.withTriggeredBy(trigger);
        if (!next.triggeredBy().equals(bp.triggeredBy())) {
            byLine.put(line, next);
            fireChanged();
        }
    }

    /** Puts the breakpoint on {@code line} in the group {@code group} (blank: in none). */
    public void setGroup(int line, String group) {
        Breakpoint bp = byLine.get(line);
        if (bp != null && !bp.group().equals(Breakpoint.groupName(group))) {
            byLine.put(line, bp.withGroup(group));
            fireChanged();
        }
    }

    /** Makes the breakpoint on {@code line} one that is removed once the program stops on it, or not. */
    public void setTemporary(int line, boolean temporary) {
        Breakpoint bp = byLine.get(line);
        if (bp != null && bp.temporary() != temporary) {
            byLine.put(line, bp.withTemporary(temporary));
            fireChanged();
        }
    }

    /**
     * Makes the breakpoint on {@code line} stop inside the lambdas numbered {@code lambdas} on its line (from 1),
     * as well as on the line or ({@code only}) instead of it. No lambda: it stops on the line alone.
     */
    public void setLambdas(int line, List<Integer> lambdas, boolean only) {
        Breakpoint bp = byLine.get(line);
        if (bp == null) {
            return;
        }
        Breakpoint next = bp.withLambdas(lambdas, only);
        if (!next.lambdas().equals(bp.lambdas()) || next.lambdasOnly() != bp.lambdasOnly()) {
            byLine.put(line, next);
            fireChanged();
        }
    }

    public void setEnabled(int line, boolean enabled) {
        Breakpoint bp = byLine.get(line);
        if (bp != null && bp.enabled() != enabled) {
            byLine.put(line, bp.withEnabled(enabled));
            fireChanged();
        }
    }

    public void clear() {
        boolean heldAny =
                held != null && !(held.before().isEmpty() && held.after().isEmpty());
        if (!byLine.isEmpty() || heldAny) {
            byLine = new TreeMap<>();
            held = held == null ? null : held.emptied();
            fireChanged();
        }
    }

    /** A sorted snapshot of this buffer's breakpoints (for persistence + sending to a DAP session). */
    public List<Breakpoint> snapshot() {
        textStale = false;
        return new ArrayList<>(byLine.values());
    }

    /**
     * The breakpoints in <em>whole-document</em> lines, whether or not the buffer is narrowed — what a debug
     * adapter needs. While narrowed, {@link #snapshot()} holds only the region's breakpoints with
     * region-relative lines; sending those armed the wrong lines and dropped every breakpoint outside the
     * region.
     */
    public List<Breakpoint> documentSnapshot() {
        if (held == null) {
            return snapshot();
        }
        return new ArrayList<>(LineMarks.release(
                        held, byLine.values(), KIND, area.getParagraphs().size())
                .values());
    }

    /** An edit made a breakpoint with an id (a trigger) go or come back since {@link #takeIdsChangedByEdit}. */
    private boolean idsChangedByEdit;

    /**
     * Whether an edit dropped or revived a breakpoint others can wait for (one with an id) since this was last asked;
     * asking clears it. {@link #anyWithId} is read after the edit: when the last trigger's line was deleted it said no,
     * and the breakpoints waiting for it were never told it was gone.
     */
    public boolean takeIdsChangedByEdit() {
        boolean changed = idsChangedByEdit;
        idsChangedByEdit = false;
        return changed;
    }

    private static boolean idsDiffer(
            NavigableMap<Integer, Breakpoint> before, NavigableMap<Integer, Breakpoint> after) {
        Set<String> was = new HashSet<>();
        before.values().forEach(bp -> {
            if (!bp.id().isEmpty()) {
                was.add(bp.id());
            }
        });
        Set<String> now = new HashSet<>();
        after.values().forEach(bp -> {
            if (!bp.id().isEmpty()) {
                now.add(bp.id());
            }
        });
        return !was.equals(now);
    }

    /**
     * Whether any breakpoint has an {@link Breakpoint#id()} — only one another waits for is given one — without
     * copying them (as {@link #snapshot()} does). While narrowed, those outside the region are not looked at: true.
     */
    public boolean anyWithId() {
        if (held != null) {
            return true;
        }
        for (Breakpoint bp : byLine.values()) {
            if (!bp.id().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** The whole-document line of the narrowed region's first line (0 when not narrowed). */
    public int regionFirstLine() {
        return held == null ? 0 : held.firstLine();
    }

    /**
     * Replaces the breakpoint state from a persisted list, without firing {@link #onChanged}. Each
     * breakpoint is re-anchored to its saved {@link Breakpoint#lineText()} (see {@link #reanchor}) so it
     * stays on its content after an external edit. Returns {@code true} if any resolved line differs from
     * its stored line (so the caller can persist the self-healed indices).
     */
    public boolean restore(List<Breakpoint> saved) {
        restoring = true;
        dropped.clear();
        try {
            byLine = reanchor(
                    saved,
                    area.getParagraphs().size(),
                    line -> area.getParagraph(line).getText(),
                    MAX_REANCHOR_SCAN);
            return anyMoved(saved, byLine);
        } finally {
            restoring = false;
            onColumnsChanged.run();
        }
    }

    private static boolean anyMoved(List<Breakpoint> saved, NavigableMap<Integer, Breakpoint> resolved) {
        if (saved == null) {
            return false;
        }
        for (Breakpoint bp : saved) {
            if (bp == null || bp.line() < 0) {
                continue;
            }
            Breakpoint at = resolved.get(bp.line());
            if (at == null || !sameText(at.lineText(), bp.lineText())) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameText(String a, String b) {
        return (a == null ? "" : a).equals(b == null ? "" : b);
    }

    /**
     * Pure re-anchoring (no toolkit): rebuilds the line→breakpoint map from a persisted list, moving each
     * breakpoint to the nearest line whose stripped text equals its saved {@code lineText}. A breakpoint
     * whose stored line already matches stays put; one whose content has drifted is re-found within
     * {@code maxScan} lines; one whose {@code lineText} is empty or gone is kept at its clamped stored line.
     *
     * <p>A line already claimed by an earlier breakpoint is <em>never</em> reused: two breakpoints whose
     * lines both still exist must not collapse onto one, because the map would silently drop one of them.
     * Adjacent identical lines make that easy to hit (two {@code });} in a row) — after an external edit
     * shifts them, the upper breakpoint re-anchors down onto the line the lower one still exact-matches.
     * Each breakpoint is therefore resolved against the lines still free, and the list is walked in
     * stored-line order so the outcome never depends on the caller's ordering (a persisted list need not
     * be line-ordered).
     */
    public static NavigableMap<Integer, Breakpoint> reanchor(
            List<Breakpoint> saved, int paragraphCount, IntFunction<String> lineTextAt, int maxScan) {
        NavigableMap<Integer, Breakpoint> out = new TreeMap<>();
        if (saved == null || paragraphCount <= 0) {
            return out;
        }
        int maxLine = paragraphCount - 1;
        List<Breakpoint> ordered = new ArrayList<>();
        for (Breakpoint bp : saved) {
            if (bp != null && bp.line() >= 0) {
                ordered.add(bp);
            }
        }
        ordered.sort(Comparator.comparingInt(Breakpoint::line));
        for (Breakpoint bp : ordered) {
            int stored = Math.min(bp.line(), maxLine);
            int resolved = resolveLine(stored, bp.lineText(), maxLine, lineTextAt, maxScan, out::containsKey);
            if (resolved < 0) {
                continue; // every line is already claimed (fewer lines than breakpoints)
            }
            out.put(resolved, resolved == bp.line() ? bp : bp.withLine(resolved));
        }
        return out;
    }

    private static int resolveLine(
            int stored, String wanted, int maxLine, IntFunction<String> lineTextAt, int maxScan, IntPredicate taken) {
        boolean haveText = wanted != null && !wanted.isEmpty();
        if (haveText) {
            if (!taken.test(stored) && textAt(lineTextAt, stored).equals(wanted)) {
                return stored;
            }
            for (int r = 1; r <= maxScan; r++) {
                int down = stored + r;
                int up = stored - r;
                boolean downOk = down <= maxLine;
                boolean upOk = up >= 0;
                if (!downOk && !upOk) {
                    break;
                }
                if (downOk && !taken.test(down) && textAt(lineTextAt, down).equals(wanted)) {
                    return down;
                }
                if (upOk && !taken.test(up) && textAt(lineTextAt, up).equals(wanted)) {
                    return up;
                }
            }
        }
        return taken.test(stored) ? nearestFree(stored, maxLine, taken) : stored;
    }

    /** The nearest line to {@code stored} that no earlier breakpoint claimed (downward first), else -1. */
    private static int nearestFree(int stored, int maxLine, IntPredicate taken) {
        for (int r = 1; r <= maxLine + 1; r++) {
            int down = stored + r;
            int up = stored - r;
            boolean downOk = down <= maxLine;
            boolean upOk = up >= 0;
            if (!downOk && !upOk) {
                break;
            }
            if (downOk && !taken.test(down)) {
                return down;
            }
            if (upOk && !taken.test(up)) {
                return up;
            }
        }
        return -1;
    }

    private static String textAt(IntFunction<String> lineTextAt, int line) {
        return LineMarks.snapshotText(lineTextAt.apply(line));
    }

    /**
     * Whether the change now being reported through {@link #setOnChanged} was caused by a text edit (lines
     * shifting under the breakpoints, a marked line retyped) rather than by a toggle / edit of a breakpoint.
     * Edits arrive per keystroke and may be persisted lazily; a user's own change must not wait.
     */
    public boolean isEditDriven() {
        return editDriven;
    }

    private void onTextChanges(List<PlainTextChange> changes) {
        if (swapping || (byLine.isEmpty() && dropped.isEmpty())) {
            return; // hot-path early-out: nothing to track
        }
        editDriven = true;
        try {
            boolean shifted = shiftColumnsFor(changes);
            trackEdit(changes);
            if (shifted) {
                onColumnsChanged.run(); // the markers follow at once
                if (!textStale) { // and, as for a retexted line, the change is reported once per run of typing
                    textStale = true;
                    onChanged.run();
                }
            }
        } finally {
            editDriven = false;
        }
    }

    /**
     * Moves the inline positions of a breakpoint whose line an edit changed: along the line for an edit within it; one
     * at or after a line break typed or removed there is dropped (its code is on another line now). Whether any moved.
     */
    private boolean shiftColumnsFor(List<PlainTextChange> changes) {
        boolean any = false;
        for (Breakpoint bp : byLine.values()) {
            if (bp.hasColumns()) {
                any = true;
                break;
            }
        }
        if (!any) {
            return false; // the usual case: one pass over a handful of breakpoints per edit
        }
        boolean moved = false;
        for (PlainTextChange change : changes) {
            int at = Math.min(change.getPosition(), area.getLength());
            var pos = area.offsetToPosition(at, org.fxmisc.richtext.model.TwoDimensional.Bias.Forward);
            int line = pos.getMajor();
            Breakpoint bp = byLine.get(line);
            if (bp == null || !bp.hasColumns()) {
                continue;
            }
            String removed = change.getRemoved();
            String inserted = change.getInserted();
            List<Integer> next;
            if (removed.indexOf('\n') < 0 && inserted.indexOf('\n') < 0) {
                next = shiftColumns(bp.columns(), pos.getMinor(), removed.length(), inserted.length());
            } else {
                next = bp.columns().stream().filter(c -> c < pos.getMinor()).toList();
            }
            if (!next.equals(bp.columns())) {
                byLine.put(line, bp.withColumns(next, bp.lambdasOnly()));
                moved = true;
            }
        }
        return moved;
    }

    private void trackEdit(List<PlainTextChange> changes) {
        boolean undoing = area.getUndoManager().isPerformingAction();
        LineMarkTracker.Result<Breakpoint> result = LineMarkTracker.apply(byLine, KIND, changes, area);
        if (result.moved()) {
            rememberDropped(byLine, result.marks());
        }
        NavigableMap<Integer, Breakpoint> revived = revive(result.marks(), changes, undoing);
        if (revived != null) {
            result = new LineMarkTracker.Result<>(revived, true, result.retexted());
        }
        if (result.moved() && idsDiffer(byLine, result.marks())) {
            idsChangedByEdit = true; // a trigger came or went by this edit: those waiting for it are told
        }
        if (result.moved()) {
            // Both the vacated and the new lines need their gutter markers repainted: the document edit
            // already rebuilds those graphics, but with the pre-shift set, so the moved marker would
            // otherwise vanish until the next manual refresh.
            Set<Integer> affected = new HashSet<>(byLine.keySet());
            affected.addAll(result.marks().keySet());
            byLine = result.marks();
            fireChanged();
            onLinesRepaint.accept(affected);
        } else if (result.retexted()) {
            // Only a marked line's own text changed. Typing on such a line does this per keystroke, so the
            // change is reported once and the fresh text is picked up by the next snapshot().
            byLine = result.marks();
            if (!textStale) {
                textStale = true;
                fireChanged();
            }
        }
    }

    /**
     * Pure line-shift arithmetic (no toolkit): breakpoints follow their content as lines are inserted, deleted,
     * joined or rewritten. The rules live in {@link LineMarks#shift}, shared with the other line-pinned
     * marks; this overload has no document text, so a rewritten span of a different length only clamps.
     */
    public static NavigableMap<Integer, Breakpoint> shift(
            NavigableMap<Integer, Breakpoint> current,
            int startLine,
            boolean atLineStart,
            int removedNL,
            int insertedNL,
            int paragraphCount) {
        return LineMarks.shift(current, KIND, startLine, atLineStart, removedNL, insertedNL, paragraphCount, null);
    }

    /**
     * Carries the breakpoints across the narrowing swap: those in the region are rebased onto it, the rest are
     * held aside in whole-document lines until {@link #widen}. Nothing is reported as changed — the
     * breakpoints have not moved in the file, and their region-relative lines must not be persisted.
     */
    @Override
    public void narrow(int start, int end, Runnable swap) {
        int firstLine = area.offsetToPosition(start, Bias.Forward).getMajor();
        int lastLine = area.offsetToPosition(end, Bias.Forward).getMajor();
        Set<Integer> affected = new HashSet<>(byLine.keySet());
        NavigableMap<Integer, Breakpoint> inside = new TreeMap<>();
        LineMarks.Held<Breakpoint> outside = LineMarks.hold(byLine.values(), KIND, firstLine, lastLine, inside);
        runSwap(swap);
        held = outside;
        byLine = inside;
        affected.addAll(byLine.keySet());
        onLinesRepaint.accept(affected);
    }

    /** Puts the held breakpoints back around the region's own, in whole-document lines, and reports the change. */
    @Override
    public void widen(Runnable swap) {
        int regionLines = area.getParagraphs().size();
        Set<Integer> affected = new HashSet<>(byLine.keySet());
        runSwap(swap);
        if (held == null) {
            return;
        }
        byLine = LineMarks.release(held, byLine.values(), KIND, regionLines);
        held = null;
        affected.addAll(byLine.keySet());
        fireChanged();
        onLinesRepaint.accept(affected);
    }

    private void runSwap(Runnable swap) {
        swapping = true;
        try {
            swap.run();
        } finally {
            swapping = false;
        }
    }

    /** How many deleted lines' breakpoints are remembered for an undo / a paste to bring back. */
    private static final int MAX_DROPPED = 32;

    /**
     * Breakpoints whose line was deleted, newest last. Deleting the line drops the breakpoint — but Undo, or
     * pasting a line that was cut to move it, puts the very same text back, and the breakpoint (with its
     * condition and log message) belongs to that text. See {@link #revive}. A paste brings one back only when it
     * is the very next edit after the cut ({@link Dropped#pasteable}); later, only an undo or a redo does, so an
     * unrelated paste of the same text long afterwards does not resurrect an old breakpoint.
     */
    private final ArrayDeque<Dropped> dropped = new ArrayDeque<>();

    /**
     * How long a plain paste (not an undo or a redo) of a dropped breakpoint's line brings it back: a cut, some
     * typing, then the paste moves it; the same text pasted much later is not that line.
     */
    static final long PASTE_REVIVES_NANOS = TimeUnit.MINUTES.toNanos(2);

    /** The clock the paste window is read on. TEST SEAM. */
    private static LongSupplier clock = System::nanoTime;

    /** TEST SEAM — replaces the clock; {@code null} restores {@link System#nanoTime}. */
    public static void clockForTest(java.util.function.@Nullable LongSupplier testClock) {
        clock = testClock != null ? testClock : System::nanoTime;
    }

    /** A dropped breakpoint, and when: a plain insertion brings it back only for a while ({@link #pasteable}). */
    private static final class Dropped {
        final Breakpoint breakpoint;
        final long at = clock.getAsLong();

        Dropped(Breakpoint breakpoint) {
            this.breakpoint = breakpoint;
        }

        boolean pasteable() {
            return clock.getAsLong() - at < PASTE_REVIVES_NANOS;
        }
    }

    /**
     * Remembers the breakpoints of {@code before} that the edit removed. Each survivor accounts for exactly one
     * breakpoint of {@code before}: first the one it is identical to apart from its line, then — for a survivor
     * whose line text the edit also changed — one equal to it apart from line and text. What is left is what the
     * edit deleted. (Matching on line text alone used to let one survivor account for every breakpoint with the
     * same text, so deleting one of two identical lines dropped the other one's settings and id.)
     */
    private void rememberDropped(NavigableMap<Integer, Breakpoint> before, NavigableMap<Integer, Breakpoint> after) {
        if (after.size() >= before.size()) {
            return;
        }
        List<Breakpoint> left = new ArrayList<>(after.values());
        List<Breakpoint> unmatched = new ArrayList<>();
        for (Breakpoint was : before.values()) {
            if (!removeOne(left, was, true)) {
                unmatched.add(was);
            }
        }
        for (Breakpoint was : unmatched) {
            if (!removeOne(left, was, false) && !was.lineText().isEmpty()) {
                dropped.addLast(new Dropped(was));
                if (dropped.size() > MAX_DROPPED) {
                    dropped.removeFirst();
                }
            }
        }
    }

    private static boolean removeOne(List<Breakpoint> left, Breakpoint was, boolean sameText) {
        Breakpoint key = sameText ? was.withLine(0) : was.withLine(0).withLineText("");
        for (var it = left.iterator(); it.hasNext(); ) {
            Breakpoint now = it.next();
            Breakpoint nowKey = sameText ? now.withLine(0) : now.withLine(0).withLineText("");
            if (nowKey.equals(key)) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    /**
     * Puts back the breakpoints of deleted lines that this edit re-inserted: an insertion whose text contains
     * a dropped breakpoint's line, landing on a line that now reads exactly that. Returns the marks with them
     * added, or {@code null} when nothing came back. Typing never matches — the inserted text itself must
     * hold the whole line, which only an undo, a redo or a paste does; a paste only right after the deletion
     * ({@code undoing} is whether the edit is an undo or a redo). A revived breakpoint whose id another breakpoint
     * now has comes back without one, so two never share an id.
     */
    private @Nullable NavigableMap<Integer, Breakpoint> revive(
            NavigableMap<Integer, Breakpoint> marks, List<PlainTextChange> changes, boolean undoing) {
        if (dropped.isEmpty() || changes.size() != 1) {
            return null;
        }
        String inserted = changes.get(0).getInserted();
        if (inserted.indexOf('\n') < 0) {
            return null;
        }
        int first = area.offsetToPosition(Math.min(changes.get(0).getPosition(), area.getLength()), Bias.Forward)
                .getMajor();
        int last = Math.min(area.getParagraphs().size() - 1, first + LineMarks.countNewlines(inserted));
        NavigableMap<Integer, Breakpoint> out = null;
        for (var it = dropped.iterator(); it.hasNext(); ) {
            Dropped entry = it.next();
            Breakpoint was = entry.breakpoint;
            if (!(undoing || entry.pasteable()) || !inserted.contains(was.lineText())) {
                continue;
            }
            for (int line = first; line <= last; line++) {
                NavigableMap<Integer, Breakpoint> current = out == null ? marks : out;
                if (!current.containsKey(line)
                        && LineMarks.snapshotText(area.getParagraph(line).getText())
                                .equals(was.lineText())) {
                    if (out == null) {
                        out = new TreeMap<>(marks);
                    }
                    Breakpoint back = was.withLine(line);
                    if (!back.id().isEmpty() && hasId(current, back.id())) {
                        back = back.withId("");
                    }
                    out.put(line, back);
                    it.remove();
                    break;
                }
            }
        }
        return out;
    }

    private static boolean hasId(NavigableMap<Integer, Breakpoint> marks, String id) {
        for (Breakpoint bp : marks.values()) {
            if (bp.id().equals(id)) {
                return true;
            }
        }
        return false;
    }

    private void fireChanged() {
        if (!restoring) {
            onChanged.run();
            onColumnsChanged.run();
        }
    }

    private String captureLineText(int line) {
        if (line < 0 || line >= area.getParagraphs().size()) {
            return "";
        }
        return area.getParagraph(line).getText().strip();
    }
}
