package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.editora.todo.TodoMatch;
import com.editora.todo.TodoService;
import org.jspecify.annotations.Nullable;

/**
 * The TODO comments the Project Map marks (Map gaps round 3, item 5): what the TODO tool window's project scan found,
 * counted per file and added up into every folder above it, below the Map's folder; and the TODOs one after another,
 * file by file and line by line, for Next and Previous TODO on the Map. Pure and immutable, as {@link
 * ProjectMapProblems} is for errors and warnings.
 */
final class ProjectMapTodos {

    /** One TODO: its file, 0-based line and column, and the text of its line, trimmed. */
    record Place(Path file, int line, int column, String text) {}

    static final ProjectMapTodos NONE = new ProjectMapTodos(List.of(), null);

    private final Map<Path, Integer> counts = new HashMap<>();
    private final List<Place> places = new ArrayList<>();
    private final List<Path> files = new ArrayList<>();
    private final boolean truncated;

    /** From a scan's files (each with its matches, 1-based); only files in {@code root} (when given) count. */
    ProjectMapTodos(List<TodoService.FileTodos> found, @Nullable Path root) {
        this(found, root, false);
    }

    /** As above; {@code truncated}: the scan stopped at its cap, so some TODOs are not here. */
    ProjectMapTodos(List<TodoService.FileTodos> found, @Nullable Path root, boolean truncated) {
        this.truncated = truncated;
        Path base = ProjectMapModel.normalize(root);
        Map<Path, List<Place>> sorted = new TreeMap<>();
        for (TodoService.FileTodos todos : found) {
            Path file = ProjectMapModel.normalize(todos.file());
            if (file == null
                    || base != null && !file.startsWith(base)
                    || todos.matches().isEmpty()) {
                continue;
            }
            List<Place> mine = new ArrayList<>();
            for (TodoMatch match : todos.matches()) {
                mine.add(new Place(
                        file,
                        Math.max(0, match.line() - 1),
                        Math.max(0, match.col() - 1),
                        match.lineText().strip()));
            }
            mine.sort(Comparator.comparingInt(Place::line).thenComparingInt(Place::column));
            sorted.merge(file, mine, (a, b) -> {
                List<Place> both = new ArrayList<>(a);
                both.addAll(b);
                both.sort(Comparator.comparingInt(Place::line).thenComparingInt(Place::column));
                return both;
            });
        }
        sorted.forEach((file, mine) -> {
            files.add(file);
            places.addAll(mine);
            counts.merge(file, mine.size(), Integer::sum);
            for (Path folder = file.getParent();
                    folder != null && (base == null ? folder.getParent() != null : folder.startsWith(base));
                    folder = folder.getParent()) {
                counts.merge(folder, mine.size(), Integer::sum);
            }
        });
    }

    /** How many TODOs the file or folder at {@code path} holds. */
    int of(@Nullable Path path) {
        Path key = ProjectMapModel.normalize(path);
        return key == null ? 0 : counts.getOrDefault(key, 0);
    }

    /** Whether the file or folder at {@code path} holds a TODO. */
    boolean has(@Nullable Path path) {
        return of(path) > 0;
    }

    /** The files with TODOs, in path order. */
    List<Path> files() {
        return List.copyOf(files);
    }

    /** Every TODO, file by file in path order and line by line. */
    List<Place> places() {
        return List.copyOf(places);
    }

    /** Whether there is no TODO at all. */
    boolean isEmpty() {
        return places.isEmpty();
    }

    /** Whether the scan stopped at its cap: there are more TODOs than these. */
    boolean truncated() {
        return truncated;
    }

    /**
     * The TODO after ({@code forward}) or before the place {@code file}'s 0-based {@code line} and {@code column} —
     * the first (or last) with no place — going round past the end; null with none.
     */
    @Nullable
    Place step(@Nullable Path file, int line, int column, boolean forward) {
        if (places.isEmpty()) {
            return null;
        }
        Path at = ProjectMapModel.normalize(file);
        if (at == null) {
            return forward ? places.get(0) : places.get(places.size() - 1);
        }
        Comparator<Place> order =
                Comparator.comparing(Place::file).thenComparingInt(Place::line).thenComparingInt(Place::column);
        Place here = new Place(at, line, column, "");
        if (forward) {
            for (Place place : places) {
                if (order.compare(place, here) > 0) {
                    return place;
                }
            }
            return places.get(0);
        }
        for (int i = places.size() - 1; i >= 0; i--) {
            if (order.compare(places.get(i), here) < 0) {
                return places.get(i);
            }
        }
        return places.get(places.size() - 1);
    }

    /** Where {@code place} stands among all TODOs, 1-based. */
    int indexOf(Place place) {
        return places.indexOf(place) + 1;
    }
}
