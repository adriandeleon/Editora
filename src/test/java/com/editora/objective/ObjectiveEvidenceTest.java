package com.editora.objective;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence (O4, docs/design/ade/objectives.md): a criterion checked by tests is met only by a test run Editora observed
 * at the current files; a report never meets it; a change to the files makes the run stale.
 */
class ObjectiveEvidenceTest {

    private static final long T0 = 1_000;

    private static long clock = 10_000;

    /** An observed run in {@code folder} at files {@code tree}: every test, or none, passing or not. */
    static Evidence observed(String folder, String tree, int exitCode, boolean whole) {
        return observed(folder, tree, exitCode, whole, List.of());
    }

    static Evidence observed(
            String folder, String tree, int exitCode, boolean whole, List<Evidence.ClassResult> classes) {
        long at = clock += 1_000;
        int failed = exitCode == 0 ? 0 : 1;
        return new Evidence(
                "",
                Evidence.Source.OBSERVED,
                "",
                "Maven test",
                folder,
                whole,
                exitCode,
                3,
                failed,
                0,
                classes,
                new WorkspaceRevision("head", tree),
                false,
                at,
                at + 500,
                false,
                0);
    }

    /** A check the agent ran in its own shell and said passed. */
    static Evidence reported(boolean passed) {
        long at = clock += 1_000;
        return new Evidence(
                "",
                Evidence.Source.REPORTED,
                "chat-1",
                "mvn test",
                "/w",
                false,
                passed ? 0 : 1,
                0,
                0,
                0,
                List.of(),
                WorkspaceRevision.UNKNOWN,
                false,
                at,
                at + 500,
                false,
                0);
    }

    private static Objective testsChecked(String check) {
        Objective o = ObjectiveTransitions.create("o-1", "/p", "Retry payments", List.of("tests pass"), "chat-1", T0)
                .objective();
        return changed(o, new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, check));
    }

    private static ObjectiveTransitions.Changed apply(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1));
    }

    private static Objective changed(Objective o, ObjectiveCommand c) {
        return apply(o, c).objective();
    }

    private static Criterion.Status c1(Objective o) {
        return o.criterion("c1").orElseThrow().status();
    }

    @Test
    void aTestCriterionIsMetOnlyByAPassingRunObservedAtKnownFiles() {
        Objective o = testsChecked("");
        assertEquals(Criterion.Status.UNVERIFIED, c1(o), "no run yet");
        Objective failed = changed(o, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 1, true)));
        assertEquals(Criterion.Status.NOT_MET, c1(failed));
        Objective passed = changed(failed, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 0, true)));
        assertEquals(Criterion.Status.MET, c1(passed));
        assertTrue(passed.allMet());
    }

    @Test
    void aClaimAloneNeverMeetsACriterion() {
        Objective o = testsChecked("");
        ObjectiveTransitions.Changed reported = apply(o, new ObjectiveCommand.RecordEvidence(reported(true)));
        assertEquals(Criterion.Status.UNVERIFIED, c1(reported.objective()), "the agent's own run, reported");
        assertEquals(1, reported.objective().evidence().size(), "kept, and shown for what it is");
        assertEquals(
                Evidence.Source.REPORTED,
                reported.objective().evidence().getFirst().source());
        assertEquals("e1=REPORTED", reported.events().getFirst().detail());
        assertEquals(
                "byEvidence",
                assertInstanceOf(
                                ObjectiveTransitions.Refused.class,
                                ObjectiveTransitions.apply(
                                        reported.objective(),
                                        new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET),
                                        T0 + 2))
                        .reason(),
                "nobody's word marks it, the developer's either: only an observed run");
        assertFalse(reported.objective().allMet());
    }

    @Test
    void aReportChangesNothingEvenOneThatSaysItRanEveryTestAtTheseFiles() {
        Objective met = changed(testsChecked(""), new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 0, true)));
        assertEquals(Criterion.Status.MET, c1(met));
        Evidence claim = new Evidence(
                "",
                Evidence.Source.REPORTED,
                "chat-1",
                "mvn test",
                "/w",
                true,
                1,
                0,
                9,
                0,
                List.of(new Evidence.ClassResult("com.example.ParserTest", 0, 9)),
                new WorkspaceRevision("head", "t1"),
                false,
                clock += 1_000,
                clock + 500,
                false,
                0);
        Objective after = changed(met, new ObjectiveCommand.RecordEvidence(claim));
        assertEquals(Criterion.Status.MET, c1(after), "the observed run decides, not the newer report");
        Objective none = changed(testsChecked(""), new ObjectiveCommand.RecordEvidence(claim));
        assertEquals(Criterion.Status.UNVERIFIED, c1(none), "and alone it decides nothing");
    }

    @Test
    void aRunOfOnlySomeTestsDoesNotMeetACriterionOnAllOfThem() {
        Objective o = testsChecked("");
        Objective narrowed = changed(
                o,
                new ObjectiveCommand.RecordEvidence(observed(
                        "/w", "t1", 0, false, List.of(new Evidence.ClassResult("com.example.ParserTest", 3, 0)))));
        assertEquals(Criterion.Status.UNVERIFIED, c1(narrowed), "one class ran, not every test");
    }

    @Test
    void aCriterionOnATestClassIsMetByARunThatRanItAndItPassed() {
        Objective o = testsChecked("ParserTest");
        List<Evidence.ClassResult> passing = List.of(
                new Evidence.ClassResult("com.example.ParserTest", 3, 0),
                new Evidence.ClassResult("com.example.LexerTest", 1, 1));
        Objective run = changed(o, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 1, true, passing)));
        assertEquals(Criterion.Status.MET, c1(run), "its class passed, though another failed");
        Objective other = testsChecked("LexerTest");
        assertEquals(
                Criterion.Status.NOT_MET,
                c1(changed(other, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 1, true, passing)))));
        Objective absent = testsChecked("ScannerTest");
        assertEquals(
                Criterion.Status.UNVERIFIED,
                c1(changed(absent, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 0, true, passing)))),
                "a run that did not run it says nothing of it");
    }

    @Test
    void anEditAfterTheRunMakesItStale() {
        Objective o = testsChecked("");
        Objective met = changed(o, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 0, true)));
        assertEquals(Criterion.Status.MET, c1(met));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        met, new ObjectiveCommand.FilesRead("/w", new WorkspaceRevision("head", "t1")), T0 + 2),
                "the same files: still met");
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        met, new ObjectiveCommand.FilesRead("/other", new WorkspaceRevision("head", "t2")), T0 + 2),
                "another folder's files say nothing of it");
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        met, new ObjectiveCommand.FilesRead("/w", WorkspaceRevision.UNKNOWN), T0 + 2),
                "files that could not be read cannot tell");
        ObjectiveTransitions.Changed edited =
                apply(met, new ObjectiveCommand.FilesRead("/w", new WorkspaceRevision("head", "t2")));
        assertEquals(Criterion.Status.STALE, c1(edited.objective()));
        assertFalse(edited.objective().allMet(), "a stale run meets nothing");
        assertTrue(edited.objective().evidence().getFirst().stale());
        assertEquals(
                List.of(ObjectiveEvent.Kind.EVIDENCE_STALE, ObjectiveEvent.Kind.CRITERION),
                edited.events().stream().map(ObjectiveEvent::kind).toList());
        assertEquals("c1=STALE", edited.events().get(1).detail());
        Objective again =
                changed(edited.objective(), new ObjectiveCommand.RecordEvidence(observed("/w", "t2", 0, true)));
        assertEquals(Criterion.Status.MET, c1(again), "a new run at the files now meets it again");
    }

    @Test
    void aNewRunAtOtherFilesMakesTheOlderOnesStale() {
        Objective o = testsChecked("");
        Objective first = changed(o, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 0, true)));
        ObjectiveTransitions.Changed second = apply(
                first,
                new ObjectiveCommand.RecordEvidence(observed(
                        "/w", "t2", 0, false, List.of(new Evidence.ClassResult("com.example.ParserTest", 1, 0)))));
        assertTrue(second.objective().evidence().getFirst().stale(), "the files moved between the runs");
        assertEquals(Criterion.Status.STALE, c1(second.objective()), "and the narrow run does not cover every test");
    }

    @Test
    void aRunWhoseFilesMovedOrCouldNotBeReadMeetsNothing() {
        Objective o = testsChecked("");
        Evidence base = observed("/w", "t1", 0, true);
        Evidence moved = new Evidence(
                "",
                base.source(),
                "",
                base.command(),
                base.folder(),
                true,
                0,
                3,
                0,
                0,
                List.of(),
                base.revision(),
                true,
                base.startedAt(),
                base.finishedAt(),
                false,
                0);
        assertEquals(Criterion.Status.STALE, c1(changed(o, new ObjectiveCommand.RecordEvidence(moved))));
        Evidence unknown = new Evidence(
                "",
                base.source(),
                "",
                base.command(),
                base.folder(),
                true,
                0,
                3,
                0,
                0,
                List.of(),
                WorkspaceRevision.UNKNOWN,
                false,
                base.startedAt(),
                base.finishedAt(),
                false,
                0);
        assertEquals(Criterion.Status.STALE, c1(changed(o, new ObjectiveCommand.RecordEvidence(unknown))));
    }

    @Test
    void theSameRunIsRecordedOnceAndIdsCountOn() {
        Objective o = testsChecked("");
        Evidence run = observed("/w", "t1", 0, true);
        Objective once = changed(o, new ObjectiveCommand.RecordEvidence(run));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(once, new ObjectiveCommand.RecordEvidence(run), T0 + 2));
        Objective many = once;
        for (int i = 0; i < Objective.MAX_EVIDENCE + 5; i++) {
            many = changed(many, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 0, true)));
        }
        assertEquals(Objective.MAX_EVIDENCE, many.evidence().size(), "the oldest go");
        assertEquals(
                "e" + (Objective.MAX_EVIDENCE + 6), many.evidence().getLast().id(), "ids are never reused");
    }

    @Test
    void settingHowACriterionIsCheckedUnchecksItAndEvidenceDecidesAtOnce() {
        Objective o = ObjectiveTransitions.create("o-1", "/p", "Retry", List.of("tests pass"), "chat-1", T0)
                .objective();
        Objective ticked = changed(o, new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET));
        Objective withRun = changed(ticked, new ObjectiveCommand.RecordEvidence(observed("/w", "t1", 1, true)));
        assertEquals(Criterion.Status.MET, c1(withRun), "a manual criterion is the developer's, whatever ran");
        ObjectiveTransitions.Changed tests =
                apply(withRun, new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, "  "));
        assertEquals(Criterion.Status.NOT_MET, c1(tests.objective()), "the recorded run failed");
        assertEquals("c1=TEST", tests.events().getFirst().detail());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        tests.objective(), new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, ""), T0 + 2));
        Objective manual = changed(tests.objective(), new ObjectiveCommand.SetCheck("c1", Criterion.Kind.MANUAL, "x"));
        assertEquals(Criterion.Status.UNVERIFIED, c1(manual), "by hand again: the developer ticks it anew");
        assertEquals("", manual.criterion("c1").orElseThrow().check());
        assertEquals(
                "kindNotYet",
                assertInstanceOf(
                                ObjectiveTransitions.Refused.class,
                                ObjectiveTransitions.apply(
                                        manual, new ObjectiveCommand.SetCheck("c1", Criterion.Kind.COVERAGE, ""), T0))
                        .reason());
        assertEquals(
                "unknownCriterion",
                assertInstanceOf(
                                ObjectiveTransitions.Refused.class,
                                ObjectiveTransitions.apply(
                                        manual, new ObjectiveCommand.SetCheck("c9", Criterion.Kind.TEST, ""), T0))
                        .reason());
    }

    @Test
    void aRevisionKeepsHowAKeptCriterionIsChecked() {
        Objective o = changed(
                testsChecked("ParserTest"),
                new ObjectiveCommand.Revise(
                        ObjectiveSpec.of("Retry payments safely", List.of("tests pass", "docs updated"))));
        assertEquals(Criterion.Kind.TEST, o.criterion("c1").orElseThrow().kind());
        assertEquals("ParserTest", o.criterion("c1").orElseThrow().check());
        assertEquals(Criterion.Kind.MANUAL, o.criterion("c2").orElseThrow().kind());
    }

    @Test
    void aTestClassNameIsOneWordAndBounded() {
        assertEquals("ParserTest", Criterion.cleanCheck(Criterion.Kind.TEST, "  ParserTest  more words"));
        assertEquals(
                Criterion.MAX_CHECK,
                Criterion.cleanCheck(Criterion.Kind.TEST, "x".repeat(500)).length());
        assertEquals("", new Criterion("c1", "t", Criterion.Kind.MANUAL, "Kept?", Criterion.Status.MET, 0).check());
    }

    @Test
    void theNewestRunOfWhatItNamesDecides() {
        List<Evidence> list = new ArrayList<>();
        list.add(observed("/w", "t1", 0, true).withId("e1"));
        list.add(observed("/w", "t1", 1, true).withId("e2"));
        Criterion tests = new Criterion("c1", "t", Criterion.Kind.TEST, "", Criterion.Status.UNVERIFIED, 0);
        assertEquals(Criterion.Status.NOT_MET, EvidenceRules.status(tests, list));
        assertEquals("e2", EvidenceRules.basis(tests, list).orElseThrow().id());
        list.add(reported(true).withId("e3"));
        assertEquals(Criterion.Status.NOT_MET, EvidenceRules.status(tests, list), "a later report changes nothing");
        assertEquals(List.of("e1", "e2"), EvidenceRules.staleAt(list, "/w", new WorkspaceRevision("h", "t9")));
    }

    /** A run of {@code ParserTest} on the base that showed {@code result}, its counts as such a run has them. */
    static Evidence onBase(FailBefore.Result result) {
        long at = clock += 1_000;
        boolean failed = result.failed();
        return new Evidence(
                "",
                Evidence.Source.OBSERVED,
                "",
                "Maven -Dtest=ParserTest test",
                "/w",
                false,
                result == FailBefore.Result.PASSES ? 0 : 1,
                failed ? 1 : 2,
                failed ? 1 : 0,
                0,
                List.of(new Evidence.ClassResult("demo.ParserTest", failed ? 1 : 2, failed ? 1 : 0)),
                new WorkspaceRevision("head", "t1"),
                false,
                at,
                at + 500,
                false,
                0,
                new FailBefore(result, failed ? "AssertionFailedError" : "", "b0", "ParserTest"));
    }

    @Test
    void aRunOnTheBaseNeverDecidesACriterionItRanOtherCode() {
        // O5: it passed or failed on the old code, which says nothing of the files now
        Objective o = testsChecked("ParserTest");
        Objective passedBefore = changed(o, new ObjectiveCommand.RecordEvidence(onBase(FailBefore.Result.PASSES)));
        assertEquals(Criterion.Status.UNVERIFIED, c1(passedBefore), "a pass on the old code meets nothing");
        Objective met = changed(
                passedBefore,
                new ObjectiveCommand.RecordEvidence(
                        observed("/w", "t1", 0, false, List.of(new Evidence.ClassResult("demo.ParserTest", 2, 0)))));
        assertEquals(Criterion.Status.MET, c1(met));
        Objective failedBefore =
                changed(met, new ObjectiveCommand.RecordEvidence(onBase(FailBefore.Result.FAILS_ASSERTION)));
        assertEquals(Criterion.Status.MET, c1(failedBefore), "a newer failure on the old code unmeets nothing");
        assertTrue(failedBefore.evidence().getLast().failBefore() != null);
        assertFalse(failedBefore.evidence().getLast().testRun());
    }

    @Test
    void aRunOnTheBaseIsLoggedByItsIdAndResultAndCountedOnceAsItsOwnRun() {
        Objective o = testsChecked("ParserTest");
        Evidence run = onBase(FailBefore.Result.FAILS_ERROR);
        ObjectiveTransitions.Changed c = apply(o, new ObjectiveCommand.RecordEvidence(run));
        assertEquals(ObjectiveEvent.Kind.FAIL_BEFORE, c.events().getFirst().kind());
        assertEquals("e1=FAILS_ERROR", c.events().getFirst().detail(), "the id and the result, never a name");
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(c.objective(), new ObjectiveCommand.RecordEvidence(run), T0 + 2));
        Evidence sameTimeTestRun = new Evidence(
                "",
                run.source(),
                run.runId(),
                run.command(),
                run.folder(),
                false,
                0,
                2,
                0,
                0,
                run.classes(),
                run.revision(),
                false,
                run.startedAt(),
                run.finishedAt(),
                false,
                0);
        assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(c.objective(), new ObjectiveCommand.RecordEvidence(sameTimeTestRun), T0 + 2),
                "a test run is not the run on the base, whatever else they share");
    }

    @Test
    void theBaseIsTakenOnceAndNeverMovedByALaterTurn() {
        Objective o = testsChecked("");
        assertFalse(o.base().known(), "none until a turn begins");
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(o, new ObjectiveCommand.SetBase(WorkspaceRevision.UNKNOWN), T0 + 1),
                "an unread base is no base");
        ObjectiveTransitions.Changed set =
                apply(o, new ObjectiveCommand.SetBase(new WorkspaceRevision("h0", "b0b0b0b0b0b0")));
        assertEquals("b0b0b0b0b0b0", set.objective().base().tree());
        assertEquals(ObjectiveEvent.Kind.BASE, set.events().getFirst().kind());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        set.objective(), new ObjectiveCommand.SetBase(new WorkspaceRevision("h1", "c1c1c1")), T0 + 2),
                "the files before its first turn stay its base");
        Objective revised = changed(
                set.objective(),
                new ObjectiveCommand.Revise(new ObjectiveSpec(
                        "Retry payments twice",
                        "",
                        List.of("tests pass"),
                        set.objective().policy())));
        assertEquals("b0b0b0b0b0b0", revised.base().tree(), "a revision keeps it");
    }
}
