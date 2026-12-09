package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.editora.agent.AcpAgentRegistry;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's New session dialog (docs/ade-ui-design.md, screen 5): the project folder the chat works in, the agent it
 * talks to, and an optional first prompt, sent as the chat starts. Enter starts, Esc cancels. The worktree switch,
 * model and approval mode of the design come with milestone M5. FX thread.
 */
final class AdeNewSessionDialog {

    /** What the user asked for: {@code folder} null for a chat with no project (it gets a private folder). */
    record Request(@Nullable Path folder, AcpAgentRegistry.AgentDef agent, String prompt) {}

    private AdeNewSessionDialog() {}

    /**
     * Asks, over {@code owner}, for a new chat: {@code folders} are offered (the first is preselected; none means no
     * project), {@code agent} is preselected. Empty when cancelled.
     */
    static Optional<Request> ask(@Nullable Window owner, List<Path> folders, AcpAgentRegistry.AgentDef agent) {
        Dialog<Request> dialog = Dialogs.styled(new Dialog<>());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.newSession.title"));
        dialog.setHeaderText(null);
        ButtonType start = new ButtonType(tr("ade.newSession.start"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(start, Dialogs.cancel());

        ComboBox<String> folder = new ComboBox<>();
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
            File picked = chooser.showDialog(dialog.getDialogPane().getScene().getWindow());
            if (picked != null) {
                folder.setValue(picked.getAbsolutePath());
            }
        });
        HBox folderRow = UiZoom.spacing(new HBox(folder, browse), 6);
        HBox.setHgrow(folder, Priority.ALWAYS);

        ComboBox<AcpAgentRegistry.AgentDef> agents = new ComboBox<>();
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

        TextArea prompt = new TextArea();
        prompt.setPromptText(tr("ade.newSession.promptHint"));
        prompt.setPrefRowCount(4);
        prompt.setWrapText(true);
        prompt.setAccessibleText(tr("ade.newSession.prompt"));

        // A typed path that is not a folder is said at once and Start waits: it never becomes a private folder without
        // a word (ADE review 2026-12, L5).
        Label notAFolder = new Label();
        notAFolder.getStyleClass().add("ade-new-session-error");
        notAFolder.setWrapText(true);
        notAFolder.managedProperty().bind(notAFolder.visibleProperty());
        Runnable check = () -> {
            String typed = folder.getEditor().getText();
            boolean bad = !isFolderOrBlank(typed);
            notAFolder.setText(bad ? tr("ade.newSession.notAFolder", typed.strip()) : "");
            notAFolder.setVisible(bad);
            dialog.getDialogPane().lookupButton(start).setDisable(bad);
        };
        folder.getEditor().textProperty().addListener((o, was, now) -> check.run());
        folder.valueProperty().addListener((o, was, now) -> check.run());

        GridPane grid = Dialogs.labelColumn(new GridPane());
        grid.addRow(0, label(tr("ade.newSession.project"), folder), folderRow);
        grid.add(notAFolder, 1, 1);
        grid.addRow(2, label(tr("ade.newSession.agent"), agents), agents);
        grid.addRow(3, label(tr("ade.newSession.prompt"), prompt), prompt);
        GridPane.setHgrow(folderRow, Priority.ALWAYS);
        GridPane.setHgrow(agents, Priority.ALWAYS);
        GridPane.setHgrow(prompt, Priority.ALWAYS);
        UiZoom.gaps(grid, 10, 8);
        UiZoom.prefWidth(grid, 520);
        dialog.getDialogPane().setContent(grid);
        dialog.setOnShown(e -> folder.requestFocus());
        check.run();

        dialog.setResultConverter(button -> {
            if (button != start || !isFolderOrBlank(folder.getEditor().getText())) {
                return null; // cancelled, or Start pressed past its disabled state: nothing starts
            }
            AcpAgentRegistry.AgentDef def = agents.getValue() == null ? agent : agents.getValue();
            return new Request(
                    folderOf(folder.getEditor().getText()),
                    def,
                    prompt.getText().strip());
        });
        return Dialogs.showAndWait(dialog);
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
