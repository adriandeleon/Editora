package com.editora.ui;

import javafx.application.Platform;

import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * A chat's catalog record, for the ADE tests, once the catalog lists it.
 *
 * <p>New session shows the chat at once but adds its record on the catalog's own thread ({@code SessionCatalogs.run}),
 * so a read straight after it can come first. The tests' own copies of {@code recordOf} threw "No value present" then,
 * from inside an {@link Await#until} condition, which fails at once rather than looking again: CI run 48844978450,
 * shard 3, {@code AdeModePickerFxTest.newSessionStartsInTheChosenModeAndModelBeforeTheFirstPromptAndRemembersThem} and
 * {@code AdeSplitViewFxTest.bothSidesShowTheirComposerWholeAtTheDefaultSizeTheSidePaneMakingRoom}.
 */
final class ListedChats {

    private ListedChats() {}

    /**
     * Chat {@code id}'s record, waiting (off the FX thread) until the catalog lists it. On the FX thread, where waiting
     * would stop the pulses it waits for, an unlisted chat fails at once, saying so.
     */
    static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        SessionRecord now = catalog.find(id).orElse(null);
        if (now != null) {
            return now;
        }
        if (Platform.isFxApplicationThread()) {
            throw new AssertionError("chat " + id + " is not listed yet, and the FX thread cannot wait for it");
        }
        try {
            return Await.value(() -> catalog.find(id).orElse(null), "the catalog to list chat " + id);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted waiting for chat " + id + " to be listed", e);
        }
    }
}
