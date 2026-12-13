package com.editora.ui;

import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The card a side session leaves in its parent's transcript where it started (docs/ade-side-sessions.md, "Linked
 * side sessions"), as Claude Code Desktop shows a session it started: its title, its state as it is now (working,
 * waiting on you, done, failed, idle, archived, deleted), its branch, and Open and Open beside. The state is read from
 * the catalog and drawn again when the catalog changes ({@link #show}), so the card is live while the parent is shown,
 * and right whenever it is shown again. Kept apart from {@link AdeTranscript}, which only places it. FX thread.
 */
final class AdeSideLinkCard {

    /** Each state the card can say, with its own style class. */
    enum State {
        WORKING,
        NEEDS_YOU,
        DONE,
        FAILED,
        IDLE,
        ARCHIVED,
        GONE,
        /** No window behind the transcript (a past chat's log): the card says only that it started. */
        UNKNOWN;

        String styleClass() {
            return "ade-side-link-" + name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    private AdeSideLinkCard() {}

    /** The state of side session {@code child} as the card says it; null: deleted. Pure. */
    static State stateOf(@Nullable SessionRecord child) {
        if (child == null) {
            return State.GONE;
        }
        if (child.archived()) {
            return State.ARCHIVED;
        }
        return switch (child.status()) {
            case WORKING -> State.WORKING;
            case NEEDS_YOU -> State.NEEDS_YOU;
            case DONE -> State.DONE;
            case FAILED -> State.FAILED;
            case IDLE -> State.IDLE;
        };
    }

    /** The state's words, led by its glyph so it is not colour alone (ACC-05); "" when not known. Pure. */
    static String stateText(State state) {
        return switch (state) {
            case WORKING, NEEDS_YOU, DONE, FAILED, IDLE -> {
                SessionRecord.Status s = SessionRecord.Status.valueOf(state.name());
                yield AdeSideNoteCard.glyph(s) + " "
                        + tr("ade.status." + s.name().toLowerCase(Locale.ROOT));
            }
            case ARCHIVED -> "▣ " + tr("ade.sideLink.archived");
            case GONE -> "⊘ " + tr("ade.sideLink.gone");
            case UNKNOWN -> "";
        };
    }

    /** {@code event} as one line, with the side session's state when known: Copy, the IDE panel, a screen reader. */
    static String line(TranscriptEvent.SideStarted event, State state) {
        String text = stateText(state);
        return text.isEmpty()
                ? tr("ade.sideLink.line", event.title())
                : tr("ade.sideLink.lineState", event.title(), text);
    }

    /**
     * The card for {@code event}, showing {@code child} (its record now; null when the catalog has it no more, or
     * {@code actions} is null and nothing can be read). {@code actions} null draws no buttons and no state.
     */
    static VBox build(
            TranscriptEvent.SideStarted event,
            AdeSideNoteCard.@Nullable Actions actions,
            @Nullable SessionRecord child) {
        Label glyph = new Label("⑂");
        glyph.getStyleClass().add("ade-box-glyph");
        Label title = new Label(tr("ade.sideNote.title", event.title()));
        title.getStyleClass().add("ade-box-title");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);
        Label status = new Label();
        status.getStyleClass().add("ade-side-link-status");
        status.setMinWidth(Region.USE_PREF_SIZE);
        HBox head = UiZoom.spacing(new HBox(glyph, title, status), 6);
        head.setAlignment(Pos.CENTER_LEFT);
        Label branch = new Label();
        branch.getStyleClass().add("ade-side-note-detail");
        branch.managedProperty().bind(branch.visibleProperty());
        VBox card = UiZoom.spacing(new VBox(head, branch), 4);
        card.getStyleClass().addAll("ade-side-note", "ade-side-link");
        if (actions != null) {
            HBox buttons = UiZoom.spacing(new HBox(), 6);
            buttons.getStyleClass().add("ade-side-note-actions");
            buttons.getChildren()
                    .addAll(
                            button("ade.sideNote.open", event, () -> actions.open(event.childId())),
                            button("ade.sideNote.openBeside", event, () -> actions.openBeside(event.childId())));
            card.getChildren().add(buttons);
        }
        card.setAccessibleRole(AccessibleRole.TEXT);
        show(card, event, actions == null ? State.UNKNOWN : stateOf(child), child);
        return card;
    }

    /**
     * Draws {@code state} on {@code card}, made by {@link #build}: its status, style class, branch and accessible
     * text. Nothing changes when it shows that state already, so a catalog change that is not this side session's
     * costs a lookup.
     */
    static void show(VBox card, TranscriptEvent.SideStarted event, State state, @Nullable SessionRecord child) {
        String stateClass = state.styleClass();
        String branchText =
                child == null || child.branch() == null || child.branch().isBlank() ? "" : "⎇ " + child.branch();
        if (card.getStyleClass().contains(stateClass)
                && card.lookup(".ade-side-note-detail") instanceof Label b
                && b.getText().equals(branchText)) {
            return;
        }
        card.getStyleClass().removeIf(c -> c.startsWith("ade-side-link-") && !c.equals("ade-side-link-status"));
        card.getStyleClass().add(stateClass);
        if (card.lookup(".ade-side-link-status") instanceof Label status) {
            status.setText(stateText(state));
        }
        if (card.lookup(".ade-side-note-detail") instanceof Label branch) {
            branch.setText(branchText);
            branch.setVisible(!branchText.isEmpty());
        }
        card.setAccessibleText(line(event, state));
        boolean gone = state == State.GONE;
        for (javafx.scene.Node b : card.lookupAll(".ade-side-note-actions .button")) {
            b.setDisable(gone); // a deleted side session has nothing to open
        }
    }

    /** The state {@code card} shows now (tests). */
    static State shown(VBox card) {
        for (State s : State.values()) {
            if (card.getStyleClass().contains(s.styleClass())) {
                return s;
            }
        }
        return State.UNKNOWN;
    }

    private static Button button(String key, TranscriptEvent.SideStarted event, Runnable run) {
        Button b = new Button(tr(key));
        b.getStyleClass().add("small");
        b.setAccessibleText(tr(key + ".named", event.title()));
        ControlNames.tip(b, tr(key + ".named", event.title()));
        b.setOnAction(e -> run.run());
        return b;
    }
}
