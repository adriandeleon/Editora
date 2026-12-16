package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import javafx.application.Platform;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpFsGuard;
import com.editora.agent.AcpJson;
import com.editora.config.ReviewThread;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.review.AiReview;
import com.editora.text.EncryptedNames;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * AI review before the pull request (docs/ade-side-panes.md, "AI review"; round-2 UX comparison item 9): the Diff
 * pane's Review runs a second agent of the chat's own kind and model over what the pull request would hold — the
 * worktree's branch against its base, else the folder's uncommitted changes — and its findings land as review threads
 * on their lines, where the Diff pane shows them with Fix and Dismiss.
 *
 * <p>The reviewer is a one-turn agent of its own ({@link AgentSession#spawnReviewer}), not the chat's: nothing of it
 * reaches the chat's transcript or context. It is kept read-only four ways: it is put in the agent's read-only or plan
 * mode ({@link #readOnlyMode}; an agent that offers neither and is in a mode that acts without asking is not run),
 * every file write it asks of Editora is refused, every permission it asks is answered with a rejection, and the
 * Claude Code CLI's own edit tools are refused before they write. It is offered no MCP server. Its answer ends with a
 * findings block ({@link AiReview#parse}), which is stored through the window ({@link Services#addFindings}).
 *
 * <p>It spends tokens, so it runs only when asked, one at a time per chat; the Diff pane shows it running with what
 * it is reading and a Stop, which cancels the turn and stops the agent. One instance per window ({@link
 * AdeDiffPane.Memory}), so a review goes on while another chat shows. FX thread, unless a method says otherwise.
 */
final class AdeAiReview {

    /** The longest one review may run before it is stopped. */
    static final Duration TIMEOUT = Duration.ofMinutes(20);

    /** Modes a review never runs in when the agent offers no read-only one: they act without asking. */
    private static final Pattern UNASKED = Pattern.compile("bypass|yolo|danger|full|auto|trust|accept");

    /** A read-only mode by its id or name: "read-only", "readonly", "Read Only". */
    private static final Pattern READ_ONLY = Pattern.compile("read[ _-]?only");

    /** What a run needs from the window. FX thread. */
    interface Services {
        /** The changes of the working tree at {@code folder} against {@code base}. */
        void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done);

        /** The repository that holds {@code folder} and its review threads; a null root when there is none. */
        void reviewThreads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done);

        /** Stores {@code findings} of a review in {@code folder} as threads of agent {@code agent}. */
        void addFindings(Path folder, List<AiReview.Finding> findings, String agent, Consumer<Stored> done);
    }

    /**
     * The reviewing agent: what it is called, the model to put it in (null: its own default), and how one is started in
     * a folder, talking to a host ({@link AgentSession#spawnReviewer} for a chat's own kind).
     */
    interface Agent {
        String name();

        @Nullable
        String model();

        CompletableFuture<AcpClient> spawn(Path folder, AcpClient.Host host);

        /** A reviewer of {@code session}'s kind and model. */
        static Agent of(AgentSession session) {
            String name = session.agent().displayName();
            String model = session.modelId();
            return new Agent() {
                @Override
                public String name() {
                    return name;
                }

                @Override
                public @Nullable String model() {
                    return model;
                }

                @Override
                public CompletableFuture<AcpClient> spawn(Path folder, AcpClient.Host host) {
                    return session.spawnReviewer(folder, host);
                }
            };
        }
    }

    /**
     * What storing a review's findings did: how many threads it added, how many repeated a finding already there, how
     * many named no file that could be read, and why nothing was stored ({@code problem}, null when it was).
     */
    record Stored(
            int added,
            int duplicates,
            int unplaced,
            @Nullable String problem) {
        static Stored failed(String problem) {
            return new Stored(0, 0, 0, problem);
        }
    }

    /**
     * What is reviewed: the changes in {@code folder} against {@code base}, described for the reviewer in
     * {@code scope} (English) and for the user in {@code label}; {@code branch}: a worktree's branch.
     */
    record Target(Path folder, GitService.ChangesBase base, String scope, String label, boolean branch) {}

    /** How a run ended. */
    enum End {
        /** Findings were read and stored (possibly none). */
        DONE,
        /** Nothing to review: no change. */
        NOTHING,
        STOPPED,
        FAILED
    }

    /** One review of one chat while it runs. */
    static final class Run {
        final String chatKey;
        final Target target;
        private String status;
        private volatile boolean stopped;
        private volatile @Nullable AcpClient client;
        private volatile @Nullable String sessionId;
        /** The reviewer's answer so far, and the plan text of any plan it asked to have approved. Any thread. */
        private final StringBuilder answer = new StringBuilder();
        /** What the reviewer reported it cost, when it did. */
        private volatile @Nullable Double cost;

        Run(String chatKey, Target target, String status) {
            this.chatKey = chatKey;
            this.target = target;
            this.status = status;
        }

        /** What the Diff pane says while it runs: what is reviewed, and what the reviewer is doing now. */
        String status() {
            return status;
        }

        boolean stopped() {
            return stopped;
        }

        String answer() {
            synchronized (answer) {
                return answer.toString();
            }
        }

        void heard(String text) {
            synchronized (answer) {
                answer.append(text);
            }
        }
    }

    private final Map<String, Run> runs = new HashMap<>();
    /** Held weakly: review mode builds a Diff pane each time it opens, and one closed must not be kept. */
    private final List<java.lang.ref.WeakReference<Runnable>> listeners = new ArrayList<>();

    /** The run of chat {@code chatKey}, or null when none runs. */
    @Nullable
    Run run(String chatKey) {
        return runs.get(chatKey);
    }

    /**
     * Runs {@code listener} each time a run starts, says what it is doing, or ends. Held weakly: the caller keeps it
     * for as long as it listens.
     */
    void listen(Runnable listener) {
        listeners.add(new java.lang.ref.WeakReference<>(listener));
    }

    private void changed() {
        listeners.removeIf(l -> l.get() == null);
        for (java.lang.ref.WeakReference<Runnable> l : List.copyOf(listeners)) {
            Runnable r = l.get();
            if (r != null) {
                r.run();
            }
        }
    }

    /**
     * Starts a review of {@code target} for chat {@code chatKey} by {@code reviewer}; {@code done} hears how
     * it ended and what it said, once. False, with nothing started, when one runs already for the chat.
     */
    boolean start(String chatKey, Agent reviewer, Target target, Services services, BiConsumer<End, String> done) {
        if (runs.containsKey(chatKey)) {
            return false;
        }
        String agent = reviewer.name();
        Run run = new Run(chatKey, target, tr("ade.aiReview.reading", target.label()));
        runs.put(chatKey, run);
        changed();
        BiConsumer<End, String> end = (how, said) -> {
            if (runs.get(chatKey) == run) {
                runs.remove(chatKey);
                AcpClient c = run.client;
                if (c != null) {
                    c.dispose();
                }
                changed();
                done.accept(how, said);
            }
        };
        services.changes(target.folder(), target.base(), changes -> {
            if (run.stopped) {
                return;
            }
            if (!changes.ok()) {
                end.accept(End.FAILED, tr("ade.diff.gitFailed", changes.error()));
                return;
            }
            if (changes.files().isEmpty()) {
                end.accept(End.NOTHING, tr("ade.aiReview.nothing", target.label()));
                return;
            }
            services.reviewThreads(target.folder(), (root, threads) -> {
                if (run.stopped) {
                    return;
                }
                if (root == null) {
                    end.accept(End.FAILED, tr("ade.review.comment.noRepo"));
                    return;
                }
                String prefix = folderPrefix(root, target.folder());
                String prompt = AiReview.prompt(target.scope(), target.folder().toString(), changes, threads, prefix);
                status(run, tr("ade.aiReview.running", agent, changes.files().size()));
                ask(run, reviewer, prompt, (answer, problem) -> {
                    if (run.stopped) {
                        return;
                    }
                    if (problem != null) {
                        end.accept(End.FAILED, problem);
                        return;
                    }
                    AiReview.Parsed parsed = AiReview.parse(answer);
                    if (!parsed.found()) {
                        end.accept(End.FAILED, tr("ade.aiReview.noBlock", agent));
                        return;
                    }
                    services.addFindings(target.folder(), parsed.findings(), agent, stored -> {
                        String problemStoring = stored.problem();
                        if (problemStoring != null) {
                            end.accept(End.FAILED, problemStoring);
                        } else {
                            end.accept(End.DONE, said(stored, run.cost));
                        }
                    });
                });
            });
        });
        return true;
    }

    /**
     * Stops chat {@code chatKey}'s review: its turn is cancelled and its agent stopped; {@code done} hears STOPPED.
     * False when none runs.
     */
    boolean stop(String chatKey, BiConsumer<End, String> done) {
        Run run = runs.remove(chatKey);
        if (run == null) {
            return false;
        }
        run.stopped = true;
        AcpClient c = run.client;
        String sid = run.sessionId;
        if (c != null) {
            if (sid != null) {
                c.cancel(sid);
            }
            c.dispose();
        }
        changed();
        done.accept(End.STOPPED, tr("ade.aiReview.stopped"));
        return true;
    }

    /** Stops every review: the window is closing. */
    void stopAll() {
        for (String key : List.copyOf(runs.keySet())) {
            stop(key, (how, said) -> {});
        }
    }

    private void status(Run run, String text) {
        if (runs.get(run.chatKey) == run && !text.equals(run.status)) {
            run.status = text;
            changed();
        }
    }

    /**
     * Asks {@code reviewer} the review in {@code prompt}: its own agent in the target's folder, put in a read-only
     * mode and its model; {@code done} gets its answer, or why there is none, on the FX thread.
     */
    private void ask(Run run, Agent reviewer, String prompt, BiConsumer<String, @Nullable String> done) {
        Path folder = run.target.folder();
        String model = reviewer.model();
        Reviewer host = new Reviewer(run, folder, text -> Platform.runLater(() -> status(run, text)));
        CompletableFuture<AcpClient> spawned;
        try {
            spawned = reviewer.spawn(folder, host);
        } catch (RuntimeException e) {
            done.accept("", why(e));
            return;
        }
        spawned.thenCompose(client -> {
                    run.client = client;
                    if (run.stopped) {
                        client.dispose();
                        throw new CompletionException(new IllegalStateException("stopped"));
                    }
                    return client.initialize()
                            .thenCompose(init -> client.newSession(folder))
                            .thenCompose(info -> {
                                String sid = info.sessionId();
                                if (sid == null || sid.isBlank()) {
                                    throw new CompletionException(
                                            new IllegalStateException(tr("status.agent.noSession")));
                                }
                                run.sessionId = sid;
                                String mode = readOnlyMode(info.modes());
                                if (mode == null && !safeWithoutReadOnly(info.modes(), info.currentModeId())) {
                                    throw new CompletionException(
                                            new IllegalStateException(tr("ade.aiReview.noReadOnly", reviewer.name())));
                                }
                                CompletableFuture<Void> ready = mode == null || mode.equals(info.currentModeId())
                                        ? CompletableFuture.completedFuture(null)
                                        : client.setMode(sid, mode);
                                if (model != null
                                        && !model.equals(info.currentModelId())
                                        && info.models().stream()
                                                .anyMatch(m -> m.modelId().equals(model))) {
                                    // The chat's model when the reviewer offers it; else the agent's default.
                                    ready = ready.thenCompose(
                                            v -> client.setModel(sid, model).exceptionally(e -> null));
                                }
                                return ready.thenCompose(v -> client.prompt(sid, prompt));
                            });
                })
                .orTimeout(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((stop, error) -> Platform.runLater(() -> {
                    if (run.stopped) {
                        return;
                    }
                    if (error != null) {
                        done.accept("", why(error));
                    } else if ("cancelled".equals(stop) || "refusal".equals(stop)) {
                        done.accept("", tr("ade.aiReview.ended", stop));
                    } else {
                        done.accept(run.answer(), null);
                    }
                }));
    }

    /** What the user is told of {@code error}: its innermost message. */
    private static String why(Throwable error) {
        Throwable at = error;
        while ((at instanceof CompletionException || at instanceof java.util.concurrent.ExecutionException)
                && at.getCause() != null) {
            at = at.getCause();
        }
        if (at instanceof java.util.concurrent.TimeoutException) {
            return tr("ade.aiReview.timedOut", TIMEOUT.toMinutes());
        }
        String message = at.getMessage();
        return tr(
                "ade.aiReview.failed",
                message == null || message.isBlank() ? at.getClass().getSimpleName() : message);
    }

    /** What the echo area says once findings are stored. Pure. */
    static String said(Stored stored, @Nullable Double cost) {
        String head = stored.added() == 0 ? tr("ade.aiReview.clean") : tr("ade.aiReview.added", stored.added());
        StringBuilder out = new StringBuilder(head);
        if (stored.duplicates() > 0) {
            out.append(' ').append(tr("ade.aiReview.duplicates", stored.duplicates()));
        }
        if (stored.unplaced() > 0) {
            out.append(' ').append(tr("ade.aiReview.unplaced", stored.unplaced()));
        }
        if (cost != null && cost > 0) {
            out.append(' ').append(tr("ade.aiReview.cost", String.format(Locale.ROOT, "%.2f", cost)));
        }
        return out.toString();
    }

    /**
     * {@code folder}'s path in the repository at {@code root}, with forward slashes: "" at its root or outside it. Pure:
     * the root was found from the folder's own path, so neither is made canonical.
     */
    static String folderPrefix(Path root, Path folder) {
        Path r = root.toAbsolutePath().normalize();
        Path f = folder.toAbsolutePath().normalize();
        return f.startsWith(r) && !f.equals(r) ? r.relativize(f).toString().replace('\\', '/') : "";
    }

    /**
     * The mode a review runs in: the agent's read-only mode, else its plan mode; null when it offers neither. Pure.
     */
    static @Nullable String readOnlyMode(List<AcpJson.ModeInfo> modes) {
        for (AcpJson.ModeInfo m : modes) {
            if (READ_ONLY.matcher(m.id().toLowerCase(Locale.ROOT)).find()
                    || READ_ONLY.matcher(m.name().toLowerCase(Locale.ROOT)).find()) {
                return m.id();
            }
        }
        for (AcpJson.ModeInfo m : modes) {
            if (AdePlanApproval.isPlanMode(m)) {
                return m.id();
            }
        }
        return null;
    }

    /**
     * Whether an agent with no read-only or plan mode may review in the mode it is in: it offers no modes at all, or
     * its current mode asks before acting (not bypass, auto, accept edits and the like). Writes and permissions are
     * refused by Editora either way; this keeps out an agent that would write without asking. Pure.
     */
    static boolean safeWithoutReadOnly(List<AcpJson.ModeInfo> modes, @Nullable String current) {
        if (modes.isEmpty()) {
            return true;
        }
        if (current == null) {
            return false;
        }
        for (AcpJson.ModeInfo m : modes) {
            if (m.id().equals(current)) {
                return !UNASKED.matcher(m.id().toLowerCase(Locale.ROOT)).find()
                        && !UNASKED.matcher(m.name().toLowerCase(Locale.ROOT)).find();
            }
        }
        return false;
    }

    /**
     * The reviewer's side of the protocol: it hears the agent's answer and what it reads, serves the reads it asks of
     * Editora from the disk, and refuses every write and every permission. Reader and request threads.
     */
    static final class Reviewer implements AcpClient.Host {
        private final Run run;
        private final Path folder;
        private final Consumer<String> doing;

        Reviewer(Run run, Path folder, Consumer<String> doing) {
            this.run = run;
            this.folder = folder;
            this.doing = doing;
        }

        @Override
        public void onUpdate(AcpJson.Update update) {
            if (run.stopped) {
                return;
            }
            if (update.kind() == AcpJson.UpdateKind.AGENT_MESSAGE) {
                run.heard(update.text());
            } else if (update.kind() == AcpJson.UpdateKind.TOOL_CALL
                    && !update.text().isBlank()) {
                doing.accept(tr("ade.aiReview.doing", oneLine(update.text())));
            }
        }

        @Override
        public void onUsage(String sessionId, AcpJson.Usage usage) {
            if (usage.costAmount() != null) {
                run.cost = usage.costAmount();
            }
        }

        @Override
        public void onExit(int code) {
            // The client fails what is pending; the run hears it there.
        }

        @Override
        public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws Exception {
            Path file = Path.of(path);
            if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
                throw new java.io.IOException("An encrypted file is not read for a review.");
            }
            if (!file.toAbsolutePath()
                            .normalize()
                            .startsWith(folder.toAbsolutePath().normalize())
                    || !Files.isRegularFile(file)
                    || Files.size(file) > AcpFsGuard.MAX_READ_BYTES) {
                throw new java.io.IOException("Not a file this review reads: " + path);
            }
            return AgentCoordinator.slice(Files.readString(file), line, limit);
        }

        @Override
        public void writeTextFile(String path, @Nullable String content) throws Exception {
            throw new java.io.IOException(AgentSession.REVIEW_WRITES_NOTHING);
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            AcpJson.PermissionOption no = AdePlanApproval.rejectOption(options);
            return CompletableFuture.completedFuture(no == null ? null : no.optionId());
        }

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            // A plan mode's agent may hand its answer over as the plan it asks to have approved: kept as heard.
            AcpJson.ToolCall call = request.toolCall();
            if (call != null && !call.output().isBlank()) {
                run.heard("\n" + call.output() + "\n");
            }
            return requestPermission(request.title(), request.options());
        }

        private static String oneLine(String text) {
            String flat = text.strip().replaceAll("\\s+", " ");
            return flat.length() <= 80 ? flat : flat.substring(0, 79) + "…";
        }
    }
}
