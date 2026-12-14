package com.editora.ui;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE chat works in its own worktree only when its record names the chat's folder as its worktree
 * (docs/ade-acp-v2.md §2, layer 4, decision D4): a chat in its project, or a record with no worktree, does not.
 */
class AdeChatOwnWorktreeTest {

    @Test
    void theRecordsWorktreeIsTheChatsFolder() {
        Path tree = Path.of("/work/repo-agent-s1").toAbsolutePath();
        assertTrue(AdeChatOwner.sameFolder(tree.toString(), tree));
        assertTrue(AdeChatOwner.sameFolder(tree + "/./", tree), "the same folder spelled another way");
        assertFalse(AdeChatOwner.sameFolder(tree.resolveSibling("repo").toString(), tree), "another folder");
        assertFalse(AdeChatOwner.sameFolder(null, tree), "a record with no worktree");
        assertFalse(AdeChatOwner.sameFolder(" ", tree));
    }
}
