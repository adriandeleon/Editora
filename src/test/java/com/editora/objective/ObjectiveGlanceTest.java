package com.editora.objective;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a glance should tell (C3, docs/design/ade/comparison-plan.md): criteria the lead's agent suggests, each waiting
 * for the developer to add or drop; how an objective ended; the files its turns changed; a budget set before it
 * starts; how full a transcript's context is; and the starter recipe the composer creates.
 */
class ObjectiveGlanceTest {

    private static final long T0 = 1_000;

    @TempDir
    Path dir;

    private static Objective made(String... criteria) {
        return ObjectiveTransitions.create(
                        "o-1", "/p", ObjectiveSpec.of("Retry payments", List.of(criteria)), "c-1", T0)
                .objective();
    }

    private static ObjectiveTransitions.Changed changedWith(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1));
    }

    private static Objective changed(Objective o, ObjectiveCommand c) {
        return changedWith(o, c).objective();
    }

    private static String refused(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, c, T0 + 1))
                .reason();
    }

    private static void unchanged(Objective o, ObjectiveCommand c) {
        assertInstanceOf(ObjectiveTransitions.Unchanged.class, ObjectiveTransitions.apply(o, c, T0 + 1));
    }

    @Test
    void suggestionsWaitUntilTheDeveloperAddsOrDropsEach() {
        Objective o = made("Retries are logged");
        ObjectiveTransitions.Changed said = changedWith(
                o,
                new ObjectiveCommand.Suggest(List.of(
                        "  A failed retry is reported ", "Retries are logged", "", "A failed retry is reported")));
        Objective suggested = said.objective();
        assertEquals(
                List.of("A failed retry is reported"),
                suggested.suggested(),
                "stripped; a criterion, a blank and a repeat skipped");
        assertEquals(
                List.of("1"), said.events().stream().map(ObjectiveEvent::detail).toList());
        assertEquals(ObjectiveEvent.Kind.SUGGESTED, said.events().getFirst().kind());
        assertEquals(1, suggested.criteria().size(), "a suggestion is not a criterion");
        unchanged(suggested, new ObjectiveCommand.Suggest(List.of("A failed retry is reported")));

        ObjectiveTransitions.Changed add =
                changedWith(suggested, new ObjectiveCommand.AddSuggestion("A failed retry is reported"));
        Objective added = add.objective();
        assertEquals(
                List.of("Retries are logged", "A failed retry is reported"),
                added.criteria().stream().map(Criterion::text).toList());
        assertEquals("c2", added.criteria().get(1).id(), "numbered after the others");
        assertEquals(Criterion.Kind.MANUAL, added.criteria().get(1).kind());
        assertEquals(List.of(), added.suggested());
        assertEquals(suggested.revision() + 1, added.revision(), "a revision, as an edit is");
        assertEquals(
                List.of(ObjectiveEvent.Kind.SUGGESTION_ADDED, ObjectiveEvent.Kind.REVISED),
                add.events().stream().map(ObjectiveEvent::kind).toList());
        assertEquals("c2", add.events().getFirst().detail());
        assertEquals("unknownSuggestion", refused(added, new ObjectiveCommand.AddSuggestion("Something else")));

        Objective two = changed(o, new ObjectiveCommand.Suggest(List.of("Logged once", "Reported once")));
        Objective dropped = changed(two, new ObjectiveCommand.DropSuggestion("Logged once"));
        assertEquals(List.of("Reported once"), dropped.suggested());
        assertEquals(o.criteria(), dropped.criteria(), "dropping adds nothing");
        unchanged(dropped, new ObjectiveCommand.DropSuggestion("Logged once"));

        // Typed in by hand through an edit, a suggestion is no longer waiting.
        Objective typed = changed(
                two,
                new ObjectiveCommand.Revise(
                        ObjectiveSpec.of("Retry payments", List.of("Retries are logged", "Logged once"))));
        assertEquals(List.of("Reported once"), typed.suggested());
    }

    @Test
    void suggestionsAreCappedAndRefusedOnceEnded() {
        List<String> many = new ArrayList<>();
        for (int i = 1; i <= Objective.MAX_SUGGESTED + 2; i++) {
            many.add("Criterion " + i);
        }
        Objective full = changed(made(), new ObjectiveCommand.Suggest(many));
        assertEquals(Objective.MAX_SUGGESTED, full.suggested().size(), "at most " + Objective.MAX_SUGGESTED);
        assertEquals("tooManySuggestions", refused(full, new ObjectiveCommand.Suggest(List.of("One more"))));
        String longText = "x".repeat(Objective.MAX_SUGGESTION + 50);
        Objective cut = changed(made(), new ObjectiveCommand.Suggest(List.of(longText)));
        assertEquals(Objective.MAX_SUGGESTION, cut.suggested().getFirst().length(), "a long one is cut");

        Objective cancelled = changed(made(), new ObjectiveCommand.Cancel());
        assertEquals("ended", refused(cancelled, new ObjectiveCommand.Suggest(List.of("Late"))));
    }

    @Test
    void howItEndedIsItsReason() {
        Objective review = changed(changed(made(), new ObjectiveCommand.RunWorking()), new ObjectiveCommand.RunDone());
        assertEquals(
                Objective.Reasons.ACCEPTED,
                changed(review, new ObjectiveCommand.Accept(false)).stateReason());
        Objective unmetReview =
                changed(changed(made("Logged"), new ObjectiveCommand.RunWorking()), new ObjectiveCommand.RunDone());
        assertEquals(
                Objective.Reasons.ACCEPTED_UNMET,
                changed(unmetReview, new ObjectiveCommand.Accept(true)).stateReason());
        Objective committing =
                changed(review, new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.COMMIT, false));
        assertEquals(
                Objective.Reasons.COMMITTED,
                changed(committing, new ObjectiveCommand.Integrated()).stateReason());
        Objective opening = changed(unmetReview, new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.PR, true));
        assertEquals(
                Objective.Reasons.PR_OPENED_UNMET,
                changed(opening, new ObjectiveCommand.Integrated()).stateReason());
    }

    @Test
    void aBudgetSetBeforeTheStartIsItsFromTheStart() {
        Budget limits = Budget.NONE.limits(20, 0, 5);
        ObjectiveSpec spec = new ObjectiveSpec("Retry payments", "", List.of(), ObjectivePolicy.DEFAULT, null, limits);
        ObjectiveTransitions.Changed made = ObjectiveTransitions.create("o-1", "/p", spec, "c-1", T0);
        assertEquals(20, made.objective().budget().maxTurns());
        assertEquals(5.0, made.objective().budget().maxCost());
        assertEquals(0, made.objective().budget().turns(), "nothing spent");
        assertEquals(
                List.of(ObjectiveEvent.Kind.CREATED, ObjectiveEvent.Kind.BUDGET_SET),
                made.events().stream().map(ObjectiveEvent::kind).toList());
        ObjectiveTransitions.Changed draft = ObjectiveTransitions.createDraft("o-2", "/p", spec, T0);
        assertEquals(20, draft.objective().budget().maxTurns(), "a draft keeps it too");
        assertEquals(
                List.of(ObjectiveEvent.Kind.CREATED),
                ObjectiveTransitions.create("o-3", "/p", ObjectiveSpec.of("x", List.of()), "c-1", T0).events().stream()
                        .map(ObjectiveEvent::kind)
                        .toList(),
                "no limits, no budget event");
        Budget spent = new Budget(1, 2, 3, 4, 5, List.of());
        assertEquals(
                Budget.NONE.limits(1, 2, 3),
                new ObjectiveSpec("x", "", List.of(), ObjectivePolicy.DEFAULT, null, spent).limits(),
                "a spec carries limits only, nothing spent");
    }

    @Test
    void theFilesChangedAreEachTurnsFilesOnce() {
        ObjectiveReview review = ObjectiveReview.NONE
                .withTurn(new TurnRecord("c-1", 1, T0, List.of("b.txt", "a.txt"), List.of()))
                .withTurn(new TurnRecord("c-1", 2, T0, List.of("a.txt", "c.txt"), List.of()));
        assertEquals(List.of("a.txt", "b.txt", "c.txt"), review.files());
        assertEquals(List.of(), ObjectiveReview.NONE.files());
    }

    @Test
    void suggestionsAreStoredAndAnOlderIndexHasNone() throws Exception {
        ObjectiveStore store = new ObjectiveStore(dir);
        Objective o = store.create(null, "/p", ObjectiveSpec.of("Retry payments", List.of()), "c-1", T0);
        store.apply(o.id(), new ObjectiveCommand.Suggest(List.of("Retries are logged")), T0 + 1);
        assertEquals(
                List.of("Retries are logged"),
                new ObjectiveStore(dir).find(o.id()).orElseThrow().suggested());
        assertTrue(
                Files.readString(store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME))
                        .contains("\"schemaVersion\" : " + ObjectiveStore.SCHEMA_VERSION),
                "written as schema " + ObjectiveStore.SCHEMA_VERSION);
        assertTrue(ObjectiveStore.SCHEMA_VERSION >= 9, "9 was one more for the suggestions a downgrade would lose");
        assertEquals(
                List.of(),
                ObjectiveStoreJson.readSuggested(com.fasterxml.jackson.databind.node.MissingNode.getInstance()));
    }

    @Test
    void theBriefListsTheSuggestionsAndSaysHowToSuggest() {
        Objective o = changed(made(), new ObjectiveCommand.Suggest(List.of("Retries are logged")));
        String brief = ObjectiveBrief.of(o, s -> s);
        assertTrue(brief.contains("- Retries are logged"), brief);
        assertTrue(brief.contains("(not criteria yet)"), brief);
        assertTrue(brief.contains(ObjectiveBrief.SUGGEST), brief);
    }

    @Test
    void aTranscriptSaysHowFullItsContextIs() {
        TranscriptModel t = new TranscriptModel();
        assertEquals(-1, t.contextPercent(), "not said yet");
        t.add(new TranscriptEvent.ContextUse(90_000, 100_000));
        assertEquals(90, t.contextPercent());
        t.add(new TranscriptEvent.ContextUse(5, 0));
        assertEquals(-1, t.contextPercent(), "no size, no share");
        t.add(new TranscriptEvent.ContextUse(150, 100));
        assertEquals(100, t.contextPercent(), "never past full");
    }

    @Test
    void theStarterRecipeIsWrittenNeverOverAFileAndIsUsable() throws Exception {
        Path first = RecipeLoader.createStarter(dir);
        assertEquals(dir.resolve(RecipeLoader.FOLDER).resolve("feature.json"), first);
        Path second = RecipeLoader.createStarter(dir);
        assertEquals("feature-2.json", second.getFileName().toString(), "never over the first");
        List<RecipeLoader.Entry> entries = RecipeLoader.list(dir);
        assertEquals(2, entries.size());
        for (RecipeLoader.Entry e : entries) {
            assertNotNull(e.recipe(), "the starter reads as a recipe: " + e);
        }
    }
}
