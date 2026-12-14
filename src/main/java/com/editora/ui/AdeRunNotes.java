package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What a chat's agent is told about the run configurations the user started from the Run pane (docs/ade-side-panes.md,
 * "Run"): each start is an {@link Entry} of its folder, and the next prompt a chat in that folder sends carries a note
 * of each one whose state changed since that chat was last told (starting, running with its process id and where its
 * output goes, stopped with its exit code). So the agent knows the app runs, does not start a second copy, and reads
 * its output where it is; and it hears when it stops. FX thread.
 */
final class AdeRunNotes {

    /** Where a run is in its life. */
    enum Phase {
        /** Its before-launch step or build runs; no program yet. */
        STARTING,
        /** Its program runs. */
        RUNNING,
        /** It ended, or never started. */
        ENDED
    }

    /**
     * A run's state now: its phase, its process id while it runs (0 when there is none to name: a Terminal tab's), and
     * its exit code once known.
     */
    record State(Phase phase, long pid, @Nullable Integer exit) {

        static State starting() {
            return new State(Phase.STARTING, 0, null);
        }

        static State running(long pid) {
            return new State(Phase.RUNNING, pid, null);
        }

        static State ended(@Nullable Integer exit) {
            return new State(Phase.ENDED, 0, exit);
        }
    }

    /**
     * One configuration started from the Run pane: its name and kind, the folder it runs for, where it runs in words
     * ({@code ade.runNotes.where*}), and its state, read each time a prompt is sent.
     */
    record Entry(String name, String kind, Path folder, String where, Supplier<State> state) {}

    /** At most this many runs are kept: the oldest ended ones go first. */
    static final int KEEP = 32;

    private final List<Entry> entries = new ArrayList<>();

    /** Per chat id, the phase each entry had when that chat was last told of it. */
    private final Map<String, Map<Entry, Phase>> told = new HashMap<>();

    /** A configuration was started from the Run pane. */
    void started(Entry entry) {
        entries.add(entry);
        while (entries.size() > KEEP) {
            Entry gone = entries.stream()
                    .filter(e -> e.state().get().phase() == Phase.ENDED)
                    .findFirst()
                    .orElse(entries.getFirst());
            entries.remove(gone);
            told.values().forEach(m -> m.remove(gone));
        }
    }

    /**
     * The note chat {@code chatId}, working in {@code folder}, sends with its next prompt: a heading and a line for each
     * run of the folder whose phase changed since the chat was last told; null when there is nothing new. Marks what it
     * says as told, so call it only when the prompt goes.
     */
    @Nullable
    String noteFor(String chatId, @Nullable Path folder) {
        if (folder == null || entries.isEmpty()) {
            return null;
        }
        Path key = folder.toAbsolutePath().normalize();
        Map<Entry, Phase> heard = told.computeIfAbsent(chatId, k -> new IdentityHashMap<>());
        List<String> lines = new ArrayList<>();
        for (Entry e : entries) {
            if (!e.folder().toAbsolutePath().normalize().equals(key)) {
                continue;
            }
            State now = e.state().get();
            if (heard.get(e) == now.phase()) {
                continue;
            }
            heard.put(e, now.phase());
            lines.add(line(e, now));
        }
        if (lines.isEmpty()) {
            return null;
        }
        return tr("ade.runNotes.heading") + "\n" + String.join("\n", lines);
    }

    /** One run's line. Pure. */
    static String line(Entry e, State now) {
        return switch (now.phase()) {
            case STARTING -> tr("ade.runNotes.starting", e.name(), e.kind(), e.where());
            case RUNNING ->
                now.pid() > 0
                        ? tr("ade.runNotes.running", e.name(), e.kind(), e.where(), now.pid())
                        : tr("ade.runNotes.runningNoPid", e.name(), e.kind(), e.where());
            case ENDED -> {
                Integer exit = now.exit();
                yield exit == null
                        ? tr("ade.runNotes.ended", e.name(), e.kind())
                        : tr("ade.runNotes.endedCode", e.name(), e.kind(), exit);
            }
        };
    }

    /** The state of a run the ADE started itself: its process, alive or ended with its exit code. */
    static Supplier<State> ofProcess(Process p) {
        return () -> p.isAlive() ? State.running(p.pid()) : State.ended(exitOf(p));
    }

    private static @Nullable Integer exitOf(Process p) {
        try {
            return p.exitValue();
        } catch (IllegalThreadStateException e) {
            return null;
        }
    }

    /**
     * The state of a run an IDE window's Run console started: the first program {@code program} shows is the run's,
     * and the run has ended once that program is gone (or another one runs); a configuration that runs in a Terminal
     * tab runs while {@code inTerminal} says so (no process id). Before either, the console is {@code busy} with the
     * before-launch step or build, or, for {@code graceNanos} after the start (the save before a launch runs off the
     * FX thread), about to be. {@code gone} says the window closed. {@code clock} reads nanoseconds.
     */
    static Supplier<State> ofIdeRun(
            Supplier<@Nullable Process> program,
            java.util.function.BooleanSupplier inTerminal,
            java.util.function.BooleanSupplier busy,
            java.util.function.BooleanSupplier gone,
            java.util.function.LongSupplier clock,
            long graceNanos) {
        long since = clock.getAsLong();
        Process[] seen = {null};
        boolean[] terminal = {false};
        return () -> {
            if (terminal[0] || (seen[0] == null && !gone.getAsBoolean() && inTerminal.getAsBoolean())) {
                terminal[0] = true;
                return !gone.getAsBoolean() && inTerminal.getAsBoolean() ? State.running(0) : State.ended(null);
            }
            Process p = gone.getAsBoolean() ? null : program.get();
            Process first = seen[0];
            if (first == null) {
                if (p != null) {
                    seen[0] = p;
                    return State.running(p.pid());
                }
                boolean waiting =
                        !gone.getAsBoolean() && (busy.getAsBoolean() || clock.getAsLong() - since < graceNanos);
                return waiting ? State.starting() : State.ended(null);
            }
            if (p == first && first.isAlive()) {
                return State.running(first.pid());
            }
            return State.ended(first.isAlive() ? null : exitOf(first));
        };
    }

    /** The runs kept (tests). */
    List<Entry> entries() {
        return List.copyOf(entries);
    }
}
