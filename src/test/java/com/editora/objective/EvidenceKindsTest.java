package com.editora.objective;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence beyond tests (C4, docs/design/ade/objectives.md): a criterion checked by a build, static analysis,
 * diagnostics, a file or one test method is met only by evidence of that kind that covers what it names.
 */
class EvidenceKindsTest {

    private static long clock = 10_000;

    @TempDir
    Path config;

    private static Evidence check(Evidence.Kind kind, String command, int exit, Evidence.Issues issues) {
        long at = clock += 1_000;
        return Evidence.check(
                kind, command, "/w", exit, 1, 0, issues, new WorkspaceRevision("h", "t1"), false, at, at + 500);
    }

    private static Evidence build(String command, int exit) {
        return check(Evidence.Kind.BUILD, command, exit, Evidence.Issues.NONE);
    }

    private static Criterion criterion(Criterion.Kind kind, String check) {
        return new Criterion("c1", "it holds", kind, check, Criterion.Status.UNVERIFIED, 0);
    }

    private static Criterion.Status status(Criterion.Kind kind, String check, Evidence... evidence) {
        return EvidenceRules.status(criterion(kind, check), List.of(evidence));
    }

    private static Objective changed(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, 2_000))
                .objective();
    }

    @Test
    void aBuildMeetsABuildCriterionAndNothingElse() {
        Evidence passed = build("Maven -q package", 0);
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.BUILD, "", passed));
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.BUILD, "package", passed));
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.BUILD, "install", passed), "another task");
        assertEquals(Criterion.Status.NOT_MET, status(Criterion.Kind.BUILD, "", passed, build("Maven compile", 1)));
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.TEST, "", passed), "a build runs no tests");
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.ANALYSIS, "package", passed));
        assertEquals(
                Criterion.Status.UNVERIFIED,
                status(Criterion.Kind.BUILD, "", ObjectiveEvidenceTest.observed("/w", "t1", 0, true)),
                "a test run is no build");
        assertEquals(Criterion.Status.STALE, status(Criterion.Kind.BUILD, "", passed.staled(9)));
    }

    /** A build of one module says nothing of the others. */
    @Test
    void aPartOfTheProjectDoesNotMeetTheWhole() {
        Evidence core = build("Maven -pl core package", 0);
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.BUILD, "", core));
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.BUILD, "package", core));
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.BUILD, "package -pl core", core), "it asked for it");
        assertEquals(
                Criterion.Status.UNVERIFIED, status(Criterion.Kind.BUILD, "package -pl web", core), "another module");
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.BUILD, "", build("Gradle :app:assemble", 0)));
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.BUILD, "", build("Go build ./...", 0)));
    }

    @Test
    void diagnosticsMeetNoNewProblemsOrNoErrors() {
        Evidence oldWarning = check(Evidence.Kind.DIAGNOSTICS, "", 0, new Evidence.Issues(0, 2, 0));
        Evidence newWarning = check(Evidence.Kind.DIAGNOSTICS, "", 0, new Evidence.Issues(0, 2, 1));
        Evidence error = check(Evidence.Kind.DIAGNOSTICS, "", 0, new Evidence.Issues(1, 0, 1));
        Evidence unfinished = check(Evidence.Kind.DIAGNOSTICS, "", 1, new Evidence.Issues(0, 0, 0));
        String fresh = Criterion.NEW_ISSUES;
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.DIAGNOSTICS, fresh, oldWarning));
        assertEquals(Criterion.Status.NOT_MET, status(Criterion.Kind.DIAGNOSTICS, fresh, newWarning));
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.DIAGNOSTICS, "", newWarning), "no errors is enough");
        assertEquals(Criterion.Status.NOT_MET, status(Criterion.Kind.DIAGNOSTICS, "", error));
        assertEquals(
                Criterion.Status.NOT_MET,
                status(Criterion.Kind.DIAGNOSTICS, fresh, unfinished),
                "a file nobody could check is not a clean one");
        Evidence noBase = check(Evidence.Kind.DIAGNOSTICS, "", 0, new Evidence.Issues(0, 0, Evidence.Issues.UNKNOWN));
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.DIAGNOSTICS, fresh, noBase));
    }

    @Test
    void aFileMeetsOnlyItsOwnCriterion() {
        Evidence there = check(Evidence.Kind.ARTIFACT, "target/a.jar", 0, Evidence.Issues.NONE);
        Evidence older = check(Evidence.Kind.ARTIFACT, "target/a.jar", Evidence.OLDER, Evidence.Issues.NONE);
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.ARTIFACT, "target\\a.jar", there));
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.ARTIFACT, "target/b.jar", there));
        assertEquals(Criterion.Status.NOT_MET, status(Criterion.Kind.ARTIFACT, "target/a.jar", there, older));
    }

    private static Evidence methods(Evidence.MethodResult... methods) {
        return ObjectiveEvidenceTest.observed(
                        "/w", "t1", 1, false, List.of(new Evidence.ClassResult("demo.RetryPolicyTest", 1, 1)))
                .withMethods(List.of(methods));
    }

    /** The blueprint's own example: {@code RetryPolicyTest#shouldLimitRetries}. */
    @Test
    void oneMethodMeetsItsCriterionWhateverElseInItsClassFailed() {
        Evidence run = methods(
                new Evidence.MethodResult("demo.RetryPolicyTest", "shouldLimitRetries", 3, 0),
                new Evidence.MethodResult("demo.RetryPolicyTest", "shouldBackOff", 0, 1));
        assertEquals(Criterion.Status.MET, status(Criterion.Kind.TEST, "RetryPolicyTest#shouldLimitRetries", run));
        assertEquals(
                Criterion.Status.MET, status(Criterion.Kind.TEST, "demo.RetryPolicyTest#shouldLimitRetries()", run));
        assertEquals(Criterion.Status.NOT_MET, status(Criterion.Kind.TEST, "RetryPolicyTest#shouldBackOff", run));
        assertEquals(Criterion.Status.NOT_MET, status(Criterion.Kind.TEST, "RetryPolicyTest", run));
        assertEquals(Criterion.Status.UNVERIFIED, status(Criterion.Kind.TEST, "RetryPolicyTest#gone", run));
        assertEquals(1, run.failedOf("RetryPolicyTest#shouldBackOff"));
        assertEquals("ParserTest", criterion(Criterion.Kind.TEST, "ParserTest#").check(), "no method named");
    }

    @Test
    void aLargeRunKeepsTheMethodsCriteriaNameAndThoseThatFailed() {
        List<Evidence.MethodResult> many = new ArrayList<>();
        for (int i = 0; i < 5_000; i++) {
            many.add(new Evidence.MethodResult("demo.BigTest", "m" + i, i == 4_000 ? 0 : 1, i == 4_000 ? 1 : 0));
        }
        Objective o = ObjectiveTransitions.create("o-1", "/w", "Retry", List.of("holds"), "chat", 1)
                .objective();
        o = changed(o, new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, "BigTest#m4999"));
        o = changed(
                o,
                new ObjectiveCommand.RecordEvidence(
                        ObjectiveEvidenceTest.observed("/w", "t1", 1, true).withMethods(many)));
        assertEquals(Criterion.Status.MET, o.criterion("c1").orElseThrow().status());
        assertEquals(
                List.of("m4999", "m4000"),
                o.evidence().getFirst().methods().stream()
                        .map(Evidence.MethodResult::method)
                        .toList());
    }

    @Test
    void anAnalysisOrAFileNeedsANameAndKindsForLaterAreRefused() {
        Objective o = ObjectiveTransitions.create("o-1", "/w", "Retry", List.of("holds"), "chat", 1)
                .objective();
        for (Criterion.Kind kind : List.of(Criterion.Kind.ANALYSIS, Criterion.Kind.ARTIFACT)) {
            assertEquals(
                    new ObjectiveTransitions.Refused("checkMissing"),
                    ObjectiveTransitions.apply(o, new ObjectiveCommand.SetCheck("c1", kind, " "), 2));
        }
        assertEquals(
                new ObjectiveTransitions.Refused("kindNotYet"),
                ObjectiveTransitions.apply(o, new ObjectiveCommand.SetCheck("c1", Criterion.Kind.COVERAGE, "80"), 2));
    }

    /** Many builds after it never push out the one test run a criterion rests on. */
    @Test
    void theEvidenceACriterionRestsOnIsNotPushedOut() {
        Objective o = ObjectiveTransitions.create("o-1", "/w", "Retry", List.of("holds"), "chat", 1)
                .objective();
        o = changed(o, new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, ""));
        o = changed(o, new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.observed("/w", "t1", 0, true)));
        for (int i = 0; i < Objective.MAX_EVIDENCE + 5; i++) {
            o = changed(o, new ObjectiveCommand.RecordEvidence(build("Maven compile", 0)));
        }
        assertEquals(Objective.MAX_EVIDENCE, o.evidence().size());
        assertEquals(Criterion.Status.MET, o.criterion("c1").orElseThrow().status());
        assertEquals("e1", o.evidence().getFirst().id());
    }

    @Test
    void kindsMethodsAndIssuesSurviveARestart() {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = store.create("/p", "Retry", List.of("builds", "quiet", "parses"), "chat-1", 100);
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c1", Criterion.Kind.BUILD, "package"), 200);
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c2", Criterion.Kind.DIAGNOSTICS, Criterion.NEW_ISSUES), 201);
        store.apply(
                o.id(), new ObjectiveCommand.SetCheck("c3", Criterion.Kind.TEST, "RetryPolicyTest#shouldBackOff"), 202);
        for (Evidence e : List.of(
                build("Maven package", 0),
                check(Evidence.Kind.DIAGNOSTICS, "", 0, new Evidence.Issues(0, 3, 2)),
                methods(new Evidence.MethodResult("demo.RetryPolicyTest", "shouldBackOff", 1, 0)))) {
            store.apply(o.id(), new ObjectiveCommand.RecordEvidence(e), 300);
        }
        Objective kept = store.find(o.id()).orElseThrow();
        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(kept, read);
        assertEquals(
                List.of(Criterion.Status.MET, Criterion.Status.NOT_MET, Criterion.Status.MET),
                read.criteria().stream().map(Criterion::status).toList());
        assertEquals(Evidence.Kind.OTHER, Evidence.Kind.parse("A_NEWER_KIND"));
    }

    @Test
    void theEndOfTheOutputIsKeptBesideTheIndexForTheOwnerAloneAndGoesWithItsEvidence() throws Exception {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = store.create("/p", "Retry", List.of("builds"), "chat-1", 100);
        String huge = "first\n" + "x".repeat(79).concat("\n").repeat(200) + "BUILD FAILURE";
        store.apply(o.id(), new ObjectiveCommand.RecordEvidence(build("Maven package", 1), huge), 200);
        store.apply(o.id(), new ObjectiveCommand.RecordEvidence(build("Maven package", 0)), 201);
        List<Evidence> list = store.find(o.id()).orElseThrow().evidence();
        assertTrue(list.get(0).output());
        assertFalse(list.get(1).output(), "it printed nothing");
        String kept = new ObjectiveStore(config).output(o.id(), "e1");
        assertTrue(kept.endsWith("BUILD FAILURE") && kept.startsWith("xxx"), "its end, from a line's start");
        assertTrue(kept.length() <= ObjectiveOutputs.MAX_CHARS);
        assertEquals("", store.output(o.id(), "e2"));
        assertFalse(
                Files.readString(store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME))
                        .contains("BUILD FAILURE"),
                "never in the index, which is written whole on each change");
        Path file = store.directory().resolve(o.id() + ".output").resolve("e1.txt");
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            assertEquals(
                    "rw-------",
                    java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        }
        for (int i = 0; i < Objective.MAX_EVIDENCE; i++) {
            store.apply(o.id(), new ObjectiveCommand.RecordEvidence(build("Maven compile", 0), "ok"), 300 + i);
        }
        assertFalse(Files.exists(file), "gone with its evidence");
    }
}
