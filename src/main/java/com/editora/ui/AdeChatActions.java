package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.command.CommandRegistry;
import com.editora.config.AdeWindowState;
import com.editora.session.SessionContinuity;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What an ADE window does to a chat from its transcript: Rewind to here (the command and the transcript's own), the
 * recap's buttons, and the plan actions, with a comment sent once the turn ends (docs/ade-transcript.md). It reads
 * the window's chats and sides, and keeps a rewound prompt or an unsent comment in the window's maps for when the
 * chat is shown; sending, and putting a prompt back in a composer, go through the {@link Host}. FX thread.
 */
final class AdeChatActions {

    /** What the actions ask of the window. */
    interface Host {
        AdeWindow.Echo echo();

        /** Counts one {@code kind} in the Attention stats (H12): a rewind done. None by default (tests). */
        default void count(com.editora.session.AttentionStats.Kind kind) {}

        /** The dialogs' and the picker's owner; null before the window is built. */
        @Nullable
        Window window();

        /** The window's overlay layer, for the Rewind picker; null before the window is built. */
        @Nullable
        OverlayHost overlay();

        /** The window's commands, for Open plan and the recap's buttons; null before they are registered. */
        @Nullable
        CommandRegistry registry();

        Optional<SessionRecord> record(String id);

        /** Sends {@code prompt} to {@code chat}, shown or not. */
        void sendTo(AdeChat chat, String prompt);

        /** Sends {@code prompt} to {@code chat} with what it attached, shown or not. */
        default void sendTo(AdeChat chat, AgentPanel.Outgoing prompt) {
            sendTo(chat, prompt.text());
        }

        /**
         * Sends {@code prompt} into {@code chat}'s running turn (G4); false when the chat cannot take it now (no turn,
         * an agent that takes no message during one). A turn that ended first hands it to {@code notTaken}.
         */
        default boolean steer(AdeChat chat, AgentPanel.Outgoing prompt, Consumer<AgentPanel.Outgoing> notTaken) {
            return false;
        }

        /** Whether Enter, while a turn runs, sends the prompt into the turn rather than queueing it (a setting). */
        default boolean enterSteers() {
            return false;
        }

        /** Puts {@code prompt} back in {@code chat}'s composer, when a side shows it. */
        void giveBack(AdeChat chat, String prompt);

        /** The composer of the side that shows chat {@code id}, or null when no side does. */
        @Nullable
        AdeComposer composerOf(String id);

        boolean disposed();

        /**
         * Makes the side that shows chat {@code id} the focused one, so a command run for it acts on it; false when no
         * side shows it. True by default (one side).
         */
        default boolean focusOn(String id) {
            return true;
        }

        /** Why window command {@code command} cannot act on chat {@code id} now, or null (a recap button's gray). */
        default @Nullable String unavailableFor(String command, String id) {
            return null;
        }
    }

    private final Map<String, AdeChat> chats;
    private final AdeSides sides;
    private final AdePanes panes;
    private final Function<@Nullable Path, AdeRewind.History> localHistory;
    /** Each chat's draft while another is shown, by chat id: the window's. */
    private final Map<String, String> drafts;
    /** Plan comments their chat could no longer take, by record id, put in its composer when shown: the window's. */
    private final Map<String, String> unsent;

    private final Host host;

    AdeChatActions(
            Map<String, AdeChat> chats,
            AdeSides sides,
            AdePanes panes,
            Function<@Nullable Path, AdeRewind.History> localHistory,
            Map<String, String> drafts,
            Map<String, String> unsent,
            Host host) {
        this.chats = chats;
        this.sides = sides;
        this.panes = panes;
        this.localHistory = localHistory;
        this.drafts = drafts;
        this.unsent = unsent;
        this.host = host;
    }

    /** Test seam: picks the prompt turn the Rewind command rewinds to, from those offered newest first. */
    @Nullable
    Function<List<Integer>, @Nullable Integer> chooseRewind;

    /**
     * Session: Send First Queued Prompt During the Turn (G4): Send during turn on the shown session's first queued
     * prompt, or a word on why nothing went.
     */
    void sendDuringTurnShown() {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            host.echo().say(tr("ade.session.noneOpen"));
            return;
        }
        List<AgentPanel.Outgoing> waiting = queued(chat.id);
        if (waiting.isEmpty()) {
            host.echo().say(tr("ade.queue.empty"));
            return;
        }
        sendDuringTurn(chat, waiting.getFirst());
    }

    /** The Rewind to here command: rewinds the chat shown to the prompt picked. */
    void rewindShown() {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            host.echo().say(tr("ade.session.noneOpen"));
            return;
        }
        List<Integer> turns = chat.agentSession().rewinds().rewindable().stream()
                .filter(turn -> AdeRewind.promptText(chat.transcript(), turn) != null) // this chat's, still shown
                .toList();
        if (turns.isEmpty()) {
            host.echo().say(tr("ade.rewind.nothing"));
            return;
        }
        Function<List<Integer>, @Nullable Integer> choose = chooseRewind;
        if (choose != null) {
            Integer picked = choose.apply(turns);
            if (picked != null) {
                rewind(chat, picked);
            }
        } else if (turns.size() == 1) {
            rewind(chat, turns.get(0));
        } else {
            pickTurn(chat, turns);
        }
    }

    /** Asks which prompt to rewind to in a picker, the newest first, and rewinds to the one chosen. */
    private void pickTurn(AdeChat chat, List<Integer> turns) {
        QuickOpen<Integer> picker = new QuickOpen<>(
                tr("ade.rewind.title"),
                tr("ade.rewind.pick"),
                () -> turns,
                turn -> {
                    String text = AdeRewind.promptText(chat.transcript(), turn);
                    return tr("ade.rewind.choice", turn, text == null ? "" : AgentCoordinator.sessionLabel(text));
                },
                turn -> "",
                turn -> {
                    if (turn != null) {
                        rewind(chat, turn);
                    }
                });
        OverlayHost layer = host.overlay();
        Window owner = host.window();
        if (layer == null || owner == null) {
            return; // not built into a window yet: there is nowhere to show the picker
        }
        picker.setOverlayHost(layer);
        picker.show(owner);
    }

    /** Rewinds {@code chat} to before prompt turn {@code turn} (Rewind to here). FX thread. */
    void rewind(AdeChat chat, int turn) {
        AdeRewind.rewind(rewindHost(chat), turn);
    }

    /**
     * Edit and rerun (H10): rewinds {@code chat} to before prompt turn {@code turn}, then sends {@code text} in that
     * prompt's place. FX thread.
     */
    void rerun(AdeChat chat, int turn, String text) {
        AdeRewind.rerun(rewindHost(chat), turn, text);
    }

    /** The line under Edit and rerun's editor in {@code chat}: whether its agent's conversation goes back too. */
    static String rerunHint(AdeChat chat) {
        return tr(chat.agentSession().rewindsConversation() ? "ade.rerun.hint.conversation" : "ade.rerun.hint.note");
    }

    /** What a rewind of {@code chat} works on and tells. FX thread. */
    private AdeRewind.Host rewindHost(AdeChat chat) {
        AgentSession session = chat.agentSession();
        SessionRecord known = host.record(chat.id).orElse(null);
        Path folder = chat.place != null ? chat.place.folder() : known == null ? null : AdeChat.folderOf(known);
        return new AdeRewind.Host() {
            @Override
            public TranscriptModel transcript() {
                return chat.transcript();
            }

            @Override
            public @Nullable AgentChangeSets changes() {
                return session.changes();
            }

            @Override
            public AgentRewindBook book() {
                return session.rewinds();
            }

            @Override
            public @Nullable String textNow(Path file) throws Exception {
                return session.textNow(file);
            }

            @Override
            public java.util.concurrent.CompletableFuture<@Nullable String> putBack(
                    Path file, String expected, String text) {
                return session.putBack(file, expected, text);
            }

            @Override
            public AdeRewind.History history() {
                return localHistory.apply(folder);
            }

            @Override
            public @Nullable AdeTurnCheckpoints checkpoints() {
                return chat.place == null ? null : chat.place.turnCheckpoints();
            }

            @Override
            public java.util.concurrent.CompletableFuture<@Nullable String> remove(Path file, String expected) {
                return session.remove(file, expected);
            }

            @Override
            public boolean confirm(Confirm.Question question) {
                return Confirm.ask(host.window(), question, 560);
            }

            @Override
            public @Nullable Path root() {
                return folder;
            }

            @Override
            public void say(String text) {
                host.echo().say(text);
            }

            @Override
            public boolean rewindsConversation() {
                return session.rewindsConversation();
            }

            @Override
            public AdeRewind.@Nullable Scope askScope(Confirm.Choice question) {
                return AdeChatActions.askScope(host.window(), question);
            }

            @Override
            public java.util.concurrent.CompletableFuture<Boolean> rewindConversation(int fromTurn) {
                return session.rewindConversation(fromTurn);
            }

            @Override
            public void applied() {
                host.count(com.editora.session.AttentionStats.Kind.REWOUND);
            }

            @Override
            public void rewound(@Nullable String prompt, @Nullable String agentNote) {
                if (agentNote != null) { // none: the agent's conversation goes back too, it needs no note
                    chat.rewindNote = agentNote;
                }
                if (prompt != null) {
                    if (sides.showing(chat.id)) {
                        host.giveBack(chat, prompt); // the composer of the side showing it
                    } else {
                        drafts.put(chat.id, prompt); // its draft, shown when the chat is
                    }
                }
            }

            @Override
            public void rerun(String text, @Nullable String agentNote) {
                if (agentNote != null) {
                    chat.rewindNote = agentNote; // goes before the edited prompt, as after Rewind to here
                }
                host.sendTo(chat, text);
            }
        };
    }

    /**
     * Asks {@code question} (G6), whose answers are {@link AdeRewind.Scope}'s in order: Files and Conversation, the
     * default, and Files Only. Null when cancelled.
     */
    static AdeRewind.@Nullable Scope askScope(@Nullable Window owner, Confirm.Choice question) {
        javafx.scene.control.Alert alert =
                Dialogs.styled(new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION));
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(question.title());
        alert.setHeaderText(question.header());
        alert.setContentText(question.message());
        javafx.scene.control.ButtonType both =
                new javafx.scene.control.ButtonType(question.answer(0), javafx.scene.control.ButtonBar.ButtonData.YES);
        javafx.scene.control.ButtonType files =
                new javafx.scene.control.ButtonType(question.answer(1), javafx.scene.control.ButtonBar.ButtonData.NO);
        javafx.scene.control.ButtonType cancel = Dialogs.cancel();
        alert.getButtonTypes().setAll(both, files, cancel);
        Dialogs.defaultTo(alert, both);
        com.editora.editor.UiZoom.minWidth(alert.getDialogPane(), 560);
        Optional<javafx.scene.control.ButtonType> answer = Dialogs.showAndWait(alert);
        if (answer.isEmpty() || answer.get() == cancel) {
            return null;
        }
        return answer.get() == both ? AdeRewind.Scope.FILES_AND_CONVERSATION : AdeRewind.Scope.FILES;
    }

    /** What {@code chat}'s recap buttons act on. */
    AdeRecapAsker.Host recapHost(AdeChat chat) {
        return new ChatRecapHost(chat);
    }

    /** What {@code chat}'s task list's plan actions act on. */
    AdeTurnCards.PlanHost planHost(AdeChat chat) {
        return new ChatPlanHost(chat);
    }

    /** What the recap's buttons act on: {@code chat}. */
    private final class ChatRecapHost implements AdeRecapAsker.Host {
        private final AdeChat chat;

        ChatRecapHost(AdeChat chat) {
            this.chat = chat;
        }

        @Override
        public @Nullable String lastReply() {
            return chat.transcript().lastReply();
        }

        @Override
        public void reply(String text) {
            sendAfterTurn(chat, text);
        }

        @Override
        public @Nullable String unavailable(String id) {
            return host.unavailableFor(id, chat.id);
        }

        @Override
        public void say(String text) {
            host.echo().say(text);
        }

        @Override
        public boolean run(String id) {
            CommandRegistry commands = host.registry();
            if (commands == null || commands.get(id).isEmpty()) {
                host.echo().say(tr("ade.recap.unavailable", id));
                return false;
            }
            if (AdeRecapAsker.ACTIONS.contains(id) && !host.focusOn(chat.id)) {
                // An action acts on the session the focused side shows: never on another one than this card's.
                host.echo().say(tr("ade.recap.notShown"));
                return false;
            }
            // A pane already shown takes the focus: its command would hide it.
            String pane = AdeWindowState.PANES.stream()
                    .filter(p -> AdeWindow.paneCommand(p).equals(id))
                    .findFirst()
                    .orElse(null);
            if (pane != null && pane.equals(panes.shown())) {
                panes.focus();
                return true;
            }
            return commands.run(id);
        }
    }

    /** What the task list's plan actions do to {@code chat}'s agent: the one the ADE runs, or the IDE window's. */
    private final class ChatPlanHost implements AdeTurnCards.PlanHost {
        private final AdeChat chat;

        ChatPlanHost(AdeChat chat) {
            this.chat = chat;
        }

        private AgentSession session() {
            return chat.agentSession();
        }

        @Override
        public List<AcpJson.ModeInfo> modes() {
            return session().modes();
        }

        @Override
        public @Nullable String modeId() {
            return session().modeId();
        }

        @Override
        public void switchMode(AcpJson.ModeInfo mode, Runnable then) {
            session().setMode(mode, then);
        }

        @Override
        public void sendAfterTurn(String prompt) {
            AdeChatActions.this.sendAfterTurn(chat, prompt);
        }

        @Override
        public void stopTurn() {
            AgentCoordinator ide = chat.ide;
            if (ide != null) {
                ide.stopTurn();
            } else {
                session().cancel();
            }
        }

        @Override
        public void openPlan() {
            showPlanPane();
        }

        @Override
        public void focusComposer() {
            AdeComposer composer = host.disposed() ? null : host.composerOf(chat.id);
            if (composer != null) {
                composer.focusInput();
            }
        }
    }

    /**
     * Sends {@code prompt} to {@code chat} now, or once the turn it runs ends: a comment on a plan written while the
     * agent still works waits for the turn rather than being refused. FX thread.
     */
    void sendAfterTurn(AdeChat chat, String prompt) {
        TranscriptModel model = chat.transcript();
        if (!model.busy()) {
            host.sendTo(chat, prompt);
            return;
        }
        // The replay as it attaches says the turn runs (the latest Busy only), so the first Busy(false) is its end.
        TranscriptView once = new TranscriptView() {
            @Override
            public void apply(TranscriptEvent event) {
                if (!(event instanceof TranscriptEvent.Busy busy) || busy.busy()) {
                    return;
                }
                model.detach(this);
                // After the turn's own end is handled (the status, the composer), not inside the model's broadcast.
                Platform.runLater(() -> {
                    if (host.disposed()) {
                        return;
                    }
                    if (chats.get(chat.id) == chat && takesPromptNow(chat)) {
                        sendAfterTurn(chat, prompt); // a turn started meanwhile: it waits for that one too
                    } else {
                        notSent(chat.id, prompt);
                    }
                });
            }
        };
        model.attach(once);
        host.echo().say(tr("ade.plan.sendsAfterTurn"));
    }

    /**
     * Whether {@code chat} can take a prompt now without a resume or a question: its IDE window still runs it, or
     * its agent here is live. A deferred send never resumes an agent nobody asked for (ADE review 2026-12 round 2,
     * A4).
     */
    private boolean takesPromptNow(AdeChat chat) {
        AgentCoordinator ide = chat.ide;
        if (ide != null) {
            SessionRecord known = host.record(chat.id).orElse(null);
            return known != null && AdeChat.runsInIde(ide, known.acpSessionId());
        }
        AgentSession own = chat.session;
        return own != null && own.isLive();
    }

    /**
     * A plan comment that waited for a turn whose chat can no longer take it (its agent ended, its IDE window moved
     * on, it was archived): it goes to that chat's composer, now when the chat is shown, else when it is next
     * shown; and the echo area says so. Never lost, never sent on its own (round 2, A4).
     */
    private void notSent(String id, String prompt) {
        String title = host.record(id).map(AdeSessionList::titleOf).orElse("");
        AdeComposer side = host.composerOf(id); // either side of the split view
        if (side != null) {
            side.setText(prompt);
            host.echo().say(tr("ade.plan.notSent"));
            return;
        }
        unsent.put(id, prompt);
        host.echo().say(tr("ade.plan.notSentHidden", title));
    }

    /** A comment written on the Plan pane: sent to the chat shown, as its turn ends if one runs. */
    void commentOnPlan(String prompt) {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            host.echo().say(tr("ade.session.noneOpen"));
            return;
        }
        sendAfterTurn(chat, prompt);
    }

    // --- the composer: the chat it writes to, the prompt queue (ADE review 2026-12-10, U4 and decision 3) ----------

    /** Each chat's prompts sent while a turn ran, in the order they go, by chat id. */
    private final Map<String, Deque<AgentPanel.Outgoing>> queues = new HashMap<>();

    /** What stops each chat's queue from hearing its turn's end: the chats whose queue waits now, by chat id. */
    private final Map<String, Runnable> draining = new HashMap<>();

    /**
     * The chats whose queue is paused, by chat id: Stop, or a turn that failed, holds the rows until Send now on one
     * of them or a prompt sent from the composer (decision 1 of the UI/UX review of 2026-12-11, C14).
     */
    private final Set<String> paused = new HashSet<>();

    /** Each chat's kept queue and recall (H9); null until the window sets it. */
    private @Nullable AdeDecisions continuity;

    /** The chats whose kept queue was put back in theirs: from then on, each change of it is kept. */
    private final Set<String> restored = new HashSet<>();

    /** Gives the actions the app's kept queues and recall (H9: a restart loses neither). */
    void continuity(AdeDecisions kept) {
        this.continuity = kept;
    }

    /** What the composers' {@code @} lists offer, a walk per folder for the window's chats. */
    private final AdeMentions mentions = new AdeMentions();

    /**
     * {@code composer} now writes to {@code chat}: its @ list reads the chat's folder, its / list Editora's own rows
     * and the agent's commands, Up and Down its prompts, its meter its context and usage, and Send while a turn runs
     * puts the prompt in the chat's queue, whose rows it shows. A prompt sent or queued from it resumes a paused queue
     * (decision 1 of the UI/UX review of 2026-12-11). The plan usage line shows only for a Claude Code chat (C16).
     */
    void follow(AdeChat chat, AdeComposer composer) {
        composer.follow(chat.id, chat.transcript());
        composer.setOnQueue(prompt -> {
            if (!(host.enterSteers() && steer(chat, prompt))) {
                queue(chat, prompt);
            }
            resume(chat);
        });
        composer.setSteersOnEnter(
                () -> host.enterSteers() && chat.agentSession().canSteer());
        composer.setAfterSend(() -> resume(chat));
        composer.setMentionSource((query, then) -> mentions.search(folderOf(chat), query, then));
        composer.setMentionNote(() -> mentions.note(folderOf(chat)));
        composer.setSlashSource(() -> slashCommands(chat));
        composer.setSlashNote(() -> slashNote(chat.agentSession()));
        composer.setPlanLimited(AdePlanUsage.billsClaudePlan(chat.agentSession().agent()));
        composer.showQueue(queued(chat.id), paused(chat.id), queueActions(chat));
        AdeDecisions kept = continuity;
        if (kept != null) {
            // What the chat kept when it was last open: Up's prompts, and the first time its queue, paused (H9).
            kept.load(chat.id, c -> {
                restore(chat, c);
                composer.recallKept(chat.id, c.recall());
            });
        }
    }

    /**
     * Puts {@code kept}'s queue in front of what {@code chat} queued since, once: a queue kept from before a restart
     * waits paused, for Send now or a new prompt, and is never sent by itself. From then on each change of the chat's
     * queue is kept.
     */
    private void restore(AdeChat chat, SessionContinuity kept) {
        if (!restored.add(chat.id) || host.disposed() || chats.get(chat.id) != chat) {
            return;
        }
        if (!kept.queue().isEmpty()) {
            Deque<AgentPanel.Outgoing> q = queues.computeIfAbsent(chat.id, k -> new ArrayDeque<>());
            List<SessionContinuity.QueuedPrompt> back = kept.queue();
            for (int i = back.size() - 1; i >= 0; i--) {
                q.addFirst(AdeDecisions.outgoingOf(back.get(i)));
            }
            paused.add(chat.id); // never sent by itself: Send now on a row, or a new prompt, sends it on
        }
        refreshQueue(chat);
    }

    /**
     * The / list in the ADE (C15): Editora's own rows that the ADE carries out, each running the window's command,
     * then the agent's commands not named as one of them.
     */
    List<AgentPanel.SlashCommand> slashCommands(AdeChat chat) {
        List<AgentPanel.SlashCommand> out = new ArrayList<>();
        for (OwnSlash row : OWN_SLASH) {
            out.add(new AgentPanel.SlashCommand(row.name(), tr(row.descriptionKey()), () -> runCommand(row.command())));
        }
        for (AgentPanel.SlashCommand c : agentCommands(chat.agentSession())) {
            if (out.stream().noneMatch(o -> o.name().equals(c.name()))) {
                out.add(c);
            }
        }
        return out;
    }

    /** One of Editora's own / rows in the ADE: the name typed, the window's command it runs, its description's key. */
    record OwnSlash(String name, String command, String descriptionKey) {}

    /**
     * Editora's own / rows in the ADE, in the order offered. The IDE panel's rows the ADE has no way to carry out
     * ({@code /agent}, {@code /history}) are left out; {@code /side} and {@code /rewind} are the ADE's own.
     */
    static final List<OwnSlash> OWN_SLASH = List.of(
            new OwnSlash("new", AdeSessions.NEW_SESSION, "agent.slash.new"),
            new OwnSlash("side", AdeSessions.NEW_SIDE_SESSION, "ade.slash.side"),
            new OwnSlash("model", AdeSessions.SELECT_MODEL, "agent.slash.model"),
            new OwnSlash("mode", AdeSessions.SELECT_MODE, "agent.slash.mode"),
            new OwnSlash("review", AdeSessions.REVIEW_TURN, "agent.slash.review"),
            new OwnSlash("undo", AdeSessions.UNDO_TURN, "agent.slash.undo"),
            new OwnSlash("rewind", AdeSessions.REWIND, "ade.slash.rewind"),
            new OwnSlash("copy", AdePanes.COPY_LAST_REPLY, "agent.slash.copy"));

    /** Runs the window's command {@code id}, or says it cannot (no commands yet, or not this one). */
    private void runCommand(String id) {
        CommandRegistry commands = host.registry();
        if (commands == null || commands.get(id).isEmpty()) {
            host.echo().say(tr("ade.recap.unavailable", id));
            return;
        }
        commands.run(id);
    }

    /**
     * The muted row under the / list while {@code session}'s agent has offered no commands: it has not started yet
     * (a closed session, an agent starting), or it is up and has offered none so far. Null once it has.
     */
    static @Nullable String slashNote(AgentSession session) {
        if (!session.agentCommands().isEmpty()) {
            return null;
        }
        return tr(session.isLive() ? "ade.slash.noAgentCommands" : "ade.slash.agentNotStarted");
    }

    /** The / list of {@code session}'s agent: the commands it offers, each typed out when picked. */
    static List<AgentPanel.SlashCommand> agentCommands(AgentSession session) {
        return session.agentCommands().stream()
                .map(c -> new AgentPanel.SlashCommand(c.name(), c.description(), null))
                .toList();
    }

    /** The folder {@code chat} works in, for the @ list: its place's, else its record's; null for a private one. */
    private @Nullable Path folderOf(AdeChat chat) {
        AdeChatPlace place = chat.place;
        if (place != null) {
            return place.folder();
        }
        return host.record(chat.id).map(AdeChat::folderOf).orElse(null);
    }

    /** {@code chat}'s queued prompts, in the order they go. */
    List<AgentPanel.Outgoing> queued(String id) {
        Deque<AgentPanel.Outgoing> q = queues.get(id);
        return q == null ? List.of() : List.copyOf(q);
    }

    /** Whether chat {@code id}'s queue is paused: its rows wait for Send now or a new prompt. */
    boolean paused(String id) {
        return paused.contains(id);
    }

    /**
     * Send while {@code chat}'s turn runs: {@code prompt} waits in its queue and goes as the turn ends, each queued
     * prompt in a turn of its own, in the order sent. FX thread.
     */
    void queue(AdeChat chat, AgentPanel.Outgoing prompt) {
        queues.computeIfAbsent(chat.id, k -> new ArrayDeque<>()).addLast(prompt);
        refreshQueue(chat);
        host.echo().say(tr("ade.queue.queued"));
        drainLater(chat);
    }

    /**
     * Nudge on a Looks stuck card (H7): {@code note} goes into {@code chat}'s running turn where its agent takes a
     * message during one (the Claude Code CLI), else it waits in the queue as the next prompt. True when it went into
     * the turn. FX thread.
     */
    boolean nudge(AdeChat chat, String note) {
        AgentPanel.Outgoing prompt = new AgentPanel.Outgoing(note, List.of(), false);
        if (steer(chat, prompt)) {
            return true;
        }
        queue(chat, prompt);
        return false;
    }

    /**
     * Stop on chat {@code id} (the Stop button, Esc, the Stop command): its queue, if it has one, pauses rather than
     * sending the next prompt as the stopped turn ends. Its rows stay, under "Queue paused".
     */
    void pause(@Nullable String id) {
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null || queued(chat.id).isEmpty()) {
            return;
        }
        paused.add(chat.id);
        refreshQueue(chat);
    }

    /**
     * {@code chat}'s queue goes on (a prompt sent or queued from its composer): its next prompt goes as the turn that
     * runs, or the one being started, ends.
     */
    void resume(AdeChat chat) {
        if (!paused.remove(chat.id) && queued(chat.id).isEmpty()) {
            return;
        }
        refreshQueue(chat);
        if (chat.transcript().busy()) {
            drainLater(chat);
        } else {
            drainAfterNextTurn(chat); // the prompt just sent may start its turn later (an agent resuming)
        }
    }

    /**
     * Sends {@code prompt} into {@code chat}'s running turn (G4); false when the chat cannot take it now. A turn that
     * ended before the agent got it puts the prompt first in the queue, which sends it as its own turn.
     */
    private boolean steer(AdeChat chat, AgentPanel.Outgoing prompt) {
        return host.steer(chat, prompt, notTaken -> {
            queues.computeIfAbsent(chat.id, k -> new ArrayDeque<>()).addFirst(notTaken);
            refreshQueue(chat);
            drainLater(chat);
        });
    }

    /**
     * Send during turn on a queued row (G4): {@code prompt} leaves the queue into the turn that runs, which goes on
     * with it. A chat that cannot take it now (the turn ended, its agent takes none) keeps it queued and says why.
     */
    void sendDuringTurn(AdeChat chat, AgentPanel.Outgoing prompt) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q == null || !q.removeIf(o -> o == prompt)) {
            return; // gone meanwhile
        }
        refreshQueue(chat);
        if (!steer(chat, prompt)) {
            q = queues.computeIfAbsent(chat.id, k -> new ArrayDeque<>());
            q.addFirst(prompt);
            refreshQueue(chat);
            host.echo().say(tr("ade.queue.cannotSteer"));
        }
    }

    /** Send now on a queued row: the turn that runs stops, and {@code prompt} goes first as it ends. */
    void sendNow(AdeChat chat, AgentPanel.Outgoing prompt) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q == null || !q.removeIf(o -> o == prompt)) {
            return; // gone meanwhile
        }
        paused.remove(chat.id); // Send now goes on with the queue
        if (!chat.transcript().busy()) {
            refreshQueue(chat);
            host.sendTo(chat, prompt); // asked for now: it may start or resume the agent, as Send does
            if (chat.transcript().busy()) {
                drainLater(chat);
            } else {
                drainAfterNextTurn(chat);
            }
            return;
        }
        q.addFirst(prompt);
        refreshQueue(chat);
        drainLater(chat);
        host.echo().say(tr("ade.queue.sendingNow"));
        new ChatPlanHost(chat).stopTurn(); // its end sends the queue's first prompt: this one
    }

    /** Edit on a queued row: {@code prompt} leaves the queue for the composer, to change and send again. */
    void edit(AdeChat chat, AgentPanel.Outgoing prompt) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q == null || !q.removeIf(o -> o == prompt)) {
            return;
        }
        refreshQueue(chat);
        AdeComposer side = host.composerOf(chat.id);
        if (side != null) {
            side.takeBack(prompt);
            side.focusInput();
        } else {
            unsent.merge(chat.id, prompt.text(), (a, b) -> a + "\n\n" + b);
        }
    }

    /** Remove on a queued row: {@code prompt} is dropped. */
    void remove(AdeChat chat, AgentPanel.Outgoing prompt) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q != null && q.removeIf(o -> o == prompt)) {
            refreshQueue(chat);
        }
    }

    private AdeComposer.QueueActions queueActions(AdeChat chat) {
        return new AdeComposer.QueueActions() {
            @Override
            public void sendNow(AgentPanel.Outgoing prompt) {
                AdeChatActions.this.sendNow(chat, prompt);
            }

            @Override
            public void edit(AgentPanel.Outgoing prompt) {
                AdeChatActions.this.edit(chat, prompt);
            }

            @Override
            public void sendDuringTurn(AgentPanel.Outgoing prompt) {
                AdeChatActions.this.sendDuringTurn(chat, prompt);
            }

            @Override
            public boolean steers() {
                return chat.agentSession().takesPromptsDuringTurn();
            }

            @Override
            public void remove(AgentPanel.Outgoing prompt) {
                AdeChatActions.this.remove(chat, prompt);
            }
        };
    }

    /** The composer showing {@code chat} shows its queue as it is now; an empty queue is not paused. */
    private void refreshQueue(AdeChat chat) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q != null && q.isEmpty()) {
            queues.remove(chat.id);
        }
        if (!queues.containsKey(chat.id)) {
            paused.remove(chat.id);
        }
        AdeDecisions kept = continuity;
        if (kept != null) {
            if (restored.contains(chat.id)) {
                kept.queueChanged(chat.id, queued(chat.id)); // written only when it changed (H9)
            } else {
                kept.load(chat.id, c -> restore(chat, c)); // the kept queue first, then this one is kept too
            }
        }
        AdeComposer side = host.composerOf(chat.id);
        if (side != null) {
            side.showQueue(queued(chat.id), paused(chat.id), queueActions(chat));
        }
    }

    /**
     * Sends {@code chat}'s next queued prompt as its turn ends (now, when none runs). Once per chat: a second call
     * while it waits does nothing.
     */
    private void drainLater(AdeChat chat) {
        if (draining.containsKey(chat.id) || queued(chat.id).isEmpty()) {
            return;
        }
        if (!chat.transcript().busy()) {
            drain(chat);
            return;
        }
        listenForEnd(chat, false);
    }

    /**
     * As {@link #drainLater}, but for a turn not running yet: the next prompt goes once a turn has started and
     * ended (a prompt was just sent to an agent that may still be resuming).
     */
    private void drainAfterNextTurn(AdeChat chat) {
        if (draining.containsKey(chat.id) || queued(chat.id).isEmpty()) {
            return;
        }
        listenForEnd(chat, true);
    }

    /**
     * Hears the end of {@code chat}'s turn (one that runs now, or with {@code toStart} the next one to start), then
     * drains its queue. A turn that failed pauses the queue first: what was queued after it may rest on it (C14).
     */
    private void listenForEnd(AdeChat chat, boolean toStart) {
        TranscriptModel model = chat.transcript();
        TurnEnd end = new TurnEnd(chat, model, toStart);
        draining.put(chat.id, () -> model.detach(end));
        model.attach(end); // the replay as it attaches says the turn runs (the latest Busy only)
        end.live = true; // from here on, what it hears happens now: not a failure replayed from an earlier turn
    }

    /** What hears the end of a chat's turn for its queue, and whether the turn failed. */
    private final class TurnEnd implements TranscriptView {
        private final AdeChat chat;
        private final TranscriptModel model;
        private boolean started;
        private boolean ended;
        private boolean failed;
        boolean live;

        TurnEnd(AdeChat chat, TranscriptModel model, boolean toStart) {
            this.chat = chat;
            this.model = model;
            this.started = !toStart;
        }

        @Override
        public void apply(TranscriptEvent event) {
            if (event instanceof TranscriptEvent.Failure) {
                failed |= live; // the turn's own failure comes just after its Busy(false): still heard here
                return;
            }
            if (ended || !(event instanceof TranscriptEvent.Busy busy)) {
                return;
            }
            if (busy.busy()) {
                started |= live;
                return;
            }
            if (!started) {
                return;
            }
            ended = true;
            draining.remove(chat.id);
            // After the turn's own end is handled (the status, the composer, its failure), not inside the broadcast.
            Platform.runLater(() -> {
                model.detach(this);
                if (host.disposed()) {
                    return;
                }
                if (failed && !queued(chat.id).isEmpty()) {
                    paused.add(chat.id);
                    refreshQueue(chat);
                }
                drain(chat);
            });
        }
    }

    /**
     * Sends {@code chat}'s first queued prompt, if the chat can take it now; the rest wait for the turn it starts. A
     * paused queue waits (Stop, a failed turn). A chat that can no longer take one (its agent ended, its IDE window
     * moved on) keeps its queue, and the echo area says Send now sends it: a queue never resumes an agent nobody asked
     * for. A chat the window no longer holds (archived, deleted) gives its queued prompts back to its composer, as a
     * plan comment that could not go.
     */
    private void drain(AdeChat chat) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q == null || q.isEmpty()) {
            return;
        }
        if (chats.get(chat.id) != chat) {
            queues.remove(chat.id);
            paused.remove(chat.id);
            StringBuilder all = new StringBuilder();
            for (AgentPanel.Outgoing prompt : q) {
                all.append(all.isEmpty() ? "" : "\n\n").append(prompt.text());
            }
            notSent(chat.id, all.toString());
            return;
        }
        if (chat.transcript().busy()) {
            drainLater(chat); // another turn started first: the queue waits for it too
            return;
        }
        if (!takesPromptNow(chat)) {
            host.echo().say(tr("ade.queue.held", q.size())); // paused or not, Send now is the way on
            return;
        }
        if (paused.contains(chat.id)) {
            return; // its rows say so; Send now or a new prompt goes on
        }
        AgentPanel.Outgoing next = q.pollFirst();
        refreshQueue(chat);
        host.sendTo(chat, next);
        drainLater(chat);
    }

    /** Stops every chat's queue from waiting (the window closes). */
    void disposeQueues() {
        draining.values().forEach(Runnable::run);
        draining.clear();
        queues.clear();
        paused.clear();
        mentions.clear();
    }

    /** Open plan: the Plan pane shows, and takes the focus. */
    private void showPlanPane() {
        if ("plan".equals(panes.shown())) {
            panes.focus();
            return;
        }
        CommandRegistry commands = host.registry();
        if (commands != null) {
            commands.run(AdeWindow.paneCommand("plan"));
        }
    }
}
