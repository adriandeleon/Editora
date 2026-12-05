package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javafx.application.Platform;
import javafx.geometry.Bounds;

import com.editora.editor.EditorBuffer;
import com.editora.editor.git.GitHunk;
import com.editora.perf.OffFx;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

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
    }

    private final CoordinatorHost host;
    private final AgentChangeSets changes;
    private final Ops ops;
    private final Map<EditorBuffer, Tracked> tracked = new WeakHashMap<>();
    private @Nullable GitHunkPopup card;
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

    /** Looks at every open buffer again. */
    void refreshAll() {
        Map<Path, @Nullable String> since = changes.sinceReview();
        host.forEachBuffer(b -> refresh(b, since));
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
                b.setAgentChanges(null, "");
            }
            return;
        }
        Tracked t = tracked.get(b);
        if (t == null) {
            Tracked fresh = new Tracked();
            t = fresh;
            tracked.put(b, t);
            fresh.settle = new FxThrottle(SETTLE_MILLIS, false, () -> {
                if (tracked.get(b) == fresh) {
                    recompute(b, fresh);
                }
            });
            b.getArea().multiPlainChanges().subscribe(c -> {
                FxThrottle settle = fresh.settle;
                if (settle != null && tracked.get(b) == fresh) {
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
        CodeArea area = b.getArea();
        AgentHunks.Edit edit = AgentHunks.undo(area.getText(), b.narrowFirstLine(), h);
        area.replaceText(edit.start(), edit.end(), edit.text());
        host.setStatus(tr("status.agent.review.undone"));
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
