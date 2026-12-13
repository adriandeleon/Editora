package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The card a side session leaves in its parent's transcript where it started (docs/ade-side-sessions.md, "Linked side
 * sessions"): its state as it is now, read from the catalog, each state with its words and glyph, drawn again when the
 * catalog changes, and Open and Open beside, which a deleted side session cannot use.
 */
@Tag("fx")
class AdeSideLinkCardFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final TranscriptEvent.SideStarted STARTED =
            new TranscriptEvent.SideStarted("child-1", "Port the migration test", 1_797_000_000_000L);

    /** The window's side: the record it reads, and what the buttons asked. */
    private static final class Window implements AdeSideNoteCard.Actions {
        final AtomicReference<@Nullable SessionRecord> child = new AtomicReference<>();
        final List<String> asked = new ArrayList<>();

        @Override
        public void open(String childId) {
            asked.add("open " + childId);
        }

        @Override
        public void openBeside(String childId) {
            asked.add("beside " + childId);
        }

        @Override
        public void review(String childId) {}

        @Override
        public Optional<SessionRecord> record(String childId) {
            return Optional.ofNullable(child.get());
        }
    }

    private static SessionRecord child(SessionRecord.Status status) {
        return SessionRecord.create("claude", "/src/alpha", "Port the migration test", 1_000L)
                .withStatus(status)
                .withWorktree("/w/port", "agent/port-test", "main");
    }

    @Test
    void eachStateSaysItselfWithItsOwnGlyphAndClass() {
        assertEquals(AdeSideLinkCard.State.GONE, AdeSideLinkCard.stateOf(null));
        assertEquals(
                AdeSideLinkCard.State.ARCHIVED,
                AdeSideLinkCard.stateOf(child(SessionRecord.Status.WORKING).withArchived(true)));
        java.util.Set<String> words = new java.util.HashSet<>();
        java.util.Set<String> classes = new java.util.HashSet<>();
        for (AdeSideLinkCard.State s : AdeSideLinkCard.State.values()) {
            assertTrue(classes.add(s.styleClass()), s + " has its own class");
            if (s != AdeSideLinkCard.State.UNKNOWN) {
                String text = AdeSideLinkCard.stateText(s);
                assertTrue(words.add(text), s + " says its own words: " + text);
                assertFalse(Character.isLetterOrDigit(text.codePointAt(0)), s + " starts with a glyph: " + text);
            }
        }
        assertEquals("◌ " + tr("ade.status.working"), AdeSideLinkCard.stateText(AdeSideLinkCard.State.WORKING));
        assertEquals(
                tr("ade.sideLink.lineState", STARTED.title(), "✓ " + tr("ade.status.done")),
                AdeSideLinkCard.line(STARTED, AdeSideLinkCard.State.DONE));
        assertEquals(
                tr("ade.sideLink.line", STARTED.title()), AdeSideLinkCard.line(STARTED, AdeSideLinkCard.State.UNKNOWN));
    }

    @Test
    void theCardFollowsTheSideSessionAsTheCatalogChanges() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Window window = new Window();
            window.child.set(child(SessionRecord.Status.WORKING));
            VBox card = AdeSideLinkCard.build(STARTED, window, window.child.get());
            Label status = (Label) card.lookup(".ade-side-link-status");
            assertEquals(AdeSideLinkCard.State.WORKING, AdeSideLinkCard.shown(card));
            assertEquals(AdeSideLinkCard.stateText(AdeSideLinkCard.State.WORKING), status.getText());
            assertEquals("⎇ agent/port-test", ((Label) card.lookup(".ade-side-note-detail")).getText());
            assertTrue(card.getAccessibleText().contains(tr("ade.status.working")), card.getAccessibleText());

            SessionRecord waiting = child(SessionRecord.Status.NEEDS_YOU);
            AdeSideLinkCard.show(card, STARTED, AdeSideLinkCard.stateOf(waiting), waiting);
            assertEquals(AdeSideLinkCard.State.NEEDS_YOU, AdeSideLinkCard.shown(card));
            assertTrue(card.getStyleClass().contains("ade-side-link-needs-you"));
            assertFalse(card.getStyleClass().contains("ade-side-link-working"), "one state at a time");

            List<Button> buttons = card.lookupAll(".ade-side-note-actions .button").stream()
                    .map(n -> (Button) n)
                    .toList();
            assertEquals(2, buttons.size(), "Open and Open beside");
            buttons.get(0).fire();
            buttons.get(1).fire();
            assertEquals(List.of("open child-1", "beside child-1"), window.asked);

            AdeSideLinkCard.show(card, STARTED, AdeSideLinkCard.State.GONE, null);
            assertEquals(AdeSideLinkCard.stateText(AdeSideLinkCard.State.GONE), status.getText());
            assertTrue(buttons.stream().allMatch(Button::isDisabled), "a deleted side session has nothing to open");
        });
    }

    /**
     * In the transcript: the event places one card, which reads the side session's state when it is built and again on
     * {@link AdeTranscript#sideSessionsChanged}, as the window calls it each time the catalog changes.
     */
    @Test
    void theTranscriptKeepsItsCardsCurrentWhenTheCatalogChanges() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Window window = new Window();
            window.child.set(child(SessionRecord.Status.WORKING));
            TranscriptModel model = new TranscriptModel();
            AdeTranscript transcript = new AdeTranscript(model, loc -> {});
            transcript.setSideNoteActions(window);
            transcript.attach();
            model.add(STARTED);
            assertEquals(1, transcript.sideLinks().size());
            AdeTranscriptEntry.SideLink link = transcript.sideLinks().getFirst();
            VBox card = (VBox) link.node(transcript);
            assertEquals(AdeSideLinkCard.State.WORKING, AdeSideLinkCard.shown(card));

            window.child.set(child(SessionRecord.Status.DONE));
            transcript.sideSessionsChanged();
            assertEquals(AdeSideLinkCard.State.DONE, AdeSideLinkCard.shown(card), "the card follows the catalog");
            assertEquals(AdeSideLinkCard.line(STARTED, AdeSideLinkCard.State.DONE), link.copyText());

            AdeTranscript past = new AdeTranscript(model, loc -> {}); // a log shown with no window behind it
            past.attach();
            VBox pastCard = (VBox) past.sideLinks().getFirst().node(past);
            assertEquals(AdeSideLinkCard.State.UNKNOWN, AdeSideLinkCard.shown(pastCard), "no state it cannot read");
            assertTrue(pastCard.lookupAll(".ade-side-note-actions .button").isEmpty(), "and no buttons");
        });
    }
}
