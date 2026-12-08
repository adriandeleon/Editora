package com.editora.harness;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps a chat inside its model's context window, cheapest step first: the bodies of old tool results become a
 * one-line stub (the model can read again what it needs), then the oldest turns are summarized by the same model
 * and replaced by the summary. The most recent turns are never touched. Pure; {@link EditoraAgent} runs the
 * summary request.
 */
final class Compaction {

    private Compaction() {}

    /** Compaction starts when the last request's prompt used this share of the window. */
    static final double TRIGGER = 0.75;

    /** Stubbing alone is enough when it brings the estimate under this share; else the oldest turns are summarized. */
    static final double TARGET = 0.5;

    /** The user turns at the end that are left whole. */
    static final int KEEP_TURNS = 2;

    /** A tool result shorter than this is left as it is: stubbing it saves nothing. */
    static final int STUB_OVER_CHARS = 300;

    static final String STUB_PREFIX =
            "[Earlier result dropped to save room; call the tool again if you need it." + " It began: ";

    /** What the model is asked when the oldest turns are summarized. */
    static final String SUMMARY_REQUEST = "Summarize the conversation so far for yourself, to continue the work"
            + " with this summary in place of it. Keep: what the user asked for and decided, the files and symbols"
            + " involved (with paths), what you changed and why, what you found out, what failed, and what is left"
            + " to do. Leave out file contents you can read again. Plain text, at most 400 words.";

    static final String SUMMARY_OPEN = "<earlier_conversation_summary>\n";
    static final String SUMMARY_CLOSE = "\n</earlier_conversation_summary>";

    /** Whether a prompt of {@code promptTokens} in a window of {@code window} tokens calls for compaction. */
    static boolean due(long promptTokens, long window) {
        return window > 0 && promptTokens >= TRIGGER * window;
    }

    /** The index where the last {@code keepTurns} user turns start; 0 when there are no more turns than that. */
    static int keepFrom(List<ChatRequests.Message> history, int keepTurns) {
        int seen = 0;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).role().equals("user") && ++seen == keepTurns) {
                return i;
            }
        }
        return 0;
    }

    /** The result of {@link #stubOldResults}: the history and how many characters it dropped. */
    record Stubbed(List<ChatRequests.Message> history, long droppedChars) {}

    /** {@code history} with the long tool results before the last {@code keepTurns} user turns stubbed. */
    static Stubbed stubOldResults(List<ChatRequests.Message> history, int keepTurns) {
        int keep = keepFrom(history, keepTurns);
        List<ChatRequests.Message> out = new ArrayList<>(history.size());
        long dropped = 0;
        for (int i = 0; i < history.size(); i++) {
            ChatRequests.Message msg = history.get(i);
            if (i < keep
                    && msg.role().equals("tool")
                    && msg.content().length() > STUB_OVER_CHARS
                    && !msg.content().startsWith(STUB_PREFIX)) {
                String stub = STUB_PREFIX + firstLine(msg.content()) + "]";
                dropped += msg.content().length() - stub.length();
                out.add(new ChatRequests.Message("tool", stub, List.of(), msg.toolCallId(), null));
            } else {
                out.add(msg);
            }
        }
        return new Stubbed(out, dropped);
    }

    /** The tool results at the end of a running turn that {@link #stubTurnResults} leaves whole at first. */
    static final int KEEP_TURN_RESULTS = 4;

    /**
     * {@code turn} (the messages of the turn that is running) with its long tool results stubbed, all but the last
     * {@code keepLast}: what makes room when one long turn alone fills the window. Pure.
     */
    static Stubbed stubTurnResults(List<ChatRequests.Message> turn, int keepLast) {
        int results = 0;
        int keepFrom = turn.size();
        for (int i = turn.size() - 1; i >= 0 && results < keepLast; i--) {
            if (turn.get(i).role().equals("tool")) {
                results++;
                keepFrom = i;
            }
        }
        if (keepLast <= 0) {
            keepFrom = turn.size();
        }
        List<ChatRequests.Message> out = new ArrayList<>(turn.size());
        long dropped = 0;
        for (int i = 0; i < turn.size(); i++) {
            ChatRequests.Message msg = turn.get(i);
            if (i < keepFrom
                    && msg.role().equals("tool")
                    && msg.content().length() > STUB_OVER_CHARS
                    && !msg.content().startsWith(STUB_PREFIX)) {
                String stub = STUB_PREFIX + firstLine(msg.content()) + "]";
                dropped += msg.content().length() - stub.length();
                out.add(new ChatRequests.Message("tool", stub, List.of(), msg.toolCallId(), null));
            } else {
                out.add(msg);
            }
        }
        return new Stubbed(out, dropped);
    }

    /** The history after a summary: the summary as a user message, an acknowledgement, then {@code kept}. */
    static List<ChatRequests.Message> withSummary(String summary, List<ChatRequests.Message> kept) {
        List<ChatRequests.Message> out = new ArrayList<>(kept.size() + 2);
        out.add(new ChatRequests.Message("user", SUMMARY_OPEN + summary.strip() + SUMMARY_CLOSE));
        out.add(ChatRequests.Message.assistant("Understood. I will continue from that summary.", List.of(), null));
        out.addAll(kept);
        return out;
    }

    /** About how many tokens {@code chars} characters are (four to a token). */
    static long tokens(long chars) {
        return chars / 4;
    }

    private static String firstLine(String s) {
        String line = s.strip().lines().findFirst().orElse("");
        return line.length() <= 120 ? line : line.substring(0, 119) + "…";
    }
}
