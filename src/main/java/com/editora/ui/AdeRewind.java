package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javafx.application.Platform;

import com.editora.editops.LineEndings;
import com.editora.history.HistoryRevision;
import com.editora.perf.OffFx;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Rewind to here (docs/ade-transcript.md, "Rewind to here"; UX comparison item 12): puts back the files a prompt's
 * turn and every later turn of the chat changed, as they were before that turn, after showing them and asking.
 *
 * <ul>
 *   <li>Each file goes back to its text before the oldest rewound turn that changed it, from the chat's change sets
 *       ({@link AgentChangeSets}).
 *   <li>A file edited since the agent last left it (its hash differs from {@link AgentRewindBook.Mark#after}), or
 *       one whose text the change sets no longer keep, goes back to Local History's version from before that turn
 *       instead ({@link History}). With neither, it is listed and left.
 *   <li>A file a rewound turn created is listed and left, as Revert Turn leaves it. A file no rewound turn changed is
 *       never touched.
 *   <li>A file the change sets do not know (an agent's shell wrote it, or an ACP agent that writes to the disk
 *       itself) goes back to the chat's turn checkpoint from the start of the oldest rewound turn ({@link
 *       AdeTurnCheckpoints}, docs/ade-harness-wants.md, H4); one made since that checkpoint is removed. Ignored files
 *       are not in the checkpoints, and are left.
 *   <li>A chat whose turn runs refuses. After the rewind the transcript marks the rewound prompts, the composer gets
 *       the first one back, and the agent's next prompt carries a note of what was put back: ACP has no message to
 *       drop turns from an agent's context, so the agent is told rather than made to forget.
 * </ul>
 *
 * FX thread; the files are read off it ({@link #READ_SITE}).
 */
final class AdeRewind {

    /** The name the files are read under before the rewind is planned, off the FX thread. */
    static final String READ_SITE = "AdeRewind.read";

    /** How long the plan waits for a turn's hashes still being worked out (the summary's read, just ended). */
    static final long AFTER_WAIT_MILLIS = 2_000;

    /** Most files the question lists by name; the rest are counted. */
    static final int LISTED = 20;

    private AdeRewind() {}

    /** Where a file's text goes back from, or why it is left. */
    enum Source {
        /** The change sets' text from before the turn. */
        CHANGE_SET,
        /** Local History's version from before the turn: the file was edited since, or its text was dropped. */
        HISTORY,
        /** A rewound turn created it: left, as Revert Turn leaves it. */
        CREATED,
        /** Neither the change sets nor Local History keep it as it was: left. */
        SKIPPED,
        /** The change sets do not know it: the turn checkpoint's text from before the turn (H4). */
        CHECKPOINT,
        /** The change sets do not know it and the turn checkpoint does not have it: made since, so removed (H4). */
        CHECKPOINT_NEW
    }

    /**
     * One file of the rewind: where its text comes from, the text it goes back to (null when it is left), its text
     * now ("" for a file gone), whether it was edited since the agent left it, the turn it goes back to before, and
     * when Local History saved the version used (0 for none).
     */
    record Step(
            Path file,
            Source source,
            @Nullable String target,
            String now,
            boolean editedSince,
            int beforeTurn,
            long savedAt) {

        /** Whether the rewind changes the file. */
        boolean changes() {
            return target != null;
        }
    }

    /** What a rewind of prompt turns {@code fromTurn} to {@code toTurn} does, file by file. */
    record Plan(int fromTurn, int toTurn, List<Step> steps) {
        Plan {
            steps = List.copyOf(steps);
        }

        List<Step> changing() {
            return steps.stream().filter(Step::changes).toList();
        }
    }

    /** A Local History version: its text and when it was saved. */
    record Version(String text, long savedAt) {}

    /** Finds Local History's version of a file from before a turn that ran from {@code startedAt} to {@code endedAt}. */
    interface History {
        /** Answers on the FX thread with the version, or null when Local History keeps none. FX thread. */
        void before(Path file, long startedAt, long endedAt, Consumer<@Nullable Version> answer);

        /** No Local History: every answer is null. */
        History NONE = (file, startedAt, endedAt, answer) -> answer.accept(null);
    }

    /** The chat a rewind works on, and what it tells the user. FX thread. */
    interface Host {
        TranscriptModel transcript();

        /** The chat's change sets, or null in a host with none. */
        @Nullable
        AgentChangeSets changes();

        AgentRewindBook book();

        /** {@code file}'s text now, null when it does not exist. Off the FX thread. */
        @Nullable
        String textNow(Path file) throws Exception;

        /** Puts {@code file} back to {@code text} while it still holds {@code expected}; null when done. */
        CompletableFuture<@Nullable String> putBack(Path file, String expected, String text);

        History history();

        /** Asks the user; true to go on. */
        boolean confirm(Confirm.Question question);

        /** The chat's turn checkpoints (H4), or null when it keeps none (no Git repository, or a host with none). */
        default @Nullable AdeTurnCheckpoints checkpoints() {
            return null;
        }

        /** Removes {@code file} while it still holds {@code expected}; null when done (H4: a file made since). */
        default CompletableFuture<@Nullable String> remove(Path file, String expected) {
            return CompletableFuture.completedFuture(tr("ade.rewind.removeFailed", String.valueOf(file.getFileName())));
        }

        /** The folder the chat works in: the question names files from it (U10). Null: absolute paths. */
        default @Nullable Path root() {
            return null;
        }

        /** Tells the user (the echo area). */
        void say(String text);

        /** Every file of the rewind went back, and its turns are marked rewound: the Attention counts hear it (H12). */
        default void applied() {}

        /**
         * The rewind was done: {@code prompt} goes back to the composer (null when the transcript no longer holds
         * it), and {@code agentNote} goes with the chat's next prompt (null: none, the agent was rewound too).
         */
        void rewound(@Nullable String prompt, @Nullable String agentNote);

        /**
         * Whether the chat's agent can be rewound too (G6, the Claude Code CLI): the question then offers Files and
         * conversation, the default, besides Files only.
         */
        default boolean rewindsConversation() {
            return false;
        }

        /** Asks {@code question}, whose answers are {@link Scope}'s in order; null when cancelled. */
        default @Nullable Scope askScope(Confirm.Choice question) {
            return null;
        }

        /**
         * Rewinds the agent's conversation to before prompt turn {@code turn}: true once done, false once it waits
         * for the session to resume (its agent was let go while idle). Fails when it cannot.
         */
        default CompletableFuture<Boolean> rewindConversation(int turn) {
            return CompletableFuture.failedFuture(new UnsupportedOperationException());
        }

        /**
         * Edit and rerun (H10): the rewind was done, and {@code text} goes to the agent now as the prompt in place of
         * the rewound one, with {@code agentNote} before it (null: none, the agent was rewound too). By default it is
         * only given back, as Rewind to here gives the prompt back.
         */
        default void rerun(String text, @Nullable String agentNote) {
            rewound(text, agentNote);
        }
    }

    /** What a rewind takes back: the files only, or the agent's conversation too (G6). In the question's order. */
    enum Scope {
        FILES_AND_CONVERSATION,
        FILES
    }

    /** One file as the rewound turns left it, before the plan decides. */
    private static final class FileTurns {
        final Path file;
        final AgentRewindBook.Mark first;
        AgentRewindBook.Mark last;
        final boolean created;
        final boolean beforeKnown;
        final @Nullable String before;

        FileTurns(
                Path file, AgentRewindBook.Mark first, boolean created, boolean beforeKnown, @Nullable String before) {
            this.file = file;
            this.first = first;
            this.last = first;
            this.created = created;
            this.beforeKnown = beforeKnown;
            this.before = before;
        }
    }

    /** A file read off the FX thread: its text now (null: gone) and its hash as the agent left it (null: unknown). */
    private record Read(
            FileTurns turns, @Nullable String now, @Nullable Long after) {}

    /** What is read off the FX thread: the change sets' files, and the steps of the files only checkpoints know. */
    private record Reads(List<Read> reads, List<Step> checkpointed) {}

    /** Rewinds {@code host}'s chat to before prompt turn {@code promptTurn}, after asking. FX thread. */
    static void rewind(Host host, int promptTurn) {
        rewind(host, promptTurn, null);
    }

    /**
     * Edit and rerun (H10): rewinds {@code host}'s chat to before prompt turn {@code promptTurn}, its files and, where
     * the agent can, its conversation, then sends {@code text} in place of that prompt ({@link Host#rerun}). Asks only
     * when files would be put back; the scope is not asked, as rerunning means the conversation goes back too. FX
     * thread.
     */
    static void rerun(Host host, int promptTurn, String text) {
        rewind(host, promptTurn, text);
    }

    private static void rewind(Host host, int promptTurn, @Nullable String rerun) {
        if (host.transcript().busy()) {
            host.say(tr("ade.rewind.busy"));
            keep(host, rerun);
            return;
        }
        AgentRewindBook.Mark asked = host.book().mark(promptTurn);
        if (asked == null || asked.rewound()) {
            host.say(tr(asked == null ? "ade.rewind.unknown" : "ade.rewind.already", promptTurn));
            keep(host, rerun);
            return;
        }
        List<AgentRewindBook.Mark> marks = host.book().from(promptTurn); // newest first
        int toTurn = Math.max(promptTurn, host.transcript().turn());
        List<FileTurns> files = filesOf(marks, host.changes());
        AdeTurnCheckpoints checkpoints = host.checkpoints();
        OffFx.then(
                READ_SITE,
                () -> new Reads(read(host, files), checkpointed(host, checkpoints, promptTurn, files)),
                answer -> {
                    Reads reads = answer.value();
                    if (reads == null) {
                        host.say(tr("ade.diff.readFailed"));
                        return;
                    }
                    plan(
                            host,
                            promptTurn,
                            toTurn,
                            reads.reads(),
                            reads.checkpointed(),
                            plan -> confirmAndApply(host, plan, marks, rerun));
                });
    }

    /** Each file the rewound turns changed, with the oldest and newest of them that did, oldest file first. */
    private static List<FileTurns> filesOf(List<AgentRewindBook.Mark> newestFirst, @Nullable AgentChangeSets changes) {
        Map<Path, FileTurns> out = new LinkedHashMap<>();
        for (int i = newestFirst.size() - 1; i >= 0; i--) { // oldest first
            AgentRewindBook.Mark m = newestFirst.get(i);
            AgentChangeSets.Turn kept = changes == null ? null : changes.turn(m.changeTurn);
            for (Map.Entry<Path, Boolean> e : m.files().entrySet()) {
                FileTurns known = out.get(e.getKey());
                if (known != null) {
                    known.last = m;
                    continue;
                }
                boolean beforeKnown = false;
                String before = null;
                if (kept != null && kept.before().containsKey(e.getKey())) {
                    beforeKnown = true;
                    before = kept.before().get(e.getKey());
                }
                out.put(e.getKey(), new FileTurns(e.getKey(), m, e.getValue(), beforeKnown, before));
            }
        }
        return List.copyOf(out.values());
    }

    /** Reads each file now, and waits briefly for the hash the agent left it with. Off the FX thread. */
    private static List<Read> read(Host host, List<FileTurns> files) throws Exception {
        List<Read> out = new ArrayList<>();
        for (FileTurns f : files) {
            Long after = null;
            try {
                after = f.last.after
                        .get(AFTER_WAIT_MILLIS, TimeUnit.MILLISECONDS)
                        .get(f.file);
            } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
                after = null; // unknown: the file is taken as the agent left it
            }
            out.add(new Read(f, host.textNow(f.file), after));
        }
        return out;
    }

    /**
     * The steps of the files that differ from the checkpoint taken as prompt turn {@code promptTurn} started and that
     * no rewound turn's change set names (H4): each goes back to the checkpoint's text, or, made since, is removed.
     * None without a checkpoint. Off the FX thread.
     */
    private static List<Step> checkpointed(
            Host host, @Nullable AdeTurnCheckpoints checkpoints, int promptTurn, List<FileTurns> known)
            throws Exception {
        if (checkpoints == null) {
            return List.of();
        }
        String tree = checkpoints.tree(promptTurn, false);
        if (tree == null) {
            return List.of();
        }
        java.util.Set<Path> named = new java.util.HashSet<>();
        for (FileTurns f : known) {
            named.add(f.file.toAbsolutePath().normalize());
        }
        List<Step> out = new ArrayList<>();
        for (AdeTurnCheckpoints.Change c : checkpoints.changes(tree, null)) {
            if (named.contains(c.file())) {
                continue;
            }
            String now;
            try {
                now = host.textNow(c.file());
            } catch (Exception e) {
                out.add(new Step(c.file(), Source.SKIPPED, null, "", false, promptTurn, 0));
                continue;
            }
            if (c.kind() == AdeTurnCheckpoints.Kind.ADDED) {
                if (now != null) {
                    out.add(new Step(c.file(), Source.CHECKPOINT_NEW, "", now, false, promptTurn, 0));
                }
                continue;
            }
            String before = checkpoints.text(tree, c.file());
            if (before == null) {
                out.add(new Step(c.file(), Source.SKIPPED, null, now == null ? "" : now, false, promptTurn, 0));
            } else if (now == null || !same(before, now)) {
                out.add(new Step(c.file(), Source.CHECKPOINT, before, now == null ? "" : now, false, promptTurn, 0));
            }
        }
        return out;
    }

    /** Decides each file, asking Local History where it must, then calls {@code then} with the plan. FX thread. */
    private static void plan(
            Host host, int fromTurn, int toTurn, List<Read> reads, List<Step> checkpointed, Consumer<Plan> then) {
        @Nullable Step[] steps = new Step[reads.size()];
        int[] pending = {1};
        Runnable done = () -> {
            if (--pending[0] == 0) {
                List<Step> kept = new ArrayList<>();
                for (Step s : steps) {
                    if (s != null) {
                        kept.add(s);
                    }
                }
                kept.addAll(checkpointed);
                then.accept(new Plan(fromTurn, toTurn, kept));
            }
        };
        for (int i = 0; i < reads.size(); i++) {
            Read r = reads.get(i);
            FileTurns f = r.turns();
            String now = r.now() == null ? "" : r.now();
            int beforeTurn = f.first.promptTurn;
            if (f.created) {
                if (r.now() != null) { // still there: listed and left
                    steps[i] = new Step(f.file, Source.CREATED, null, now, false, beforeTurn, 0);
                }
                continue;
            }
            Long after = r.after();
            boolean edited = after != null && AgentRewindBook.hash(now) != after;
            if (!edited && f.beforeKnown) {
                steps[i] = same(f.before, now)
                        ? null
                        : new Step(f.file, Source.CHANGE_SET, f.before, now, false, beforeTurn, 0);
                continue;
            }
            int at = i;
            pending[0]++;
            host.history().before(f.file, f.first.startedAt, f.first.endedAt(), version -> {
                if (version != null) {
                    steps[at] = same(version.text(), now)
                            ? null
                            : new Step(
                                    f.file, Source.HISTORY, version.text(), now, edited, beforeTurn, version.savedAt());
                } else if (f.beforeKnown) {
                    steps[at] = same(f.before, now)
                            ? null
                            : new Step(f.file, Source.CHANGE_SET, f.before, now, edited, beforeTurn, 0);
                } else {
                    steps[at] = new Step(f.file, Source.SKIPPED, null, now, edited, beforeTurn, 0);
                }
                done.run();
            });
        }
        done.run();
    }

    private static boolean same(@Nullable String a, String b) {
        return a != null && LineEndings.toLf(a).equals(LineEndings.toLf(b));
    }

    /**
     * An Edit and rerun that did not go (refused, answered no, or no file went back): its edited prompt is kept in the
     * composer, unsent, as Rewind to here gives a prompt back. Nothing for a plain rewind.
     */
    private static void keep(Host host, @Nullable String rerun) {
        if (rerun != null) {
            host.rewound(rerun, null);
        }
    }

    /**
     * Shows the plan; on yes, and while no turn runs, puts the files back. With {@code rerun} (Edit and rerun), the
     * scope is not asked and a plan that puts no file back is not shown. FX thread.
     */
    private static void confirmAndApply(
            Host host, Plan plan, List<AgentRewindBook.Mark> marks, @Nullable String rerun) {
        Scope scope;
        if (rerun != null) {
            scope = host.rewindsConversation() ? Scope.FILES_AND_CONVERSATION : Scope.FILES;
            if (!plan.changing().isEmpty() && !host.confirm(rerunQuestion(plan, host.root()))) {
                keep(host, rerun);
                return;
            }
        } else if (host.rewindsConversation()) {
            scope = host.askScope(scopeQuestion(plan, host.root()));
            if (scope == null) {
                return;
            }
        } else if (host.confirm(question(plan, host.root()))) {
            scope = Scope.FILES;
        } else {
            return;
        }
        if (host.transcript().busy()) { // a turn began while the question was up
            host.say(tr("ade.rewind.busy"));
            keep(host, rerun);
            return;
        }
        List<Step> changing = plan.changing();
        List<Path> put = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        int[] pending = {1};
        Runnable done = () -> {
            if (--pending[0] > 0) {
                return;
            }
            if (!changing.isEmpty() && put.isEmpty()) {
                host.say(tr("ade.rewind.failed", failures.isEmpty() ? "" : failures.get(0)));
                keep(host, rerun);
                return;
            }
            finish(host, plan, marks, put, failures, scope, rerun);
        };
        for (Step s : changing) {
            pending[0]++;
            (s.source() == Source.CHECKPOINT_NEW
                            ? host.remove(s.file(), s.now())
                            : host.putBack(s.file(), s.now(), java.util.Objects.requireNonNull(s.target())))
                    .thenAccept(failure -> {
                        if (failure == null) {
                            put.add(s.file());
                        } else {
                            failures.add(failure);
                        }
                        done.run();
                    });
        }
        done.run();
    }

    /**
     * Marks the turns rewound, tells the transcript, the composer and the agent's next prompt. When some files did not
     * go back, no turn is marked rewound: Rewind to Here on the same prompt tries those files again (the ones that
     * went back are back already, and are left), and the prompt stays where it is until then. The agent is still told
     * what was put back (ADE full review 2026-12-10, W9). With {@code rerun} (Edit and rerun) that text is sent once
     * the rewind is done; when it is not done, it goes to the composer instead, unsent. FX thread.
     */
    private static void finish(
            Host host,
            Plan plan,
            List<AgentRewindBook.Mark> marks,
            List<Path> put,
            List<String> failures,
            Scope scope,
            @Nullable String rerun) {
        if (!failures.isEmpty()) {
            String partial = tr("ade.rewind.partial", put.size(), failures.size(), failures.get(0));
            host.transcript().add(new TranscriptEvent.Line(partial));
            if (scope == Scope.FILES_AND_CONVERSATION) {
                // Its turns are not marked: the conversation goes back with them, on the next Rewind to Here.
                host.transcript().add(new TranscriptEvent.Line(tr("ade.rewind.conversation.notYet")));
            }
            host.rewound(rerun, agentNote(plan, put, List.of())); // an edited prompt is kept, not sent
            host.say(partial);
            return;
        }
        AgentRewindBook.markRewound(marks);
        host.applied();
        String line = plan.fromTurn() == plan.toTurn()
                ? tr("ade.rewind.line.one", plan.fromTurn(), put.size())
                : tr("ade.rewind.line.many", plan.fromTurn(), plan.toTurn(), put.size());
        host.transcript().add(new TranscriptEvent.Rewound(plan.fromTurn(), plan.toTurn(), line));
        List<Path> created = plan.steps().stream()
                .filter(s -> s.source() == Source.CREATED)
                .map(Step::file)
                .toList();
        String prompt = promptText(host.transcript(), plan.fromTurn());
        String note = agentNote(plan, put, created);
        if (scope == Scope.FILES) {
            if (rerun != null) {
                host.rerun(rerun, note);
            } else {
                host.rewound(prompt, note);
            }
            host.say(line);
            return;
        }
        if (rerun == null) {
            host.rewound(prompt, null); // the agent forgets those turns: no note of what was put back
        }
        host.say(line);
        host.rewindConversation(plan.fromTurn())
                .whenComplete((done, error) -> Platform.runLater(() -> {
                    if (error == null) {
                        String said = tr(
                                Boolean.TRUE.equals(done)
                                        ? "ade.rewind.conversation.done"
                                        : "ade.rewind.conversation.pending");
                        host.transcript().add(new TranscriptEvent.Line(said));
                        host.say(said);
                        if (rerun != null) {
                            host.rerun(rerun, null); // after the rewind: the agent runs it on the shorter conversation
                        }
                        return;
                    }
                    // The agent keeps the turns after all: it is told what was put back, as Files only tells it.
                    Throwable cause =
                            error instanceof java.util.concurrent.CompletionException c && c.getCause() != null
                                    ? c.getCause()
                                    : error;
                    String failed = tr("ade.rewind.conversation.failed", String.valueOf(cause.getMessage()));
                    host.transcript().add(new TranscriptEvent.Line(failed));
                    if (rerun != null) {
                        host.rerun(rerun, note);
                    } else {
                        host.rewound(null, note);
                    }
                    host.say(failed);
                }));
    }

    /** The text of prompt turn {@code turn}, or null once the transcript dropped it. */
    static @Nullable String promptText(TranscriptModel transcript, int turn) {
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.UserPrompt p && p.turn() == turn) {
                return p.text();
            }
        }
        return null;
    }

    /** What the agent is told with its next prompt: what was put back, and that its context still has it. Pure. */
    static String agentNote(Plan plan, List<Path> put, List<Path> created) {
        String turns = plan.fromTurn() == plan.toTurn()
                ? tr("ade.rewind.agent.turn", plan.fromTurn())
                : tr("ade.rewind.agent.turns", plan.fromTurn(), plan.toTurn());
        StringBuilder note = new StringBuilder(
                put.isEmpty()
                        ? tr("ade.rewind.agent.none", turns)
                        : tr("ade.rewind.agent.put", turns, plan.fromTurn(), names(put)));
        if (!created.isEmpty()) {
            note.append(' ').append(tr("ade.rewind.agent.created", names(created)));
        }
        return note.toString();
    }

    private static String names(List<Path> files) {
        return files.stream().map(Path::toString).collect(Collectors.joining(", "));
    }

    /**
     * The question before Edit and rerun puts files back (H10): {@link #question}'s list of files, then that the
     * edited prompt is sent once they are back. Pure.
     */
    static Confirm.Question rerunQuestion(Plan plan, @Nullable Path root) {
        Confirm.Question files = question(plan, root);
        String message = files.message();
        String context = tr("ade.rewind.context");
        int at = message.lastIndexOf(context);
        if (at >= 0) {
            message = (message.substring(0, at) + message.substring(at + context.length())).strip();
        }
        message = (message + "\n\n" + tr("ade.rerun.explain")).strip();
        return new Confirm.Question(files.title(), files.header(), message, tr("ade.rerun.action"));
    }

    /** The question before a rewind, its files named by their absolute paths. Pure. */
    static Confirm.Question question(Plan plan) {
        return question(plan, null);
    }

    /**
     * The question before a rewind: what happens to each file, named from {@code root} when it is inside it (the
     * chat's folder; ADE review 2026-12-10, U10), and that the agent still remembers the turns. Pure.
     */
    static Confirm.Question question(Plan plan, @Nullable Path root) {
        String header = plan.fromTurn() == plan.toTurn()
                ? tr("ade.rewind.header.one", plan.fromTurn())
                : tr("ade.rewind.header.many", plan.fromTurn(), plan.toTurn());
        StringBuilder message = new StringBuilder();
        if (plan.steps().isEmpty()) {
            message.append(tr("ade.rewind.noFiles"));
        } else {
            int changing = plan.changing().size();
            // With none put back, the list is of files left as they are: not introduced as files put back.
            message.append(changing == 0 ? tr("ade.rewind.filesKept") : tr("ade.rewind.files", changing))
                    .append('\n');
            int shown = 0;
            for (Step s : plan.steps()) {
                if (shown++ == LISTED) {
                    message.append("  ")
                            .append(tr("ade.rewind.more", plan.steps().size() - LISTED))
                            .append('\n');
                    break;
                }
                message.append("  ")
                        .append(shown(s.file(), root))
                        .append(" — ")
                        .append(how(s))
                        .append('\n');
            }
        }
        message.append('\n').append(tr("ade.rewind.context"));
        return new Confirm.Question(
                tr("ade.rewind.title"), header, message.toString().strip(), tr("ade.rewind.action"));
    }

    /**
     * The question before a rewind whose agent can be rewound too (G6): {@link #question}'s list of files, then what
     * each answer does. Its answers, in {@link Scope}'s order: Files and Conversation (the default), Files Only. Pure.
     */
    static Confirm.Choice scopeQuestion(Plan plan, @Nullable Path root) {
        Confirm.Question files = question(plan, root);
        String message = files.message();
        String context = tr("ade.rewind.context");
        int at = message.lastIndexOf(context);
        if (at >= 0) {
            message = (message.substring(0, at) + message.substring(at + context.length())).strip();
        }
        message = (message + "\n\n" + tr("ade.rewind.scope.explain")).strip();
        return Confirm.choice(
                files.title(),
                files.header(),
                message,
                tr("ade.rewind.scope.conversation"),
                tr("ade.rewind.scope.files"));
    }

    /** {@code file} as the question names it: from {@code root} when inside it, else whole. Pure. */
    static String shown(Path file, @Nullable Path root) {
        if (root != null && file.isAbsolute() && file.startsWith(root) && !file.equals(root)) {
            return root.relativize(file).toString();
        }
        return file.toString();
    }

    /** What happens to one file, as the question says it. */
    private static String how(Step s) {
        return switch (s.source()) {
            case CHANGE_SET ->
                s.editedSince()
                        ? tr("ade.rewind.step.changeSetEdited", s.beforeTurn())
                        : tr("ade.rewind.step.changeSet", s.beforeTurn());
            case HISTORY ->
                tr(
                        s.editedSince() ? "ade.rewind.step.historyEdited" : "ade.rewind.step.history",
                        s.beforeTurn(),
                        java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
                                .format(java.time.LocalTime.ofInstant(
                                        java.time.Instant.ofEpochMilli(s.savedAt()),
                                        java.time.ZoneId.systemDefault())));
            case CREATED -> tr("ade.rewind.step.created");
            case SKIPPED -> tr("ade.rewind.step.skipped", s.beforeTurn());
            case CHECKPOINT -> tr("ade.rewind.step.checkpoint", s.beforeTurn());
            case CHECKPOINT_NEW -> tr("ade.rewind.step.checkpointNew", s.beforeTurn());
        };
    }

    /**
     * Local History's version from before a turn that ran from {@code startedAt} to {@code endedAt}: the oldest copy
     * saved while it ran (the one taken before its first write to the file), else the newest saved before it began;
     * null for none. Pure.
     */
    static @Nullable HistoryRevision pick(List<HistoryRevision> revisions, long startedAt, long endedAt) {
        HistoryRevision during = null;
        HistoryRevision before = null;
        for (HistoryRevision r : revisions) {
            long t = r.timestamp();
            if (t >= startedAt && t <= endedAt) {
                if (during == null || t < during.timestamp()) {
                    during = r;
                }
            } else if (t < startedAt && (before == null || t > before.timestamp())) {
                before = r;
            }
        }
        return during != null ? during : before;
    }
}
