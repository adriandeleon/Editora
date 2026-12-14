package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The window's side of the ways back and of Hand off (docs/ade-worktrees.md, "Ways back" and "Hand off"): works out
 * what one would do off the FX thread ({@link AdeWaysBack}, {@link AdeHandOff}), says why when it cannot, asks first
 * with what it will do (the commits, the files, where the base is checked out and whether that folder has uncommitted
 * files), then does it off the FX thread and hands the outcome back. Every git command runs off the FX thread. FX
 * thread otherwise.
 */
final class AdeWaysBackFlow {

    /** Where the git runs, off the FX thread. */
    static final String SITE = "AdeWaysBackFlow.git";

    /** The most commits a question lists. */
    static final int LISTED = 8;

    /** The most uncommitted files a push's question names, one per line. */
    static final int LISTED_FILES = 20;

    /** What the window does for the flow. */
    interface Host {
        AdeWindow.Echo echo();

        @Nullable
        Window window();

        /**
         * Pushes {@code branch} from the worktree at {@code top} to {@code remote} (setting it as the upstream when it
         * has none), with the folder's Git, which can ask for a password; {@code done} on FX.
         */
        void push(Path top, String branch, String upstream, String remote, Consumer<ProcessRunner.Result> done);

        /** The branch prefix a new worktree gets (the ADE's setting, checked; G14). FX thread. */
        default String branchPrefix() {
            return AgentWorktrees.BRANCH_PREFIX;
        }

        /** The branches the catalog's sessions record as their own, whatever prefix made them (G14). FX thread. */
        default java.util.Set<String> sessionBranches() {
            return java.util.Set.of();
        }

        /**
         * Runs git {@code args} (one of a commit's, {@link AdeCommit#commands}) in the working tree at {@code top} with
         * the folder's own Git, as the IDE's Commit does: its hooks run, and it waits for the folder's other Git work;
         * {@code done} on FX.
         */
        void mutate(Path top, String[] args, Consumer<ProcessRunner.Result> done);
    }

    /**
     * The words of a question: its title, its header (the question), what it will do line by line, its button, and
     * whether it offers the merge's two styles, {@code style} picked. {@code message}, when not null, is the commit
     * message it asks for, prefilled (the session's title): the uncommitted files are committed with it first, and a
     * squash's commit starts with it (ADE UI/UX review 2026-12-11, W16). {@code messageOnSquash}: only a squash uses it
     * (a merge with nothing uncommitted), so the field waits for that style. Pure data, so the words are tested with
     * no dialog.
     */
    record Words(
            String title,
            String header,
            List<String> lines,
            String action,
            boolean styles,
            SessionRecord.WayBack style,
            @Nullable String message,
            boolean messageOnSquash) {

        /** A question that asks for no commit message. */
        Words(
                String title,
                String header,
                List<String> lines,
                String action,
                boolean styles,
                SessionRecord.WayBack style) {
            this(title, header, lines, action, styles, style, null, false);
        }
    }

    /**
     * What a question was answered with: the style picked (any for a question with no styles), and the commit message
     * as edited (null: the question asked for none).
     */
    record Answer(SessionRecord.WayBack style, @Nullable String message) {}

    private final Host host;

    /** Test seam: the git commands, the system's git by default. */
    AdeWorktrees.Git git = AdeWorktrees.SYSTEM;

    /**
     * Test seam: answers a question instead of the dialog — the style picked (any for a question with no styles), or
     * empty for Cancel; the commit message is left as prefilled. Null shows the dialog (or asks {@link #answerEdited}).
     */
    @Nullable
    Function<Words, Optional<SessionRecord.WayBack>> answer;

    /** Test seam: answers a question with a style and an edited commit message; asked before {@link #answer}. */
    @Nullable
    Function<Words, Optional<Answer>> answerEdited;

    /** Test seam: shown instead of the dialog when a commit fails (git's words, a failing hook's output among them). */
    @Nullable
    Consumer<String> commitFailureShown;

    /** Whether a way back or a hand off is under way: a second waits for it (it is refused, and says so). */
    private boolean busy;
    /** What runs when the one under way ends, however it ends (refused, cancelled, failed or done). */
    private @Nullable Runnable ended;

    AdeWaysBackFlow(Host host) {
        this.host = host;
    }

    boolean busy() {
        return busy;
    }

    // --- the ways back ---------------------------------------------------------------------------------------------

    /** What a way back did, for the window: the plan, the merge style, and the outcome. */
    record WentBack(AdeWaysBack.Plan plan, SessionRecord.WayBack style, AdeWaysBack.Done done) {}

    /** {@link #wayBack(SessionRecord, AdeWaysBack.Kind, Path, SessionRecord.WayBack, Supplier, Consumer, Runnable)},
     * always free. */
    void wayBack(
            SessionRecord record,
            AdeWaysBack.Kind kind,
            Path folder,
            SessionRecord.WayBack remembered,
            Consumer<WentBack> landed) {
        wayBack(record, kind, folder, remembered, () -> null, landed, () -> {});
    }

    /**
     * {@code kind} for {@code record}'s worktree at {@code folder}: says why when it cannot run, else asks (offering a
     * merge's styles with {@code remembered} picked), then runs it. A merge or cherry-pick that landed goes to
     * {@code landed}; a push that went through says so here. {@code stillFree} is asked again once the question is
     * answered (a turn may have started while it was open): what it answers, when not null, refuses, and nothing moves
     * (W1). Landing also refuses when the worktree's branch or uncommitted files changed since the question.
     * {@code finished} runs as it ends, however it ends (before {@code landed}).
     */
    void wayBack(
            SessionRecord record,
            AdeWaysBack.Kind kind,
            Path folder,
            SessionRecord.WayBack remembered,
            Supplier<@Nullable String> stillFree,
            Consumer<WentBack> landed,
            Runnable finished) {
        String branch = record.branch() == null ? "" : record.branch();
        String base = record.baseBranch() == null ? "" : record.baseBranch();
        if (!start(finished)) {
            return;
        }
        host.echo().say(tr("ade.back.working"));
        AdeWorktrees.Git commands = git;
        OffFx.then(SITE, () -> AdeWaysBack.plan(commands, kind, folder, branch, base), answered -> {
            AdeWaysBack.Plan plan = answered.value();
            if (plan == null || plan.refused()) {
                done();
                host.echo().error(plan == null ? failure(answered.failure()) : String.valueOf(plan.refusal()));
                return;
            }
            Optional<Answer> chosen = ask(words(plan, remembered, record.title()));
            if (chosen.isEmpty()) {
                done();
                host.echo().say(tr("ade.back.cancelled"));
                return;
            }
            String busyNow = stillFree.get();
            if (busyNow != null) {
                done();
                host.echo().error(busyNow);
                return;
            }
            SessionRecord.WayBack style = kind == AdeWaysBack.Kind.CHERRY_PICK
                    ? SessionRecord.WayBack.CHERRY_PICK
                    : chosen.get().style();
            // The message as edited in the question; blank, the default one (W16). The worktree is read again before
            // anything is committed, so what the question showed is still what is committed (W1).
            String edited = chosen.get().message();
            String title = edited != null ? edited : record.title();
            if (kind == AdeWaysBack.Kind.PUSH) {
                push(plan, title);
                return;
            }
            OffFx.then(SITE, () -> AdeWaysBack.land(commands, plan, style, title), result -> {
                done();
                AdeWaysBack.Done d = result.value();
                if (d == null || !d.ok()) {
                    String why = d == null ? failure(result.failure()) : d.detail();
                    host.echo()
                            .error(
                                    d != null && d.committedFirst()
                                            ? tr("ade.back.refusedAfterCommit", why, plan.branch())
                                            : why);
                    return;
                }
                landed.accept(new WentBack(plan, style, d));
            });
        });
    }

    /**
     * A push: the uncommitted files committed first, off the FX thread, then the branch pushed. The worktree is read
     * again first: a branch that moved, or uncommitted files that changed since the question, refuse (W1).
     */
    private void push(AdeWaysBack.Plan plan, String title) {
        Runnable pushNow = () -> {
            host.echo().say(tr("ade.back.pushing", plan.branch(), plan.remote()));
            host.push(plan.top(), plan.branch(), plan.upstream(), plan.remote(), r -> {
                done();
                if (r.ok()) {
                    host.echo().say(tr("ade.back.pushed", plan.branch(), plan.remote()));
                } else {
                    host.echo().error(tr("ade.back.pushFailed", plan.branch(), AdeWaysBack.why(r)));
                }
            });
        };
        AdeWorktrees.Git commands = git;
        OffFx.then(
                SITE,
                () -> {
                    String changed = AdeWaysBack.changedSince(commands, plan);
                    if (changed != null) {
                        return changed;
                    }
                    if (plan.uncommitted().isEmpty()) {
                        return "";
                    }
                    return AdeWaysBack.commitAll(commands, plan.top(), title) == null
                            ? tr("ade.back.commitFailed", plan.branch())
                            : "";
                },
                committed -> {
                    String refused = committed.value() == null ? failure(committed.failure()) : committed.value();
                    if (!refused.isEmpty()) {
                        done();
                        host.echo().error(refused);
                        return;
                    }
                    pushNow.run();
                });
    }

    /**
     * The words of the question before {@code plan} runs: what moves where, the commits (at most {@link #LISTED}), the
     * files, the uncommitted files committed first with the message asked for (prefilled with {@code title}), and the
     * base's checkout. Pure.
     */
    static Words words(AdeWaysBack.Plan plan, SessionRecord.WayBack remembered, String title) {
        String message = title.isBlank() ? tr("ade.back.commitMessage") : title.strip();
        List<String> lines = new ArrayList<>();
        int n = plan.commits().size();
        if (n > 0) {
            lines.add(tr("ade.back.ask.commits", n));
            for (AdeWaysBack.Commit c : plan.commits().subList(0, Math.min(n, LISTED))) {
                lines.add("  • " + c.subject());
            }
            if (n > LISTED) {
                lines.add("  " + tr("ade.back.ask.moreCommits", n - LISTED));
            }
        }
        if (!plan.uncommitted().isEmpty()) {
            lines.add(tr("ade.back.ask.uncommitted", plan.uncommitted().size()));
            if (plan.kind() == AdeWaysBack.Kind.PUSH) {
                // Named, not only counted: an agent-made credentials file is seen before it is committed and pushed
                // (W11). A merge or cherry-pick names them already, among the files it changes.
                List<String> files = plan.uncommitted();
                for (String f : files.subList(0, Math.min(files.size(), LISTED_FILES))) {
                    lines.add("  • " + f);
                }
                if (files.size() > LISTED_FILES) {
                    lines.add("  " + tr("ade.back.ask.moreCommits", files.size() - LISTED_FILES));
                }
            }
        }
        switch (plan.kind()) {
            case PUSH -> {
                lines.add(
                        plan.upstream().isEmpty()
                                ? tr("ade.back.ask.pushNew", plan.branch(), plan.remote())
                                : tr("ade.back.ask.pushTo", plan.upstream()));
                return new Words(
                        tr("ade.back.push.title"),
                        tr("ade.back.push.header", plan.branch(), plan.remote()),
                        lines,
                        tr("ade.back.push.action"),
                        false,
                        remembered,
                        plan.uncommitted().isEmpty() ? null : message,
                        false);
            }
            case MERGE, CHERRY_PICK -> {
                if (!plan.files().isEmpty()) {
                    lines.add(tr("ade.back.ask.files", plan.files().size(), AdeWaysBack.named(plan.files())));
                }
                Path checkout = plan.baseCheckout();
                if (checkout == null) {
                    lines.add(tr("ade.back.ask.notCheckedOut", plan.base()));
                } else if (plan.baseDirty().isEmpty()) {
                    lines.add(tr("ade.back.ask.checkedOutClean", plan.base(), checkout.toString()));
                } else {
                    lines.add(tr(
                            "ade.back.ask.checkedOutDirty",
                            plan.base(),
                            checkout.toString(),
                            plan.baseDirty().size()));
                }
                boolean merge = plan.kind() == AdeWaysBack.Kind.MERGE;
                boolean uncommitted = !plan.uncommitted().isEmpty();
                return new Words(
                        tr(merge ? "ade.back.merge.title" : "ade.back.cherryPick.title"),
                        tr(merge ? "ade.back.merge.header" : "ade.back.cherryPick.header", plan.branch(), plan.base()),
                        lines,
                        tr(merge ? "ade.back.merge.action" : "ade.back.cherryPick.action"),
                        merge,
                        remembered == SessionRecord.WayBack.SQUASH
                                ? SessionRecord.WayBack.SQUASH
                                : SessionRecord.WayBack.MERGE,
                        merge || uncommitted ? message : null,
                        merge && !uncommitted);
            }
        }
        throw new IllegalStateException(plan.kind().name());
    }

    /**
     * The merge style a project's next merge offers first: the one its newest session that went back by a merge chose;
     * a merge commit when none did. No store of its own: the catalog records how each chat went back. Pure.
     */
    static SessionRecord.WayBack remembered(List<SessionRecord> records, String projectFolder) {
        SessionRecord newest = null;
        for (SessionRecord r : records) {
            SessionRecord.WayBack way = r.wayBack();
            if ((way == SessionRecord.WayBack.MERGE || way == SessionRecord.WayBack.SQUASH)
                    && r.projectFolder().equals(projectFolder)
                    && (newest == null || r.updatedAt() > newest.updatedAt())) {
                newest = r;
            }
        }
        return newest == null ? SessionRecord.WayBack.MERGE : java.util.Objects.requireNonNull(newest.wayBack());
    }

    // --- Commit -----------------------------------------------------------------------------------------------------

    /** What a commit did, for the window: the plan it was asked with, the files and the message committed. */
    record Committed(AdeCommit.Plan plan, AdeCommit.Answer answer, String output) {
        /** A commit whose output was not kept. */
        Committed(AdeCommit.Plan plan, AdeCommit.Answer answer) {
            this(plan, answer, "");
        }
    }

    /** A commit's plan and how many lines the session left behind (T8), read together off the FX thread. */
    private record Planned(AdeCommit.Plan plan, int leftBehind) {}

    /** {@code plan} with {@code leftBehind} counted, unless it refuses; a count that fails is none (D6). */
    private static Planned planned(AdeCommit.Plan plan, java.util.function.IntSupplier leftBehind) {
        if (plan.refused()) {
            return new Planned(plan, 0);
        }
        int n;
        try {
            n = Math.max(0, leftBehind.getAsInt());
        } catch (RuntimeException e) {
            n = 0; // Left behind only warns: it never stands between you and a commit
        }
        return new Planned(plan, n);
    }

    /**
     * Commit… for the session titled {@code title}, working in {@code folder} (a worktree or a project folder): works
     * out what is uncommitted off the FX thread and says why when it cannot commit (nothing to commit, no branch, a
     * conflict, no Git identity), else asks with the files ticked and the message drafted from {@code title} and
     * {@code summary} ({@link AdeCommit#draft}); {@code unsaved} files under the folder have changes an IDE window has
     * not saved. {@code stillFree} is asked again once the question is answered (a turn may have started while it was
     * open). Before committing, the files ticked are read again: one that is no longer uncommitted refuses, and nothing
     * is committed. The commit runs through {@link Host#mutate}, with the hooks; a failing one shows its output.
     * {@code committed} gets what was committed; {@code finished} runs as it ends, however it ends (before
     * {@code committed}). Never pushes, never amends.
     */
    void commit(
            Path folder,
            String title,
            @Nullable String summary,
            int unsaved,
            Supplier<@Nullable String> stillFree,
            Consumer<Committed> committed,
            Runnable finished) {
        commit(folder, AdeCommit.draft(title, summary), unsaved, stillFree, committed, finished);
    }

    /**
     * As {@link #commit(Path, String, String, int, Supplier, Consumer, Runnable)}, the dialog's message being
     * {@code message} as written (review mode's commit message, P8): the dialog still asks, the files ticked and the
     * message there to edit.
     */
    void commit(
            Path folder,
            String message,
            int unsaved,
            Supplier<@Nullable String> stillFree,
            Consumer<Committed> committed,
            Runnable finished) {
        commit(folder, message, unsaved, () -> 0, stillFree, committed, finished);
    }

    /**
     * As {@link #commit(Path, String, int, Supplier, Consumer, Runnable)}, the question also saying how many lines the
     * session's change left behind (T8 of docs/ade-ide-tools.md): {@code leftBehind} is counted off the FX thread with
     * the plan. A warning only: a count that fails is none, and it never stops the commit (D6).
     */
    void commit(
            Path folder,
            String message,
            int unsaved,
            java.util.function.IntSupplier leftBehind,
            Supplier<@Nullable String> stillFree,
            Consumer<Committed> committed,
            Runnable finished) {
        if (!start(finished)) {
            return;
        }
        host.echo().say(tr("ade.back.working"));
        AdeWorktrees.Git commands = git;
        OffFx.then(SITE, () -> planned(AdeCommit.plan(commands, folder), leftBehind), answered -> {
            Planned found = answered.value();
            AdeCommit.Plan plan = found == null ? null : found.plan();
            if (found == null || plan == null || plan.refused()) {
                done();
                host.echo().error(plan == null ? failure(answered.failure()) : String.valueOf(plan.refusal()));
                return;
            }
            host.echo().say(null);
            Optional<AdeCommit.Answer> chosen =
                    AdeCommit.ask(host.window(), new AdeCommit.Words(plan, message, unsaved, found.leftBehind()));
            if (chosen.isEmpty()) {
                done();
                host.echo().say(tr("ade.commit.cancelled"));
                return;
            }
            String busyNow = stillFree.get();
            if (busyNow != null) {
                done();
                host.echo().error(busyNow);
                return;
            }
            AdeCommit.Answer answer = chosen.get();
            OffFx.then(SITE, () -> AdeCommit.changedSince(commands, plan, answer.files()), checked -> {
                if (checked.failure() != null || checked.value() != null) {
                    done();
                    host.echo()
                            .error(
                                    checked.failure() != null
                                            ? failure(checked.failure())
                                            : String.valueOf(checked.value()));
                    return;
                }
                host.echo().say(tr("ade.commit.committing", plan.branch()));
                List<String[]> steps = AdeCommit.commands(answer.files(), answer.message());
                // One after the other: the commit runs only once every file it names was added.
                host.mutate(plan.top(), steps.get(0), added -> {
                    if (!added.ok()) {
                        done();
                        host.echo().error(tr("ade.commit.failed", plan.branch()) + " " + AdeWaysBack.why(added));
                        return;
                    }
                    host.mutate(plan.top(), steps.get(1), r -> committed(plan, answer, r, committed));
                });
            });
        });
    }

    /** The commit ran: says so and hands it on, or shows why it did not go through (a failing hook's output). */
    private void committed(
            AdeCommit.Plan plan, AdeCommit.Answer answer, ProcessRunner.Result r, Consumer<Committed> committed) {
        done();
        if (!r.ok()) {
            host.echo().error(tr("ade.commit.failed", plan.branch()));
            String output = AdeCommit.output(r);
            Consumer<String> seam = commitFailureShown;
            if (seam != null) {
                seam.accept(output);
            } else {
                AdeCommit.showFailure(host.window(), plan.branch(), output);
            }
            return;
        }
        host.echo()
                .say(tr("ade.commit.done", answer.files().size(), plan.branch(), AdeCommit.subject(answer.message())));
        committed.accept(new Committed(plan, answer, r.out() == null ? "" : r.out()));
    }

    // --- Hand off ----------------------------------------------------------------------------------------------------

    /**
     * Hand off to a worktree: the chat titled {@code title}, working in {@code project}, moves to a new worktree with
     * the project's uncommitted changes. Says why when it cannot, asks first, then {@code moved} gets where it went.
     */
    void handOffToWorktree(Path project, String title, Consumer<AdeHandOff.Moved> moved, Runnable finished) {
        if (!start(finished)) {
            return;
        }
        AdeWorktrees.Git commands = git;
        host.echo().say(tr("ade.back.working"));
        String prefix = host.branchPrefix();
        java.util.Set<String> sessionBranches = host.sessionBranches();
        OffFx.then(
                SITE,
                () -> AdeHandOff.planToWorktree(commands, project, title, prefix, sessionBranches::contains),
                answered -> {
                    AdeHandOff.ToWorktree plan = answered.value();
                    AgentWorktrees.Place place = plan == null ? null : plan.place();
                    if (plan == null || place == null) {
                        done();
                        host.echo().error(plan == null ? failure(answered.failure()) : String.valueOf(plan.refusal()));
                        return;
                    }
                    if (ask(toWorktreeWords(plan, project)).isEmpty()) {
                        done();
                        host.echo().say(tr("ade.back.cancelled"));
                        return;
                    }
                    OffFx.then(
                            SITE,
                            () -> AdeHandOff.toWorktree(commands, project, title, place.name(), prefix),
                            result -> {
                                done();
                                handOver(result, moved);
                            });
                });
    }

    /**
     * Hand off back to the project folder: the chat working in the worktree at {@code worktree}, on {@code branch},
     * moves to {@code project} with the worktree's work, when the project folder is clean. Says why when it cannot,
     * asks first, then {@code moved} gets where it went. {@code finished} runs as it ends, however it ends (before
     * {@code moved}).
     */
    void handOffToProject(
            Path worktree, String branch, Path project, Consumer<AdeHandOff.Moved> moved, Runnable finished) {
        if (!start(finished)) {
            return;
        }
        AdeWorktrees.Git commands = git;
        host.echo().say(tr("ade.back.working"));
        OffFx.then(SITE, () -> AdeHandOff.planToProject(commands, worktree, branch, project), answered -> {
            AdeHandOff.ToProject plan = answered.value();
            if (plan == null || plan.refusal() != null) {
                done();
                host.echo().error(plan == null ? failure(answered.failure()) : String.valueOf(plan.refusal()));
                return;
            }
            if (ask(toProjectWords(plan, branch, project)).isEmpty()) {
                done();
                host.echo().say(tr("ade.back.cancelled"));
                return;
            }
            OffFx.then(SITE, () -> AdeHandOff.toProject(commands, worktree, branch, project), result -> {
                done();
                handOver(result, moved);
            });
        });
    }

    private void handOver(OffFx.Answer<AdeHandOff.Moved> result, Consumer<AdeHandOff.Moved> moved) {
        AdeHandOff.Moved m = result.value();
        if (m == null || !m.ok() || m.folder() == null) {
            host.echo().error(m == null ? failure(result.failure()) : m.detail());
            return;
        }
        moved.accept(m);
    }

    /** The question before a hand off to a worktree. Pure. */
    static Words toWorktreeWords(AdeHandOff.ToWorktree plan, Path project) {
        AgentWorktrees.Place place = java.util.Objects.requireNonNull(plan.place());
        List<String> lines = new ArrayList<>();
        lines.add(tr("ade.handoff.ask.where", place.folder().toString(), plan.base()));
        lines.add(
                plan.moving().isEmpty()
                        ? tr("ade.handoff.ask.nothingMoves", project.toString())
                        : tr(
                                "ade.handoff.ask.moving",
                                plan.moving().size(),
                                AdeWaysBack.named(plan.moving()),
                                project.toString()));
        return new Words(
                tr("ade.handoff.title"),
                tr("ade.handoff.toWorktree.header", place.branch()),
                lines,
                tr("ade.handoff.action"),
                false,
                SessionRecord.WayBack.MERGE);
    }

    /** The question before a hand off back to the project folder. Pure. */
    static Words toProjectWords(AdeHandOff.ToProject plan, String branch, Path project) {
        List<String> lines = new ArrayList<>();
        lines.add(
                plan.files().isEmpty()
                        ? tr("ade.handoff.ask.noFiles", branch)
                        : tr("ade.handoff.ask.files", plan.files().size(), AdeWaysBack.named(plan.files())));
        lines.add(tr("ade.handoff.ask.keeps", branch));
        return new Words(
                tr("ade.handoff.title"),
                tr("ade.handoff.toProject.header", project.toString()),
                lines,
                tr("ade.handoff.action"),
                false,
                SessionRecord.WayBack.MERGE);
    }

    // --- the question --------------------------------------------------------------------------------------------

    /**
     * Asks {@code words}: the style picked (or the only answer) and the commit message as edited, or empty for Cancel.
     */
    private Optional<Answer> ask(Words words) {
        Function<Words, Optional<Answer>> edited = answerEdited;
        if (edited != null) {
            return edited.apply(words);
        }
        Function<Words, Optional<SessionRecord.WayBack>> fake = answer;
        if (fake != null) {
            return fake.apply(words).map(style -> new Answer(style, words.message()));
        }
        ButtonType action = Dialogs.action(words.action());
        ButtonType cancel = Dialogs.cancel();
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION, "", action, cancel));
        Window owner = host.window();
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(words.title());
        alert.setHeaderText(words.header());
        VBox body = UiZoom.spacing(new VBox(), 4);
        for (String line : words.lines()) {
            Label l = new Label(line);
            l.setWrapText(true);
            body.getChildren().add(l);
        }
        ToggleGroup styles = new ToggleGroup();
        RadioButton mergeCommit = new RadioButton(tr("ade.back.style.merge"));
        RadioButton squash = new RadioButton(tr("ade.back.style.squash"));
        if (words.styles()) {
            mergeCommit.setToggleGroup(styles);
            squash.setToggleGroup(styles);
            (words.style() == SessionRecord.WayBack.SQUASH ? squash : mergeCommit).setSelected(true);
            VBox choice = UiZoom.spacing(new VBox(mergeCommit, squash), 4);
            UiZoom.padding(choice, 8, 0, 0, 0);
            body.getChildren().add(choice);
        }
        TextArea message = new TextArea(words.message() == null ? "" : words.message());
        if (words.message() != null) {
            message.setPrefRowCount(2);
            message.setWrapText(true);
            Label label = new Label(tr("ade.back.ask.message"));
            label.setLabelFor(message);
            message.setAccessibleText(tr("ade.back.ask.message"));
            if (words.messageOnSquash()) { // a merge commit has its own message: the field is a squash's
                message.disableProperty().bind(squash.selectedProperty().not());
                ControlNames.tip(message, tr("ade.back.ask.messageSquash"));
            }
            VBox field = UiZoom.spacing(new VBox(label, message), 4);
            UiZoom.padding(field, 8, 0, 0, 0);
            body.getChildren().add(field);
        }
        alert.getDialogPane().setContent(body);
        UiZoom.minWidth(alert.getDialogPane(), 520);
        // Cancel holds the focus: Enter never moves a branch by itself.
        Dialogs.defaultTo(alert, cancel);
        Optional<ButtonType> pressed = Dialogs.showAndWait(alert);
        if (pressed.isEmpty() || pressed.get() != action) {
            return Optional.empty();
        }
        return Optional.of(new Answer(
                words.styles() && squash.isSelected() ? SessionRecord.WayBack.SQUASH : SessionRecord.WayBack.MERGE,
                words.message() == null ? null : message.getText().strip()));
    }

    private boolean start(@Nullable Runnable finished) {
        if (busy) {
            host.echo().say(tr("ade.back.underWay"));
            if (finished != null) {
                finished.run();
            }
            return false;
        }
        busy = true;
        ended = finished;
        return true;
    }

    private void done() {
        busy = false;
        Runnable then = ended;
        ended = null;
        if (then != null) {
            then.run();
        }
    }

    private static String failure(@Nullable Throwable t) {
        return tr("ade.back.gitFailed", t == null || t.getMessage() == null ? String.valueOf(t) : t.getMessage());
    }
}
