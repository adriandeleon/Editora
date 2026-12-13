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
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE's middle column shows with no transcript: a chat not open here (its title, what it did, its folder,
 * Open), no chat at all (New session, the agents found here, and Turn on AI while AI is off), and the first launch's
 * keymap question. Static builders: the caller puts the box in a side and keeps what the side shows. FX thread.
 *
 * <p>Drawn in the ADE's visual system (docs/ade-ui-design.md, "Visual system"): a calm column centred on the paper, no
 * wider than {@link #COLUMN_WIDTH}, a title in the title size, one sentence in the muted ink, and one main action in
 * the accent with its chord beside it as a key chip.
 */
final class AdeEmptyStates {
    private AdeEmptyStates() {}

    /** How wide an empty state's column grows, at 100 % zoom: a reading measure, not the column's whole width. */
    static final double COLUMN_WIDTH = 520;

    /** The style class of the column every empty state is drawn in. */
    static final String EMPTY = "ade-empty";

    /** {@code action} with {@code chord} beside it as a key chip ({@code -state-key}), or alone when it has none. */
    private static javafx.scene.Node withChord(Button action, @Nullable String chord) {
        if (chord == null) {
            return action;
        }
        Label chip = new Label(chord);
        chip.getStyleClass().addAll("chord-chip", "ade-chord-chip");
        chip.setMinWidth(Region.USE_PREF_SIZE);
        javafx.scene.layout.HBox row = UiZoom.spacing(new javafx.scene.layout.HBox(action, chip), 8);
        row.setAlignment(Pos.CENTER);
        row.getStyleClass().add("ade-empty-action");
        return row;
    }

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
     * No chat: New session, which runs {@code newSession}, with its {@code chord} when it has one, and the
     * {@code keymapCard} under it when the keymap is still to be chosen.
     */
    static VBox empty(@Nullable String chord, Runnable newSession, @Nullable Region keymapCard) {
        return empty(chord, newSession, keymapCard, null, null);
    }

    /**
     * As {@link #empty(String, Runnable, Region)}, with {@code aiCard} (AI is off: Turn on AI) over New session, and
     * {@code agents}, the agents found on this computer, under it (ADE review 2026-12-10, U1 and U11).
     */
    static VBox empty(
            @Nullable String chord,
            Runnable newSession,
            @Nullable Region keymapCard,
            @Nullable Region aiCard,
            @Nullable Region agents) {
        return empty(chord, newSession, keymapCard, aiCard, agents, null);
    }

    /**
     * As {@link #empty(String, Runnable, Region, Region, Region)}, with {@code recent}, the first-run screen's recent
     * projects (G18, {@link AdeRecentProjects}), under New session and over the agents found: shown only while the ADE
     * has no session at all.
     */
    static VBox empty(
            @Nullable String chord,
            Runnable newSession,
            @Nullable Region keymapCard,
            @Nullable Region aiCard,
            @Nullable Region agents,
            @Nullable Region recent) {
        Label heading = new Label(tr("ade.empty.title"));
        heading.getStyleClass().add("ade-empty-title");
        Label body = new Label(tr("ade.empty.body"));
        body.getStyleClass().add("ade-placeholder");
        body.setWrapText(true);
        Button add = new Button(tr("ade.session.new.button"));
        add.getStyleClass().add("ade-new-session");
        add.setOnAction(e -> newSession.run());
        // Only the first step still needed is the main button (ADE UI/UX review 2026-12-11, C30): Turn on AI while AI
        // is off, none while no agent is found (installing one is the step), else New session.
        Runnable accent = () -> {
            boolean main = aiCard == null && !(agents instanceof AdeFirstRun.AgentsLine line && line.noneFound());
            if (main != add.getStyleClass().contains("accent")) {
                if (main) {
                    add.getStyleClass().add("accent");
                } else {
                    add.getStyleClass().remove("accent");
                }
            }
        };
        accent.run();
        if (agents instanceof AdeFirstRun.AgentsLine line) {
            line.noneFoundProperty().addListener((o, was, now) -> accent.run());
        }
        if (chord != null) {
            // The chord is the chip beside the button; the button's name says both, for a screen reader (TBAR-01).
            ControlNames.tip(add, tr("ade.empty.chord", chord));
            add.setAccessibleText(tr("ade.empty.chord", chord));
        }
        body.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        UiZoom.maxWidth(body, COLUMN_WIDTH);
        VBox box = new VBox(heading, body);
        if (aiCard != null) {
            box.getChildren().add(aiCard); // a chat cannot run until AI is on: say so before New session (U1)
        }
        box.getChildren().add(withChord(add, chord));
        if (recent != null) {
            UiZoom.maxWidth(recent, COLUMN_WIDTH); // in the column's measure, centred with it
            box.getChildren().add(recent); // the first run: a recent project to start in (G18)
        }
        if (agents != null) {
            UiZoom.maxWidth(agents, COLUMN_WIDTH);
            box.getChildren().add(agents);
        }
        if (keymapCard != null) {
            box.getChildren().add(keymapCard); // an ADE-only first launch: the IDE's Welcome page never shows
        }
        return scrolling(asColumn(box, 12));
    }

    /**
     * {@code column} in a scroll pane, centred while it fits (C30: on a short window the Turn on AI card and the keymap
     * question went off the bottom with no way to them). The column keeps its style; the box returned holds the pane.
     */
    static VBox scrolling(VBox column) {
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(column);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().addAll("ade-empty-scroll", "edge-to-edge");
        scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        // As tall as the view at least, so a column that fits is centred in it, as before.
        column.minHeightProperty()
                .bind(javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> scroll.getViewportBounds().getHeight(), scroll.viewportBoundsProperty()));
        VBox outer = new VBox(scroll);
        VBox.setVgrow(scroll, javafx.scene.layout.Priority.ALWAYS);
        outer.getStyleClass().add("ade-empty-column");
        return outer;
    }

    /** The column inside a box {@link #empty} made (tests). */
    static @Nullable VBox column(VBox empty) {
        return !empty.getChildren().isEmpty()
                        && empty.getChildren().getFirst() instanceof javafx.scene.control.ScrollPane scroll
                        && scroll.getContent() instanceof VBox column
                ? column
                : null;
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
