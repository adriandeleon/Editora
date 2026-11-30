package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.text.LanguageRegistry;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Code intelligence in a diff of a file (a working-tree change, a file against HEAD or a revision). It answers where
 * the caret is on a line of the file: on the file's side, on the revision side's unchanged lines (the same lines of
 * the file), and on the unified view's context and file lines. There Show Hover answers over the diff, and Go to
 * Definition, Find References and Reveal in Map open the file at the same place and act from it.
 *
 * <p>On a line the file does not have (a changed line of the revision side, a removed line in the unified view) Show
 * Hover and Go to Definition ask the file's language server about the revision itself: its whole text is lent to the
 * server as a temporary document ({@link RevisionDocument}) for that one request and closed when the answer comes, or
 * after {@link #ANSWER_WAIT} without one. A definition in the revision moves the diff's caret there; one elsewhere opens
 * as usual. Find References and Reveal in Map say the line is not in the file. A diff of two revisions has no file: the
 * commands do there what they do anywhere else. FX thread; the server is asked off it.
 */
final class DiffCodeIntel {

    /** How long a revision's document stays lent without an answer before it is closed anyway. */
    static final Duration ANSWER_WAIT = Duration.seconds(15);

    private final MainController mc;

    /** {@link #ANSWER_WAIT}; shortened by a test, which does not wait 15 seconds for a server that never answers. */
    Duration answerWait = ANSWER_WAIT;

    DiffCodeIntel(MainController mc) {
        this.mc = mc;
    }

    /** Where the keyboard is in a diff's file side: the pane, the file and its 0-based line and column. */
    record At(DiffViewerPane pane, Path file, CodeArea area, int line, int column) {}

    /**
     * Where the keyboard is on a line of a diff's revision the file does not have: the revision's {@code text}, lent as
     * {@code document}, and its 0-based line and column.
     */
    record RevisionAt(
            DiffViewerPane pane, Path file, CodeArea area, Path document, String text, int line, int column) {}

    /** The caret on the active diff's file side, or null when the keyboard is not there. */
    @Nullable
    At at() {
        DiffViewerPane pane = new DiffOpsHost(mc).activeDiffPane();
        Path file = pane == null ? null : pane.localFile();
        CodeArea area = pane == null ? null : pane.caretArea(); // either side, or the unified view
        int[] caret = pane == null ? null : pane.localCaret();
        return pane == null || file == null || area == null || caret == null
                ? null
                : new At(pane, file, area, caret[0], caret[1]);
    }

    /**
     * The caret on a line of the active diff's revision the file does not have, or null: not there, or the file has
     * no language server to ask ({@link RevisionDocument#documentFor}).
     */
    @Nullable
    RevisionAt revisionAt() {
        DiffViewerPane pane = new DiffOpsHost(mc).activeDiffPane();
        Path file = pane == null ? null : pane.localFile();
        CodeArea area = pane == null ? null : pane.caretArea();
        int[] caret = pane == null ? null : pane.revisionCaret();
        String text = pane == null ? null : pane.revisionText();
        Path document = file == null || text == null ? null : RevisionDocument.documentFor(file, text);
        return pane == null || file == null || area == null || caret == null || text == null || document == null
                ? null
                : new RevisionAt(pane, file, area, document, text, caret[0], caret[1]);
    }

    /**
     * The keyboard is in a diff of a file, on a line the file does not have (a changed line of the revision side, a
     * removed line in the unified view): says so, and the command does nothing else (true). False elsewhere.
     */
    private boolean onALineNotInTheFile() {
        DiffViewerPane pane = new DiffOpsHost(mc).activeDiffPane();
        if (pane == null || pane.localFile() == null || pane.caretArea() == null) {
            return false;
        }
        mc.setStatus(tr("status.diff.lineNotInFile"));
        return true;
    }

    /** {@code lsp.hover} in a diff: the file's or the revision's hover at the caret, over the diff. False elsewhere. */
    boolean hover() {
        At at = at();
        if (at == null) {
            RevisionAt rev = revisionAt();
            if (rev == null) {
                return onALineNotInTheFile();
            }
            lent(
                    rev,
                    (done, expired) -> mc.lspCoordinator.popups.showHoverOfLent(
                            rev.area(),
                            rev.document(),
                            rev.line(),
                            rev.column(),
                            done,
                            expired,
                            text -> RevisionDocument.shownHover(rev.file(), text)));
            return true;
        }
        EditorBuffer open = mc.openBufferFor(at.file());
        if (open != null && staleAgainst(at, open)) {
            return true;
        }
        if (open != null) {
            mc.lspCoordinator.popups.showHoverIn(at.area(), open, at.line(), at.column());
        } else {
            // The server answers for a file it has open: a background tab opens it, as a search result does.
            mc.openBackgroundBufferAsync(at.file(), b -> {
                if (b != null) {
                    mc.lspCoordinator.popups.showHoverIn(at.area(), b, at.line(), at.column());
                }
            });
        }
        return true;
    }

    /**
     * {@code lsp.gotoDefinition} in a diff: from the file at the caret's place ({@link #fromFile}), or, on a line of
     * the revision the file does not have, the revision's own definition: in the revision the diff's caret moves
     * there, elsewhere it opens. False when not in a diff's file.
     */
    boolean definition(Runnable fromFile) {
        if (at() != null) {
            return fromFile(fromFile);
        }
        RevisionAt rev = revisionAt();
        if (rev == null) {
            return onALineNotInTheFile();
        }
        lent(
                rev,
                (done, expired) -> mc.lspManager.definition(
                        rev.document(),
                        rev.line(),
                        rev.column(),
                        targets -> {
                            if (targets.isEmpty() && !expired.getAsBoolean() && fromOutline(rev, done, expired)) {
                                return;
                            }
                            boolean late = expired.getAsBoolean();
                            done.run();
                            if (!late) { // an answer after the loan ended moves no caret long after the ask
                                goTo(rev, targets);
                            }
                        },
                        why -> {
                            boolean late = expired.getAsBoolean();
                            done.run();
                            if (late) {
                                return;
                            }
                            mc.setError(
                                    "timeout".equals(why)
                                            ? tr("status.lsp.navigationTimedOut")
                                            : tr("status.lsp.navigationFailed", why));
                        }));
        return true;
    }

    /**
     * Go to Definition of the name at the revision's caret from the revision's own outline, when its server answered
     * nothing: jdtls finds no place for a declaration in a document that is not on disk, the revision's own methods and
     * fields among them. Ends the loan ({@code done}) once the outline is read. False when the caret is on no name.
     */
    private boolean fromOutline(RevisionAt rev, Runnable done, BooleanSupplier expired) {
        String name = RevisionDocument.identifierAt(rev.text(), rev.line(), rev.column());
        if (name == null) {
            return false;
        }
        mc.lspManager.documentSymbols(rev.document(), symbols -> {
            boolean late = expired.getAsBoolean();
            done.run();
            if (!late) {
                int[] at = RevisionDocument.declaredIn(symbols, name, rev.text());
                goTo(rev, at == null ? List.of() : List.of(new LspManager.Target(rev.document(), at[0], at[1])));
            }
        });
        return true;
    }

    /** Goes to the first of a revision's definition targets: in the revision itself, a workspace file, a library. */
    private void goTo(RevisionAt rev, List<LspManager.Target> targets) {
        if (targets.isEmpty()) {
            mc.setStatus(tr("status.lsp.noDefinition"));
            return;
        }
        LspManager.Target t = targets.getFirst();
        Path file = t.file();
        if (file != null && sameDocument(file, rev.document())) {
            // A place in the revision: never opened as a file (it is none), the diff's caret goes there.
            if (rev.pane().revealRevisionLine(t.line(), t.character())) {
                mc.setStatus(tr("status.diff.inRevision", t.line() + 1));
            }
        } else if (file != null && RevisionDocument.is(file)) {
            // Another diff's revision (or one the server spelled past recognition): no file to open.
            mc.setStatus(tr("status.lsp.noDefinition"));
        } else if (file != null) {
            mc.lspCoordinator.navigation.openTarget(rev.file(), t);
        } else if (t.classFileUri() != null) {
            // A library class (jdt://): read through the file's own session, which the lent revision shares.
            mc.lspCoordinator.navigation.openLibraryFrame(rev.file(), t.classFileUri(), t.line());
        }
    }

    /** Whether the server's {@code target} is the revision's {@code document} (as it spells the URI back). */
    static boolean sameDocument(Path target, Path document) {
        if (target.equals(document)
                || target.toAbsolutePath()
                        .normalize()
                        .equals(document.toAbsolutePath().normalize())) {
            return true;
        }
        // A server may spell the URI back respelled: links resolved (macOS /var → /private/var), a drive letter's case.
        // The name carries the revision's digest, so the same revision name is the same document.
        Path a = target.getFileName();
        Path b = document.getFileName();
        return a != null
                && b != null
                && RevisionDocument.is(target)
                && a.toString().equalsIgnoreCase(b.toString());
    }

    /**
     * Lends {@code rev}'s revision to the file's running server and asks it {@code ask}, handing it the end of the
     * loan, which {@code ask} runs once answered. The loan ends after {@link #ANSWER_WAIT} in any case, so no answer
     * leaves the document open on the server. The file is opened in a background tab first when no tab has it, which
     * starts its server; a server that is not running yet is said.
     */
    private void lent(RevisionAt rev, java.util.function.BiConsumer<Runnable, BooleanSupplier> ask) {
        if (!mc.config.getSettings().isLspSupport()) {
            mc.setStatus(tr("status.diff.revisionLspOff")); // no tab opened for a server that will not start
            return;
        }
        String language = LanguageRegistry.forFileName(String.valueOf(rev.file().getFileName()));
        if (!RevisionDocument.fits(rev.text(), language, mc.config.getSettings().getLargeFileThreshold())) {
            mc.setStatus(tr("status.diff.revisionTooLarge"));
            return;
        }
        if (mc.openBufferFor(rev.file()) != null) {
            lendNow(rev, ask, false);
        } else {
            mc.openBackgroundBufferAsync(rev.file(), b -> lendNow(rev, ask, true));
        }
    }

    private void lendNow(RevisionAt rev, java.util.function.BiConsumer<Runnable, BooleanSupplier> ask, boolean opened) {
        Runnable loan = mc.lspManager.lendDocument(rev.document(), RevisionDocument.lentText(rev.file(), rev.text()));
        if (loan == null) {
            // Just opened, the file's server is only starting: say so, rather than that there is none.
            mc.setStatus(tr(
                    opened ? "status.diff.revisionServerStarting" : "status.diff.revisionNoServer",
                    rev.file().getFileName()));
            return;
        }
        AtomicBoolean ended = new AtomicBoolean();
        PauseTransition wait = new PauseTransition(answerWait);
        Runnable end = () -> {
            if (ended.compareAndSet(false, true)) {
                wait.stop();
                loan.run(); // didClose: the revision's document is never left open on the server
            }
        };
        wait.setOnFinished(e -> end.run());
        wait.play();
        try {
            ask.accept(end, ended::get);
        } catch (RuntimeException e) {
            end.run();
            throw e;
        }
    }

    /**
     * Whether the diff's file side no longer matches {@code open}, the file's buffer, on the caret's line (the file was
     * edited after the diff was made, or a result is being edited in the diff): then the line would be asked of
     * another line of the file, so the status says to refresh the diff and nothing is asked.
     */
    private boolean staleAgainst(At at, EditorBuffer open) {
        String shown = at.pane().localText();
        if (shown == null || sameLine(shown, open.getContent(), at.line())) {
            return false;
        }
        mc.setStatus(tr("status.diff.outOfDate"));
        return true;
    }

    /** Whether line {@code line} (0-based) of {@code a} and of {@code b} is the same text (both lack it: true). Pure. */
    static boolean sameLine(String a, String b, int line) {
        String x = lineOf(a, line);
        String y = lineOf(b, line);
        return x == null ? y == null : x.equals(y);
    }

    private static @Nullable String lineOf(String text, int line) {
        int start = 0;
        for (int i = 0; i < line; i++) {
            int nl = text.indexOf('\n', start);
            if (nl < 0) {
                return null;
            }
            start = nl + 1;
        }
        int end = text.indexOf('\n', start);
        String l = end < 0 ? text.substring(start) : text.substring(start, end);
        return l.endsWith("\r") ? l.substring(0, l.length() - 1) : l;
    }

    /**
     * {@code lsp.findReferences} and {@code projectMap.revealActiveFile} in a diff (and {@code lsp.gotoDefinition} on
     * the file's lines): opens the file at the caret's place and runs {@code then} from there. False when not in a
     * diff's file side.
     */
    boolean fromFile(Runnable then) {
        At at = at();
        if (at == null) {
            return onALineNotInTheFile();
        }
        EditorBuffer open = mc.openBufferFor(at.file());
        if (open != null && staleAgainst(at, open)) {
            return true;
        }
        mc.setStatus(tr("status.diff.fromFile", at.file().getFileName()));
        mc.fileWorkflows.openThen(at.file(), () -> {
            mc.sessions.gotoInFile(at.file(), at.line() + 1, at.column() + 1);
            then.run();
        });
        return true;
    }
}
