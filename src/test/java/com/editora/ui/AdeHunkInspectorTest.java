package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a language server is asked of one hunk (C7): its lines' problems, and who uses what they declare. */
class AdeHunkInspectorTest {

    private static final Path FILE = Path.of("Retry.java").toAbsolutePath();
    private static final String TEXT =
            "class Retry {\n    int max;\n\n    int retry(int n) {\n        return n;\n    }\n}\n";

    private static McpBridge.Symbol symbol(String name, int line, int end, McpBridge.Symbol... inner) {
        return new McpBridge.Symbol(name, "", "method", line, end, List.of(inner));
    }

    private static final List<McpBridge.Symbol> OUTLINE =
            List.of(symbol("Retry", 1, 7, symbol("max", 2, 2), symbol("retry(int) : int", 4, 6)));

    /** A server that says what it is given. */
    private static final class Fake implements AdeHunkInspector.Files {
        boolean served = true;
        boolean settles = true;
        boolean says = true;
        List<McpBridge.Diagnostic> problems = List.of();
        List<McpBridge.Location> users = List.of();
        final List<String> asked = new ArrayList<>();

        @Override
        public AdeDiagnosticsCheck.Asked ask(Path file) {
            return served ? new AdeDiagnosticsCheck.Asked(() -> true, () -> settles) : null;
        }

        @Override
        public List<McpBridge.Diagnostic> problems(Path file) {
            return problems;
        }

        @Override
        public List<McpBridge.Symbol> symbols(Path file) {
            if (!says) {
                throw new IllegalStateException("No answer for the outline in time.");
            }
            return OUTLINE;
        }

        @Override
        public List<McpBridge.Location> references(Path file, int line, int column) {
            asked.add(line + ":" + column);
            return users;
        }

        @Override
        public void close() {}
    }

    private static AdeHunkInspector.Found run(Fake files, int from, int to) {
        AdeHunkInspector.Found found = new AdeHunkInspector(200).run(files, FILE, TEXT, from, to, () -> false);
        assertNotNull(found);
        return found;
    }

    @Test
    void theProblemsOfItsLinesAndTheUsersOfWhatTheyDeclareItselfLeftOut() {
        Fake files = new Fake();
        files.problems = List.of(
                new McpBridge.Diagnostic(1, 1, "ERROR", "elsewhere", "java"),
                new McpBridge.Diagnostic(3, 1, 4, 5, "WARNING", "spans into it", "java"),
                new McpBridge.Diagnostic(5, 9, "ERROR", "in it", "java"),
                new McpBridge.Diagnostic(5, 9, "HINT", "no problem", "java"));
        files.users =
                List.of(new McpBridge.Location(FILE.toString(), 4, 9), new McpBridge.Location("/p/Pay.java", 12, 3));
        AdeHunkInspector.Found found = run(files, 4, 5);
        assertTrue(found.served() && found.complete());
        assertEquals(
                List.of("spans into it", "in it"),
                found.problems().stream().map(McpBridge.Diagnostic::message).toList());
        assertEquals("retry", found.symbol());
        assertEquals(List.of("4:9"), files.asked, "at the name, not the line's start");
        assertEquals(List.of(new McpBridge.Location("/p/Pay.java", 12, 3)), found.references());
    }

    @Test
    void aHunkThatDeclaresNothingIsAboutWhatItIsIn() {
        Fake files = new Fake();
        assertEquals("retry", run(files, 5, 5).symbol(), "the method around it");
        assertEquals("Retry", run(files, 3, 3).symbol(), "the class, between its members");
        assertEquals("Retry", run(files, 1, 7).symbol(), "a class declared with its members: the class");
        assertEquals("", run(files, 9, 9).symbol());
    }

    @Test
    void noServerAnAnswerNotInTimeAndAServerThatDoesNotSayAreEachSaid() {
        Fake files = new Fake();
        files.served = false;
        assertFalse(run(files, 4, 5).served());

        files.served = true;
        files.settles = false;
        assertFalse(run(files, 4, 5).complete(), "never finished: there may be more");

        files.settles = true;
        files.says = false;
        AdeHunkInspector.Found unsaid = run(files, 4, 5);
        assertNull(unsaid.references(), "not said, which is not none");
        assertTrue(unsaid.complete());
    }

    @Test
    void stoppedItSaysNothing() {
        Fake files = new Fake();
        files.settles = false;
        assertNull(new AdeHunkInspector(60_000).run(files, FILE, TEXT, 4, 5, () -> true));
    }

    @Test
    void manyReferencesAreCountedPastTheMost() {
        Fake files = new Fake();
        List<McpBridge.Location> many = new ArrayList<>();
        for (int i = 1; i <= AdeHunkInspector.MAX_REFERENCES + 7; i++) {
            many.add(new McpBridge.Location("/p/Pay.java", i, 1));
        }
        files.users = many;
        AdeHunkInspector.Found found = run(files, 4, 4);
        assertEquals(AdeHunkInspector.MAX_REFERENCES, found.references().size());
        assertEquals(7, found.more());
    }

    @Test
    void namesAsTheyAreInTheText() {
        assertEquals("retry", AdeHunkInspector.bare("retry(int) : void"));
        assertEquals("<init>", AdeHunkInspector.bare("<init>"));
        assertEquals(12, AdeHunkInspector.column("    maxRetry retry;", "retry") - 2, "a whole word");
        assertEquals(0, AdeHunkInspector.column("maxRetry", "Retry"));
    }
}
