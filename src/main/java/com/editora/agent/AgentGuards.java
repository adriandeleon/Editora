package com.editora.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

/**
 * What an agent may not do while Auto-fix is on for its chat (docs/ade-autofix.md, "Safety", D5): force-push, rebase,
 * merge or close the pull request. Auto-fix turns a chat's guard on by its agent session id; the Claude Code CLI then
 * starts with {@link #CLI_DENY} among its {@code --disallowed-tools}, which hold in every mode, and the Editora Agent's
 * shell tool refuses a command {@link #refusal} names. Other agents are held by the check Auto-fix makes after each
 * turn. Thread-safe: the agents start and run off the FX thread.
 */
public final class AgentGuards {

    private AgentGuards() {}

    /**
     * Claude Code's deny rules while the guard is on: Bash command prefixes, which hold in every permission mode,
     * bypass included. A force-push spelled another way ({@code git push origin +main}) is caught by the check after
     * the turn instead.
     */
    public static final List<String> CLI_DENY = List.of(
            "Bash(git push --force:*)",
            "Bash(git push -f:*)",
            "Bash(git push --force-with-lease:*)",
            "Bash(git rebase:*)",
            "Bash(gh pr merge:*)",
            "Bash(glab mr merge:*)",
            "Bash(gh pr close:*)",
            "Bash(glab mr close:*)");

    private static final Set<String> GUARDED = ConcurrentHashMap.newKeySet();
    private static final Set<String> STARTED_GUARDED = ConcurrentHashMap.newKeySet();

    /** Turns the guard of agent session {@code sessionId} on or off. */
    public static void guard(String sessionId, boolean on) {
        if (sessionId.isBlank()) {
            return;
        }
        if (on) {
            GUARDED.add(sessionId);
        } else {
            GUARDED.remove(sessionId);
        }
    }

    /** Whether agent session {@code sessionId}'s guard is on. */
    public static boolean guarded(@Nullable String sessionId) {
        return sessionId != null && GUARDED.contains(sessionId);
    }

    /** An agent started session {@code sessionId}'s process with ({@code true}) or without its deny rules. */
    public static void started(String sessionId, boolean withRules) {
        if (withRules) {
            STARTED_GUARDED.add(sessionId);
        } else {
            STARTED_GUARDED.remove(sessionId);
        }
    }

    /**
     * Whether session {@code sessionId}'s running process holds the deny rules: false for one started before its guard
     * went on, which Auto-fix then restarts before its first turn.
     */
    public static boolean startedGuarded(@Nullable String sessionId) {
        return sessionId != null && STARTED_GUARDED.contains(sessionId);
    }

    /** Forgets every guard (tests). */
    static void clear() {
        GUARDED.clear();
        STARTED_GUARDED.clear();
    }

    /**
     * Why {@code command} (a shell command line) may not run while the guard is on, or null when it may: a force-push
     * (a {@code -f} / {@code --force*} flag or a {@code +ref}), a rebase, or merging or closing the pull request with
     * {@code gh} or {@code glab}, anywhere in the line ({@code &&}, {@code ;}, pipes, {@code git -C dir ...}).
     * Pure.
     */
    public static @Nullable String refusal(String command) {
        for (String part : command.split("&&|\\|\\||;|\\||\\n|\\$\\(|`")) {
            List<String> words = words(part);
            String why = refusal(words);
            if (why != null) {
                return why;
            }
        }
        return null;
    }

    private static @Nullable String refusal(List<String> words) {
        int i = 0;
        while (i < words.size()
                && (words.get(i).contains("=") && !words.get(i).startsWith("-")
                        || words.get(i).equals("env")
                        || words.get(i).equals("sudo")
                        || words.get(i).equals("command"))) {
            i++; // VAR=value, env, sudo, command: the program comes after them
        }
        if (i >= words.size()) {
            return null;
        }
        String program = base(words.get(i));
        List<String> rest = words.subList(i + 1, words.size());
        return switch (program) {
            case "git" -> git(rest);
            case "gh" -> forge(rest, "pr");
            case "glab" -> forge(rest, "mr");
            default -> null;
        };
    }

    private static @Nullable String git(List<String> args) {
        int i = 0;
        while (i < args.size() && args.get(i).startsWith("-")) {
            String a = args.get(i);
            // git's own options; -C and -c take a value
            i += (a.equals("-C") || a.equals("-c") || a.equals("--git-dir") || a.equals("--work-tree")) ? 2 : 1;
        }
        if (i >= args.size()) {
            return null;
        }
        String sub = args.get(i);
        List<String> rest = args.subList(i + 1, args.size());
        if (sub.equals("rebase")) {
            return "git rebase";
        }
        if (sub.equals("push")) {
            for (String a : rest) {
                if (a.equals("-f")
                        || a.startsWith("--force")
                        || (a.startsWith("-") && !a.startsWith("--") && a.length() > 2 && a.indexOf('f') > 0)
                        || (a.startsWith("+") && a.length() > 1)
                        || a.contains(":+")) {
                    return "git push --force";
                }
                if (a.equals("--delete") || a.equals("-d") || (a.startsWith(":") && a.length() > 1)) {
                    return "git push --delete";
                }
            }
        }
        return null;
    }

    private static @Nullable String forge(List<String> args, String noun) {
        int i = 0;
        while (i < args.size() && args.get(i).startsWith("-")) {
            i += args.get(i).equals("-R") || args.get(i).equals("--repo") ? 2 : 1;
        }
        if (i + 1 >= args.size() || !args.get(i).equals(noun)) {
            return null;
        }
        String verb = args.get(i + 1);
        return verb.equals("merge") || verb.equals("close")
                ? noun.equals("pr") ? "gh pr " + verb : "glab mr " + verb
                : null;
    }

    /** A command's words, quotes taken off (a simple shell reading: enough to find the program and its flags). */
    static List<String> words(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder w = new StringBuilder();
        char quote = 0;
        boolean any = false;
        for (int k = 0; k < line.length(); k++) {
            char c = line.charAt(k);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                } else {
                    w.append(c);
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
                any = true;
            } else if (c == '\\' && k + 1 < line.length()) {
                w.append(line.charAt(++k));
                any = true;
            } else if (Character.isWhitespace(c) || c == '(' || c == ')' || c == '{' || c == '}') {
                if (any || !w.isEmpty()) {
                    out.add(w.toString());
                }
                w.setLength(0);
                any = false;
            } else {
                w.append(c);
                any = true;
            }
        }
        if (any || !w.isEmpty()) {
            out.add(w.toString());
        }
        return out;
    }

    /** A program's name without its folder or Windows extension, lower-cased. */
    private static String base(String program) {
        String p = program.replace('\\', '/');
        p = p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        return p.endsWith(".exe") ? p.substring(0, p.length() - 4) : p;
    }
}
