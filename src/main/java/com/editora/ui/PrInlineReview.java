package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.config.SharedConfig;
import com.editora.config.StoredPrDrafts;
import com.editora.editor.UiZoom;
import com.editora.github.Forge;
import com.editora.github.ForgeReview;
import com.editora.github.GhInvocation;
import com.editora.github.PrLineDraft;
import com.editora.github.PrThreads;
import com.editora.i18n.Messages;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * Line comments on a pull request, in its review tab and the file diffs opened from it: the threads already on
 * GitHub (read with {@link PrThreads}), marked in each diff's gutter and shown in a card at their line to read, reply
 * to, resolve or unresolve; and the comments the user drafts on lines of either side, kept here (with the review tab,
 * and in {@code reviews.json} against a crash) until the review is submitted, when they go with it as its line
 * comments. Nothing reaches GitHub but
 * what the user sends: a reply, a resolve, or the review.
 */
final class PrInlineReview {

    /** What it needs from the window. */
    interface Host {
        OverlayHost overlayHost();

        void setStatus(String message);

        /** Runs one {@code gh} call in {@code dir}; the answer comes on the FX thread. */
        void gh(Path dir, GhInvocation call, Consumer<ProcessRunner.Result> done);

        void installKeys(TextInputControl control);

        void openUrl(String url);

        /** Asks a yes/no question; true for yes. */
        boolean confirm(Confirm.Question question);

        /** Where drafts are kept so a crash does not lose them; null keeps them in memory only (a test's host). */
        default @Nullable SharedConfig shared() {
            return null;
        }

        /** How this forge's threads are read, replied to and resolved (GitHub's unless told otherwise). */
        default ForgeReview review() {
            return Forge.GITHUB.review();
        }

        /** {@code key}'s text in this forge's words (the GitHub catalog keys, GitLab's for GitLab). */
        default String text(String key, Object... args) {
            return Messages.tr(key, args);
        }
    }

    /** One pull request's inline review: where it is, what it is pinned to, its drafts and threads, its diffs. */
    static final class State {
        final Path dir;
        final int number;
        String url = "";
        String head = "";
        final List<PrLineDraft> drafts = new ArrayList<>();
        List<PrThreads.Thread> threads = List.of();
        /** The open file diffs, by the file's path in the pull request. */
        final Map<String, DiffViewerPane> panes = new HashMap<>();
        /** A reply that could not be sent, by thread id: the card shows it again rather than losing it. */
        final Map<String, String> unsentReplies = new HashMap<>();
        /** Drafts kept from an earlier head (their lines may have moved): shown to be read or deleted, never sent. */
        final List<PrLineDraft> earlierDrafts = new ArrayList<>();
        /** Whether the drafts kept for this pull request were looked for (once, at the first pin). */
        boolean restored;

        @Nullable
        PrReviewPane tab;

        State(Path dir, int number) {
            this.dir = dir;
            this.number = number;
        }
    }

    private final Host host;
    private final Map<GitHubCoordinator.ReviewKey, State> states = new HashMap<>();

    PrInlineReview(Host host) {
        this.host = host;
    }

    /** The state of the review of {@code key}, made on first use. */
    State state(GitHubCoordinator.ReviewKey key) {
        return states.computeIfAbsent(key, k -> new State(k.dir(), k.number()));
    }

    /** The state of the review of {@code key} while its tab is open, else null. */
    @Nullable
    State existing(GitHubCoordinator.ReviewKey key) {
        return states.get(key);
    }

    /**
     * The review tab of {@code key} closed: its drafts and threads go with it, and the file diffs opened from it no
     * longer take line comments (one written there would wait for a Submit that no tab can make).
     */
    void closed(GitHubCoordinator.ReviewKey key) {
        State gone = states.remove(key);
        if (gone != null) {
            // Asked before the tab closed (or there were none): what was kept for a crash goes too.
            SharedConfig shared = host.shared();
            if (shared != null && !gone.url.isBlank()) {
                shared.setPrDrafts(gone.url, null);
            }
            gone.panes.values().forEach(p -> {
                p.setLineHook(null);
                p.refreshReviewMarks();
            });
            gone.panes.clear();
        }
    }

    /** The tab shows {@code state}'s review: its summary line, and a close question while drafts wait. */
    void attachTab(State state, PrReviewPane tab) {
        state.tab = tab;
        tab.setReviewState(state.drafts::size, () -> summaryText(state), () -> {
            List<javafx.scene.Node> cards = new ArrayList<>();
            state.earlierDrafts.forEach(d -> cards.add(earlierDraftCard(state, d)));
            unplaced(state).forEach(t -> cards.add(unplacedCard(state, t)));
            return cards;
        });
    }

    /**
     * The threads GitHub places on no line of the diff (outdated: their lines are gone from the head), which no
     * gutter can mark: the review tab lists them, to be read, answered and resolved there. Pure.
     */
    static List<PrThreads.Thread> unplaced(State state) {
        if (state.head.isBlank()) {
            // Not pinned (the head moved while the tab loaded): GitHub's lines are the new head's and the diff shown
            // may be the older one's, so no thread is marked on a line; they are all listed instead.
            return state.threads;
        }
        return state.threads.stream().filter(t -> !t.placed()).toList();
    }

    /** A draft kept from an earlier head, in the review tab: its place and text, to copy or delete. Never sent. */
    javafx.scene.Node earlierDraftCard(State state, PrLineDraft d) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().addAll("review-card", "review-card-comment");
        Label where = new Label(tr("github.review.earlierDraftAt", d.path(), d.line()));
        where.getStyleClass().add("review-card-author");
        Label body = new Label(d.body());
        body.setWrapText(true);
        Button delete = small(tr("github.review.deleteDraft"));
        delete.setOnAction(e -> {
            state.earlierDrafts.removeIf(x -> x.id().equals(d.id()));
            changed(state);
        });
        box.getChildren().addAll(where, body, new WrapRow(6, 6, delete));
        return box;
    }

    /** An outdated thread in the review tab: where it was, then the card's comments, reply and resolve. */
    javafx.scene.Node unplacedCard(State state, PrThreads.Thread t) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("review-card");
        Label where =
                new Label(t.originalLine() > 0 ? tr("github.review.outdatedAt", t.path(), t.originalLine()) : t.path());
        where.getStyleClass().add("review-card-author");
        box.getChildren().addAll(where, threadBox(state, t));
        return box;
    }

    /** What the tab's summary line says: drafts waiting to be sent, and the threads already on GitHub. Pure. */
    static String summary(State state) {
        return summary(state, Messages::tr);
    }

    /** {@link #summary(State)} in this review's forge's words. */
    String summaryText(State state) {
        return summary(state, host::text);
    }

    private static String summary(State state, java.util.function.BiFunction<String, Object[], String> text) {
        long open = state.threads.stream().filter(t -> !t.resolved()).count();
        if (state.drafts.isEmpty() && state.threads.isEmpty()) {
            return "";
        }
        return text.apply(
                "github.review.summary", new Object[] {state.drafts.size(), open, state.threads.size() - open});
    }

    /** The head commit and address the review is pinned to (from the detail on screen). */
    void pinned(State state, String head, String url) {
        state.head = head == null ? "" : head;
        state.url = url == null ? "" : url;
        restore(state);
    }

    /**
     * The drafts kept for this pull request by an earlier session (a crash, a kill), looked for once: on the head
     * they were written on they are drafts again; on another head their lines may have moved, so they are shown to
     * be read and are never sent.
     */
    private void restore(State state) {
        SharedConfig shared = host.shared();
        if (state.restored || shared == null || state.url.isBlank()) {
            return;
        }
        state.restored = true;
        StoredPrDrafts kept = shared.prDrafts(state.url);
        if (kept == null || kept.isEmpty() || !state.drafts.isEmpty()) {
            return;
        }
        List<PrLineDraft> drafts =
                kept.drafts().stream().map(PrInlineReview::draftOf).toList();
        kept.earlier().stream().map(PrInlineReview::draftOf).forEach(state.earlierDrafts::add);
        if (!state.head.isBlank() && state.head.equals(kept.head())) {
            state.drafts.addAll(drafts);
        } else {
            state.earlierDrafts.addAll(drafts);
        }
        host.setStatus(tr("status.github.draftsRestored", state.drafts.size() + state.earlierDrafts.size()));
        changed(state);
    }

    /** Keeps {@code state}'s drafts where a crash does not lose them. */
    private void keep(State state) {
        SharedConfig shared = host.shared();
        if (shared == null || state.url.isBlank() || !state.restored) {
            return;
        }
        shared.setPrDrafts(
                state.url,
                new StoredPrDrafts(
                        state.head,
                        state.drafts.stream().map(PrInlineReview::storedOf).toList(),
                        state.earlierDrafts.stream()
                                .map(PrInlineReview::storedOf)
                                .toList()));
    }

    private static PrLineDraft draftOf(StoredPrDrafts.Draft d) {
        return new PrLineDraft(d.id(), d.path(), d.left(), d.startLine(), d.line(), d.body());
    }

    private static StoredPrDrafts.Draft storedOf(PrLineDraft d) {
        return new StoredPrDrafts.Draft(d.id(), d.path(), d.left(), d.startLine(), d.line(), d.body());
    }

    /** Reads the pull request's threads from GitHub and marks them. */
    void loadThreads(State state) {
        GhInvocation call = host.review().read(state.url, state.number);
        if (call == null) {
            return; // no address to ask: the pull request's detail could not be read
        }
        host.gh(state.dir, call, r -> {
            if (r.ok()) {
                state.threads = host.review().parse(r.out(), state.head, state.url);
                changed(state);
            } else {
                host.setStatus(withReason(tr("status.github.threadsFailed"), r));
            }
        });
    }

    /** A file diff opened from the review tab: its sides' threads and drafts are marked, and it takes comments. */
    void attachDiff(State state, DiffViewerPane pane, String path) {
        state.panes.put(path, pane);
        pane.setLineHook(new DiffViewerPane.LineHook() {
            @Override
            public Set<Integer> marked(boolean left) {
                Set<Integer> lines = new HashSet<>();
                for (PrThreads.Thread t : state.threads) {
                    if (t.line() > 0 && t.path().equals(path) && t.left() == left) {
                        lines.add(t.line());
                    }
                }
                for (PrLineDraft d : state.drafts) {
                    if (d.path().equals(path) && d.left() == left) {
                        lines.add(d.line());
                    }
                }
                return lines;
            }

            @Override
            public void open(boolean left, int line) {
                showCard(state, pane, path, left, line);
            }

            @Override
            public void comment(boolean left, int first, int last) {
                draftDialog(state, path, left, first, last, null);
            }

            @Override
            public void disposed() {
                // A closed diff tab: Open All on a 1,000-file pull request kept every pane, refreshed on each change.
                state.panes.remove(path, pane);
            }
        });
    }

    private void changed(State state) {
        keep(state);
        state.panes.values().forEach(DiffViewerPane::refreshReviewMarks);
        if (state.tab != null) {
            state.tab.reviewChanged();
        }
    }

    // --- drafts --------------------------------------------------------------------------------------

    /** The dialog that drafts (or, with {@code editing}, edits) a comment on lines {@code first..last} of a side. */
    void draftDialog(State state, String path, boolean left, int first, int last, @Nullable PrLineDraft editing) {
        TextArea editor = new TextArea(editing == null ? "" : editing.body());
        editor.setWrapText(true);
        editor.setPrefRowCount(7);
        editor.setPrefColumnCount(48);
        host.installKeys(editor);
        Label hint = new Label(tr("github.review.draftHint"));
        hint.getStyleClass().add("note-dialog-hint");
        hint.setWrapText(true);
        VBox body = UiZoom.spacing(new VBox(new Label(tr("review.dialog.prompt")), editor, hint), 6);
        String where = path + " · " + (left ? tr("diff.side.prBase") : tr("diff.side.prHead")) + " · "
                + ReviewCoordinator.lineRange(first - 1, last - 1);
        OverlayInput.show(
                host.overlayHost(),
                tr("github.review.draftTitle", where),
                body,
                editor,
                tr("github.review.saveDraft"),
                null,
                () -> {
                    String text = editor.getText().strip();
                    if (text.isEmpty()) {
                        return;
                    }
                    if (editing != null) {
                        state.drafts.replaceAll(d -> d.id().equals(editing.id()) ? d.withBody(text) : d);
                    } else {
                        state.drafts.add(PrLineDraft.create(path, left, first, last, text));
                    }
                    changed(state);
                    host.setStatus(tr("status.github.draftSaved", state.drafts.size()));
                },
                null,
                true);
    }

    /** The drafts to send with the review; cleared once it is sent. */
    List<PrLineDraft> drafts(State state) {
        return List.copyOf(state.drafts);
    }

    /**
     * The review went through with {@code sent}: those drafts are on GitHub now, as threads to read again. A draft
     * written or edited while it was on its way was not sent, and stays.
     */
    void submitted(State state, List<PrLineDraft> sent) {
        state.drafts.removeIf(sent::contains);
        changed(state);
        loadThreads(state);
    }

    // --- the card ------------------------------------------------------------------------------------

    /** The card for {@code line} of a side: its threads (read, reply, resolve) and drafts (edit, delete). */
    void showCard(State state, DiffViewerPane pane, String path, boolean left, int line) {
        double[] anchor = pane.lineAnchor(left, line);
        if (anchor == null) {
            return;
        }
        List<PrThreads.Thread> threads =
                state.threads.stream().filter(t -> t.on(path, left, line)).toList();
        List<PrLineDraft> drafts =
                state.drafts.stream().filter(d -> d.on(path, left, line)).toList();
        VBox card = new VBox();
        card.getStyleClass().addAll("command-palette", "review-card");
        UiZoom.spacing(card, 6);
        UiZoom.prefWidth(card, 560);
        UiZoom.maxSize(card, 560, Region.USE_PREF_SIZE);
        card.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        Label title = new Label(path + " · " + (left ? tr("diff.side.prBase") : tr("diff.side.prHead")) + " · "
                + tr("review.line", line));
        title.getStyleClass().add("palette-title");
        card.getChildren().add(title);
        for (PrThreads.Thread t : threads) {
            card.getChildren().add(threadBox(state, t));
        }
        for (PrLineDraft d : drafts) {
            card.getChildren().add(draftBox(state, d));
        }
        Button add = small(tr("github.review.addHere"));
        add.setOnAction(e -> {
            host.overlayHost().hide();
            draftDialog(state, path, left, line, line, null);
        });
        card.getChildren().add(add);
        host.overlayHost().showAt(card, anchor[0], anchor[1], anchor[2], add::requestFocus, () -> {});
    }

    private Region threadBox(State state, PrThreads.Thread t) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("review-card-comment");
        String status = tr(t.resolved() ? "review.state.resolved" : "review.state.open")
                + (t.outdated() ? " · " + tr("review.outdated") : "");
        Label state1 = new Label(status);
        state1.getStyleClass().add("review-card-status");
        box.getChildren().add(state1);
        for (PrThreads.Comment c : t.comments()) {
            Label who = new Label("@" + c.author() + (c.createdAt().isEmpty() ? "" : " · " + c.createdAt()));
            who.getStyleClass().add("review-card-author");
            Label body = new Label(c.body());
            body.setWrapText(true);
            body.getStyleClass().add("review-card-body");
            box.getChildren().addAll(who, body);
        }
        TextArea reply = new TextArea(state.unsentReplies.getOrDefault(t.id(), ""));
        reply.setWrapText(true);
        reply.setPrefRowCount(2);
        reply.setPromptText(tr("review.card.replyPrompt"));
        host.installKeys(reply);
        Button send = small(tr("review.card.reply"));
        send.setOnAction(e -> {
            String text = reply.getText().strip();
            if (!text.isEmpty()) {
                host.overlayHost().hide();
                reply(state, t, text);
            }
        });
        Button resolve = small(tr(t.resolved() ? "review.card.reopen" : "review.card.resolve"));
        resolve.setOnAction(e -> {
            host.overlayHost().hide();
            resolve(state, t, !t.resolved());
        });
        Button web = small(tr("github.review.openOnGitHub"));
        String url = t.comments().isEmpty() ? "" : t.comments().get(0).url();
        web.setDisable(url.isEmpty());
        web.setOnAction(e -> {
            host.overlayHost().hide();
            host.openUrl(url);
        });
        box.getChildren().addAll(reply, new WrapRow(6, 6, send, resolve, web));
        return box;
    }

    private Region draftBox(State state, PrLineDraft d) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("review-card-comment");
        Label who = new Label(tr("github.review.yourDraft"));
        who.getStyleClass().add("review-card-author");
        Label body = new Label(d.body());
        body.setWrapText(true);
        Button edit = small(tr("review.card.edit"));
        edit.setOnAction(e -> {
            host.overlayHost().hide();
            draftDialog(state, d.path(), d.left(), d.startLine(), d.line(), d);
        });
        Button delete = small(tr("github.review.deleteDraft"));
        delete.setOnAction(e -> {
            host.overlayHost().hide();
            state.drafts.removeIf(x -> x.id().equals(d.id()));
            changed(state);
        });
        box.getChildren().addAll(who, body, new WrapRow(6, 6, edit, delete));
        return box;
    }

    /**
     * {@code summary} with why gh failed (its message, or the GraphQL error of an answer that has one), so a rate limit,
     * SSO, a missing permission and being offline do not all read alike. Pure.
     */
    static String withReason(String summary, ProcessRunner.Result r) {
        String why = r.ok() ? r.out().strip() : r.message().strip();
        int nl = why.indexOf('\n');
        if (nl >= 0) {
            why = why.substring(0, nl).strip();
        }
        if (why.length() > 200) {
            why = why.substring(0, 199) + "…";
        }
        return why.isBlank() ? summary : summary + " — " + why;
    }

    /** {@code key}'s text in the forge's words. */
    private String tr(String key, Object... args) {
        return host.text(key, args);
    }

    private static Button small(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("small");
        return b;
    }

    /** Sends {@code body} as a reply to {@code t} on GitHub, then reads the threads again. */
    void reply(State state, PrThreads.Thread t, String body) {
        GhInvocation call = host.review().reply(state.url, state.number, t.id(), body);
        if (call == null) {
            host.setStatus(tr("status.github.threadsFailed"));
            return;
        }
        host.setStatus(tr("status.github.replying"));
        state.unsentReplies.put(t.id(), body); // until GitHub has it: a failed send shows it in the card again
        host.gh(state.dir, call, r -> {
            if (r.ok() && !host.review().failed(r.out())) {
                state.unsentReplies.remove(t.id(), body);
                host.setStatus(tr("status.github.replied"));
                loadThreads(state);
            } else if (r.timedOut()) {
                // Killed at its timeout: GitHub may have it. The threads are read again to show whether it landed;
                // the text stays in the card, for a resend only if it did not.
                host.setStatus(tr("status.github.replyMaybeSent"));
                loadThreads(state);
            } else {
                host.setStatus(withReason(tr("status.github.replyFailed"), r));
            }
        });
    }

    /** Resolves (or unresolves) {@code t} on GitHub, then reads the threads again. */
    void resolve(State state, PrThreads.Thread t, boolean resolve) {
        GhInvocation call = host.review().resolve(state.url, state.number, t.id(), resolve);
        if (call == null) {
            host.setStatus(tr("status.github.threadsFailed"));
            return;
        }
        host.gh(state.dir, call, r -> {
            if (r.ok() && !host.review().failed(r.out())) {
                host.setStatus(tr(resolve ? "status.github.threadResolved" : "status.github.threadReopened"));
                loadThreads(state);
            } else {
                host.setStatus(withReason(tr("status.github.resolveFailed"), r));
            }
        });
    }
}
