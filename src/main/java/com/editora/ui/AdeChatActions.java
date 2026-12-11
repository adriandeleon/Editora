package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.agent.AcpJson;
import com.editora.command.CommandRegistry;
import com.editora.config.AdeWindowState;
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
        AdeController.Echo echo();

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

        /** Puts {@code prompt} back in {@code chat}'s composer, when a side shows it. */
        void giveBack(AdeChat chat, String prompt);

        /** The composer of the side that shows chat {@code id}, or null when no side does. */
        @Nullable
        AdeComposer composerOf(String id);

        boolean disposed();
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
        AgentSession session = chat.agentSession();
        SessionRecord known = host.record(chat.id).orElse(null);
        Path folder = chat.place != null ? chat.place.folder() : known == null ? null : AdeChat.folderOf(known);
        AdeRewind.rewind(
                new AdeRewind.Host() {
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
                    public void rewound(@Nullable String prompt, String agentNote) {
                        chat.rewindNote = agentNote;
                        if (prompt != null) {
                            if (sides.showing(chat.id)) {
                                host.giveBack(chat, prompt); // the composer of the side showing it
                            } else {
                                drafts.put(chat.id, prompt); // its draft, shown when the chat is
                            }
                        }
                    }
                },
                turn);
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
        public boolean run(String id) {
            CommandRegistry commands = host.registry();
            if (commands == null || commands.get(id).isEmpty()) {
                host.echo().say(tr("ade.recap.unavailable", id));
                return false;
            }
            // A pane already shown takes the focus: its command would hide it.
            String pane = AdeWindowState.PANES.stream()
                    .filter(p -> AdeController.paneCommand(p).equals(id))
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

    /** What the composers' {@code @} lists offer, a walk per folder for the window's chats. */
    private final AdeMentions mentions = new AdeMentions();

    /**
     * {@code composer} now writes to {@code chat}: its @ list reads the chat's folder, its / list the agent's own
     * commands, Up and Down its prompts, its meter its context and usage, and Send while a turn runs puts the prompt
     * in the chat's queue, whose rows it shows.
     */
    void follow(AdeChat chat, AdeComposer composer) {
        composer.follow(chat.id, chat.transcript());
        composer.setOnQueue(prompt -> queue(chat, prompt));
        composer.setMentionSource((query, then) -> mentions.search(folderOf(chat), query, then));
        composer.setSlashSource(() -> agentCommands(chat.agentSession()));
        composer.showQueue(queued(chat.id), queueActions(chat));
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

    /** Send now on a queued row: the turn that runs stops, and {@code prompt} goes first as it ends. */
    void sendNow(AdeChat chat, AgentPanel.Outgoing prompt) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q == null || !q.removeIf(o -> o == prompt)) {
            return; // gone meanwhile
        }
        if (!chat.transcript().busy()) {
            refreshQueue(chat);
            host.sendTo(chat, prompt); // asked for now: it may start or resume the agent, as Send does
            drainLater(chat);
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
            public void remove(AgentPanel.Outgoing prompt) {
                AdeChatActions.this.remove(chat, prompt);
            }
        };
    }

    /** The composer showing {@code chat} shows its queue as it is now. */
    private void refreshQueue(AdeChat chat) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q != null && q.isEmpty()) {
            queues.remove(chat.id);
        }
        AdeComposer side = host.composerOf(chat.id);
        if (side != null) {
            side.showQueue(queued(chat.id), queueActions(chat));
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
        TranscriptModel model = chat.transcript();
        if (!model.busy()) {
            drain(chat);
            return;
        }
        // The replay as it attaches says the turn runs (the latest Busy only), so the first Busy(false) is its end.
        TranscriptView end = new TranscriptView() {
            @Override
            public void apply(TranscriptEvent event) {
                if (!(event instanceof TranscriptEvent.Busy busy) || busy.busy()) {
                    return;
                }
                model.detach(this);
                draining.remove(chat.id);
                // After the turn's own end is handled (the status, the composer), not inside the model's broadcast.
                Platform.runLater(() -> {
                    if (!host.disposed()) {
                        drain(chat);
                    }
                });
            }
        };
        draining.put(chat.id, () -> model.detach(end));
        model.attach(end);
    }

    /**
     * Sends {@code chat}'s first queued prompt, if the chat can take it now; the rest wait for the turn it starts. A
     * chat that can no longer take one (its agent ended, its IDE window moved on) keeps its queue, and the echo area
     * says Send now sends it: a queue never resumes an agent nobody asked for. A chat the window no longer holds
     * (archived, deleted) gives its queued prompts back to its composer, as a plan comment that could not go.
     */
    private void drain(AdeChat chat) {
        Deque<AgentPanel.Outgoing> q = queues.get(chat.id);
        if (q == null || q.isEmpty()) {
            return;
        }
        if (chats.get(chat.id) != chat) {
            queues.remove(chat.id);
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
            host.echo().say(tr("ade.queue.held", q.size()));
            return;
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
            commands.run(AdeController.paneCommand("plan"));
        }
    }
}
