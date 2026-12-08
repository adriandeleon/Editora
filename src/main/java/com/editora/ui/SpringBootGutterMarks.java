package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.editora.lsp.SpringBootBeans;
import org.jspecify.annotations.Nullable;

/**
 * Which lines of which files the editor's Spring gutter marks, from the Spring Boot server's bean index: each bean's
 * declaration (a stereotype class, a {@code @Bean} method) and each request mapping it declares; and, for a bean, the
 * places it is wired (where it is injected, what it injects). Pure: computed once per index answer and looked up by
 * file and line, never per paint.
 */
final class SpringBootGutterMarks {

    private SpringBootGutterMarks() {}

    /** What a gutter mark stands for. */
    enum Kind {
        /** A bean's declaration: a click lists where it is wired. */
        BEAN,
        /** A request mapping: a click adds a request for it to the HTTP Client. */
        MAPPING
    }

    /** One mark: its 0-based line, what it stands for, its bean, and the mapping for a {@link Kind#MAPPING}. */
    record Marker(int line, Kind kind, SpringBootBeans.Bean bean, SpringBootBeans.@Nullable Endpoint endpoint) {}

    /** The key a file is kept under: its absolute, normalized path. */
    static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    /**
     * Each file's marks, by {@link #key}, then by line (one per line: a request mapping over a bean declared on the
     * same line). A bean that is not in a file on disk has none.
     */
    static Map<Path, Map<Integer, Marker>> byFile(List<SpringBootBeans.Bean> beans) {
        Map<Path, Map<Integer, Marker>> out = new HashMap<>();
        for (SpringBootBeans.Bean bean : beans) {
            Path file = bean.file();
            if (file == null) {
                continue;
            }
            Map<Integer, Marker> lines = out.computeIfAbsent(key(file), f -> new TreeMap<>());
            lines.putIfAbsent(bean.line(), new Marker(bean.line(), Kind.BEAN, bean, null));
            for (SpringBootBeans.Endpoint e : bean.endpoints()) {
                lines.put(e.line(), new Marker(e.line(), Kind.MAPPING, bean, e));
            }
        }
        return out;
    }

    /**
     * A place a bean is wired: {@code injects} when the bean injects the other one there (it opens the other bean's
     * declaration), else the other bean injects it (it opens that injection point); the other bean, the injection's
     * name, and the place it opens (a file, or null when not on disk; a 0-based line).
     */
    record Link(
            boolean injects,
            SpringBootBeans.Bean other,
            String injection,
            @Nullable Path file,
            int line) {}

    /**
     * Where {@code bean} is wired among {@code beans} (the index it came from): first where it is injected, then what
     * it injects, each in the index's order.
     */
    static List<Link> links(SpringBootBeans.Bean bean, List<SpringBootBeans.Bean> beans) {
        List<Link> into = new ArrayList<>();
        List<Link> injects = new ArrayList<>();
        for (SpringBootBeans.Wire w : SpringBootBeans.wires(beans)) {
            if (w.to() == bean) {
                into.add(new Link(false, w.from(), w.at().name(), w.from().file(), w.at().line()));
            } else if (w.from() == bean) {
                injects.add(new Link(true, w.to(), w.at().name(), w.to().file(), w.to().line()));
            }
        }
        into.addAll(injects);
        return into;
    }
}
