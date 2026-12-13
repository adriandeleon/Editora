package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/**
 * What agents changed, turn by turn: before an agent's first write to a file in a turn, the file's text then (null
 * for a file the write created). An AI Agent turn is one prompt and its answer; MCP edits have no turns, so they
 * are grouped until {@link #MCP_QUIET_MILLIS} pass without one. The newest {@link #KEPT} turns are kept, in memory
 * only, and together they hold at most {@link #BUDGET_CHARS} of text: past it the oldest turns go first. Thread-safe:
 * an ACP write to a closed file is recorded on the agent's thread.
 */
final class AgentChangeSets {

    /** How long without an MCP edit ends the MCP agent's current turn. */
    static final long MCP_QUIET_MILLIS = 120_000;

    /** How many turns are kept. */
    static final int KEPT = 20;

    /**
     * How much text the kept turns and the reviewed texts may hold together, in chars: 32 Mi chars, 64 MB as UTF-16.
     * One turn could hold up to 16 MB per file it wrote, times {@link #KEPT} turns (MCP review 2026-11-29, finding
     * 37). Past it the oldest turns are dropped, as past {@link #KEPT}; the turn being written to is always kept.
     */
    static final long BUDGET_CHARS = 32L * 1024 * 1024;

    /** The file texts before turn {@code number} of {@code agent} first wrote them, in the order written. */
    record Turn(int number, String agent, long startedAt, Map<Path, @Nullable String> before) {
        int fileCount() {
            return before.size();
        }
    }

    /** Hears a turn's first write to a file whose text before it is known: the turn, the file, that text. */
    interface FirstWrite {
        void before(Turn turn, Path file, String text);
    }

    private volatile @Nullable FirstWrite onFirstWrite;

    /** Who hears each turn's first write to an open file (the window, for a Local History label). */
    void setOnFirstWrite(@Nullable FirstWrite listener) {
        this.onFirstWrite = listener;
    }

    private final LongSupplier clock;
    private final long budgetChars;
    /** The chars the kept turns' before-texts and {@link #reviewed} hold now. */
    private long heldChars;

    private final Deque<Turn> turns = new ArrayDeque<>();
    private int next = 1;
    private @Nullable Turn acp;
    private @Nullable Turn mcp;
    private long lastMcpEdit;

    AgentChangeSets(LongSupplier clock) {
        this(clock, BUDGET_CHARS);
    }

    /** As {@link #AgentChangeSets(LongSupplier)}, holding at most {@code budgetChars} of text (a test seam). */
    AgentChangeSets(LongSupplier clock, long budgetChars) {
        this.clock = clock;
        this.budgetChars = budgetChars;
    }

    /** An AI Agent turn begins (a prompt is sent); returns its number. */
    synchronized int beginTurn(String agent) {
        Turn t = start(agent);
        acp = t;
        return t.number();
    }

    /** The AI Agent turn ended; the files it changed, or none. */
    synchronized @Nullable Turn endTurn() {
        Turn done = acp;
        acp = null;
        return done == null || done.before().isEmpty() ? null : done;
    }

    /**
     * Before an AI Agent write to {@code file}: its text then (null: it did not exist). {@code label}: tell
     * {@link #setOnFirstWrite} (a write to a closed file keeps its own Local History row, so it does not).
     */
    synchronized void beforeAgentWrite(Path file, @Nullable String text, boolean label) {
        Turn t = acp;
        if (t == null) {
            t = acp = start("AI Agent"); // a write outside a prompt (none should come): still recorded
        }
        if (remember(t, file, text) && label && text != null) {
            firstWrite(t, file, text);
        }
    }

    /** Before an MCP edit of {@code file} by {@code agent}: its text then. */
    synchronized void beforeMcpEdit(String agent, Path file, String text) {
        long now = clock.getAsLong();
        Turn t = mcp;
        if (t == null || now - lastMcpEdit > MCP_QUIET_MILLIS || !t.agent().equals(agent)) {
            t = mcp = start(agent);
        }
        lastMcpEdit = now;
        if (remember(t, file, text)) {
            firstWrite(t, file, text);
        }
    }

    /** A terminal Claude Code's current turn, by its session id (from its hooks). */
    private final Map<String, Turn> terminal = new java.util.HashMap<>();

    /**
     * Before a terminal Claude Code session ({@code session}) writes {@code file}: its text then (null: it does not
     * exist yet). The session's turn lasts until {@link #endTerminalTurn}.
     */
    synchronized void beforeTerminalWrite(String agent, String session, Path file, @Nullable String text) {
        Turn t = terminal.get(session);
        if (t == null || !turns.contains(t)) {
            t = start(agent);
            terminal.put(session, t);
        }
        if (remember(t, file, text) && text != null) {
            firstWrite(t, file, text);
        }
    }

    /** The terminal session's turn ended; the files it changed, or none. */
    synchronized @Nullable Turn endTerminalTurn(String session) {
        Turn done = terminal.remove(session);
        return done == null || done.before().isEmpty() ? null : copy(done);
    }

    /**
     * The numbers of the turns after {@code turn} that changed one of its files, oldest first: reverting {@code turn}
     * puts its files back as they were before it, so it takes their changes back too.
     */
    synchronized List<Integer> laterTurnsTouching(Turn turn) {
        List<Integer> out = new ArrayList<>();
        for (java.util.Iterator<Turn> it = turns.descendingIterator(); it.hasNext(); ) { // oldest first
            Turn t = it.next();
            if (t.number() > turn.number() && t.before().keySet().stream().anyMatch(turn.before()::containsKey)) {
                out.add(t.number());
            }
        }
        return out;
    }

    /** The turns that changed files, newest first. */
    synchronized List<Turn> turns() {
        List<Turn> out = new ArrayList<>();
        for (Turn t : turns) {
            if (!t.before().isEmpty()) {
                out.add(copy(t));
            }
        }
        return out;
    }

    /**
     * What you saw of each file the last time you reviewed agent changes: its text as the review opened. Kept for the
     * files of the turns kept, in memory only.
     */
    private final Map<Path, String> reviewed = new HashMap<>();

    private volatile @Nullable Runnable onChanged;

    /**
     * A counter of writes and keeps: each file's last agent write and last keep take the next number, so a write after
     * a keep is told from a keep after a write without reading any text ({@link #toReview}).
     */
    private long ticks;

    private final Map<Path, Long> lastWrite = new HashMap<>();
    private final Map<Path, Long> lastKeep = new HashMap<>();

    /**
     * Who hears that what is left to review may have changed: an agent wrote a file, or a change was kept. Called on
     * the thread that changed it, holding this object's lock: the listener only schedules its work.
     */
    void setOnChanged(@Nullable Runnable listener) {
        this.onChanged = listener;
    }

    /**
     * Files were put back at the user's asking (a hunk's or a turn's Undo, a rewind): what is left to review, and the
     * counts shown from it, may have changed. Tells {@link #setOnChanged}'s listener.
     */
    synchronized void filesPutBack() {
        changed();
    }

    /**
     * Others who hear the same as {@link #setOnChanged}'s listener, which belongs to the chat (the header, the Diff
     * pane): the ADE rail's Diff badge (P7). Same thread and lock; each only schedules its work.
     */
    private final java.util.List<Runnable> watchers = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Adds a watcher of what is left to review; see {@link #watchers}. */
    void addWatcher(Runnable watcher) {
        watchers.add(watcher);
    }

    /** Removes a watcher {@link #addWatcher} added. */
    void removeWatcher(Runnable watcher) {
        watchers.remove(watcher);
    }

    private void changed() {
        Runnable listener = onChanged;
        if (listener != null) {
            listener.run();
        }
        for (Runnable w : watchers) {
            w.run();
        }
    }

    /**
     * Keeps agent changes to {@code file}: {@code baseline} is its text as you have now reviewed it (some of the
     * agent's changes taken into it, or all of them). A file no kept turn wrote has nothing to keep.
     */
    synchronized void keep(Path file, String baseline) {
        boolean written = false;
        for (Turn t : turns) {
            written |= t.before().containsKey(file);
        }
        if (!written) {
            return;
        }
        String old = reviewed.put(file, baseline);
        heldChars += baseline.length() - (old == null ? 0 : old.length());
        lastKeep.put(file, ++ticks);
        trim(null);
        changed();
    }

    /** A review of agent changes opened showing these files as these texts: they are what you have seen. */
    synchronized void markReviewed(Map<Path, String> texts) {
        for (Map.Entry<Path, String> e : texts.entrySet()) {
            String old = reviewed.put(e.getKey(), e.getValue());
            heldChars += e.getValue().length() - (old == null ? 0 : old.length());
            lastKeep.put(e.getKey(), ++ticks);
        }
        trim(null);
        changed();
    }

    /**
     * The files agents changed after you last reviewed them, each with the text to compare against: the text you
     * last reviewed, or, for a file you never reviewed, its text before the first kept turn that wrote it (null: that
     * turn created it). Files in the order first written; a file that has not changed since is the caller's to drop.
     */
    synchronized Map<Path, @Nullable String> sinceReview() {
        Map<Path, @Nullable String> out = new LinkedHashMap<>();
        for (java.util.Iterator<Turn> it = turns.descendingIterator(); it.hasNext(); ) { // oldest first
            for (Map.Entry<Path, @Nullable String> e : it.next().before().entrySet()) {
                if (!out.containsKey(e.getKey())) {
                    out.put(e.getKey(), reviewed.containsKey(e.getKey()) ? reviewed.get(e.getKey()) : e.getValue());
                }
            }
        }
        return out;
    }

    /**
     * The files the kept turns wrote, each with its text before the first of them that wrote it (null: that turn
     * created it), in the order first written: what Left behind compares each file with (T8 of
     * docs/ade-ide-tools.md). Unlike {@link #sinceReview}, what you kept or reviewed does not move it.
     */
    synchronized Map<Path, @Nullable String> sessionBefore() {
        Map<Path, @Nullable String> out = new LinkedHashMap<>();
        for (java.util.Iterator<Turn> it = turns.descendingIterator(); it.hasNext(); ) { // oldest first
            for (Map.Entry<Path, @Nullable String> e : it.next().before().entrySet()) {
                if (!out.containsKey(e.getKey())) {
                    out.put(e.getKey(), e.getValue());
                }
            }
        }
        return out;
    }

    /**
     * How many files the kept turns wrote since you last kept or reviewed them: the ADE rail's Diff badge (P7 of
     * docs/ade-redesign-proposals-2026-12-12.md). Read from counters, never from any text, so it is cheap to ask after
     * every write. A file you kept part of counts as kept; the Diff pane lists what is left of it.
     */
    synchronized int toReview() {
        java.util.Set<Path> files = new java.util.HashSet<>();
        for (Turn t : turns) {
            files.addAll(t.before().keySet());
        }
        int n = 0;
        for (Path file : files) {
            Long kept = lastKeep.get(file);
            Long written = lastWrite.get(file);
            if (kept == null || (written != null && written > kept)) {
                n++;
            }
        }
        return n;
    }

    /** Turn {@code number} as it is kept now, or null once it was dropped (or changed no file). */
    synchronized @Nullable Turn turn(int number) {
        for (Turn t : turns) {
            if (t.number() == number && !t.before().isEmpty()) {
                return copy(t);
            }
        }
        return null;
    }

    /** The newest turn that changed files, or null. */
    synchronized @Nullable Turn latest() {
        List<Turn> all = turns();
        return all.isEmpty() ? null : all.get(0);
    }

    private Turn start(String agent) {
        Turn t = new Turn(next++, agent, clock.getAsLong(), new LinkedHashMap<>());
        turns.addFirst(t);
        while (turns.size() > KEPT) {
            drop(turns.removeLast());
        }
        return t;
    }

    /**
     * Drops the oldest turns while more than {@link #budgetChars} is held, never {@code keep} (the turn being written
     * to) and never the newest turn.
     */
    private void trim(@Nullable Turn keep) {
        while (heldChars > budgetChars && turns.size() > 1) {
            Turn oldest = turns.peekLast();
            if (oldest == keep) {
                break; // the turn being written is the oldest: nothing older is left to drop
            }
            drop(turns.removeLast());
        }
    }

    /** Forgets {@code dropped}, which has left {@link #turns}: its texts, and what you reviewed of its files. */
    private void drop(Turn dropped) {
        for (Map.Entry<Path, @Nullable String> e : dropped.before().entrySet()) {
            heldChars -= length(e.getValue());
            Path file = e.getKey();
            if (turns.stream().noneMatch(kept -> kept.before().containsKey(file))) {
                heldChars -= length(reviewed.remove(file)); // what no kept turn wrote has nothing to compare against
                lastWrite.remove(file);
                lastKeep.remove(file);
            }
        }
        if (dropped == acp) {
            acp = null;
        }
        if (dropped == mcp) {
            mcp = null;
        }
        terminal.values().remove(dropped); // a terminal session still running starts a new turn
    }

    private static long length(@Nullable String text) {
        return text == null ? 0 : text.length();
    }

    /** Keeps {@code text} as {@code file}'s text before {@code t}; true on the turn's first write to it. */
    private boolean remember(Turn t, Path file, @Nullable String text) {
        lastWrite.put(file, ++ticks);
        changed(); // a write: what is left to review may have changed, first write or not
        if (t.before().containsKey(file)) {
            return false;
        }
        t.before().put(file, text); // only the first write of the turn: what the file was before the turn
        heldChars += length(text);
        trim(t);
        return true;
    }

    private void firstWrite(Turn t, Path file, String text) {
        FirstWrite listener = onFirstWrite;
        if (listener != null) {
            listener.before(t, file, text);
        }
    }

    /** How a turn is named in a picker and in Local History: "Turn 3 · Claude Code". */
    static String name(Turn t) {
        return Messages.tr("agent.changes.turnName", t.number(), t.agent());
    }

    private static Turn copy(Turn t) {
        return new Turn(
                t.number(), t.agent(), t.startedAt(), Collections.unmodifiableMap(new LinkedHashMap<>(t.before())));
    }
}
