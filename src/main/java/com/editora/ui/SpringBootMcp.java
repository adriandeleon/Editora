package com.editora.ui;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.editora.lsp.SpringBootBeans;
import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;

/**
 * The Spring Boot server's bean index and the running app's live data as the {@code spring_beans},
 * {@code spring_mappings} and {@code spring_live} tools answer them (MCP clients and the Editora Agent). Pure.
 */
final class SpringBootMcp {

    private SpringBootMcp() {}

    /** The beans whose name or type contains {@code query} (ignoring case; null or blank: every bean). */
    static List<McpBridge.SpringBean> beans(List<SpringBootBeans.Bean> beans, @Nullable String query) {
        Map<SpringBootBeans.Bean, List<String>> injectedInto = new IdentityHashMap<>();
        for (SpringBootBeans.Wire wire : SpringBootBeans.wires(beans)) {
            injectedInto
                    .computeIfAbsent(wire.to(), b -> new ArrayList<>())
                    .add(wire.from().name());
        }
        List<McpBridge.SpringBean> out = new ArrayList<>();
        for (SpringBootBeans.Bean bean : beans) {
            if (!matches(query, bean.name(), bean.type())) {
                continue;
            }
            List<McpBridge.SpringInjection> injects = new ArrayList<>();
            for (SpringBootBeans.Injection at : bean.injections()) {
                injects.add(new McpBridge.SpringInjection(
                        at.name(),
                        at.type(),
                        SpringBootBeans.candidates(beans, at.type()).stream()
                                .filter(b -> b != bean)
                                .map(SpringBootBeans.Bean::name)
                                .toList()));
            }
            out.add(new McpBridge.SpringBean(
                    bean.name(),
                    bean.type(),
                    bean.stereotype().name().toLowerCase(Locale.ROOT),
                    bean.file() == null ? "" : bean.file().toString(),
                    bean.line() + 1,
                    injects,
                    List.copyOf(injectedInto.getOrDefault(bean, List.of())),
                    bean.endpoints().stream()
                            .map(SpringBootBeans.Endpoint::label)
                            .toList()));
        }
        return out;
    }

    /** The request mappings whose path or handler contains {@code query} (null or blank: every one), by path. */
    static List<McpBridge.SpringMapping> mappings(List<SpringBootBeans.Bean> beans, @Nullable String query) {
        List<McpBridge.SpringMapping> out = new ArrayList<>();
        for (SpringBootBeans.Bean bean : beans) {
            for (SpringBootBeans.Endpoint e : bean.endpoints()) {
                if (matches(query, e.path(), e.handler())) {
                    out.add(new McpBridge.SpringMapping(
                            String.join(",", e.methods()),
                            e.path(),
                            e.handler(),
                            bean.name(),
                            bean.file() == null ? "" : bean.file().toString(),
                            e.line() + 1));
                }
            }
        }
        out.sort((a, b) -> a.path().equals(b.path())
                ? a.methods().compareTo(b.methods())
                : a.path().compareTo(b.path()));
        return out;
    }

    /** The running app's rows containing {@code query} (null or blank: every row). */
    static McpBridge.SpringLive live(SpringBootCoordinator.LiveRows rows, String endpoint, @Nullable String query) {
        return new McpBridge.SpringLive(
                rows.project().toString(),
                rows.pid(),
                endpoint,
                rows.rows().stream().filter(r -> matches(query, r)).toList());
    }

    private static boolean matches(@Nullable String query, String... texts) {
        if (query == null || query.isBlank()) {
            return true;
        }
        String q = query.strip().toLowerCase(Locale.ROOT);
        for (String t : texts) {
            if (t.toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }
}
