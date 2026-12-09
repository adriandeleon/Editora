package com.editora.project;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import com.editora.config.HistoryRevision;
import com.editora.config.PathKeys;
import com.editora.history.HistoryMoves;
import com.editora.history.HistoryRetention;
import com.editora.history.HistoryService;
import com.editora.text.EncryptedNames;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the text a windowless write replaces in Local History, durably, before the write (ADE M2 §5): what a
 * window's {@code HistoryCoordinator.recordDurably} does for an agent's closed-file write, with the folder's bucket
 * instead of a window's. The same skips apply: a file not on this machine, an encrypted file's name (ADR 0017), and
 * Local History switched off all keep nothing and let the write go on, as a window does.
 */
public final class HistoryRecorder {

    /** Where revisions go: the index bucket of the folder's project, its limits, and how it is saved. FX thread. */
    public interface Index {
        /** Whether Local History is on. */
        boolean enabled();

        /** The bucket (file key → revisions, newest first) this folder's files are filed under. */
        Map<String, List<HistoryRevision>> bucket();

        /** The retention limits in force. */
        HistoryRetention.RetentionPolicy policy();

        /** Saves the index and tells the windows; {@code completion} hears whether it reached the disk. */
        void save(Consumer<Boolean> completion);
    }

    private final HistoryService service;
    private final Index index;
    private final Executor fx;

    /**
     * @param service the app's history service (the blob store)
     * @param index the folder's bucket and how it is saved
     * @param fx the thread the index is touched on (the FX thread in the app)
     */
    public HistoryRecorder(HistoryService service, Index index, Executor fx) {
        this.service = service;
        this.index = index;
        this.fx = fx;
    }

    /**
     * Records {@code previousText} as {@code file}'s revision and waits until the revision is in the saved index.
     * True when it is (or when nothing is to be kept: see the class comment); false when it could not be kept in
     * {@code timeoutMillis}, and then the caller must not write. Off the FX thread.
     */
    public boolean recordDurably(Path file, @Nullable String previousText, long timeoutMillis) {
        if (previousText == null
                || !Vfs.isLocal(file)
                || EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            return true;
        }
        CompletableFuture<Boolean> kept = new CompletableFuture<>();
        try {
            fx.execute(() -> {
                try {
                    record(file, previousText, kept::complete);
                } catch (RuntimeException e) {
                    kept.complete(false);
                }
            });
            return Boolean.TRUE.equals(kept.get(timeoutMillis, TimeUnit.MILLISECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            return false;
        }
    }

    /** FX thread: submits the snapshot, then files it as the window does ({@link HistoryRetention#file}). */
    private void record(Path file, String content, Consumer<Boolean> completion) {
        if (!index.enabled()) {
            completion.accept(true);
            return;
        }
        String key = PathKeys.normalizedKey(file);
        Map<String, List<HistoryRevision>> bucket = index.bucket();
        HistoryRetention.RetentionPolicy policy = index.policy();
        long now = System.currentTimeMillis();
        service.snapshotWithOutcome(
                file,
                content,
                HistoryRevision.REASON_AGENT,
                "",
                false,
                bucket.getOrDefault(key, List.of()),
                policy,
                now,
                outcome -> {
                    if (!outcome.successful()) {
                        completion.accept(false);
                        return;
                    }
                    HistoryRevision rev = outcome.revision();
                    if (rev == null) {
                        completion.accept(true); // the newest revision already holds this text
                        return;
                    }
                    if (HistoryRetention.file(bucket, key, HistoryMoves.at(key, rev), policy, now)) {
                        index.save(completion);
                    } else {
                        completion.accept(true);
                    }
                });
    }
}
