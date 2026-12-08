package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.editora.config.Settings;
import com.editora.update.ReleaseInfo;
import com.editora.update.UpdateService;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When the update panel opens (release review 2026-12-07): Help → Check for Updates that finds a newer release opens
 * it (PLAT-4), and a release an earlier launch found opens it at once, its notes following when the check answers
 * (PLAT-5), rather than after a network round trip.
 */
class UpdateCoordinatorTest {

    private static final String NEWER = "999.0.0";

    private final Settings settings = new Settings();
    /** The checks asked for, not yet answered. */
    private final List<Consumer<UpdateService.Outcome>> pending = new ArrayList<>();
    /** The panels opened: the release each was opened for (null: none). */
    private final List<@Nullable ReleaseInfo> shown = new ArrayList<>();
    /** The notes loader each panel was given. */
    private final List<UpdateDialog.@Nullable NotesLoader> loaders = new ArrayList<>();

    private final UpdateCoordinator updates = new UpdateCoordinator(
            () -> settings,
            () -> false,
            () -> {},
            status -> {},
            (show, version) -> {},
            url -> {},
            () -> null,
            (version, onResult) -> pending.add(onResult),
            (owner, update, openUrl, notesLater) -> {
                shown.add(update);
                loaders.add(notesLater);
            });

    private static UpdateService.Outcome newer(String notes) {
        return new UpdateService.Outcome(true, new ReleaseInfo(NEWER, "https://example.invalid/r", "", notes), null);
    }

    @Test
    void checkForUpdatesThatFindsANewerReleaseOpensThePanel() {
        updates.checkNow();
        assertTrue(shown.isEmpty(), "nothing before the answer");
        pending.removeFirst().accept(newer("* faster"));

        assertEquals(1, shown.size(), "the panel opened");
        ReleaseInfo update = shown.getFirst();
        assertNotNull(update);
        assertEquals(NEWER, update.version());
        assertEquals("* faster", update.notes(), "with the notes the check brought");
    }

    @Test
    void checkForUpdatesThatFindsNothingNewOnlySaysSo() {
        updates.checkNow();
        pending.removeFirst().accept(new UpdateService.Outcome(false, new ReleaseInfo("0.0.1", "", ""), null));
        updates.checkNow();
        pending.removeFirst().accept(new UpdateService.Outcome(false, null, "offline"));

        assertTrue(shown.isEmpty(), "up to date or failed: the status line, no panel");
    }

    @Test
    void aReleaseAnEarlierLaunchFoundOpensAtOnceAndItsNotesFollow() {
        settings.setLatestReleaseVersion(NEWER);
        settings.setLatestReleaseUrl("https://example.invalid/r");
        settings.setLastUpdateCheckOkEpoch(System.currentTimeMillis());

        updates.showUpdate();

        assertEquals(1, shown.size(), "open before any answer: offline, the check waits out its timeout");
        ReleaseInfo update = shown.getFirst();
        assertNotNull(update);
        assertEquals(NEWER, update.version());
        UpdateDialog.NotesLoader loader = loaders.getFirst();
        assertNotNull(loader, "the notes are still to come");

        List<@Nullable String> notes = new ArrayList<>();
        loader.load(notes::add);
        pending.removeFirst().accept(newer("* faster"));
        assertEquals(List.of("* faster"), notes);
    }

    @Test
    void notesOfAnotherReleaseAreNotShownUnderTheKnownOne() {
        settings.setLatestReleaseVersion(NEWER);
        settings.setLastUpdateCheckOkEpoch(System.currentTimeMillis());
        updates.showUpdate();

        List<@Nullable String> notes = new ArrayList<>();
        loaders.getFirst().load(notes::add);
        pending.removeFirst()
                .accept(new UpdateService.Outcome(true, new ReleaseInfo("1000.0.0", "", "", "* other"), null));
        assertEquals(1, notes.size());
        assertNull(notes.getFirst(), "another release's notes would not match the version shown");
    }
}
