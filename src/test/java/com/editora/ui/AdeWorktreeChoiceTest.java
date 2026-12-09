package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Where a new session runs is remembered per project (decision 3 of docs/ade-plan.md): from what the project's newest
 * session chose, as the catalog records it, with no store of its own.
 */
class AdeWorktreeChoiceTest {

    private final Path project = Path.of("/work/shop").toAbsolutePath();
    private final Path other = Path.of("/work/other").toAbsolutePath();

    private SessionRecord record(Path folder, long created) {
        return SessionRecord.create("claude", folder.toString(), "t", created);
    }

    @Test
    void aProjectWithNoSessionGetsAWorktreeFromTheBranchCheckedOut() {
        assertEquals(AdeWorktreeChoice.Remembered.DEFAULT, AdeWorktreeChoice.remembered(List.of(), project));
        assertEquals(
                AdeWorktreeChoice.Remembered.DEFAULT,
                AdeWorktreeChoice.remembered(List.of(record(other, 5)), project),
                "another project's sessions do not count");
    }

    @Test
    void theNewestSessionOfTheProjectDecides() {
        SessionRecord inWorktree = record(project, 1)
                .withWorktree("/work/shop-agent-a", "agent/a", "develop")
                .withBaseTyped(true);
        SessionRecord inFolder = record(project, 2);
        assertEquals(
                new AdeWorktreeChoice.Remembered(false, null),
                AdeWorktreeChoice.remembered(List.of(inWorktree, inFolder), project));
        SessionRecord newer = record(project, 3)
                .withWorktree("/work/shop-agent-b", "agent/b", "release")
                .withBaseTyped(true);
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, "release"),
                AdeWorktreeChoice.remembered(List.of(newer, inWorktree, inFolder), project));
    }

    @Test
    void aBaseLeftBlankIsNotOfferedAgain() {
        // Regression (ADE review round 2, W5): the blank base resolved to the branch then checked out, and the next
        // dialog pre-filled it, so after a branch switch the next session was cut from the old branch.
        SessionRecord resolved = record(project, 1).withWorktree("/work/shop-agent-a", "agent/a", "main");
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, null), AdeWorktreeChoice.remembered(List.of(resolved), project));
    }

    @Test
    void aSessionWhoseWorktreeWasRemovedStillChoseOne() {
        SessionRecord removed =
                record(project, 1).withWorktree(null, "agent/a", "main").withBaseTyped(true);
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, "main"),
                AdeWorktreeChoice.remembered(List.of(removed), project));
    }

    @Test
    void theProjectFolderIsComparedNormalized() {
        SessionRecord r = record(Path.of(project + "/./"), 1)
                .withWorktree("/x", "agent/x", "main")
                .withBaseTyped(true);
        assertEquals(new AdeWorktreeChoice.Remembered(true, "main"), AdeWorktreeChoice.remembered(List.of(r), project));
    }
}
