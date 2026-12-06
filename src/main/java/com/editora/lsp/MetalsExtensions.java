package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import com.editora.lsp.LanguageServerSession.MetalsInputBoxParams;
import com.editora.lsp.LanguageServerSession.MetalsInputBoxResult;
import com.editora.lsp.LanguageServerSession.MetalsQuickPickItem;
import com.editora.lsp.LanguageServerSession.MetalsQuickPickParams;
import com.editora.lsp.LanguageServerSession.MetalsQuickPickResult;
import com.editora.lsp.LanguageServerSession.MetalsStatus;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.Location;
import org.jspecify.annotations.Nullable;

/**
 * What a {@link LanguageServerSession} does with Metals' client extensions
 * (scalameta.org/metals/docs/integrations/new-editor): its status item, the client commands it asks for and its
 * input box and quick pick, and whether its status item is spinning. The session's annotated endpoint methods hand
 * them here, whichever server sent them.
 */
final class MetalsExtensions {

    /** The session's own logger: what the Debug Log shows of a session stays under one name. */
    private static final Logger LOG = Logger.getLogger(LanguageServerSession.class.getName());

    private final LanguageServerSession session;

    /** Whether Metals' status item is spinning: its work began and has not ended. */
    private volatile boolean metalsSpinning;

    MetalsExtensions(LanguageServerSession session) {
        this.session = session;
    }

    /** A new process started: the last one's status item went with it. */
    void processStarted() {
        metalsSpinning = false;
    }

    /** See {@link #metalsSpinning}. */
    boolean spinning() {
        return metalsSpinning;
    }

    /**
     * {@code metals/status}: Metals' status-bar text. A spinning item (an import, a compile) is progress — the
     * loading bar runs until Metals hides it or replaces it with text that does not spin; any other text is a
     * status message. Metals updates one item, so its work is one progress however often the spinning text
     * changes: each change was a new Begin, ended by one hide, and the ready line never came.
     */
    void status(MetalsStatus status) {
        MetalsStatusView view = MetalsStatusView.of(status);
        if (view == null) {
            return;
        }
        switch (view.type()) {
            case "Progress" -> {
                if (metalsSpinning) {
                    session.status("ProgressReport", view.text()); // the same work, a new step
                } else {
                    metalsSpinning = true;
                    session.status("Progress", view.text());
                }
            }
            case "ProgressEnd" -> {
                if (metalsSpinning) {
                    metalsSpinning = false;
                    session.status("ProgressEnd", null);
                }
            }
            default -> {
                session.status(view.type(), view.text()); // "Build imported": said, then the work it ends is over
                if (metalsSpinning) {
                    metalsSpinning = false;
                    session.status("ProgressEnd", null);
                }
            }
        }
    }

    /**
     * {@code metals/executeClientCommand}: an action Metals asks the editor for. Opening a location is carried
     * out; every other command (its tree views, doctor page, run lenses, focusing diagnostics) is ignored, as the
     * protocol allows a client that does not know one.
     */
    void executeClientCommand(@Nullable ExecuteCommandParams params) {
        LspClientUi ui = session.clientUi();
        if (ui == null || session.isDisposed() || params == null || params.getCommand() == null) {
            return;
        }
        String serverId = session.serverId();
        switch (params.getCommand()) {
            case "metals-goto-location" -> {
                Location at = firstArgument(params, Location.class);
                if (at != null && at.getUri() != null && at.getRange() != null) {
                    Path file = DocumentUris.toPath(session.keyOfWire(at.getUri()));
                    if (file != null) {
                        ui.openLocation(
                                serverId,
                                file,
                                at.getRange().getStart().getLine(),
                                at.getRange().getStart().getCharacter());
                    }
                }
            }
            default -> LOG.fine(() -> "[" + serverId + "] client command not handled: " + params.getCommand());
        }
    }

    /** {@code metals/inputBox}: a line of text from the user, or {@code cancelled}. */
    CompletableFuture<MetalsInputBoxResult> inputBox(@Nullable MetalsInputBoxParams params) {
        LspClientUi ui = session.clientUi();
        if (ui == null || session.isDisposed() || params == null) {
            return CompletableFuture.completedFuture(MetalsInputBoxResult.cancel());
        }
        return ui.inputBox(session.serverId(), params.prompt, params.value, params.placeHolder)
                .handle((value, error) -> value == null || error != null
                        ? MetalsInputBoxResult.cancel()
                        : MetalsInputBoxResult.of(value));
    }

    /** {@code metals/quickPick}: one of the offered items, by id, or {@code cancelled}. */
    CompletableFuture<MetalsQuickPickResult> quickPick(@Nullable MetalsQuickPickParams params) {
        LspClientUi ui = session.clientUi();
        if (ui == null || session.isDisposed() || params == null || params.items == null || params.items.isEmpty()) {
            return CompletableFuture.completedFuture(MetalsQuickPickResult.cancel());
        }
        List<LspClientUi.PickItem> items = new ArrayList<>();
        for (MetalsQuickPickItem item : params.items) {
            if (item != null && item.id != null) {
                items.add(new LspClientUi.PickItem(
                        item.id, item.label == null ? item.id : item.label, item.description, item.detail));
            }
        }
        return ui.quickPick(session.serverId(), params.placeHolder, List.copyOf(items))
                .handle((id, error) ->
                        id == null || error != null ? MetalsQuickPickResult.cancel() : MetalsQuickPickResult.of(id));
    }

    /** The first argument of a client command read as {@code type} (lsp4j hands it over as raw JSON), or null. */
    private static <T> @Nullable T firstArgument(ExecuteCommandParams params, Class<T> type) {
        if (params.getArguments() == null || params.getArguments().isEmpty()) {
            return null;
        }
        try {
            return LanguageServerSession.LSP_GSON.fromJson(
                    LanguageServerSession.LSP_GSON.toJsonTree(
                            params.getArguments().get(0)),
                    type);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
