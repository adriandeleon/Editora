package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.session.TranscriptEvent;

import static com.editora.i18n.Messages.tr;

/**
 * Fork from here (H10, docs/ade-transcript.md): what a fork of a session at one of its turns starts with, worked out
 * from the parent's transcript. Pure.
 *
 * <p>An agent that copies a conversation (the Claude Code CLI) is given the message the copy ends at; one that cannot
 * (an ACP agent, until ACP's own fork) is sent {@link #note} with its first prompt instead: the earlier prompts and
 * replies as text.
 */
final class AdeForkAt {

    /** At most this much of the earlier conversation goes in {@link #note}: its end, the part nearest the fork. */
    static final int NOTE_CHARS = 6_000;

    private AdeForkAt() {}

    /**
     * The note an agent that cannot copy a conversation gets with a fork's first prompt: that it was forked from
     * {@code parentTitle} after prompt turn {@code turn}, then that conversation's prompts and replies up to the end of
     * that turn (turns a rewind took back left out), its end kept when it is longer than {@link #NOTE_CHARS}. Empty
     * when the transcript holds nothing up to there.
     */
    static String note(List<TranscriptEvent> entries, int turn, String parentTitle) {
        String text = conversation(entries, turn);
        if (text.isEmpty()) {
            return "";
        }
        boolean cut = text.length() > NOTE_CHARS;
        if (cut) {
            text = text.substring(text.length() - NOTE_CHARS);
            int line = text.indexOf('\n');
            if (line >= 0 && line < text.length() - 1) {
                text = text.substring(line + 1); // from a whole line
            }
        }
        String head = tr(cut ? "ade.fork.agent.noteCut" : "ade.fork.agent.note", parentTitle, turn);
        return head + "\n" + text;
    }

    /**
     * Prompt turns up to {@code turn} as text, oldest first: each prompt as {@code <user>…</user>}, each reply as
     * {@code <agent>…</agent>}. Turns a rewind took back are left out.
     */
    static String conversation(List<TranscriptEvent> entries, int turn) {
        List<int[]> rewound = new ArrayList<>();
        for (TranscriptEvent e : entries) {
            if (e instanceof TranscriptEvent.Rewound r) {
                rewound.add(new int[] {r.fromTurn(), r.toTurn()});
            }
        }
        StringBuilder out = new StringBuilder();
        int at = 0;
        boolean inReply = false;
        for (TranscriptEvent e : entries) {
            if (e instanceof TranscriptEvent.UserPrompt p) {
                if (!p.duringTurn()) {
                    at = p.turn();
                }
                if (at > turn) {
                    break;
                }
                inReply = closeReply(out, inReply);
                if (!takenBack(rewound, at)) {
                    out.append("<user>").append(p.text().strip()).append("</user>\n");
                }
            } else if (e instanceof TranscriptEvent.AgentText t && at > 0 && !takenBack(rewound, at)) {
                if (!inReply) {
                    out.append("<agent>");
                    inReply = true;
                }
                out.append(t.text());
            } else if (!(e instanceof TranscriptEvent.AgentText)) {
                inReply = closeReply(out, inReply); // a tool call between two replies: two replies
            }
        }
        closeReply(out, inReply);
        return out.toString().strip();
    }

    private static boolean closeReply(StringBuilder out, boolean inReply) {
        if (inReply) {
            int end = out.length();
            while (end > 0 && Character.isWhitespace(out.charAt(end - 1))) {
                end--;
            }
            out.setLength(end);
            out.append("</agent>\n");
        }
        return false;
    }

    private static boolean takenBack(List<int[]> rewound, int turn) {
        for (int[] r : rewound) {
            if (turn >= r[0] && turn <= r[1]) {
                return true;
            }
        }
        return false;
    }
}
