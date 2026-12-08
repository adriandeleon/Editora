package com.editora.harness;

import java.util.List;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * The Editora Agent's Spring Boot tools (Spring Boot plan, M6), read-only: the project's beans and request mappings
 * from the Spring Boot language server's index of its source, and the running app's live data, through the window's
 * {@link McpBridge} as the MCP tools of the same names answer them. For "which endpoint handles /orders?" or "why is
 * this bean not injected?" without reading every file.
 */
final class SpringTools {

    private SpringTools() {}

    static List<Tool> all() {
        return List.of(beans(), mappings(), live());
    }

    static Tool beans() {
        return ReadTools.tool(
                "spring_beans",
                "search",
                "The Spring beans of the project, from the Spring Boot language server's index of its source (the app"
                        + " need not run): each bean's stereotype, type, file, what it injects and which beans each"
                        + " injection is wired to, the beans that inject it, and its request mappings. An injection"
                        + " wired to no bean is a @Value, a bean Spring Boot configures itself, or a missing one."
                        + " The first call may take a minute while the server indexes.",
                List.of(Tool.Param.string("query", false, "Optional: only beans whose name or type contains this.")),
                a -> query(a).isEmpty() ? "Spring beans" : "Spring beans matching " + query(a),
                (a, ctx) -> {
                    List<McpBridge.SpringBean> found =
                            read(() -> ReadTools.bridge(ctx).springBeans(query(a)));
                    if (found.isEmpty()) {
                        return query(a).isEmpty() ? "The project has no Spring beans." : "No Spring bean matches.";
                    }
                    StringBuilder sb = new StringBuilder();
                    int n = 0;
                    for (McpBridge.SpringBean b : found) {
                        if (n++ == ReadTools.MAX_HITS) {
                            sb.append("…(")
                                    .append(found.size() - ReadTools.MAX_HITS)
                                    .append(" more)\n");
                            break;
                        }
                        sb.append(b.stereotype())
                                .append(' ')
                                .append(b.name())
                                .append(" : ")
                                .append(b.type());
                        if (!b.path().isEmpty()) {
                            sb.append(" — ")
                                    .append(ReadTools.relString(ctx, b.path()))
                                    .append(':')
                                    .append(b.line());
                        }
                        sb.append('\n');
                        for (McpBridge.SpringInjection i : b.injects()) {
                            sb.append("  injects ")
                                    .append(i.name())
                                    .append(" : ")
                                    .append(i.type());
                            sb.append(
                                    i.beans().isEmpty()
                                            ? "  (no bean of the project)"
                                            : "  ← " + String.join(", ", i.beans()));
                            sb.append('\n');
                        }
                        if (!b.injectedInto().isEmpty()) {
                            sb.append("  injected into ")
                                    .append(String.join(", ", b.injectedInto()))
                                    .append('\n');
                        }
                        for (String m : b.mappings()) {
                            sb.append("  ").append(m).append('\n');
                        }
                    }
                    return sb.toString().stripTrailing();
                });
    }

    static Tool mappings() {
        return ReadTools.tool(
                "spring_mappings",
                "search",
                "The request mappings of the Spring Boot project, read from its source: method, path, handler method"
                        + " and where it is.",
                List.of(Tool.Param.string(
                        "query", false, "Optional: only mappings whose path or handler contains this.")),
                a -> query(a).isEmpty() ? "Spring request mappings" : "Spring request mappings matching " + query(a),
                (a, ctx) -> {
                    List<McpBridge.SpringMapping> found =
                            read(() -> ReadTools.bridge(ctx).springMappings(query(a)));
                    if (found.isEmpty()) {
                        return query(a).isEmpty()
                                ? "The project declares no request mappings."
                                : "No request mapping matches.";
                    }
                    StringBuilder sb = new StringBuilder();
                    int max = McpBridge.MAX_SPRING_MAPPINGS;
                    for (McpBridge.SpringMapping m : found.subList(0, Math.min(found.size(), max))) {
                        sb.append(m.methods().isEmpty() ? "*" : m.methods())
                                .append(' ')
                                .append(m.path())
                                .append("  →  ")
                                .append(m.handler().isEmpty() ? m.bean() : m.handler());
                        if (!m.file().isEmpty()) {
                            sb.append(" — ")
                                    .append(ReadTools.relString(ctx, m.file()))
                                    .append(':')
                                    .append(m.line());
                        }
                        sb.append('\n');
                    }
                    if (found.size() > max) {
                        sb.append("… and ")
                                .append(found.size() - max)
                                .append(" more. Pass a query (part of a path or handler) to narrow them.");
                    }
                    return sb.toString().stripTrailing();
                });
    }

    static Tool live() {
        return ReadTools.tool(
                "spring_live",
                "read",
                "Live data of the Spring Boot app running from Editora in this window, through its actuator: its"
                        + " request mappings, bean names or environment properties (values masked as the actuator"
                        + " masks them).",
                List.of(
                        Tool.Param.string("endpoint", true, "mappings, beans or properties."),
                        Tool.Param.string("query", false, "Optional: only the rows containing this.")),
                a -> "Running app's " + a.path("endpoint").asText(""),
                (a, ctx) -> {
                    String endpoint = a.path("endpoint").asText("").strip();
                    McpBridge.SpringLive live = read(() -> ReadTools.bridge(ctx).springLive(endpoint, query(a)));
                    String head = "The app in " + ReadTools.relString(ctx, live.project()) + " (pid " + live.pid()
                            + "), " + live.endpoint() + ":";
                    if (live.rows().isEmpty()) {
                        return head + " none" + (query(a).isEmpty() ? "." : " match.");
                    }
                    List<String> rows = live.rows();
                    StringBuilder sb = new StringBuilder(head).append('\n');
                    for (int i = 0; i < rows.size(); i++) {
                        if (i == ReadTools.MAX_HITS) {
                            sb.append("…(")
                                    .append(rows.size() - ReadTools.MAX_HITS)
                                    .append(" more)\n");
                            break;
                        }
                        sb.append(rows.get(i)).append('\n');
                    }
                    return sb.toString().stripTrailing();
                });
    }

    private static String query(JsonNode a) {
        return a.path("query").asText("").strip();
    }

    /** A bridge read; its refusal (no Spring Boot project, no server, no running app) is the tool's failure. */
    private static <T> T read(Read<T> call) throws Tool.Failure {
        try {
            return call.get();
        } catch (IllegalStateException e) {
            throw new Tool.Failure(String.valueOf(e.getMessage()));
        }
    }

    @FunctionalInterface
    private interface Read<T> {
        T get() throws Tool.Failure;
    }
}
