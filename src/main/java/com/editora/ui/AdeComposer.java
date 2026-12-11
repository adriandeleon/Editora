package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.LazyTooltip;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's composer, under the transcript: what the user asks the open chat. Enter sends, Shift+Enter adds a new
 * line, Esc stops the turn that runs (docs/ade-ui-design.md, "Fixed keys"). The line under the field names the chat's
 * agent, and beside Send are its context meter, the Attach button and its effort, model and mode chips
 * ({@link AdeChoiceChip}, docs/ade-sessions.md, "Mode and model").
 *
 * <p>As the IDE's AI Agent panel, and with its code ({@link AgentPromptAssist}): {@code @} attaches a file or a symbol
 * of the chat's folder, {@code /} offers the agent's own commands, a file picked, pasted or dropped is attached, and
 * Up and Down at the ends of the field walk the chat's prompts. While a turn runs, Send queues the prompt for after it
 * (decision 3 of the ADE review of 2026-12-10): each waiting prompt is a row over the field with Send now, Edit and
 * Remove, and Stop stands beside Send. FX thread.
 */
final class AdeComposer extends VBox {

    /** What a queued prompt's row does: the chat's queue ({@link AdeChatActions}) acts on it. */
    interface QueueActions {
        /** Sends {@code prompt} now: the turn that runs is stopped and this prompt goes as it ends. */
        void sendNow(AgentPanel.Outgoing prompt);

        /** Takes {@code prompt} out of the queue and back into the field, to change and send again. */
        void edit(AgentPanel.Outgoing prompt);

        /** Drops {@code prompt}. */
        void remove(AgentPanel.Outgoing prompt);
    }

    /** Share of the context window in use from which the meter warns (ADE review 2026-12-10, U5). */
    static final double CONTEXT_WARN = 0.8;

    /** Share of the context window in use from which the meter is red. */
    static final double CONTEXT_DANGER = 0.95;

    /** Most characters of a queued prompt its row shows. */
    static final int QUEUED_PREVIEW = 80;

    private final TextArea input = new TextArea();
    private final Button action = new Button();
    private final Button stopButton = new Button();
    private final Button attach = new Button();
    private final Label agent = new Label();
    private final FlowPane chips = new FlowPane();
    private final VBox queueRows = new VBox();
    private final HBox meterBox = new HBox();
    private final ProgressBar meter = new ProgressBar(0);
    private final Bar bar = new Bar();
    private final Label meterLabel = new Label();
    /** The plan usage warning over the field ({@link AdePlanUsage#warning}); hidden when there is none. */
    private final Label limitLine = new Label();

    private final AgentPromptAssist assist;
    private final Consumer<AgentPanel.Outgoing> send;
    private final Runnable stop;
    private boolean busy;
    /** What a pick from a chip runs: the window puts the side's chat in it. */
    private BiConsumer<AdeAgentChoices.Kind, String> onPick = (kind, id) -> {};
    /** Where Send puts a prompt while a turn runs: the shown chat's queue. */
    private Consumer<AgentPanel.Outgoing> queue = out -> {};

    private final AdeChoiceChip model = new AdeChoiceChip(AdeAgentChoices.Kind.MODEL, this::picked);
    private final AdeChoiceChip mode = new AdeChoiceChip(AdeAgentChoices.Kind.MODE, this::picked);
    private final AdeChoiceChip effort = new AdeChoiceChip(AdeAgentChoices.Kind.EFFORT, this::picked);

    /** The chat this composer writes to (its id), whose prompts, usage and context it follows; null for none. */
    private @Nullable String followed;

    private @Nullable TranscriptModel followedModel;
    private @Nullable TranscriptView follower;
    /** What was attached to each chat's prompt being written while another chat is shown, by chat id. */
    private final Map<String, List<AgentMention>> attachedDrafts = new HashMap<>();
    /** The session's usage line ("$0.01 · 12k / 128k tokens"), or null before the agent says. */
    private @Nullable String usage;

    private long contextUsed;
    private long contextSize;

    AdeComposer(Consumer<AgentPanel.Outgoing> send, Runnable stop) {
        this.send = send;
        this.stop = stop;
        getStyleClass().add("ade-composer");
        input.getStyleClass().add("ade-composer-input");
        input.setWrapText(true);
        input.setPrefRowCount(3);
        input.setPromptText(tr("ade.composer.prompt"));
        input.setAccessibleText(tr("ade.composer.accessible"));
        assist = new AgentPromptAssist(input, this::refreshChips);
        assist.setPictureSaver(AgentCoordinator::savePicture);
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        com.editora.command.TextInputKeymap.installShared(input); // the keymap's own editing keys, as the IDE panel
        input.focusedProperty().addListener((obs, was, now) -> {
            if (!now) {
                assist.suggestions().hide();
            }
        });
        agent.getStyleClass().add("ade-composer-agent");
        agent.setMinWidth(USE_PREF_SIZE);
        action.getStyleClass().add("ade-composer-send");
        action.setOnAction(e -> submit());
        action.setDefaultButton(false);
        // Send, Stop and the chips stay whole; when the bar is short (a split view side), the agent's name and Attach
        // files give way (U3).
        action.setMinWidth(USE_PREF_SIZE);
        stopButton.setMinWidth(USE_PREF_SIZE);
        for (AdeChoiceChip chip : List.of(effort, model, mode)) {
            chip.setMinWidth(USE_PREF_SIZE);
        }
        stopButton.getStyleClass().add("ade-composer-stop");
        stopButton.setText(tr("ade.composer.stop"));
        ControlNames.tip(stopButton, tr("ade.composer.stop.tooltip"));
        stopButton.setAccessibleText(tr("ade.composer.stop.tooltip"));
        stopButton.setOnAction(e -> stop.run());
        stopButton.managedProperty().bind(stopButton.visibleProperty());
        attach.getStyleClass().addAll("flat", "small", "ade-composer-attach");
        attach.setText(tr("agent.attachFiles"));
        Icons.name(attach, tr("agent.attachFilesTip"));
        attach.setOnAction(
                e -> assist.chooseFiles(getScene() == null ? null : getScene().getWindow()));
        chips.getStyleClass().add("ade-composer-chips");
        chips.setHgap(4);
        chips.setVgap(4);
        chips.managedProperty().bind(chips.visibleProperty());
        chips.setVisible(false);
        queueRows.getStyleClass().add("ade-composer-queue");
        UiZoom.spacing(queueRows, 4);
        queueRows.managedProperty().bind(queueRows.visibleProperty());
        queueRows.setVisible(false);
        meter.getStyleClass().add("ade-context-meter");
        meter.setPrefWidth(UiZoom.px(48));
        meter.setFocusTraversable(false);
        meterLabel.getStyleClass().add("ade-context-label");
        meterBox.getChildren().addAll(meter, meterLabel);
        meterBox.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(meterBox, 4);
        meterBox.getStyleClass().add("ade-context");
        meterBox.managedProperty().bind(meterBox.visibleProperty());
        meterBox.setVisible(false);
        LazyTooltip.install(meterBox, this::meterTip);
        // Files dropped on the composer are attached, as on the IDE's panel.
        addEventHandler(DragEvent.DRAG_OVER, e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        addEventHandler(DragEvent.DRAG_DROPPED, e -> {
            boolean done = e.getDragboard().hasFiles();
            if (done) {
                assist.attachFiles(e.getDragboard().getFiles());
            }
            e.setDropCompleted(done);
            e.consume();
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        UiZoom.spacing(bar, 8);
        bar.getChildren().addAll(agent, spacer, meterBox, attach, effort, model, mode, stopButton, action);
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(input, Priority.NEVER);
        limitLine.getStyleClass().add("ade-composer-limit-warn");
        limitLine.setWrapText(true);
        limitLine.setMaxWidth(Double.MAX_VALUE);
        limitLine.managedProperty().bind(limitLine.visibleProperty());
        limitLine.setVisible(false);
        getChildren().addAll(queueRows, assist.suggestions().view(), chips, limitLine, input, bar);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 8, 12, 10, 12);
        setBusy(false);
    }

    /**
     * The row under the field. Where it is short (a side pane open, a split view side), Attach files first shows its
     * clip alone, named by its tooltip and accessible text, and then the agent's name goes (the chat's row in the
     * sidebar names it too). Neither is cut short to "Claude C…" or "Attach f…" (Windows smoke 2026-12-11, L3, as the
     * M6 smoke's S4). Decided as the row is laid out, so each comes back once there is room.
     */
    private final class Bar extends HBox {
        /** 0: all whole; 1: Attach files is its clip alone; 2: the agent's name is hidden too. */
        private int step;

        /** Attach files' width with its words, measured while they show. */
        private double wholeAttach;

        /** Attach files' width as its clip alone, measured once it is (0: not yet). */
        private double clipAttach;

        /** The narrowest step: no agent's name, Attach files as its clip, the chips and Send whole. */
        @Override
        protected double computeMinWidth(double height) {
            double min = needed();
            if (agent.isManaged()) {
                min -= agent.prefWidth(-1) + snapSpaceX(getSpacing());
            }
            double attachNow = attach.prefWidth(-1);
            return min - attachNow + Math.min(attachNow, clipAttach > 0 ? clipAttach : attach.minWidth(-1));
        }

        @Override
        protected void layoutChildren() {
            double width = getWidth();
            int was = step;
            if (width > 0) {
                if (step == 0) {
                    wholeAttach = attach.prefWidth(-1);
                }
                while (step < 2 && needed() > width + 0.5) {
                    step(step + 1);
                }
                while (step > 0 && neededOneStepBack() <= width + 0.5) {
                    step(step - 1);
                }
            }
            super.layoutChildren();
            if (step != was) {
                // A child changed inside this pass, which leaves the sizes this row and the composer keep stale.
                requestLayout();
                requestParentLayout();
            }
        }

        /** The row's width as it is: its managed children whole, the gaps between them and its insets. */
        private double needed() {
            double sum = snappedLeftInset() + snappedRightInset();
            int shown = 0;
            for (javafx.scene.Node n : getChildren()) {
                if (n.isManaged()) {
                    sum += n.prefWidth(-1);
                    shown++;
                }
            }
            return sum + snapSpaceX(getSpacing()) * Math.max(0, shown - 1);
        }

        /** The row's width one step back: Attach files with its words, or the agent's name shown again. */
        private double neededOneStepBack() {
            return step == 1
                    ? needed() - attach.prefWidth(-1) + wholeAttach
                    : needed() + agent.prefWidth(-1) + snapSpaceX(getSpacing());
        }

        private void step(int to) {
            step = to;
            String words = tr("agent.attachFiles");
            attach.setText(to == 0 ? words : words.substring(0, words.offsetByCodePoints(0, 1)));
            if (to > 0) {
                clipAttach = attach.prefWidth(-1);
            }
            agent.setVisible(to < 2);
            agent.setManaged(to < 2);
        }
    }

    /** Sets what a pick from the model, mode or effort chip runs. */
    void setOnPick(BiConsumer<AdeAgentChoices.Kind, String> pick) {
        this.onPick = pick;
    }

    private void picked(AdeAgentChoices.Kind kind, String id) {
        onPick.accept(kind, id);
    }

    /** Shows the chat's model and mode in the chips; null hides one. */
    void setChoices(AdeAgentChoices.@Nullable State modelState, AdeAgentChoices.@Nullable State modeState) {
        model.show(modelState);
        mode.show(modeState);
    }

    /** Shows the chat's effort or reasoning level; null hides the chip (the agent offers none). */
    void setEffort(AdeAgentChoices.@Nullable State effortState) {
        effort.show(effortState);
    }

    /** The mode chip (tests). */
    AdeChoiceChip modeChip() {
        return mode;
    }

    /** The model chip (tests). */
    AdeChoiceChip modelChip() {
        return model;
    }

    /** The Stop button (tests). */
    Button stopButton() {
        return stopButton;
    }

    /** The effort chip (tests). */
    AdeChoiceChip effortChip() {
        return effort;
    }

    /** A turn runs ({@code true}: Stop shows beside Send, and Send queues) or not. */
    void setBusy(boolean on) {
        busy = on;
        action.setText(tr("ade.composer.send"));
        String tip = CommandTips.withKey(tr(on ? "ade.composer.queue.tooltip" : "ade.composer.send.tooltip"), "enter");
        ControlNames.tip(action, tip);
        action.setAccessibleText(tip);
        stopButton.setVisible(on);
        if (!on) {
            setStopping(false); // the turn ended: whatever Stop waited for is over
        }
    }

    /**
     * Shows that a Stop waits for the agent to start ({@code true}): Stop reads "Stopping…" and is disabled until the
     * turn ends. A turn that ends, or a chat shown without one waiting, shows Stop as usual.
     */
    void setStopping(boolean on) {
        stopButton.setDisable(on);
        stopButton.setText(tr(on ? "ade.composer.stopping" : "ade.composer.stop"));
        stopButton.setAccessibleText(tr(on ? "ade.session.stoppingOnceStarted" : "ade.composer.stop.tooltip"));
    }

    /** Whether a turn runs, as the composer shows it. */
    boolean busy() {
        return busy;
    }

    /** Names the agent the chat talks to. */
    void setAgent(String name) {
        agent.setText(name);
    }

    /** What the agent's label says: its name, or that it is resuming (tests). */
    String agentText() {
        return agent.getText();
    }

    /** The text being written. */
    String text() {
        return input.getText();
    }

    /** Puts {@code text} back in the field (a prompt that could not be sent). */
    void setText(String text) {
        input.setText(text);
        input.positionCaret(text.length());
    }

    /** Puts a prompt that was not sent back in the field, in place of its text, with what it attached. */
    void giveBack(AgentPanel.Outgoing prompt) {
        setText(prompt.text());
        assist.addMentions(prompt.mentions());
    }

    /** Takes a queued prompt back to change it (Edit): its text after what is written, what it attached added. */
    void takeBack(AgentPanel.Outgoing prompt) {
        draft(prompt.text());
        assist.addMentions(prompt.mentions());
    }

    /**
     * Puts a drafted prompt in the field for the user to read and send (Fix checks): after what is written already,
     * never in its place, and never sent from here.
     */
    void draft(String text) {
        String now = input.getText() == null ? "" : input.getText().strip();
        setText(now.isEmpty() ? text : now + "\n\n" + text);
    }

    void focusInput() {
        input.requestFocus();
    }

    /**
     * Sends what is written with what is attached, unless both are empty; the field and the chips empty. While a turn
     * runs the prompt goes to the chat's queue instead.
     */
    void submit() {
        String text = input.getText() == null ? "" : input.getText().strip();
        List<AgentMention> attached = assist.mentions();
        if (text.isEmpty() && attached.isEmpty()) {
            return;
        }
        AgentPanel.Outgoing out = new AgentPanel.Outgoing(text, attached, false);
        input.clear();
        assist.clearMentions(); // Up finds it once the chat's transcript shows it sent (followEvent)
        if (busy) {
            queue.accept(out);
        } else {
            send.accept(out);
        }
    }

    private void onKey(KeyEvent e) {
        if (assist.handleKey(e)) {
            return; // a pasted file, the @ or / list, Backspace on an attachment
        }
        if (e.getCode() == KeyCode.ENTER) {
            if (e.isShiftDown()) {
                input.insertText(input.getCaretPosition(), "\n");
            } else if (!e.isControlDown() && !e.isAltDown() && !e.isMetaDown()) {
                submit();
            } else {
                return;
            }
            e.consume();
        } else if (e.getCode() == KeyCode.ESCAPE && busy) {
            stop.run();
            e.consume();
        } else {
            assist.handleHistoryKey(e);
        }
    }

    // --- @, /, attachments ---------------------------------------------------------------------------------------

    /** Sets what the {@code @} list offers for a query (answered on the FX thread, maybe later). */
    void setMentionSource(BiConsumer<String, Consumer<List<AgentMention>>> source) {
        assist.setMentionSource(source);
    }

    /** Sets what the {@code /} list offers: the agent's own commands. */
    void setSlashSource(Supplier<List<AgentPanel.SlashCommand>> source) {
        assist.setSlashSource(source);
    }

    /** Attaches {@code mention} to the prompt being written. */
    void addMention(AgentMention mention) {
        assist.addMention(mention);
    }

    /** What is attached to the prompt being written. */
    List<AgentMention> mentions() {
        return assist.mentions();
    }

    /** The {@code @} and {@code /} list (tests). */
    AgentSuggestions suggestions() {
        return assist.suggestions();
    }

    /** The prompts Up walks, oldest first (tests). */
    List<String> history() {
        return assist.history();
    }

    /** The assist that reads the clipboard and the keys (tests). */
    AgentPromptAssist assist() {
        return assist;
    }

    private void refreshChips() {
        chips.getChildren().setAll(AgentPromptAssist.mentionChips(assist.mentions(), assist::removeMention));
        chips.setVisible(!chips.getChildren().isEmpty());
    }

    // --- the queue -----------------------------------------------------------------------------------------------

    /** Sets where Send puts a prompt while a turn runs. */
    void setOnQueue(Consumer<AgentPanel.Outgoing> onQueue) {
        this.queue = onQueue;
    }

    /** Shows {@code waiting}, the chat's queued prompts in the order they go, each a row with its buttons. */
    void showQueue(List<AgentPanel.Outgoing> waiting, QueueActions actions) {
        List<HBox> rows = new ArrayList<>();
        int n = 0;
        for (AgentPanel.Outgoing prompt : waiting) {
            rows.add(queueRow(prompt, ++n, actions));
        }
        queueRows.getChildren().setAll(rows);
        queueRows.setVisible(!rows.isEmpty());
    }

    /** The queued prompts' rows (tests). */
    List<HBox> queueRows() {
        return queueRows.getChildren().stream()
                .filter(HBox.class::isInstance)
                .map(HBox.class::cast)
                .toList();
    }

    private HBox queueRow(AgentPanel.Outgoing prompt, int place, QueueActions actions) {
        String flat = prompt.text().strip().replaceAll("\\s+", " ");
        String shown = flat.length() > QUEUED_PREVIEW ? flat.substring(0, QUEUED_PREVIEW) + "…" : flat;
        if (!prompt.mentions().isEmpty()) {
            shown = shown.isEmpty()
                    ? tr("ade.queue.attachedOnly", prompt.mentions().size())
                    : tr("ade.queue.withAttached", shown, prompt.mentions().size());
        }
        Label text = new Label(tr("ade.queue.row", place, shown));
        text.getStyleClass().add("ade-queue-text");
        text.setMinWidth(0);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        LazyTooltip.install(text, prompt::text);
        Button now = queueButton("ade.queue.sendNow", "ade.queue.sendNow.tip", flat, () -> actions.sendNow(prompt));
        Button edit = queueButton("ade.queue.edit", "ade.queue.edit.tip", flat, () -> actions.edit(prompt));
        Button remove = queueButton("ade.queue.remove", "ade.queue.remove.tip", flat, () -> actions.remove(prompt));
        HBox row = UiZoom.spacing(new HBox(text, now, edit, remove), 4);
        row.getStyleClass().add("ade-queue-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setAccessibleText(tr("ade.queue.accessible", place, flat));
        return row;
    }

    private static Button queueButton(String label, String tip, String prompt, Runnable run) {
        Button b = new Button(tr(label));
        b.getStyleClass().addAll("flat", "small", "ade-queue-button");
        ControlNames.tip(b, tr(tip));
        b.setAccessibleText(tr(label) + ": " + prompt);
        b.setOnAction(e -> run.run());
        return b;
    }

    // --- the chat followed: its prompts, usage and context -------------------------------------------------------

    /**
     * Writes to chat {@code id} from now on: Up and Down walk its prompts, the meter shows its context and usage, and
     * what was attached for it while another chat was shown comes back (what is attached now stays with the chat it
     * was attached for). Reads the chat's transcript as it is and follows it.
     */
    void follow(String id, TranscriptModel transcript) {
        if (id.equals(followed) && transcript == followedModel) {
            return;
        }
        unfollow();
        followed = id;
        followedModel = transcript;
        List<AgentMention> kept = attachedDrafts.remove(id);
        if (kept != null) {
            assist.addMentions(kept);
        }
        TranscriptView view = this::followEvent;
        follower = view;
        transcript.attach(view); // its prompts and its latest usage and context first
    }

    /** Stops following the chat: what is attached waits for it, the meter and the history go. */
    void unfollow() {
        String was = followed;
        if (was != null && !assist.mentions().isEmpty()) {
            attachedDrafts.put(was, assist.mentions());
        }
        assist.clearMentions();
        TranscriptModel model = followedModel;
        TranscriptView view = follower;
        if (model != null && view != null) {
            model.detach(view);
        }
        followed = null;
        followedModel = null;
        follower = null;
        assist.clearHistory();
        clearUsage();
        queueRows.getChildren().clear();
        queueRows.setVisible(false);
    }

    /** The chat followed, or null (tests). */
    @Nullable
    String followed() {
        return followed;
    }

    private void followEvent(TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.UserPrompt p -> assist.remember(p.text().strip());
            case TranscriptEvent.Usage u -> {
                usage = u.text();
                refreshMeter();
            }
            case TranscriptEvent.ContextUse c -> {
                contextUsed = c.used();
                contextSize = c.size();
                refreshMeter();
            }
            case TranscriptEvent.Cleared _ -> {
                assist.clearHistory();
                clearUsage();
            }
            default -> {}
        }
    }

    private void clearUsage() {
        usage = null;
        contextUsed = 0;
        contextSize = 0;
        refreshMeter();
    }

    /**
     * Says {@code text} over the field, marked ⚠ so it does not rest on colour (ACC-05): the Claude plan is near or at
     * a limit ({@link AdePlanUsage}); {@code refused} makes it red. Null hides it.
     */
    void setLimitWarning(@Nullable String text, boolean refused) {
        limitLine.getStyleClass().remove("ade-composer-limit-danger");
        if (refused) {
            limitLine.getStyleClass().add("ade-composer-limit-danger");
        }
        limitLine.setText(text == null ? "" : "⚠ " + text);
        limitLine.setVisible(text != null);
    }

    /** The plan usage warning as shown, or "" (tests). */
    String limitWarning() {
        return limitLine.isVisible() ? limitLine.getText() : "";
    }

    /** The meter's text and tip as shown (tests): what the label says, then the tooltip. */
    String meterText() {
        return meterBox.isVisible() ? meterLabel.getText() + " | " + meterTip() : "";
    }

    /** Whether the meter warns (the context is {@link #CONTEXT_WARN} full or more). Tests. */
    boolean meterWarns() {
        return meter.getStyleClass().contains("context-warn")
                || meter.getStyleClass().contains("context-danger");
    }

    private void refreshMeter() {
        meter.getStyleClass().removeAll("context-warn", "context-danger");
        boolean sized = contextSize > 0;
        String used = usage;
        meterBox.setVisible(sized || used != null);
        if (!meterBox.isVisible()) {
            return;
        }
        meter.setVisible(sized);
        meter.setManaged(sized);
        if (sized) {
            double fill = Math.min(1, (double) contextUsed / contextSize);
            meter.setProgress(fill);
            meterLabel.setText(tr("ade.context.percent", Math.round(100 * fill)));
            if (fill >= CONTEXT_DANGER) {
                meter.getStyleClass().add("context-danger");
            } else if (fill >= CONTEXT_WARN) {
                meter.getStyleClass().add("context-warn");
            }
        } else {
            meterLabel.setText(used == null ? "" : used);
        }
        String tip = meterTip();
        meterBox.setAccessibleText(tip);
        meterLabel.setAccessibleText(tip);
    }

    private String meterTip() {
        StringBuilder tip = new StringBuilder();
        if (contextSize > 0) {
            double fill = Math.min(1, (double) contextUsed / contextSize);
            tip.append(tr(
                    "agent.contextMeter",
                    AgentCoordinator.compactCount(contextUsed),
                    AgentCoordinator.compactCount(contextSize),
                    Math.round(100 * fill)));
            if (fill >= CONTEXT_WARN) {
                tip.append(' ').append(tr("ade.context.warn"));
            }
        }
        String used = usage;
        if (used != null) {
            if (!tip.isEmpty()) {
                tip.append('\n');
            }
            tip.append(tr("ade.context.usage", used));
        }
        return tip.toString();
    }
}
