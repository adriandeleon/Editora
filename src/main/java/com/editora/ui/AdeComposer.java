package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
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
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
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
 * line, Esc stops the turn that runs (docs/ade-ui-design.md, "Fixed keys"; the field's tooltip says so).
 *
 * <p>One rounded card (P4 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-ui-design.md, "Composer"): what is
 * attached as chips, the field, then a bar of chips inside the card: the add button (+: Attach files…, Attach image…,
 * Mention a file), where the session runs before its first prompt ({@link AdePlaceChip}), its agent, and its model,
 * mode and effort ({@link AdeChoiceChip}, docs/ade-sessions.md, "Mode and model"); on the right the context ring and
 * one round button. That button is Send while no turn runs, Stop while one runs and the field is empty, and Queue (or
 * Send into the turn, G4) when text is typed during a turn ({@link Action}).
 *
 * <p>As the IDE's AI Agent panel, and with its code ({@link AgentPromptAssist}): {@code @} attaches a file or a symbol
 * of the chat's folder, {@code /} offers Editora's own rows and then the agent's commands, a file picked, pasted or
 * dropped is attached, and Up and Down at the ends of the field walk the chat's prompts. While a turn runs, Send queues
 * the prompt for after it (decision 3 of the ADE review of 2026-12-10): each waiting prompt is a row over the card with
 * Send now, Edit and Remove; Stop pauses the queue (decision 1 of the UI/UX review of 2026-12-11). The field grows with
 * its text up to {@link #MAX_COLUMN_SHARE} of its column.
 *
 * <p>Over the card sits the shown chat's decision dock ({@link #setDock}, P3): while a permission, a question or a plan
 * waits there, the dock and the card are drawn as one, the placeholder says what Enter does, Enter in an empty field
 * answers with the dock's main answer (a permission: Allow once), and text sent rejects the request with that text as
 * the reason ({@link AdeDecisionDock#rejectWithReason}). FX thread.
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

        /** Sends {@code prompt} into the turn that runs, which goes on with it (G4). */
        default void sendDuringTurn(AgentPanel.Outgoing prompt) {}

        /**
         * Whether the chat's agent takes a prompt during a turn (the Claude Code CLI): its rows offer Send during turn
         * while one runs. Another agent's rows say, on Send now, that it takes a prompt only between turns.
         */
        default boolean steers() {
            return false;
        }
    }

    /**
     * What the card's one round button does now (P4): {@code SEND} while no turn runs (arrow up); {@code STOP} while
     * one runs and nothing is written or attached (a square); {@code QUEUE} while one runs and something is (an arrow
     * with a small stack): Send then queues the prompt, or sends it into the turn where the setting says so (G4).
     */
    enum Action {
        SEND,
        STOP,
        QUEUE
    }

    /** Share of the context window in use from which the meter warns (ADE review 2026-12-10, U5). */
    static final double CONTEXT_WARN = 0.8;

    /** Share of the context window in use from which the meter is red. */
    static final double CONTEXT_DANGER = 0.95;

    /** Most characters of a queued prompt its row shows. */
    static final int QUEUED_PREVIEW = 80;

    /** The rows the field shows when it holds little: it grows from here with its text (C17). */
    static final int MIN_ROWS = 3;

    /** The share of its column the field grows to, at most, before its text scrolls (C17). */
    static final double MAX_COLUMN_SHARE = 0.4;

    /** The most rows the field grows to while its column's height is not known yet. */
    static final int MAX_ROWS_UNSIZED = 12;

    /** The image files Attach image… offers. */
    static final List<String> IMAGE_PATTERNS =
            List.of("*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp", "*.bmp", "*.PNG", "*.JPG", "*.JPEG");

    private final TextArea input = new TextArea();
    /** The decision dock's slot and the card, drawn as one while something waits in the dock (P3). */
    private final VBox inputStack = new VBox();
    /** The card: what is attached, the field and the bar of chips, on the paper with a hairline ring (P4). */
    private final VBox card = new VBox();
    /** The shown chat's decision dock, over the card; null for none. */
    private @Nullable AdeDecisionDock dock;

    private static final javafx.css.PseudoClass DOCKED = javafx.css.PseudoClass.getPseudoClass("docked");
    /** On the card while its field has the focus: the card draws the focus ring, not the borderless field. */
    private static final javafx.css.PseudoClass FIELD_FOCUS = javafx.css.PseudoClass.getPseudoClass("field-focus");

    /** The one round button: Send, Stop or Queue ({@link Action}). */
    private final Button action = new Button();

    private Action shownAction = Action.SEND;
    /** A Stop waits for the agent to start ({@link #setStopping}): Stop is disabled and says so. */
    private boolean stopping;

    private final Node sendGlyph = glyph("M8 12.8V3.6M4.2 7.4L8 3.6l3.8 3.8", "ade-glyph-send");
    private final Node stopGlyph = glyph("M5 5h6v6H5z", "ade-glyph-stop");
    private final Node queueGlyph =
            glyph("M6.4 12.4V3.6M3.2 6.8L6.4 3.6l3.2 3.2M10.4 9.6h3.6M10.4 11.6h3.6M10.4 13.6h3.6", "ade-glyph-queue");
    /** The add button (+): its menu attaches files or an image, or starts a mention. */
    private final Button add = new Button();

    private final ContextMenu addMenu = new ContextMenu();
    private final Label agent = new Label();
    private final FlowPane chips = new FlowPane();

    /** The pictures attached, as tiles above the chips (a thumbnail with a ×), as Claude Code shows them. */
    private final FlowPane tiles = new FlowPane();

    private final VBox queueRows = new VBox();
    /** The context ring (U5, P4): the share of the context in use, its words in the tooltip; the ADE's one ring (P12). */
    private final AdeUsageRing ring = AdeUsageRing.context();
    /** What fills the context, over the ring: a click on the ring or {@code ade.contextUsage} opens it. */
    private final AdeContextPopover contextPopover = new AdeContextPopover();

    private final Bar bar = new Bar();
    /** What the ring stands for in short: the share in use ("40%"), or the usage line without a context size. */
    private String ringText = "";
    /** The plan usage warning over the card ({@link AdePlanUsage#warning}); hidden when there is none. */
    private final Label limitLine = new Label();

    /** "Queue paused" over the queued prompts' rows, while Stop or a failed turn holds them (C14). */
    private final Label queuePaused = new Label();

    private final AgentPromptAssist assist;
    private final Consumer<AgentPanel.Outgoing> send;
    private final Runnable stop;
    private boolean busy;
    /** What a pick from a chip runs: the window puts the side's chat in it. */
    private BiConsumer<AdeAgentChoices.Kind, String> onPick = (kind, id) -> {};
    /** Where Send puts a prompt while a turn runs: the shown chat's queue. */
    private Consumer<AgentPanel.Outgoing> queue = out -> {};

    /** What runs once a prompt was sent (not queued): the shown chat's paused queue goes on. */
    private Runnable afterSend = () -> {};

    /** The plan usage warning as told ({@link #setLimitWarning}), shown only when {@link #planLimited}. */
    private @Nullable String limitText;

    private boolean limitRefused;

    /** Whether the chat followed bills the Claude plan, so its plan's limits concern it (C16). */
    private boolean planLimited;

    /** Stop's tooltip and accessible text: it says the queue pauses while prompts wait. */
    private String stopTip = tr("ade.composer.stop.tooltip");

    /** The height of the field's text, and of its column, when its rows were last fitted to them (C17). */
    private double fittedText = -1;

    private double fittedColumn = -1;
    /** The font a line was measured in, and its height. */
    private @Nullable Font lineFont;

    private double lineHeight;
    /** The group of the field's paragraphs, once found ({@link #layoutChildren}). */
    private @Nullable Node paragraphs;

    /** Hears the column's height, while the composer is in one. */
    private final javafx.beans.value.ChangeListener<Bounds> columnSize = (obs, was, now) -> {
        fitRows();
        AdeDecisionDock d = dock;
        if (d != null) {
            d.fitTo(now.getHeight());
        }
    };

    private final AdeChoiceChip model = new AdeChoiceChip(AdeAgentChoices.Kind.MODEL, this::picked);
    private final AdeChoiceChip mode = new AdeChoiceChip(AdeAgentChoices.Kind.MODE, this::picked);
    private final AdeChoiceChip effort = new AdeChoiceChip(AdeAgentChoices.Kind.EFFORT, this::picked);
    /** Where the session runs, before its first prompt only (G18): a pick runs {@link #onPlace}. */
    private final AdePlaceChip place = new AdePlaceChip(c -> this.onPlace.accept(c));
    /** What a pick from the place chip runs: the window keeps it for the side's chat. */
    private Consumer<AdePlaceChip.Choice> onPlace = c -> {};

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
    /** The parts the context came to when the agent last said (the Claude Code CLI, at each turn's end); or none. */
    private List<AcpJson.ContextPart> contextParts = List.of();
    /** What {@link #contextParts} add up to: the context's size when they were reported. */
    private long partsUsed;

    AdeComposer(Consumer<AgentPanel.Outgoing> send, Runnable stop) {
        this.send = send;
        this.stop = stop;
        getStyleClass().add("ade-composer");
        input.getStyleClass().add("ade-composer-input");
        input.setWrapText(true);
        input.setPrefRowCount(MIN_ROWS);
        // The field grows with its text up to a share of its column (C17): see layoutChildren and fitRows.
        parentProperty().addListener((obs, was, now) -> {
            if (was != null) {
                was.layoutBoundsProperty().removeListener(columnSize);
            }
            if (now != null) {
                now.layoutBoundsProperty().addListener(columnSize);
            }
        });
        input.setPromptText(tr("ade.composer.prompt"));
        input.setAccessibleText(tr("ade.composer.accessible"));
        // The keys moved out of the placeholder (P4): Enter, Shift+Enter, @ and / are fixed keys, not keymap chords.
        ControlNames.tip(input, tr("ade.composer.input.tooltip"));
        input.setAccessibleHelp(tr("ade.composer.input.tooltip"));
        assist = new AgentPromptAssist(input, this::refreshChips);
        assist.setPictureSaver(AgentCoordinator::savePicture);
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        com.editora.command.TextInputKeymap.installShared(input); // the keymap's own editing keys, as the IDE panel
        input.focusedProperty().addListener((obs, was, now) -> {
            card.pseudoClassStateChanged(FIELD_FOCUS, now);
            if (!now) {
                assist.suggestions().hide();
            }
        });
        // Stop or Queue follows whether something is written: only when that flips, never per key (no relayout).
        input.textProperty().addListener((obs, was, now) -> refreshAction());
        agent.getStyleClass().add("ade-composer-agent");
        agent.setMinWidth(USE_PREF_SIZE);
        agent.managedProperty().bind(agent.visibleProperty());
        agent.setVisible(false);
        action.getStyleClass().addAll("ade-composer-send", "ade-composer-action");
        action.setContentDisplay(ContentDisplay.GRAPHIC_ONLY); // its words are its name and tooltip (TBAR-01)
        action.setOnAction(e -> pressAction());
        action.setDefaultButton(false);
        add.getStyleClass().addAll("flat", "ade-composer-add");
        add.setGraphic(Icons.plus());
        add.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        Icons.name(add, tr("ade.composer.add"));
        add.setOnAction(e -> {
            if (addMenu.isShowing()) {
                addMenu.hide();
            } else {
                addMenu.show(add, Side.TOP, 0, 0); // over the card at the window's foot, as the chips' menus
            }
        });
        MenuItem files = new MenuItem(tr("ade.composer.attach"), Icons.attach());
        files.setOnAction(e -> assist.chooseFiles(owner()));
        MenuItem image = new MenuItem(tr("ade.composer.attachImage"), Icons.image());
        image.setOnAction(e -> chooseImages());
        MenuItem mention = new MenuItem(tr("ade.composer.mention"), Icons.fileSheet());
        mention.setOnAction(e -> startMention());
        addMenu.getItems().setAll(files, image, mention);
        addMenu.getStyleClass().add("ade-composer-add-menu");
        chips.getStyleClass().add("ade-composer-chips");
        chips.setHgap(4);
        chips.setVgap(4);
        chips.managedProperty().bind(chips.visibleProperty());
        chips.setVisible(false);
        tiles.getStyleClass().add("agent-image-tiles");
        tiles.setHgap(UiZoom.px(6));
        tiles.setVgap(UiZoom.px(6));
        tiles.managedProperty().bind(tiles.visibleProperty());
        tiles.setVisible(false);
        queueRows.getStyleClass().add("ade-composer-queue");
        queuePaused.getStyleClass().add("ade-queue-paused");
        queuePaused.setText(tr("ade.queue.paused"));
        queuePaused.setWrapText(true);
        UiZoom.spacing(queueRows, 4);
        queueRows.managedProperty().bind(queueRows.visibleProperty());
        queueRows.setVisible(false);
        // Files dropped on the composer are attached, as on the IDE's panel.
        addEventHandler(DragEvent.DRAG_OVER, e -> {
            if (AgentPromptAssist.dropsAttachments(e.getDragboard())) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        addEventHandler(DragEvent.DRAG_DROPPED, e -> {
            e.setDropCompleted(assist.dropAttachments(e.getDragboard()));
            e.consume();
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        UiZoom.spacing(bar, 4);
        bar.getStyleClass().add("ade-composer-bar");
        bar.getChildren().addAll(add, place, agent, model, mode, effort, spacer, ring, action);
        ring.setCursor(javafx.scene.Cursor.HAND);
        ring.setOnMouseClicked(e -> {
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                if (!contextPopover.justClosed()) { // the press that closed it by auto-hide does not reopen it
                    toggleContext();
                }
                e.consume();
            }
        });
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(input, Priority.NEVER);
        limitLine.getStyleClass().add("ade-composer-limit-warn");
        limitLine.setWrapText(true);
        limitLine.setMaxWidth(Double.MAX_VALUE);
        limitLine.managedProperty().bind(limitLine.visibleProperty());
        limitLine.setVisible(false);
        card.getStyleClass().add("ade-composer-card");
        card.getChildren().addAll(tiles, chips, input, bar);
        UiZoom.spacing(card, 4);
        inputStack.getStyleClass().add("ade-composer-stack");
        inputStack.getChildren().add(card);
        getChildren().addAll(queueRows, assist.suggestions().view(), limitLine, inputStack);
        UiZoom.spacing(this, 4);
        UiZoom.padding(this, 4, 16, 12, 16);
        setBusy(false);
    }

    /** A kit line glyph for the round button, with {@code style} on its path so the sheet can fill it. */
    private static Node glyph(String path, String style) {
        Node g = Icons.line(path);
        g.getStyleClass().add(style);
        return g;
    }

    private @Nullable Window owner() {
        return getScene() == null ? null : getScene().getWindow();
    }

    /** Attach image…: a chooser over the window, images only, several at once; each is attached. */
    private void chooseImages() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(tr("ade.composer.attachImage.title"));
        chooser.getExtensionFilters()
                .add(new FileChooser.ExtensionFilter(tr("ade.composer.attachImage.filter"), IMAGE_PATTERNS));
        List<java.io.File> picked = chooser.showOpenMultipleDialog(owner());
        if (picked != null) {
            assist.attachFiles(picked);
        }
    }

    /**
     * Mention a file: types {@code @} at the caret (after a space when a word ends there) and puts the focus in the
     * field, so the {@code @} list opens as it does when {@code @} is typed.
     */
    void startMention() {
        String text = input.getText() == null ? "" : input.getText();
        int caret = Math.clamp(input.getCaretPosition(), 0, text.length());
        boolean apart = caret > 0 && !Character.isWhitespace(text.charAt(caret - 1));
        input.requestFocus();
        input.insertText(caret, apart ? " @" : "@");
    }

    /** The add button's menu (tests). */
    ContextMenu addMenu() {
        return addMenu;
    }

    /** The add button (tests). */
    Button addButton() {
        return add;
    }

    /** The card that holds the field and the bar (tests). */
    VBox card() {
        return card;
    }

    /** The bar of chips inside the card (tests). */
    HBox bar() {
        return bar;
    }

    /**
     * The bar of chips inside the card. Where it is short (a side pane open, a split view side), the agent's chip goes
     * (the chat's row in the sidebar names it too) rather than any chip being cut short to "Claude C…" (Windows smoke
     * 2026-12-11, L3, as the M6 smoke's S4). Decided as the row is laid out, so it comes back once there is room. The
     * row is laid out again only when its children change size: the round button keeps one size in its three states.
     */
    private final class Bar extends HBox {
        /** Whether the agent's chip is hidden for want of room. */
        private boolean squeezed;

        /** The narrowest the row goes: without the agent's chip, every other chip and the button whole. */
        @Override
        protected double computeMinWidth(double height) {
            double min = needed();
            if (agent.isManaged()) {
                min -= agent.prefWidth(-1) + snapSpaceX(getSpacing());
            }
            return min;
        }

        @Override
        protected void layoutChildren() {
            double width = getWidth();
            boolean was = squeezed;
            if (width > 0 && !agent.getText().isEmpty()) {
                if (!squeezed && needed() > width + 0.5) {
                    squeeze(true);
                } else if (squeezed && needed() + agent.prefWidth(-1) + snapSpaceX(getSpacing()) <= width + 0.5) {
                    squeeze(false);
                }
            }
            super.layoutChildren();
            if (squeezed != was) {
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

        private void squeeze(boolean on) {
            squeezed = on;
            agent.setVisible(!on && !agent.getText().isEmpty());
        }
    }

    /**
     * The group of the field's paragraphs, once its skin made them: its height is the text's. Not the placeholder's
     * text, which sits in the field's content region and would follow the field's own height.
     */
    private @Nullable Node paragraphs() {
        for (Node text : input.lookupAll(".text")) {
            if (text.getParent() instanceof javafx.scene.Group group) {
                return group;
            }
        }
        return null;
    }

    /**
     * Fits the field's rows to its text before laying it out (C17). Its paragraphs are found once the skin has made
     * them; from then on this reads their height, which the skin measures for its own layout anyway, and returns at
     * once unless a line was gained or lost. No listener on that height: it would make the text be measured again at
     * each of the several changes a key makes, rather than once in the pass (measured: about a third slower typing).
     */
    @Override
    protected void layoutChildren() {
        if (paragraphs == null) {
            paragraphs = paragraphs();
        }
        fitRows();
        super.layoutChildren();
    }

    /** Fits the field's rows to its text, from {@link #MIN_ROWS} to {@link #MAX_COLUMN_SHARE} of its column (C17). */
    private void fitRows() {
        Node text = paragraphs;
        if (text == null) {
            return;
        }
        double height = text.getLayoutBounds().getHeight();
        double column = getParent() instanceof Region r ? r.getHeight() : 0;
        if (height == fittedText && column == fittedColumn) {
            return;
        }
        fittedText = height;
        fittedColumn = column;
        int rows = rowsFor(height, lineHeight(), column);
        if (rows != input.getPrefRowCount()) {
            input.setPrefRowCount(rows);
        }
    }

    /** The height of a line of the field's text, measured once per font as the field's own text is measured. */
    private double lineHeight() {
        Font font = input.getFont();
        if (!font.equals(lineFont)) {
            Text one = new Text("X");
            one.setFont(font);
            one.setBoundsType(javafx.scene.text.TextBoundsType.LOGICAL_VERTICAL_CENTER); // as TextAreaSkin's
            lineHeight = one.getLayoutBounds().getHeight();
            lineFont = font;
        }
        return lineHeight;
    }

    /**
     * The rows the field shows for text {@code textHeight} high in lines {@code lineHeight} high, in a column
     * {@code columnHeight} high (0: not known yet): its lines, from {@link #MIN_ROWS} up to {@link #MAX_COLUMN_SHARE}
     * of the column, less a row for the field's own padding. Pure.
     */
    static int rowsFor(double textHeight, double lineHeight, double columnHeight) {
        if (lineHeight <= 0) {
            return MIN_ROWS;
        }
        int lines = (int) Math.round(textHeight / lineHeight);
        int most = columnHeight <= 0
                ? MAX_ROWS_UNSIZED
                : (int) Math.floor(columnHeight * MAX_COLUMN_SHARE / lineHeight) - 1;
        return Math.clamp(lines, MIN_ROWS, Math.max(MIN_ROWS, most));
    }

    // --- the decision dock (P3) -----------------------------------------------------------------------------------

    /**
     * Shows {@code next} (the shown chat's transcript's dock; null: none) over the field. While it holds something, the
     * composer is {@code :docked}: the dock and the field are drawn joined, and the placeholder says what Enter does.
     */
    void setDock(@Nullable AdeDecisionDock next) {
        AdeDecisionDock was = dock;
        if (was == next) {
            return;
        }
        if (was != null) {
            was.setOnChange(null);
            was.setFocusHome(() -> {});
            inputStack.getChildren().remove(was);
        }
        dock = next;
        if (next != null) {
            inputStack.getChildren().addFirst(next);
            next.setOnChange(this::showDocked);
            next.setFocusHome(this::focusInput);
            next.fitTo(getParent() instanceof Region r ? r.getHeight() : 0);
        }
        showDocked();
    }

    /** The decision dock shown over the field, or null (tests). */
    @Nullable
    AdeDecisionDock dock() {
        return dock;
    }

    /** Whether something waits in the dock over the field. */
    boolean docked() {
        AdeDecisionDock d = dock;
        return d != null && d.waits();
    }

    /** The dock came, went or shows another request: the composer's look and placeholder follow. */
    private void showDocked() {
        AdeDecisionDock d = dock;
        boolean on = d != null && d.waits();
        pseudoClassStateChanged(DOCKED, on);
        input.setPromptText(tr(d != null && on ? d.placeholderKey() : "ade.composer.prompt"));
    }

    /** The field's placeholder now (tests). */
    String placeholder() {
        return input.getPromptText();
    }

    /** The rows the field shows now (tests). */
    int rows() {
        return input.getPrefRowCount();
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

    /** The effort chip (tests). */
    AdeChoiceChip effortChip() {
        return effort;
    }

    /**
     * Shows where the chat runs before its first prompt, with its project's {@code branches} (G18); null hides the
     * chip: the first prompt went, or the folder is in no Git repository.
     */
    void setPlace(AdePlaceChip.@Nullable Choice choice, AdeWorktreeChoice.Branches branches) {
        place.show(choice, branches);
    }

    /** Sets what a pick from the place chip runs. */
    void setOnPlace(Consumer<AdePlaceChip.Choice> pick) {
        this.onPlace = pick;
    }

    /** The place chip (tests, and the command that opens its menu). */
    AdePlaceChip placeChip() {
        return place;
    }

    /** A turn runs ({@code true}: the round button is Stop, or Queue once something is written) or not. */
    void setBusy(boolean on) {
        busy = on;
        if (!on) {
            stopping = false; // the turn ended: whatever Stop waited for is over
        }
        for (Node row : queueRows.getChildren()) {
            if (row.lookup(".ade-queue-steer") instanceof Button steer) {
                steer.setVisible(on); // into a turn only while one runs
                steer.setManaged(on);
            }
        }
        showAction(actionFor(busy, hasContent()));
    }

    /**
     * Shows that a Stop waits for the agent to start ({@code true}): Stop reads "Stopping…" and is disabled until the
     * turn ends. A turn that ends, or a chat shown without one waiting, shows Stop as usual.
     */
    void setStopping(boolean on) {
        stopping = on;
        showAction(shownAction);
    }

    /** What the round button does for a turn that runs ({@code busy}) and a field that holds something. Pure. */
    static Action actionFor(boolean busy, boolean content) {
        return !busy ? Action.SEND : content ? Action.QUEUE : Action.STOP;
    }

    /** Whether something is written (not blank) or attached: while a turn runs, the round button then queues. */
    private boolean hasContent() {
        String text = input.getText();
        return (text != null && !text.isBlank()) || !assist.mentions().isEmpty();
    }

    /** The field's text or attachments changed: the round button follows only when it flips Stop and Queue. */
    private void refreshAction() {
        if (!busy) {
            return; // Send stays Send whatever is written
        }
        Action now = actionFor(true, hasContent());
        if (now != shownAction) {
            showAction(now);
        }
    }

    /** The round button pressed: Send and Queue submit (as Enter does), Stop stops. */
    private void pressAction() {
        if (shownAction == Action.STOP) {
            stop.run();
        } else {
            submit();
        }
    }

    /**
     * Shows {@code next} on the round button: its glyph, its words (the button's text, drawn only as its name), and
     * its tooltip and accessible text with the key (TBAR-01). Same size in every state, so the bar is not laid out
     * again.
     */
    private void showAction(Action next) {
        Action was = shownAction;
        shownAction = next;
        action.getStyleClass()
                .removeAll("ade-composer-action-send", "ade-composer-action-stop", "ade-composer-action-queue");
        action.getStyleClass().add("ade-composer-action-" + next.name().toLowerCase(java.util.Locale.ROOT));
        String text;
        String tip;
        Node glyph;
        switch (next) {
            case STOP -> {
                glyph = stopGlyph;
                text = tr(stopping ? "ade.composer.stopping" : "ade.composer.stop");
                tip = stopping ? tr("ade.session.stoppingOnceStarted") : stopTip;
            }
            case QUEUE -> {
                boolean steers = steersOnEnter.getAsBoolean();
                glyph = steers ? sendGlyph : queueGlyph;
                text = tr(steers ? "ade.composer.send" : "ade.composer.queue");
                tip = CommandTips.withKey(
                        tr(steers ? "ade.composer.steer.tooltip" : "ade.composer.queue.tooltip"), "enter");
            }
            default -> {
                glyph = sendGlyph;
                text = tr("ade.composer.send");
                tip = CommandTips.withKey(tr("ade.composer.send.tooltip"), "enter");
            }
        }
        if (was != next || action.getGraphic() == null) {
            action.setGraphic(glyph);
        }
        action.setText(text);
        action.setDisable(next == Action.STOP && stopping);
        ControlNames.tip(action, tip);
        action.setAccessibleText(tip);
    }

    /** What the round button does now (tests). */
    Action actionState() {
        return shownAction;
    }

    /** The round button: Send, Stop or Queue (tests). */
    Button actionButton() {
        return action;
    }

    /** Whether a turn runs, as the composer shows it. */
    boolean busy() {
        return busy;
    }

    /** Names the agent the chat talks to, on its chip (not a picker: a session keeps its agent). */
    void setAgent(String name) {
        agent.setText(name);
        String tip = tr("ade.choice.agent.tip", name);
        ControlNames.tip(agent, tip);
        agent.setAccessibleText(tr("ade.choice.agent.accessible", name));
        agent.setAccessibleHelp(tip);
        bar.squeeze(bar.squeezed);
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
        AdeDecisionDock d = dock;
        if (d != null && d.blocks() && !text.isEmpty() && attached.isEmpty()) {
            // Reject with a reason (P3): the text is the reason; kept in the field when the answer did not count.
            if (d.rejectWithReason(text)) {
                input.clear();
            }
            return;
        }
        AgentPanel.Outgoing out = new AgentPanel.Outgoing(text, attached, false);
        input.clear();
        assist.clearMentions(); // Up finds it once the chat's transcript shows it sent (followEvent)
        if (busy) {
            queue.accept(out);
        } else {
            send.accept(out);
            afterSend.run();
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
                AdeDecisionDock d = dock;
                if (d != null
                        && d.waits()
                        && text().isBlank()
                        && assist.mentions().isEmpty()) {
                    d.pressPrimary(); // Enter alone answers the dock: a permission is allowed once (P3)
                } else {
                    submit();
                }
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

    /** Sets what the {@code /} list offers: Editora's own rows, then the agent's commands. */
    void setSlashSource(Supplier<List<AgentPanel.SlashCommand>> source) {
        assist.setSlashSource(source);
    }

    /** Sets the row under the {@code @} list (null: none): the folder being read, or that there is none (C18). */
    void setMentionNote(Supplier<@Nullable String> note) {
        assist.setMentionNote(note);
    }

    /** Sets the muted row under the {@code /} list (null: none), while the agent has offered no commands (C15). */
    void setSlashNote(Supplier<@Nullable String> note) {
        assist.setSlashNote(note);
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

    /**
     * Gives Up chat {@code id}'s prompts kept from when it was last open ({@code kept}, oldest first; H9), when the
     * composer still writes to it: a restart loses none of them.
     */
    void recallKept(String id, List<String> kept) {
        if (id.equals(followed) && !kept.isEmpty()) {
            assist.recallKept(kept);
        }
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
        tiles.getChildren().setAll(AgentPromptAssist.mentionTiles(assist.mentions(), assist::removeMention));
        tiles.setVisible(!tiles.getChildren().isEmpty());
        chips.getChildren()
                .setAll(AgentPromptAssist.mentionChips(assist.mentions(), assist::removeMention, assist::editMention));
        chips.setVisible(!chips.getChildren().isEmpty());
        refreshAction(); // an attachment alone queues as a prompt does
    }

    // --- the queue -----------------------------------------------------------------------------------------------

    /** Sets where Send puts a prompt while a turn runs. */
    void setOnQueue(Consumer<AgentPanel.Outgoing> onQueue) {
        this.queue = onQueue;
    }

    /** Whether Send (Enter) while a turn runs sends into the turn (G4, the setting) rather than queue: its tooltip. */
    private java.util.function.BooleanSupplier steersOnEnter = () -> false;

    /** Sets whether Send while a turn runs goes into the turn: Send's tooltip says which. */
    void setSteersOnEnter(java.util.function.BooleanSupplier steers) {
        this.steersOnEnter = steers;
        if (busy) {
            setBusy(true);
        }
    }

    /** Sets what runs once Send has sent a prompt (not queued it). */
    void setAfterSend(Runnable then) {
        this.afterSend = then;
    }

    /**
     * Shows {@code waiting}, the chat's queued prompts in the order they go, each a row with its buttons; under
     * "Queue paused" when {@code paused} (Stop, or a failed turn, holds them). While prompts wait, Stop's tooltip says
     * that it pauses them.
     */
    void showQueue(List<AgentPanel.Outgoing> waiting, boolean paused, QueueActions actions) {
        List<Node> rows = new ArrayList<>();
        if (paused && !waiting.isEmpty()) {
            rows.add(queuePaused);
        }
        int n = 0;
        for (AgentPanel.Outgoing prompt : waiting) {
            rows.add(queueRow(prompt, ++n, actions));
        }
        queueRows.getChildren().setAll(rows);
        queueRows.setVisible(!rows.isEmpty());
        stopTip = tr(waiting.isEmpty() ? "ade.composer.stop.tooltip" : "ade.composer.stop.queuedTooltip");
        if (shownAction == Action.STOP) {
            showAction(Action.STOP);
        }
    }

    /** What Stop says, as its tooltip and accessible text, when the round button is Stop (tests). */
    String stopTip() {
        return stopTip;
    }

    /** "Queue paused" as shown over the rows, or "" (tests). */
    String queuePausedText() {
        return queuePaused.getParent() == queueRows && queueRows.isVisible() ? queuePaused.getText() : "";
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
        boolean steers = actions.steers();
        Button now = queueButton(
                "ade.queue.sendNow",
                steers ? "ade.queue.sendNow.tip" : "ade.queue.sendNow.betweenTurns",
                flat,
                () -> actions.sendNow(prompt));
        Button edit = queueButton("ade.queue.edit", "ade.queue.edit.tip", flat, () -> actions.edit(prompt));
        Button remove = queueButton("ade.queue.remove", "ade.queue.remove.tip", flat, () -> actions.remove(prompt));
        HBox row = UiZoom.spacing(new HBox(text), 4);
        if (steers) {
            // G4: into the turn that runs, which goes on with it; Send now still stops it and sends this first.
            Button during = queueButton(
                    "ade.queue.sendDuringTurn",
                    "ade.queue.sendDuringTurn.tip",
                    flat,
                    () -> actions.sendDuringTurn(prompt));
            during.getStyleClass().add("ade-queue-steer");
            during.setVisible(busy);
            during.setManaged(busy);
            row.getChildren().add(during);
        }
        row.getChildren().addAll(now, edit, remove);
        row.getStyleClass().add("ade-queue-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setAccessibleText(tr("ade.queue.accessible", place, flat));
        return row;
    }

    private static Button queueButton(String label, String tip, String prompt, Runnable run) {
        Button b = new Button(tr(label));
        b.getStyleClass().addAll("flat", "small", "ade-queue-button");
        b.setMinWidth(USE_PREF_SIZE); // a long prompt gives way, never its buttons (V3)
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
        afterSend = () -> {};
        setPlanLimited(false);
        setDock(null); // the chat's dock goes with it
    }

    /** The chat followed, or null (tests). */
    @Nullable
    String followed() {
        return followed;
    }

    private void followEvent(TranscriptEvent event) {
        switch (event) {
            case TranscriptEvent.UserPrompt p when p.fromAutofix() -> {} // not the user's: Up does not offer it
            case TranscriptEvent.UserPrompt p -> assist.remember(p.text().strip());
            case TranscriptEvent.Usage u -> {
                usage = u.text();
                refreshMeter();
            }
            case TranscriptEvent.ContextUse c -> {
                contextUsed = c.used();
                contextSize = c.size();
                if (!c.parts().isEmpty()) { // a usage update during a turn keeps the turn's start parts
                    contextParts = c.parts();
                    partsUsed = c.used();
                }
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
        contextParts = List.of();
        partsUsed = 0;
        contextPopover.hide();
        refreshMeter();
    }

    /**
     * Opens the context popover over the ring ({@code ade.contextUsage}), or closes it when it is open. False when
     * there is nothing to show: no chat followed, or its agent has not said how full its context is yet.
     */
    boolean toggleContext() {
        if (contextPopover.isShowing()) {
            contextPopover.hide();
            return true;
        }
        if (followed == null || (contextSize <= 0 && usage == null) || !ring.isVisible()) {
            return false;
        }
        contextPopover.set(contextUsed, contextSize, contextParts, partsUsed);
        contextPopover.show(ring);
        return true;
    }

    /** The context popover (tests). */
    AdeContextPopover contextPopover() {
        return contextPopover;
    }

    /**
     * Says {@code text} over the field, marked ⚠ so it does not rest on colour (ACC-05): the Claude plan is near or at
     * a limit ({@link AdePlanUsage}); {@code refused} makes it red. Null hides it. Shown only while the chat followed
     * bills the Claude plan ({@link #setPlanLimited}): a Codex or Gemini session has no such limit (C16).
     */
    void setLimitWarning(@Nullable String text, boolean refused) {
        limitText = text;
        limitRefused = refused;
        showLimit();
    }

    /** Whether the chat followed bills the Claude plan: only then does the plan usage warning show over its field. */
    void setPlanLimited(boolean on) {
        planLimited = on;
        showLimit();
    }

    private void showLimit() {
        String text = planLimited ? limitText : null;
        limitLine.getStyleClass().remove("ade-composer-limit-danger");
        if (limitRefused && text != null) {
            limitLine.getStyleClass().add("ade-composer-limit-danger");
        }
        limitLine.setText(text == null ? "" : "⚠ " + text);
        limitLine.setVisible(text != null);
    }

    /** The plan usage warning as shown, or "" (tests). */
    String limitWarning() {
        return limitLine.isVisible() ? limitLine.getText() : "";
    }

    /** The ring's text and tip as shown (tests): what it stands for in short ("40%"), then its tooltip. */
    String meterText() {
        return ring.isVisible() ? ringText + " | " + meterTip() : "";
    }

    /** Whether the ring warns (the context is {@link #CONTEXT_WARN} full or more). Tests. */
    boolean meterWarns() {
        return ring.getStyleClass().contains("context-warn")
                || ring.getStyleClass().contains("context-danger");
    }

    /** The context ring (tests). */
    AdeUsageRing ring() {
        return ring;
    }

    private void refreshMeter() {
        boolean sized = contextSize > 0;
        String used = usage;
        if (!sized && used == null) {
            ring.set(0, null, null); // no figures: hidden
            ringText = "";
            contextPopover.hide();
            return;
        }
        // Without a context size the ring stays empty and its tooltip says the usage.
        double fill = sized ? Math.min(1, (double) contextUsed / contextSize) : 0;
        ring.set(fill, contextTone(fill), meterTip());
        ringText = sized ? tr("ade.context.percent", Math.round(100 * fill)) : used == null ? "" : used;
        if (contextPopover.isShowing()) {
            contextPopover.set(contextUsed, contextSize, contextParts, partsUsed);
        }
    }

    /** The ring's colour for {@code share} of the context in use: red from {@link #CONTEXT_DANGER}, amber from {@link
     * #CONTEXT_WARN}, else the accent (null). Pure. */
    static @Nullable String contextTone(double share) {
        return share >= CONTEXT_DANGER ? "context-danger" : share >= CONTEXT_WARN ? "context-warn" : null;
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
        if (contextSize > 0) {
            tip.append('\n').append(tr("ade.context.clickTip"));
        }
        return tip.toString();
    }
}
