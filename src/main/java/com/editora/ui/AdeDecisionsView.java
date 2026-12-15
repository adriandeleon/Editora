package com.editora.ui;

import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.SessionContinuity;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Plan pane's Decisions (H9 of docs/ade-harness-wants.md; docs/ade-side-panes.md, "Plan"): what the user decided
 * in the shown session, oldest first, one row each: where it came from (answered, plan approved, pinned, …), what it
 * says, and × to take it out. The agent is sent the list once after each compaction. Hidden while the list is empty,
 * so a pane with nothing to show stays its one sentence (V9). FX thread.
 */
final class AdeDecisionsView {

    private final VBox root;
    private final Label head = new Label();
    private final VBox rows = new VBox();

    private @Nullable AdeDecisions decisions;
    private @Nullable String chatId;
    private Runnable unlisten = () -> {};
    private List<SessionContinuity.Decision> shown = List.of();

    AdeDecisionsView() {
        head.getStyleClass().add("ade-decisions-head");
        head.setWrapText(true);
        ControlNames.tip(head, tr("ade.decisions.tip"));
        UiZoom.spacing(rows, 4);
        root = UiZoom.spacing(new VBox(head, rows), 4);
        root.getStyleClass().add("ade-decisions");
        root.setAccessibleRole(AccessibleRole.LIST_VIEW);
        AdeFolderPane.shown(root, false);
    }

    Region view() {
        return root;
    }

    /** Shows the decisions {@code kept} holds (null: none), following each change of them. */
    void setDecisions(@Nullable AdeDecisions kept) {
        unlisten.run();
        unlisten = () -> {};
        decisions = kept;
        if (kept != null) {
            unlisten = kept.listen(id -> {
                if (id.equals(chatId)) {
                    show(kept.of(id).decisions());
                }
            });
        }
        refresh();
    }

    /** Shows chat {@code id}'s decisions (null: no chat), read first when they were not yet. */
    void follow(@Nullable String id) {
        if (java.util.Objects.equals(id, chatId)) {
            return;
        }
        chatId = id;
        refresh();
    }

    /** Stops following the decisions (the window closed). */
    void dispose() {
        unlisten.run();
        unlisten = () -> {};
        chatId = null;
        show(List.of());
    }

    /** The decisions shown, oldest first (tests). */
    List<SessionContinuity.Decision> shown() {
        return shown;
    }

    private void refresh() {
        AdeDecisions kept = decisions;
        String id = chatId;
        if (kept == null || id == null) {
            show(List.of());
            return;
        }
        show(kept.of(id).decisions());
        kept.load(id, c -> {
            if (id.equals(chatId)) {
                show(c.decisions());
            }
        });
    }

    private void show(List<SessionContinuity.Decision> list) {
        if (list.equals(shown)) {
            return;
        }
        shown = list;
        head.setText(tr("ade.decisions.head", list.size()));
        rows.getChildren().clear();
        for (SessionContinuity.Decision d : list) {
            rows.getChildren().add(row(d));
        }
        AdeFolderPane.shown(root, !list.isEmpty());
    }

    private HBox row(SessionContinuity.Decision d) {
        Label kind = new Label(kindText(d.kind()));
        kind.getStyleClass().add("ade-decision-kind");
        kind.setMinWidth(Region.USE_PREF_SIZE);
        Label text = new Label(d.text());
        text.getStyleClass().add("ade-decision-text");
        text.setWrapText(true);
        text.setMinWidth(0);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        Button remove = Icons.button(Icons.closeSmall(), tr("ade.decisions.remove"), () -> {
            AdeDecisions kept = decisions;
            String id = chatId;
            if (kept != null && id != null) {
                kept.remove(id, d);
            }
        });
        remove.getStyleClass().add("ade-decision-remove");
        HBox row = UiZoom.spacing(new HBox(kind, text, remove), 6);
        row.setAlignment(Pos.TOP_LEFT);
        row.getStyleClass().add("ade-decision");
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(kindText(d.kind()) + ": " + d.text());
        return row;
    }

    /** The word a row starts with: where the decision came from. */
    static String kindText(SessionContinuity.Kind kind) {
        return tr(
                switch (kind) {
                    case ANSWER -> "ade.decisions.kind.answer";
                    case PLAN_APPROVED -> "ade.decisions.kind.planApproved";
                    case PLAN_REJECTED -> "ade.decisions.kind.planRejected";
                    case ALLOWED -> "ade.decisions.kind.allowed";
                    case REFUSED -> "ade.decisions.kind.refused";
                    case PINNED -> "ade.decisions.kind.pinned";
                });
    }
}
