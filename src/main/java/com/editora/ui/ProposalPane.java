package com.editora.ui;

import java.util.concurrent.CompletableFuture;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An agent's proposed edit of one buffer (the MCP {@code propose_edit} tool), as a tab: a bar that names the agent and
 * the file, the agent's reason, a field for the user's own reason, Accept and Reject, over a read-only diff of the
 * buffer's text before and after. Edit swaps the diff for an editor of the proposed text, so the user can change it
 * before Accept. The decision completes {@link #decided()} once; the tab is closed then (by its
 * opener). Closing the tab is a rejection without a reason.
 */
final class ProposalPane implements TabContent {

    /** What the user decided: {@code accepted}, or rejected with a {@code reason} (may be empty), or no answer in time. */
    record Decision(
            boolean accepted,
            boolean timedOut,
            String reason,
            boolean closedByAgent,
            @Nullable String edited) {
        Decision(boolean accepted, boolean timedOut, String reason) {
            this(accepted, timedOut, reason, false, null);
        }

        Decision(boolean accepted, boolean timedOut, String reason, boolean closedByAgent) {
            this(accepted, timedOut, reason, closedByAgent, null);
        }

        /** Accepted as the user changed it: {@code text} instead of what the agent proposed. */
        static Decision acceptEdited(String text) {
            return new Decision(true, false, "", false, text);
        }

        static Decision accept() {
            return new Decision(true, false, "");
        }

        static Decision reject(String reason) {
            return new Decision(false, false, reason == null ? "" : reason.strip());
        }

        static Decision timeout() {
            return new Decision(false, true, "");
        }

        /** The agent closed the proposal itself (it was answered elsewhere, such as in Claude Code's own prompt). */
        static Decision agentClosed() {
            return new Decision(false, false, "", true);
        }
    }

    private final BorderPane root = new BorderPane();
    private final String title;
    private final DiffViewerPane diff;
    private final CompletableFuture<Decision> decided;
    private final TextField reasonField = new TextField();
    private final Button acceptButton = new Button(tr("mcp.proposal.accept"));
    private final Button rejectButton = new Button(tr("mcp.proposal.reject"));
    private final Button editButton = new Button(tr("mcp.proposal.edit"));
    private final String proposed;
    private final TextArea editor = new TextArea();
    private final Label editedNote = new Label(tr("mcp.proposal.editedNote"));

    ProposalPane(
            String fileName,
            String agent,
            @Nullable String why,
            DiffViewerPane diff,
            String proposed,
            CompletableFuture<Decision> decided) {
        this.proposed = proposed;
        this.title = tr("mcp.proposal.title", fileName);
        this.diff = diff;
        this.decided = decided;
        Label lead = new Label(tr("mcp.proposal.lead", agent, fileName));
        lead.getStyleClass().add("proposal-banner-lead");
        lead.setWrapText(true);
        VBox text = new VBox(lead);
        if (why != null && !why.isBlank()) {
            Label reason = new Label(why.strip());
            reason.getStyleClass().add("proposal-banner-text");
            reason.setWrapText(true);
            text.getChildren().add(reason);
        }
        UiZoom.spacing(text, 2);
        reasonField.setPromptText(tr("mcp.proposal.reasonPrompt"));
        reasonField.setAccessibleText(tr("mcp.proposal.reasonPrompt"));
        reasonField.setOnAction(e -> reject());
        HBox.setHgrow(reasonField, Priority.ALWAYS);
        acceptButton.getStyleClass().add("accent");
        acceptButton.setDefaultButton(false);
        acceptButton.setOnAction(e -> accept());
        rejectButton.setOnAction(e -> reject());
        editButton.setOnAction(e -> setEditing(!editing()));
        editor.getStyleClass().add("proposal-editor");
        editor.setAccessibleText(tr("mcp.proposal.editorName"));
        editor.setText(proposed);
        editedNote.getStyleClass().add("proposal-banner-text");
        editedNote.setWrapText(true);
        editedNote.setVisible(false);
        editedNote.setManaged(false);
        editor.textProperty().addListener((o, was, now) -> {
            editedNote.setVisible(edited() != null);
            editedNote.setManaged(edited() != null);
        });
        text.getChildren().add(editedNote);
        HBox actions = UiZoom.spacing(new HBox(reasonField, editButton, rejectButton, acceptButton), 6);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox bar = UiZoom.spacing(new VBox(text, actions), 6);
        bar.getStyleClass().add("proposal-banner");
        UiZoom.padding(bar, 8);
        root.setTop(bar);
        root.setCenter(diff.node());
        decided.whenComplete((d, err) -> Platform.runLater(() -> {
            acceptButton.setDisable(true);
            rejectButton.setDisable(true);
            reasonField.setDisable(true);
            editButton.setDisable(true);
            editor.setEditable(false);
        }));
    }

    /** Applies the edit (as changed in the editor, when it was): the window's bridge does, once it hears this. */
    void accept() {
        String changed = edited();
        decided.complete(changed == null ? Decision.accept() : Decision.acceptEdited(changed));
    }

    /** Whether the proposed text is shown in the editor instead of the diff. */
    boolean editing() {
        return root.getCenter() == editor;
    }

    /**
     * Shows the proposed text in an editor (so it can be changed before Accept), or the diff again. The diff shows
     * the agent's proposal; a note above says when Accept applies your changed text instead.
     */
    void setEditing(boolean on) {
        root.setCenter(on ? editor : diff.node());
        editButton.setText(tr(on ? "mcp.proposal.showDiff" : "mcp.proposal.edit"));
        if (on) {
            editor.requestFocus();
        }
    }

    /** The text as changed in the editor, or null when it is the agent's proposal unchanged. */
    @Nullable
    String edited() {
        String now = editor.getText();
        return now.equals(proposed) ? null : now;
    }

    TextArea editor() {
        return editor;
    }

    /** Turns the edit down, with what the reason field says. */
    void reject() {
        decided.complete(Decision.reject(reasonField.getText()));
    }

    /** The tab went away undecided: a rejection without a reason. */
    void closed() {
        decided.complete(Decision.reject(""));
    }

    /** The window showing it closes: rejected, saying why, so the agent is not left waiting for a tab that is gone. */
    void windowClosed() {
        decided.complete(Decision.reject(WINDOW_CLOSED));
    }

    /** The reason an agent is given when the proposal's window closed before the user answered. */
    static final String WINDOW_CLOSED = "The editor window showing the proposal was closed before the user answered.";

    CompletableFuture<Decision> decided() {
        return decided;
    }

    DiffViewerPane diff() {
        return diff;
    }

    TextField reasonField() {
        return reasonField;
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public String title() {
        return title;
    }
}
