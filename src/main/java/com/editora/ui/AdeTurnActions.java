package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javafx.stage.Window;

import com.editora.editor.EditorBuffer;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A turn summary's Keep All, Undo and Save All for a chat with no IDE window behind it (an ADE chat): what the IDE
 * does through its buffers and diff viewer, done here through the chat's own change sets and its put-back
 * ({@link AgentSession#putBack}). Review shows the ADE's Diff pane instead (docs/ade-side-panes.md). FX thread.
 */
final class AdeTurnActions {

    /** The name the file reads before a Keep or an Undo run under, off the FX thread. */
    static final String READ_SITE = "AdeTurnActions.read";

    private AdeTurnActions() {}

    /**
     * Keep All: every file the turn changed is reviewed as it is now, so the Diff pane's "Agent changes" drop it.
     * {@code status} hears how many were kept.
     */
    static void keep(AgentSession session, AgentChangeSets.Turn turn, Consumer<String> status) {
        AgentChangeSets changes = session.changes();
        if (changes == null) {
            return;
        }
        List<Path> files = List.copyOf(turn.before().keySet());
        OffFx.then(READ_SITE, () -> textsNow(session, files), answer -> {
            Map<Path, String> now = answer.value();
            if (now == null) {
                status.accept(tr("ade.diff.readFailed"));
                return;
            }
            now.forEach(changes::keep);
            status.accept(tr("ade.diff.keptFiles", now.size()));
        });
    }

    /**
     * Undo: after the question the IDE asks (naming the later turns whose changes go too), every file the turn
     * changed is put back as it was before it. A file the turn created is left, as the IDE leaves it.
     */
    static void revert(
            AgentSession session, AgentChangeSets.Turn turn, @Nullable Window owner, Consumer<String> status) {
        AgentChangeSets changes = session.changes();
        List<Integer> later = changes == null ? List.of() : changes.laterTurnsTouching(turn);
        if (!Confirm.ask(owner, revertQuestion(turn, later))) {
            return;
        }
        int created = (int) turn.before().values().stream()
                .filter(java.util.Objects::isNull)
                .count();
        List<Path> files = turn.before().entrySet().stream()
                .filter(e -> e.getValue() != null)
                .map(Map.Entry::getKey)
                .toList();
        OffFx.then(READ_SITE, () -> textsNow(session, files), answer -> {
            Map<Path, String> now = answer.value();
            if (now == null) {
                status.accept(tr("ade.diff.readFailed"));
                return;
            }
            AtomicInteger reverted = new AtomicInteger();
            AtomicInteger pending = new AtomicInteger(1);
            // What was not put back, each naming its file: the count alone read as the whole turn undone
            // (ADE review round 2, D2).
            Queue<String> failures = new ConcurrentLinkedQueue<>();
            Runnable done = () -> {
                if (pending.decrementAndGet() == 0) {
                    String said = created == 0
                            ? tr("ade.turn.reverted", reverted.get())
                            : tr("ade.turn.revertedCreated", reverted.get(), created);
                    status.accept(failures.isEmpty() ? said : said + " " + String.join(" ", failures));
                }
            };
            for (Map.Entry<Path, String> e : now.entrySet()) {
                String before = turn.before().get(e.getKey());
                if (before == null || before.equals(e.getValue())) {
                    continue;
                }
                pending.incrementAndGet();
                CompletableFuture<@Nullable String> put = session.putBack(e.getKey(), e.getValue(), before);
                Path file = e.getKey();
                put.thenAccept(failure -> {
                    if (failure == null) {
                        reverted.incrementAndGet();
                    } else {
                        failures.add(naming(file, failure));
                    }
                    done.run();
                });
            }
            done.run();
        });
    }

    /**
     * The Undo question of an ADE chat's turn: the IDE's, in words that are true here. The put-back writes a file no
     * window has open to disk (with a Local History copy first); the IDE's said "nothing is saved", which it was not
     * (ADE review round 2, D4).
     */
    static Confirm.Question revertQuestion(AgentChangeSets.Turn turn, List<Integer> later) {
        String message = tr("ade.turn.revertConfirm", turn.agent(), turn.fileCount());
        if (!later.isEmpty()) {
            message += " "
                    + tr(
                            "agent.changes.revertLater",
                            later.size(),
                            later.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(", ")));
        }
        return new Confirm.Question(tr("agent.changes.revertTitle"), null, message, tr("agent.changes.revertTurn"));
    }

    /** {@code failure} as said of {@code file}: its own words when they name the file, else the file's name first. */
    static String naming(Path file, String failure) {
        String name = String.valueOf(file.getFileName());
        return failure.contains(name) ? failure : name + ": " + failure;
    }

    /**
     * Save All: an ADE chat's agent writes a closed file to disk itself, so only the files an IDE window shows can
     * be unsaved; each is saved by its window ({@code save}).
     */
    static void save(
            AgentChangeSets.Turn turn,
            java.util.function.Function<Path, @Nullable EditorBuffer> openBuffer,
            java.util.function.Function<EditorBuffer, CompletableFuture<Boolean>> save,
            Consumer<String> status) {
        AgentTurnSaves.save(turn.before().keySet(), openBuffer, save, status);
    }

    /** Each file's text now (an open buffer's, else the disk's); a file gone since reads as "". Off the FX thread. */
    static Map<Path, String> textsNow(AgentSession session, List<Path> files) throws Exception {
        Map<Path, String> out = new java.util.LinkedHashMap<>();
        for (Path file : files) {
            String text = session.textNow(file);
            out.put(file, text == null ? "" : text);
        }
        return out;
    }
}
