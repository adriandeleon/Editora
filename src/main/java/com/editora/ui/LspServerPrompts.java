package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import javafx.stage.Modality;

import com.editora.editor.UiZoom;
import com.editora.lsp.LspClientUi;
import com.editora.lsp.SpringBootLenses;
import org.eclipse.lsp4j.MessageType;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Asks the user what a language server asks ({@code window/showMessageRequest}, Metals' input box and quick
 * pick) and carries out the editor actions it requests ({@link LspCoordinator}'s, apart for its size). Every method runs on the FX thread and returns at
 * once; the dialog completes the answer when the user closes it.
 */
final class LspServerPrompts implements LspClientUi {

    /** Opens {@code file} at a 0-based line and column. */
    @FunctionalInterface
    interface Opener {
        void open(@Nullable Path file, int line, int column);
    }

    private final CoordinatorHost host;
    private final Function<String, String> serverLabel;
    private final Opener openAndGoto;

    LspServerPrompts(CoordinatorHost host, Function<String, String> serverLabel, Opener openAndGoto) {
        this(host, serverLabel, openAndGoto, (file, lenses) -> {});
    }

    LspServerPrompts(
            CoordinatorHost host,
            Function<String, String> serverLabel,
            Opener openAndGoto,
            java.util.function.BiConsumer<Path, List<SpringBootLenses.Lens>> springBootLenses) {
        this.host = host;
        this.serverLabel = serverLabel;
        this.openAndGoto = openAndGoto;
        this.springBootLenses = springBootLenses;
    }

    /** Where the Spring Boot server's live notes go: the window's code lenses. */
    private final java.util.function.BiConsumer<Path, List<SpringBootLenses.Lens>> springBootLenses;

    @Override
    public void springBootLenses(Path file, List<SpringBootLenses.Lens> lenses) {
        springBootLenses.accept(file, lenses);
    }

    @Override
    public CompletableFuture<String> chooseAction(
            String serverId, MessageType type, String message, List<String> actions) {
        var answer = new CompletableFuture<String>();
        List<ButtonType> buttons = new ArrayList<>();
        for (String action : actions) {
            buttons.add(new ButtonType(action, ButtonBar.ButtonData.OTHER));
        }
        buttons.add(ButtonType.CLOSE);
        Alert alert = Dialogs.styled(new Alert(alertType(type), message, buttons.toArray(ButtonType[]::new)));
        alert.initOwner(host.window());
        alert.initModality(Modality.NONE); // the editor stays usable while it is asked
        alert.setTitle(serverLabel.apply(serverId));
        alert.setHeaderText(null);
        UiZoom.minWidth(alert.getDialogPane(), 480);
        Dialogs.show(
                alert,
                chosen -> answer.complete(chosen == null || chosen == ButtonType.CLOSE ? null : chosen.getText()));
        return answer;
    }

    @Override
    public CompletableFuture<String> inputBox(
            String serverId, @Nullable String prompt, @Nullable String value, @Nullable String placeHolder) {
        var answer = new CompletableFuture<String>();
        TextInputDialog dialog = Dialogs.styled(new TextInputDialog(value == null ? "" : value));
        dialog.initOwner(host.window());
        dialog.setTitle(serverLabel.apply(serverId));
        dialog.setHeaderText(prompt == null || prompt.isBlank() ? null : prompt);
        if (placeHolder != null) {
            dialog.getEditor().setPromptText(placeHolder);
        }
        Dialogs.show(dialog, answer::complete);
        return answer;
    }

    @Override
    public CompletableFuture<String> quickPick(String serverId, @Nullable String placeHolder, List<PickItem> items) {
        var answer = new CompletableFuture<String>();
        // The question goes in the title: as the field's placeholder it hid while the field had focus, so a
        // run of import choices asked nothing anyone could see.
        String question = placeHolder == null || placeHolder.isBlank() ? null : placeHolder;
        QuickOpen<PickItem> picker = new QuickOpen<>(
                question == null ? serverLabel.apply(serverId) : question + "  ·  " + serverLabel.apply(serverId),
                question == null ? tr("palette.setting.pick") : question,
                () -> items,
                PickItem::label,
                item -> item.description() == null ? "" : item.description(),
                chosen -> answer.complete(chosen == null ? null : chosen.id()));
        // No preview; the cancel hook is what tells the server the user chose nothing.
        picker.setPreview(item -> {}, () -> answer.complete(null));
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.window());
        // Cancelled: the request that asked has ended, so the question goes too.
        answer.whenComplete((value, error) -> {
            if (answer.isCancelled()) {
                Platform.runLater(picker::hide);
            }
        });
        return answer;
    }

    @Override
    public CompletableFuture<String> chooseImport(String serverId, String simpleName, int line, List<PickItem> items) {
        return quickPick(serverId, tr("picker.lsp.chooseImport", simpleName, line + 1), items);
    }

    @Override
    public void openLocation(String serverId, Path file, int line, int column) {
        openAndGoto.open(file, line, column);
    }

    @Override
    public boolean openExternal(String serverId, String url) {
        host.openExternalUrl(url);
        return true;
    }

    private Alert.AlertType alertType(MessageType type) {
        if (type == null) {
            return Alert.AlertType.INFORMATION;
        }
        return switch (type) {
            case Error -> Alert.AlertType.ERROR;
            case Warning -> Alert.AlertType.WARNING;
            default -> Alert.AlertType.INFORMATION;
        };
    }
}
