package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A chat not open in this window, shown read-only from its transcript log (ADE review 2026-12-10, U17): what it said,
 * in a transcript of its own with no agent behind it, under a line with its title and Open. Open, or a prompt sent from
 * the composer under it, resumes the chat, which starts with what the log shows. Until the log is read, and for good
 * when the chat has none (one from before the log was written), it shows the chat's title card instead. FX thread.
 */
final class AdePastChat extends VBox {

    private final SessionRecord record;
    private final String title;
    private final Runnable open;
    private final Consumer<AcpJson.Location> onOpenLocation;
    private @Nullable AdeTranscript transcript;
    /** What the window sets on the transcript before it shows: its view and its proposal cards' buttons. */
    private Consumer<AdeTranscript> prepare = view -> {};

    /** The transcript's chapters (docs/ade-transcript.md, "Chapters"), in the line over it. */
    private final AdeChaptersButton chapters = new AdeChaptersButton();

    /**
     * What to do once the transcript shows: find words (Search Sessions chose this chat before its log was read), or go
     * to a prompt (the History pane).
     */
    private @Nullable Consumer<AdeTranscript> whenShown;

    AdePastChat(SessionRecord record, String title, Runnable open, Consumer<AcpJson.Location> onOpenLocation) {
        this.record = record;
        this.title = title;
        this.open = open;
        this.onOpenLocation = onOpenLocation;
        getStyleClass().add("ade-past-chat");
        VBox card = AdeEmptyStates.closed(title, record, open);
        VBox.setVgrow(card, Priority.ALWAYS);
        getChildren().setAll(card);
    }

    /** Shows {@code shown}, a log as read; nothing changes for an empty one (the title card stays). */
    void show(List<Object> shown) {
        if (shown.isEmpty() || transcript != null) {
            return;
        }
        TranscriptModel model = new TranscriptModel();
        AdeChatLogs.feed(model, title, shown, true); // a turn's files as links (C12)
        AdeTranscript view = new AdeTranscript(model, onOpenLocation);
        view.getStyleClass().add("ade-read-only");
        prepare.accept(view);
        chapters.follow(view);
        view.attach();
        VBox.setVgrow(view, Priority.ALWAYS);
        transcript = view;
        getChildren().setAll(header(), view);
        Consumer<AdeTranscript> then = whenShown;
        if (then != null) {
            whenShown = null;
            then.accept(view);
        }
    }

    /** The line over the transcript: the chat's title and what opening it does, and Open. */
    private HBox header() {
        Label heading = new Label(title);
        heading.getStyleClass().add("ade-past-title");
        heading.setMinWidth(0);
        Label hint = new Label(tr("ade.session.readOnlyHint"));
        hint.getStyleClass().add("ade-placeholder");
        hint.setWrapText(true);
        hint.setMinWidth(0);
        VBox words = UiZoom.spacing(new VBox(heading, hint), 2);
        HBox.setHgrow(words, Priority.ALWAYS);
        words.setMinWidth(0);
        Button openButton = new Button(tr("ade.session.open"));
        openButton.getStyleClass().add("accent");
        openButton.setMinWidth(Region.USE_PREF_SIZE);
        openButton.setOnAction(e -> open.run());
        HBox row = UiZoom.spacing(new HBox(words, chapters, openButton), 12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-past-header");
        UiZoom.padding(row, 8);
        return row;
    }

    /** Sets what is set on the transcript before it shows (its view, its proposal cards' buttons). */
    void setPrepare(Consumer<AdeTranscript> prepare) {
        this.prepare = prepare;
    }

    /** The Chapters button over the transcript (tests). */
    AdeChaptersButton chapters() {
        return chapters;
    }

    /** Finds {@code query} in the transcript, as soon as it shows. */
    void find(String query) {
        whenShown(view -> view.find(query));
    }

    /** Runs {@code action} on the transcript now, or as soon as it shows (replacing what waited for it before). */
    void whenShown(Consumer<AdeTranscript> action) {
        AdeTranscript view = transcript;
        if (view != null) {
            action.accept(view);
        } else {
            whenShown = action;
        }
    }

    /** The read-only transcript, or null while the log is not read (or there is none). */
    @Nullable
    AdeTranscript transcript() {
        return transcript;
    }

    /** The chat it shows. */
    SessionRecord record() {
        return record;
    }
}
