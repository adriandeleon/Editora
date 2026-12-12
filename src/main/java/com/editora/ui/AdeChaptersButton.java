package com.editora.ui;

import java.util.List;

import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

import com.editora.editor.ControlNames;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The session header's Chapters button (docs/ade-transcript.md, "Chapters"): a menu of the shown transcript's chapters,
 * oldest first, each jumping to its divider. Shown only while the transcript has two chapters or more; it follows them
 * as they come. The find bar is not affected. FX thread.
 */
final class AdeChaptersButton extends MenuButton {

    /** Fewer chapters than this, and the button does not show. */
    static final int SHOWN_FROM = 2;

    private @Nullable AdeTranscript transcript;

    AdeChaptersButton() {
        super(tr("ade.chapters.button"));
        getStyleClass().addAll("flat", "ade-header-chapters");
        setMinWidth(USE_PREF_SIZE);
        ControlNames.tip(this, tr("ade.chapters.tip"));
        refresh();
    }

    /** Follows {@code view}'s chapters (null: none, hidden). */
    void follow(@Nullable AdeTranscript view) {
        AdeTranscript was = transcript;
        if (was != null && was != view) {
            was.setOnChaptersChanged(() -> {});
        }
        transcript = view;
        if (view != null) {
            view.setOnChaptersChanged(this::refresh);
        }
        refresh();
    }

    /** Its rows and whether it shows, from the transcript's chapters now. */
    void refresh() {
        AdeTranscript view = transcript;
        List<AdeTranscriptEntry.Chapter> chapters = view == null ? List.of() : view.chapters();
        boolean on = chapters.size() >= SHOWN_FROM;
        setVisible(on);
        setManaged(on);
        setAccessibleText(tr("ade.chapters.accessible", chapters.size()));
        if (!on || view == null) {
            getItems().clear();
            return;
        }
        List<MenuItem> rows = new java.util.ArrayList<>(chapters.size());
        int n = 1;
        for (AdeTranscriptEntry.Chapter c : chapters) {
            MenuItem row = new MenuItem(n++ + ". " + c.label());
            row.setMnemonicParsing(false);
            row.setOnAction(e -> view.jumpTo(c));
            rows.add(row);
        }
        getItems().setAll(rows);
    }

    /** The transcript it follows (tests). */
    @Nullable
    AdeTranscript transcript() {
        return transcript;
    }
}
