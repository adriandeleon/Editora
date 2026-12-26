package com.editora.objective;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.objective.ObjectiveContext.Mark;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The files pinned for an objective's runs and those left out (C11): what is kept, what agents hear, what is refused. */
class ObjectiveContextTest {

    private static final String LEAD = "chat-1";

    private Objective o = ObjectiveTransitions.create(
                    "o-1", "/p", ObjectiveSpec.of("Fix it", List.of("It works")), LEAD, 1_000)
            .objective();
    private final List<ObjectiveEvent> log = new ArrayList<>();

    private String send(ObjectiveCommand c) {
        ObjectiveTransitions.Result r = ObjectiveTransitions.apply(o, c, 2_000);
        if (r instanceof ObjectiveTransitions.Changed ch) {
            o = ch.objective();
            log.addAll(ch.events());
            return "";
        }
        return r instanceof ObjectiveTransitions.Refused refused ? refused.reason() : "unchanged";
    }

    private String mark(String path, Mark mark) {
        return send(new ObjectiveCommand.MarkContext(path, mark));
    }

    @Test
    void aPathIsKeptAsOneUnderTheProjectsFolder() {
        assertEquals("src/A.java", ObjectiveContext.normal(" ./src//A.java "));
        assertEquals("src/A.java", ObjectiveContext.normal("src\\A.java"));
        assertEquals("gen/", ObjectiveContext.normal("gen/"));
        for (String bad : List.of("", " ", ".", "/etc/passwd", "../x", "a/../../x", "C:/x", "a\nb", "x".repeat(401))) {
            assertNull(ObjectiveContext.normal(bad), bad);
        }
    }

    @Test
    void aFileIsPinnedOrLeftOutNotBothAndEveryRunIsToHearOfIt() {
        assertEquals("", mark("src/A.java", Mark.PINNED));
        assertEquals("unchanged", mark("./src/A.java", Mark.PINNED));
        assertEquals("", mark("src/A.java", Mark.LEFT_OUT));
        assertEquals(new ObjectiveContext(List.of(), List.of("src/A.java"), List.of(LEAD)), o.context());
        assertEquals("", mark("src/A.java", Mark.NONE));
        assertFalse(o.context().any());
        assertEquals(List.of(LEAD), o.context().untold(), "that it is neither is news too");
        assertEquals(
                List.of("PINNED=src/A.java", "LEFT_OUT=src/A.java", "NONE=src/A.java"),
                log.stream()
                        .filter(e -> e.kind() == ObjectiveEvent.Kind.CONTEXT)
                        .map(ObjectiveEvent::detail)
                        .toList());
        assertEquals("", Timeline.of(o, log).entries().getFirst().step(), "belongs to no step");
    }

    @Test
    void theProjectsRulesAreNeverLeftOut() {
        for (String rules : List.of(
                "AGENTS.md",
                "sub/CLAUDE.md",
                "claude.local.md",
                ".editora/policies/a.json",
                ".editora/",
                ".claude/rules/x.md",
                "sub/.claude/rules/x.md",
                ".github/copilot-instructions.md")) {
            assertEquals("contextRules", mark(rules, Mark.LEFT_OUT), rules);
        }
        assertEquals("", mark("AGENTS.md", Mark.PINNED), "pinned, it may be");
        assertEquals("", mark("sub/", Mark.LEFT_OUT));
        assertEquals(Mark.NONE, o.context().markOf("sub/CLAUDE.md"), "nor with the folder they are in");
        assertEquals(Mark.LEFT_OUT, o.context().markOf("sub/a/B.java"));
        assertEquals(Mark.NONE, o.context().markOf("subway/B.java"));
    }

    @Test
    void whatCannotBeMarkedSaysWhy() {
        assertEquals("contextPath", mark("../x", Mark.PINNED));
        assertEquals("contextFolder", mark("src/", Mark.PINNED));
        for (int i = 0; i < ObjectiveContext.MAX_PINNED; i++) {
            assertEquals("", mark("f" + i, Mark.PINNED));
        }
        assertEquals("contextFull", mark("one-more", Mark.PINNED));
        assertEquals("", mark("f0", Mark.NONE));
        assertEquals("", mark("one-more", Mark.PINNED));
        send(new ObjectiveCommand.Cancel());
        assertEquals("ended", mark("f0", Mark.LEFT_OUT));
    }

    @Test
    void aPinnedFileInAFolderLeftOutIsPinned() {
        mark("gen/", Mark.LEFT_OUT);
        mark("gen/Api.java", Mark.PINNED);
        assertEquals(Mark.PINNED, o.context().markOf("gen/Api.java"));
        Path folder = Path.of("work").toAbsolutePath();
        assertNull(ObjectiveLimits.readRefusal(o.context(), folder, folder.resolve("gen/Api.java")));
        String why = ObjectiveLimits.readRefusal(o.context(), folder, folder.resolve("gen/x/../Other.java"));
        assertNotNull(why);
        assertTrue(why.contains("left gen/ out") && why.contains("gen/Other.java"), why);
        assertNull(ObjectiveLimits.readRefusal(o.context(), folder, folder.resolve("src/A.java")));
        assertNull(ObjectiveLimits.readRefusal(o.context(), folder, folder.resolveSibling("gen/Other.java")));
        assertNull(ObjectiveLimits.readRefusal(ObjectiveContext.NONE, folder, folder.resolve("gen/Other.java")));
    }

    @Test
    void aRunHearsOfAChangeOnceAndInEveryBrief() {
        assertNull(ObjectiveBrief.contextChanged(o, LEAD, t -> t));
        assertFalse(ObjectiveBrief.of(o, t -> t).contains("pinned"));
        mark("src/A.java", Mark.PINNED);
        mark("gen/", Mark.LEFT_OUT);
        String told = ObjectiveBrief.contextChanged(o, LEAD, t -> t);
        assertNotNull(told);
        assertTrue(told.contains("pinned, to work from: src/A.java."), told);
        assertTrue(told.contains("left out: gen/."), told);
        assertTrue(ObjectiveBrief.onlyContextChanged(told));
        assertNull(ObjectiveBrief.contextChanged(o, "another", t -> t));
        send(new ObjectiveCommand.ContextTold(LEAD));
        assertNull(ObjectiveBrief.contextChanged(o, LEAD, t -> t));
        assertEquals("unchanged", send(new ObjectiveCommand.ContextTold(LEAD)));
        String brief = ObjectiveBrief.of(o, t -> t);
        assertTrue(brief.contains("src/A.java") && brief.contains("gen/"), brief);
        mark("src/A.java", Mark.NONE);
        mark("gen/", Mark.NONE);
        String none = ObjectiveBrief.contextChanged(o, LEAD, t -> t);
        assertTrue(none != null && none.contains("No file is pinned or left out any more"), none);
    }

    @Test
    void itIsKeptAndAForkTakesItOver(@TempDir Path dir) throws Exception {
        ObjectiveStore store = new ObjectiveStore(dir);
        Objective made = store.create("/p", "Fix it", List.of("It works"), LEAD, 1_000);
        store.apply(made.id(), new ObjectiveCommand.MarkContext("src/A.java", Mark.PINNED), 2_000);
        store.apply(made.id(), new ObjectiveCommand.MarkContext(".env", Mark.LEFT_OUT), 2_000);
        store.apply(made.id(), new ObjectiveCommand.SetBase(new WorkspaceRevision("", "a".repeat(40))), 2_000);
        ObjectiveContext read =
                new ObjectiveStore(dir).find(made.id()).orElseThrow().context();
        assertEquals(new ObjectiveContext(List.of("src/A.java"), List.of(".env"), List.of(LEAD)), read);
        Objective kept = store.find(made.id()).orElseThrow();
        Objective fork = kept.fork(
                "o-fork", "chat-2", Timeline.point(kept, Timeline.START).orElseThrow(), 3_000);
        assertEquals(new ObjectiveContext(List.of("src/A.java"), List.of(".env"), List.of()), fork.context());
    }

    @Test
    void aStoredPathThisBuildWouldNotKeepIsDropped() throws Exception {
        assertEquals(
                new ObjectiveContext(List.of("a"), List.of("b/"), List.of("r")),
                ObjectiveStoreJson.readContext(
                        new com.fasterxml.jackson.databind.ObjectMapper()
                                .readTree(
                                        "{\"pinned\":[\"a\",\"../x\",\"a\"],\"leftOut\":[\"b/\",\"AGENTS.md\",\"\"],\"untold\":[\"r\"]}")));
    }
}
