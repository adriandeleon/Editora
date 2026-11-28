package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;

import javafx.animation.PauseTransition;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.util.Duration;

import com.editora.config.PathDisplay;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import org.eclipse.lsp4j.DeleteFile;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RenameFile;
import org.eclipse.lsp4j.ResourceOperation;
import org.eclipse.lsp4j.TextDocumentEdit;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Undo Last Refactoring for {@link LspCoordinator}: the last applied workspace edit ({@link AppliedEdit}) and its
 * inverse, the question Undo asks in a file the refactoring edited, and the Project tree's rename participant —
 * a rename or drag-move goes through jdtls first, and the moves of one drag become one refactoring to undo. The
 * inverse is applied through {@link LspWorkspaceEdits}, so it gets the same checks, journal and tab remapping.
 * FX thread.
 */
final class LspRefactoringUndo {

    private final CoordinatorHost host;
    private final LspManager lspManager;
    private final LspCoordinator.Ops ops;
    private final LspWorkspaceEdits edits;

    LspRefactoringUndo(CoordinatorHost host, LspManager lspManager, LspCoordinator.Ops ops, LspWorkspaceEdits edits) {
        this.host = host;
        this.lspManager = lspManager;
        this.ops = ops;
        this.edits = edits;
    }

    /** One file of an applied edit: where it is now, and its text before and after. */
    record EditedFile(Path path, String before, String after) {}

    /** The last applied workspace edit (without deletions), as Undo Last Refactoring reverts it. */
    record AppliedEdit(List<EditedFile> files, List<WorkspaceEditMapper.FileRename> renames, List<Path> created) {}

    private @Nullable AppliedEdit lastApplied;
    /** Set while Undo Refactoring applies its inverse, which is not itself recorded. */
    private boolean undoingEdit;

    /** Set while Undo Last Refactoring reads the closed files it would change. */
    private boolean undoLooking;

    /** The edit Undo Refactoring would revert (tests). */
    @Nullable
    AppliedEdit lastAppliedEdit() {
        return lastApplied;
    }

    /**
     * The Project tree's rename participant (B15): the edits jdtls wants for a rename go in first — the class
     * renamed with its {@code .java} file, the package lines and imports of a moved folder — then the tree moves
     * the file. Once it has, those edits are finished like any refactoring's: saved, so the project on disk
     * compiles, recorded with the move so Undo takes both back, and told to the server.
     */
    void willRenameFile(Path from, Path to, Consumer<Boolean> proceed) {
        AppliedEdit previous = lastApplied;
        lastRenameRefused = false;
        renamesInFlight++;
        willRenameFile(from, to, previous, proceed, true);
    }

    private void willRenameFile(
            Path from, Path to, @Nullable AppliedEdit previous, Consumer<Boolean> proceed, boolean retry) {
        lspManager.willRenameFile(
                from,
                to,
                ok -> {
                    if (!ok && retry && !lastRenameRefused) {
                        // jdtls's edit no longer applied: a file it edits was opened a moment before, and the edit
                        // named a document it had not read yet. Asked once more, it answers for the open one
                        // — when the file is still there, looked at off the FX thread.
                        OffFx.then("rename-look", () -> Files.exists(from), there -> {
                            if (there.or(false)) {
                                var later = new PauseTransition(Duration.seconds(1));
                                later.setOnFinished(e -> willRenameFile(from, to, previous, proceed, false));
                                later.play();
                            } else {
                                proceedAndRecord(from, to, previous, proceed, false);
                            }
                        });
                        return;
                    }
                    proceedAndRecord(from, to, previous, proceed, ok);
                },
                this::renameWithoutEdits);
    }

    /**
     * Lets the tree move the file, and once the move has landed (off the FX thread, PERF-01, Pauta 6.2.0) records
     * what it did: with the edit made for it, or as part of the drag.
     */
    private void proceedAndRecord(
            Path from, Path to, @Nullable AppliedEdit previous, Consumer<Boolean> proceed, boolean ok) {
        try {
            proceed.accept(ok); // the tree moves the file now, and points its tabs at the new path
        } catch (RuntimeException e) {
            renameDone();
            throw e;
        }
        Consumer<ProjectPanel.Moved> record = landed -> {
            try {
                AppliedEdit edit = lastApplied;
                boolean moved = ok && landed.moved();
                if (moved && edit != null && edit != previous) {
                    treeRenamed(edit, from, to, landed.folder());
                } else if (moved && moveGroup != null) {
                    // moved with no edit (not Java, or nothing to change): still part of the drag, so undoing the
                    // drag as one refactoring takes it back too
                    moveGroup.add(new AppliedEdit(
                            List.of(), List.of(new WorkspaceEditMapper.FileRename(from, to, false)), List.of()));
                    moveGroupWhole &= !landed.folder();
                }
            } finally {
                renameDone();
            }
        };
        if (proceed instanceof ProjectPanel.MoveProceed tree) {
            tree.whenMoved(record);
        } else if (!ok) {
            record.accept(ProjectPanel.Moved.NOT);
        } else {
            // a caller that moved the file itself: where it is now is looked at off the FX thread
            OffFx.then(
                    "rename-look",
                    () -> ProjectPanel.Moved.look(from, to),
                    looked -> record.accept(looked.or(ProjectPanel.Moved.NOT)));
        }
    }

    /**
     * Tree renames whose edit is not recorded yet. Saving a tab the move edited runs a nested event loop, which ran
     * the drag's next move and its end before this move was recorded: the drag ends only once none is in flight
     *.
     */
    private int renamesInFlight;

    /** The end of the drag, waiting for a rename still in flight: true for an Undo Move's, null when none waits. */
    private @Nullable Boolean moveEndWaiting;

    /** What the tree said when the drag ended, said again once it is recorded: a save's status landed over it (BF3). */
    private @Nullable String moveEndStatus;

    /** Whether the last refused tree rename was the user's No; false for a failed edit. */
    private boolean lastRenameRefused;

    private void renameDone() {
        renamesInFlight = Math.max(0, renamesInFlight - 1);
        Boolean undo = moveEndWaiting;
        if (renamesInFlight == 0 && undo != null) {
            moveEndWaiting = null;
            String said = moveEndStatus;
            // the tree's "Moved 1 to geo", not the save's "Saved /the/whole/path"; but never over the warning that
            // a package line was left as it was
            if (!endTreeMove(undo) && said != null) {
                host.setStatus(said);
            }
        }
    }

    /**
     * The Project tree's participant: a rename or a drag-move goes through jdtls (B15, BT1), and the moves of one
     * drag, or of its Undo Move, are one change.
     */
    ProjectPanel.RenameParticipant treeParticipant() {
        return new ProjectPanel.RenameParticipant() {
            @Override
            public void willRename(Path from, Path to, Consumer<Boolean> proceed) {
                willRenameFile(from, to, proceed);
            }

            @Override
            public void beginMove(int count) {
                moveGroup = new ArrayList<>();
                moveGroupWhole = true;
                moveCount = count;
                moveWithoutEdits.clear();
                moveWithoutEditsAnswer = null;
            }

            @Override
            public void endMove(boolean undo) {
                endMove(undo, null);
            }

            @Override
            public void endMove(boolean undo, @Nullable String status) {
                moveEndStatus = status;
                if (renamesInFlight > 0) {
                    moveEndWaiting = undo; // a move's edit is still being recorded
                } else {
                    endTreeMove(undo);
                }
            }

            @Override
            public boolean refusedByUser() {
                return lastRenameRefused;
            }
        };
    }

    /** The edits of the drag-move under way, one per moved file; null when none is. */
    private java.util.@Nullable List<AppliedEdit> moveGroup;

    /** False once a folder moved in it: a folder cannot be moved back as one, so Undo Move is the way back. */
    private boolean moveGroupWhole;

    /** How many items the drag under way moves, for the one question asked about them all. */
    private int moveCount;

    /** The {@code .java} files of the drag that moved without their package line edited. */
    private final List<String> moveWithoutEdits = new ArrayList<>();

    /** The edit Undo Last Refactoring would revert when it came from a drag-move, so reverting it ends Undo Move. */
    private @Nullable AppliedEdit treeMoveEdit;

    /** Told when Undo Last Refactoring took back a drag-move, which the tree must no longer offer to undo. */
    private Runnable onTreeMoveUndone = () -> {};

    void setOnTreeMoveUndone(Runnable action) {
        onTreeMoveUndone = action == null ? () -> {} : action;
    }

    /** Ends the drag's group; true when it warned that jdtls left a package line as it was. */
    private boolean endTreeMove(boolean undo) {
        List<AppliedEdit> group = moveGroup;
        moveGroup = null;
        if (group == null) {
            return false;
        }
        // Only a drag in which jdtls edited something is a refactoring: a .txt dragged after a rename took the
        // rename's undo away, and became "Refactoring undone in 0 files".
        boolean edited = group.stream().anyMatch(e -> !e.files().isEmpty());
        if (undo) {
            // Undo Move took the drag back: it is not a refactoring to undo, and the drag's own edit is gone
            if (edited || (lastApplied != null && lastApplied == treeMoveEdit)) {
                lastApplied = null;
            }
            treeMoveEdit = null;
        } else if (edited) {
            lastApplied = moveGroupWhole ? merged(group) : null;
            treeMoveEdit = lastApplied;
            lookAtClosedFiles(lastApplied);
        } else {
            // a drag with no edit is the tree's newest move: an older drag's refactoring no longer ends it, nor does
            // its Undo Move take that refactoring's undo away
            treeMoveEdit = null;
        }
        moveEndStatus = null;
        boolean warned = !moveWithoutEdits.isEmpty();
        if (warned) {
            host.setError(tr(
                    "status.lsp.moveWithoutPackageEdit", String.join(", ", moveWithoutEdits), moveWithoutEdits.size()));
            moveWithoutEdits.clear();
        }
        moveWithoutEditsAnswer = null;
        return warned;
    }

    /** One edit made of several, in order: a file edited twice keeps its first text, a later move renames it. */
    static AppliedEdit merged(List<AppliedEdit> edits) {
        Map<Path, EditedFile> files = new LinkedHashMap<>();
        List<WorkspaceEditMapper.FileRename> renames = new ArrayList<>();
        List<Path> created = new ArrayList<>();
        for (AppliedEdit e : edits) {
            for (var r : e.renames()) {
                Path f = r.from().toAbsolutePath().normalize();
                Path t = r.to().toAbsolutePath().normalize();
                Map<Path, EditedFile> moved = new LinkedHashMap<>();
                files.forEach((p, ef) -> {
                    Path n = p.toAbsolutePath().normalize();
                    Path now = n.startsWith(f) ? t.resolve(f.relativize(n)) : p;
                    moved.put(now, new EditedFile(now, ef.before(), ef.after()));
                });
                files = moved;
            }
            for (EditedFile f : e.files()) {
                files.merge(f.path(), f, (old, now) -> new EditedFile(old.path(), old.before(), now.after()));
            }
            renames.addAll(e.renames());
            created.addAll(e.created());
        }
        return new AppliedEdit(List.copyOf(files.values()), List.copyOf(renames), List.copyOf(created));
    }

    /**
     * jdtls had no edit for a rename. When it could not say (still importing, or no answer), the file would move
     * with its package line and its users' imports as they were, with no word: ask first. When
     * it answered with nothing for a {@code .java} file moved to another folder, move it and say so (DF3).
     */
    private boolean renameWithoutEdits(Path from, Path to, boolean answered) {
        String name = PathDisplay.fileName(from);
        if (answered) {
            if (moveGroup != null) {
                moveWithoutEdits.add(name);
            } else {
                host.setError(tr("status.lsp.moveWithoutPackageEdit", name, 1));
            }
            return true;
        }
        Boolean asked = moveWithoutEditsAnswer;
        if (moveGroup != null && asked != null) {
            lastRenameRefused = !asked;
            return asked; // asked once for the whole drag
        }
        boolean rename = Objects.equals(from.getParent(), to.getParent());
        // A drag of several asks once, so it names them all, not only the first
        boolean many = moveGroup != null && moveCount > 1;
        boolean answer = confirmRenameWithoutEdits.test(
                many
                        ? tr("dialog.lsp.renameWithoutEdits.manyBody", name, moveCount - 1)
                        : tr(
                                rename
                                        ? "dialog.lsp.renameWithoutEdits.renameBody"
                                        : "dialog.lsp.renameWithoutEdits.body",
                                name));
        if (moveGroup != null) {
            moveWithoutEditsAnswer = answer;
        }
        lastRenameRefused = !answer;
        return answer;
    }

    /** The answer the user gave about moving without edits during the drag under way, or null when not asked. */
    private @Nullable Boolean moveWithoutEditsAnswer;

    /** Asks whether to rename a file jdtls could not edit for; a field so a test can answer. */
    Predicate<String> confirmRenameWithoutEdits = this::askRenameWithoutEdits;

    private boolean askRenameWithoutEdits(String body) {
        Alert confirm = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION, body, ButtonType.OK, ButtonType.CANCEL));
        confirm.initOwner(host.window());
        confirm.setTitle(tr("dialog.lsp.renameWithoutEdits.title"));
        confirm.setHeaderText(null);
        return Dialogs.showAndWait(confirm).orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private void treeRenamed(AppliedEdit edit, Path from, Path to, boolean folder) {
        Path f = from.toAbsolutePath().normalize();
        Path t = to.toAbsolutePath().normalize();
        List<EditedFile> files = new ArrayList<>();
        for (EditedFile e : edit.files()) {
            Path p = e.path().toAbsolutePath().normalize();
            Path now = p.startsWith(f) ? t.resolve(f.relativize(p)) : e.path();
            files.add(new EditedFile(now, e.before(), e.after()));
        }
        List<AppliedEdit> group = moveGroup;
        if (folder) {
            lastApplied = null; // a folder cannot be moved back as one: rename it back, and jdtls edits again
            moveGroupWhole = false;
        } else {
            List<WorkspaceEditMapper.FileRename> renames = new ArrayList<>(edit.renames());
            renames.add(new WorkspaceEditMapper.FileRename(from, to, false));
            lastApplied = new AppliedEdit(List.copyOf(files), List.copyOf(renames), edit.created());
            lookAtClosedFiles(lastApplied);
        }
        lspManager.notifyWatchedFiles(List.of(
                new LspManager.WatchedFile(from, LspManager.WatchedKind.DELETED),
                new LspManager.WatchedFile(to, LspManager.WatchedKind.CREATED)));
        if (group != null && lastApplied != null) {
            group.add(lastApplied);
        }
        // Saved only now that the move is recorded, off the FX thread and one after another (PERF-01, Pauta 6.2.0).
        List<EditorBuffer> toSave = new ArrayList<>();
        for (EditedFile e : files) {
            EditorBuffer b = ops.bufferForPath(e.path());
            if (b != null && b.isDirty() && b.getContent().equals(e.after())) {
                toSave.add(b);
            }
        }
        boolean dragMove = group != null;
        SaveChain.all(toSave, (b, then) -> ops.saveThen(b, saved -> then.accept(true)), done -> {
            if (!dragMove) { // a drag-move: the tree says what moved, not "Renamed to"
                // the saves above said "Saved /the/whole/path"; the rename is what happened (BT7)
                host.setStatus(tr("status.renamedTo", PathDisplay.fileName(to)));
            }
        });
    }

    /** What the user chose when Undo met a buffer the last refactoring edited. */
    enum RefactoringUndoChoice {
        ALL_FILES,
        THIS_FILE,
        CANCEL
    }

    /** Asks whether Undo should revert the whole refactoring; a field so a test can answer. */
    IntFunction<RefactoringUndoChoice> refactoringUndoChooser = this::askRefactoringUndo;

    private RefactoringUndoChoice askRefactoringUndo(int files) {
        ButtonType all = new ButtonType(tr("dialog.lsp.undoRefactoring.all", files), ButtonBar.ButtonData.OK_DONE);
        ButtonType one = new ButtonType(tr("dialog.lsp.undoRefactoring.thisFile"), ButtonBar.ButtonData.OTHER);
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(new Alert(
                Alert.AlertType.CONFIRMATION, tr("dialog.lsp.undoRefactoring.body", files), all, one, cancel));
        confirm.initOwner(host.window());
        confirm.setTitle(tr("dialog.lsp.undoRefactoring.title"));
        confirm.setHeaderText(null);
        var chosen = Dialogs.showAndWait(confirm).orElse(cancel);
        return chosen == all
                ? RefactoringUndoChoice.ALL_FILES
                : chosen == one ? RefactoringUndoChoice.THIS_FILE : RefactoringUndoChoice.CANCEL;
    }

    /**
     * Undo in {@code buffer}: when it still holds what the last refactoring left there (and so do the edit's
     * other files), asks whether to undo the refactoring everywhere. True when this took over the Undo — done
     * for all files, or cancelled; false leaves the ordinary per-file Undo to run.
     */
    boolean offerRefactoringUndo(@Nullable EditorBuffer buffer) {
        AppliedEdit edit = lastApplied;
        if (edit == null || buffer == null) {
            return false;
        }
        Path path = buffer.getPath();
        if (path == null || !holdsAfter(edit, path, buffer.getContent())) {
            return false; // edited since (or never part of it): an ordinary Undo
        }
        if (edit.files().stream().noneMatch(f -> f.path().equals(path))
                || !refactoringIntact(edit, closedOnDiskFor == edit ? closedOnDisk : Map.of())) {
            return false;
        }
        int files = edit.files().size() + edit.created().size();
        if (files < 2 && edit.renames().isEmpty()) {
            return false; // one file, nothing moved: the ordinary Undo is the whole of it
        }
        return switch (refactoringUndoChooser.apply(files)) {
            case ALL_FILES -> {
                undoRefactoring();
                yield true;
            }
            case CANCEL -> true;
            case THIS_FILE -> false;
        };
    }

    private static boolean holdsAfter(AppliedEdit edit, Path path, String text) {
        return edit.files().stream()
                .anyMatch(f -> f.path().equals(path) && f.after().equals(text));
    }

    /**
     * Whether every file of {@code edit} still holds what it left — in its tab, or on disk, where {@code onDisk}
     * says what each closed file was found to hold (read off the FX thread, {@link #closedFilesIntact}). A closed
     * file it does not know counts as changed.
     */
    private boolean refactoringIntact(AppliedEdit edit, Map<Path, Boolean> onDisk) {
        for (EditedFile f : edit.files()) {
            EditorBuffer open = ops.bufferForPath(f.path());
            boolean holds = open != null ? open.getContent().equals(f.after()) : onDisk.getOrDefault(f.path(), false);
            if (!holds) {
                return false;
            }
        }
        return true;
    }

    /** The closed files of {@code edit}: what reading them off the FX thread is asked. */
    private List<EditedFile> closedFiles(AppliedEdit edit) {
        return edit.files().stream()
                .filter(f -> ops.bufferForPath(f.path()) == null)
                .toList();
    }

    /** Reads each of {@code files} and says whether it holds what the refactoring left. Off the FX thread. */
    static Map<Path, Boolean> closedFilesIntact(List<EditedFile> files) {
        BlockingSites.enter("LspRefactoringUndo.closedFilesIntact");
        Map<Path, Boolean> out = new HashMap<>();
        for (EditedFile f : files) {
            boolean holds;
            try {
                holds = Files.readString(f.path()).equals(f.after());
            } catch (IOException | RuntimeException e) {
                holds = false;
            }
            out.put(f.path(), holds);
        }
        return out;
    }

    /**
     * What the closed files of the last refactoring held when it was recorded, read off the FX thread then, so the
     * Undo key's question ({@link #offerRefactoringUndo}) answers from memory. Undo Last Refactoring reads them again.
     */
    private Map<Path, Boolean> closedOnDisk = Map.of();

    private @Nullable AppliedEdit closedOnDiskFor;

    /** Reads the closed files of {@code edit}, the last refactoring now, off the FX thread for {@link #closedOnDisk}. */
    private void lookAtClosedFiles(@Nullable AppliedEdit edit) {
        if (edit == null) {
            return;
        }
        List<EditedFile> closed = closedFiles(edit);
        OffFx.then("refactoring-intact-look", () -> closedFilesIntact(closed), read -> {
            if (lastApplied == edit) {
                closedOnDiskFor = edit;
                closedOnDisk = read.or(Map.of());
            }
        });
    }

    /**
     * Reverts the last refactoring in every file it changed, moves its renamed files back and deletes the files it
     * created ({@code lsp.undoRefactoring}). The inverse is itself a workspace edit, so it goes through the same
     * checks, journal and tab remapping, and is saved the same way. Refused when any of the files changed since.
     */
    void undoRefactoring() {
        AppliedEdit edit = lastApplied;
        if (edit == null) {
            host.setStatus(tr("status.lsp.noRefactoringToUndo"));
            return;
        }
        if (undoingEdit || undoLooking) {
            return; // the one under way is still checking or applying
        }
        undoLooking = true;
        // The closed files are read off the FX thread (PERF-01, Pauta 6.2.0), then checked with the open ones.
        List<EditedFile> closed = closedFiles(edit);
        OffFx.then("refactoring-intact-look", () -> closedFilesIntact(closed), read -> {
            undoLooking = false;
            if (lastApplied != edit) {
                return; // another refactoring, or its undo, came in between
            }
            if (!refactoringIntact(edit, read.or(Map.of()))) {
                host.setError(tr("status.lsp.refactoringChangedSince"));
                return;
            }
            undoRefactoring(edit);
        });
    }

    private void undoRefactoring(AppliedEdit edit) {
        List<Either<TextDocumentEdit, ResourceOperation>> changes = new ArrayList<>();
        for (EditedFile f : edit.files()) {
            Position end = endOf(f.after());
            changes.add(Either.forLeft(new TextDocumentEdit(
                    new VersionedTextDocumentIdentifier(f.path().toUri().toString(), null),
                    List.of(Either.forLeft(new TextEdit(new Range(new Position(0, 0), end), f.before()))))));
        }
        for (int i = edit.renames().size() - 1; i >= 0; i--) {
            var r = edit.renames().get(i);
            changes.add(Either.forRight(
                    new RenameFile(r.to().toUri().toString(), r.from().toUri().toString())));
        }
        for (Path c : edit.created()) {
            changes.add(Either.forRight(new DeleteFile(c.toUri().toString())));
        }
        var inverse = new WorkspaceEdit(changes);
        WorkspaceEditMapper.Mapped mapped = WorkspaceEditMapper.map(inverse);
        if (mapped == null) {
            host.setError(tr("status.lsp.refactoringUndoFailed"));
            return;
        }
        int files = edit.files().size() + edit.created().size();
        undoingEdit = true;
        edits.beginReportedEdit();
        edits.applyWorkspaceEditsConfirmed(mapped, ok -> {
            undoingEdit = false;
            if (ok) {
                lastApplied = null;
                if (edit == treeMoveEdit) {
                    treeMoveEdit = null;
                    onTreeMoveUndone.run(); // the drag is taken back: Undo Move has nothing left (BF1)
                }
                Path[] made = newPackageFolders.remove(edit);
                if (made != null) {
                    // Move ▸ New package's folder goes with it (BT4), off the FX thread (PERF-01, Pauta 6.2.0), and
                    // jdtls hears it is gone: the next Move still offered the package
                    OffFx.then(
                            "refactoring-undo-folders",
                            () -> WorkspaceEditFiles.removeEmptyFolders(made[0], made[1]),
                            removed -> lspManager.notifyWatchedFiles(removed.or(List.<Path>of()).stream()
                                    .map(f -> new LspManager.WatchedFile(f, LspManager.WatchedKind.DELETED))
                                    .toList()));
                }
            }
            edits.reportEdit(ok, tr("status.lsp.refactoringUndone", files), tr("status.lsp.refactoringUndoFailed"));
        });
    }

    /** Folders Move ▸ New package created, by the refactoring that filled them, with their source root. */
    private final Map<AppliedEdit, Path[]> newPackageFolders = new IdentityHashMap<>();

    /** The position just past the end of {@code text}, in LSP's UTF-16 units. */
    static Position endOf(String text) {
        int line = 0;
        int lineStart = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                lineStart = i + 1;
            }
        }
        return new Position(line, text.length() - lineStart);
    }

    /**
     * Remembers what a workspace edit just applied, as Undo Last Refactoring reverts it (part of what follows every
     * edit, {@code LspWorkspaceEdits.afterWorkspaceEdit}): {@code touched} its live buffers, {@code before} their text
     * before it, {@code created} the files it made. Undo's own inverse edit is not remembered; neither is an edit
     * that deleted something.
     */
    void recordEdit(
            WorkspaceEditMapper.Mapped mapped,
            Set<EditorBuffer> touched,
            Map<EditorBuffer, String> before,
            Set<Path> created) {
        if (undoingEdit) {
            lastApplied = null;
        } else if (!touched.isEmpty() && mapped.deletes().isEmpty()) {
            List<EditedFile> files = new ArrayList<>();
            for (EditorBuffer b : touched) {
                Path path = b.getPath();
                if (path != null && !created.contains(path.toAbsolutePath().normalize())) {
                    files.add(new EditedFile(path, before.getOrDefault(b, ""), b.getContent()));
                }
            }
            lastApplied = new AppliedEdit(List.copyOf(files), List.copyOf(mapped.renames()), List.copyOf(created));
            lookAtClosedFiles(lastApplied);
        }
    }

    /** After Move ▸ New package: the folder it made goes with the refactoring that filled it, when one was applied. */
    void newPackageFolder(@Nullable AppliedEdit before, Path folder, Path root) {
        if (lastApplied != null && lastApplied != before) {
            newPackageFolders.put(lastApplied, new Path[] {folder, root}); // undo takes the folder back too
        }
    }
}
