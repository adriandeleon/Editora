package com.editora.config;

import java.util.ArrayList;
import java.util.List;

import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * The AI Agent panel's Chats list as rows of the {@link com.editora.session.SessionCatalog} (docs/ade-sessions.md,
 * decision 6: the IDE's Chats list shows the catalog the ADE sidebar shows). The IDE's views and its resume take an
 * {@link AgentSessionHistory.Entry}; this turns a catalog record into one. Pure.
 */
public final class CatalogChats {

    private CatalogChats() {}

    /**
     * The rows the Chats list shows, in the catalog's order (most recently updated first): every chat that is not
     * archived and has an agent session to resume. A chat the ADE made that never ran has none yet, and is left out.
     */
    public static List<AgentSessionHistory.Entry> entriesOf(List<SessionRecord> records) {
        List<AgentSessionHistory.Entry> out = new ArrayList<>(records.size());
        for (SessionRecord r : records) {
            AgentSessionHistory.Entry e = entryOf(r);
            if (e != null && !r.archived()) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * {@code record} as what the IDE's resume needs: its agent session id, the folder it runs in (its worktree, else
     * its project; "" for a chat that ran in a private folder), its title, when it last had a turn in epoch
     * <b>seconds</b> (the catalog keeps milliseconds) and its agent; null when it has no agent session yet.
     */
    public static AgentSessionHistory.@Nullable Entry entryOf(SessionRecord record) {
        String acp = record.acpSessionId();
        if (acp == null || acp.isBlank()) {
            return null;
        }
        return new AgentSessionHistory.Entry(
                acp, folderOf(record), record.title(), record.updatedAt() / 1000, record.agentId());
    }

    /** The folder a chat works in: its worktree when it has one, else its project ("" for none). */
    public static String folderOf(SessionRecord record) {
        String tree = record.worktreeFolder();
        return tree != null && !tree.isBlank() ? tree : record.projectFolder();
    }
}
