package com.editora.ui;

import java.nio.file.Path;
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
