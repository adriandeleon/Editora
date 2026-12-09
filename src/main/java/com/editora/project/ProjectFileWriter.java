package com.editora.project;

import java.io.IOException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import org.jspecify.annotations.Nullable;

/**
 * Writes an agent's whole-file text to a file no editor buffer takes it into (ADE M2 §5): the no-buffer half of
 * the agent write path, out of {@code AgentSession.writeClosedFile} so a folder with no window writes the same way.
 *
 * <ol>
 *   <li>the text the agent last read ({@link ServedText}) must still be what is on disk, else the write is refused
 *       and the agent reads again;
 *   <li>the text it replaces is kept in Local History first, durably, or the write does not happen;
 *   <li>the bytes keep the file's charset, byte-order mark and line endings ({@link AgentFileWrites#plan}), and
 *       replace the file only if it is still what was read, inside the path's {@link DocumentWriteSequencer} ticket,
 *       after asking (on the FX thread) whether a window has opened the file meanwhile.
 * </ol>
 *
 * <p>What a window holding the file means is the caller's {@link OpenBuffers} choice: an agent chat in a window
 * routes an open file to its buffer, so a buffer opened meanwhile refuses ({@link OpenBuffers#REFUSE}); the
 * windowless bridge writes under a clean buffer and reloads it, and refuses a dirty one
 * ({@link OpenBuffers#RELOAD_CLEAN}). Recording the change in a turn's change set and showing it are the caller's.
 */
public final class ProjectFileWriter {

    /** How a window holds the file when the write is about to happen. */
    public enum Held {
        /** No window has it open. */
        NONE,
        /** Open with no unsaved changes. */
        CLEAN,
        /** Open with unsaved changes. */
        DIRTY
    }

    /** What to do when a window holds the file at the write. */
    public enum OpenBuffers {
        /** Refuse: the caller routes open files to their buffer, so one opened meanwhile means "read again". */
        REFUSE,
        /** Write under a clean buffer and reload it; refuse a dirty one (its unsaved text would be lost). */
        RELOAD_CLEAN
    }

    /** The editor's buffers, asked and told on the FX thread. */
    public interface Buffers {
        /** How any window holds {@code file}. FX thread. */
        Held held(Path file);

        /** Reloads the clean buffer of {@code file} from the disk, in every window that has one. FX thread. */
        default void reloadClean(Path file) {}

        /**
         * {@code file} now holds {@code text} (as the agent was shown it): a windowless language server that has the
         * document open hears the change. FX thread, after every write.
         */
        default void written(Path file, String text) {}
    }

    /** Keeps the text a write replaces in Local History, durably, or throws: then nothing is written. */
    @FunctionalInterface
    public interface History {
        void keep(Path file, @Nullable String previousText) throws IOException;
    }

    /** What was written: the plan, for the caller's change set. */
    public record Written(AgentFileWrites.Plan plan) {
        /** Whether the write created the file. */
        public boolean created() {
            return plan.existing() == null;
        }
    }

    /** How long the writer waits for the FX thread to say whether a window holds the file. */
    static final long FX_TIMEOUT_MILLIS = 10_000;

    private final ServedText served;
    private final History history;
    private final Function<Path, DocumentWriteSequencer.Ticket> tickets;
    private final AtomicFileWrite.FileOperations files;
    private final Buffers buffers;
    private final Executor fx;

    /**
     * @param served what the agent was last shown of each file, by {@code PathKeys.key}
     * @param history keeps the replaced text first
     * @param tickets orders writes to one path (the app-wide {@link DocumentWriteSequencer})
     * @param files the file operations (tests make them fail)
     * @param buffers the editor's buffers
     * @param fx the FX thread
     */
    public ProjectFileWriter(
            ServedText served,
            History history,
            Function<Path, DocumentWriteSequencer.Ticket> tickets,
            AtomicFileWrite.FileOperations files,
            Buffers buffers,
            Executor fx) {
        this.served = served;
        this.history = history;
        this.tickets = tickets;
        this.files = files;
        this.buffers = buffers;
        this.fx = fx;
    }

    /** The {@link History} that records through {@code recorder}, waiting at most {@code timeoutMillis}. */
    public static History history(HistoryRecorder recorder, long timeoutMillis) {
        return (file, previous) -> {
            if (!recorder.recordDurably(file, previous, timeoutMillis)) {
                throw new IOException("Refused: could not keep a Local History copy of " + file
                        + " before replacing it, and the agent's write has no undo. Nothing was written.");
            }
        };
    }

    /**
     * Writes {@code body} to {@code file} (see the class comment). Off the FX thread.
     *
     * @param key the file's {@code PathKeys.key}, under which {@link ServedText} remembers it
     * @param editorConfigCharset the {@code .editorconfig} charset the editor would read the file with, or null
     * @throws IOException with the reason handed back to the agent, when refused or when the write failed
     */
    public Written write(Path file, String key, String body, @Nullable String editorConfigCharset, OpenBuffers open)
            throws IOException {
        AgentFileWrites.Plan plan = AgentFileWrites.plan(file, body, editorConfigCharset);
        if (plan.existing() != null) {
            String stale = served.check(key, plan.currentText(), false).refusal(file.toString(), "fs/read_text_file");
            if (stale != null) {
                throw new IOException(stale);
            }
            history.keep(file, plan.previousText());
        } else if (file.getParent() != null) {
            files.createDirectories(file.getParent());
        }
        Held[] seen = {Held.NONE};
        BooleanSupplier allowed = () -> {
            Held held = heldOnFx(file);
            seen[0] = held;
            return held == Held.NONE || (open == OpenBuffers.RELOAD_CLEAN && held == Held.CLEAN);
        };
        boolean written;
        try (DocumentWriteSequencer.Ticket ticket = tickets.apply(file)) {
            byte[] existing = plan.existing();
            var outcome = ticket.runIfCurrent(() -> existing != null
                    ? AtomicFileWrite.replaceIfUnchanged(
                            file,
                            existing,
                            plan.replacement(),
                            () -> ticket.isCurrent() && allowed.getAsBoolean(),
                            files)
                    : AtomicFileWrite.writeIf(
                            file,
                            plan.replacement(),
                            () -> ticket.isCurrent()
                                    && !files.exists(file, LinkOption.NOFOLLOW_LINKS)
                                    && allowed.getAsBoolean(),
                            files));
            written = outcome.executed() && Boolean.TRUE.equals(outcome.value());
        }
        if (!written) {
            if (open == OpenBuffers.RELOAD_CLEAN && seen[0] == Held.DIRTY) {
                throw new IOException(com.editora.i18n.Messages.tr("agent.claudeCli.unsavedBuffer", file.toString()));
            }
            throw new IOException("Refused: " + file + " changed, or was opened in the editor, while this write"
                    + " was being applied. Read it again and retry.");
        }
        served.served(key, plan.replacementText());
        boolean reload = seen[0] == Held.CLEAN;
        String text = plan.replacementText();
        fx.execute(() -> {
            if (reload) {
                buffers.reloadClean(file); // the tab shows what is now on disk
            }
            buffers.written(file, text);
        });
        return new Written(plan);
    }

    /** How a window holds {@code file}, asked on the FX thread; DIRTY (refuse) when it does not answer in time. */
    private Held heldOnFx(Path file) {
        CompletableFuture<Held> answer = new CompletableFuture<>();
        try {
            fx.execute(() -> {
                try {
                    answer.complete(buffers.held(file));
                } catch (RuntimeException e) {
                    answer.completeExceptionally(e);
                }
            });
            return answer.get(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Held.DIRTY;
        } catch (Exception e) {
            return Held.DIRTY;
        }
    }
}
