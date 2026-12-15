package com.editora.ui;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.editora.dap.DapModels;
import com.editora.project.DebugModel;
import com.editora.project.FolderDebugger;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE window shows of its folders' debug stops (docs/ade-debugger.md §2e): each new stop of a session puts one
 * Paused card in the transcript of every live chat working in that folder (the chat whose agent started it among them,
 * shown or not), and the sidebar marks the chats whose folder has a paused session. It hears every folder's debugger
 * ({@link FolderDebugger#watchEvery}); that is a list walk per debug event and nothing otherwise. FX thread.
 */
final class AdeDebugStops {

    /**
     * A live chat: its id, the folder it works in (null: none), its transcript, and who its agent's debug sessions are
     * started by (null: its agent has not asked for the folder yet).
     */
    record Chat(
            String id,
            @Nullable Path folder,
            TranscriptModel transcript,
            @Nullable String debugStarter) {
        Chat(String id, @Nullable Path folder, TranscriptModel transcript) {
            this(id, folder, transcript, null);
        }
    }

    private final Supplier<List<Chat>> chats;
    private final Consumer<Set<String>> paused;

    /** What runs when a session ended: the idle release looks again, as a chat may be released now. */
    private Runnable ended = () -> {};

    /** The last stop each session was told at, so a stop makes one card however many changes follow it. */
    private final Map<DebugModel, Long> told = new WeakHashMap<>();

    private Set<String> pausedNow = Set.of();
    private @Nullable Runnable unwatch;

    /**
     * Hears the folder debuggers: {@code chats} lists the window's live chats, {@code paused} hears the ids of those
     * whose folder has a paused session each time that set changes.
     */
    AdeDebugStops(Supplier<List<Chat>> chats, Consumer<Set<String>> paused) {
        this.chats = chats;
        this.paused = paused;
        this.unwatch = FolderDebugger.watchEvery(this::changed);
    }

    /** Sets what runs when a session ended. */
    void setOnEnded(Runnable ended) {
        this.ended = ended;
    }

    /** A folder's debugger changed: a new stop gets its cards, and the sidebar's paused chats are counted again. */
    void changed(FolderDebugger debugger) {
        Path root = debugger.root().toAbsolutePath().normalize();
        List<Chat> live = chats.get();
        DebugModel gone = debugger.lastEnded();
        if (gone != null) {
            if (gone.forgotten()) {
                tellForgotten(gone, root, live);
            }
            ended.run();
        }
        for (DebugModel m : debugger.sessions()) {
            long stop = m.stopStamp();
            if (!"SUSPENDED".equals(m.state()) || m.frames().isEmpty() || told.getOrDefault(m, 0L) >= stop) {
                continue;
            }
            told.put(m, stop);
            TranscriptEvent.Paused card = card(m, root);
            for (Chat c : live) {
                if (root.equals(c.folder())) {
                    c.transcript().add(card);
                }
            }
        }
        boolean any = debugger.sessions().stream().anyMatch(m -> "SUSPENDED".equals(m.state()));
        Set<String> next = new HashSet<>(pausedNow);
        for (Chat c : live) {
            if (root.equals(c.folder())) {
                if (any) {
                    next.add(c.id());
                } else {
                    next.remove(c.id());
                }
            }
        }
        if (!next.equals(pausedNow)) {
            pausedNow = Set.copyOf(next);
            paused.accept(pausedNow);
        }
    }

    /**
     * {@code m} ended paused with nobody looking (decision 8): a line in the chat whose agent started it, else in each
     * chat working in the folder.
     */
    private static void tellForgotten(DebugModel m, Path root, List<Chat> live) {
        TranscriptEvent.Line line =
                new TranscriptEvent.Line(tr("ade.debug.forgotten", m.label(), FolderDebugger.forgetMinutes()));
        List<Chat> its =
                live.stream().filter(c -> m.starter().equals(c.debugStarter())).toList();
        for (Chat c : its.isEmpty()
                ? live.stream().filter(c -> root.equals(c.folder())).toList()
                : its) {
            c.transcript().add(line);
        }
    }

    /** The Paused card of {@code m}'s stop: the top frame relative to {@code root}. */
    static TranscriptEvent.Paused card(DebugModel m, Path root) {
        DapModels.StackFrameInfo top = m.frames().get(0);
        Path file = top.file();
        String where = "";
        if (file != null) {
            Path abs = file.toAbsolutePath().normalize();
            String name = abs.startsWith(root) ? root.relativize(abs).toString().replace('\\', '/') : abs.toString();
            where = top.line() < 0 ? name : name + ":" + (top.line() + 1);
        }
        String shortWhere =
                file == null ? "" : String.valueOf(file.getFileName()) + (top.line() < 0 ? "" : ":" + (top.line() + 1));
        String log =
                shortWhere.isEmpty() ? tr("ade.debug.logLineNoFile", top.name()) : tr("ade.debug.logLine", shortWhere);
        return new TranscriptEvent.Paused(m.stopReason(), where.isEmpty() ? top.name() : where, top.name(), log);
    }

    /** The chats whose folder has a paused session now (tests). */
    Set<String> paused() {
        return pausedNow;
    }

    /** Stops hearing the debuggers: the window closed. */
    void dispose() {
        Runnable stop = unwatch;
        unwatch = null;
        if (stop != null) {
            stop.run();
        }
    }
}
