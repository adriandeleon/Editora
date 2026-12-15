package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.agent.AcpJson;
import com.editora.editor.PressableBox;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import com.editora.session.SubagentRun;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One entry of the ADE transcript ({@link AdeTranscript}): what it shows, kept as data, and the node that shows it,
 * built only while the entry is on screen or was lately. The transcript holds many entries and few nodes, so every
 * entry can rebuild its node from its data at any time, in the state it is in now (a tool call finished since, a
 * permission answered in another window).
 */
abstract sealed class AdeTranscriptEntry {

    /** The node showing it, or null while none is built. */
    @Nullable
    Node node;

    /**
     * The run of tool steps it belongs to (a tool call or a tool line), whose "N steps" line stands for it in the
     * Summary view (docs/ade-transcript.md, "How much shows"); null for an entry that is no step.
     */
    @Nullable
    Steps steps;

    /**
     * The turn's work it is part of (P2, docs/ade-transcript.md, "Turns"): a tool call, a thought, a subagent card or
     * its rows, a tool line, or a Summary view's steps line. It shows while that work is open; null for an entry that
     * is no work (a prompt, a reply, a decision's line).
     */
    @Nullable
    Work work;

    /** Characters it holds, for the transcript's budget. */
    abstract int chars();

    /** Builds its node, as it is now. */
    abstract Node build(AdeTranscript transcript);

    /** Whether its node is worth keeping even when it has not been seen for a while (it is still changing). */
    boolean live() {
        return false;
    }

    /** The node, built if none is. */
    final Node node(AdeTranscript transcript) {
        Node n = node;
        if (n == null) {
            n = build(transcript);
            node = n;
            if (!(this instanceof Prompt) && copyText() != null) {
                Node card = n;
                card.setOnContextMenuRequested(e -> {
                    menu(transcript).show(card, e.getScreenX(), e.getScreenY());
                    e.consume();
                });
            }
        }
        return n;
    }

    /**
     * What its menu's Copy row copies (MENU-05, M6 audit P4): the reply's Markdown, the thought, the tool call's title,
     * the line, the failure; null for an entry with no menu (the cards that hold buttons of their own).
     */
    @Nullable
    String copyText() {
        return null;
    }

    /** Its right-click menu: Copy. A prompt's has Rewind to here first. */
    ContextMenu menu(AdeTranscript transcript) {
        return new ContextMenu(copyRow());
    }

    /** The Copy row: copies {@link #copyText}; unavailable, saying why, when it is empty. */
    final MenuItem copyRow() {
        // Not tagged (MENU-15): this row copies this card; ade.transcript.copyLastReply copies the latest reply.
        MenuItem copy = new MenuItem(DebugPanelText.bareTitle(tr("command.edit.copy")));
        copy.setGraphic(Icons.copy());
        String text = copyText();
        RowReasons.because(copy, text == null || text.isEmpty() ? "ade.transcript.nothingToCopy" : null);
        copy.setOnAction(e -> RowMenus.copy(copyText()));
        return copy;
    }

    /** The text a long entry keeps: its first {@link AgentPanel#MAX_ENTRY_CHARS}, with what was cut noted. */
    static String capped(String text) {
        if (text.length() <= AgentPanel.MAX_ENTRY_CHARS) {
            return text;
        }
        return text.substring(0, AgentPanel.MAX_ENTRY_CHARS)
                + "\n"
                + tr("output.charactersCut", text.length() - AgentPanel.MAX_ENTRY_CHARS);
    }

    /**
     * A clock that answers {@code start} the first time and then the time the entry ended ({@code end} as it is
     * then, or now while it has not): a cell rebuilt long after the call it shows still says how long it took.
     */
    static LongSupplier recorded(LongSupplier start, LongSupplier end) {
        boolean[] first = {true};
        return () -> {
            if (first[0]) {
                first[0] = false;
                return start.getAsLong();
            }
            return end.getAsLong();
        };
    }

    /**
     * The user's prompt, starting turn {@link #turn} (0: not numbered). Its context menu offers Rewind to here; once
     * rewound it says so (docs/ade-transcript.md, "Rewind to here").
     */
    static final class Prompt extends AdeTranscriptEntry {
        final String text;
        final @Nullable String context;
        final int turn;
        /** When it was sent, epoch milliseconds; not known when not above 0. */
        final long at;
        /** Sent while the turn ran, into it (G4): marked so, and never a turn of its own to rewind to. */
        final boolean duringTurn;

        boolean rewound;
        /** Whether a long prompt was shown whole (C1): a node built again shows it as it was left. */
        boolean whole;

        /** Lines of a prompt shown before "Show the whole prompt" (ADE UI/UX review 2026-12-11, C1). */
        static final int FOLD_LINES = 15;

        /** Characters of a prompt shown before "Show the whole prompt", however few its lines. */
        static final int FOLD_CHARS = 2_000;

        Prompt(String text, @Nullable String context, int turn) {
            this(text, context, turn, TranscriptEvent.UNKNOWN_TIME);
        }

        Prompt(String text, @Nullable String context, int turn, long at) {
            this(text, context, turn, at, List.of(), null, false);
        }

        Prompt(String text, @Nullable String context, int turn, long at, boolean duringTurn) {
            this(text, context, turn, at, List.of(), null, duringTurn);
        }

        /** The pictures the user attached, shown as thumbnails on the card (docs/ade-transcript.md, "Images"). */
        final List<com.editora.agent.TranscriptImage> images;

        /** A prompt with the pictures the user attached; {@code autofix} as below. Not sent during a turn. */
        Prompt(
                String text,
                @Nullable String context,
                int turn,
                long at,
                List<com.editora.agent.TranscriptImage> images,
                @Nullable String autofix) {
            this(text, context, turn, at, images, autofix, false);
        }

        /**
         * A prompt with the pictures the user attached; {@code autofix} non-null for one Auto-fix sent, drawn as its
         * card: what it was about, and the whole prompt folded under "What Auto-fix sent" (docs/ade-autofix.md, "The
         * transcript card"); {@code duringTurn} for one sent into the running turn (G4).
         */
        Prompt(
                String text,
                @Nullable String context,
                int turn,
                long at,
                List<com.editora.agent.TranscriptImage> images,
                @Nullable String autofix,
                boolean duringTurn) {
            this.text = capped(text);
            this.context = context;
            this.turn = turn;
            this.at = at;
            this.duringTurn = duringTurn;
            this.images = List.copyOf(images);
            this.autofix = autofix;
        }

        /** What Auto-fix's prompt was about; null for the user's. */
        final @Nullable String autofix;

        /** Whether an Auto-fix card shows the prompt it sent (its fold is open). */
        boolean sentOpen;

        @Override
        int chars() {
            return text.length()
                    + (context == null ? 0 : context.length())
                    + images.size() * TranscriptEvent.IMAGE_CHARS;
        }

        /** Marks it rewound, its node too when one is built. */
        void markRewound() {
            if (rewound) {
                return;
            }
            rewound = true;
            if (node instanceof VBox entry) {
                showRewound(entry);
            }
        }

        @Override
        Node build(AdeTranscript transcript) {
            VBox turnCard = UiZoom.spacing(new VBox(), 2);
            turnCard.getStyleClass().addAll("agent-user-turn", "ade-prompt");
            String about = autofix;
            if (about != null) {
                autofixCard(turnCard, about);
            } else if (AdeFoldedText.folds(text, FOLD_LINES, FOLD_CHARS)) {
                // A long prompt (a log, a stack trace, a spec) is folded to its start: only that is put in a label
                // (C1).
                turnCard.getChildren()
                        .add(new AdeFoldedText(
                                        text,
                                        false,
                                        FOLD_LINES,
                                        FOLD_CHARS,
                                        AdeFoldedText.Words.PROMPT,
                                        null,
                                        "agent-user-text")
                                .remembered(whole, open -> whole = open));
            } else {
                Label body = new Label(text); // a short one is one label, as before: no more nodes per prompt
                body.getStyleClass().add("agent-user-text");
                body.setWrapText(true);
                turnCard.getChildren().add(body);
            }
            Node pictures = AgentImages.strip(images, null);
            if (pictures != null) {
                turnCard.getChildren().add(pictures);
            }
            if (context != null && !context.isBlank()) {
                Label ctx = new Label(context);
                ctx.getStyleClass().add("agent-user-context");
                ctx.setWrapText(true);
                turnCard.getChildren().add(ctx);
            }
            if (duringTurn) {
                Label during = new Label(tr("ade.prompt.duringTurn"));
                during.getStyleClass().addAll("agent-user-context", "ade-prompt-during");
                com.editora.editor.ControlNames.tip(during, tr("ade.prompt.duringTurn.tip"));
                turnCard.getChildren().add(during);
            }
            // The row is under the card, not in it, as Claude Code Desktop's is: the card is no taller for it. The card
            // is a bubble at the column's end, at most BUBBLE_SHARE of its width (P2).
            VBox entry = new VBox(new BubbleRow(turnCard));
            entry.getStyleClass().add("ade-prompt-entry");
            // Its hover row (docs/agent-message-hover.md): when it was sent, Copy, Edit, Pin (H9), Edit and rerun,
            // Rewind to here and Fork from here (H10).
            List<Button> actions = new ArrayList<>();
            actions.add(ChatMessageBar.action(Icons.copy(), tr("agent.copyMessage"), () -> RowMenus.copy(text)));
            Consumer<String> edit = transcript.onEditPrompt();
            if (edit != null && autofix == null) { // Auto-fix's prompt is not the user's to edit and send again
                actions.add(
                        ChatMessageBar.action(Icons.edit(), tr("ade.message.copyToComposer"), () -> edit.accept(text)));
            }
            Consumer<String> pin = transcript.onPinPrompt();
            if (pin != null && autofix == null) { // H9: the user's own message, kept for after a compaction (D6)
                Button pinButton = ChatMessageBar.action(Icons.pin(), tr("ade.message.pin"), () -> pin.accept(text));
                pinButton.getStyleClass().add("ade-prompt-pin");
                actions.add(pinButton);
            }
            java.util.function.IntConsumer rewind = transcript.onRewind();
            AdeTranscript.Steering steering = transcript.steering();
            Button rewindButton = null;
            if (rewind != null && turn > 0 && !rewound && !duringTurn) {
                if (steering != null && autofix == null) {
                    Button rerun = ChatMessageBar.action(
                            Icons.redo(), tr("ade.rerun.button"), () -> editAndRerun(entry, transcript, steering));
                    rerun.getStyleClass().add(RERUN_STYLE);
                    actions.add(rerun);
                }
                rewindButton = rewindButton(() -> rewind.accept(turn));
                actions.add(rewindButton);
            }
            Button forkButton = null;
            if (steering != null && turn > 0 && !rewound && !duringTurn) {
                forkButton = ChatMessageBar.action(Icons.fork(), tr("ade.fork.button"), () -> steering.fork(turn));
                forkButton.getStyleClass().add(FORK_STYLE);
                actions.add(forkButton);
            }
            entry.getChildren().add(ChatMessageBar.create(entry, at, true, actions));
            if (rewindButton != null) {
                showRewind(rewindButton, transcript);
            }
            if (forkButton != null) {
                showFork(forkButton, transcript);
            }
            if (rewound) {
                showRewound(entry);
            }
            entry.setOnContextMenuRequested(e -> {
                menu(transcript).show(entry, e.getScreenX(), e.getScreenY());
                e.consume();
            });
            return entry;
        }

        /**
         * Fills {@code turnCard} as Auto-fix's card: "⟳ Auto-fix · PR #12 · checks failed (build)" and, folded, what it
         * sent. Its text is in a label only once opened.
         */
        private void autofixCard(VBox turnCard, String about) {
            turnCard.getStyleClass().add("ade-autofix-card");
            Label glyph = new Label("⟳");
            glyph.getStyleClass().add("ade-box-glyph");
            Label title = new Label(tr("ade.autofix.card.title", about));
            title.getStyleClass().add("ade-box-title");
            title.setWrapText(true);
            HBox head = UiZoom.spacing(new HBox(glyph, title), 6);
            head.setAlignment(Pos.CENTER_LEFT);
            VBox sent = new VBox();
            sent.getStyleClass().add("ade-autofix-sent");
            Label chevron = new Label();
            chevron.getStyleClass().add("agent-tool-chevron");
            Label fold = new Label(tr("ade.autofix.card.sent"));
            fold.getStyleClass().add("agent-tool-title");
            PressableBox toggle = new PressableBox(() -> {
                sentOpen = !sentOpen;
                fillSent(sent);
            });
            toggle.getStyleClass().addAll("agent-tool-head", "ade-autofix-sent-head");
            toggle.getChildren().addAll(chevron, fold);
            toggle.setAlignment(Pos.CENTER_LEFT);
            UiZoom.spacing(toggle, 6);
            sent.getChildren().add(toggle);
            turnCard.getChildren().addAll(head, sent);
            turnCard.setAccessibleRole(AccessibleRole.TEXT);
            turnCard.setAccessibleText(tr("ade.autofix.card.accessible", about));
            fillSent(sent);
        }

        /** Shows what Auto-fix sent in {@code sent}, or folds it: the toggle stays, so its focus does. */
        private void fillSent(VBox sent) {
            if (!(sent.getChildren().getFirst() instanceof PressableBox toggle)
                    || !(toggle.getChildren().getFirst() instanceof Label chevron)) {
                return;
            }
            chevron.setText(sentOpen ? "▾" : "▸");
            toggle.setAccessibleText(tr(sentOpen ? "ade.autofix.card.sent.open" : "ade.autofix.card.sent.folded"));
            sent.getChildren().retainAll(toggle);
            if (sentOpen) {
                sent.getChildren()
                        .add(new AdeFoldedText(
                                        text,
                                        false,
                                        FOLD_LINES,
                                        FOLD_CHARS,
                                        AdeFoldedText.Words.PROMPT,
                                        null,
                                        "agent-user-text")
                                .remembered(whole, open -> whole = open));
            }
        }

        /** Whether this is Auto-fix's card and shows what it sent (tests). */
        boolean showsSent() {
            return sentOpen;
        }

        /** The prompt card in {@code entry} (the card and its hover row), or null when it is not a prompt's. */
        static @Nullable VBox card(@Nullable Node entry) {
            if (entry instanceof VBox box
                    && !box.getChildren().isEmpty()
                    && box.getChildren().getFirst() instanceof BubbleRow row
                    && row.bubble() instanceof VBox card
                    && card.getStyleClass().contains("ade-prompt")) {
                return card;
            }
            return null;
        }

        /**
         * The ↶ button on the hover row under the card (ADE review 2026-12-10, U10): shown while the pointer is over
         * the prompt or the keyboard is in it, so Rewind is found where the prompt is.
         */
        private static Button rewindButton(Runnable rewind) {
            Button button = ChatMessageBar.action(Icons.undo(), tr("ade.rewind.button"), rewind);
            button.getStyleClass().add("ade-prompt-rewind");
            return button;
        }

        private static final javafx.css.PseudoClass UNAVAILABLE = javafx.css.PseudoClass.getPseudoClass("unavailable");

        /**
         * Shows the ↶ button as {@code transcript} allows it now (ADE UI/UX review 2026-12-11, C7): only for a turn the
         * rewind book knows (not one replayed from the log, or run before the session was opened here), and greyed
         * while a turn runs, its tooltip saying why. It is not disabled: a disabled control hears no hover, so its
         * tooltip would never show; pressed then, the rewind says why on the status line.
         */
        void showRewind(AdeTranscript transcript) {
            if (node != null && rewindButton(node) instanceof Button b) {
                showRewind(b, transcript);
            }
            if (node != null && node.lookup("." + FORK_STYLE) instanceof Button f) {
                showFork(f, transcript);
            }
        }

        private void showRewind(Button b, AdeTranscript transcript) {
            boolean known = transcript.rewindable(turn);
            boolean busy = transcript.busy();
            show(b, known, busy, "ade.rewind.button");
            // Edit and rerun is a rewind too (H10): offered, and greyed, as Rewind to here is.
            if (b.getParent() != null && b.getParent().lookup("." + RERUN_STYLE) instanceof Button r) {
                show(r, known, busy, "ade.rerun.button");
            }
        }

        /** Fork from here shows while the steering offers it for this turn (H10): not for a turn that still runs. */
        private void showFork(Button f, AdeTranscript transcript) {
            AdeTranscript.Steering steering = transcript.steering();
            boolean offered = steering != null && !rewound && steering.canFork(turn);
            f.setVisible(offered);
            f.setManaged(offered);
        }

        /** Shows {@code b} when {@code known}, greyed with the reason while {@code busy}, else named {@code name}. */
        private static void show(Button b, boolean known, boolean busy, String name) {
            b.setVisible(known);
            b.setManaged(known);
            b.pseudoClassStateChanged(UNAVAILABLE, busy);
            String tip = busy ? tr("ade.rewind.busy") : tr(name);
            com.editora.editor.ControlNames.tip(b, tip);
            b.setAccessibleHelp(busy ? tip : null);
        }

        /** Style class of a prompt's Edit and rerun button (H10). */
        static final String RERUN_STYLE = "ade-prompt-rerun";

        /** Style class of a prompt's Fork from here button (H10). */
        static final String FORK_STYLE = "ade-prompt-fork";

        /** Style class of the inline editor Edit and rerun opens in place of the card (H10). */
        static final String EDITOR_STYLE = "ade-rerun-editor";

        /**
         * Edit and rerun (H10): the card gives way to an editor holding the prompt. Enter rewinds to before this prompt
         * and sends the text in its place; Shift+Enter is a new line; Esc, or Cancel, puts the card back. Nothing is
         * rewound until it is sent.
         */
        private void editAndRerun(VBox entry, AdeTranscript transcript, AdeTranscript.Steering steering) {
            if (entry.lookup("." + EDITOR_STYLE) instanceof VBox open) {
                open.getChildren().getFirst().requestFocus();
                return;
            }
            if (!(entry.getChildren().getFirst() instanceof BubbleRow row)) {
                return;
            }
            javafx.scene.control.TextArea area = new javafx.scene.control.TextArea(text);
            area.setWrapText(true);
            area.setPrefRowCount((int) Math.max(2, Math.min(10, text.lines().count())));
            area.getStyleClass().add("ade-rerun-text");
            area.setAccessibleText(tr("ade.rerun.button"));
            Label hint = new Label(steering.rerunHint());
            hint.getStyleClass().add("agent-user-context");
            hint.setWrapText(true);
            Button send = new Button(tr("ade.rerun.send"));
            send.getStyleClass().add("accent");
            Button cancel = new Button(tr("dialog.cancel"));
            HBox buttons = UiZoom.spacing(new HBox(cancel, send), 6);
            buttons.setAlignment(Pos.CENTER_RIGHT);
            VBox editor = UiZoom.spacing(new VBox(area, hint, buttons), 4);
            editor.getStyleClass().add(EDITOR_STYLE);
            Runnable close = () -> {
                entry.getChildren().remove(editor);
                row.setVisible(true);
                row.setManaged(true);
            };
            Runnable go = () -> {
                String edited = area.getText().strip();
                if (edited.isEmpty()) {
                    return;
                }
                if (transcript.busy()) { // the text stays: sent once the turn ends
                    hint.setText(tr("ade.rewind.busy"));
                    return;
                }
                close.run();
                steering.rerun(turn, edited);
            };
            send.setOnAction(e -> go.run());
            cancel.setOnAction(e -> close.run());
            area.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == javafx.scene.input.KeyCode.ENTER && !e.isShiftDown() && !e.isAltDown()) {
                    e.consume();
                    go.run();
                } else if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                    e.consume();
                    close.run();
                }
            });
            row.setVisible(false);
            row.setManaged(false);
            entry.getChildren().add(1, editor);
            area.requestFocus();
            area.end();
        }

        /** The inline editor Edit and rerun opened in {@code entry}, or null when none is open (tests). */
        static javafx.scene.control.@Nullable TextArea rerunEditor(Node entry) {
            return entry.lookup("." + EDITOR_STYLE) instanceof VBox editor
                            && editor.getChildren().getFirst() instanceof javafx.scene.control.TextArea area
                    ? area
                    : null;
        }

        /** The ↶ button of {@code card}, or null when it has none (tests). */
        static @Nullable Button rewindButton(Node card) {
            return card.lookup(".ade-prompt-rewind") instanceof Button b ? b : null;
        }

        @Override
        String copyText() {
            return text;
        }

        /**
         * The card's context menu: Rewind to here, disabled with the reason when it cannot, Pin to Decisions (H9), and
         * Copy.
         */
        @Override
        ContextMenu menu(AdeTranscript transcript) {
            java.util.function.IntConsumer rewind = transcript.onRewind();
            // Not tagged with the Rewind command (MENU-15): that command opens a picker of prompts, this row rewinds
            // this one, so the command's chord would promise something else.
            MenuItem item = new MenuItem(tr("ade.rewind.menu"), Icons.history()); // as the Session menu's Rewind
            String why = rewound
                    ? "ade.rewind.why.rewound"
                    : duringTurn
                            ? "ade.rewind.why.duringTurn"
                            : rewind == null || !transcript.rewindable(turn)
                                    ? "ade.rewind.why.unknown"
                                    : transcript.busy() ? "ade.rewind.why.busy" : null;
            RowReasons.because(item, why);
            if (rewind != null && !duringTurn) {
                item.setOnAction(e -> rewind.accept(turn));
            }
            // Pin to Decisions (H9): there, greyed with its reason, for Auto-fix's prompt, which is not the user's.
            Consumer<String> pin = transcript.onPinPrompt();
            MenuItem pinRow = null;
            if (pin != null) {
                pinRow = new MenuItem(tr("ade.message.pin"), Icons.pin());
                RowReasons.because(pinRow, autofix != null ? "ade.decisions.why.autofix" : null);
                if (autofix == null) {
                    pinRow.setOnAction(e -> pin.accept(text));
                }
            }
            AdeTranscript.Steering steering = transcript.steering();
            if (steering == null || autofix != null) {
                return new ContextMenu(withPin(pinRow, item));
            }
            // Edit and rerun and Fork from here (H10): the hover row's, for the keyboard and the pointer alike.
            MenuItem rerun = RowReasons.because(new MenuItem(tr("ade.rerun.menu"), Icons.redo()), why);
            if (why == null && node instanceof VBox entry) {
                rerun.setOnAction(e -> editAndRerun(entry, transcript, steering));
            }
            MenuItem fork = new MenuItem(tr("ade.fork.menu"), Icons.fork());
            RowReasons.because(
                    fork,
                    rewound
                            ? "ade.rewind.why.rewound"
                            : duringTurn
                                    ? "ade.rewind.why.duringTurn"
                                    : !steering.canFork(turn) ? "ade.fork.why.notYet" : null);
            if (!fork.isDisable()) {
                fork.setOnAction(e -> steering.fork(turn));
            }
            return new ContextMenu(withPin(pinRow, item, rerun, fork));
        }

        /** {@code rows}, then {@code pinRow} when there is one, then Copy: a prompt card's menu. */
        private MenuItem[] withPin(@Nullable MenuItem pinRow, MenuItem... rows) {
            List<MenuItem> all = new ArrayList<>(List.of(rows));
            if (pinRow != null) {
                all.add(pinRow);
            }
            all.add(copyRow());
            return all.toArray(MenuItem[]::new);
        }

        private static void showRewound(VBox entry) {
            VBox card = card(entry);
            if (card == null || card.getStyleClass().contains("ade-rewound")) {
                return;
            }
            card.getStyleClass().add("ade-rewound");
            if (rewindButton(entry) instanceof Button b && b.getParent() instanceof HBox bar) {
                bar.getChildren().remove(b); // nothing to rewind, rerun or fork from
                bar.getChildren()
                        .removeIf(n -> n.getStyleClass().contains(RERUN_STYLE)
                                || n.getStyleClass().contains(FORK_STYLE));
            }
            Label chip = new Label(tr("ade.rewind.chip"));
            chip.getStyleClass().add("ade-rewound-chip");
            card.getChildren().add(0, chip);
            card.setAccessibleHelp(tr("ade.rewind.chip"));
        }
    }

    /** The agent's reply, as Markdown, still growing while {@link #open}. */
    static final class Reply extends AdeTranscriptEntry {
        private final StringBuilder markdown = new StringBuilder();
        /** Characters offered past {@link AgentPanel#MAX_ENTRY_CHARS}: counted, not kept. */
        private long cut;
        /** Whether chunks still join it: the reply streams until another entry follows or the turn ends. */
        boolean open = true;
        /**
         * How many characters of its Markdown its node shows rendered, or -1 while it shows none rendered yet. A
         * length, not a second copy of the text (ADE review 2026-12-10, T12).
         */
        int renderedChars = -1;
        /** Names its Mermaid diagrams by source line, so a re-render finds them drawn. */
        final String surface;

        /**
         * While it streams: the container of its rendered blocks, or null until a whole render made one (or after
         * its node was rebuilt). Only the blocks past {@link #settledChars} are parsed and built again per render, as
         * the AI Agent panel does ({@link AgentStreamSplit}; ADE review 2026-12-10, T3).
         */
        javafx.scene.layout.@Nullable Pane streamBlocks;
        /** Characters at the start of its Markdown whose blocks are settled: rendered once and kept. */
        int settledChars;
        /** Lines in {@link #settledChars}: the first line of the rest, which keys its diagrams. */
        int settledLines;
        /** Nodes in {@link #streamBlocks} that show the settled part. */
        int settledBlocks;

        /** When it began, epoch milliseconds; not known when not above 0. */
        final long at;

        Reply(String surface) {
            this(surface, TranscriptEvent.UNKNOWN_TIME);
        }

        Reply(String surface, long at) {
            this.surface = surface;
            this.at = at;
        }

        /**
         * The box its Markdown is rendered in, inside {@code node} (its card, which also holds the hover row); null
         * when {@code node} is not a reply's.
         */
        static @Nullable VBox content(@Nullable Node node) {
            if (node instanceof VBox card
                    && !card.getChildren().isEmpty()
                    && card.getChildren().getFirst() instanceof VBox wrapper
                    && wrapper.getStyleClass().contains("ade-reply")) {
                return wrapper;
            }
            return null;
        }

        void append(String chunk) {
            int room = AgentPanel.MAX_ENTRY_CHARS - markdown.length();
            if (chunk.length() > room) {
                cut += chunk.length() - Math.max(0, room);
                chunk = chunk.substring(0, Math.max(0, room));
            }
            markdown.append(chunk);
        }

        /** The Markdown it shows: what was kept, and what was cut noted once it closed. */
        String markdown() {
            return cut > 0 && !open ? markdown + "\n\n" + tr("output.charactersCut", cut) : markdown.toString();
        }

        @Override
        int chars() {
            return markdown.length();
        }

        @Override
        String copyText() {
            return markdown();
        }

        @Override
        boolean live() {
            return open;
        }

        /**
         * Characters of a reply shown as plain text until its render lands: enough to fill a screen, so the cell has
         * about its height from the start, without laying out a 200,000-character Label first (ADE review 2026-12-10,
         * T14).
         */
        static final int PREVIEW_CHARS = 4_000;

        /** The plain text shown until the render lands: its first {@link #PREVIEW_CHARS}, with "…" when cut. */
        String preview() {
            return markdown.length() <= PREVIEW_CHARS
                    ? markdown.toString()
                    : markdown.substring(0, PREVIEW_CHARS) + "…";
        }

        @Override
        Node build(AdeTranscript transcript) {
            VBox wrapper = new VBox();
            wrapper.getStyleClass().addAll("agent-message", "ade-reply");
            // The text, wrapped, until its render lands: the cell has its height from the start.
            Label plain = new Label(preview());
            plain.setWrapText(true);
            plain.getStyleClass().add("ade-reply-plain");
            wrapper.getChildren().add(plain);
            renderedChars = -1; // the transcript renders it once it is the node
            streamBlocks = null; // a new node: the next render is whole
            settledChars = 0;
            settledLines = 0;
            settledBlocks = 0;
            // The card: the reply and its hover row, when it began and Copy (docs/agent-message-hover.md).
            VBox card = new VBox(wrapper);
            card.getStyleClass().add("ade-reply-card");
            card.getChildren()
                    .add(ChatMessageBar.create(
                            card,
                            at,
                            false,
                            List.of(ChatMessageBar.action(
                                    Icons.copy(), tr("agent.copyMessage"), () -> RowMenus.copy(markdown())))));
            return card;
        }
    }

    /** What the agent thought, closed to one line. */
    static final class Thought extends AdeTranscriptEntry {
        final StringBuilder text = new StringBuilder();
        final long startedAt;
        long endedAt = -1;

        Thought(long startedAt) {
            this.startedAt = startedAt;
        }

        @Override
        int chars() {
            return text.length();
        }

        @Override
        String copyText() {
            return text.toString();
        }

        @Override
        boolean live() {
            return endedAt < 0;
        }

        void end(long at) {
            if (endedAt < 0) {
                endedAt = startedAt == 0 ? 0 : at; // begun before this view came: how long is not known
                if (node instanceof AgentThoughtBlock block) {
                    block.finish();
                }
            }
        }

        @Override
        Node build(AdeTranscript transcript) {
            AgentThoughtBlock block =
                    new AgentThoughtBlock(recorded(() -> startedAt, () -> endedAt < 0 ? transcript.now() : endedAt));
            block.append(text.toString());
            if (endedAt >= 0) {
                block.finish();
            }
            return block;
        }
    }

    /**
     * A tool call: its updates merged into one state ({@link TranscriptEvent.ToolCall#merged}), applied to a compact
     * card. Only the merge is kept, not every update, and its output and diffs count toward the transcript's bound
     * (ADE review 2026-12-10, T4).
     */
    static final class Tool extends AdeTranscriptEntry {
        final String id;
        /** The call as its updates so far leave it, or null before the first. */
        AcpJson.@Nullable ToolCall state;

        final long startedAt;
        long endedAt = -1;
        /** The turn ended with it unfinished. */
        boolean abandoned;

        private int chars;

        Tool(String id, long startedAt) {
            this.id = id;
            this.startedAt = startedAt;
        }

        void update(AcpJson.ToolCall call, long at) {
            AcpJson.ToolCall prev = state;
            state = prev == null ? call : TranscriptEvent.ToolCall.merged(prev, call);
            chars = TranscriptEvent.ToolCall.chars(state);
            if (endedAt < 0 && call.status() != null && AgentToolCard.finished(call.status())) {
                endedAt = startedAt == 0 ? 0 : at; // begun before this view came: how long it took is not known
            }
            if (node instanceof AgentToolCard card) {
                card.apply(call);
            }
        }

        void abandon() {
            abandoned = true;
            if (node instanceof AgentToolCard card) {
                card.abandon();
            }
        }

        @Override
        int chars() {
            return chars;
        }

        /** The call's title as its last update gives it (the card's own words: command, file, query). */
        @Override
        String copyText() {
            AcpJson.ToolCall now = state;
            String title = now == null ? null : now.title();
            return title == null || title.isBlank() ? "" : title;
        }

        @Override
        boolean live() {
            return endedAt < 0 && !abandoned;
        }

        @Override
        Node build(AdeTranscript transcript) {
            AgentToolCard card = new AgentToolCard(
                    id,
                    recorded(() -> startedAt, () -> endedAt < 0 ? transcript.now() : endedAt),
                    transcript.onOpenLocation());
            card.getStyleClass().add("ade-tool");
            card.setDetail(transcript.everyStep()); // the Every step view opens every call
            AcpJson.ToolCall now = state;
            if (now != null) {
                card.apply(now);
            }
            if (abandoned) {
                card.abandon();
            }
            return card;
        }
    }

    /**
     * A subagent of the chat's agent (docs/ade-side-sessions.md, A2): its card, folded by default. It takes the place
     * of the tool call that started it (for the Claude Code CLI, the {@code Agent} call), whose result is its report;
     * a run no call names has a card of its own where it was announced. Open, its steps follow it as entries of their
     * own ({@link #rows}), so a long run is virtualised like the rest of the transcript; folded it is one entry and
     * one node however many steps it has.
     */
    static final class Run extends AdeTranscriptEntry {
        final String id;
        SubagentRun run;
        /** The call that started it, merged, once it is linked; its output is the report. */
        AcpJson.@Nullable ToolCall call;

        boolean open;
        /** Its step rows in the transcript while it is open: its calls, then its messages. */
        final List<AdeTranscriptEntry> rows = new ArrayList<>();

        Run(SubagentRun run) {
            this.id = run.id();
            this.run = run;
        }

        /** The start of the call's result, or null while it has none. */
        @Nullable
        String report() {
            AcpJson.ToolCall c = call;
            return c == null || c.output().isBlank() ? null : c.output();
        }

        @Override
        int chars() {
            AcpJson.ToolCall c = call;
            return run.title().length()
                    + run.description().length()
                    + (c == null ? 0 : TranscriptEvent.ToolCall.chars(c));
        }

        /** Copy copies its report once it ended with one (C3); its title while it runs. */
        @Override
        String copyText() {
            String report = report();
            return !run.active() && report != null ? report.strip() : run.title();
        }

        /** Whether its opened card ends with its report: it ended, and its call gave one (C3). */
        boolean reports() {
            return !run.active() && report() != null;
        }

        @Override
        boolean live() {
            return run.active();
        }

        /** Shows the run as it is now on its card, if one is built. */
        void refresh() {
            if (node instanceof AgentSubagentCard card) {
                card.show(run, report(), open);
            }
        }

        /** {@link #refresh} on the next pulse, once for however many steps come before it. */
        void refreshSoon() {
            if (node instanceof AgentSubagentCard card) {
                card.showSoon(run, report(), open);
            }
        }

        @Override
        Node build(AdeTranscript transcript) {
            AgentSubagentCard card = new AgentSubagentCard(
                    true,
                    () -> transcript.toggleRun(this),
                    transcript.stopsSubagents() ? () -> transcript.stopRun(this) : null,
                    null);
            card.getStyleClass().add("ade-subagent");
            card.show(run, report(), open);
            return card;
        }
    }

    /** A row of an open subagent card: one of its steps, or its report. */
    sealed interface RunRow permits RunCall, RunMessages, RunReport {}

    /** One tool call of an open subagent, under its card. */
    static final class RunCall extends AdeTranscriptEntry implements RunRow {
        AcpJson.ToolCall state;

        RunCall(AcpJson.ToolCall state) {
            this.state = state;
        }

        String id() {
            return state.id();
        }

        void update(AcpJson.ToolCall merged) {
            state = merged;
            if (node instanceof VBox row && row.getChildren().getFirst() instanceof AgentToolCard card) {
                card.apply(merged);
            }
        }

        @Override
        int chars() {
            return 0; // its run's, counted by the model
        }

        @Override
        String copyText() {
            String title = state.title();
            return title == null || title.isBlank() ? "" : title;
        }

        @Override
        Node build(AdeTranscript transcript) {
            AgentToolCard card = new AgentToolCard(state.id(), () -> 0, transcript.onOpenLocation());
            card.getStyleClass().add("ade-tool");
            card.apply(state);
            VBox row = new VBox(card);
            row.getStyleClass().add("ade-subagent-row");
            return row;
        }
    }

    /** The replies and thoughts of an open subagent: one row, folded to "Messages (n)", under its calls. */
    static final class RunMessages extends AdeTranscriptEntry implements RunRow {
        final Run owner;
        List<TranscriptEvent> texts;
        boolean open;

        RunMessages(Run owner, List<TranscriptEvent> texts) {
            this.owner = owner;
            this.texts = texts;
        }

        void update(List<TranscriptEvent> now) {
            texts = now;
            if (node instanceof VBox row) {
                fillSoon(row); // a streaming subagent renders its open messages once per pulse, not per chunk
            }
        }

        @Override
        int chars() {
            return 0; // its run's, counted by the model
        }

        @Override
        String copyText() {
            StringBuilder out = new StringBuilder();
            for (TranscriptEvent e : texts) {
                String text = e instanceof TranscriptEvent.AgentText t
                        ? t.text()
                        : e instanceof TranscriptEvent.Thought t ? t.text() : "";
                if (!text.isEmpty()) {
                    out.append(out.isEmpty() ? "" : "\n\n").append(text);
                }
            }
            return out.toString();
        }

        @Override
        Node build(AdeTranscript transcript) {
            VBox row = new VBox();
            row.getStyleClass().addAll("ade-subagent-row", "ade-subagent-messages");
            PressableBox head = new PressableBox(() -> {
                open = !open;
                fill(row);
            });
            head.getStyleClass().addAll("agent-tool-head", "ade-subagent-messages-head");
            Label chevron = new Label();
            chevron.getStyleClass().add("agent-tool-chevron");
            Label title = new Label();
            title.getStyleClass().add("agent-tool-title");
            head.getChildren().addAll(chevron, title);
            head.setAlignment(Pos.CENTER_LEFT);
            UiZoom.spacing(head, 6);
            VBox text = new VBox();
            text.getStyleClass().add("ade-subagent-text");
            row.getChildren().addAll(head, text);
            onLink = transcript.linkHandler();
            fill(row);
            return row;
        }

        /** What a link in the messages does, from the transcript that built the row. */
        private @Nullable Consumer<String> onLink;

        /** The text the open row shows rendered, or null while it shows none: a step that changes nothing is free. */
        private @Nullable String shown;

        /** Whether a {@link #fill} waits for the next pulse (the messages stream). */
        private boolean fillQueued;

        /** {@link #fill} on the next pulse, once however many steps come before it. */
        private void fillSoon(VBox row) {
            if (!fillQueued) {
                fillQueued = true;
                javafx.application.Platform.runLater(() -> {
                    fillQueued = false;
                    if (node == row) {
                        fill(row);
                    }
                });
            }
        }

        /**
         * Shows the row's state in {@code row} (built by {@link #build}): its head stays, so its focus does. Open, the
         * messages show as Markdown, rendered as a reply is (C13), folded past {@link #FOLD_LINES} lines.
         */
        private void fill(VBox row) {
            if (!(row.getChildren().get(0) instanceof PressableBox head)
                    || !(head.getChildren().get(0) instanceof Label chevron)
                    || !(head.getChildren().get(1) instanceof Label title)
                    || !(row.getChildren().get(1) instanceof VBox text)) {
                return;
            }
            int count = owner.run.messages();
            chevron.setText(open ? "▾" : "▸");
            title.setText(tr("agent.subagent.messages", count));
            head.setAccessibleText(tr(open ? "agent.subagent.messagesOpen" : "agent.subagent.messagesFolded", count));
            text.setVisible(open);
            text.setManaged(open);
            if (!open) {
                text.getChildren().clear();
                shown = null;
                return;
            }
            String now = copyText();
            if (now.equals(shown)) {
                return;
            }
            shown = now;
            text.getChildren()
                    .setAll(new AdeFoldedText(
                            now,
                            true,
                            FOLD_LINES,
                            FOLD_CHARS,
                            AdeFoldedText.Words.MESSAGES,
                            onLink,
                            "ade-reply-plain",
                            "agent-message",
                            "ade-subagent-markdown"));
        }

        /** Lines of a subagent's messages, or of its report, shown before the link that shows the rest. */
        static final int FOLD_LINES = 20;

        /** Characters of those shown before that link, however few their lines. */
        static final int FOLD_CHARS = 4_000;
    }

    /**
     * The report of an ended subagent, as the last row of its opened card (ADE UI/UX review 2026-12-11, C3): the call's
     * result rendered as Markdown, folded past {@link RunMessages#FOLD_LINES} lines. Before, it was one line cut with
     * "…", and the whole of it two folds down under Messages.
     */
    static final class RunReport extends AdeTranscriptEntry implements RunRow {
        final Run owner;
        /** The report it shows. */
        String text;

        RunReport(Run owner, String text) {
            this.owner = owner;
            this.text = text.strip();
        }

        /** The report changed (the call's result grew): its node shows it anew when built again. */
        void update(String now, AdeTranscript transcript) {
            String t = now.strip();
            if (t.equals(text)) {
                return;
            }
            text = t;
            if (node instanceof VBox row && row.getChildren().size() > 1) {
                row.getChildren().set(1, body(transcript));
            }
        }

        @Override
        int chars() {
            return 0; // its run's call, counted with the run
        }

        @Override
        String copyText() {
            return text;
        }

        @Override
        Node build(AdeTranscript transcript) {
            Label head = new Label(tr("agent.subagent.reportHead"));
            head.getStyleClass().addAll("agent-tool-title", "ade-subagent-report-head");
            VBox row = UiZoom.spacing(new VBox(head, body(transcript)), 2);
            row.getStyleClass().addAll("ade-subagent-row", "ade-subagent-report");
            return row;
        }

        private AdeFoldedText body(AdeTranscript transcript) {
            return new AdeFoldedText(
                    text,
                    true,
                    RunMessages.FOLD_LINES,
                    RunMessages.FOLD_CHARS,
                    AdeFoldedText.Words.REPORT,
                    transcript.linkHandler(),
                    "ade-reply-plain",
                    "agent-message",
                    "ade-subagent-markdown");
        }
    }

    /**
     * The first line of a transcript whose oldest entries are no longer shown (ADE UI/UX review 2026-12-11, C11): past
     * {@link com.editora.session.TranscriptModel#MAX_ENTRIES} entries or {@link
     * com.editora.session.TranscriptModel#MAX_CHARS} characters they leave the view, and Ctrl+Home lands here, not
     * mid-session as if it were the start.
     */
    static final class Earlier extends AdeTranscriptEntry {
        @Override
        int chars() {
            return 0;
        }

        @Override
        String copyText() {
            return tr("ade.transcript.earlier");
        }

        @Override
        Node build(AdeTranscript transcript) {
            Label label = new Label(tr("ade.transcript.earlier"));
            label.setWrapText(true);
            label.getStyleClass().addAll("ade-line", "ade-earlier");
            return label;
        }
    }

    /** A plain line, or a tool line from an agent that names no call. */
    static final class Line extends AdeTranscriptEntry {
        final String text;
        final boolean tool;

        Line(String text, boolean tool) {
            this.text = capped(text);
            this.tool = tool;
        }

        @Override
        int chars() {
            return text.length();
        }

        @Override
        String copyText() {
            return text;
        }

        @Override
        Node build(AdeTranscript transcript) {
            if (tool) {
                Text glyph = new Text("⚙ ");
                glyph.getStyleClass().add("agent-tool-glyph");
                Text command = new Text(text);
                command.getStyleClass().add("agent-cmd-plain");
                TextFlow flow = new TextFlow(glyph, command);
                flow.getStyleClass().add("ade-tool-line");
                return flow;
            }
            Label label = new Label(text);
            label.setWrapText(true);
            label.getStyleClass().add("ade-line");
            return label;
        }
    }

    /**
     * How an Auto-fix turn ended (docs/ade-autofix.md, "The transcript card"): "Result: pushed 4c1d2e0 (a fast-forward
     * of 3f2a1c9) · 2 of 3 fixes this hour", or why Auto-fix stopped.
     */
    static final class AutofixResult extends AdeTranscriptEntry {
        final String text;
        final boolean stopped;

        AutofixResult(String text, boolean stopped) {
            this.text = capped(text);
            this.stopped = stopped;
        }

        @Override
        int chars() {
            return text.length();
        }

        @Override
        String copyText() {
            return text;
        }

        @Override
        Node build(AdeTranscript transcript) {
            Label label = new Label(tr("ade.autofix.card.result", text));
            label.setWrapText(true);
            label.getStyleClass().addAll("ade-line", "ade-autofix-result");
            if (stopped) {
                label.getStyleClass().add("ade-autofix-stopped");
            }
            return label;
        }
    }

    /**
     * A debug session in the chat's folder paused (docs/ade-debugger.md §2e): the reason, the top frame as file:line
     * and its method. A click, or Enter, shows the Debug pane on the stop.
     */
    static final class Paused extends AdeTranscriptEntry {
        final TranscriptEvent.Paused paused;

        Paused(TranscriptEvent.Paused paused) {
            this.paused = paused;
        }

        @Override
        int chars() {
            return paused.chars();
        }

        @Override
        String copyText() {
            return paused.logLine();
        }

        @Override
        Node build(AdeTranscript transcript) {
            String said = paused.method().isBlank()
                    ? tr("ade.debug.card", AdeDebugPane.reasonWord(paused.reason()), paused.where())
                    : tr("ade.debug.cardIn", AdeDebugPane.reasonWord(paused.reason()), paused.where(), paused.method());
            javafx.scene.control.Button card = new javafx.scene.control.Button(said);
            card.setWrapText(true);
            card.setMaxWidth(Double.MAX_VALUE);
            card.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            card.getStyleClass().addAll("flat", "ade-line", "ade-debug-paused");
            card.setGraphic(Icons.debug());
            com.editora.editor.ControlNames.tip(card, tr("ade.debug.cardTip"));
            card.setAccessibleText(said + ". " + tr("ade.debug.cardTip"));
            card.setOnAction(e -> transcript.openDebug());
            return card;
        }
    }

    /** A side session's note ({@link AdeSideNoteCard}): its turn ended, or it waits on you. */
    static final class SideNote extends AdeTranscriptEntry {
        final TranscriptEvent.SideNote note;

        SideNote(TranscriptEvent.SideNote note) {
            this.note = note;
        }

        @Override
        int chars() {
            return note.chars();
        }

        /** A needs-you note whose side session moved on since: a later note of it came (C29). */
        boolean answered;

        /** Marks a needs-you note answered, its card too when one is built. */
        void markAnswered() {
            if (answered || !note.needsYou()) {
                return;
            }
            answered = true;
            if (node instanceof VBox card) {
                AdeSideNoteCard.showAnswered(card, note, System.currentTimeMillis());
            }
        }

        @Override
        String copyText() {
            return answered ? tr("ade.sideNote.answeredLine", note.title()) : AdeSideNoteCard.line(note);
        }

        @Override
        Node build(AdeTranscript transcript) {
            return AdeSideNoteCard.node(note, transcript.sideNoteActions(), answered);
        }
    }

    /** A side session started from this chat ({@link AdeSideLinkCard}): its state, kept current. */
    static final class SideLink extends AdeTranscriptEntry {
        final TranscriptEvent.SideStarted event;

        SideLink(TranscriptEvent.SideStarted event) {
            this.event = event;
        }

        @Override
        int chars() {
            return event.chars();
        }

        /** The side session's record as the window reads it now; null without a window, or when it is deleted. */
        private static @Nullable SessionRecord child(AdeTranscript transcript, String id) {
            AdeSideNoteCard.Actions actions = transcript.sideNoteActions();
            return actions == null ? null : actions.record(id).orElse(null);
        }

        /** The catalog changed: the card shows the side session's state now, when it is built. */
        void refresh(AdeTranscript transcript) {
            if (node instanceof VBox card) {
                SessionRecord child = child(transcript, event.childId());
                AdeSideLinkCard.show(
                        card,
                        event,
                        transcript.sideNoteActions() == null
                                ? AdeSideLinkCard.State.UNKNOWN
                                : AdeSideLinkCard.stateOf(child),
                        child);
            }
        }

        /** Copy says the state the card shows. */
        private AdeSideLinkCard.State shownState = AdeSideLinkCard.State.UNKNOWN;

        @Override
        String copyText() {
            return AdeSideLinkCard.line(event, node instanceof VBox card ? AdeSideLinkCard.shown(card) : shownState);
        }

        @Override
        Node build(AdeTranscript transcript) {
            SessionRecord child = child(transcript, event.childId());
            VBox card = AdeSideLinkCard.build(event, transcript.sideNoteActions(), child);
            shownState = AdeSideLinkCard.shown(card);
            return card;
        }
    }

    /** A failed turn, with Retry when it can be sent again. */
    static final class Failure extends AdeTranscriptEntry {
        final String message;
        final @Nullable Runnable retry;
        boolean retried;
        /** Its Retry button while built: the command disables it as the button does. */
        private @Nullable Button retryButton;

        Failure(String message, @Nullable Runnable retry) {
            this.message = capped(message);
            this.retry = retry;
        }

        /** Whether Retry can still run: the turn offered one and it was not pressed yet. */
        boolean canRetry() {
            return retry != null && !retried;
        }

        /** Retries the turn once, from the button or the Retry command; false when it cannot. */
        boolean retry() {
            Runnable again = retry;
            if (again == null || retried) {
                return false;
            }
            retried = true;
            Button shown = retryButton;
            if (shown != null) {
                shown.setDisable(true);
            }
            again.run();
            return true;
        }

        @Override
        int chars() {
            return message.length();
        }

        @Override
        String copyText() {
            return message;
        }

        @Override
        Node build(AdeTranscript transcript) {
            Label head = new Label(tr("agent.error.title"));
            head.getStyleClass().add("agent-error-title");
            Label text = new Label(message);
            text.setWrapText(true);
            text.getStyleClass().add("agent-error-text");
            VBox card = UiZoom.spacing(new VBox(head, text), 4);
            card.getStyleClass().addAll("agent-error", "ade-failure");
            if (retry != null) {
                Button button = new Button(tr("agent.error.retry"));
                button.getStyleClass().add("small");
                button.setDisable(retried);
                button.setOnAction(e -> retry());
                retryButton = button;
                card.getChildren().add(button);
            }
            return card;
        }
    }

    /**
     * A permission request: answered here or in any other view, the first answer wins. A request to leave plan mode
     * ({@link AdePlanApproval#isPlanRequest}) shows as the plan card instead ({@link AdePlanCard}). Any other request
     * waits in the decision dock over the composer ({@link AdeDecisionDock}, P3), on its card ({@link #dockCard}); the
     * transcript keeps one line where it was asked ({@link AdeDecisionRecord}): that it waits, then how it was answered.
     */
    static final class Permission extends AdeTranscriptEntry {
        final long id;
        final AcpJson.PermissionRequest request;
        /** Whether it asks to approve a plan. */
        final boolean plan;

        boolean settled;
        /** How the plan was answered, once said ({@link TranscriptEvent.PlanAnswered}); null until then. */
        TranscriptEvent.@Nullable PlanOutcome planOutcome;

        /**
         * When this view learned of the request (its permission clock): a command that answers it before a card is
         * built still waits out the card's grace period from then.
         */
        long seenAt;

        @Nullable
        String optionId;

        /** When it was answered, epoch milliseconds; 0: not known (answered before this view showed the chat). */
        long answeredAt;

        /** The reason a reject was given from the composer (P3), for its line; null for none. */
        @Nullable
        String reason;

        /** Its card in the decision dock, built when the dock first shows it and kept until it is answered. */
        @Nullable
        AgentPermissionCard card;

        Permission(long id, AcpJson.PermissionRequest request) {
            this.id = id;
            this.request = request;
            this.plan = AdePlanApproval.isPlanRequest(request);
        }

        /** How the plan was answered, as far as is known: said, or read from the option chosen. */
        TranscriptEvent.@Nullable PlanOutcome planOutcome() {
            if (planOutcome != null || optionId == null) {
                return planOutcome;
            }
            for (AcpJson.PermissionOption o : request.options()) {
                if (o.optionId().equals(optionId)) {
                    return AdePlanApproval.outcomeOf(o);
                }
            }
            return null;
        }

        /**
         * A plan's card copies the plan (MENU-05), a question card its questions and the answers given; a permission's
         * line has no menu. Text to copy also puts a card on the keyboard's way (Alt+↑ / Alt+↓, T11).
         */
        @Override
        @Nullable
        String copyText() {
            if (request.isQuestion()) {
                return questionText();
            }
            return plan ? AdePlanApproval.planText(request) : null;
        }

        /** What a question request asks, in short: its title, else its first question. */
        private String questionTitle() {
            if (!request.title().isBlank() || request.questions().isEmpty()) {
                return request.title();
            }
            return request.questions().getFirst().question();
        }

        /** The questions, each with its answer once answered. */
        private String questionText() {
            java.util.Map<String, String> answers = com.editora.agent.AcpQuestions.answersOf(optionId);
            StringBuilder sb = new StringBuilder();
            for (com.editora.agent.AcpQuestions.Question q : request.questions()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(q.question());
                String a = answers == null ? null : answers.get(q.question());
                if (a != null) {
                    sb.append(" → ").append(com.editora.agent.AcpQuestions.shown(q, a));
                }
            }
            return sb.toString();
        }

        /**
         * Its card for the decision dock: built the first time the dock shows it (its grace period counts from then)
         * and kept while it waits, so a question's picks survive stepping to another request and back.
         */
        AgentPermissionCard dockCard(AdeTranscript transcript) {
            AgentPermissionCard c = card;
            if (c == null) {
                c = new AgentPermissionCard(
                        request,
                        transcript.permissionClock(),
                        transcript.onOpenLocation(),
                        answer -> transcript.answered(this, answer));
                c.getStyleClass().add("ade-permission");
                c.forDock(transcript.chord(AdeSessions.ALLOW), transcript::rejectedWithReason);
                if (settled) {
                    c.settledElsewhere(optionId);
                }
                card = c;
            }
            return c;
        }

        /** Answered with {@code option} (null: it ended unanswered) at {@code atMillis} (epoch; 0: not known). */
        void settle(@Nullable String option, long atMillis) {
            if (settled) {
                return;
            }
            settled = true;
            optionId = option;
            answeredAt = atMillis;
            AgentPermissionCard c = card;
            if (c != null) {
                c.settledElsewhere(option);
            }
            card = null; // out of the dock: its line says the rest
            showRecord();
        }

        /** The line shows what is known now (a reason given since). */
        void showRecord() {
            if (node instanceof AdeDecisionRecord record) {
                fill(record);
            }
        }

        /** The text of its line now (tests). */
        String recordText() {
            AdeDecisionRecord r = new AdeDecisionRecord();
            fill(r);
            return r.text();
        }

        private void fill(AdeDecisionRecord record) {
            String command = AgentPermissionCard.shortCommandOf(request);
            String what = command != null
                    ? command
                    : request.title().isEmpty() ? tr("agent.permissionBody") : request.title();
            boolean code = command != null;
            String slot = AdeDecisionRecord.SLOT;
            if (!settled) {
                record.show(
                        "!",
                        AdeDecisionRecord.flow(
                                request.isQuestion()
                                        ? tr("ade.dock.record.waitingQuestion", slot)
                                        : tr("ade.dock.record.waiting", slot),
                                request.isQuestion() ? questionTitle() : what,
                                code && !request.isQuestion()),
                        0,
                        true);
                return;
            }
            if (request.isQuestion()) {
                java.util.Map<String, String> answers = com.editora.agent.AcpQuestions.answersOf(optionId);
                if (answers != null) {
                    record.show(
                            "✓",
                            AdeDecisionRecord.plain(tr(
                                    "ade.dock.record.answered",
                                    com.editora.agent.AcpQuestions.summary(request, answers))),
                            answeredAt,
                            false);
                } else if (com.editora.agent.AcpQuestions.DECLINE_OPTION.equals(optionId)) {
                    String said = reason;
                    record.show(
                            "✗",
                            said == null
                                    ? AdeDecisionRecord.plain(tr("ade.dock.record.declined", questionTitle()))
                                    : AdeDecisionRecord.plain(
                                            tr("ade.dock.record.declinedReason", questionTitle(), said)),
                            answeredAt,
                            false);
                } else {
                    record.show(
                            "·", AdeDecisionRecord.plain(tr("ade.dock.record.unanswered", questionTitle())), 0, false);
                }
                return;
            }
            AcpJson.PermissionOption chosen = null;
            for (AcpJson.PermissionOption o : request.options()) {
                if (o.optionId().equals(optionId)) {
                    chosen = o;
                }
            }
            if (chosen == null) {
                if (optionId == null && reason == null) {
                    record.show(
                            "·", AdeDecisionRecord.flow(tr("ade.dock.record.unanswered", slot), what, code), 0, false);
                    return;
                }
                // no one-time reject offered: the request ended unanswered, as a reject
                record.show("✗", rejected(what, code), answeredAt, false);
                return;
            }
            String key;
            if (chosen.optionId().equals(com.editora.agent.PermissionScopes.SESSION_OPTION)) {
                key = "ade.dock.record.allowedSession";
            } else if (chosen.optionId().equals(com.editora.agent.PermissionScopes.ALWAYS_OPTION)) {
                key = "ade.dock.record.allowedAlways";
            } else if (chosen.kind().startsWith("allow")) {
                key = "allow_once".equals(chosen.kind())
                        ? "ade.dock.record.allowedOnce"
                        : "ade.dock.record.allowedStanding"; // the agent's own standing allow
            } else {
                record.show("✗", rejected(what, code), answeredAt, false);
                return;
            }
            record.show("✓", AdeDecisionRecord.flow(tr(key, slot), what, code), answeredAt, false);
        }

        private TextFlow rejected(String what, boolean code) {
            String said = reason;
            return said == null
                    ? AdeDecisionRecord.flow(tr("ade.dock.record.rejected", AdeDecisionRecord.SLOT), what, code)
                    : AdeDecisionRecord.flow(
                            tr("ade.dock.record.rejectedReason", AdeDecisionRecord.SLOT, said), what, code);
        }

        @Override
        int chars() {
            return request.title().length();
        }

        @Override
        boolean live() {
            return !settled;
        }

        @Override
        Node build(AdeTranscript transcript) {
            if (plan) {
                return transcript.turnCards().planCard(id, AdePlanApproval.planText(request), settled, planOutcome());
            }
            AdeDecisionRecord record = new AdeDecisionRecord();
            record.getStyleClass().add("ade-permission-record");
            fill(record);
            return record;
        }
    }

    /**
     * A turn that ended in plan mode, its plan waiting for the user ({@link TranscriptEvent.PlanWait}): shown as the
     * plan card, which holds the plan's actions while it waits and says how it was answered after.
     */
    static final class PlanWait extends AdeTranscriptEntry {
        final long id;
        /** The plan as the agent wrote it: its reply, which is above the card. */
        final String text;

        boolean answered;
        TranscriptEvent.@Nullable PlanOutcome outcome;

        PlanWait(long id, String text) {
            this.id = id;
            this.text = text;
        }

        void answer(TranscriptEvent.PlanOutcome how) {
            answered = true;
            outcome = how;
        }

        @Override
        int chars() {
            return 0; // the text is the reply's, counted there
        }

        @Override
        boolean live() {
            return !answered;
        }

        @Override
        @Nullable
        String copyText() {
            return text.isEmpty() ? null : text;
        }

        @Override
        Node build(AdeTranscript transcript) {
            return transcript.turnCards().planCard(id, "", answered, outcome);
        }
    }

    /**
     * A plan the agent wrote in Markdown ({@link TranscriptEvent.PlanText}): its card, where the plan first came,
     * rewritten in place each time the agent rewrites it; it says so once the agent takes it back. A plan whose
     * approval the agent asks for ({@link TranscriptEvent.PlanText#asked}) has no card: the approval card shows it.
     */
    static final class PlanText extends AdeTranscriptEntry {
        final String planId;
        String text;
        boolean removed;
        boolean asked;

        PlanText(String planId, String text, boolean asked) {
            this.planId = planId;
            this.text = text;
            this.asked = asked;
        }

        void update(String next, boolean nowAsked) {
            text = next;
            asked = nowAsked;
            if (node instanceof AdePlanCard card) {
                card.showText(next);
            }
            if (node != null) {
                shown(node);
            }
        }

        /** Hides {@code built} while the approval card shows this plan. */
        private void shown(Node built) {
            built.setVisible(!asked);
            built.setManaged(!asked);
        }

        void remove() {
            removed = true;
            if (node instanceof AdePlanCard card) {
                card.removed();
            }
        }

        @Override
        int chars() {
            return text.length();
        }

        @Override
        @Nullable
        String copyText() {
            return asked || text.isBlank() ? null : text.strip();
        }

        @Override
        Node build(AdeTranscript transcript) {
            Node card = transcript.turnCards().writtenPlanCard(text, removed);
            shown(card);
            return card;
        }
    }

    /**
     * The files a turn changed ({@link TranscriptEvent.TurnSummary}, then {@link TranscriptEvent.TurnFiles}): kept as
     * data for the turn's footer ({@link Footer}), which shows them as chips with Review and Undo. It is never shown
     * itself (P2): the footer replaced its "N files changed" line and the wrap-up card, which said the same twice.
     */
    static final class Summary extends AdeTranscriptEntry {
        final long id;
        final int fileCount;
        final TranscriptEvent.TurnActions actions;

        @Nullable
        List<TranscriptEvent.FileChange> files;

        Summary(long id, int fileCount, TranscriptEvent.TurnActions actions) {
            this.id = id;
            this.fileCount = fileCount;
            this.actions = actions;
        }

        void files(List<TranscriptEvent.FileChange> changes) {
            files = changes;
        }

        /** Whether its Review and Undo can act: not a closed session's turn read from its log (C12). */
        boolean acts() {
            return actions != AdeChatLogs.LOGGED;
        }

        @Override
        int chars() {
            return 0;
        }

        @Override
        Node build(AdeTranscript transcript) {
            Label hidden = new Label(); // never shown: the footer shows its files
            hidden.setManaged(false);
            return hidden;
        }
    }

    /**
     * A chapter's divider (docs/ade-transcript.md, "Chapters"): a rule with its title and the time it began. The
     * session header's Chapters list jumps to it.
     */
    static final class Chapter extends AdeTranscriptEntry {
        final String title;
        final long at;

        Chapter(String title, long at) {
            this.title = title;
            this.at = at;
        }

        @Override
        int chars() {
            return title.length();
        }

        @Override
        String copyText() {
            return title;
        }

        /** "Tests · 14:02", or the title alone when the time is not known. */
        String label() {
            if (at <= 0) {
                return title;
            }
            String when = ChatMessageBar.timeText(
                    at,
                    System.currentTimeMillis(),
                    java.time.ZoneId.systemDefault(),
                    java.util.Locale.getDefault(java.util.Locale.Category.FORMAT));
            return when.isEmpty() ? title : title + " · " + when;
        }

        @Override
        Node build(AdeTranscript transcript) {
            javafx.scene.control.Separator before = new javafx.scene.control.Separator();
            javafx.scene.control.Separator after = new javafx.scene.control.Separator();
            HBox.setHgrow(after, javafx.scene.layout.Priority.ALWAYS);
            UiZoom.prefWidth(before, 16);
            before.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            Label name = new Label(label());
            name.getStyleClass().add("ade-chapter-title");
            name.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            HBox row = UiZoom.spacing(new HBox(before, name, after), 8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("ade-chapter");
            row.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
            row.setAccessibleText(tr("ade.chapter.accessible", label()));
            return row;
        }
    }

    /**
     * Where the agent compacted its context (H9 of docs/ade-harness-wants.md; docs/ade-transcript.md, "Compacted"): a
     * rule with "Context compacted", how many tokens it held before when known, and when. What comes before it is a
     * summary to the agent now; the session's Decisions go to it once with the next prompt.
     */
    static final class Compacted extends AdeTranscriptEntry {
        final TranscriptEvent.Compacted event;

        Compacted(TranscriptEvent.Compacted event) {
            this.event = event;
        }

        @Override
        int chars() {
            return 0;
        }

        @Override
        String copyText() {
            return label(event);
        }

        /** "Context compacted · 154K tokens before · 14:02": the parts not known are left out. */
        static String label(TranscriptEvent.Compacted c) {
            StringBuilder out = new StringBuilder(tr(c.manual() ? "ade.compacted.manual" : "ade.compacted.auto"));
            if (c.preTokens() > 0) {
                out.append(" · ").append(tr("ade.compacted.tokens", AgentCoordinator.compactCount(c.preTokens())));
            }
            if (c.at() > 0) {
                String when = ChatMessageBar.timeText(
                        c.at(),
                        System.currentTimeMillis(),
                        java.time.ZoneId.systemDefault(),
                        java.util.Locale.getDefault(java.util.Locale.Category.FORMAT));
                if (!when.isEmpty()) {
                    out.append(" · ").append(when);
                }
            }
            return out.toString();
        }

        @Override
        Node build(AdeTranscript transcript) {
            javafx.scene.control.Separator before = new javafx.scene.control.Separator();
            javafx.scene.control.Separator after = new javafx.scene.control.Separator();
            HBox.setHgrow(after, javafx.scene.layout.Priority.ALWAYS);
            UiZoom.prefWidth(before, 16);
            before.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            Label name = new Label(label(event));
            name.getStyleClass().add("ade-compacted-title");
            name.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            com.editora.editor.ControlNames.tip(name, tr("ade.compacted.tip"));
            HBox row = UiZoom.spacing(new HBox(before, name, after), 8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("ade-compacted");
            row.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
            row.setAccessibleText(label(event));
            return row;
        }
    }

    /** A side session the agent proposed ({@link AdeProposalCard}): Start and Dismiss while it is open. */
    static final class ProposalCard extends AdeTranscriptEntry {
        final TranscriptEvent.Proposal proposal;

        /** How it ended while shown here; null: as its chat's record says. */
        AdeProposalCard.@Nullable Outcome ended;

        ProposalCard(TranscriptEvent.Proposal proposal) {
            this.proposal = proposal;
        }

        @Override
        int chars() {
            return proposal.chars();
        }

        @Override
        String copyText() {
            AdeProposalCard.Outcome done = ended;
            return done == null ? AdeProposalCard.line(proposal) : AdeProposalCard.endedLine(proposal, done);
        }

        /** It was started or dismissed: its card folds to its line, in place when built. */
        void settle(AdeProposalCard.Outcome outcome) {
            ended = outcome;
            if (node instanceof VBox card) {
                AdeProposalCard.settle(card, proposal, outcome);
            }
        }

        @Override
        Node build(AdeTranscript transcript) {
            return AdeProposalCard.build(proposal, transcript.proposalActions(), ended);
        }
    }

    /**
     * A run of tool steps between messages, as the Summary view shows it (docs/ade-transcript.md, "How much shows"): one
     * line, "▸ 4 steps", that opens to the steps under it on a click, Enter or Space. In the other views it is not
     * shown at all.
     */
    static final class Steps extends AdeTranscriptEntry {
        /** How many steps it stands for. */
        int count;

        /** Its steps show under it (Summary view only). */
        boolean open;

        /** It was dropped from the start of a long transcript: its steps show as in the other views. */
        boolean dropped;

        @Override
        int chars() {
            return 0;
        }

        String text() {
            return tr(open ? "ade.steps.open" : "ade.steps.folded", count);
        }

        /** Its line follows its count and state, in place when built. */
        void refresh() {
            if (node instanceof Button b) {
                b.setText(text());
                b.setAccessibleText(text());
            }
        }

        @Override
        Node build(AdeTranscript transcript) {
            Button b = new Button(text());
            b.getStyleClass().addAll("ade-steps", "flat");
            b.setAccessibleText(text());
            b.setOnAction(e -> transcript.toggleSteps(this)); // a click, Enter or Space, as a tool row's head
            return b;
        }
    }

    /**
     * A prompt's bubble at the end of the transcript's column (P2): as wide as its text wants, at most {@link
     * #BUBBLE_SHARE} of the column, and as tall as it is at the width it gets, so the flow measures it right.
     */
    static final class BubbleRow extends javafx.scene.layout.Region {
        /** The share of the column a prompt's bubble takes at most. */
        static final double BUBBLE_SHARE = 0.8;

        private final javafx.scene.layout.Region bubble;

        BubbleRow(javafx.scene.layout.Region bubble) {
            this.bubble = bubble;
            getStyleClass().add("ade-bubble-row");
            getChildren().add(bubble);
        }

        /** The bubble: the prompt's card. */
        javafx.scene.layout.Region bubble() {
            return bubble;
        }

        @Override
        public javafx.geometry.Orientation getContentBias() {
            return javafx.geometry.Orientation.HORIZONTAL;
        }

        /** The bubble's width in a row {@code width} wide: what its text wants, at most its share of the row. */
        double bubbleWidth(double width) {
            double inside = Math.max(0, width - snappedLeftInset() - snappedRightInset());
            double share = Math.floor(inside * BUBBLE_SHARE);
            double wanted = Math.min(bubble.prefWidth(-1), share);
            return Math.max(wanted, Math.min(bubble.minWidth(-1), inside));
        }

        @Override
        protected double computePrefWidth(double height) {
            return snappedLeftInset() + bubble.prefWidth(-1) + snappedRightInset();
        }

        @Override
        protected double computeMinWidth(double height) {
            return snappedLeftInset() + snappedRightInset();
        }

        @Override
        protected double computePrefHeight(double width) {
            double w = width < 0 ? bubble.prefWidth(-1) : bubbleWidth(width);
            return snappedTopInset() + bubble.prefHeight(w) + snappedBottomInset();
        }

        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected void layoutChildren() {
            double w = bubbleWidth(getWidth());
            double h = bubble.prefHeight(w);
            double x = getWidth() - snappedRightInset() - w;
            bubble.resizeRelocate(snapPositionX(x), snappedTopInset(), snapSizeX(w), snapSizeY(h));
        }
    }

    private static final javafx.css.PseudoClass FAILED = javafx.css.PseudoClass.getPseudoClass("failed");
    private static final javafx.css.PseudoClass OPEN = javafx.css.PseudoClass.getPseudoClass("open");

    /**
     * A turn's work as one line (P2, docs/ade-transcript.md, "Turns"), under the turn's prompt: once the turn ended,
     * "Worked 41 s · read 3 files · ran {@code mvn test} · edited 1 file", which opens to its tool calls, thoughts and
     * subagents ({@link #members}, each in its place in the transcript) on a click, Enter or Space. While the turn works
     * the line shows only while it is open ("Working · 3 steps"): the transcript's ticker says what it does now. A
     * finished turn's work is folded (D1), unless Settings' "Always expand the agent's work" is on, the user opened
     * it, or a call of it failed: then it stays open, with the failed card open in it, and its line has ✗.
     */
    static final class Work extends AdeTranscriptEntry {
        /** Its steps and thoughts, in order: tool calls, subagent cards, tool lines and thoughts. */
        final List<AdeTranscriptEntry> members = new ArrayList<>();

        /** Its turn still works. */
        boolean running = true;

        /** Its members show. */
        boolean open;

        /** The user opened or folded it: the turn's end and the setting leave it as it is. */
        boolean chosen;

        /** It was dropped from the start of a long transcript: its members show as if it were open. */
        boolean dropped;

        /** How long its turn worked, in milliseconds; -1 while it works or when that is not known. */
        long millis = -1;

        @Override
        int chars() {
            return 0;
        }

        /** What its calls did, counted by kind. */
        AdeWorkSummary.Counts counts() {
            AdeWorkSummary.Counts c = new AdeWorkSummary.Counts();
            for (AdeTranscriptEntry m : members) {
                switch (m) {
                    case Tool t -> c.call(t.state);
                    case Run r -> c.subagent();
                    case Line l -> c.line();
                    default -> {}
                }
            }
            return c;
        }

        /** How many steps it holds: its calls, subagents and tool lines (its thoughts are no steps). */
        int steps() {
            int n = 0;
            for (AdeTranscriptEntry m : members) {
                if (!(m instanceof Thought)) {
                    n++;
                }
            }
            return n;
        }

        /** Whether a call of it failed. */
        boolean failed() {
            for (AdeTranscriptEntry m : members) {
                if (m instanceof Tool t && t.state != null && "failed".equals(t.state.status())) {
                    return true;
                }
            }
            return false;
        }

        /** The first of its calls that failed, or null. */
        @Nullable
        Tool firstFailed() {
            for (AdeTranscriptEntry m : members) {
                if (m instanceof Tool t && t.state != null && "failed".equals(t.state.status())) {
                    return t;
                }
            }
            return null;
        }

        /** Its line's words, in pieces (a command as code). */
        List<AdeWorkSummary.Part> parts() {
            if (running) {
                return List.of(AdeWorkSummary.Part.plain(tr("ade.work.working", tr("ade.work.stepCount", steps()))));
            }
            return AdeWorkSummary.summary(counts(), millis);
        }

        /** Its line, as text. */
        String text() {
            return AdeWorkSummary.text(parts());
        }

        @Override
        String copyText() {
            return text();
        }

        @Override
        Node build(AdeTranscript transcript) {
            PressableBox line = new PressableBox(() -> transcript.toggleWork(this));
            line.getStyleClass().add("ade-work");
            line.setAlignment(Pos.CENTER_LEFT);
            line.setMinWidth(0);
            UiZoom.spacing(line, 6);
            Label chevron = new Label();
            chevron.getStyleClass().addAll("agent-tool-chevron", "ade-work-chevron");
            chevron.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            Label glyph = new Label("✗");
            glyph.getStyleClass().add("ade-work-glyph");
            glyph.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            TextFlow words = new TextFlow();
            words.getStyleClass().add("ade-work-text");
            words.setMinWidth(0);
            javafx.scene.layout.HBox.setHgrow(words, javafx.scene.layout.Priority.SOMETIMES);
            javafx.scene.layout.Region rule = new javafx.scene.layout.Region();
            rule.getStyleClass().add("ade-work-rule");
            rule.setMinWidth(0);
            rule.setPrefWidth(0); // it takes what the words leave, never their room
            javafx.scene.layout.HBox.setHgrow(rule, javafx.scene.layout.Priority.ALWAYS);
            line.getChildren().addAll(chevron, glyph, words, rule);
            fill(line);
            return line;
        }

        /** Its line follows its state, in place when built. */
        void refresh() {
            if (node instanceof PressableBox line) {
                fill(line);
            }
        }

        private void fill(PressableBox line) {
            if (!(line.getChildren().get(0) instanceof Label chevron)
                    || !(line.getChildren().get(1) instanceof Label glyph)
                    || !(line.getChildren().get(2) instanceof TextFlow words)) {
                return;
            }
            chevron.setText(open ? "▾" : "▸");
            boolean failed = !running && failed();
            glyph.setVisible(failed);
            glyph.setManaged(failed);
            line.pseudoClassStateChanged(FAILED, failed);
            line.pseudoClassStateChanged(OPEN, open);
            List<Node> runs = new ArrayList<>();
            List<AdeWorkSummary.Part> parts = parts();
            for (int i = 0; i < parts.size(); i++) {
                AdeWorkSummary.Part p = parts.get(i);
                if (i > 0 && !p.glued()) {
                    Text dot = new Text(" · ");
                    dot.getStyleClass().add("ade-work-words");
                    runs.add(dot);
                }
                Text t = new Text(p.text());
                t.getStyleClass().add(p.code() ? "ade-work-code" : "ade-work-words");
                runs.add(t);
            }
            words.getChildren().setAll(runs);
            String text = text();
            line.setAccessibleText(failed ? tr("ade.work.failedAccessible", text) : text);
            line.setAccessibleHelp(tr(open ? "ade.work.help.open" : "ade.work.help.folded"));
        }
    }

    /**
     * The one footer of a turn (P2, docs/ade-transcript.md, "Turns"): the files it changed as chips ("Foo.java +3 −1";
     * a chip shows that file's change from this turn in the Diff pane), Review and Undo when it changed files, its
     * evidence chip ({@link AdeTurnEvidence}: Checked, Checks failed, Not verified), how long it worked, and Copy, which
     * copies its answer. The latest turn's footer also holds the recap ({@link
     * AdeTurnCards#recapBox()}): what is left of its plan, how a plan was answered, the agent's question and buttons.
     * It replaced the "N files changed" line and the wrap-up card, which said the same twice.
     */
    static final class Footer extends AdeTranscriptEntry {
        /** The turn's number, as its prompt names it (0: not known). */
        final int turn;

        /** The files the turn changed, once said; null for none. */
        @Nullable
        Summary summary;

        /** The turn's replies: Copy copies them, as they read when pressed. */
        final List<Reply> replies;

        /** How long the turn worked, in milliseconds; -1 when not known. */
        long millis;

        /** It is the latest turn's: it holds the recap. */
        boolean latest;

        /** "+N more" was pressed: every chip shows. */
        boolean allFiles;

        /**
         * What the turn shows of its own verification (H6): Checked, Checks failed or Not verified; null for no chip
         * (no change, or documentation only). Worked out once, as the turn ends.
         */
        com.editora.session.TurnEvidence.@Nullable Verdict evidence;

        Footer(int turn, List<Reply> replies, long millis) {
            this.turn = turn;
            this.replies = List.copyOf(replies);
            this.millis = millis;
        }

        @Override
        int chars() {
            return 0;
        }

        /** The latest turn's holds the recap, which is never let go. */
        @Override
        boolean live() {
            return latest;
        }

        /** The turn's answer: its replies' Markdown, a blank line between them; "" for none. */
        String answer() {
            StringBuilder sb = new StringBuilder();
            for (Reply r : replies) {
                String md = r.markdown().strip();
                if (md.isEmpty()) {
                    continue;
                }
                if (!sb.isEmpty()) {
                    sb.append("\n\n");
                }
                sb.append(md);
            }
            return sb.toString();
        }

        /** The files on its chips: the summary's, once counted. */
        List<TranscriptEvent.FileChange> files() {
            Summary s = summary;
            List<TranscriptEvent.FileChange> f = s == null ? null : s.files;
            return f == null ? List.of() : f;
        }

        @Override
        Node build(AdeTranscript transcript) {
            VBox box = UiZoom.spacing(new VBox(), 4);
            box.getStyleClass().add("ade-turn-footer");
            box.setAccessibleRole(AccessibleRole.PARENT);
            box.setAccessibleText(tr("ade.footer.name"));
            fill(box, transcript);
            return box;
        }

        /** It follows its turn's files and whether it holds the recap, in place when built. */
        void refresh(AdeTranscript transcript) {
            if (node instanceof VBox box) {
                fill(box, transcript);
            }
        }

        private void fill(VBox box, AdeTranscript transcript) {
            List<Node> kids = new ArrayList<>(2);
            if (latest) {
                kids.add(transcript.turnCards().recapBox());
            }
            FlowPane row = new FlowPane();
            row.getStyleClass().add("ade-footer-row");
            row.setHgap(UiZoom.px(6));
            row.setVgap(UiZoom.px(4));
            row.setAlignment(Pos.CENTER_LEFT);
            javafx.collections.ObservableList<Node> items = row.getChildren();
            Summary s = summary;
            List<TranscriptEvent.FileChange> files = files();
            if (s != null && files.isEmpty() && s.fileCount > 0) {
                Label count = new Label(tr("agent.summary.files", s.fileCount)); // until each file is counted
                count.getStyleClass().add("ade-footer-meta");
                items.add(count);
            }
            List<TranscriptEvent.FileChange> head = allFiles ? files : ListCap.head(files, AgentTurnSummary.LINKS);
            for (TranscriptEvent.FileChange c : head) {
                items.add(chip(c, transcript));
            }
            int more = files.size() - head.size();
            if (more > 0) {
                Button rest = new Button(tr("agent.summary.moreFiles", more));
                rest.getStyleClass().addAll("small", "flat", "ade-file-chip", "ade-file-chip-more");
                rest.setOnAction(e -> {
                    allFiles = true;
                    refresh(transcript);
                });
                items.add(rest);
            }
            if (s != null && s.acts()) {
                Button review = new Button(tr("agent.summary.review"));
                review.getStyleClass().addAll("small", "ade-footer-action", "ade-footer-review");
                review.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                review.setOnAction(e -> s.actions.review().run());
                Button undo = new Button(tr("agent.summary.undo"));
                undo.getStyleClass().addAll("small", "ade-footer-action", "ade-footer-undo");
                undo.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                undo.setOnAction(e -> s.actions.undo().run());
                com.editora.editor.ControlNames.tip(undo, tr("ade.footer.undo.tip"));
                items.addAll(review, undo);
            }
            com.editora.session.TurnEvidence.Verdict v = evidence;
            if (v != null) {
                items.add(AdeTurnEvidence.chip(v));
            }
            if (millis >= 0) {
                Label took = new Label(AdeWorkSummary.elapsed(millis));
                took.getStyleClass().add("ade-footer-meta");
                took.setAccessibleText(tr("ade.footer.took", took.getText()));
                items.add(took);
            }
            String answer = answer();
            Button copy = ChatMessageBar.action(Icons.copy(), tr("ade.footer.copy"), () -> RowMenus.copy(answer()));
            copy.getStyleClass().addAll("flat", "small", "ade-footer-copy");
            copy.setDisable(answer.isEmpty());
            items.add(copy);
            kids.add(row);
            box.getChildren().setAll(kids);
        }

        /** One changed file as a chip: its name and lines added and removed; pressed, its change from this turn. */
        private Button chip(TranscriptEvent.FileChange c, AdeTranscript transcript) {
            Path file = c.file();
            String name = file.getFileName() == null
                    ? file.toString()
                    : file.getFileName().toString();
            Button chip = new Button(name);
            chip.getStyleClass().addAll("small", "flat", "ade-file-chip");
            HBox counts = UiZoom.spacing(new HBox(), 4);
            counts.setAlignment(Pos.CENTER_LEFT);
            if (c.created()) {
                Label created = new Label(tr("agent.diff.new"));
                created.getStyleClass().add("agent-diff-file-added");
                counts.getChildren().add(created);
            }
            counts.getChildren().addAll(AgentDiffView.counts(c.added(), c.removed()));
            if (!counts.getChildren().isEmpty()) {
                chip.setGraphic(counts);
                chip.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
            }
            chip.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            String spoken = tr("ade.footer.chip.accessible", name, c.added(), c.removed());
            chip.setAccessibleText(spoken);
            Summary s = summary;
            boolean diff = s != null && s.acts();
            chip.setAccessibleHelp(tr(diff ? "ade.footer.chip.help" : "agent.openFileTooltip"));
            com.editora.editor.LazyTooltip.install(
                    chip, () -> file + "\n" + tr(diff ? "ade.footer.chip.help" : "agent.openFileTooltip"));
            chip.setOnAction(e -> transcript.showTurnFile(this, file));
            return chip;
        }
    }
}
