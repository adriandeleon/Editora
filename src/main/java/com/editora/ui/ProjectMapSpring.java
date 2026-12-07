package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.editora.lsp.SpringBootBeans;
import org.jspecify.annotations.Nullable;

/**
 * The Project Map's Spring layer (Spring Boot plan, M6): the beans of the Spring Boot server's index, file by file
 * below the Map's folder, each folder counting the beans in it; and how the files are wired, a file's beans injecting
 * another's, for the dependency overlay (Spring wires by type, so an injected implementation or a class of the same
 * package is used without an import). Pure and immutable, as {@link ProjectMapTodos} is for TODOs.
 */
final class ProjectMapSpring {

    static final ProjectMapSpring NONE = new ProjectMapSpring(List.of(), null);

    private final Map<Path, List<SpringBootBeans.Bean>> byFile = new TreeMap<>();
    private final Map<Path, Integer> counts = new HashMap<>();
    private final Map<Path, Set<Path>> injects = new HashMap<>();
    private final Map<Path, Set<Path>> injectedBy = new HashMap<>();

    /** From the index's beans; only files in {@code root} (when given) count. */
    ProjectMapSpring(List<SpringBootBeans.Bean> beans, @Nullable Path root) {
        Path base = ProjectMapModel.normalize(root);
        Map<SpringBootBeans.Bean, Path> files = new java.util.IdentityHashMap<>();
        for (SpringBootBeans.Bean bean : beans) {
            Path file = ProjectMapModel.normalize(bean.file());
            if (file == null || base != null && !file.startsWith(base)) {
                continue;
            }
            files.put(bean, file);
            byFile.computeIfAbsent(file, f -> new ArrayList<>()).add(bean);
            counts.merge(file, 1, Integer::sum);
            for (Path folder = file.getParent();
                    folder != null && (base == null ? folder.getParent() != null : folder.startsWith(base));
                    folder = folder.getParent()) {
                counts.merge(folder, 1, Integer::sum);
            }
        }
        for (SpringBootBeans.Wire wire : SpringBootBeans.wires(beans)) {
            Path from = files.get(wire.from());
            Path to = files.get(wire.to());
            if (from != null && to != null && !from.equals(to)) {
                injects.computeIfAbsent(from, f -> new HashSet<>()).add(to);
                injectedBy.computeIfAbsent(to, f -> new HashSet<>()).add(from);
            }
        }
        byFile.replaceAll((file, list) -> List.copyOf(list));
    }

    /** How many beans the file or folder at {@code path} declares. */
    int of(@Nullable Path path) {
        Path key = ProjectMapModel.normalize(path);
        return key == null ? 0 : counts.getOrDefault(key, 0);
    }

    /** Whether the file or folder at {@code path} declares a bean. */
    boolean has(@Nullable Path path) {
        return of(path) > 0;
    }

    /** The beans {@code file} declares, in the index's order. */
    List<SpringBootBeans.Bean> beansIn(@Nullable Path file) {
        Path key = ProjectMapModel.normalize(file);
        List<SpringBootBeans.Bean> found = key == null ? null : byFile.get(key);
        return found == null ? List.of() : found;
    }

    /** The files that declare a bean, sorted. */
    List<Path> files() {
        return List.copyOf(byFile.keySet());
    }

    boolean isEmpty() {
        return byFile.isEmpty();
    }

    /**
     * The files whose beans the beans of {@code subject} inject ({@code injected}: the files whose beans inject them)
     * — a file, or every file in it when {@code folder}, the files inside the folder left out.
     */
    Set<Path> wired(Path subject, boolean folder, boolean injected) {
        Path at = ProjectMapModel.normalize(subject);
        if (at == null) {
            return Set.of();
        }
        Map<Path, Set<Path>> edges = injected ? injectedBy : injects;
        Set<Path> out = new HashSet<>();
        for (Map.Entry<Path, Set<Path>> e : edges.entrySet()) {
            if (folder ? e.getKey().startsWith(at) : e.getKey().equals(at)) {
                for (Path other : e.getValue()) {
                    if (!(folder && other.startsWith(at))) {
                        out.add(other);
                    }
                }
            }
        }
        return out;
    }

    /**
     * What a row's tooltip says of {@code file}'s beans: {@code @RestController GreetingController (GET /greeting)},
     * one per bean, or "" for none.
     */
    String describe(@Nullable Path file) {
        StringBuilder sb = new StringBuilder();
        for (SpringBootBeans.Bean bean : beansIn(file)) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(annotation(bean.stereotype())).append(' ').append(bean.simpleType());
            if (!bean.endpoints().isEmpty()) {
                sb.append(" (")
                        .append(String.join(
                                ", ",
                                bean.endpoints().stream()
                                        .map(SpringBootBeans.Endpoint::label)
                                        .toList()))
                        .append(')');
            }
        }
        return sb.toString();
    }

    /** The annotation a stereotype is known by in the source. */
    static String annotation(SpringBootBeans.Stereotype stereotype) {
        return switch (stereotype) {
            case CONTROLLER -> "@Controller";
            case REPOSITORY -> "@Repository";
            case SERVICE -> "@Service";
            case CONFIGURATION -> "@Configuration";
            case COMPONENT -> "@Component";
        };
    }
}
