package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;

import com.editora.editops.LineEndings;
import org.jspecify.annotations.Nullable;

/**
 * What Rewind to here needs to know about one chat's turns (docs/ade-transcript.md, "Rewind to here"): which turn of
 * the change sets ({@link AgentChangeSets}) each prompt started, when it ran, the files it changed, and a hash of
 * each file as the agent left it, so a rewind can tell a file edited since from one it can put back cleanly. The
 * change sets keep the texts; this keeps no text, only paths and hashes, for the newest {@link #KEPT} turns.
 *
 * <p>Thread-safe: turns begin and end on the FX thread, the hashes arrive from the turn summary's off-FX read.
 */
final class AgentRewindBook {

    /** How many turns are kept: more than the change sets keep, so a turn they dropped still names its files. */
    static final int KEPT = 100;

    /** One turn of the chat: started by prompt {@code promptTurn} (the transcript's number), as change-set turn. */
    static final class Mark {
        final int promptTurn;
        final int changeTurn;
        final long startedAt;
        private long endedAt;
        /** The files the turn changed, each with whether the turn created it. */
        private final Map<Path, Boolean> files = new LinkedHashMap<>();
        /** Each changed file's hash as the agent left it; completes empty when it could not be read. */
        final CompletableFuture<Map<Path, Long>> after = new CompletableFuture<>();

        private boolean rewound;

        Mark(int promptTurn, int changeTurn, long startedAt) {
            this.promptTurn = promptTurn;
            this.changeTurn = changeTurn;
            this.startedAt = startedAt;
        }

        /** When the turn ended, or {@link Long#MAX_VALUE} while it runs. */
        synchronized long endedAt() {
            return endedAt == 0 ? Long.MAX_VALUE : endedAt;
        }

        /** The files the turn changed, in the order written, each with whether the turn created it. */
        synchronized Map<Path, Boolean> files() {
            return Collections.unmodifiableMap(new LinkedHashMap<>(files));
        }

        synchronized boolean rewound() {
            return rewound;
        }
    }

    private final LongSupplier clock;
    private final Deque<Mark> marks = new ArrayDeque<>();
    private @Nullable Mark running;

    AgentRewindBook(LongSupplier clock) {
        this.clock = clock;
    }

    /** Prompt {@code promptTurn} began change-set turn {@code changeTurn}. */
    synchronized void begin(int promptTurn, int changeTurn) {
        Mark m = new Mark(promptTurn, changeTurn, clock.getAsLong());
        marks.addLast(m);
        running = m;
        while (marks.size() > KEPT) {
            marks.removeFirst();
        }
    }

    /**
     * The running turn ended having changed {@code before}'s files (the change-set turn's texts before it; null:
     * created). Returns its mark, whose {@link Mark#after} the caller completes; null when no turn was running.
     */
    synchronized @Nullable Mark end(Map<Path, @Nullable String> before) {
        Mark m = running;
        running = null;
        if (m == null) {
            return null;
        }
        synchronized (m) {
            m.endedAt = clock.getAsLong();
            for (Map.Entry<Path, @Nullable String> e : before.entrySet()) {
                m.files.put(e.getKey(), e.getValue() == null);
            }
        }
        if (before.isEmpty()) {
            m.after.complete(Map.of());
        }
        return m;
    }

    /** The mark of prompt {@code promptTurn}, or null when it started no turn this book kept. */
    synchronized @Nullable Mark mark(int promptTurn) {
        for (Mark m : marks) {
            if (m.promptTurn == promptTurn) {
                return m;
            }
        }
        return null;
    }

    /** The prompt turn that began change-set turn {@code changeTurn}, or 0 when this book kept none. */
    synchronized int promptTurnOf(int changeTurn) {
        for (Mark m : marks) {
            if (m.changeTurn == changeTurn) {
                return m.promptTurn;
            }
        }
        return 0;
    }

    /** The marks of prompt {@code promptTurn} and every later one not rewound yet, newest first. */
    synchronized List<Mark> from(int promptTurn) {
        List<Mark> out = new ArrayList<>();
        for (java.util.Iterator<Mark> it = marks.descendingIterator(); it.hasNext(); ) {
            Mark m = it.next();
            if (m.promptTurn >= promptTurn && !m.rewound()) {
                out.add(m);
            }
        }
        return out;
    }

    /**
     * The marks of the turns that changed {@code file}, the oldest first, rewound or not: a file's history by turn
     * (T3 of docs/ade-ide-tools.md). Paths are compared absolute and normalized.
     */
    synchronized List<Mark> touching(Path file) {
        Path wanted = file.toAbsolutePath().normalize();
        List<Mark> out = new ArrayList<>();
        for (Mark m : marks) {
            for (Path p : m.files().keySet()) {
                if (p.toAbsolutePath().normalize().equals(wanted)) {
                    out.add(m);
                    break;
                }
            }
        }
        return out;
    }

    /** Every file the kept turns changed, absolute and normalized: the Diff pane's rows that get History (T3). */
    synchronized java.util.Set<Path> files() {
        java.util.Set<Path> out = new java.util.HashSet<>();
        for (Mark m : marks) {
            for (Path p : m.files().keySet()) {
                out.add(p.toAbsolutePath().normalize());
            }
        }
        return out;
    }

    /**
     * Whether {@code m} created {@code file} (compared as {@link #touching} compares), false when it only changed it or
     * never touched it.
     */
    static boolean created(Mark m, Path file) {
        Path wanted = file.toAbsolutePath().normalize();
        for (Map.Entry<Path, Boolean> e : m.files().entrySet()) {
            if (e.getKey().toAbsolutePath().normalize().equals(wanted)) {
                return e.getValue();
            }
        }
        return false;
    }

    /** The prompt turns that can be rewound to now (kept, not rewound), newest first. */
    synchronized List<Integer> rewindable() {
        List<Integer> out = new ArrayList<>();
        for (java.util.Iterator<Mark> it = marks.descendingIterator(); it.hasNext(); ) {
            Mark m = it.next();
            if (!m.rewound()) {
                out.add(m.promptTurn);
            }
        }
        return out;
    }

    /** Marks {@code rewound} as rewound: they are not offered again. */
    static void markRewound(List<Mark> rewound) {
        for (Mark m : rewound) {
            synchronized (m) {
                m.rewound = true;
            }
        }
    }

    /** A 64-bit FNV-1a hash of {@code text} with its line endings as LF: equal for the same text however it ends. */
    static long hash(String text) {
        String lf = LineEndings.toLf(text);
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < lf.length(); i++) {
            h ^= lf.charAt(i);
            h *= 0x100000001b3L;
        }
        return h;
    }
}
