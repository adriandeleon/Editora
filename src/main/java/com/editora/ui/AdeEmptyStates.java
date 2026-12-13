package com.editora.ui;

import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.command.KeymapManager;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE's middle column shows for a chat not open here: its title, what it did, its folder, and Open; and the
 * first launch's keymap question, which the start screen ({@link AdeStartScreen}, P5) shows under its composer. With no
 * session at all the column shows the start screen, which took the place of the "No session open" state. Static
 * builders: the caller puts the box in a side and keeps what the side shows. FX thread.
 *
 * <p>Drawn in the ADE's visual system (docs/ade-ui-design.md, "Visual system"): a calm column centred on the paper, no
 * wider than {@link #COLUMN_WIDTH}, a title in the title size, one sentence in the muted ink, and one main action in
 * the accent.
 */
final class AdeEmptyStates {
    private AdeEmptyStates() {}

    /** How wide an empty state's column grows, at 100 % zoom: a reading measure, not the column's whole width. */
    static final double COLUMN_WIDTH = 520;

    /** The style class of the column every empty state is drawn in. */
    static final String EMPTY = "ade-empty";

    /** {@code box} as an empty state's column: centred, at most {@link #COLUMN_WIDTH} wide, padded on the grid. */
    private static VBox asColumn(VBox box, double spacing) {
        UiZoom.spacing(box, spacing);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add(EMPTY);
        UiZoom.padding(box, 24);
        return box;
    }

    /** A chat not open here, titled {@code title}: what it did, its folder, and Open, which runs {@code open}. */
    static VBox closed(String title, SessionRecord record, Runnable open) {
        Label heading = new Label(title);
        heading.getStyleClass().add("ade-empty-title");
        heading.setWrapText(true);
        Label what = new Label(AdeSessionList.detail(record, System.currentTimeMillis()));
        what.getStyleClass().add("ade-placeholder");
        Label folder =
                new Label(record.projectFolder().isBlank() ? tr("ade.sessions.noProject") : record.projectFolder());
        folder.getStyleClass().add("ade-placeholder");
        Button openButton = new Button(tr("ade.session.open"));
        openButton.getStyleClass().add("accent");
        openButton.setOnAction(e -> open.run());
        Label hint = new Label(tr("ade.session.openHint"));
        hint.getStyleClass().add("ade-placeholder");
        hint.getStyleClass().add("ade-empty-meta");
        what.setWrapText(true);
        folder.getStyleClass().add("ade-empty-meta");
        VBox box = asColumn(new VBox(heading, what, folder, openButton, hint), 8);
        UiZoom.maxWidth(heading, COLUMN_WIDTH);
        UiZoom.maxWidth(what, COLUMN_WIDTH);
        return box;
    }

    /**
     * Which keys the user's fingers know, asked once on a first launch, as the IDE's Welcome page asks: a launch that
     * starts with the ADE alone never shows that page, and the default keymap is Emacs (smoke F4). A button per
     * keymap, and a link that keeps the active one ({@code activeKeymap}); {@code choose} gets the id picked, or null
     * to keep it. Vim mode is the editor's, so it is offered there only.
     */
    static Region keymapCard(String activeKeymap, Consumer<@Nullable String> choose) {
        Label heading = new Label(tr("welcome.keymapCard.title"));
        heading.getStyleClass().add("welcome-keymap-title");
        Label caption = new Label(tr("ade.keymapCard.caption"));
        caption.getStyleClass().add("ade-placeholder");
        caption.setWrapText(true);
        FlowPane choices = new FlowPane(UiZoom.px(8), UiZoom.px(8));
        choices.setAlignment(Pos.CENTER);
        for (String id : KeymapManager.AVAILABLE.keySet()) {
            Button choice = new Button(KeymapManager.displayName(id));
            choice.getStyleClass().add("welcome-keymap-choice");
            choice.setUserData(id);
            choice.setOnAction(e -> choose.accept(id));
            choices.getChildren().add(choice);
        }
        Hyperlink keep = new Hyperlink(tr("welcome.keymapCard.keep", KeymapManager.displayName(activeKeymap)));
        keep.setOnAction(e -> choose.accept(null));
        VBox card = UiZoom.spacing(new VBox(heading, caption, choices, keep), 8);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().addAll("welcome-keymap-card", "ade-keymap-card");
        UiZoom.maxWidth(card, 560);
        card.setMinWidth(0); // the card wraps; it never squeezes the side columns of a narrow window
        return card;
    }
}
