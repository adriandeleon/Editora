package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.control.Tab;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.InitialDocument;
import com.editora.perf.OffFx;
import com.editora.recovery.RecoveryPolicy;
import com.editora.recovery.RecoveryRecord;
import com.editora.recovery.RecoveryService;
import com.editora.recovery.RecoveryStore;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One window's side of crash recovery: keeps a copy of every unsaved buffer's text in the recovery directory
 * while the window is open, drops the copy when the buffer is saved, reverted or closed, and — in the first
 * window of a launch — offers back what a previous run left behind.
 *
 * <p><b>Nothing here runs per keystroke.</b> The buffers are not subscribed to. While the window has an
 * unsaved buffer, {@link RecoveryService} calls {@link #tick} about once a second; a tick compares each
 * unsaved buffer's document version with the one last copied (a few field reads) and, when the buffer is due
 * ({@link RecoveryPolicy#due}), takes its text and hands it to the service, which encodes and writes it on its
 * own thread. A window with no unsaved buffer is not ticked at all.
 *
 * <p><b>When a copy goes away.</b> When the buffer becomes clean (saved, or edited back to its saved text),
 * when its tab is closed, and when the window is closed after the user answered for every unsaved buffer
 * ({@link #closedByUser}). A window torn down any other way ({@link #dispose}) keeps its copies: nobody chose
 * to lose that text, so the next launch offers it.
 *
 * <p><b>Restoring never writes a file.</b> It opens the recovered text as an unsaved tab — bound to the
 * original file, with the disk state the edits were based on, so an on-disk change since then is noticed by
 * the ordinary external-change check and by the save path — and moves the copy into this session.
 */
final class RecoveryCoordinator {

    /** What recovery remembers about one open buffer. */
    private static final class Tracked {
        final String id = RecoveryStore.newBufferId(); // no /dev/urandom read on FX

        @Nullable
        ChangeListener<Boolean> dirtyListener;
        /** Document version at the previous tick: differs from the current one while the user is typing. */
        long seenVersion = -1;

        boolean copied;
        long copiedVersion;

        @Nullable
        String copiedLineEnding;

        @Nullable
        String copiedCharset;

        @Nullable
        Path copiedPath;

        long copiedAtNanos;
        boolean toldTooLarge;
    }

    private final CoordinatorHost host;
    /** The window's file operations: tabs, buffers, load completion and the byte-order-mark choice. */
    private final FileWorkflowCoordinator files;
    /** Gives a buffer opened on a file its stored folds, bookmarks, breakpoints, notes and view mode. */
    private final Consumer<EditorBuffer> restorePerFileState;
    /** This window's key ({@code ""} = the no-project window). */
    private final Supplier<String> windowKey;

    private final Map<EditorBuffer, Tracked> tracked = new IdentityHashMap<>();
    private final Runnable ticker = () -> tick(System.nanoTime());
    private final Runnable finalizer = this::snapshotAllNow;
    private final Consumer<IOException> writeError = e -> Platform.runLater(() -> {
        if (!closed()) {
            hostError(tr("status.recovery.writeFailed", String.valueOf(e.getMessage())));
        }
    });
    private @Nullable RecoveryService service;
    private @Nullable RecoveryOfferWindow offer;
    private boolean closed;
    /** Asks before discarding {@code n} records; replaced in tests, where a dialog cannot be answered. */
    IntPredicate confirmDiscard = this::askDiscard;

    RecoveryCoordinator(
            CoordinatorHost host,
            FileWorkflowCoordinator files,
            Consumer<EditorBuffer> restorePerFileState,
            Supplier<String> windowKey) {
        this.host = host;
        this.files = files;
        this.restorePerFileState = restorePerFileState;
        this.windowKey = windowKey;
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("file.recoverUnsavedEdits", () -> showOffer(true)));
        registry.register(Command.of("view.toggleCrashRecovery", this::toggle));
        registry.register(Command.of("view.toggleSavedUndoHistory", this::toggleSavedUndo));
    }

    /** Connects this window to the process's recovery service. */
    void attach(@Nullable RecoveryService service) {
        if (service == null || this.service != null || closed) {
            return;
        }
        this.service = service;
        service.addFinalizer(finalizer);
        service.addWriteErrorListener(writeError);
        if (tracked.keySet().stream().anyMatch(b -> b.dirtyProperty().get())) {
            service.addTicker(ticker);
        }
    }

    /**
     * Start-up of an ordinary editor window: the first one of the launch looks for what a dead session left
     * and offers it. Not called for the standalone diff window, which is not a place to open documents; the
     * records then wait for the next ordinary launch.
     */
    void offerLeftovers() {
        RecoveryService service = this.service;
        if (service == null || closed) {
            return;
        }
        if (service.claimOffer()) {
            service.orphans()
                    .thenAccept(found -> Platform.runLater(() -> {
                        service.unresolved().addAll(found.entries());
                        service.unreadable().addAll(found.unreadable());
                        if (closed) {
                            return;
                        }
                        if (!found.unreadable().isEmpty()) {
                            host.setError(tr(
                                    "recovery.unreadable",
                                    found.unreadable().size(),
                                    service.store().root().toString()));
                        }
                        if (!found.entries().isEmpty()) {
                            showOffer(false);
                        }
                    }));
        }
    }

    private boolean closed() {
        return closed;
    }

    private void hostError(String message) {
        host.setError(message);
    }

    private boolean enabled() {
        return service != null && !closed && host.settings().isCrashRecovery();
    }

    // --- tracking open buffers ---

    /** A buffer got a tab in this window. Idempotent (a tab moved between editor groups is added again). */
    void track(@Nullable EditorBuffer buffer) {
        if (closed || buffer == null || tracked.containsKey(buffer)) {
            return;
        }
        Tracked state = new Tracked();
        state.dirtyListener = (obs, was, dirty) -> {
            if (dirty) {
                state.seenVersion = -1; // first look copies at once: a new unsaved buffer is protected within a tick
                if (service != null && !closed) {
                    service.addTicker(ticker);
                }
            } else {
                forget(state); // saved, or edited back to the saved text: nothing left to recover
            }
        };
        buffer.dirtyProperty().addListener(state.dirtyListener);
        tracked.put(buffer, state);
        if (buffer.dirtyProperty().get() && service != null) {
            service.addTicker(ticker);
        }
    }

    /** The buffer's tab was closed: the user saved it, discarded it, or it had nothing unsaved. */
    void untrack(EditorBuffer buffer) {
        Tracked state = tracked.remove(buffer);
        if (state != null) {
            buffer.dirtyProperty().removeListener(state.dirtyListener);
            forget(state);
        }
    }

    private void forget(Tracked state) {
        state.copied = false;
        if (service != null) {
            service.remove(state.id);
        }
    }

    /**
     * The window is closing and the user has answered for every unsaved buffer (saved or discarded): drop
     * this window's copies. Called at the point the session is persisted for the close.
     */
    void closedByUser() {
        for (Tracked state : tracked.values()) {
            forget(state);
        }
        dispose();
    }

    /** The window is going away without that answer (or after {@link #closedByUser}): stop, delete nothing. */
    void dispose() {
        if (closed) {
            return;
        }
        closed = true;
        tracked.forEach((buffer, state) -> buffer.dirtyProperty().removeListener(state.dirtyListener));
        tracked.clear();
        if (service != null) {
            service.removeTicker(ticker);
            service.removeFinalizer(finalizer);
            service.removeWriteErrorListener(writeError);
        }
        if (offer != null) {
            offer.close();
        }
    }

    /** The service: attached before any copy is taken or any record is offered. */
    private RecoveryService service() {
        RecoveryService attached = service;
        if (attached == null) {
            throw new IllegalStateException("crash recovery is not attached to this window");
        }
        return attached;
    }

    // --- taking copies ---

    /** One look at this window's unsaved buffers. {@code nowNanos} is passed in so tests can move time. */
    void tick(long nowNanos) {
        if (closed || service == null) {
            return;
        }
        boolean on = host.settings().isCrashRecovery();
        boolean anyDirty = false;
        for (Map.Entry<EditorBuffer, Tracked> entry : tracked.entrySet()) {
            EditorBuffer buffer = entry.getKey();
            Tracked state = entry.getValue();
            boolean dirty = buffer.dirtyProperty().get();
            anyDirty |= dirty;
            if (!on) {
                forget(state); // turned off (in any window): the copies go, and none is taken
                continue;
            }
            int length = buffer.getArea().getLength();
            RecoveryPolicy.Skip skip = skip(buffer, dirty, length);
            if (skip == RecoveryPolicy.Skip.SENSITIVE) {
                if (state.copied) {
                    forget(state); // encrypted: no copy, and a plain copy from before it was encrypted goes
                }
                continue;
            }
            if (skip == RecoveryPolicy.Skip.TOO_LARGE && !state.toldTooLarge) {
                state.toldTooLarge = true;
                host.setStatus(tr("status.recovery.tooLarge", buffer.getTitle()));
            }
            if (skip != RecoveryPolicy.Skip.NONE) {
                continue;
            }
            long version = buffer.docVersion();
            boolean typing = version != state.seenVersion;
            state.seenVersion = version;
            if (upToDate(buffer, state)) {
                continue;
            }
            long sinceCopy = state.copied ? (nowNanos - state.copiedAtNanos) / 1_000_000 : Long.MAX_VALUE;
            if (RecoveryPolicy.due(typing, sinceCopy, length)) {
                copy(buffer, state, nowNanos);
            }
        }
        if (!anyDirty) {
            service.removeTicker(ticker); // the dirty listener starts it again
        }
    }

    /** Copies every unsaved buffer that changed since its last copy, due or not (shutdown, tests). */
    void snapshotAllNow() {
        if (!enabled()) {
            return;
        }
        long now = System.nanoTime();
        tracked.forEach((buffer, state) -> {
            boolean dirty = buffer.dirtyProperty().get();
            if (skip(buffer, dirty, buffer.getArea().getLength()) == RecoveryPolicy.Skip.NONE
                    && !upToDate(buffer, state)) {
                copy(buffer, state, now);
            }
        });
    }

    private static RecoveryPolicy.Skip skip(EditorBuffer buffer, boolean dirty, int length) {
        return RecoveryPolicy.skip(
                dirty,
                buffer.isLoading(),
                buffer.isTruncatedLoad() || buffer.isLogTrimmed(),
                buffer.isLogFollowing(),
                buffer.encryption().isEncrypted(),
                length);
    }

    /** Whether the last copy still says everything a restore needs: text, line ending, charset and file. */
    private static boolean upToDate(EditorBuffer buffer, Tracked state) {
        return state.copied
                && state.copiedVersion == buffer.docVersion()
                && Objects.equals(state.copiedLineEnding, buffer.getLineEnding())
                && Objects.equals(state.copiedCharset, charsetKey(buffer))
                && Objects.equals(state.copiedPath, buffer.getPath());
    }

    /** The charset a copy records, and whether the user chose it: a change to either needs a new copy. */
    private static String charsetKey(EditorBuffer buffer) {
        return (buffer.getUserCharset() != null ? "chosen:" : "") + buffer.getEffectiveCharset();
    }

    private void copy(EditorBuffer buffer, Tracked state, long nowNanos) {
        Path path = buffer.getPath();
        EditorBuffer.DiskSnapshot disk = buffer.diskSnapshot();
        // The String is the buffer's own cached snapshot of this document version when one exists; encoding
        // and writing happen on the service's thread.
        String text = buffer.getContent();
        service()
                .save(new RecoveryRecord(
                        state.id,
                        path == null ? null : Vfs.toStorableString(path),
                        buffer.getTitle(),
                        path == null ? buffer.getDisplayName() : null,
                        buffer.getEffectiveCharset(),
                        files.writesBom(buffer),
                        buffer.getLineEnding(),
                        disk.modifiedMillis(),
                        disk.size(),
                        disk.fingerprint(),
                        System.currentTimeMillis(),
                        Math.clamp(buffer.getArea().getCaretPosition(), 0, text.length()),
                        windowKey.get(),
                        text,
                        buffer.getUserCharset() != null));
        state.copied = true;
        state.copiedVersion = buffer.docVersion();
        state.copiedLineEnding = buffer.getLineEnding();
        state.copiedCharset = charsetKey(buffer);
        state.copiedPath = path;
        state.copiedAtNanos = nowNanos;
    }

    // --- the setting ---

    private void toggle() {
        boolean next = !host.settings().isCrashRecovery();
        host.settings().setCrashRecovery(next);
        host.requestSave();
        applySupport();
        host.syncSettingsWindow();
        host.setStatus(tr(
                "status.settingToggled",
                tr("command.view.toggleCrashRecovery"),
                tr(next ? "common.on" : "common.off")));
    }

    private void toggleSavedUndo() {
        boolean next = !host.settings().isSavedUndoHistory();
        host.settings().setSavedUndoHistory(next);
        host.requestSave();
        files.savedUndoChanged(next);
        host.syncSettingsWindow();
        host.setStatus(tr(
                "status.settingToggled",
                tr("command.view.toggleSavedUndoHistory"),
                tr(next ? "common.on" : "common.off")));
    }

    /** Applies the setting now: off removes this window's copies, on takes them. Other windows follow on their next tick. */
    void applySupport() {
        if (service == null || closed) {
            return;
        }
        if (host.settings().isCrashRecovery()) {
            snapshotAllNow();
        } else {
            tracked.values().forEach(this::forget);
        }
    }

    // --- offering back what a dead session left ---

    /** Shows the offer; {@code asked} (the command) also says so when there is nothing to recover. */
    void showOffer(boolean asked) {
        if (service == null || closed) {
            return;
        }
        if (service.unresolved().isEmpty()) {
            if (asked) {
                host.setStatus(tr("status.recovery.none"));
            }
            return;
        }
        if (offer == null) {
            offer = new RecoveryOfferWindow(
                    service::unresolved,
                    service::unreadable,
                    service.store().root(),
                    this::restore,
                    this::discard,
                    this::decideLater);
        }
        offer.show(host.window());
    }

    @Nullable
    RecoveryOfferWindow offerForTest() {
        return offer;
    }

    private void decideLater() {
        if (!closed && service != null && !service.unresolved().isEmpty()) {
            host.setStatus(tr("status.recovery.kept", service.unresolved().size()));
        }
    }

    private void refreshOffer() {
        if (offer != null) {
            offer.refresh();
        }
    }

    /** Opens each record's text as an unsaved tab. Nothing is written to the user's files. */
    void restore(List<RecoveryStore.Entry> entries) {
        for (RecoveryStore.Entry entry : new ArrayList<>(entries)) {
            RecoveryService service = service();
            service.read(entry)
                    .whenComplete((record, error) -> Platform.runLater(() -> {
                        if (closed || !service.unresolved().contains(entry)) {
                            return; // the window went away, or a second click already restored this one
                        }
                        String text = record == null ? null : record.text();
                        if (error != null || record == null || text == null) {
                            host.setError(tr(
                                    "status.recovery.readFailed", entry.record().title()));
                            return; // the record stays where it is, and stays listed
                        }
                        restoreInto(entry, record, text);
                    }));
        }
    }

    /** {@code text} is the record's text, which a record restored here always has. */
    private void restoreInto(RecoveryStore.Entry entry, RecoveryRecord record, String text) {
        Path path = null;
        if (record.path() != null) {
            try {
                path = Vfs.parseStorable(record.path());
            } catch (RuntimeException notAPathHere) {
                path = null;
            }
            if (path == null) {
                // A remote file whose connection is not open (or a path this system cannot express): the
                // text still comes back, as an untitled buffer the user can save where they want.
                restoredAsNew(entry, record, text, null, tr("status.recovery.restoredAsUntitled", record.title()));
                return;
            }
        }
        Tab openTab = path == null ? null : files.host().tabForPath(path);
        if (openTab == null) {
            restoredAsNew(entry, record, text, path, tr("status.recovery.restored", record.title()));
            return;
        }
        EditorBuffer open = files.host().ensureBuffer(openTab); // a restored tab not built yet gets its editor now
        if (open == null) {
            // The file is showing in a viewer tab (image, hex): there is no editor buffer to put text in.
            restoredAsNew(entry, record, text, null, tr("status.recovery.restoredAsUntitled", record.title()));
            return;
        }
        // The file is already open — typically reopened by the session restore. Wait for its text, then put
        // the recovered text on top of it as one undoable edit. If the load fails the tab goes away and the
        // record stays listed.
        files.afterBufferLoad(open, () -> {
            if (closed || open.isDisposed() || !service().unresolved().contains(entry)) {
                return;
            }
            if (open.isDirty() && open.getContent().equals(text)) {
                finish(entry, open, tr("status.recovery.restored", record.title()));
            } else if (open.isDirty() || !open.isEditable() || open.isTruncatedLoad() || open.isLogFollowing()) {
                // It has unsaved changes of its own (or cannot take text): never overwrite those.
                restoredAsNew(entry, record, text, null, tr("status.recovery.restoredBeside", record.title()));
            } else if (restoring.add(entry)) {
                // The span that differs is worked out off the FX thread (PERF-01, Pauta 6.2.0); a second
                // Restore meanwhile does nothing.
                open.replaceWholeDocumentLater(text, applied -> {
                    restoring.remove(entry);
                    if (closed || open.isDisposed() || !service().unresolved().contains(entry)) {
                        return;
                    }
                    if (!applied) { // typed into meanwhile: the recovered text goes beside it
                        restoredAsNew(entry, record, text, null, tr("status.recovery.restoredBeside", record.title()));
                        return;
                    }
                    applyLineEnding(open, record.lineEnding());
                    keepChosenCharset(open, record);
                    Tab tab = files.host().tabForBuffer(open);
                    if (tab != null) {
                        files.host().editorArea().select(tab);
                        files.host().updateTabMeta(tab, open);
                    }
                    moveCaret(open, record.caret());
                    finish(entry, open, tr("status.recovery.restored", record.title()));
                });
            }
        });
    }

    /** {@link com.editora.perf.BlockingSites} name of a recovered text made ready for its tab, off the FX thread. */
    static final String RESTORE_PREPARE_SITE = "RecoveryCoordinator.prepare";

    /** Records whose text is being made ready or applied: a second Restore of one does nothing. FX thread. */
    private final Set<RecoveryStore.Entry> restoring = Collections.newSetFromMap(new IdentityHashMap<>());

    /** A recovered text made ready off the FX thread: whether it has a giant line, and its document. */
    private record Prepared(boolean longLine, boolean large, InitialDocument document) {}

    /** Opens the text in a new tab: bound to {@code path} when given, otherwise untitled. */
    private void restoredAsNew(
            RecoveryStore.Entry entry, RecoveryRecord record, String text, @Nullable Path path, String status) {
        if (!restoring.add(entry)) {
            return; // already on its way
        }
        EditorBuffer buffer = new EditorBuffer();
        if (path != null) {
            buffer.setPath(path);
            // The disk state the edits were based on, not today's: a file changed since then is then caught
            // by the same checks as if the editor had never stopped.
            buffer.setDiskSnapshot(record.baseModifiedMillis(), record.baseSize(), record.baseFingerprint());
        } else {
            String name =
                    record.displayName() != null ? record.displayName() : record.untitled() ? null : record.title();
            buffer.setDisplayName(name);
        }
        if (record.charset() != null) {
            buffer.setDetectedCharset(record.charset());
        }
        // Its lines measured and its document built off the FX thread, as a load is (PERF-01, Pauta 6.2.0).
        OffFx.then(
                RESTORE_PREPARE_SITE,
                () -> {
                    FileWorkflowCoordinator.TextStats stats = FileWorkflowCoordinator.textStats(text);
                    boolean longLine = stats.longLined();
                    return new Prepared(
                            longLine,
                            EditorBuffer.largeFileMode(text.length(), stats.lines()),
                            buffer.prepareInitialContent(LineEndings.apply(text, record.lineEnding()), longLine));
                },
                answer -> {
                    restoring.remove(entry);
                    Prepared prepared = answer.value();
                    if (prepared == null || closed || !service().unresolved().contains(entry)) {
                        buffer.dispose();
                        return;
                    }
                    openRestored(entry, record, buffer, prepared, text.length(), path, status);
                });
    }

    private void openRestored(
            RecoveryStore.Entry entry,
            RecoveryRecord record,
            EditorBuffer buffer,
            Prepared prepared,
            int length,
            @Nullable Path path,
            String status) {
        boolean longLine = prepared.longLine();
        if (longLine || prepared.large()) {
            buffer.setLargeFile(true); // before the text goes in, as a load does
        }
        if (longLine) {
            buffer.wrap().setSuppressed(true);
            buffer.setWordWrap(false);
        }
        buffer.setInitialContent(prepared.document());
        applyLineEnding(buffer, record.lineEnding());
        Tab tab = files.host().addBuffer(buffer, true);
        files.setWritesBom(buffer, record.bom());
        keepChosenCharset(buffer, record);
        if (path != null) {
            // As every open of a file does: a tab without its marks would write empty lists over the stored ones.
            restorePerFileState.accept(buffer);
            host.restoreMarkdownMode(buffer);
        }
        buffer.markUnsaved(); // recovered text is unsaved by definition, whatever it is compared with
        moveCaret(buffer, record.caret());
        if (tab != null) {
            files.host().updateTabMeta(tab, buffer);
        }
        finish(entry, buffer, status);
    }

    /**
     * An encoding the user chose for the buffer (Save with Encoding) — saved or not yet — is still the one the
     * restored text is written in, whatever detection or {@code .editorconfig} would pick.
     */
    private static void keepChosenCharset(EditorBuffer buffer, RecoveryRecord record) {
        if (record.charsetChosen() && record.charset() != null) {
            buffer.setUserCharset(record.charset());
        }
    }

    private static void applyLineEnding(EditorBuffer buffer, @Nullable String lineEnding) {
        if (lineEnding != null
                && !lineEnding.equals(buffer.getLineEnding())
                && (LineEndings.LF.equals(lineEnding) || LineEndings.CRLF.equals(lineEnding))) {
            buffer.convertLineEndings(LineEndings.CRLF.equals(lineEnding));
        }
    }

    private static void moveCaret(EditorBuffer buffer, int caret) {
        buffer.getArea().moveTo(Math.clamp(caret, 0, buffer.getArea().getLength()));
        buffer.getArea().requestFollowCaret();
    }

    /**
     * The text is in {@code buffer}. Take this session's own copy of it at once and delete the old record
     * only when that copy is on disk, so there is no moment at which a second crash would lose the text.
     */
    private void finish(RecoveryStore.Entry entry, EditorBuffer buffer, String status) {
        RecoveryService service = service();
        service.unresolved().remove(entry);
        Tracked state = tracked.get(buffer);
        boolean dirty = buffer.dirtyProperty().get();
        if (enabled()
                && state != null
                && skip(buffer, dirty, buffer.getArea().getLength()) == RecoveryPolicy.Skip.NONE) {
            copy(buffer, state, System.nanoTime());
            service.discardOnceSaved(entry, state.id);
        } else {
            // Recovery is off, or the buffer turned out to equal its file: there is nothing to keep a copy of.
            service.discard(entry);
        }
        host.setStatus(status);
        refreshOffer();
    }

    /** Deletes the records — after the user confirmed it. */
    void discard(List<RecoveryStore.Entry> entries) {
        List<RecoveryStore.Entry> chosen = new ArrayList<>(entries);
        if (chosen.isEmpty() || !confirmDiscard.test(chosen.size())) {
            return;
        }
        RecoveryService service = service();
        for (RecoveryStore.Entry entry : chosen) {
            if (!service.unresolved().remove(entry)) {
                continue;
            }
            service.discard(entry)
                    .thenAccept(deleted -> Platform.runLater(() -> {
                        if (!deleted && !closed) {
                            host.setError(tr(
                                    "status.recovery.discardFailed",
                                    entry.record().title()));
                        }
                    }));
        }
        host.setStatus(tr("status.recovery.discarded", chosen.size()));
        refreshOffer();
    }

    private boolean askDiscard(int count) {
        // Enter and Escape both keep the records: only a click on Discard deletes them.
        return Confirm.ask(host.window(), discardQuestion(count));
    }

    /** The words of the question before {@code count} recovery records are discarded. */
    static Confirm.Question discardQuestion(int count) {
        return new Confirm.Question(
                tr("recovery.discard.confirmTitle"),
                null,
                tr("recovery.discard.confirm", count),
                tr("recovery.discard.button"));
    }
}
