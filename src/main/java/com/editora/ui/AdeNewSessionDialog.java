package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.editora.agent.AcpAgentRegistry;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's New session dialog (docs/ade-ui-design.md, screen 5): the project folder the chat works in, whether it
 * gets a worktree of its own, the agent it talks to, the model and mode it starts in, and an optional first prompt,
 * sent as the chat starts. Enter
 * starts, in First prompt too (Ctrl+Enter as well; Shift+Enter adds a line there, as in the composer), Esc cancels,
 * Space flips the worktree switch when it has the focus (KBD-18).
 *
 * <p>The worktree row ({@link AdeWorktreeChoice}) shows only for a folder in a Git repository, set as the project's
 * last session chose, on for a project with none (decision 3 of docs/ade-plan.md): the chat then works on a branch
 * {@code agent/<name>} of its own, cut from the base (docs/ade-worktrees.md). The name comes from the first prompt
 * unless one is typed; the base is the branch the project has checked out unless one is typed.
 *
 * <p>The Model and Mode rows offer what the agent offered when it last ran in the ADE (an agent's lists are known only
 * after {@code session/new}; the Claude Code CLI's modes before it ever ran), after the agent's own default; each is
 * set as the agent's last choice here was ({@link AdeAgentChoices#offer}). The chat's agent is put in them right after
 * its session opens, before the first prompt (docs/ade-sessions.md, "Mode and model"). FX thread.
 */
final class AdeNewSessionDialog {

    /**
     * What the user asked for: {@code folder} null for a chat with no project (it gets a private folder);
     * {@code worktree} whether the chat gets a worktree of its own, on {@code agent/<branchName>} ({@code branchName}
     * blank: named from the prompt), cut from {@code baseBranch} (blank: the branch the project has checked out).
     */
    record Request(
            @Nullable Path folder,
            AcpAgentRegistry.AgentDef agent,
            String prompt,
            boolean worktree,
            String branchName,
            String baseBranch,
            @Nullable String model,
            @Nullable String mode) {

        /** A chat that starts in the agent's own model and mode. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName,
                String baseBranch) {
            this(folder, agent, prompt, worktree, branchName, baseBranch, null, null);
        }

        /** A chat in {@code folder} itself, with no worktree of its own. */
        Request(@Nullable Path folder, AcpAgentRegistry.AgentDef agent, String prompt) {
            this(folder, agent, prompt, false, "", "");
        }

        /** A chat with a worktree (or not) cut from the branch the project has checked out. */
        Request(
                @Nullable Path folder,
                AcpAgentRegistry.AgentDef agent,
                String prompt,
                boolean worktree,
                String branchName) {
            this(folder, agent, prompt, worktree, branchName, "");
        }
    }

    /**
     * What the dialog offers for one agent: the models and modes it last offered, and the ones its last new session
     * started in (null: the agent's default).
     */
    record Offer(
            List<AdeAgentChoices.Option> models,
            @Nullable String model,
            List<AdeAgentChoices.Option> modes,
            @Nullable String mode) {

        /** Nothing known: only the agent's own default. */
        static final Offer NONE = new Offer(List.of(), null, List.of(), null);
    }

    private AdeNewSessionDialog() {}

    /**
     * Asks, over {@code owner}, for a new chat: {@code folders} are offered (the first is preselected; none means no
     * project), {@code agent} is preselected; {@code remembered} gives the worktree row of a project as its sessions
     * left it; {@code offers} the models and modes each agent offers. Empty when cancelled.
     */
    static Optional<Request> ask(
            @Nullable Window owner,
            List<Path> folders,
            AcpAgentRegistry.AgentDef agent,
            java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
            java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers) {
        Dialog<Request> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.newSession.title"));
        dialog.setHeaderText(null);
        ButtonType start = new ButtonType(tr("ade.newSession.start"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(start, Dialogs.cancel());
        Form form = new Form(
                folders,
                agent,
                remembered,
                offers,
                () -> dialog.getDialogPane().getScene().getWindow());
        dialog.getDialogPane().setContent(form.grid);
        dialog.setOnShown(e -> form.folder.requestFocus());
        Node startButton = dialog.getDialogPane().lookupButton(start);
        startButton.disableProperty().bind(form.notAFolder.visibleProperty());
        form.onStart = () -> {
            if (startButton instanceof Button b && !b.isDisabled()) {
                b.fire();
            }
        };
        dialog.setResultConverter(button -> {
            if (button != start || !isFolderOrBlank(form.folder.getEditor().getText())) {
                return null; // cancelled, or Start pressed past its disabled state: nothing starts
            }
            return form.request();
        });
        return Dialogs.showAndWait(dialog);
    }

    /** The dialog's fields, and the request they make: built apart from the dialog, so a test can fill them. */
    static final class Form {
        final GridPane grid = Dialogs.labelColumn(new GridPane());
        final ComboBox<String> folder = new ComboBox<>();
        final ComboBox<AcpAgentRegistry.AgentDef> agents = new ComboBox<>();
        /** The model the chat starts with: the agent's default first, then what the agent last offered. */
        final ComboBox<AdeAgentChoices.Option> models = new ComboBox<>();
        /** The mode the chat starts in, as {@link #models}; a mode that skips approval prompts says so. */
        final ComboBox<AdeAgentChoices.Option> modes = new ComboBox<>();

        final TextArea prompt = new TextArea();
        /** Says a typed path is not a folder; shown, it disables Start (ADE review 2026-12, L5). */
        final Label notAFolder = new Label();
        /** Where the chat runs: the worktree switch, its name and base; hidden for a folder with no Git. */
        final AdeWorktreeChoice tree;

        /** Start, as Enter in First prompt runs it: the dialog's Start button. */
        Runnable onStart = () -> {};

        private final AcpAgentRegistry.AgentDef agent;
        private final java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers;

        /**
         * How much taller the window is than its scene, read at the first {@link #refit}: a scene follows its window's
         * new height a pulse later, so a second flip within that pulse would read it wrong.
         */
        private double frame = Double.NaN;

        /** A form offering only each agent's default model and mode. */
        Form(
                List<Path> folders,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Supplier<Window> owner) {
            this(folders, agent, remembered, a -> Offer.NONE, owner);
        }

        Form(
                List<Path> folders,
                AcpAgentRegistry.AgentDef agent,
                java.util.function.Function<Path, AdeWorktreeChoice.Remembered> remembered,
                java.util.function.Function<AcpAgentRegistry.AgentDef, Offer> offers,
                java.util.function.Supplier<Window> owner) {
            this.tree = new AdeWorktreeChoice(remembered);
            this.agent = agent;
            this.offers = offers;
            folder.setEditable(true);
            folder.setPromptText(tr("ade.newSession.noProject"));
            for (Path p : folders) {
                folder.getItems().add(p.toString());
            }
            if (!folders.isEmpty()) {
                folder.setValue(folders.get(0).toString());
                folder.getEditor().setText(folder.getValue()); // what Start reads, before the box is ever drawn
            }
            folder.setMaxWidth(Double.MAX_VALUE);
            folder.setAccessibleText(tr("ade.newSession.project"));
            Button browse = new Button(tr("ade.newSession.browse"));
            browse.setOnAction(e -> {
                DirectoryChooser chooser = new DirectoryChooser();
                chooser.setTitle(tr("ade.newSession.project"));
                File picked = chooser.showDialog(owner.get());
                if (picked != null) {
                    folder.setValue(picked.getAbsolutePath());
                }
            });
            browse.setMinWidth(Region.USE_PREF_SIZE); // the folder box gives up the room, not "B…" (W2)
            HBox folderRow = UiZoom.spacing(new HBox(folder, browse), 6);
            HBox.setHgrow(folder, Priority.ALWAYS);

            agents.getItems().setAll(AcpAgentRegistry.all());
            agents.setValue(agent);
            agents.setConverter(new StringConverter<>() {
                @Override
                public String toString(AcpAgentRegistry.@Nullable AgentDef def) {
                    return def == null ? "" : def.displayName();
                }

                @Override
                public AcpAgentRegistry.@Nullable AgentDef fromString(String text) {
                    return null;
                }
            });
            agents.setMaxWidth(Double.MAX_VALUE);
            agents.setAccessibleText(tr("ade.newSession.agent"));

            models.setConverter(choiceNames(false));
            models.setMaxWidth(Double.MAX_VALUE);
            models.setAccessibleText(tr("ade.newSession.model"));
            modes.setConverter(choiceNames(true));
            modes.setMaxWidth(Double.MAX_VALUE);
            modes.setAccessibleText(tr("ade.newSession.mode"));
            offer(agent);
            agents.valueProperty().addListener((o, was, now) -> offer(now == null ? agent : now));

            prompt.setPromptText(tr("ade.newSession.promptHint"));
            prompt.setPrefRowCount(4);
            prompt.setWrapText(true);
            prompt.setAccessibleText(tr("ade.newSession.prompt"));
            // A TextArea takes Enter for a new line, so the dialog's default button never saw it (M6 smoke S5).
            prompt.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() != KeyCode.ENTER || e.isAltDown()) {
                    return;
                }
                e.consume();
                if (e.isShiftDown() && !e.isShortcutDown()) {
                    prompt.replaceSelection("\n");
                } else {
                    onStart.run();
                }
            });

            Label treeLabel = label(tr("ade.newSession.worktree"), tree.worktree);
            treeLabel.visibleProperty().bind(tree.row.visibleProperty());
            treeLabel.managedProperty().bind(tree.row.managedProperty());
            // A typed path that is not a folder is said at once and Start waits: it never becomes a private folder
            // without a word (ADE review 2026-12, L5).
            notAFolder.getStyleClass().add("ade-new-session-error");
            notAFolder.setWrapText(true);
            notAFolder.managedProperty().bind(notAFolder.visibleProperty());
            Runnable gitOnly = () -> {
                String typed = folder.getEditor().getText();
                boolean bad = !isFolderOrBlank(typed);
                notAFolder.setText(bad ? tr("ade.newSession.notAFolder", typed.strip()) : "");
                notAFolder.setVisible(bad);
                tree.folder(folderOf(typed));
            };
            folder.getEditor().textProperty().addListener((o, was, now) -> gitOnly.run());
            folder.valueProperty().addListener((o, was, now) -> gitOnly.run());
            gitOnly.run();

            grid.addRow(0, label(tr("ade.newSession.project"), folder), folderRow);
            grid.add(notAFolder, 1, 1);
            grid.addRow(2, treeLabel, tree.row);
            grid.add(tree.hint, 1, 3);
            grid.addRow(4, label(tr("ade.newSession.agent"), agents), agents);
            grid.addRow(5, label(tr("ade.newSession.model"), models), models);
            grid.addRow(6, label(tr("ade.newSession.mode"), modes), modes);
            grid.addRow(7, label(tr("ade.newSession.prompt"), prompt), prompt);
            GridPane.setHgrow(folderRow, Priority.ALWAYS);
            GridPane.setHgrow(agents, Priority.ALWAYS);
            GridPane.setHgrow(models, Priority.ALWAYS);
            GridPane.setHgrow(modes, Priority.ALWAYS);
            GridPane.setHgrow(prompt, Priority.ALWAYS);
            UiZoom.gaps(grid, 10, 8);
            UiZoom.prefWidth(grid, 520);
            UiZoom.padding(grid, 4, 12, 0, 12); // the labels sat on the dialog's left edge on Windows (W2)
            // The worktree row, its hint and the not-a-folder line come and go: the window fits them each time. It
            // kept the size it opened at, so the hint was cut to one line when the switch went on and left an empty
            // band when it went off (Linux re-check 2026-12-10, N2).
            javafx.beans.value.ChangeListener<Boolean> refit = (o, was, now) -> refit();
            tree.row.visibleProperty().addListener(refit);
            tree.hint.visibleProperty().addListener(refit);
            notAFolder.visibleProperty().addListener(refit);
        }

        /**
         * Makes the dialog's window as tall as its content at the width it has, when it shows. Not
         * {@code sizeToScene()}: that asks the content's height for no width in particular, and the wrapped hint then
         * got two lines of the three it needs at the dialog's width, so it stayed cut.
         */
        private void refit() {
            javafx.scene.Scene scene = grid.getScene();
            Window w = scene == null ? null : scene.getWindow();
            if (w == null || !w.isShowing()) {
                return;
            }
            if (Double.isNaN(frame)) {
                frame = w.getHeight() - scene.getHeight(); // the window's own decorations, read while it is settled
            }
            w.setHeight(Math.ceil(scene.getRoot().prefHeight(scene.getWidth()) + frame));
        }

        /**
         * Fills the Model and Mode rows with what {@code def} offers, each set as its last new session started; a
         * remembered choice the agent no longer lists is kept, by its id, so the session's start can say it is gone.
         */
        private void offer(AcpAgentRegistry.AgentDef def) {
            Offer o = offers.apply(def);
            fill(models, o.models(), o.model());
            fill(modes, o.modes(), o.mode());
        }

        private static void fill(
                ComboBox<AdeAgentChoices.Option> box, List<AdeAgentChoices.Option> known, @Nullable String chosen) {
            List<AdeAgentChoices.Option> items = AdeAgentChoices.withDefault(known);
            if (chosen != null && items.stream().noneMatch(i -> i.id().equals(chosen))) {
                items.add(new AdeAgentChoices.Option(chosen, chosen, ""));
            }
            box.getItems().setAll(items);
            String id = chosen == null ? "" : chosen;
            box.setValue(
                    items.stream().filter(i -> i.id().equals(id)).findFirst().orElse(items.getFirst()));
        }

        /** A choice's name in the box; a mode that skips approval prompts is marked so (ACC-05: not by colour). */
        private static StringConverter<AdeAgentChoices.Option> choiceNames(boolean mode) {
            return new StringConverter<>() {
                @Override
                public String toString(AdeAgentChoices.@Nullable Option o) {
                    if (o == null) {
                        return "";
                    }
                    return mode && AdeAgentChoices.risky(o.id()) ? tr("ade.choice.riskyItem", o.name()) : o.name();
                }

                @Override
                public AdeAgentChoices.@Nullable Option fromString(String text) {
                    return null;
                }
            };
        }

        /** What the fields ask for: a worktree only for a folder in a Git repository, with the switch on. */
        Request request() {
            AcpAgentRegistry.AgentDef def = agents.getValue() == null ? agent : agents.getValue();
            Path picked = folderOf(folder.getEditor().getText());
            return new Request(
                    picked,
                    def,
                    prompt.getText().strip(),
                    tree.wanted(picked),
                    tree.branchName(),
                    tree.baseBranch(),
                    chosen(models),
                    chosen(modes));
        }

        /** The box's choice, or null for the agent's default. */
        private static @Nullable String chosen(ComboBox<AdeAgentChoices.Option> box) {
            AdeAgentChoices.Option o = box.getValue();
            return o == null || o.id().isEmpty() ? null : o.id();
        }
    }

    /** Whether {@code text} names a folder, or nothing (no project). Pure but for the disk check. */
    static boolean isFolderOrBlank(@Nullable String text) {
        return text == null || text.isBlank() || folderOf(text) != null;
    }

    /** The folder typed or picked, or {@code null} for none (blank, or not a folder). Pure but for the disk check. */
    static @Nullable Path folderOf(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            Path p = Path.of(text.strip()).toAbsolutePath().normalize();
            return Files.isDirectory(p) ? p : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Label label(String text, javafx.scene.Node field) {
        Label l = new Label(text);
        l.setLabelFor(field);
        return l;
    }
}
