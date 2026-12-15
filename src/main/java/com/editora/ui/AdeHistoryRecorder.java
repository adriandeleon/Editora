package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.config.Project;
import com.editora.config.SharedConfig;
import com.editora.crypto.EncryptedFiles;
import com.editora.history.HistoryMoves;
import com.editora.history.HistoryRetention;
import com.editora.history.HistoryRevision;
import com.editora.io.PathKeys;
import com.editora.text.EncryptedNames;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Local History with no IDE window: the copy an ADE chat's agent write makes of a closed file before it changes it
 * (docs/ade-m2-project-services.md §5, the {@code HistoryRecorder}). It does what {@link HistoryCoordinator}'s
 * durable record does — the same {@code HistoryService}, retention limits, fold and per-project budget — for the
 * bucket of the folder's project instead of a window's, and with no panel to refresh. The IDE windows hear that the
 * history changed, so an open File History list shows the copy.
 *
 * <p>It skips what the window's record skips, and says so as recorded (the write may go on, as it does in the IDE):
 * a file that is not local, Local History switched off, and an encrypted file (ADR 0017), whose text never goes
 * into Local History. FX thread.
 */
final class AdeHistoryRecorder {

    private static final Logger LOG = Logger.getLogger(AdeHistoryRecorder.class.getName());

    private final SharedConfig shared;
    private final Runnable changed;

    /**
     * {@code changed} runs after a copy is filed (the IDE windows refresh their history), before {@code done} lets the
     * write go ahead.
     */
    AdeHistoryRecorder(SharedConfig shared, Runnable changed) {
        this.shared = shared;
        this.changed = changed;
    }

    /**
     * Files {@code content}, what {@code file} holds before an agent write, under {@code folder}'s project, and calls
     * {@code done} with whether the copy is durable (or was rightly skipped). The write must not go ahead on
     * {@code false}. FX thread; {@code done} runs on the FX thread when nothing was written (a copy of the same text is
     * the newest already, or the copy is skipped), else on the config writer's thread once the index is saved.
     */
    void recordDurably(Path file, @Nullable String content, @Nullable Path folder, Consumer<Boolean> done) {
        recordDurably(file, content, folder, HistoryRevision.REASON_AGENT, done);
    }

    /**
     * As {@link #recordDurably(Path, String, Path, Consumer)}, filed under {@code reason}: {@link
     * HistoryRevision#REASON_RESTORE} for the copy a file's History takes before it restores the file (T3 of
     * docs/ade-ide-tools.md). FX thread.
     */
    void recordDurably(
            Path file, @Nullable String content, @Nullable Path folder, String reason, Consumer<Boolean> done) {
        var settings = shared.getSettings();
        if (content == null || !Vfs.isLocal(file) || !settings.isLocalHistory() || encrypted(file, content)) {
            done.accept(true);
            return;
        }
        String key = PathKeys.normalizedKey(file);
        Map<String, List<HistoryRevision>> bucket = shared.historyBucket(bucketKey(folder));
        List<HistoryRevision> existing = bucket.getOrDefault(key, List.of());
        HistoryRetention.RetentionPolicy policy = policy();
        long now = System.currentTimeMillis();
        shared.historyService()
                .snapshotWithOutcome(file, content, reason, "", false, existing, policy, now, outcome -> {
                    HistoryRevision rev = outcome.revision();
                    if (rev == null) {
                        // Unchanged since the newest copy (it holds this text already), or the store failed.
                        if (!outcome.successful()) {
                            LOG.log(Level.WARNING, "Local History could not keep a copy of {0}", file);
                        }
                        done.accept(outcome.successful());
                        return;
                    }
                    HistoryRevision moved = HistoryMoves.at(key, rev);
                    List<HistoryRevision> current = bucket.getOrDefault(key, List.of());
                    List<HistoryRevision> updated =
                            HistoryRetention.fold(current, moved, HistoryRetention.AUTOSAVE_COALESCE_MILLIS);
                    if (updated == current) {
                        done.accept(true);
                        return;
                    }
                    bucket.put(key, HistoryRetention.prune(updated, policy.maxPerFile(), policy.maxAgeMillis(), now));
                    long budget = policy.maxTotalBytesPerProject();
                    if (HistoryRetention.exceedsBudget(bucket, budget)) {
                        Map<String, List<HistoryRevision>> wanted =
                                HistoryRetention.enforceProjectBudget(bucket, budget);
                        bucket.keySet().removeIf(f -> !wanted.containsKey(f));
                        bucket.putAll(wanted);
                    }
                    shared.saveHistory(saved -> {
                        changed.run(); // first: whoever done wakes finds the IDE windows told
                        done.accept(Boolean.TRUE.equals(saved));
                    });
                });
    }

    /** The history bucket of {@code folder}: its project's bookmark key, or the global one (""). */
    String bucketKey(@Nullable Path folder) {
        if (folder == null) {
            return "";
        }
        Project project = shared.projects().find(folder);
        return project == null ? "" : project.id();
    }

    private HistoryRetention.RetentionPolicy policy() {
        var s = shared.getSettings();
        long maxAgeMillis = s.getHistoryMaxAgeDays() > 0 ? s.getHistoryMaxAgeDays() * 86_400_000L : 0;
        HistoryRetention.RetentionPolicy configured = new HistoryRetention.RetentionPolicy(
                s.getHistoryMaxPerFile(), maxAgeMillis, (long) Math.max(0, s.getHistoryMaxTotalMb()) * 1024L * 1024L);
        HistoryRetention.RetentionPolicy effective = shared.historyService().effectivePolicy(configured);
        return effective != null ? effective : configured;
    }

    /** As the window's record decides it, for a file no window has open: an OpenPGP message, or binary. */
    private static boolean encrypted(Path file, String content) {
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) == null) {
            return false;
        }
        String head = content.substring(0, Math.min(content.length(), 1024));
        EncryptedFiles.Kind kind = EncryptedFiles.sniff(head.getBytes(StandardCharsets.ISO_8859_1));
        return kind == EncryptedFiles.Kind.ARMORED_MESSAGE
                || kind == EncryptedFiles.Kind.BINARY_MESSAGE
                || (kind == EncryptedFiles.Kind.NONE && !looksLikeText(head));
    }

    private static boolean looksLikeText(String head) {
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t' && c != '\f') {
                return false;
            }
        }
        return true;
    }
}
