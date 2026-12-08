package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final List<Path> reads = new CopyOnWriteArrayList<>();
    private final ToolRegistry tools = new ToolRegistry(ReadTools.all());
    private Tool.Context ctx;

    private static final String FOO = """
            package x;

            class Foo {
                int count;

                void bar(int n) {
                    count += n;
                }

                void baz() {
                    bar(1);
                }
            }
            """;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        Files.createDirectories(root.resolve("src"));
        Files.writeString(root.resolve("src/Foo.java"), FOO);
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return bridge;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                reads.add(file);
                try {
                    return Files.readString(file);
                } catch (Exception e) {
                    throw new Tool.Failure("no such file");
                }
            }
        };
        String foo = root.resolve("src/Foo.java").toString();
        McpBridge.Symbol bar = new McpBridge.Symbol("bar(int)", "void", "Method", 6, 8, List.of());
        McpBridge.Symbol baz = new McpBridge.Symbol("baz()", "void", "Method", 10, 12, List.of());
        McpBridge.Symbol count = new McpBridge.Symbol("count", "int", "Field", 4, 4, List.of());
        bridge.symbols.put(foo, List.of(new McpBridge.Symbol("Foo", "", "Class", 3, 13, List.of(count, bar, baz))));
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    @Test
    void readFileNumbersTheLinesAndSaysHowToGoOn() throws Exception {
        Files.writeString(root.resolve("big.txt"), "x\n".repeat(ReadTools.DEFAULT_READ_LINES + 10));
        ToolRegistry.Outcome r = call("read_file", "{\"path\":\"big.txt\"}");
        assertTrue(r.ok(), r.text());
        assertTrue(r.text().startsWith("  1| x\n  2| x"), r.text());
        assertTrue(r.text().endsWith("big.txt has 410 lines; ask for start_line 401 to go on)"), r.text());
        ToolRegistry.Outcome part = call("read_file", "{\"path\":\"src/Foo.java\",\"start_line\":6,\"end_line\":7}");
        assertEquals(
                "6|     void bar(int n) {\n7|         count += n;\n(src/Foo.java has 13 lines; ask for start_line 8 to go on)",
                part.text());
        assertEquals("Read src/Foo.java:6–7", part.title());
    }

    @Test
    void aPathOutsideTheProjectIsRefusedBeforeAnythingIsRead() {
        ToolRegistry.Outcome r = call("read_file", "{\"path\":\"../secret\"}");
        assertFalse(r.ok());
        assertTrue(r.text().contains("outside the project folder"), r.text());
        assertTrue(reads.isEmpty());
        assertFalse(call("outline", "{\"path\":\"/etc/passwd\"}").ok());
        assertTrue(bridge.openedForLsp.isEmpty(), "nothing outside is opened on a language server");
    }

    @Test
    void theOutlineShowsTheStructureWithLineSpansAndOpensTheFileInTheBackground() {
        ToolRegistry.Outcome r = call("outline", "{\"path\":\"src/Foo.java\"}");
        assertEquals(
                "class Foo (lines 3–13)\n  field count int (lines 4–4)\n  method bar(int) void (lines 6–8)\n"
                        + "  method baz() void (lines 10–12)\n",
                r.text());
        assertEquals(List.of(root.resolve("src/Foo.java").toString()), bridge.openedForLsp);
    }

    @Test
    void readSymbolFindsAPlainOrQualifiedNameAndShowsOnlyItsLines() {
        String plain = call("read_symbol", "{\"path\":\"src/Foo.java\",\"symbol\":\"bar\"}")
                .text();
        assertEquals("6|     void bar(int n) {\n7|         count += n;\n8|     }", plain);
        assertEquals(
                plain,
                call("read_symbol", "{\"path\":\"src/Foo.java\",\"symbol\":\"Foo.bar\"}")
                        .text());
        ToolRegistry.Outcome missing = call("read_symbol", "{\"path\":\"src/Foo.java\",\"symbol\":\"qux\"}");
        assertFalse(missing.ok());
        assertTrue(missing.text().contains("Call outline"), missing.text());
    }

    @Test
    void lookupsFindTheSymbolsColumnOnTheLineAndShowEachTargetsSource() {
        String foo = root.resolve("src/Foo.java").toString();
        bridge.definitions.put(foo + ":11", List.of(new McpBridge.Location(foo, 6, 10)));
        ToolRegistry.Outcome r = call("definition", "{\"path\":\"src/Foo.java\",\"line\":11,\"symbol\":\"bar\"}");
        assertEquals("src/Foo.java:6: void bar(int n) {", r.text());
        assertEquals(List.of("definition " + foo + ":11:9"), bridge.lookups, "column of bar on '        bar(1);'");
        assertEquals("Definition of bar (src/Foo.java:11)", r.title());

        ToolRegistry.Outcome wrong = call("references", "{\"path\":\"src/Foo.java\",\"line\":11,\"symbol\":\"nope\"}");
        assertFalse(wrong.ok());
        assertTrue(wrong.text().contains("which reads: bar(1);"), wrong.text());
    }

    @Test
    void theColumnPrefersAWholeWord() {
        assertEquals(10, ReadTools.column("int bars; bar(1);", "bar"));
        assertEquals(4, ReadTools.column("int bars;", "bar"), "else any occurrence");
        assertEquals(-1, ReadTools.column("int x;", "bar"));
    }

    /** A PEM key's body lines (made up): base64, 64 characters each. */
    static final String KEY_BODY_1 = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQC7VJTUt9Us8cKj";

    static final String KEY_BODY_2 = "MjYrL3Vj7Vg5Qn9Dq0nM5Ow8Hb1G3tqYk8YJmWqfPZxXr6s2LwQ4NcuV0mHk9Tz1";

    private void writeKey() throws Exception {
        Files.writeString(
                root.resolve("key.pem"),
                "-----BEGIN PRIVATE KEY-----\n" + KEY_BODY_1 + "\n" + KEY_BODY_2 + "\nAbC0=\n"
                        + "-----END PRIVATE KEY-----\n");
    }

    @Test
    void aLineRangeInsideAPrivateKeyShowsNoneOfItsBody() throws Exception {
        writeKey();
        String r = call("read_file", "{\"path\":\"key.pem\",\"start_line\":2,\"end_line\":3}")
                .text();
        assertFalse(r.contains(KEY_BODY_1) || r.contains(KEY_BODY_2), r);
        assertTrue(r.startsWith("2| [REDACTED:private-key]\n3| [REDACTED:private-key]"), "line numbers kept: " + r);
        String whole = call("read_file", "{\"path\":\"key.pem\"}").text();
        assertFalse(whole.contains(KEY_BODY_1) || whole.contains("AbC0="), whole);
        assertEquals(5, whole.lines().count(), "one line per line of the file: " + whole);
    }

    @Test
    void aSearchHitOnAPrivateKeysBodyLineShowsNoneOfIt() throws Exception {
        writeKey();
        bridge.hits.add(new McpBridge.SearchMatch(root.resolve("key.pem").toString(), 2, 1, KEY_BODY_1));
        bridge.hits.add(new McpBridge.SearchMatch(root.resolve("src/Foo.java").toString(), 4, 1, "int count;"));
        String r = call("search", "{\"pattern\":\"MIIE\"}").text();
        assertFalse(r.contains(KEY_BODY_1), r);
        assertTrue(r.contains("key.pem:2: [REDACTED:private-key]"), r);
        assertTrue(r.contains("src/Foo.java:4: int count;"), r);
    }

    @Test
    void searchKeepsToTheGlobAndCountsWhatItLeftOut() {
        for (int i = 1; i <= ReadTools.MAX_HITS + 5; i++) {
            bridge.hits.add(new McpBridge.SearchMatch(
                    root.resolve("src/A" + i + ".java").toString(), i, 1, "  hit  "));
        }
        bridge.hits.add(new McpBridge.SearchMatch(root.resolve("README.md").toString(), 1, 1, "hit"));
        String r = call("search", "{\"pattern\":\"hit\",\"glob\":\"src/**\"}").text();
        assertTrue(r.startsWith("src/A1.java:1: hit\n"), r);
        assertFalse(r.contains("README"), r);
        assertTrue(r.endsWith("…(5 more; narrow the pattern or the glob)"), r);
    }

    @Test
    void listFilesSkipsBuildOutputAndHiddenFolders() throws Exception {
        Files.createDirectories(root.resolve("target/classes"));
        Files.writeString(root.resolve("target/classes/X.class"), "");
        Files.createDirectories(root.resolve(".git"));
        Files.writeString(root.resolve(".git/HEAD"), "");
        Files.writeString(root.resolve("pom.xml"), "");
        assertEquals("pom.xml\nsrc/Foo.java", call("list_files", "{}").text());
        assertEquals(
                "src/Foo.java", call("list_files", "{\"glob\":\"**/*.java\"}").text());
    }

    @Test
    void diagnosticsAndGitStatusAreReadable() {
        bridge.diagnostics.add(new McpBridge.Diagnostic(7, 9, "ERROR", "cannot find symbol", "jdtls"));
        assertEquals(
                "7:9 error: cannot find symbol",
                call("diagnostics", "{\"path\":\"src/Foo.java\"}").text());
        bridge.git = new McpBridge.GitState(
                true,
                root.toString(),
                "main",
                "origin/main",
                1,
                0,
                List.of(new McpBridge.GitFileState("src/Foo.java", ".", "M", null)));
        assertEquals(
                "Branch: main, upstream origin/main (ahead 1, behind 0)\n.M src/Foo.java",
                call("git_status", "{}").text());
    }

    @Test
    void withoutAWindowTheEditorToolsSaySoAndReadsStillWork() {
        Tool.Context headless = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return null;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                return ctx.readFile(file);
            }
        };
        assertFalse(
                tools.call("outline", "{\"path\":\"src/Foo.java\"}", headless).ok());
        assertTrue(
                tools.call("read_file", "{\"path\":\"src/Foo.java\"}", headless).ok());
    }

    @Test
    void everyToolHasAStrictSchema() {
        var defs = tools.definitions();
        assertEquals(ReadTools.all().size(), defs.size());
        for (var d : defs) {
            var params = d.path("function").path("parameters");
            assertEquals("object", params.path("type").asText(), d.toString());
            assertFalse(params.path("additionalProperties").asBoolean(true), d.toString());
            assertFalse(d.path("function").path("description").asText().isBlank(), d.toString());
        }
        new ObjectMapper().valueToTree(defs); // serializable as is
    }
}
