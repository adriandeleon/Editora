package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.todo.TodoMatch;
import com.editora.todo.TodoService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The TODOs the Project Map marks and steps through (Map gaps round 3, item 5). */
class ProjectMapTodosTest {

    private static final Path ROOT = Path.of("/work/app").toAbsolutePath();

    /** A match on the 1-based {@code line} and {@code col}, as the scanner gives them. */
    private static TodoMatch match(int line, int col, String text) {
        return new TodoMatch(0, 4, line, col, "  // " + text + "  ", "TODO", "#ffcc00");
    }

    private static TodoService.FileTodos file(String rel, TodoMatch... matches) {
        return new TodoService.FileTodos(ROOT.resolve(rel), List.of(matches));
    }

    @Test
    void filesAreCountedAndFoldersAddThemUpBelowTheRoot() {
        ProjectMapTodos todos = new ProjectMapTodos(
                List.of(
                        file("src/a/A.java", match(3, 5, "TODO one"), match(1, 1, "TODO two")),
                        file("src/b.java", match(2, 1, "FIXME three")), // lower case: the order is the same on Windows
                        new TodoService.FileTodos(
                                Path.of("/elsewhere/C.java").toAbsolutePath(), List.of(match(1, 1, "x"))),
                        file("docs/empty.md")),
                ROOT);
        assertEquals(2, todos.of(ROOT.resolve("src/a/A.java")));
        assertEquals(2, todos.of(ROOT.resolve("src/a")));
        assertEquals(3, todos.of(ROOT.resolve("src")));
        assertEquals(3, todos.of(ROOT));
        assertEquals(0, todos.of(ROOT.getParent()), "nothing above the root");
        assertFalse(todos.has(ROOT.resolve("docs")), "a file with no match counts nothing");
        // Path order, which is case-insensitive on Windows: "src/B.java" came before "src/a/A.java" only elsewhere.
        assertEquals(List.of(ROOT.resolve("src/a/A.java"), ROOT.resolve("src/b.java")), todos.files(), "path order");
        assertEquals(
                List.of(
                        new ProjectMapTodos.Place(ROOT.resolve("src/a/A.java"), 0, 0, "// TODO two"),
                        new ProjectMapTodos.Place(ROOT.resolve("src/a/A.java"), 2, 4, "// TODO one"),
                        new ProjectMapTodos.Place(ROOT.resolve("src/b.java"), 1, 0, "// FIXME three")),
                todos.places(),
                "0-based, line by line, the text trimmed");
        assertFalse(todos.truncated());
        assertTrue(new ProjectMapTodos(List.of(), ROOT, true).truncated());
    }

    @Test
    void nextAndPreviousGoRound() {
        ProjectMapTodos todos = new ProjectMapTodos(
                List.of(file("A.java", match(1, 1, "a1"), match(5, 1, "a5")), file("B.java", match(2, 1, "b2"))), ROOT);
        Path a = ROOT.resolve("A.java");
        Path b = ROOT.resolve("B.java");
        assertEquals("a1", todos.step(null, 0, 0, true).text().substring(3), "from nowhere: the first");
        assertEquals("b2", todos.step(null, 0, 0, false).text().substring(3), "or the last");
        assertEquals(4, todos.step(a, 0, 0, true).line());
        assertEquals(b, todos.step(a, 4, 0, true).file());
        assertEquals(a, todos.step(b, 1, 0, true).file(), "past the last: round to the first");
        assertEquals(b, todos.step(a, 0, 0, false).file(), "before the first: round to the last");
        assertEquals(3, todos.indexOf(todos.step(a, 4, 0, true)));
        assertNull(ProjectMapTodos.NONE.step(a, 0, 0, true));
    }

    @Test
    void theTodosChipIsAStatusFilterLikeTheOthers() {
        ProjectMapModel.Entry entry = new ProjectMapModel.Entry(ROOT.resolve("A.java"), ROOT, 1, false);
        ProjectMapModel.Filters todosOnly = new ProjectMapModel.Filters(
                "", false, false, false, false, false, false, true, ProjectMapModel.TypeFilter.ALL);
        assertTrue(todosOnly.active());
        assertTrue(ProjectMapModel.matches(entry, todosOnly, false, false, false, false, false, false, true));
        assertFalse(ProjectMapModel.matches(entry, todosOnly, false, false, false, false, false, false, false));
        ProjectMapModel.Filters withProblems = new ProjectMapModel.Filters(
                "", false, false, false, false, false, true, true, ProjectMapModel.TypeFilter.ALL);
        assertTrue(
                ProjectMapModel.matches(entry, withProblems, false, false, false, false, false, true, false),
                "chips are alternatives: problems or TODOs");
        assertFalse(new ProjectMapModel.Filters(
                        "", false, false, false, false, false, false, ProjectMapModel.TypeFilter.ALL)
                .todos());
    }
}
