package com.editora.objective;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.config.SharedConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The objective store (docs/design/ade/gap-analysis.md §7, §8): index, event log, and what survives a restart. */
class ObjectiveStoreTest {

    @TempDir
    Path config;

    private Objective make(ObjectiveStore store, String runId) {
        return store.create("/p", "Retry payments", List.of("Three tries at most", "Tests pass"), runId, 100);
    }

    @Test
    void anObjectiveAndItsChangesSurviveARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.RunWorking(), 200);
        store.apply(o.id(), new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET), 300);

        ObjectiveStore again = new ObjectiveStore(config);
        Objective read = again.find(o.id()).orElseThrow();
        assertEquals(ObjectiveState.RUNNING, read.state());
        assertEquals("Retry payments", read.outcome());
        assertEquals(List.of("chat-1"), read.runIds());
        assertTrue(read.criterion("c1").orElseThrow().met());
        assertEquals(300, read.criterion("c1").orElseThrow().checkedAt());
        assertEquals(3, read.seq());
        assertEquals(store.find(o.id()).orElseThrow(), read);
    }

    @Test
    void eventsAreLoggedInOrderAndNumberingGoesOnAfterARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.RunWorking(), 200);
        store.apply(o.id(), new ObjectiveCommand.RunWorking(), 210); // unchanged: no event

        ObjectiveStore again = new ObjectiveStore(config);
        again.apply(o.id(), new ObjectiveCommand.RunDone(), 300);
        List<ObjectiveEvent> events = again.events(o.id());
        assertEquals(
                List.of(1L, 2L, 3L), events.stream().map(ObjectiveEvent::seq).toList());
        assertEquals(ObjectiveEvent.Kind.CREATED, events.get(0).kind());
        assertEquals(ObjectiveState.RUNNING, events.get(1).to());
        assertEquals(ObjectiveState.RUNNING, events.get(2).from());
        assertEquals(ObjectiveState.REVIEW_READY, events.get(2).to());
    }

    @Test
    void theEventLogIsTheOwnersAlone() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        Path log = store.eventLog(o.id());
        assertTrue(Files.isRegularFile(log));
        if (log.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(log)));
        }
    }

    @Test
    void aTornLastLineIsSkipped() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        Files.writeString(
                store.eventLog(o.id()),
                "{\"v\":1,\"seq\":2,\"ki",
                StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.APPEND);
        assertEquals(1, store.events(o.id()).size());
    }

    @Test
    void aChatWorksOnOneOpenObjectiveAtATime() {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        assertSame(o, store.openFor("chat-1").orElseThrow());
        assertThrows(IllegalStateException.class, () -> make(store, "chat-1"));
        store.apply(o.id(), new ObjectiveCommand.Cancel(), 200);
        assertTrue(store.openFor("chat-1").isEmpty());
        make(store, "chat-1"); // a cancelled objective frees the chat
        assertEquals(2, store.list().size());
    }

    @Test
    void anUnknownObjectiveIsRefused() {
        ObjectiveStore store = new ObjectiveStore(config);
        assertEquals(
                "unknown",
                assertInstanceOf(
                                ObjectiveTransitions.Refused.class,
                                store.apply("o-none", new ObjectiveCommand.Cancel(), 1))
                        .reason());
    }

    @Test
    void listenersHearEachChangeButNotAnUnchangedCommand() {
        ObjectiveStore store = new ObjectiveStore(config);
        List<List<Objective>> heard = new ArrayList<>();
        Runnable stop = store.observe(heard::add);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.RunWorking(), 200);
        store.apply(o.id(), new ObjectiveCommand.RunWorking(), 210);
        assertEquals(2, heard.size());
        stop.run();
        store.apply(o.id(), new ObjectiveCommand.RunDone(), 300);
        assertEquals(2, heard.size());
    }

    @Test
    void anUnreadableIndexIsSetAsideNotWrittenOver() throws IOException {
        Path dir = config.resolve(ObjectiveStore.DIRECTORY_NAME);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ObjectiveStore.INDEX_FILE_NAME), "{ not json");
        ObjectiveStore store = new ObjectiveStore(config);
        assertTrue(store.list().isEmpty());
        try (var files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("index.json.corrupt-")));
        }
    }

    @Test
    void anIndexFromANewerBuildIsCopiedBeforeThisOneWritesIt() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        make(store, "chat-1");
        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        String newer = Files.readString(index)
                .replace("\"schemaVersion\" : " + ObjectiveStore.SCHEMA_VERSION, "\"schemaVersion\" : 99");
        Files.writeString(index, newer);

        ObjectiveStore older = new ObjectiveStore(config);
        assertEquals(1, older.list().size(), "a newer index's objectives still read");
        assertTrue(Files.isRegularFile(store.directory().resolve("index.json.v99.bak")));
    }

    @Test
    void aBadEntryIsSkippedAndTheRestRead() throws IOException {
        Path dir = config.resolve(ObjectiveStore.DIRECTORY_NAME);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ObjectiveStore.INDEX_FILE_NAME), """
                {"schemaVersion":1,"objectives":[
                  {"id":"../bad","outcome":"x"},
                  {"id":"o-1","outcome":"Good","state":"SOMETHING_NEW","criteria":[{"id":"c1","text":"t","status":"MET"}],
                   "runIds":["chat-1"],"later":{"field":true}}
                ]}
                """);
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = store.find("o-1").orElseThrow();
        assertEquals(1, store.list().size());
        assertEquals(ObjectiveState.PAUSED, o.state(), "a newer build's state reads as paused");
        assertTrue(o.criterion("c1").orElseThrow().met());
        assertEquals(1, o.revision());
    }

    @Test
    void anIdeOnlyQuitNeverMakesTheFolder() {
        SharedConfig shared = new SharedConfig(config, false);
        assertTrue(shared.shutdown());
        assertFalse(Files.exists(config.resolve(ObjectiveStore.DIRECTORY_NAME)));
    }

    @Test
    void theChainRunsTasksInOrderAndTheQuitWaitsForThem() throws Exception {
        SharedConfig shared = new SharedConfig(config, false);
        ObjectiveStores stores = ObjectiveStores.of(shared);
        assertSame(stores, ObjectiveStores.of(shared));
        List<Integer> order = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 20; i++) {
            int n = i;
            stores.run(s -> order.add(n));
        }
        stores.run(s -> s.create("/p", "x", List.of(), "chat-1", 1));
        stores.run(s -> {
            throw new IllegalStateException("a failed task does not stop the next");
        });
        stores.run(s -> order.add(99)).get(10, TimeUnit.SECONDS);
        assertEquals(21, order.size());
        for (int i = 0; i < 20; i++) {
            assertEquals(i, order.get(i));
        }
        assertTrue(shared.shutdown());
        assertEquals(1, new ObjectiveStore(config).list().size());
    }

    @Test
    void anObjectiveMadeUnderAGivenIdKeepsItsSpecAcrossAReload() throws Exception {
        ObjectiveStore store = new ObjectiveStore(config);
        ObjectiveSpec spec = new ObjectiveSpec(
                "Retry payments",
                "No schema change",
                List.of("Tests pass"),
                new ObjectivePolicy(ObjectivePolicy.Autonomy.PLAN_ONLY));
        Objective made = store.create("o-given", "/p", spec, "chat-1", 100);
        assertEquals("o-given", made.id());
        assertThrows(IllegalStateException.class, () -> store.create("o-given", "/p", spec, "chat-2", 101));
        Objective read = new ObjectiveStore(config).find("o-given").orElseThrow();
        assertEquals("No schema change", read.constraints());
        assertEquals(ObjectivePolicy.Autonomy.PLAN_ONLY, read.policy().autonomy());
        assertEquals(
                List.of("Tests pass"),
                read.criteria().stream().map(Criterion::text).toList());
    }

    @Test
    void aPendingDecisionSurvivesARestartWithAllItSaid() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.RunWorking(), 200);
        Decision.Ask ask = new Decision.Ask(
                "chat-1",
                "Keep the cache?",
                "It is 2 GB\non disk",
                List.of(new Decision.Option("Keep", "fast, big"), new Decision.Option("Drop", "")),
                1,
                "cold starts");
        store.apply(o.id(), new ObjectiveCommand.RequestDecision(ask), 300);
        store.apply(o.id(), new ObjectiveCommand.RunDone(), 400);

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, read.state());
        assertEquals(Objective.Reasons.DECISION, read.stateReason());
        Decision d = read.decision("d1").orElseThrow();
        assertTrue(d.pending());
        assertEquals("chat-1", d.runId());
        assertEquals("It is 2 GB\non disk", d.context());
        assertEquals(ask.options(), d.options());
        assertEquals(1, d.recommended());
        assertEquals("cold starts", d.risk());
        assertEquals(300, d.askedAt());
        assertEquals(store.find(o.id()).orElseThrow(), read);
        for (ObjectiveEvent e : store.events(o.id())) {
            assertFalse(e.detail().contains("cache"), "the question stays in the index, out of the log: " + e);
        }

        store.apply(o.id(), new ObjectiveCommand.AnswerDecision("d1", Decision.Status.ANSWERED, "Use SQLite"), 500);
        Decision answered = new ObjectiveStore(config)
                .find(o.id())
                .orElseThrow()
                .decision("d1")
                .orElseThrow();
        assertEquals(Decision.Status.ANSWERED, answered.status());
        assertEquals("Use SQLite", answered.answer());
        assertEquals(500, answered.answeredAt());
    }

    @Test
    void whatADecisionTouchesBlocksItsLimitAndItsRecordSurviveARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST, List.of(PlanMatcher.Input.listed("Write the store", "pending", ""))),
                200);
        Decision.Ask ask = new Decision.Ask(
                "chat-1", "Keep?", "", List.of(), -1, "", List.of("Schema", "tests"), List.of("s1"), 1000);
        store.apply(o.id(), new ObjectiveCommand.RequestDecision(ask), 300);
        store.apply(o.id(), new ObjectiveCommand.ExpireDecisions(), 1300);

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        Decision d = read.decision("d1").orElseThrow();
        assertEquals(List.of("Schema", "tests"), d.affects());
        assertEquals(List.of("s1"), d.blocks());
        assertEquals(1300, d.expiresAt());
        assertEquals(Decision.Status.EXPIRED, d.status());
        assertEquals(ObjectiveState.PAUSED, read.state());
        assertEquals(store.find(o.id()).orElseThrow(), read);

        store.apply(o.id(), new ObjectiveCommand.AnswerDecision("d1", Decision.Status.ANSWERED, "Yes"), 1400);
        store.apply(o.id(), new ObjectiveCommand.RecordAdr("d1", "docs/adr/0001-keep.md"), 1500);
        assertEquals(
                "docs/adr/0001-keep.md",
                new ObjectiveStore(config)
                        .find(o.id())
                        .orElseThrow()
                        .decision("d1")
                        .orElseThrow()
                        .adr());
    }

    @Test
    void anUnreadableDecisionSkipsItsObjectiveAsABadCriterionDoes() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(
                o.id(),
                new ObjectiveCommand.RequestDecision(new Decision.Ask("chat-1", "Keep?", "", List.of(), -1, "")),
                200);
        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        Files.writeString(index, Files.readString(index).replace("\"question\"", "\"q\""));
        assertTrue(new ObjectiveStore(config).find(o.id()).isEmpty());
    }

    @Test
    void evidenceAndHowACriterionIsCheckedSurviveARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c2", Criterion.Kind.TEST, "ParserTest"), 200);
        Evidence run = ObjectiveEvidenceTest.observed(
                "/w", "t1", 0, true, List.of(new Evidence.ClassResult("com.example.ParserTest", 4, 0)));
        store.apply(o.id(), new ObjectiveCommand.RecordEvidence(run), 300);
        store.apply(o.id(), new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.reported(true)), 310);

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(store.find(o.id()).orElseThrow(), read);
        Criterion c2 = read.criterion("c2").orElseThrow();
        assertEquals(Criterion.Kind.TEST, c2.kind());
        assertEquals("ParserTest", c2.check());
        assertEquals(Criterion.Status.MET, c2.status());
        assertEquals(2, read.evidence().size());
        Evidence observed = read.evidence().getFirst();
        assertEquals(new WorkspaceRevision("head", "t1"), observed.revision());
        assertEquals(List.of(new Evidence.ClassResult("com.example.ParserTest", 4, 0)), observed.classes());
        assertEquals(Evidence.Source.REPORTED, read.evidence().get(1).source());
        for (ObjectiveEvent e : store.events(o.id())) {
            assertFalse(e.detail().contains("ParserTest"), "names stay in the index, out of the log: " + e);
        }

        store.apply(o.id(), new ObjectiveCommand.FilesRead("/w", new WorkspaceRevision("head", "t2")), 400);
        Objective stale = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(Criterion.Status.STALE, stale.criterion("c2").orElseThrow().status());
        assertTrue(stale.evidence().getFirst().stale());
        assertEquals(400, stale.evidence().getFirst().staleAt());
    }

    @Test
    void aStoredStatusIsNeverTakenOverTheEvidenceItRestsOn() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c2", Criterion.Kind.TEST, ""), 200);
        store.apply(
                o.id(), new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.observed("/w", "t1", 1, true)), 300);
        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        // An index edited by hand (or by a bug) to say met: the failed run it rests on says otherwise.
        Files.writeString(index, Files.readString(index).replace("\"NOT_MET\"", "\"MET\""));
        assertEquals(
                Criterion.Status.NOT_MET,
                new ObjectiveStore(config)
                        .find(o.id())
                        .orElseThrow()
                        .criterion("c2")
                        .orElseThrow()
                        .status());
    }

    @Test
    void anUnreadableRunIsDroppedAndItsCriterionReadAgainFromTheRest() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c2", Criterion.Kind.TEST, ""), 200);
        store.apply(
                o.id(), new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.observed("/w", "t1", 0, true)), 300);
        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        Files.writeString(index, Files.readString(index).replace("\"id\" : \"e1\"", "\"name\" : \"e1\""));
        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertTrue(read.evidence().isEmpty(), "the objective is kept; the run it could not read is not");
        assertEquals(
                Criterion.Status.UNVERIFIED, read.criterion("c2").orElseThrow().status());
    }

    @Test
    void theBaseAndARunOnItSurviveARestartTheirNamesOutOfTheLog() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c2", Criterion.Kind.TEST, "ParserTest"), 200);
        store.apply(o.id(), new ObjectiveCommand.SetBase(new WorkspaceRevision("h0", "b0b0b0b0")), 250);
        store.apply(
                o.id(),
                new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.onBase(FailBefore.Result.FAILS_ASSERTION)),
                300);

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(store.find(o.id()).orElseThrow(), read);
        assertEquals(new WorkspaceRevision("h0", "b0b0b0b0"), read.base());
        FailBefore before = read.evidence().getFirst().failBefore();
        assertEquals(
                new FailBefore(FailBefore.Result.FAILS_ASSERTION, "AssertionFailedError", "b0", "ParserTest"), before);
        assertEquals(Evidence.Source.OBSERVED, read.evidence().getFirst().source());
        assertEquals(
                Criterion.Status.UNVERIFIED, read.criterion("c2").orElseThrow().status());
        for (ObjectiveEvent e : store.events(o.id())) {
            assertFalse(e.detail().contains("ParserTest"), "names stay in the index, out of the log: " + e);
            assertFalse(e.detail().contains("AssertionFailedError"), e.toString());
        }
    }

    @Test
    void anOlderBuildReadsARunOnTheBaseAsReportedSoItMeetsNothing() throws IOException {
        // O4 knew no failBefore: it would have read a pass on the old code as a pass of the files now (O5 downgrade)
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.SetCheck("c2", Criterion.Kind.TEST, "ParserTest"), 200);
        store.apply(
                o.id(),
                new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.onBase(FailBefore.Result.PASSES)),
                300);
        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        String json = Files.readString(index);
        assertTrue(json.contains("\"source\" : \"BASE\""), json);
        assertEquals(Evidence.Source.REPORTED, Evidence.Source.parse("BASE"), "what an O4 build makes of it");
        // As an O4 build reads it: the failBefore it does not know is not there.
        Files.writeString(index, json.replaceAll("(?s),\\s*\"failBefore\" : \\{[^}]*\\}", ""));
        Objective older = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(Evidence.Source.REPORTED, older.evidence().getFirst().source());
        assertEquals(
                Criterion.Status.UNVERIFIED, older.criterion("c2").orElseThrow().status());
    }

    @Test
    void thePlanSurvivesARestartWithItsIdsAndARewordingAfterKeepsThem() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input("", "Read the code", PlanStep.Status.DONE, "high", List.of(), ""),
                                new PlanMatcher.Input(
                                        "", "Add a retry to the client", PlanStep.Status.PENDING, "", List.of(1), "c1"),
                                new PlanMatcher.Input("", "Ship it", PlanStep.Status.PENDING, "", List.of(), ""))),
                200);
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input("s1", "Read the code", PlanStep.Status.DONE, "", List.of(), ""),
                                new PlanMatcher.Input(
                                        "",
                                        "Add retries to the client",
                                        PlanStep.Status.IN_PROGRESS,
                                        "",
                                        List.of(1),
                                        "c1"))),
                300);

        ObjectiveStore again = new ObjectiveStore(config);
        Objective read = again.find(o.id()).orElseThrow();
        assertEquals(store.find(o.id()).orElseThrow(), read);
        Plan plan = read.plan();
        assertEquals(2, plan.revision());
        assertEquals(Plan.Source.TOOL, plan.source());
        assertEquals(List.of("s1", "s2"), plan.live().stream().map(PlanStep::id).toList());
        assertTrue(plan.step("s3").orElseThrow().dropped(), "kept, dropped");
        assertEquals(List.of("s1"), plan.step("s2").orElseThrow().dependsOn());
        assertEquals("c1", plan.step("s2").orElseThrow().criterion());
        assertEquals(new Plan.Change(2, 0, 1, 1, true, 300), plan.change(), "a step not done dropped: scope");

        again.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input("", "Read the code", PlanStep.Status.DONE, "", List.of(), ""),
                                new PlanMatcher.Input(
                                        "",
                                        "Add retries to the HTTP client",
                                        PlanStep.Status.DONE,
                                        "",
                                        List.of(1),
                                        "c1"),
                                new PlanMatcher.Input("", "Tag it", PlanStep.Status.PENDING, "", List.of(), ""))),
                400);
        Plan after = new ObjectiveStore(config).find(o.id()).orElseThrow().plan();
        assertEquals(
                List.of("s1", "s2", "s4"),
                after.live().stream().map(PlanStep::id).toList(),
                "the next id after a restart is not one given before");
        for (ObjectiveEvent e : again.events(o.id())) {
            assertFalse(e.detail().contains("retr"), "the steps' words stay out of the log: " + e);
        }
    }

    /** C5: owners, the developer's changes not told yet, what they cancelled and added, and checkpoints. */
    @Test
    void theDevelopersChangesToThePlanSurviveARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(o.id(), new ObjectiveCommand.AddRole(new Role("chat-2", Role.Kind.TESTER, "", 150)), 150);
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST,
                        List.of(
                                PlanMatcher.Input.listed("Read the code", "completed", ""),
                                PlanMatcher.Input.listed("Write the test", "pending", ""),
                                PlanMatcher.Input.listed("Write the docs", "pending", ""))),
                200);
        store.apply(
                o.id(),
                new ObjectiveCommand.KeepCheckpoint(new PlanStep.Checkpoint("chat-1", 4, "abc123"), List.of("s1")),
                210);
        store.apply(o.id(), new ObjectiveCommand.EditPlan(PlanEdit.Kind.REASSIGN, "s2", "chat-2"), 220);
        store.apply(o.id(), new ObjectiveCommand.EditPlan(PlanEdit.Kind.CANCEL, "s3", ""), 230);
        store.apply(o.id(), new ObjectiveCommand.EditPlan(PlanEdit.Kind.INSERT, "s2", "Tag retryable"), 240);

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(store.find(o.id()).orElseThrow(), read);
        Plan plan = read.plan();
        assertEquals(
                new PlanStep.Checkpoint("chat-1", 4, "abc123"),
                plan.step("s1").orElseThrow().checkpoint());
        assertEquals("chat-2", plan.step("s2").orElseThrow().owner());
        assertEquals(PlanStep.Mark.CANCELLED, plan.step("s3").orElseThrow().mark());
        assertEquals(PlanStep.Mark.ADDED, plan.step("s4").orElseThrow().mark());
        assertTrue(plan.change().byYou());
        assertEquals(
                List.of(
                        new PlanEdit(2, PlanEdit.Kind.REASSIGN, "s2", "chat-2"),
                        new PlanEdit(3, PlanEdit.Kind.CANCEL, "s3", ""),
                        new PlanEdit(4, PlanEdit.Kind.INSERT, "s4", "s2")),
                plan.untold());
        for (ObjectiveEvent e : store.events(o.id())) {
            assertFalse(e.detail().contains("retryable"), "the step's words stay out of the log: " + e);
        }
    }

    @Test
    void anUnreadablePlanIsDroppedAndItsObjectiveKept() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST, List.of(PlanMatcher.Input.listed("Read the code", "pending", ""))),
                200);
        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        Files.writeString(index, Files.readString(index).replace("\"id\" : \"s1\"", "\"name\" : \"s1\""));
        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(Plan.NONE, read.plan(), "its agent's next list makes it again");
        assertEquals(o.outcome(), read.outcome());
    }

    @Test
    void theReviewSurvivesARestartItsNoteKeptOutOfTheLogAndAnUnreadablePartDroppedAlone() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(
                o.id(),
                new ObjectiveCommand.RecordTurn(new TurnRecord(
                        "chat-1",
                        1,
                        150,
                        List.of("src/Retry.java", "notes.txt"),
                        List.of("s1"),
                        120,
                        "aaa111",
                        "bbb222")),
                200);
        store.apply(
                o.id(),
                new ObjectiveCommand.RecordTurn(new TurnRecord("chat-1", 2, 250, List.of("README.md"), List.of())),
                260);
        store.apply(
                o.id(),
                new ObjectiveCommand.MarkGroup(
                        "step:s1",
                        GroupReview.Status.REVISION,
                        "Use a backoff, not a loop",
                        java.util.Map.of("notes.txt", "aa", "src/Retry.java", "bb")),
                300);
        store.apply(
                o.id(),
                new ObjectiveCommand.MarkGroup(
                        "step:-", GroupReview.Status.ACCEPTED, "", java.util.Map.of("README.md", "cc")),
                310);

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(store.find(o.id()).orElseThrow(), read);
        assertEquals(
                List.of("chat-1#1", "chat-1#2"),
                read.review().turns().stream().map(TurnRecord::key).toList());
        assertEquals(List.of("s1"), read.review().turns().getFirst().steps());
        assertTrue(read.review().turns().getFirst().hasTrees(), "its files before and after (C7)");
        assertFalse(read.review().turns().getLast().hasTrees());
        GroupReview asked = read.review().mark("step:s1").orElseThrow();
        assertEquals("Use a backoff, not a loop", asked.note());
        assertEquals(java.util.Map.of("notes.txt", "aa", "src/Retry.java", "bb"), asked.fingerprints());
        for (ObjectiveEvent e : store.events(o.id())) {
            assertFalse(e.detail().contains("backoff"), "the note stays out of the log: " + e);
            assertFalse(e.detail().contains("Retry.java"), "file names stay out of the log: " + e);
        }
        assertTrue(store.events(o.id()).stream()
                .anyMatch(e ->
                        e.kind() == ObjectiveEvent.Kind.REVIEW && e.detail().equals("step:s1=revision")));

        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        Files.writeString(
                index,
                Files.readString(index)
                        .replaceAll("\"runId\" : \"chat-1\",\\R        \"turn\" : 2", "\"turn\" : 2") // \r\n on Windows
                        .replace("\"status\" : \"ACCEPTED\"", "\"status\" : \"LATER\""));
        Objective damaged = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(
                List.of("chat-1#1"),
                damaged.review().turns().stream().map(TurnRecord::key).toList(),
                "turn 2 alone");
        assertEquals(
                List.of("step:s1"),
                damaged.review().marks().stream().map(GroupReview::key).toList(),
                "that mark alone");
        assertEquals(o.outcome(), damaged.outcome());
    }

    /** A step's intent and reason survive a restart, and so does a group marked by an intent with any sign in it (C7). */
    @Test
    void aStepsIntentAndReasonSurviveARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = make(store, "chat-1");
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(new PlanMatcher.Input(
                                "",
                                "Back off",
                                PlanStep.Status.PENDING,
                                "",
                                List.of(),
                                "",
                                "",
                                "Retry = policy: §1",
                                "One slow answer is no failure"))),
                200);
        store.apply(
                o.id(),
                new ObjectiveCommand.RecordTurn(new TurnRecord("chat-1", 1, 210, List.of("a.txt"), List.of("s1"))),
                210);
        ReviewGroup g = ReviewGroup.of(store.find(o.id()).orElseThrow(), ReviewGroup.By.INTENT)
                .getFirst();
        store.apply(
                o.id(),
                new ObjectiveCommand.MarkGroup(
                        g.key(), GroupReview.Status.ACCEPTED, "", java.util.Map.of("a.txt", "aa")),
                220);
        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(store.find(o.id()).orElseThrow(), read);
        assertEquals("Retry = policy: §1", read.plan().live().getFirst().intent());
        assertEquals(
                "One slow answer is no failure", read.plan().live().getFirst().why());
        assertTrue(read.review().mark("intent:retry = policy: §1").isPresent());
    }

    /** The recipe an objective started with survives a restart; a stage with no title is dropped alone (O9). */
    @Test
    void theRecipeSurvivesARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Recipe r = Recipe.parse(RecipeTest.BUG_FIX).recipe();
        Objective o = store.create(
                null,
                "/p",
                new ObjectiveSpec("Fix the parser", "", List.of("signs work"), ObjectivePolicy.DEFAULT)
                        .withRecipe(new Recipe.Chosen("bugfix.json", Recipe.fingerprint(RecipeTest.BUG_FIX), r)),
                "chat-1",
                100);
        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(o, read);
        assertEquals("Bug fix", read.recipe().name());
        assertEquals(List.of("c2"), read.recipe().stages().getFirst().criteria());

        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        Files.writeString(index, Files.readString(index).replace("\"title\" : \"Fix the bug\"", "\"title\" : \"\""));
        Objective damaged = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(
                List.of("Reproduce the bug in a test", "Verify"),
                damaged.recipe().stages().stream().map(RecipeUse.Stage::title).toList(),
                "that stage alone");
        assertEquals(o.criteria(), damaged.criteria(), "its criteria stay the objective's");
    }

    /** The stage, the policies, the agent files and a step's stage survive a restart (C9). */
    @Test
    void theStageThePoliciesAndTheAgentFilesSurviveARestart() throws Exception {
        ObjectiveStore store = new ObjectiveStore(config);
        Recipe r = Recipe.parse(RecipeOrderTest.FEATURE).recipe();
        AgentProfile tester = AgentProfile.parse(RecipeOrderTest.TESTER);
        Objective o = store.create(
                null,
                "/p",
                new ObjectiveSpec("Retry", "", List.of("It retries"), ObjectivePolicy.DEFAULT)
                        .withRecipe(new Recipe.Chosen("feature.json", "f1", r))
                        .withRules(new ProjectRules(
                                List.of(new Policy.Chosen(
                                        "engineering.json", "f2", Policy.parse(RecipeOrderTest.POLICY))),
                                new AgentProfile.Chosen("lead.json", "f3", tester))),
                "lead",
                100);
        store.apply(
                o.id(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(new PlanMatcher.Input(
                                "", "Build", PlanStep.Status.PENDING, "", List.of(), "", "", "", "", List.of(), 3))),
                110);
        store.apply(o.id(), new ObjectiveCommand.SetStage(2), 120);
        store.apply(o.id(), new ObjectiveCommand.SetStage(1), 130);
        store.apply(
                o.id(),
                new ObjectiveCommand.AddRole(new Role(
                        "t1",
                        Role.Kind.TESTER,
                        "",
                        140,
                        "",
                        "",
                        0,
                        List.of(),
                        AgentProfile.Use.of(new AgentProfile.Chosen("tester.json", "f4", tester)))),
                140);
        Objective kept = store.find(o.id()).orElseThrow();
        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(kept, read);
        assertEquals(1, read.recipe().at());
        assertEquals(130, read.recipe().since());
        assertEquals(3, read.plan().live().getFirst().stage());
        assertEquals(List.of("run"), ObjectiveLimits.tools(read, "t1").keys());
        assertEquals("Careful tester", read.recipe().lead().name());
    }

    @Test
    void rolesAndTheBudgetSurviveARestartAndAnUnknownRoleIsDropped() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = store.create("/p", "Fix the parser", List.of("signs work"), "lead", 100);
        store.apply(o.id(), new ObjectiveCommand.AddRole(new Role("tester-1", Role.Kind.TESTER, "m2", 110)), 110);
        store.apply(o.id(), new ObjectiveCommand.AddRole(new Role("reviewer-1", Role.Kind.REVIEWER, "", 120)), 120);
        store.apply(o.id(), new ObjectiveCommand.SetBudget(10, 30, 2.5), 130);
        store.apply(o.id(), new ObjectiveCommand.Spend("lead", 1, 45_000, 0.40), 140);
        store.apply(o.id(), new ObjectiveCommand.Spend("tester-1", 1, 15_000, 0.10), 150);
        Objective kept = store.find(o.id()).orElseThrow();

        Objective read = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(kept, read);
        assertEquals(List.of("lead", "tester-1", "reviewer-1"), read.runIds());
        assertEquals("m2", read.role("tester-1").orElseThrow().model());
        assertEquals(2, read.budget().turns());
        assertEquals(60_000, read.budget().workedMs());
        assertEquals(0.50, read.budget().cost(), 1e-9);

        Path index = store.directory().resolve(ObjectiveStore.INDEX_FILE_NAME);
        Files.writeString(index, Files.readString(index).replace("\"kind\" : \"reviewer\"", "\"kind\" : \"pilot\""));
        Objective newer = new ObjectiveStore(config).find(o.id()).orElseThrow();
        assertEquals(
                List.of("tester-1"), newer.roles().stream().map(Role::runId).toList(), "a newer build's role");
        assertEquals(kept.runIds(), newer.runIds(), "its run stays the objective's");
    }

    @Test
    void aRolesWorktreeFilesReportsAndWhoGaveAStepSurviveARestart() throws IOException {
        ObjectiveStore store = new ObjectiveStore(config);
        Objective o = store.create("/p", "Fix the parser", List.of("signs work"), "lead", 100);
        String id = o.id();
        store.apply(
                id,
                new ObjectiveCommand.AddRole(
                        new Role("tester-1", Role.Kind.TESTER, "m2", 110, "/t", "base0", 0, List.of())),
                110);
        store.apply(id, new ObjectiveCommand.AddRole(new Role("coord-1", Role.Kind.COORDINATOR, "", 120)), 120);
        store.apply(
                id,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(new PlanMatcher.Input(
                                "", "Test it", PlanStep.Status.PENDING, "", null, null, null, null, null))),
                130);
        store.apply(
                id,
                new ObjectiveCommand.AssignSteps(
                        "coord-1",
                        List.of(new ObjectiveCommand.AssignSteps.Assignment("s1", "tester-1", List.of("src/test/")))),
                140);
        store.apply(id, new ObjectiveCommand.AllowFiles("tester-1", List.of("pom.xml")), 150);
        store.apply(id, new ObjectiveCommand.RoleBrought("tester-1", "base1", true), 160);
        store.apply(
                id,
                new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.observed(
                        "/t", "t1", 0, true, List.of(new Evidence.ClassResult("com.example.ParserTest", 4, 0)))),
                165);
        String text = "Two tests fail\n" + "x".repeat(Artifact.MAX_CHARS);
        store.apply(id, new ObjectiveCommand.KeepReport("tester-1", 1, text), 170);

        ObjectiveStore later = new ObjectiveStore(config);
        Objective read = later.find(id).orElseThrow();
        assertEquals(store.find(id).orElseThrow(), read);
        assertEquals(
                new Role("tester-1", Role.Kind.TESTER, "m2", 110, "/t", "base1", 160, List.of("pom.xml")),
                read.role("tester-1").orElseThrow());
        assertEquals(List.of("src/test/"), read.plan().step("s1").orElseThrow().files());
        assertEquals("coord-1", read.plan().untold().getLast().by());
        assertTrue(read.evidence().getFirst().apart());
        assertEquals("Two tests fail", read.artifacts().getFirst().title());
        String kept = later.artifact(id, "a1");
        assertTrue(kept.startsWith("Two tests fail\nxxx"), "its start is kept");
        assertEquals(Artifact.MAX_CHARS + 2, kept.length());
        assertEquals("", later.artifact(id, "a9"));
        assertEquals("", later.artifact(id, "../" + ObjectiveStore.INDEX_FILE_NAME), "an id is no path");
        for (ObjectiveEvent e : store.events(id)) {
            assertFalse(e.detail().contains("pom.xml") || e.detail().contains("Two tests"), "out of the log: " + e);
        }
        for (int i = 2; i <= Artifact.MAX + 1; i++) {
            store.apply(id, new ObjectiveCommand.KeepReport("tester-1", i, "r" + i), 200 + i);
        }
        assertEquals("", store.artifact(id, "a1"), "the text of one gone goes too");
        assertEquals("r2", store.artifact(id, "a2"));
    }
}
