package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.command.CommandRegistry;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Regression: Ctrl+Shift+F opened Find in Files but left the cursor in the editor, so the
 * query went into the file, and pressed again it closed the window. It puts the cursor in the query field, open or
 * not, and closes the window only when pressed from inside it.
 */
@Tag("fx")
class FindInFilesFocusFxTest {

    @Test
    void findInFilesFocusesItsQueryAndClosesOnlyFromInside(@TempDir Path dir) throws Exception {
        FxTestSupport.bootToolkit();
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(dir.resolve("cfg")), shared -> {})) {
            MainController c = fx.controller;
            Path file = Files.writeString(dir.resolve("notes.txt"), "hello\n");
            FxTestSupport.runOnFx(() -> {
                c.stage.requestFocus();
                c.openAndNavigate(file, 1);
            });
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            SearchCoordinator search = c.searchCoordinator;
            Runnable press = () -> registry.run("search.inFiles");
            Runnable toEditor = () -> c.activeBuffer().getArea().requestFocus();

            // A node has the focus only while its window does, and on macOS the window gets it a moment later.
            awaitFx("the window focused", () -> c.stage.isFocused(), c);
            // openAndNavigate puts the cursor in the file once its text has loaded, off the FX thread. On a loaded
            // machine that landed after the second press below and took the cursor back out of the query field.
            awaitFx("the file opened and navigated", () -> navigated(c), c);

            FxTestSupport.runOnFxUnchecked(toEditor);
            FxTestSupport.runOnFxUnchecked(press);
            awaitFx("opened with the cursor in it", () -> search.panel().isFocusWithin(), c);

            FxTestSupport.runOnFxUnchecked(toEditor);
            awaitFx("the cursor back in the editor", () -> !search.panel().isFocusWithin(), c);
            FxTestSupport.runOnFxUnchecked(press); // open already, the cursor elsewhere: back into the query
            awaitFx("focused, not closed", () -> search.panel().isFocusWithin(), c);
            assertTrue(FxTestSupport.callOnFx(() -> search.panel().getScene() != null), "still open");

            FxTestSupport.runOnFxUnchecked(press); // from inside: the toggle closes it
            awaitFx(
                    "pressed from inside, it closes",
                    () -> search.panel().getScene() == null || !search.panel().isVisible(),
                    c);
        }
    }

    /**
     * Regression: once the query field had the cursor, a re-ask still queued from the press took it back from wherever
     * it went next. The press scheduled one more check {@code FOCUS_RETRY} (50 ms) later even when its first request
     * landed, and that check found the cursor in the editor and moved it into the query again. Under load the test
     * above moved the cursor out within those 50 ms: it then saw the query field keep it, or its next press close the
     * window. Here the cursor leaves in the same FX turn as the press, and a longer pause of the test's own, started
     * after the press's, finishes on the same animation clock after any re-ask has run.
     */
    @Test
    void aFocusedQueryDoesNotTakeTheCursorBackLater(@TempDir Path dir) throws Exception {
        FxTestSupport.bootToolkit();
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(dir.resolve("cfg")), shared -> {})) {
            MainController c = fx.controller;
            Path file = Files.writeString(dir.resolve("notes.txt"), "hello\n");
            FxTestSupport.runOnFx(() -> {
                c.stage.requestFocus();
                c.openAndNavigate(file, 1);
            });
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            SearchCoordinator search = c.searchCoordinator;
            awaitFx("the window focused", () -> c.stage.isFocused(), c);
            awaitFx("the file opened and navigated", () -> navigated(c), c);

            // Open and laid out first, so the next press's request lands at once.
            FxTestSupport.runOnFxUnchecked(() -> registry.run("search.inFiles"));
            awaitFx("opened with the cursor in it", () -> search.panel().isFocusWithin(), c);
            FxTestSupport.runOnFxUnchecked(() -> c.activeBuffer().getArea().requestFocus());
            awaitFx("the cursor back in the editor", () -> !search.panel().isFocusWithin(), c);

            CompletableFuture<Void> later = new CompletableFuture<>();
            FxTestSupport.runOnFxUnchecked(() -> {
                registry.run("search.inFiles");
                assertTrue(search.panel().isFocusWithin(), "the press put the cursor in the query at once");
                c.activeBuffer().getArea().requestFocus(); // the user clicks into the file straight away
                PauseTransition marker = new PauseTransition(Duration.millis(200));
                marker.setOnFinished(e -> later.complete(null));
                marker.play();
            });
            later.get(10, TimeUnit.SECONDS);
            assertFalse(
                    FxTestSupport.callOnFx(() -> search.panel().isFocusWithin()),
                    "the query field took the cursor back: "
                            + FxTestSupport.callOnFx(
                                    () -> String.valueOf(c.stage.getScene().getFocusOwner())));
        }
    }

    /**
     * Whether the opened file's text has landed. Its queued navigation, which focuses the editor, runs in the same FX
     * turn that takes the buffer off the loading list ({@code WindowFileOpens.clearLoading}), so it has run too.
     */
    static boolean navigated(MainController c) {
        var b = c.activeBuffer();
        return b != null && !b.isLoading() && !c.fileWorkflows.loadingBuffers.contains(b);
    }

    /** Waits up to 10 s for {@code condition} (read on the FX thread); a failure names the window's focus. */
    private static void awaitFx(String what, BooleanSupplier condition, MainController c) throws Exception {
        if (!Await.holdsWithin(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(condition::getAsBoolean);
                    } catch (Exception e) {
                        return false;
                    }
                },
                java.time.Duration.ofSeconds(10))) {
            fail(what + " (window focused: " + FxTestSupport.callOnFx(() -> c.stage.isFocused()) + ", focus owner: "
                    + FxTestSupport.callOnFx(
                            () -> String.valueOf(c.stage.getScene().getFocusOwner())) + ")");
        }
    }
}
