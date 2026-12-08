package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import javafx.application.Platform;
import javafx.geometry.Bounds;

import com.editora.editor.EditorBuffer;
import com.editora.editor.git.GitHunk;
import com.editora.perf.OffFx;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;

import static com.editora.i18n.Messages.tr;

/**
 * Agent changes in the editor: each open file an agent changed gets amber marks in its gutter where its text differs
 * from the text you last reviewed ({@link AgentChangeSets#sinceReview}), and each mark opens a card to <b>Keep</b> the
 * change (it goes into what you have reviewed) or <b>Undo</b> it (its old lines come back, one undoable edit).
 *
 * <p>The changes are a diff of the two texts, worked out off the JavaFX thread a moment after the text last changed,
 * so they are right whoever typed what (see {@code docs/agent-gutter-review-design.md}). FX thread only, but for
 * {@link AgentChangeSets}' listener, which only schedules.
 */
final class AgentReviewCoordinator {

    /** The name the diff runs under, off the JavaFX thread (PERF-01, Pauta 6.2.0). */
    static final String DIFF_SITE = "AgentReviewCoordinator.diff";

    /** How long after the last keystroke the marks are worked out again. */
    static final int SETTLE_MILLIS = 150;

    /** What the window gives it. */
    interface Ops {
        /** Opens the review of what agents changed since you last reviewed (Agent: Review Changes Since…). */
        void openReview();

        /** Shows {@code file} in the Project tree, for the delete there. */
        void revealInProject(Path file);

        /** Opens {@code file} as the active tab. */
        default void openFile(Path file) {}

        /**
         * The files with agent changes you have not reviewed changed: the tree, the tabs and the status bar show
         * {@code files}; {@code flipped} are the open buffers whose state changed (their tab header is redrawn).
         */
        default void pendingChanged(Set<Path> files, List<EditorBuffer> flipped) {}
    }

    /** What is known of one open buffer that has agent changes, or had. */
    private static final class Tracked {
        /** The text compared against, normalized; null when the agent created the file. */
        @Nullable
        String baseline;

        List<AgentHunks.Hunk> hunks = List.of();
        /** Counts refreshes, so an older diff landing late is dropped. */
        long generation;

        @Nullable
        FxThrottle settle;

        /** The buffer's text-change subscription, ended when the buffer closes. */
        @Nullable
        Subscription edits;

        /** Stops following the buffer: no settle pending, no text-change listener left behind. */
        void end() {
            FxThrottle s = settle;
            if (s != null) {
                s.cancel();
            }
            settle = null;
            Subscription e = edits;
            if (e != null) {
                e.unsubscribe();
            }
            edits = null;
        }
    }

    private final CoordinatorHost host;
    private final AgentChangeSets changes;
    private final Ops ops;
    private final Map<EditorBuffer, Tracked> tracked = new WeakHashMap<>();
    private @Nullable GitHunkPopup card;
    /** Closed files whose text on disk is not what you last reviewed (checked off the FX thread). */
    private Set<Path> pendingClosed = Set.of();
    /** What was last published ({@link Ops#pendingChanged}). */
    private Set<Path> published = Set.of();
    /** A file {@link #reviewNext} opened: its first change gets the caret once its marks are worked out. */
    private @Nullable Path jumpTo;
    /** The name the closed files' check runs under, off the JavaFX thread. */
    static final String CLOSED_SITE = "AgentReviewCoordinator.closed";

    private boolean refreshQueued;

    AgentReviewCoordinator(CoordinatorHost host, AgentChangeSets changes, Ops ops) {
        this.host = host;
        this.changes = changes;
        this.ops = ops;
        changes.setOnChanged(this::scheduleRefreshAll);
    }

    /** An agent wrote or a change was kept (any thread): every open buffer is looked at again, once. */
    private void scheduleRefreshAll() {
        synchronized (this) {
            if (refreshQueued) {
                return;
            }
            refreshQueued = true;
        }
        Platform.runLater(() -> {
            synchronized (this) {
                refreshQueued = false;
            }
            refreshAll();
        });
    }

    /**
     * A buffer closed: it is no longer followed (AGENTUI-1). Its entry used to stay in {@link #tracked} for good (the
     * settle action held the buffer, so the weak key was never cleared) and kept counting as a file to review after
     * Keep All. Its file now counts only through the closed files' check on disk.
     */
    void onBufferClosed(EditorBuffer b) {
        Tracked t = tracked.remove(b);
        if (t != null) {
            t.end();
            scheduleRefreshAll();
        }
    }

    /** Looks at every open buffer again. */
    void refreshAll() {
        Map<Path, @Nullable String> since = changes.sinceReview();
        Set<Path> open = new LinkedHashSet<>();
        Set<EditorBuffer> openBuffers = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        host.forEachBuffer(b -> {
            openBuffers.add(b);
            refresh(b, since);
            if (b.getPath() != null) {
                open.add(b.getPath());
            }
        });
        // A buffer that is no longer open is not followed, whether or not its close was reported (AGENTUI-1).
        for (java.util.Iterator<Map.Entry<EditorBuffer, Tracked>> it =
                        tracked.entrySet().iterator();
                it.hasNext(); ) {
            Map.Entry<EditorBuffer, Tracked> e = it.next();
            if (!openBuffers.contains(e.getKey())) {
                e.getValue().end();
                it.remove();
            }
        }
        Map<Path, @Nullable String> closed = new java.util.LinkedHashMap<>(since);
        closed.keySet().removeAll(open);
        OffFx.then(CLOSED_SITE, () -> changedOnDisk(closed), answer -> {
            Set<Path> now = answer.value();
            if (now != null) {
                pendingClosed = now;
                publish();
            }
        });
    }

    /** Pure but for reading files: those of {@code baselines} whose text on disk is not their baseline. */
    static Set<Path> changedOnDisk(Map<Path, @Nullable String> baselines) {
        Set<Path> out = new LinkedHashSet<>();
        for (Map.Entry<Path, @Nullable String> e : baselines.entrySet()) {
            Path file = e.getKey();
            try {
                boolean exists = Files.isRegularFile(file);
                if (e.getValue() == null) {
                    if (exists) {
                        out.add(file); // created by the agent, still there
                    }
                } else if (!exists
                        || !AgentHunks.normalized(Files.readString(file)).equals(AgentHunks.normalized(e.getValue()))) {
                    out.add(file);
                }
            } catch (java.io.IOException | RuntimeException unreadable) {
                // not readable as text: nothing to show
            }
        }
        return out;
    }

    /** Every file with agent changes you have not reviewed: open ones with marks, then closed ones changed on disk. */
    Set<Path> pendingFiles() {
        Set<Path> out = new LinkedHashSet<>();
        for (Map.Entry<EditorBuffer, Tracked> e : tracked.entrySet()) {
            Path file = e.getKey().getPath();
            if (file != null && !e.getValue().hunks.isEmpty()) {
                out.add(file);
            }
        }
        out.addAll(pendingClosed);
        return out;
    }

    /** Tells the window what has agent changes to review, when that changed. */
    private void publish() {
        Set<Path> now = pendingFiles();
        if (now.equals(published)) {
            return;
        }
        List<EditorBuffer> flipped = new ArrayList<>();
        host.forEachBuffer(b -> {
            Path file = b.getPath();
            if (file != null && published.contains(file) != now.contains(file)) {
                flipped.add(b);
            }
        });
        published = Set.copyOf(now);
        ops.pendingChanged(published, flipped);
    }

    /**
     * {@code agent.reviewNext} (and the status bar's count): the next agent change in the active file, or else the
     * first change of the next file that has some, opened.
     */
    void reviewNext() {
        EditorBuffer b = active();
        if (b != null && !b.agentChanges().isEmpty()) {
            stepChange(true);
            return;
        }
        List<Path> files = new ArrayList<>(pendingFiles());
        if (files.isEmpty()) {
            host.setStatus(tr("status.agent.review.nothing"));
            return;
        }
        Path current = b == null ? null : b.getPath();
        int at = current == null ? -1 : files.indexOf(current);
        Path next = files.get((at + 1) % files.size());
        jumpTo = next;
        ops.openFile(next);
    }

    /** A buffer came to front (or opened): its marks, from what the change sets know now. */
    void bufferShown(@Nullable EditorBuffer b) {
        if (b != null) {
            refresh(b, changes.sinceReview());
        }
    }

    private static boolean reviewable(EditorBuffer b) {
        return b.getPath() != null && !b.encryption().isEncrypted() && !b.isLargeFile();
    }

    /** Works out {@code b}'s marks against its baseline in {@code since}, or clears them when it has none. */
    private void refresh(EditorBuffer b, Map<Path, @Nullable String> since) {
        Path file = b.getPath();
        if (file == null || !reviewable(b) || !host.isLocalBuffer(b) || !since.containsKey(file)) {
            Tracked t = tracked.remove(b);
            if (t != null) {
                t.end();
                b.setAgentChanges(null, "");
                publish();
            }
            return;
        }
        Tracked t = tracked.get(b);
        if (t == null) {
            Tracked fresh = new Tracked();
            t = fresh;
            tracked.put(b, t);
            // The settle action holds the buffer weakly: a value that held its WeakHashMap key strongly kept every
            // closed buffer (document, area, undo history) alive for good (AGENTUI-1).
            java.lang.ref.WeakReference<EditorBuffer> ref = new java.lang.ref.WeakReference<>(b);
            fresh.settle = new FxThrottle(SETTLE_MILLIS, false, () -> {
                EditorBuffer still = ref.get();
                if (still != null && tracked.get(still) == fresh) {
                    recompute(still, fresh);
                }
            });
            fresh.edits = b.getArea().multiPlainChanges().subscribe(c -> {
                FxThrottle settle = fresh.settle;
                EditorBuffer still = ref.get();
                if (settle != null && still != null && tracked.get(still) == fresh) {
                    settle.request();
                }
            });
            b.setOnAgentChangeClick(line -> peek(b, line));
        }
        String baseline = since.get(file);
        t.baseline = baseline == null ? null : AgentHunks.normalized(baseline);
        recompute(b, t);
    }

    /** The diff of {@code b}'s text against its baseline, off the FX thread; the newest one lands. */
    private void recompute(EditorBuffer b, Tracked t) {
        long generation = ++t.generation;
        String baseline = t.baseline == null ? "" : t.baseline;
        String now = b.getContent();
        OffFx.then(DIFF_SITE, () -> AgentHunks.diff(baseline, now), answer -> {
            List<AgentHunks.Hunk> hunks = answer.value();
            if (hunks == null || t.generation != generation || tracked.get(b) != t) {
                return;
            }
            t.hunks = hunks;
            b.setAgentChanges(hunks.stream().map(AgentHunks.Hunk::toGitHunk).toList(), tooltip(b));
            publish();
            Path file = b.getPath();
            if (file != null && file.equals(jumpTo) && !hunks.isEmpty() && host.activeBuffer() == b) {
                jumpTo = null;
                int line = b.stepAgentChange(-1, true);
                if (line >= 0) {
                    reveal(b, line);
                }
            }
        });
    }

    /** "Agent change · Turn 3 · Editora Agent — click to review", naming the newest turn that wrote the file. */
    private String tooltip(EditorBuffer b) {
        Path file = b.getPath();
        for (AgentChangeSets.Turn turn : changes.turns()) {
            if (file != null && turn.before().containsKey(file)) {
                return tr("agent.review.tooltip", AgentChangeSets.name(turn));
            }
        }
        return tr("agent.review.tooltipPlain");
    }

    /** The change on area {@code line} of {@code b}, as worked out, or null. */
    private AgentHunks.@Nullable Hunk hunkOn(EditorBuffer b, int line) {
        Tracked t = tracked.get(b);
        GitHunk shown = b.agentChangeAt(line);
        if (t == null || shown == null) {
            return null;
        }
        for (AgentHunks.Hunk h : t.hunks) {
            if (h.newStart() == shown.line() && h.newLines().equals(shown.newLines())) {
                return h;
            }
        }
        return null;
    }

    private @Nullable EditorBuffer active() {
        return host.activeBuffer();
    }

    private static int caretLine(EditorBuffer b) {
        return b.getFocusedArea().getCurrentParagraph();
    }

    // --- commands ----------------------------------------------------------------------------------

    /** {@code agent.peekChange}: the card for the agent change at the caret. */
    void peekChange() {
        EditorBuffer b = active();
        if (b != null) {
            peek(b, caretLine(b));
        }
    }

    /** {@code agent.keepChange}: keeps the agent change at the caret. */
    void keepChange() {
        EditorBuffer b = active();
        if (b != null) {
            keep(b, caretLine(b));
        }
    }

    /** {@code agent.undoChange}: undoes the agent change at the caret. */
    void undoChange() {
        EditorBuffer b = active();
        if (b != null) {
            undo(b, caretLine(b));
        }
    }

    /** {@code agent.nextChange} / {@code agent.previousChange}: the caret to the next agent change, wrapping. */
    void stepChange(boolean forward) {
        EditorBuffer b = active();
        if (b == null) {
            return;
        }
        int line = b.stepAgentChange(caretLine(b), forward);
        if (line < 0) {
            host.setStatus(tr("status.agent.review.none"));
            return;
        }
        reveal(b, line);
    }

    /**
     * Keeps every agent change in {@code files} (the turn summary's Keep All): an open file as its buffer is now, a
     * closed one as it is on disk (read off the FX thread).
     */
    void keepFiles(java.util.Collection<Path> files) {
        Map<Path, String> open = new java.util.HashMap<>();
        host.forEachBuffer(b -> {
            if (b.getPath() != null && files.contains(b.getPath())) {
                open.put(b.getPath(), b.getContent());
            }
        });
        List<Path> all = List.copyOf(files);
        OffFx.then(
                CLOSED_SITE,
                () -> {
                    Map<Path, String> texts = new java.util.HashMap<>(open);
                    for (Path f : all) {
                        if (!texts.containsKey(f)) {
                            try {
                                texts.put(f, Files.isRegularFile(f) ? Files.readString(f) : "");
                            } catch (java.io.IOException | RuntimeException unreadable) {
                                // left to review
                            }
                        }
                    }
                    return texts;
                },
                answer -> {
                    Map<Path, String> texts = answer.value();
                    if (texts != null) {
                        texts.forEach(changes::keep);
                        host.setStatus(tr("status.agent.review.keptFiles", texts.size()));
                    }
                });
    }

    /** {@code agent.keepFile}: keeps every agent change in the active file. */
    void keepFile() {
        EditorBuffer b = active();
        Tracked t = b == null ? null : tracked.get(b);
        Path file = b == null ? null : b.getPath();
        if (b == null || t == null || file == null || t.hunks.isEmpty()) {
            host.setStatus(tr("status.agent.review.none"));
            return;
        }
        int n = t.hunks.size();
        changes.keep(file, b.getContent());
        host.setStatus(tr("status.agent.review.keptFile", n, b.getTitle()));
    }

    /**
     * {@code agent.undoFile}: puts the active file back as you last reviewed it, as one undoable edit. A file the agent
     * created is shown in the Project tree instead, for its usual Delete there.
     */
    void undoFile() {
        EditorBuffer b = active();
        Tracked t = b == null ? null : tracked.get(b);
        Path file = b == null ? null : b.getPath();
        if (b == null || t == null || file == null || t.hunks.isEmpty()) {
            host.setStatus(tr("status.agent.review.none"));
            return;
        }
        if (t.baseline == null) {
            ops.revealInProject(file);
            host.setStatus(tr("status.agent.review.createdFile", b.getTitle()));
            return;
        }
        if (b.isNarrowed()) {
            host.setStatus(tr("status.agent.review.widenFirst"));
            return;
        }
        if (!b.isEditable()) {
            host.setStatus(tr("status.agent.review.readOnly"));
            return;
        }
        CodeArea area = b.getArea();
        AgentHunks.Edit edit = AgentHunks.edit(area.getText(), t.baseline);
        area.replaceText(edit.start(), edit.end(), edit.text());
        host.setStatus(tr("status.agent.review.undoneFile", t.hunks.size(), b.getTitle()));
    }

    void keep(EditorBuffer b, int line) {
        Tracked t = tracked.get(b);
        AgentHunks.Hunk h = hunkOn(b, line);
        Path file = b.getPath();
        if (t == null || h == null || file == null) {
            host.setStatus(tr("status.agent.review.noneHere"));
            return;
        }
        if (!stillHolds(b, t, h, false)) {
            return;
        }
        changes.keep(file, AgentHunks.keep(t.baseline == null ? "" : t.baseline, h));
        host.setStatus(tr("status.agent.review.kept"));
    }

    void undo(EditorBuffer b, int line) {
        AgentHunks.Hunk h = hunkOn(b, line);
        if (h == null) {
            host.setStatus(tr("status.agent.review.noneHere"));
            return;
        }
        if (!b.isEditable()) {
            host.setStatus(tr("status.agent.review.readOnly"));
            return;
        }
        Tracked t = tracked.get(b);
        if (t == null || !stillHolds(b, t, h, true)) {
            return;
        }
        CodeArea area = b.getArea();
        AgentHunks.Edit edit = AgentHunks.undo(area.getText(), b.narrowFirstLine(), h);
        area.replaceText(edit.start(), edit.end(), edit.text());
        host.setStatus(tr("status.agent.review.undone"));
    }

    /**
     * Whether {@code h} is still where its lines say: Keep and Undo act on it only then. Undo ({@code shown}) edits the
     * text shown, so a change that starts or ends outside a narrowed region asks to widen the file first (AGENTUI-5);
     * Keep edits the baseline and looks at the whole file. A change that typing since moved or changed is worked out
     * again, and the status asks to try again (AGENTUI-6).
     */
    private boolean stillHolds(EditorBuffer b, Tracked t, AgentHunks.Hunk h, boolean shown) {
        String text = shown ? b.getArea().getText() : b.getContent();
        int first = shown ? b.narrowFirstLine() : 0;
        if (AgentHunks.holds(text, first, h)) {
            return true;
        }
        int start = h.newStart() - first;
        if (b.isNarrowed()
                && (start < 0
                        || start + h.newLines().size() > AgentHunks.lines(text).size())) {
            host.setStatus(tr("status.agent.review.widenFirstOne"));
        } else {
            host.setStatus(tr("status.agent.review.stale"));
            recompute(b, t);
        }
        return false;
    }

    /** Shows the card for the agent change on area {@code line} of {@code b}. */
    void peek(EditorBuffer b, int line) {
        GitHunk hunk = b.agentChangeAt(line);
        if (hunk == null) {
            host.setStatus(tr("status.agent.review.noneHere"));
            return;
        }
        List<GitHunk> all = b.agentChanges();
        int index = all.indexOf(hunk);
        CodeArea area = b.getFocusedArea();
        int first = Math.max(
                0,
                Math.min(hunk.line() - b.narrowFirstLine(), area.getParagraphs().size() - 1));
        int last = Math.min(first + hunk.markerCount() - 1, area.getParagraphs().size() - 1);
        double[] anchor = GitHunkCoordinator.anchor(area, first, last);
        if (anchor == null) {
            reveal(b, first);
            area.layout();
            anchor = GitHunkCoordinator.anchor(area, first, last);
            if (anchor == null) {
                Bounds whole = area.localToScene(area.getBoundsInLocal());
                anchor = new double[] {whole.getMinX() + 48, whole.getMinY() + 24, whole.getMinY() + 24};
            }
        }
        if (card == null) {
            card = new GitHunkPopup(host.overlayHost(), GitHunkPopup.Mode.AGENT);
        }
        int at = first;
        card.show(
                hunk,
                tr("agent.review.cardTitle", index + 1, all.size(), tooltipTurn(b)),
                host.settings().getFontFamily(),
                host.settings().getFontSize(),
                anchor,
                new GitHunkPopup.Actions(
                        () -> undo(b, at),
                        () -> keep(b, at),
                        () -> stepAndPeek(b, at, false),
                        () -> stepAndPeek(b, at, true),
                        ops::openReview,
                        () -> host.setStatus(tr("status.git.hunk.copied"))));
    }

    /** The newest turn that wrote {@code b}'s file, named; "" for none. */
    private String tooltipTurn(EditorBuffer b) {
        Path file = b.getPath();
        for (AgentChangeSets.Turn turn : changes.turns()) {
            if (file != null && turn.before().containsKey(file)) {
                return AgentChangeSets.name(turn);
            }
        }
        return "";
    }

    private void stepAndPeek(EditorBuffer b, int fromLine, boolean forward) {
        int line = b.stepAgentChange(fromLine, forward);
        if (line >= 0) {
            reveal(b, line);
            Platform.runLater(() -> peek(b, line)); // after the scroll has laid the line out
        }
    }

    private static void reveal(EditorBuffer b, int line) {
        CodeArea area = b.getFocusedArea();
        area.moveTo(Math.clamp(line, 0, area.getParagraphs().size() - 1), 0);
        area.requestFollowCaret();
    }

    /** The changes worked out for {@code b}, for tests. */
    List<AgentHunks.Hunk> hunksFor(EditorBuffer b) {
        Tracked t = tracked.get(b);
        return t == null ? List.of() : t.hunks;
    }

    /** Whether {@code b} is followed (tests). */
    boolean tracks(EditorBuffer b) {
        return tracked.containsKey(b);
    }
}
