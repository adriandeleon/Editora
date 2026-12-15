package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.fold.FoldRegions.Region;
import com.editora.lsp.LspManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** The pure parts of the Files viewer's navigation (T4 of docs/ade-ide-tools.md). */
class AdeFilesNavigationTest {

    @TempDir
    Path tmp;

    @Test
    void aQuoteNamesItsPathAndLinesAndFencesTheTextWithItsLanguage() {
        assertEquals(
                "src/A.java, line 3:\n\n```java\n    int x = 1;\n```",
                AdeFilesNavigation.quoteOf("src/A.java", 3, 3, "    int x = 1;", "java"),
                "one line, its indentation kept");
        assertEquals(
                "a.py, lines 2–4:\n\n```python\ndef f():\n    return 1\n```",
                AdeFilesNavigation.quoteOf("a.py", 2, 4, "def f():\r\n    return 1\r\n\n", "python"),
                "line breaks made plain, the trailing ones dropped");
        assertEquals(
                "notes.txt, line 1:\n\n```\nplain\n```",
                AdeFilesNavigation.quoteOf("notes.txt", 1, 1, "plain", "plaintext"),
                "plain text: no language tag");
        assertEquals(
                "README.md, lines 1–3:\n\n````markdown\n```sh\nls\n```\n````",
                AdeFilesNavigation.quoteOf("README.md", 1, 3, "```sh\nls\n```", "markdown"),
                "a fence longer than any the text holds");
    }

    private static StructureNode node(String label, int line, int end, StructureNode... children) {
        StructureNode n = new StructureNode(new Region(line, end), label, "class", line);
        n.children().addAll(List.of(children));
        return n;
    }

    @Test
    void theOutlineIsNamedByTheSymbolsTheCaretIsIn() {
        List<StructureNode> outline =
                List.of(node("A", 0, 20, node("run", 2, 5), node("stop", 7, 9)), node("B", 22, 30));
        assertEquals(List.of("A", "run"), AdeFilesNavigation.pathAt(outline, 3));
        assertEquals(List.of("A"), AdeFilesNavigation.pathAt(outline, 6), "between methods: the class");
        assertEquals(List.of("B"), AdeFilesNavigation.pathAt(outline, 22));
        assertEquals(List.of(), AdeFilesNavigation.pathAt(outline, 21), "between classes: none");
        StructureNode noRange = new StructureNode(null, "CONST", "constant", 40);
        assertEquals(List.of("CONST"), AdeFilesNavigation.pathAt(List.of(noRange), 40), "no range: its own line");
        assertEquals(List.of(), AdeFilesNavigation.pathAt(List.of(noRange), 41));
    }

    @Test
    void theOutlineRowsGoDepthFirstAndStopAtTheirCap() {
        List<StructureNode> outline =
                List.of(node("A", 0, 20, node("run", 2, 5), node("stop", 7, 9)), node("B", 22, 30));
        assertEquals(
                List.of(
                        new AdeFilesNavigation.OutlineRow("A", "class", 0, 0),
                        new AdeFilesNavigation.OutlineRow("run", "class", 2, 1),
                        new AdeFilesNavigation.OutlineRow("stop", "class", 7, 1),
                        new AdeFilesNavigation.OutlineRow("B", "class", 22, 0)),
                AdeFilesNavigation.rows(outline, 10));
        assertEquals(2, AdeFilesNavigation.rows(outline, 2).size());
    }

    @Test
    void theNameAtAColumnIsTheIdentifierAroundIt() {
        assertEquals("helper", AdeFilesNavigation.nameAt("\thelper()", 3));
        assertEquals("helper", AdeFilesNavigation.nameAt("\thelper()", 7), "at its end");
        assertEquals("$el_1", AdeFilesNavigation.nameAt("x = $el_1;", 5));
        assertEquals("", AdeFilesNavigation.nameAt("  ( ) ", 3));
        assertEquals("", AdeFilesNavigation.nameAt("", 4));
    }

    @Test
    void everyGreyedStateSaysWhy() {
        for (AdeFilesNavigation.Server s : AdeFilesNavigation.Server.values()) {
            boolean answers = s == AdeFilesNavigation.Server.READY || s == AdeFilesNavigation.Server.NONE;
            assertEquals(answers, AdeFilesNavigation.reason(s).isEmpty(), s.name());
        }
        assertEquals(tr("ade.filesNav.lsp.starting"), AdeFilesNavigation.reason(AdeFilesNavigation.Server.STARTING));
    }

    @Test
    void onlyTargetsOnThisComputerAreListedAndTheirLinesRead() throws Exception {
        Path a = Files.writeString(tmp.resolve("a.go"), "package main\r\n\r\nfunc helper() {\r\n}\r\n");
        List<AdeFilesNavigation.Ref> local = AdeFilesNavigation.local(List.of(
                new LspManager.Target(a, 2, 5),
                new LspManager.Target(null, 10, 0, "jdt://contents/rt.jar/java.lang/String.class")));
        assertEquals(List.of(new AdeFilesNavigation.Ref(a, 2, 5, "")), local, "a library's class file is left out");
        List<AdeFilesNavigation.Ref> read = AdeFilesNavigation.withText(
                List.of(local.getFirst(), new AdeFilesNavigation.Ref(tmp.resolve("gone.go"), 0, 0, "")));
        assertEquals("func helper() {", read.get(0).text());
        assertEquals("", read.get(1).text(), "a file gone: its place alone");
    }

    @Test
    void theGutterLinesUpItsNumbers() {
        assertEquals("  7", AdeViewerGutter.pad(7, 120));
        assertEquals("120", AdeViewerGutter.pad(120, 120));
        assertEquals("1", AdeViewerGutter.pad(1, 0));
        assertFalse(AdeViewerGutter.pad(1000, 999).isBlank());
    }
}
