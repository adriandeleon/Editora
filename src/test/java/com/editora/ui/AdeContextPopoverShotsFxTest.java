package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Stage;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Behind {@code -Deditora.test.shots=<dir>}: the composer's context popover in Editora Light and Dark, open over the
 * ring of a Claude Code chat, as 2x PNGs ({@code ade-context-<theme>.png}, the popover's own window) for
 * docs/ade-sessions.md and the user guide.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeContextPopoverShotsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void writesThePopoverInLightAndDark() throws Exception {
        String shots = System.getProperty("editora.test.shots");
        Assumptions.assumeTrue(shots != null, "set -Deditora.test.shots=<dir> to write the context popover's shots");
        Path out = Path.of(shots);
        try {
            for (String theme : List.of("Editora Light", "Editora Dark")) {
                String suffix = Themes.isDark(theme) ? "dark" : "light";
                FxTestSupport.runOnFx(() -> Themes.applyAppTheme(theme));
                TranscriptModel model = new TranscriptModel();
                Stage stage = FxTestSupport.callOnFx(() -> window(model, theme));
                try {
                    Popup popup = FxTestSupport.callOnFx(() -> {
                        AdeComposer composer =
                                (AdeComposer) ((VBox) stage.getScene().getRoot())
                                        .getChildren()
                                        .getLast();
                        long used = 3_809 + 23_167 + 9_302 + 6_579 + 48_210;
                        model.add(new TranscriptEvent.ContextUse(used, 200_000, AdeContextPopoverFxTest.parts(48_210)));
                        composer.toggleContext();
                        return (Popup) composer.contextPopover().box.getScene().getWindow();
                    });
                    FxTestSupport.writeShot(stage.getScene(), out.resolve("ade-context-composer-" + suffix + ".png"));
                    FxTestSupport.writeShot(popup.getScene(), out.resolve("ade-context-" + suffix + ".png"));
                    FxTestSupport.runOnFx(popup::hide);
                } finally {
                    FxTestSupport.runOnFx(stage::close);
                }
            }
        } finally {
            FxTestSupport.runOnFx(() -> Themes.applyAppTheme(Themes.DEFAULT));
        }
    }

    private static Stage window(TranscriptModel model, String theme) {
        AdeComposer composer = new AdeComposer(p -> {}, () -> {});
        Region room = new Region();
        VBox.setVgrow(room, Priority.ALWAYS);
        VBox root = new VBox(room, composer);
        root.setAlignment(Pos.BOTTOM_CENTER);
        Scene scene = new Scene(root, 760, 220);
        scene.setFill(Themes.backgroundFor(theme));
        scene.getStylesheets()
                .addAll(
                        AdeComposer.class
                                .getResource("/com/editora/styles/ui-font.css")
                                .toExternalForm(),
                        AdeComposer.class
                                .getResource("/com/editora/styles/app.css")
                                .toExternalForm(),
                        AdeComposer.class.getResource(AdeChrome.ADE_CSS).toExternalForm());
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        composer.follow("one", model);
        composer.setAgent("Claude Code");
        return stage;
    }
}
