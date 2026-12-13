package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import com.editora.io.AtomicFileWrite;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptMarkdown;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Session ▸ Export Transcript… and Copy as Markdown (docs/ade-transcript.md, "Export"): the shown session's transcript
 * as Markdown ({@link TranscriptMarkdown}), made from its log ({@code sessions/<id>.jsonl}), whose texts were redacted as
 * they were written. A closed session exports the same way, with no agent started. What a live session's log still
 * holds in memory is written first. The log is read and the file written off the FX thread. FX thread otherwise.
 */
final class AdeTranscriptExport {

    /** The name the log reads and the file writes are heard by (PERF-01). */
    static final String SITE = "AdeTranscriptExport.io";

    /** What an export needs of the window. */
    interface Host {
        /** Chat {@code id}'s log file, or null while the catalog is not read. */
        @Nullable
        Path logOf(String id);

        /** Writes what the live chats' logs still hold, then runs {@code then} on the FX thread. */
        void flushThen(Runnable then);

        /** {@code r}'s title as the window shows it. */
        String titleOf(SessionRecord r);

        /** The window a save dialog belongs to. */
        @Nullable
        Window window();

        /** Says {@code text} in the echo area. */
        void say(String text);

        /** Says {@code text} in the echo area, as an error. */
        void error(String text);
    }

    private final Host host;

    /** Test seam: answers where to save (given the file name offered) instead of the save dialog; null: cancelled. */
    @Nullable
    Function<String, @Nullable Path> chooser;

    /** Test seam: takes what Copy as Markdown copies instead of the clipboard. */
    @Nullable
    Consumer<String> clipboard;

    /** The folder the last export went to, offered again. */
    private @Nullable Path lastFolder;

    AdeTranscriptExport(Host host) {
        this.host = host;
    }

    /** Export Transcript…: asks where, then writes {@code r}'s transcript there as Markdown. */
    void export(@Nullable SessionRecord r) {
        if (r == null) {
            host.say(tr("ade.session.noneOpen"));
            return;
        }
        markdown(r, md -> {
            if (md == null) {
                return;
            }
            Path to = choose(TranscriptMarkdown.fileName(host.titleOf(r)));
            if (to == null) {
                return; // cancelled
            }
            Path parent = to.toAbsolutePath().getParent();
            lastFolder = parent;
            OffFx.then(
                    SITE,
                    () -> {
                        AtomicFileWrite.write(to, md.getBytes(StandardCharsets.UTF_8));
                        return Boolean.TRUE;
                    },
                    written -> {
                        if (written.failure() != null) {
                            host.error(tr(
                                    "ade.export.failed",
                                    String.valueOf(written.failure().getMessage())));
                        } else {
                            host.say(tr("ade.export.done", to.toString()));
                        }
                    });
        });
    }

    /** Copy as Markdown: {@code r}'s transcript on the clipboard, as Markdown. */
    void copy(@Nullable SessionRecord r) {
        if (r == null) {
            host.say(tr("ade.session.noneOpen"));
            return;
        }
        markdown(r, md -> {
            if (md == null) {
                return;
            }
            Consumer<String> seam = clipboard;
            if (seam != null) {
                seam.accept(md);
            } else {
                ClipboardContent content = new ClipboardContent();
                content.putString(md);
                Clipboard.getSystemClipboard().setContent(content);
            }
            host.say(tr("ade.export.copied"));
        });
    }

    /**
     * {@code r}'s transcript as Markdown, to {@code then} on the FX thread: null, said why, when it has no log yet or the
     * log cannot be read.
     */
    void markdown(SessionRecord r, Consumer<@Nullable String> then) {
        String title = host.titleOf(r);
        host.flushThen(() -> {
            Path log = host.logOf(r.id());
            if (log == null) {
                host.say(tr("ade.catalog.opening"));
                then.accept(null);
                return;
            }
            OffFx.then(
                    SITE,
                    () -> {
                        List<Object> shown = TranscriptLog.read(log);
                        return shown.isEmpty()
                                ? ""
                                : TranscriptMarkdown.of(
                                        title, shown, System.currentTimeMillis(), ZoneId.systemDefault());
                    },
                    made -> {
                        String md = made.value();
                        if (made.failure() != null || md == null) {
                            host.error(tr("ade.export.failed", String.valueOf(made.failure())));
                            then.accept(null);
                        } else if (md.isEmpty()) {
                            host.say(tr("ade.export.empty"));
                            then.accept(null);
                        } else {
                            then.accept(md);
                        }
                    });
        });
    }

    /** Where to save {@code name}: the seam's answer, else the save dialog's; null when cancelled. */
    private @Nullable Path choose(String name) {
        Function<String, @Nullable Path> seam = chooser;
        if (seam != null) {
            return seam.apply(name);
        }
        FileChooser fc = new FileChooser();
        fc.setTitle(tr("ade.export.title"));
        fc.setInitialFileName(name);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(tr("ade.export.markdown"), "*.md"));
        Path folder = lastFolder;
        if (folder != null && Files.isDirectory(folder)) {
            fc.setInitialDirectory(folder.toFile());
        }
        java.io.File chosen = fc.showSaveDialog(host.window());
        return chosen == null ? null : chosen.toPath();
    }
}
