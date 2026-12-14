package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

/**
 * The branch's commits in the ADE's PR pane (T10 of docs/ade-ide-tools.md; docs/ade-side-panes.md, "The PR pane"): the
 * commits ahead of the base, as one {@code git log base..branch} gives them, and which turn of the shown session made
 * each. Pure: the pane and {@link AdePrServices} do the reading.
 *
 * <p>A commit is the session's when its transcript shows it being made: a tool call that ran git and printed git's
 * commit line ({@code [branch 1a2b3c4] subject}, as {@code git commit}, {@code git revert} and {@code git cherry-pick}
 * print it), or the line the ADE's own Commit… writes ({@code AdeHeaderActions}). Anything else, a commit made in a
 * terminal or by another session, is "not from this session".
 */
final class AdePrCommits {

    /** The most commits the pane lists: one {@code git log -n} asks for one more, to tell that there are more. */
    static final int MAX = 200;

    /** No turn: the commit is not from this session. */
    static final int NONE = -1;

    /** The {@code git log} format the parser reads: full hash, short hash, committer time (epoch s), subject. */
    static final String FORMAT = "--pretty=format:%H%x1f%h%x1f%ct%x1f%s";

    private static final char SEPARATOR = '\u001f';

    /**
     * Git's line for a commit it just made: {@code [main 1a2b3c4] subject}, {@code [main (root-commit) 1a2b3c4] …},
     * {@code [detached HEAD 1a2b3c4] …}. The hash is the last word in the brackets.
     */
    private static final Pattern COMMIT_LINE = Pattern.compile("(?m)^\\[[^\\]\\n]*?\\s([0-9a-f]{7,40})\\]");

    /** A hash in the ADE's own commit line ({@code ade.commit.line}), whatever the language around it. */
    private static final Pattern HASH = Pattern.compile("\\b[0-9a-f]{7,40}\\b");

    /** A shell command that runs git: the word {@code git} on its own. */
    private static final Pattern GIT = Pattern.compile("(^|[\\s;&|(`'\"/])git(\\s|$)");

    private AdePrCommits() {}

    /** One commit ahead of the base. {@code time}: its committer time in epoch seconds, 0 when git gave none. */
    record Commit(String hash, String shortHash, long time, String subject) {}

    /**
     * What one read found: the newest {@link #MAX} commits ahead of the base, newest first; {@code more} when the
     * branch has more; {@code error}: why git could not tell ({@code ""} when it could).
     */
    record Read(List<Commit> commits, boolean more, String error) {
        static final Read NONE = new Read(List.of(), false, "");

        Read {
            commits = List.copyOf(commits);
        }

        static Read failed(String error) {
            return new Read(List.of(), false, error.isBlank() ? "git failed" : error.strip());
        }
    }

    /**
     * The commits of {@code git log} in {@link #FORMAT}, newest first, at most {@code max}; {@code more} when it gave
     * more lines than that. A line that does not parse is skipped.
     */
    static Read parse(@Nullable String out, int max) {
        List<Commit> commits = new ArrayList<>();
        boolean more = false;
        if (out != null) {
            for (String line : out.split("\n")) {
                if (line.isBlank()) {
                    continue;
                }
                String[] f = line.split(String.valueOf(SEPARATOR), 4);
                if (f.length < 4 || f[0].strip().isEmpty()) {
                    continue;
                }
                if (commits.size() == max) {
                    more = true;
                    break;
                }
                commits.add(new Commit(f[0].strip(), f[1].strip(), time(f[2]), f[3].strip()));
            }
        }
        return new Read(commits, more, "");
    }

    private static long time(String s) {
        try {
            return Long.parseLong(s.strip());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The hashes git printed for the commits it made, in {@code output} (git's {@code [branch hash] subject}). */
    static List<String> committed(@Nullable String output) {
        List<String> out = new ArrayList<>();
        if (output == null || output.isEmpty()) {
            return out;
        }
        Matcher m = COMMIT_LINE.matcher(output);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** Whether {@code command}, a shell command line, runs git. */
    static boolean runsGit(@Nullable String command) {
        return command != null && GIT.matcher(command).find();
    }

    /**
     * Which turn of the transcript made each of {@code commits}: its full hash to the turn's number, for those the
     * transcript shows being made ({@code 0}: before the first prompt); the others are left out. {@code runCalls}
     * gives a subagent run's tool calls by the run's id: a subagent's commit is the turn's that ran it. The first
     * turn that shows a commit wins.
     */
    static Map<String, Integer> turns(
            List<TranscriptEvent> events, Function<String, List<AcpJson.ToolCall>> runCalls, List<Commit> commits) {
        if (commits.isEmpty()) {
            return Map.of();
        }
        // Short hash as git printed it → the first turn that printed it.
        Map<String, Integer> printed = new LinkedHashMap<>();
        Map<String, Integer> named = new LinkedHashMap<>();
        int turn = 0;
        for (TranscriptEvent e : events) {
            switch (e) {
                case TranscriptEvent.UserPrompt p -> turn = Math.max(turn, p.turn());
                case TranscriptEvent.ToolCall t -> call(t.call(), turn, printed);
                case TranscriptEvent.SubagentStep s
                when s.step() instanceof TranscriptEvent.ToolCall t -> call(t.call(), turn, printed);
                case TranscriptEvent.Subagent s -> {
                    for (AcpJson.ToolCall c : runCalls.apply(s.run().id())) {
                        call(c, turn, printed);
                    }
                }
                case TranscriptEvent.Line l -> {
                    Matcher m = HASH.matcher(l.text());
                    while (m.find()) {
                        named.putIfAbsent(m.group(), turn);
                    }
                }
                default -> {}
            }
        }
        Map<String, Integer> out = new HashMap<>();
        for (Commit c : commits) {
            Integer t = first(printed, c.hash());
            if (t == null) {
                t = first(named, c.hash());
            }
            if (t != null) {
                out.put(c.hash(), t);
            }
        }
        return out;
    }

    /** The commits a tool call made: one that ran git and printed git's commit line. */
    private static void call(AcpJson.ToolCall c, int turn, Map<String, Integer> printed) {
        String command = c.command() != null && !c.command().isBlank() ? c.command() : c.title();
        if (!runsGit(command)) {
            return;
        }
        for (String hash : committed(c.output())) {
            printed.putIfAbsent(hash, turn);
        }
    }

    /** The turn of the first short hash in {@code found} that {@code hash} starts with, else null. */
    private static @Nullable Integer first(Map<String, Integer> found, String hash) {
        Integer best = null;
        for (Map.Entry<String, Integer> e : found.entrySet()) {
            if (hash.startsWith(e.getKey()) && (best == null || e.getValue() < best)) {
                best = e.getValue();
            }
        }
        return best;
    }
}
