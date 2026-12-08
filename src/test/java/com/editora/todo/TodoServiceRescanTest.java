package com.editora.todo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * MAP-2: after a save the Project Map's TODOs are the remembered project scan with only the changed folders read
 * again, not a walk of the whole project (up to 20,000 files) after every save.
 */
class TodoServiceRescanTest {

    @TempDir
    Path temp;

    private Path root;
    private TodoService service;
    private final List<TodoPatterns.Compiled> patterns = TodoPatterns.compile(TodoPatterns.defaults());

    @BeforeEach
    void setUp() throws Exception {
        root = temp.toRealPath();
        Files.writeString(Files.createDirectories(root.resolve("a")).resolve("A.java"), "// TODO a\n");
        Files.writeString(Files.createDirectories(root.resolve("b")).resolve("B.java"), "// TODO b\n");
        Files.writeString(root.resolve("top.txt"), "nothing\n");
        service = new TodoService();
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    private List<String> files(TodoService.Outcome outcome) {
        return outcome.files().stream()
                .map(f -> root.relativize(f.file()).toString().replace('\\', '/'))
                .toList();
    }

    private TodoService.Outcome rescan(Path... dirs) {
        TodoService.Outcome outcome = service.rescanNow(patterns, root, Set.of(dirs), Map.of(), () -> false);
        assertNotNull(outcome);
        return outcome;
    }

    @Test
    void onlyTheChangedFoldersAreReadAgain() throws Exception {
        assertEquals(
                List.of("a/A.java", "b/B.java"), files(service.runAndRemember(patterns, root, Map.of(), () -> false)));

        Files.writeString(root.resolve("a/A.java"), "// TODO a\n// FIXME a too\n");
        Files.writeString(root.resolve("a/New.java"), "// TODO new\n");
        Files.writeString(root.resolve("b/B.java"), "no more\n"); // changed, but not reported
        TodoService.Outcome outcome = rescan(root.resolve("a"));

        assertEquals(List.of("a/A.java", "a/New.java", "b/B.java"), files(outcome), "b was not read again");
        assertEquals(4, outcome.totalMatches());
        assertEquals(3, outcome.fileCount());

        TodoService.Outcome next = rescan(root.resolve("b"));
        assertEquals(List.of("a/A.java", "a/New.java"), files(next), "merged into the last answer, not the first");
        assertEquals(service.run(patterns, root, Map.of(), () -> false), next, "the same as a whole scan now");
    }

    @Test
    void aFolderThatCameIsReadWholeAndOneThatWentTakesItsTodosAlong() throws Exception {
        service.runAndRemember(patterns, root, Map.of(), () -> false);

        Path deep = Files.createDirectories(root.resolve("a/added/deeper"));
        Files.writeString(deep.resolve("D.java"), "// TODO deep\n");
        Files.writeString(root.resolve("a/added/C.java"), "// TODO c\n");
        assertEquals(
                List.of("a/A.java", "a/added/C.java", "a/added/deeper/D.java", "b/B.java"),
                files(rescan(root.resolve("a"))),
                "only a was reported, but everything below it that is new is read");

        Files.delete(deep.resolve("D.java"));
        Files.delete(deep);
        assertEquals(List.of("a/A.java", "a/added/C.java", "b/B.java"), files(rescan(root.resolve("a/added"))));

        Files.delete(root.resolve("b/B.java"));
        Files.delete(root.resolve("b"));
        assertEquals(List.of("a/A.java", "a/added/C.java"), files(rescan(root)), "a folder gone: its TODOs too");
    }

    @Test
    void ignoredAndHiddenFilesStayOutAndAnOpenBufferWins() throws Exception {
        Files.writeString(root.resolve(".gitignore"), "*.log\n");
        service.setRespectGitignore(true);
        service.runAndRemember(patterns, root, Map.of(), () -> false);

        Files.writeString(root.resolve("a/out.log"), "// TODO ignored\n");
        Files.writeString(root.resolve("a/.hidden"), "// TODO hidden\n");
        Path open = root.resolve("a/A.java");
        TodoService.Outcome outcome = service.rescanNow(
                patterns, root, Set.of(root.resolve("a")), Map.of(open, "// TODO one\n// TODO two\n"), () -> false);
        assertNotNull(outcome);
        assertEquals(List.of("a/A.java", "b/B.java"), files(outcome));
        assertEquals(3, outcome.totalMatches(), "the buffer's text, not the file's");
    }

    @Test
    void withNothingToMergeIntoItIsAWholeScan() throws Exception {
        assertEquals(List.of("a/A.java", "b/B.java"), files(rescan(root.resolve("a"))), "nothing remembered");

        Files.writeString(root.resolve("b/B.java"), "// NOTE not a default pattern\n");
        List<TodoPatterns.Compiled> others = TodoPatterns.compile(
                List.of(new TodoPattern("NOTE", "\\bNOTE\\b", TodoPatterns.DEFAULT_COLOR, true, true)));
        TodoService.Outcome outcome = service.rescanNow(others, root, Set.of(root.resolve("a")), Map.of(), () -> false);
        assertNotNull(outcome);
        assertEquals(List.of("b/B.java"), files(outcome), "other patterns: the remembered scan does not fit");

        Path other = root.resolve("b");
        TodoService.Outcome whole = service.rescanNow(others, other, Set.of(other), Map.of(), () -> false);
        assertNotNull(whole);
        assertEquals(List.of("b/B.java"), files(whole), "another root: a whole scan of it");
    }

    @Test
    void aSupersededRescanAnswersNothing() throws Exception {
        service.runAndRemember(patterns, root, Map.of(), () -> false);
        assertEquals(null, service.rescanNow(patterns, root, Set.of(root.resolve("a")), Map.of(), () -> true));
        assertEquals(List.of("a/A.java", "b/B.java"), files(rescan(root.resolve("a"))), "and remembers nothing of it");
    }
}
