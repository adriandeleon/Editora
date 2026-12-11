package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

import com.editora.editor.LazyTooltip;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The row under a chat message, in the AI Agent panel and the ADE transcript (docs/agent-message-hover.md): when the
 * message was sent, then its buttons (Copy, Edit, Rewind to here, Open in a New Tab). It shows while the pointer is
 * over the message or the keyboard is in it, as Claude Code Desktop's does. It is faded out, not removed, so Tab
 * still reaches its buttons and shows it (AGENTUI-7), and the message is as tall hovered as not: nothing below it
 * moves as the pointer passes over the transcript. FX thread, apart from the pure {@link #timeText}.
 */
final class ChatMessageBar {

    /** Style class of the row. */
    static final String STYLE = "chat-message-bar";

    /** Style class of its time. */
    static final String TIME_STYLE = "chat-message-time";

    /** Style class of each of its buttons. */
    static final String ACTION_STYLE = "chat-message-action";

    private ChatMessageBar() {}

    /**
     * The row for a message sent at {@code at} (epoch milliseconds; no time shown when it is not known), shown while
     * {@code message} is hovered or holds the keyboard. A prompt's row is at the right, under the prompt, its time
     * last; a reply's at the left, its time first.
     */
    static HBox create(Node message, long at, boolean prompt, List<Button> actions) {
        HBox bar = UiZoom.spacing(new HBox(), 2);
        bar.getStyleClass().add(STYLE);
        bar.setAlignment(prompt ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        @Nullable Label time = at > 0 ? timeLabel(at) : null;
        if (time != null && !prompt) {
            bar.getChildren().add(time);
        }
        for (Button action : actions) {
            action.getStyleClass().addAll("flat", "small", ACTION_STYLE);
            action.setFocusTraversable(true);
            bar.getChildren().add(action);
        }
        if (time != null && prompt) {
            bar.getChildren().add(time);
        }
        bar.opacityProperty()
                .bind(Bindings.when(message.hoverProperty().or(message.focusWithinProperty()))
                        .then(1.0)
                        .otherwise(0.0));
        if (time != null) {
            Label shown = time;
            // "Today" is the day it is shown on, not the day it was built: the panel keeps a message for days.
            message.hoverProperty().addListener((o, was, now) -> {
                if (now) {
                    shown.setText(timeText(at, System.currentTimeMillis(), ZoneId.systemDefault(), locale()));
                }
            });
        }
        return bar;
    }

    /** A button of the row: {@code icon}, named {@code name} (its tooltip and what a screen reader says). */
    static Button action(Node icon, String name, Runnable onAction) {
        return Icons.button(icon, name, onAction);
    }

    private static Label timeLabel(long at) {
        Label time = new Label(timeText(at, System.currentTimeMillis(), ZoneId.systemDefault(), locale()));
        time.getStyleClass().add(TIME_STYLE);
        String full = HistoryRowText.fullText(at, ZoneId.systemDefault(), locale());
        LazyTooltip.install(time, () -> full);
        time.setAccessibleText(full);
        return time;
    }

    /** The locale dates are written in. */
    private static Locale locale() {
        return Locale.getDefault(Locale.Category.FORMAT);
    }

    /**
     * When a message was sent, as its row says it: the time alone for one sent today ("4:40 PM"), else the date and
     * time ("12/9/26, 4:40 PM"); empty when not known. Pure.
     */
    static String timeText(long at, long now, ZoneId zone, Locale locale) {
        if (at <= 0) { // TranscriptEvent.UNKNOWN_TIME, or a NOW the model never stamped
            return "";
        }
        boolean today = Instant.ofEpochMilli(at)
                .atZone(zone)
                .toLocalDate()
                .equals(Instant.ofEpochMilli(now).atZone(zone).toLocalDate());
        return today ? HistoryRowText.timeText(at, zone, locale) : HistoryRowText.dateTimeText(at, zone, locale);
    }

    /** The row's time label in {@code bar}, or null when it shows none (tests). */
    static @Nullable Label time(Node bar) {
        return (Label) bar.lookup("." + TIME_STYLE);
    }
}
