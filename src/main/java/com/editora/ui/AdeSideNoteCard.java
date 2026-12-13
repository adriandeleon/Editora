package com.editora.ui;

import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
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
 * The note card a side session leaves in its parent's transcript (docs/ade-side-sessions.md, "The note back to the
 * parent"): whose turn ended and how, the start of its last message, its branch and how much it changed, and Open,
 * Open beside and Review changes. A side session waiting on you gets one with Open alone: only you answer it (D8).
 * Kept apart from {@link AdeTranscript}, which only places it. FX thread.
 */
final class AdeSideNoteCard {

    /** How much of the side session's last message the card shows; its agent's note quotes more. */
    static final int QUOTE_SHOWN = 400;

    /** What the card's buttons do, by the side session's catalog id. */
    interface Actions {
        /** Shows the side session. */
        void open(String childId);

        /** Shows the side session in the split view's other side. */
        void openBeside(String childId);

        /** Opens the Diff pane on the side session's worktree. */
        void review(String childId);

        /** The side session's record now, for a card that shows its state (empty: deleted). */
        default java.util.Optional<SessionRecord> record(String childId) {
            return java.util.Optional.empty();
        }
    }

    private AdeSideNoteCard() {}

    /** The glyph of a side session's status: its shape says it as well as its colour (ACC-05). */
    static String glyph(SessionRecord.Status status) {
        return switch (status) {
            case DONE -> "✓";
            case FAILED -> "×";
            case NEEDS_YOU -> "!";
            case WORKING -> "◌";
            case IDLE -> "■";
        };
    }

    /** {@code note} as one line: the AI Agent panel's, the card's Copy and its accessible text. Pure. */
    static String line(TranscriptEvent.SideNote note) {
        return note.needsYou()
                ? tr("ade.sideNote.needsYou", note.title())
                : tr(
                        "ade.sideNote.ended",
                        note.title(),
                        tr("ade.status." + note.status().name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** The part of {@code quote} the card shows: its first {@link #QUOTE_SHOWN} characters, "…" when cut. Pure. */
    static String shownQuote(String quote) {
        String q = quote.strip();
        return q.length() <= QUOTE_SHOWN ? q : q.substring(0, QUOTE_SHOWN).stripTrailing() + "…";
    }

    /** The card's third line: the branch and how much it changed; "" when neither is known. Pure. */
    static String detail(TranscriptEvent.SideNote note) {
        StringBuilder out = new StringBuilder();
        String branch = note.branch();
        if (branch != null && !branch.isBlank()) {
            out.append("⎇ ").append(branch);
        }
        if (note.added() >= 0 && note.removed() >= 0) {
            if (!out.isEmpty()) {
                out.append(" · ");
            }
            out.append('+').append(note.added()).append(" −").append(note.removed());
        }
        return out.toString();
    }

    /**
     * The card for {@code note}; {@code actions} null (a transcript with no window behind it) draws no buttons.
     * {@code now} gives the time its "3 m" is counted to.
     */
    static VBox build(TranscriptEvent.SideNote note, @Nullable Actions actions, LongSupplier now) {
        return build(note, actions, now, false);
    }

    /**
     * The status line's words: the status's glyph and name, or "answered" for a needs-you note whose side session moved
     * on ({@code answered}), then when the note came as a clock time, which stays true however long the card is shown
     * (ADE UI/UX review 2026-12-11, C29; it said "3 minutes ago" for good).
     */
    static String statusText(TranscriptEvent.SideNote note, boolean answered, long nowMillis) {
        String state = answered && note.needsYou()
                ? tr("ade.sideNote.state", "✓", tr("ade.sideNote.answered"))
                : tr(
                        "ade.sideNote.state",
                        glyph(note.status()),
                        tr("ade.status." + note.status().name().toLowerCase(java.util.Locale.ROOT)));
        String when = note.at() <= 0
                ? ""
                : ChatMessageBar.timeText(
                        note.at(),
                        nowMillis,
                        java.time.ZoneId.systemDefault(),
                        java.util.Locale.getDefault(java.util.Locale.Category.FORMAT));
        return when.isEmpty() ? state : tr("ade.sideNote.statusLine", state, when); // patterns, not glue (C31)
    }

    /**
     * {@link #build}, for a needs-you note already {@code answered}: its side session moved on since (a later note of
     * it came), so it is no longer amber and says so.
     */
    static VBox build(TranscriptEvent.SideNote note, @Nullable Actions actions, LongSupplier now, boolean answered) {
        Label glyph = new Label("⑂");
        glyph.getStyleClass().add("ade-box-glyph");
        Label title = new Label(tr("ade.sideNote.title", note.title()));
        title.getStyleClass().add("ade-box-title");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);
        Label status = new Label(statusText(note, answered, now.getAsLong()));
        status.getStyleClass().add("ade-side-note-status");
        status.setMinWidth(Region.USE_PREF_SIZE);
        HBox head = UiZoom.spacing(new HBox(glyph, title, status), 6);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox card = UiZoom.spacing(new VBox(head), 4);
        card.getStyleClass()
                .addAll("ade-side-note", note.needsYou() ? "ade-side-note-needs-you" : "ade-side-note-ended");
        if (note.status() == SessionRecord.Status.FAILED) {
            card.getStyleClass().add("ade-side-note-failed");
        }
        String quote = shownQuote(note.quote());
        if (!quote.isEmpty()) {
            Label q = new Label("“" + quote + "”");
            q.setWrapText(true);
            q.getStyleClass().add("ade-side-note-quote");
            card.getChildren().add(q);
        }
        String detail = detail(note);
        if (!detail.isEmpty()) {
            Label d = new Label(detail);
            d.getStyleClass().add("ade-side-note-detail");
            card.getChildren().add(d);
        }
        if (actions != null) {
            HBox buttons = UiZoom.spacing(new HBox(), 6);
            buttons.getStyleClass().add("ade-side-note-actions");
            buttons.getChildren().add(button("ade.sideNote.open", note, () -> actions.open(note.childId())));
            if (!note.needsYou()) {
                buttons.getChildren()
                        .add(button("ade.sideNote.openBeside", note, () -> actions.openBeside(note.childId())));
                if (note.branch() != null) {
                    buttons.getChildren()
                            .add(button("ade.sideNote.review", note, () -> actions.review(note.childId())));
                }
            }
            card.getChildren().add(buttons);
        }
        // Read as one: whose turn ended and how, then the buttons, each naming the side session (ACC-02).
        card.setAccessibleRole(AccessibleRole.TEXT);
        card.setAccessibleText(line(note) + (detail.isEmpty() ? "" : ", " + detail));
        if (answered) {
            showAnswered(card, note, now.getAsLong());
        }
        return card;
    }

    /**
     * Marks {@code card}, a needs-you note's, answered in place: no longer amber, its status says so (C29). Nothing for
     * a note that did not wait on you.
     */
    static void showAnswered(VBox card, TranscriptEvent.SideNote note, long nowMillis) {
        if (!note.needsYou() || card.getStyleClass().contains("ade-side-note-answered")) {
            return;
        }
        card.getStyleClass().remove("ade-side-note-needs-you");
        card.getStyleClass().addAll("ade-side-note-answered", "ade-side-note-ended");
        if (card.lookup(".ade-side-note-status") instanceof Label status) {
            status.setText(statusText(note, true, nowMillis));
        }
        card.setAccessibleText(tr("ade.sideNote.answeredLine", note.title()));
    }

    private static Button button(String key, TranscriptEvent.SideNote note, Runnable run) {
        Button b = new Button(tr(key));
        b.getStyleClass().add("small");
        b.setAccessibleText(tr(key + ".named", note.title()));
        ControlNames.tip(b, tr(key + ".named", note.title()));
        b.setOnAction(e -> run.run());
        return b;
    }

    /** {@link #build} as a node, for the transcript's entry. */
    static Node node(TranscriptEvent.SideNote note, @Nullable Actions actions, boolean answered) {
        return build(note, actions, System::currentTimeMillis, answered);
    }
}
