package com.editora.ui;

import java.util.List;

import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;

/**
 * Waits for an ADE chat's record to reach a status, and when it does not, says where the chat stands: its record,
 * whether its agent runs, and the end of its transcript. A bare "timed out" tells nothing about a chat whose turn
 * never ended.
 */
final class AdeChatWait {

    private AdeChatWait() {}

    /** Waits until chat {@code id}'s record has {@code status} and an ACP session id. */
    static void status(AdeSessions sessions, String id, SessionRecord.Status status) throws InterruptedException {
        try {
            Await.until(
                    () -> {
                        SessionRecord r = record(sessions, id);
                        return r != null && r.status() == status && r.acpSessionId() != null;
                    },
                    "the chat is " + status + " in the catalog");
        } catch (AssertionError e) {
            throw new AssertionError(e.getMessage() + "\n" + describe(sessions, id), e);
        }
    }

    private static @Nullable SessionRecord record(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        return catalog == null ? null : catalog.find(id).orElse(null);
    }

    /** Where chat {@code id} stands, for a failure message. */
    static String describe(AdeSessions sessions, String id) {
        try {
            return FxTestSupport.callOnFx(() -> {
                StringBuilder out = new StringBuilder();
                out.append("record: ").append(record(sessions, id)).append('\n');
                out.append("shown: ").append(sessions.shownId()).append('\n');
                AdeChat chat = sessions.chat(id);
                if (chat == null) {
                    return out.append("no chat open for it").toString();
                }
                var session = chat.session;
                if (session == null) {
                    return out.append("its chat has no agent session").toString();
                }
                out.append("client: ")
                        .append(session.hasClient())
                        .append(", busy: ")
                        .append(session.transcript().busy())
                        .append('\n');
                List<TranscriptEvent> entries = session.transcript().entries();
                for (TranscriptEvent e : entries.subList(Math.max(0, entries.size() - 12), entries.size())) {
                    out.append("  ").append(e).append('\n');
                }
                return out.toString();
            });
        } catch (Exception e) {
            return "(could not describe the chat: " + e + ")";
        }
    }
}
