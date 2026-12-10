package com.editora.ui;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression: Go to File ({@code nav.gotoFile}, IntelliJ's Ctrl+Shift+N, VS Code's
 * Ctrl+P) opens Search Everywhere scoped to files in a project window, and the Find File prompt without one.
 */
@Tag("fx")
class GoToFileFxTest {

    private FxWindowFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFxUnchecked(() -> FxTestSupport.<OverlayHost>field(fx.controller, "overlayHost")
                    .hide());
            fx.dispose();
        }
    }

    private SearchEverywherePopup popup() {
        return FxTestSupport.field(FxTestSupport.field(fx.controller, "chrome"), "searchEverywherePopup");
    }

    private void run(String id) {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFxUnchecked(() -> registry.run(id));
    }

    @Test
    void inAProjectItSearchesOnlyFilesWithTheCaretAfterTheSigil() throws Exception {
        fx.useProject();
        Stage stage = FxTestSupport.field(fx.controller, "stage");
        FxTestSupport.runOnFxUnchecked(stage::requestFocus); // focused, so the field really gains focus
        run("nav.gotoFile");
        assertTrue(popup().isShown(), "Search Everywhere opens");
        TextField input = FxTestSupport.field(popup(), "input");
        // Let the open's focus land (the overlay focuses the field a turn after it shows the card).
        for (int i = 0; i < 5; i++) {
            FxTestSupport.runOnFxUnchecked(() -> {});
        }
        assertTrue(FxTestSupport.callOnFx(input::isFocused), "the field has the focus, as in a real window");
        // On a first open in a window the focus owner can reach the field after the open placed the caret, and the
        // TextField selects all then (the r/JavaFX re-review saw the # replaced): a late select-all is undone too.
        FxTestSupport.runOnFxUnchecked(input::selectAll);
        for (int i = 0; i < 3; i++) {
            FxTestSupport.runOnFxUnchecked(() -> {});
        }
        FxTestSupport.runOnFxUnchecked(() -> {
            assertEquals("#", input.getText(), "scoped to files");
            assertEquals(1, input.getCaretPosition(), "the caret after #, so the name typed next keeps it");
            assertEquals("", input.getSelectedText(), "# is not selected, or the first key would replace it");
        });
    }

    /**
     * Regression (a flake on CI): the field's skin is made in the first CSS pass after the card is shown, and a
     * TextFieldBehavior built while its field already has the focus selects all of it, the caret at 0. The open had
     * focused the field and put the caret after # before that pulse; the popup undid the select-all a turn after it,
     * and in between the first key typed (or the test's assert) found # selected. Opened from inside a pulse, the
     * overlay focuses the field before the next one can run (the toolkit queues no pulse while one is running), so
     * the check queued behind the open always sees the field before its next pulse, and plays that pulse's CSS pass.
     */
    @Test
    void theFirstPulseAfterTheOpenLeavesTheCaretAfterTheSigil() throws Exception {
        fx.useProject();
        Stage stage = FxTestSupport.field(fx.controller, "stage");
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        CompletableFuture<@Nullable Void> checked = new CompletableFuture<>();
        FxTestSupport.runOnFxUnchecked(() -> {
            stage.requestFocus(); // focused, so the field really gains focus
            Scene scene = stage.getScene();
            Runnable[] inPulse = new Runnable[1];
            inPulse[0] = () -> {
                scene.removePostLayoutPulseListener(inPulse[0]);
                registry.run("nav.gotoFile"); // queues the overlay's focusing of the field
                Platform.runLater(() -> {
                    try {
                        TextField input = FxTestSupport.field(popup(), "input");
                        assertTrue(input.isFocused(), "the open focused the field");
                        input.applyCss(); // what the next pulse does first: makes the field's skin if it has none
                        assertEquals("#", input.getText(), "scoped to files");
                        assertEquals(1, input.getCaretPosition(), "the caret stays after # through the next pulse");
                        assertEquals("", input.getSelectedText(), "# is not selected, or the first key replaces it");
                        checked.complete(null);
                    } catch (Throwable t) {
                        checked.completeExceptionally(t);
                    }
                });
            };
            scene.addPostLayoutPulseListener(inPulse[0]);
            Platform.requestNextPulse();
        });
        try {
            checked.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof AssertionError failure) {
                throw failure;
            }
            throw e;
        }
    }

    @Test
    void withoutAProjectItIsTheFindFilePrompt() throws Exception {
        boolean[] findFile = {false};
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFxUnchecked(() -> registry.register(Command.of("file.find", () -> findFile[0] = true)));
        run("nav.gotoFile");
        assertFalse(popup().isShown(), "no project files to search");
        assertTrue(findFile[0], "falls back to Find File");
    }
}
