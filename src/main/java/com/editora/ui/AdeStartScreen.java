package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpAgentRegistry;
import com.editora.base.PathDisplay;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's start screen (P5 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-sessions.md, "New session"): what
 * the middle column shows with no session, and what New Session ({@code agent.newSession}, Ctrl+Shift+N) brings over
 * an open one until a session starts or Esc goes back. Starting a session is typing: a title, "What should the agent
 * do?", and a large composer card in P4's look, its field first, then a bar of chips: the project, the base branch,
 * New worktree or In the folder, the agent, and its model and mode when it has offered some. Enter starts the session
 * with that prompt through the one start path the New session dialog uses ({@link AdeNewSessionDialog.StartModel},
 * then {@link Host#start}): the same checks, the trust question, the worktree cap and the same errors. More options…
 * opens the dialog, the full keyboard form, with what was typed.
 *
 * <p>Under the card: the sessions that need you, the recent ones (up to {@link #RECENT}; a click opens one), and the
 * first run's cards as the empty state had them: Turn on AI (U1), the recent projects (G18), the agents found on this
 * computer and, on an ADE-only first launch, the keymap question. The screen keeps what was typed and chosen while it is
 * shown again (a settings change, a listing): one per side of the split view. FX thread.
 */
final class AdeStartScreen extends VBox {

    /** Most sessions in Recent sessions, and in Needs you. */
    static final int RECENT = 5;

    /** How wide the column grows, at 100 % zoom: the composer's card is the screen's widest part. */
    static final double COLUMN_WIDTH = 640;

    /** What the screen asks of the window. */
    interface Host {
        /** What the project chip offers, and its choice: the sidebar's projects and folders, as the dialog's. */
        AdeNewSessionDialog.Places places();

        /**
         * Starts the session {@code request} asks for, as the dialog's Start does ({@link AdeSessions#start}):
         * {@code refused} is told when the worktree it asked for cannot be made, and nothing started.
         */
        void start(AdeNewSessionDialog.Request request, AdeChatLifecycle.WorktreeRefused refused);

        /**
         * More options…: the New session dialog on {@code places} with {@code agent}, First prompt holding {@code draft}
         * and {@code attachments} under it. True when it started a session (not cancelled).
         */
        boolean moreOptions(
                AdeNewSessionDialog.Places places,
                AcpAgentRegistry.AgentDef agent,
                String draft,
                List<AgentMention> attachments);

        /** Opens {@code record}, as a click on its row does. */
        void open(SessionRecord record);

        /** Asks for a folder the project chip does not list (Other folder…); null when none is picked. */
        java.io.@Nullable File chooseFolder();

        /** New Project… on the project chip: the ADE's New Project form ({@link AdeNewProject}). */
        default void newProject() {}

        /** The agents found on this computer, by display name; null while not looked for yet. */
        @Nullable
        List<String> agentsFound();

        /**
         * Start from an issue: the picker of {@code folder}'s repository's issues ({@link AdeIssuePicker});
         * {@code picked} gets the one chosen, as a chip with its text.
         */
        void pickIssue(Path folder, Consumer<AgentMention> picked);

        /** Whether objectives are switched on: the card then has the objective composer (O2). */
        default boolean objectives() {
            return false;
        }

        /** Saves {@code draft} as a draft of {@code folder} (C2, the composer's Save as Draft). */
        default void saveDraft(Path folder, AdeObjectives.Draft draft) {}

        /** The projects' workflow recipes, for the objective composer (O9); null offers none. */
        default AdeObjectiveComposer.@Nullable Recipes recipes() {
            return null;
        }
    }

    private final Host host;
    private final AdeNewSessionDialog.StartModel model;
    private final AdeFirstRun firstRun;

    private final Label title = new Label(tr("ade.start.title"));
    /** Back to the session the screen covers (Esc), shown only while it covers one. */
    private final Hyperlink back = new Hyperlink();

    private final VBox aiSlot = new VBox();
    private final VBox card = new VBox();
    final TextArea input = new TextArea();
    /** What the first prompt attaches (a pasted screenshot, a dropped file), as a composer's prompt does. */
    final AgentPromptAssist assist = new AgentPromptAssist(input, this::refreshAttached);
    /** The pictures attached, as tiles over the field (a thumbnail with a ×), as Claude Code shows them. */
    final FlowPane tiles = new FlowPane();
    /** The files attached that are not pictures, as chips over the field. */
    final FlowPane attached = new FlowPane();

    final MenuButton project = new MenuButton();
    final MenuButton branch = new MenuButton();
    final ToggleButton worktree = new ToggleButton();
    final MenuButton agent = new MenuButton();
    final MenuButton modelChip = new MenuButton();
    final MenuButton modeChip = new MenuButton();
    final Button send = new Button();
    /**
     * The chosen folder is gone (L5): said under the card; nothing starts until another is chosen. Or the worktree a
     * session asked for could not be made: why, with {@link #startWithout}.
     */
    final Label error = new Label();

    /** Start without a worktree, under {@link #error} while it says why a worktree could not be made. */
    final Hyperlink startWithout = new Hyperlink(tr("ade.worktree.startWithout"));

    /** Why the last Send's worktree could not be made, for the folder it was asked in; null when it was. */
    private @Nullable String refusedWhy;

    private @Nullable Path refusedIn;

    /** The setup check (T7): what a session in the chosen folder lacks, said under the card; never blocks Send. */
    final AdeSetupCheck.Line setup;

    final Hyperlink moreOptions = new Hyperlink(tr("ade.start.moreOptions"));
    /**
     * Start from an issue (round-2 idea 10): shown for a project in a Git repository; it opens the picker of the issues
     * on its forge, and the one picked is attached as an editable chip and names the branch.
     */
    final Button fromIssue = new Button(tr("ade.start.issue"));

    /** The objective composer while objectives are switched on, else null (docs/design/ade/gap-analysis.md §9, O2). */
    final @Nullable AdeObjectiveComposer objective;

    final VBox needsYou = new VBox();
    final VBox recent = new VBox();
    private final VBox firstRunSlot = new VBox();
    private final VBox agentsSlot = new VBox();
    private final VBox keymapSlot = new VBox();
    private final VBox column = new VBox();

    /** Puts back what the screen covers (Esc, Back); null while it covers nothing. */
    private @Nullable Runnable goBack;
    /** What the session cards last showed, so a listing that changed none of them builds none again. */
    private String shownKey = "";

    private static final javafx.css.PseudoClass FIELD_FOCUS = javafx.css.PseudoClass.getPseudoClass("field-focus");

    AdeStartScreen(Host host, AdeNewSessionDialog.StartModel model, AdeFirstRun firstRun) {
        this.host = host;
        this.model = model;
        this.firstRun = firstRun;
        getStyleClass().addAll("ade-empty-column", "ade-start");
        title.getStyleClass().addAll("ade-empty-title", "ade-start-title");
        title.setWrapText(true);
        title.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        back.getStyleClass().add("ade-start-back");
        back.setVisible(false);
        back.managedProperty().bind(back.visibleProperty());
        back.setOnAction(e -> goBack());

        input.getStyleClass().addAll("ade-composer-input", "ade-start-input");
        input.setWrapText(true);
        input.setPrefRowCount(4);
        input.setPromptText(tr("ade.start.prompt"));
        input.setAccessibleText(tr("ade.start.accessible"));
        ControlNames.tip(input, tr("ade.start.input.tooltip"));
        input.setAccessibleHelp(tr("ade.start.input.tooltip"));
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        assist.setPictureSaver(AgentCoordinator::savePicture);
        for (FlowPane row : List.of(tiles, attached)) {
            row.setHgap(UiZoom.px(row == tiles ? 6 : 4));
            row.setVgap(UiZoom.px(row == tiles ? 6 : 4));
            row.managedProperty().bind(row.visibleProperty());
            row.setVisible(false);
        }
        tiles.getStyleClass().add("agent-image-tiles");
        attached.getStyleClass().add("ade-composer-chips");
        // Files or a picture dropped on the card are attached, as on the session's composer.
        card.addEventHandler(javafx.scene.input.DragEvent.DRAG_OVER, e -> {
            if (AgentPromptAssist.dropsAttachments(e.getDragboard())) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
                e.consume();
            }
        });
        card.addEventHandler(javafx.scene.input.DragEvent.DRAG_DROPPED, e -> {
            e.setDropCompleted(assist.dropAttachments(e.getDragboard()));
            e.consume();
        });
        com.editora.command.TextInputKeymap.installShared(input); // the keymap's editing keys, as the composer's
        input.focusedProperty().addListener((o, was, now) -> card.pseudoClassStateChanged(FIELD_FOCUS, now));
        // Send follows whether something is written: only when that flips, never per key.
        input.textProperty().addListener((o, was, now) -> {
            if (was == null || was.isBlank() != (now == null || now.isBlank())) {
                refreshSend();
            }
        });

        for (MenuButton chip : List.of(project, branch, agent, modelChip, modeChip)) {
            chip.getStyleClass().addAll("ade-composer-chip", "ade-start-chip");
            chip.setPopupSide(Side.BOTTOM); // the card is in the middle of the column: its menus open under it
            chip.setMinWidth(Region.USE_PREF_SIZE);
            chip.setMaxWidth(UiZoom.px(260));
            chip.managedProperty().bind(chip.visibleProperty());
        }
        project.getStyleClass().add("ade-start-project");
        branch.getStyleClass().add("ade-start-branch");
        agent.getStyleClass().add("ade-start-agent");
        modelChip.getStyleClass().add("ade-start-model");
        modeChip.getStyleClass().add("ade-start-mode");
        // The agent's menu marks the agents not found here, once they were looked for: built as it opens.
        agent.setOnShowing(e -> fillAgents());
        worktree.getStyleClass().addAll("ade-start-chip", "ade-start-worktree");
        worktree.setMinWidth(Region.USE_PREF_SIZE);
        worktree.managedProperty().bind(worktree.visibleProperty());
        worktree.setOnAction(e -> model.worktree(worktree.isSelected()));
        FlowPane chips = new FlowPane(UiZoom.px(4), UiZoom.px(4));
        chips.getStyleClass().add("ade-start-chips");
        chips.getChildren().addAll(project, branch, worktree, agent, modelChip, modeChip);
        objective = host.objectives()
                ? new AdeObjectiveComposer(this::start, this::objectiveSwitched, host.recipes())
                : null;
        if (objective != null) {
            objective.saveDraft.setOnAction(e -> saveDraft());
            chips.getChildren()
                    .addAll(objective.toggle, objective.autonomyChip, objective.recipeChip, objective.budgetChip);
        }
        chips.setMinWidth(0);
        chips.setPrefWrapLength(UiZoom.px(480));
        HBox.setHgrow(chips, Priority.ALWAYS);
        send.getStyleClass().addAll("ade-composer-send", "ade-composer-action", "ade-start-send");
        send.setGraphic(glyph("M8 12.8V3.6M4.2 7.4L8 3.6l3.8 3.8"));
        send.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        Icons.name(send, tr("ade.start.send"));
        send.setMinWidth(Region.USE_PREF_SIZE);
        send.setOnAction(e -> start());
        HBox bar = UiZoom.spacing(new HBox(chips, send), 4);
        bar.setAlignment(Pos.BOTTOM_LEFT);
        bar.getStyleClass().addAll("ade-composer-bar", "ade-start-bar");
        card.getStyleClass().addAll("ade-composer-card", "ade-start-card");
        card.getChildren().addAll(tiles, attached, input);
        if (objective != null) {
            card.getChildren().add(objective.fields());
        }
        card.getChildren().add(bar);
        UiZoom.spacing(card, 6);
        card.setMaxWidth(Double.MAX_VALUE);

        error.getStyleClass().add("ade-new-session-error");
        error.setWrapText(true);
        error.setVisible(false);
        error.managedProperty().bind(error.visibleProperty());
        startWithout.getStyleClass().add("ade-start-without");
        startWithout.setVisible(false);
        startWithout.managedProperty().bind(startWithout.visibleProperty());
        setup = firstRun.setupLine(false, () -> {});
        moreOptions.getStyleClass().add("ade-start-more");
        moreOptions.setOnAction(e -> {
            // What is attached goes into the dialog with what is typed; once it started a session, both went with it.
            if (host.moreOptions(model.places(), model.agent(), input.getText(), assist.mentions())) {
                input.clear();
                assist.clearMentions();
            }
        });
        ControlNames.tip(moreOptions, tr("ade.start.moreOptions.tip"));
        fromIssue.getStyleClass().addAll("flat", "ade-start-issue");
        fromIssue.setVisible(false);
        fromIssue.managedProperty().bind(fromIssue.visibleProperty());
        fromIssue.setOnAction(e -> listIssues());
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox links = new HBox(fromIssue, gap, moreOptions);
        links.setAlignment(Pos.CENTER_RIGHT);
        links.getStyleClass().add("ade-start-links");

        for (VBox section : List.of(needsYou, recent)) {
            section.getStyleClass().add("ade-start-section");
            UiZoom.spacing(section, 4);
            section.setVisible(false);
            section.managedProperty().bind(section.visibleProperty());
            section.setFillWidth(true);
        }
        needsYou.getStyleClass().add("ade-start-needs-you");
        recent.getStyleClass().add("ade-start-recent");
        for (VBox slot : List.of(aiSlot, firstRunSlot, agentsSlot, keymapSlot)) {
            slot.setAlignment(Pos.CENTER);
            slot.setManaged(false);
            slot.visibleProperty().bind(slot.managedProperty()); // an unmanaged slot would draw at the column's corner
        }

        column.getChildren()
                .addAll(
                        back,
                        title,
                        aiSlot,
                        card,
                        error,
                        startWithout,
                        setup,
                        links,
                        needsYou,
                        recent,
                        firstRunSlot,
                        agentsSlot,
                        keymapSlot);
        column.setFillWidth(true);
        column.setAlignment(Pos.CENTER);
        column.getStyleClass().addAll(AdeEmptyStates.EMPTY, "ade-start-column");
        UiZoom.spacing(column, 12);
        UiZoom.padding(column, 24);
        UiZoom.maxWidth(column, COLUMN_WIDTH + 48);
        // Centred in the middle column, at most COLUMN_WIDTH wide; it scrolls on a short window (C30).
        VBox centre = new VBox(column);
        centre.setAlignment(Pos.CENTER);
        centre.setFillWidth(false);
        column.prefWidthProperty()
                .bind(javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> Math.min(centre.getWidth(), UiZoom.px(COLUMN_WIDTH + 48)), centre.widthProperty()));
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(centre);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().addAll("ade-empty-scroll", "edge-to-edge");
        scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        centre.minHeightProperty()
                .bind(javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> scroll.getViewportBounds().getHeight(), scroll.viewportBoundsProperty()));
        getChildren().add(scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && goBack != null && !e.isShortcutDown() && !e.isAltDown()) {
                e.consume();
                goBack();
            }
        });

        firstRun.onProperty().addListener((o, was, now) -> {
            refreshSend();
            setup.check(model.chosen().folder(), model.agent()); // AI on: the agent's row is asked too
        });
        model.onChange(this::showModel);
        showModel();
    }

    /** A kit line glyph for the round button, filled by the sheet as the composer's Send. */
    private static Node glyph(String path) {
        Node g = Icons.line(path);
        g.getStyleClass().add("ade-glyph-send");
        return g;
    }

    // --- keys and the start --------------------------------------------------------------------------------------

    private void onKey(KeyEvent e) {
        if (AgentPromptAssist.isPaste(e)
                && assist.pasteAttachments(javafx.scene.input.Clipboard.getSystemClipboard())) {
            e.consume(); // a screenshot or copied files: attached, not pasted as text
            return;
        }
        List<AgentMention> now = assist.mentions();
        if (e.getCode() == KeyCode.BACK_SPACE && input.getLength() == 0 && !now.isEmpty()) {
            e.consume(); // an empty field: Backspace takes the last attachment off, as in the session's composer
            assist.removeMention(now.getLast());
            return;
        }
        if (e.getCode() != KeyCode.ENTER || e.isAltDown()) {
            return;
        }
        e.consume();
        if (e.isShiftDown() && !e.isShortcutDown()) {
            input.replaceSelection("\n");
        } else {
            start();
        }
    }

    /**
     * Starts the session: the prompt typed, with the chips' choices, as the dialog's Start would. Nothing while Send is
     * disabled (nothing typed, the folder gone, AI off: its card says so over the composer).
     */
    void start() {
        refreshSend();
        if (send.isDisabled()) {
            return;
        }
        String typed = input.getText();
        List<AgentMention> mentions = assist.mentions();
        String name = model.branchName();
        AdeNewSessionDialog.Request request = model.request(typed).withAttachments(mentions);
        AdeObjectiveComposer composer = objective;
        if (composer != null && composer.on()) {
            request = request.withObjective(composer.draft(typed));
            composer.cleared();
        }
        clearRefused();
        input.clear(); // the prompt went with the request; a worktree that cannot be made puts it back (refused)
        assist.clearMentions();
        model.branchName("");
        AdeNewSessionDialog.Request sent = request;
        host.start(sent, (why, without) -> refused(sent, typed, mentions, name, why, without));
    }

    /**
     * The worktree the session asked for could not be made (the repository has no commit yet, a base that is gone, a
     * name taken), so nothing started: what was sent is back in the field, unless something else was typed since, and
     * why is said under the card with Start without a worktree, as the echo area says it.
     */
    private void refused(
            AdeNewSessionDialog.Request request,
            String typed,
            List<AgentMention> mentions,
            String name,
            String why,
            Runnable without) {
        String now = input.getText();
        boolean restored = (now == null || now.isEmpty()) && assist.mentions().isEmpty();
        AdeObjectiveComposer composer = objective;
        AdeObjectives.Draft draft = request.objective();
        if (restored) {
            input.setText(typed);
            assist.addMentions(mentions);
            if (model.branchName().isEmpty()) {
                model.branchName(name);
            }
            if (composer != null && draft != null) {
                composer.restore(draft); // the objective's fields, which Send cleared, are back with its outcome
            }
        }
        refusedWhy = why;
        refusedIn = request.folder();
        startWithout.setOnAction(e -> {
            if (restored && typed.equals(input.getText())) {
                input.clear(); // it goes with the session started without one
                assist.clearMentions();
                model.branchName("");
                if (composer != null && draft != null) {
                    composer.cleared(); // as does the objective, as it was sent
                }
            }
            clearRefused();
            showModel();
            without.run();
        });
        showModel();
        if (restored) {
            input.end();
        }
    }

    private void clearRefused() {
        refusedWhy = null;
        refusedIn = null;
        startWithout.setOnAction(null);
    }

    /**
     * Save as Draft (C2): the objective typed is kept as a draft of the chosen project, with no session until it is
     * started from Mission Control. Nothing without an outcome or a folder.
     */
    void saveDraft() {
        AdeObjectiveComposer composer = objective;
        Path folder = model.chosen().folder();
        String text = input.getText();
        if (composer == null || !composer.on() || folder == null || text == null || text.isBlank()) {
            return;
        }
        host.saveDraft(folder, composer.draft(text));
        composer.cleared();
        input.clear();
    }

    /** Fills the screen from saved draft {@code o} (C2): its outcome as the prompt, the composer on with the rest. */
    void fillDraft(com.editora.objective.Objective o) {
        AdeObjectiveComposer composer = objective;
        if (composer == null) {
            return;
        }
        composer.fill(o);
        input.setText(o.outcome());
        input.positionCaret(input.getLength());
    }

    /**
     * The objective composer was switched on or off: the prompt asks for the outcome, which an objective needs, and
     * More options… goes, as the dialog has no objective of its own.
     */
    private void objectiveSwitched() {
        boolean on = objective != null && objective.on();
        input.setPromptText(tr(on ? "ade.objective.composer.outcome" : "ade.start.prompt"));
        moreOptions.setVisible(!on);
        moreOptions.setManaged(!on);
        refreshSend();
    }

    /** Whether Send can start now: something typed or attached, a folder that is there, AI on. */
    private void refreshSend() {
        String text = input.getText();
        boolean typed = text != null && !text.isBlank();
        boolean something = typed || (!assist.mentions().isEmpty() && (objective == null || !objective.on()));
        boolean can = something && model.blocked() == null && firstRun.isOn();
        send.setDisable(!can);
    }

    /** Shows what is attached: pictures as tiles, other files as chips; Send follows. */
    private void refreshAttached() {
        List<AgentMention> now = assist.mentions();
        tiles.getChildren().setAll(AgentPromptAssist.mentionTiles(now, assist::removeMention));
        tiles.setVisible(!tiles.getChildren().isEmpty());
        attached.getChildren().setAll(AgentPromptAssist.mentionChips(now, assist::removeMention, assist::editMention));
        attached.setVisible(!attached.getChildren().isEmpty());
        showWorktree(); // an issue attached or taken off names the branch, or no longer does
        refreshSend();
    }

    // --- the chips -----------------------------------------------------------------------------------------------

    /** Shows the model's choices on the chips, and its folder check's answer under the card. */
    private void showModel() {
        AdeNewSessionDialog.Choice chosen = model.chosen();
        Path folder = chosen.folder();
        AdeObjectiveComposer composer = objective;
        if (composer != null) {
            composer.folder(folder); // its recipes (O9)
        }
        // A project by its name; another folder by its last name, not its whole path (the tooltip and menu say it).
        project.setText(
                chosen.project() || folder == null ? chosen.name() : AdeSessionList.folderName(folder.toString()));
        String where = folder == null ? chosen.name() : PathDisplay.collapseHome(folder.toString());
        String projectTip = tr("ade.start.project.tip", where);
        ControlNames.tip(project, projectTip);
        project.setAccessibleText(tr("ade.start.project.accessible", project.getText(), where));
        ToggleGroup projects = new ToggleGroup();
        List<MenuItem> rows = new ArrayList<>();
        for (AdeNewSessionDialog.Choice c : model.places().choices()) {
            RadioMenuItem row = new RadioMenuItem(c.name());
            row.setToggleGroup(projects);
            row.setSelected(c.equals(chosen));
            row.setOnAction(e -> model.choose(c));
            rows.add(row);
        }
        MenuItem other = new MenuItem(tr("ade.newSession.otherFolder"), Icons.openFolder());
        other.setOnAction(e -> {
            java.io.File picked = host.chooseFolder();
            if (picked != null) {
                model.pick(picked.toPath().toAbsolutePath().normalize());
            }
        });
        MenuItem newProject =
                MenuChords.tag(new MenuItem(tr("ade.newProject.menu"), Icons.project()), AdeSessions.NEW_PROJECT);
        newProject.setOnAction(e -> host.newProject());
        rows.add(new SeparatorMenuItem());
        rows.add(other);
        rows.add(newProject);
        project.getItems().setAll(rows);

        boolean git = model.git();
        showWorktree();

        AdeWorktreeChoice.Branches known = model.branches();
        branch.setVisible(git && model.worktree() && !model.noCommit());
        String from = model.base().isEmpty() ? known.current() : model.base();
        branch.setText(from.isEmpty() ? tr("ade.start.branch.current") : tr("ade.start.branch.from", from));
        String branchTip = tr("ade.start.branch.tip");
        ControlNames.tip(branch, branchTip);
        branch.setAccessibleText(tr("ade.start.branch.accessible", branch.getText()));
        branch.setAccessibleHelp(branchTip);
        ToggleGroup bases = new ToggleGroup();
        List<MenuItem> baseRows = new ArrayList<>();
        for (String b : AdePlaceChip.baseRows(known)) {
            RadioMenuItem row = new RadioMenuItem(
                    b.isEmpty()
                            ? known.current().isEmpty()
                                    ? tr("ade.newSession.baseCurrent")
                                    : tr("ade.newSession.baseCheckedOut", known.current())
                            : b);
            row.setToggleGroup(bases);
            row.setSelected(b.equals(model.base()));
            row.setOnAction(e -> model.base(b));
            baseRows.add(row);
        }
        branch.getItems().setAll(baseRows);

        AcpAgentRegistry.AgentDef def = model.agent();
        agent.setText(def.displayName());
        ControlNames.tip(agent, tr("ade.start.agent.tip", def.displayName()));
        agent.setAccessibleText(tr("ade.start.agent.accessible", def.displayName()));
        fillAgents();

        AdeNewSessionDialog.Offer offer = model.offer();
        fillChoices(modelChip, offer.models(), model.model(), false);
        fillChoices(modeChip, offer.modes(), model.mode(), true);
        if (objective != null) {
            objective.modes(offer.modes().stream()
                    .map(o -> new com.editora.agent.AcpJson.ModeInfo(o.id(), o.name(), o.description()))
                    .toList());
        }

        showIssueButton(folder, git);

        if (refusedWhy != null && (refusedIn == null || !refusedIn.equals(folder))) {
            clearRefused(); // said of another folder than the one chosen now
        }
        String blocked = model.blocked();
        String why = blocked != null ? blocked : refusedWhy;
        error.setText(why == null ? "" : why);
        error.setVisible(why != null);
        startWithout.setVisible(blocked == null && refusedWhy != null);
        setup.check(folder, def); // asked again only for another folder or agent (T7)
        refreshSend();
    }

    /**
     * The worktree chip: In the folder, or New worktree, named when a name is typed or an issue attached gives one
     * (its {@code -2} when taken is found as the worktree is made).
     */
    private void showWorktree() {
        worktree.setVisible(model.git());
        if (model.noCommit()) {
            // Nothing to cut a branch from: the session works in the folder, and the chip says why (was: New worktree,
            // and Send cleared the prompt while the reason went to the echo area only).
            worktree.setSelected(false);
            worktree.setDisable(true);
            worktree.setText(tr("ade.start.noCommit"));
            ControlNames.tip(worktree, tr("ade.start.noCommit.tip"));
            worktree.setAccessibleText(worktree.getText());
            worktree.setAccessibleHelp(tr("ade.start.noCommit.tip"));
            return;
        }
        worktree.setDisable(false);
        worktree.setSelected(model.worktree());
        String name = model.branchName();
        AgentMention issue = AdeIssues.issueOf(assist.mentions());
        if (name.isEmpty() && issue != null) {
            name = AdeIssues.branchName(issue.line(), AdeIssues.titleOf(issue));
        }
        worktree.setText(
                !model.worktree()
                        ? tr("ade.start.inFolder")
                        : name.isEmpty() ? tr("ade.place.worktree") : tr("ade.start.worktreeNamed", name));
        String treeTip = tr(model.worktree() ? "ade.start.worktree.tip.on" : "ade.start.worktree.tip.off");
        ControlNames.tip(worktree, treeTip);
        worktree.setAccessibleText(worktree.getText());
        worktree.setAccessibleHelp(treeTip);
    }

    /** The agent chip's menu: every agent, those not found on this computer marked so once they were looked for. */
    private void fillAgents() {
        List<String> found = host.agentsFound();
        ToggleGroup group = new ToggleGroup();
        List<MenuItem> rows = new ArrayList<>();
        for (AcpAgentRegistry.AgentDef a : AcpAgentRegistry.all()) {
            boolean missing = found != null && !a.inProcess() && !found.contains(a.displayName());
            RadioMenuItem row =
                    new RadioMenuItem(missing ? tr("ade.start.agentNotFound", a.displayName()) : a.displayName());
            row.setToggleGroup(group);
            row.setSelected(a.id().equals(model.agent().id()));
            row.setOnAction(e -> model.agent(a));
            rows.add(row);
        }
        agent.getItems().setAll(rows);
    }

    /**
     * A model or mode chip: what the agent last offered, after its default, the choice ticked; hidden while it has
     * offered none (as the dialog says, they are known once the agent has run in the ADE). A mode that skips approval
     * prompts is amber and marked ⚠ (ACC-05).
     */
    private void fillChoices(
            MenuButton chip, List<AdeAgentChoices.Option> known, @Nullable String chosen, boolean mode) {
        chip.setVisible(!known.isEmpty());
        if (known.isEmpty()) {
            chip.getItems().clear();
            return;
        }
        List<AdeAgentChoices.Option> items = AdeAgentChoices.withDefault(known);
        String id = chosen == null ? "" : chosen;
        if (!id.isEmpty() && items.stream().noneMatch(i -> i.id().equals(id))) {
            items.add(new AdeAgentChoices.Option(id, id, ""));
        }
        AdeAgentChoices.Option current =
                items.stream().filter(i -> i.id().equals(id)).findFirst().orElse(items.getFirst());
        boolean risky = mode && AdeAgentChoices.risky(current.id());
        chip.setText(risky ? "⚠ " + current.name() : current.name());
        chip.getStyleClass().remove("ade-composer-chip-warn");
        if (risky) {
            chip.getStyleClass().add("ade-composer-chip-warn");
        }
        String kind = mode ? "mode" : "model";
        ControlNames.tip(chip, tr("ade.choice." + kind + ".tip", current.name()));
        chip.setAccessibleText(tr("ade.choice." + kind + ".accessible", current.name()));
        ToggleGroup group = new ToggleGroup();
        List<MenuItem> rows = new ArrayList<>();
        for (AdeAgentChoices.Option o : items) {
            RadioMenuItem row = new RadioMenuItem(AdeChoiceChip.itemText(o, mode && AdeAgentChoices.risky(o.id())));
            row.setToggleGroup(group);
            row.setSelected(o == current);
            row.setOnAction(e -> {
                if (mode) {
                    model.mode(o.id());
                } else {
                    model.model(o.id());
                }
            });
            rows.add(row);
        }
        chip.getItems().setAll(rows);
    }

    // --- Start from an issue ---------------------------------------------------------------------------------------

    /**
     * Start from an issue shows for a project in a Git repository: issues live on its forge. Nothing is asked of the
     * forge until it is pressed, so showing the screen spawns no client.
     */
    private void showIssueButton(@Nullable Path folder, boolean git) {
        boolean shown = folder != null && git;
        fromIssue.setVisible(shown);
        ControlNames.tip(fromIssue, tr("ade.start.issue.tip"));
        fromIssue.setAccessibleHelp(tr("ade.start.issue.tip"));
    }

    /**
     * Opens the picker of the project's issues ({@link AdeIssuePicker}); the one picked is attached ({@link #useIssue}).
     * A forge whose client is missing or signed out, or that cannot be reached, is said in the picker.
     */
    void listIssues() {
        Path folder = model.chosen().folder();
        if (folder == null) {
            return;
        }
        host.pickIssue(folder, chip -> {
            if (folder.equals(model.chosen().folder())) { // another project chosen meanwhile: not its issue
                useIssue(chip);
            }
        });
    }

    /**
     * Attaches {@code issue} (a chip with its text, {@link AdeIssues#chip}) in place of any issue attached before: it is
     * sent with the first prompt, marked as the issue's text, and can be edited or taken off until then. An empty field
     * gets "Work on issue #12.", selected so typing replaces it. The worktree is turned on, as a branch named after the
     * issue ({@code 12-fix-the-cart-total}) wants one; the keyboard goes to the field.
     */
    void useIssue(AgentMention issue) {
        AgentMention before = AdeIssues.issueOf(assist.mentions());
        if (before != null) {
            assist.removeMention(before);
        }
        String typed = input.getText() == null ? "" : input.getText().strip();
        boolean empty = typed.isEmpty() || (before != null && typed.equals(AdeIssues.prompt(before)));
        if (empty) {
            input.setText(AdeIssues.prompt(issue));
        }
        assist.addMention(issue);
        if (model.git()) {
            model.worktree(true);
        }
        input.requestFocus();
        if (empty) {
            input.selectAll();
        } else {
            input.end();
        }
    }

    // --- what the window tells it ----------------------------------------------------------------------------------

    /** New Session from {@code places}: its project chosen (a heading's +, a recent project, the sidebar's row). */
    void choose(AdeNewSessionDialog.Places places) {
        model.places(places);
    }

    /** The sidebar's projects changed, or the screen shows again: the choice stays when they still list it. */
    void refreshPlaces(AdeNewSessionDialog.Places places) {
        model.refresh(places);
    }

    /**
     * The first run's parts, as the empty state had them: {@code aiCard} while AI is off, {@code recentProjects} (G18),
     * {@code agents} (the agents found here) and {@code keymapCard} on an ADE-only first launch; null for none.
     */
    void firstRun(
            @Nullable Region aiCard,
            @Nullable Region recentProjects,
            @Nullable Region agents,
            @Nullable Region keymapCard) {
        set(aiSlot, aiCard);
        set(firstRunSlot, recentProjects);
        set(agentsSlot, agents);
        set(keymapSlot, keymapCard);
        refreshSend();
    }

    /** The first run's recent projects go (G18): a session exists, so the screen shown over it lists none. */
    void dropRecentProjects() {
        set(firstRunSlot, null);
    }

    /** Puts {@code part} in {@code slot}, or empties it; the slot takes room only while its part does. */
    private static void set(VBox slot, @Nullable Region part) {
        slot.managedProperty().unbind();
        if (part == null) {
            slot.getChildren().clear();
            slot.setManaged(false);
            return;
        }
        if (part.getMaxWidth() <= 0 || part.getMaxWidth() > UiZoom.px(COLUMN_WIDTH)) {
            UiZoom.maxWidth(part, COLUMN_WIDTH);
        }
        slot.getChildren().setAll(part);
        slot.managedProperty().bind(part.managedProperty()); // the recent projects come and go in place (G18)
    }

    /**
     * The catalog's sessions as now ({@code records}): Needs you lists those waiting on an answer, Recent sessions the
     * others last used, newest first, {@link #RECENT} at most each, archived ones left out. Built again only when what
     * they show changed.
     */
    void sessions(List<SessionRecord> records, long nowMillis) {
        List<SessionRecord> live = records.stream()
                .filter(r -> !r.archived())
                .sorted(Comparator.comparingLong(SessionRecord::updatedAt).reversed())
                .toList();
        List<SessionRecord> waiting = live.stream()
                .filter(r -> r.status() == SessionRecord.Status.NEEDS_YOU)
                .limit(RECENT)
                .toList();
        List<SessionRecord> last = live.stream()
                .filter(r -> r.status() != SessionRecord.Status.NEEDS_YOU)
                .limit(RECENT)
                .toList();
        StringBuilder key = new StringBuilder();
        for (SessionRecord r : waiting) {
            key.append(cardKey(r, nowMillis)).append('\n');
        }
        key.append("--\n");
        for (SessionRecord r : last) {
            key.append(cardKey(r, nowMillis)).append('\n');
        }
        if (key.toString().equals(shownKey)) {
            return;
        }
        shownKey = key.toString();
        fill(needsYou, tr("ade.start.needsYou"), waiting, nowMillis);
        fill(recent, tr("ade.start.recent"), last, nowMillis);
    }

    /** What a card shows of {@code r}: when any of it changes, the cards are built again. */
    private static String cardKey(SessionRecord r, long nowMillis) {
        return r.id()
                + '|'
                + r.title()
                + '|'
                + r.status()
                + '|'
                + r.projectFolder()
                + '|'
                + AgentCoordinator.relativeTimeLabel(r.updatedAt() / 1000, nowMillis / 1000);
    }

    private void fill(VBox section, String heading, List<SessionRecord> records, long nowMillis) {
        section.getChildren().clear();
        section.setVisible(!records.isEmpty());
        if (records.isEmpty()) {
            return;
        }
        Label head = new Label(heading);
        head.getStyleClass().add("ade-start-section-title");
        section.getChildren().add(head);
        for (SessionRecord r : records) {
            section.getChildren().add(card(r, nowMillis));
        }
    }

    /** A session's card: its title, then its project, state and age; a click (or Enter, Space) opens it. */
    private Button card(SessionRecord r, long nowMillis) {
        Label name = new Label(AdeSessionList.titleOf(r));
        name.getStyleClass().add("ade-start-session-title");
        name.setMinWidth(0);
        String place = AdeSessionList.folderName(r.projectFolder());
        String state = tr("ade.state." + stateKey(r.status()));
        String age = AgentCoordinator.relativeTimeLabel(r.updatedAt() / 1000, nowMillis / 1000);
        Label meta = new Label(tr("ade.start.session.meta", place, state, age));
        meta.getStyleClass().add("ade-start-session-meta");
        meta.setMinWidth(0);
        VBox words = new VBox(name, meta);
        words.setMinWidth(0);
        Label glyph = new Label(glyphOf(r.status()));
        // needs-you, not needsYou: the amber marks a wait, which the selector names (StyleColourGuardTest).
        glyph.getStyleClass()
                .addAll(
                        "ade-start-session-glyph",
                        "state-" + (r.status() == SessionRecord.Status.NEEDS_YOU ? "needs-you" : stateKey(r.status())));
        glyph.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = UiZoom.spacing(new HBox(glyph, words), 8);
        row.setAlignment(Pos.CENTER_LEFT);
        Button card = new Button();
        card.setGraphic(row);
        card.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        card.getStyleClass().addAll("flat", "ade-start-session");
        card.setMaxWidth(Double.MAX_VALUE);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setUserData(r.id());
        String said = tr("ade.start.session.accessible", AdeSessionList.titleOf(r), place, state, age);
        card.setAccessibleText(said);
        ControlNames.tip(card, said);
        card.setOnAction(e -> host.open(r));
        return card;
    }

    /** The {@code ade.state.*} key's last part for {@code s}. */
    private static String stateKey(SessionRecord.Status s) {
        return switch (s) {
            case NEEDS_YOU -> "needsYou";
            default -> s.name().toLowerCase(Locale.ROOT);
        };
    }

    /** The card's state glyph, in its words too (ACC-05): the sidebar rows' shapes. */
    private static String glyphOf(SessionRecord.Status s) {
        return switch (s) {
            case WORKING -> "◌";
            case NEEDS_YOU -> "⚠";
            case DONE -> "✓";
            case FAILED -> "×";
            case IDLE -> "○";
        };
    }

    // --- covering a session ----------------------------------------------------------------------------------------

    /**
     * Shows the screen over what {@code side} shows (an open session, called {@code sessionTitle}): its header, the
     * transcript and the composer go until Esc or Back puts them back ({@code then} runs after, the keyboard to the
     * composer), or a session is shown or started there.
     */
    void cover(BorderPane side, String sessionTitle, Runnable then) {
        if (side.getCenter() == this) {
            return;
        }
        Node top = side.getTop();
        Node centre = side.getCenter();
        Node bottom = side.getBottom();
        side.setTop(null);
        side.setBottom(null);
        side.setCenter(this);
        back.setText(tr("ade.start.back", sessionTitle));
        ControlNames.tip(back, tr("ade.start.back.tip"));
        back.setVisible(true);
        goBack = () -> {
            if (side.getCenter() == this) {
                side.setTop(top);
                side.setCenter(centre);
                side.setBottom(bottom);
                then.run();
            }
        };
    }

    /** The screen shows as the side's own (no session there): nothing to go back to. */
    void uncover() {
        goBack = null;
        back.setVisible(false);
    }

    /** Puts back what the screen covers, when it covers something (Esc, Back). */
    void goBack() {
        Runnable r = goBack;
        uncover();
        if (r != null) {
            r.run();
        }
    }

    /** Whether the screen covers a session (Esc goes back to it). */
    boolean covering() {
        return goBack != null;
    }

    /** Puts the keyboard in the field, as New Session does. */
    void focusInput() {
        input.requestFocus();
        input.end();
    }

    /** The start's choices (tests). */
    AdeNewSessionDialog.StartModel model() {
        return model;
    }

    /** The card (tests). */
    VBox card() {
        return card;
    }

    /** Back to the covered session (tests). */
    Hyperlink backLink() {
        return back;
    }

    /** The session cards shown (tests): Needs you's first, then Recent sessions'. */
    List<Button> sessionCards() {
        List<Button> out = new ArrayList<>();
        for (VBox section : List.of(needsYou, recent)) {
            for (Node n : section.getChildren()) {
                if (n instanceof Button b) {
                    out.add(b);
                }
            }
        }
        return out;
    }

    /** The column of the title, the card and the sections (tests). */
    VBox column() {
        return column;
    }
}
