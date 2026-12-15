package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.editora.activity.ProcessNode;
import com.editora.activity.ProcessTree;
import com.editora.browser.ChatBrowsers;
import com.editora.mcp.McpStdio;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import org.jspecify.annotations.Nullable;

/**
 * What each ADE session costs (T6 of docs/ade-ide-tools.md): one sample of Editora's processes ({@link ProcessTree})
 * grouped by the sessions they work for. A process belongs to a session by its label's session id (the agent CLI,
 * whose MCP relay and tool commands are its children), else by its label's root under the session's folder (the
 * language servers, running apps, terminals); the Terminal pane's shells, which are not tracked, by the folder the pane
 * opened them for; the app's one browser to every session with a tab in it. A process that two sessions match (a
 * language server on a folder both work in, the browser) is listed in each, marked shared, and counted once in the
 * window's total. Pure.
 */
final class AdeSessionActivity {

    private AdeSessionActivity() {}

    /** A session as the grouping sees it: its id and the folder it works in (null: none known). */
    record Session(String id, @Nullable Path folder) {}

    /** What a row is, for its words. */
    enum Role {
        AGENT,
        RELAY,
        LANGUAGE_SERVER,
        BROWSER,
        APP,
        TERMINAL,
        OTHER
    }

    /**
     * One process row: its role, its name, its pid, its CPU (percent of one core) and resident memory, and the sessions
     * it works for, in the order given. An agent's row counts the agent alone, and its children are its {@code parts}
     * (the MCP relay, the commands it runs) with their subtrees; any other row counts its whole subtree. -1: unknown.
     */
    record Row(Role role, String name, long pid, double cpu, long rssBytes, List<String> sessions, List<Row> parts) {
        /** Whether more than one session uses it. */
        boolean shared() {
            return sessions.size() > 1;
        }

        /** The row with its parts: its CPU. */
        double totalCpu() {
            double sum = cpu;
            for (Row p : parts) {
                sum = add(sum, p.cpu());
            }
            return sum;
        }

        /** The row with its parts: its memory. */
        long totalBytes() {
            long sum = rssBytes;
            for (Row p : parts) {
                sum = add(sum, p.rssBytes());
            }
            return sum;
        }

        /** How many processes the row and its parts are. */
        int processes() {
            return 1 + parts.size();
        }
    }

    /**
     * One session's processes, heaviest first, with its totals: {@code ownBytes} and {@code ownCpu} what it alone uses,
     * {@code sharedBytes} what it shares with other sessions. -1: unknown.
     */
    record Usage(String sessionId, List<Row> rows, double ownCpu, long ownBytes, double sharedCpu, long sharedBytes) {
        static Usage none(String id) {
            return new Usage(id, List.of(), -1, -1, -1, -1);
        }

        /** Whether it holds any process. */
        boolean holds() {
            return !rows.isEmpty();
        }
    }

    /**
     * The window's sessions that hold processes, by their own memory, heaviest first; the shared rows, once each; and
     * the totals, each process counted once. -1: unknown.
     */
    record Result(List<Usage> sessions, List<Row> shared, double totalCpu, long totalBytes) {
        static final Result EMPTY = new Result(List.of(), List.of(), -1, -1);

        /** Session {@code id}'s usage, or one that holds nothing. */
        Usage of(String id) {
            for (Usage u : sessions) {
                if (u.sessionId().equals(id)) {
                    return u;
                }
            }
            return Usage.none(id);
        }
    }

    /**
     * Groups {@code tree}'s processes by {@code sessions}. {@code shells} are the Terminal pane's shells by pid, with
     * the folder each was opened for; {@code browserChats} the sessions with a tab in the app's browser.
     */
    static Result group(ProcessTree tree, List<Session> sessions, Map<Long, Path> shells, Set<String> browserChats) {
        Map<String, @Nullable Path> folders = new LinkedHashMap<>();
        for (Session s : sessions) {
            Path f = s.folder();
            folders.put(s.id(), f == null ? null : normal(f));
        }
        Map<String, List<Row>> rowsOf = new LinkedHashMap<>();
        List<Row> shared = new ArrayList<>();
        for (ProcessNode node : tree.tracked()) {
            ProcessLabel label = node.label();
            if (label == null) {
                continue;
            }
            List<String> owners = ownersOf(label, folders, browserChats);
            if (!owners.isEmpty()) {
                add(rowOf(node, label, owners), rowsOf, shared);
            }
        }
        Map<Path, Path> normalShells = new HashMap<>();
        for (ProcessNode node : tree.untracked()) {
            Path dir = shells.get(node.pid());
            if (dir == null) {
                continue;
            }
            Path at = normalShells.computeIfAbsent(dir, AdeSessionActivity::normal);
            List<String> owners = byFolder(at, folders);
            if (!owners.isEmpty()) {
                add(subtree(Role.TERMINAL, shellName(node), node, owners), rowsOf, shared);
            }
        }
        List<Usage> out = new ArrayList<>();
        for (Map.Entry<String, List<Row>> e : rowsOf.entrySet()) {
            List<Row> rows = new ArrayList<>(e.getValue());
            rows.sort(HEAVIEST);
            double ownCpu = -1;
            long ownBytes = -1;
            double sharedCpu = -1;
            long sharedBytes = -1;
            for (Row r : rows) {
                if (r.shared()) {
                    sharedCpu = add(sharedCpu, r.totalCpu());
                    sharedBytes = add(sharedBytes, r.totalBytes());
                } else {
                    ownCpu = add(ownCpu, r.totalCpu());
                    ownBytes = add(ownBytes, r.totalBytes());
                }
            }
            out.add(new Usage(e.getKey(), List.copyOf(rows), ownCpu, ownBytes, sharedCpu, sharedBytes));
        }
        out.sort(Comparator.comparingLong(Usage::ownBytes)
                .reversed()
                .thenComparing(Comparator.comparingLong(Usage::sharedBytes).reversed())
                .thenComparing(Usage::sessionId));
        double totalCpu = -1;
        long totalBytes = -1;
        for (Usage u : out) {
            totalCpu = add(totalCpu, u.ownCpu());
            totalBytes = add(totalBytes, u.ownBytes());
        }
        shared.sort(HEAVIEST);
        for (Row r : shared) {
            totalCpu = add(totalCpu, r.totalCpu());
            totalBytes = add(totalBytes, r.totalBytes());
        }
        return new Result(List.copyOf(out), List.copyOf(shared), totalCpu, totalBytes);
    }

    private static final Comparator<Row> HEAVIEST = Comparator.comparingLong(Row::totalBytes)
            .reversed()
            .thenComparing(Comparator.comparingDouble(Row::totalCpu).reversed())
            .thenComparingLong(Row::pid);

    /** Puts {@code row} under each of its sessions, and once in {@code shared} when more than one uses it. */
    private static void add(Row row, Map<String, List<Row>> rowsOf, List<Row> shared) {
        for (String id : row.sessions()) {
            rowsOf.computeIfAbsent(id, k -> new ArrayList<>()).add(row);
        }
        if (row.shared()) {
            shared.add(row);
        }
    }

    /** The sessions a tracked process works for, by its session id, as the browser, or by its root. */
    private static List<String> ownersOf(
            ProcessLabel label, Map<String, @Nullable Path> folders, Set<String> browserChats) {
        String session = label.sessionId();
        if (session != null) {
            // A session of another window is not one of these, whatever its folder.
            return folders.containsKey(session) ? List.of(session) : List.of();
        }
        if (ChatBrowsers.PROCESS_ID.equals(label.featureId())) {
            List<String> out = new ArrayList<>();
            for (String id : folders.keySet()) {
                if (browserChats.contains(id)) {
                    out.add(id);
                }
            }
            return out;
        }
        Path root = label.root();
        return root == null ? List.of() : byFolder(normal(root), folders);
    }

    /**
     * The sessions whose folder holds {@code at}: those with the deepest such folder, so a worktree's processes are its
     * session's, not those of a session on the project the worktree sits in. Several sessions on that one folder share.
     */
    private static List<String> byFolder(Path at, Map<String, @Nullable Path> folders) {
        int deepest = -1;
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, @Nullable Path> e : folders.entrySet()) {
            Path f = e.getValue();
            if (f == null || !at.startsWith(f)) {
                continue;
            }
            int depth = f.getNameCount();
            if (depth > deepest) {
                deepest = depth;
                out.clear();
            }
            if (depth == deepest) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    private static Row rowOf(ProcessNode node, ProcessLabel label, List<String> owners) {
        if (label.kind() == ProcessKind.AGENT) {
            List<Row> parts = new ArrayList<>();
            for (ProcessNode child : node.children()) {
                boolean relay = isRelay(child.sample().command());
                parts.add(subtree(relay ? Role.RELAY : Role.OTHER, commandName(child), child, owners));
            }
            parts.sort(HEAVIEST);
            return new Row(
                    Role.AGENT,
                    label.name(),
                    node.pid(),
                    node.cpuPercent(),
                    node.sample().rssBytes(),
                    owners,
                    List.copyOf(parts));
        }
        Role role = ChatBrowsers.PROCESS_ID.equals(label.featureId())
                ? Role.BROWSER
                : switch (label.kind()) {
                    case LANGUAGE_SERVER -> Role.LANGUAGE_SERVER;
                    case RUN, BUILD -> Role.APP;
                    case TERMINAL -> Role.TERMINAL;
                    default -> Role.OTHER;
                };
        return subtree(role, label.name(), node, owners);
    }

    private static Row subtree(Role role, String name, ProcessNode node, List<String> owners) {
        return new Row(role, name, node.pid(), node.totalCpuPercent(), node.totalRssBytes(), owners, List.of());
    }

    /**
     * Whether {@code command} is Editora's MCP relay ({@code editora mcp}, or the launcher with {@code mcp}): what the
     * agent CLI starts to reach the editor's tools.
     */
    static boolean isRelay(String command) {
        String lower = command.toLowerCase(Locale.ROOT);
        if (!lower.contains("editora")) {
            return false;
        }
        for (String word : lower.split("\\s+")) {
            if (word.equals(McpStdio.COMMAND)) {
                return true;
            }
        }
        return false;
    }

    private static String commandName(ProcessNode node) {
        String command = node.sample().command().strip();
        return command.isEmpty()
                ? String.valueOf(node.pid())
                : ProcessLabel.commandName(List.of(command.split("\\s+")));
    }

    private static String shellName(ProcessNode node) {
        String name = commandName(node);
        int space = name.indexOf(' ');
        return space > 0 ? name.substring(0, space) : name; // the shell, not its first argument (a login "-zsh")
    }

    private static Path normal(Path p) {
        return p.toAbsolutePath().normalize();
    }

    private static double add(double a, double b) {
        return a < 0 ? b : b < 0 ? a : a + b;
    }

    private static long add(long a, long b) {
        return a < 0 ? b : b < 0 ? a : a + b;
    }
}
