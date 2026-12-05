package com.editora.ui;

import java.util.List;

import com.editora.github.Forge;
import com.editora.text.LspDiagnostic;
import com.editora.text.LspDiagnostic.Severity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pure decisions behind the AI actions: which problems Fix and Explain Error send, where a docstring goes. */
class AiActionsHelpersTest {

    private static LspDiagnostic problem(int startLine, int endLine, Severity severity, String message) {
        return new LspDiagnostic(startLine, 0, endLine, 1, severity, message, "E1", "javac");
    }

    private static LspDiagnostic unusedHint(int line) {
        return new LspDiagnostic(line, 0, line, 1, Severity.HINT, "x is not accessed", null, "pyright", null, true);
    }

    @Test
    void problemLinesKeepsTheSelectionsProblemsCountedFromItsFirstLine() {
        List<LspDiagnostic> all = List.of(
                problem(4, 4, Severity.ERROR, "before"),
                problem(10, 10, Severity.ERROR, "cannot find symbol"),
                problem(8, 11, Severity.WARNING, "spans into it"),
                unusedHint(10),
                problem(20, 20, Severity.ERROR, "after"));
        assertEquals(
                List.of("line 1: cannot find symbol (javac: E1)", "line 1: spans into it (javac: E1)"),
                AiCoordinator.problemLines(all, 10, 12).stream().sorted().toList());
        assertEquals(List.of(), AiCoordinator.problemLines(all, 13, 19));
    }

    @Test
    void worstOnLinePrefersTheMostSevereAndSkipsFadedHints() {
        LspDiagnostic warning = problem(3, 3, Severity.WARNING, "w");
        LspDiagnostic error = problem(2, 4, Severity.ERROR, "e");
        assertEquals(error, AiCoordinator.worstOnLine(List.of(warning, error, unusedHint(3)), 3));
        assertNull(AiCoordinator.worstOnLine(List.of(unusedHint(3)), 3));
        assertNull(AiCoordinator.worstOnLine(List.of(warning), 5));
    }

    @Test
    void aPythonDocstringGoesInsideTheDefinitionAtItsBodysIndent() {
        assertEquals(AiCoordinator.DocPlacement.AFTER_FIRST_LINE, AiCoordinator.docPlacement("Python"));
        assertEquals(AiCoordinator.DocPlacement.ABOVE, AiCoordinator.docPlacement("Java"));
        assertEquals(AiCoordinator.DocPlacement.ABOVE, AiCoordinator.docPlacement(""));
        assertEquals("        ", AiCoordinator.bodyIndent("    ", "        return 1"));
        assertEquals("        ", AiCoordinator.bodyIndent("    ", "    x = 1"), "not deeper: four spaces more");
        assertEquals("    ", AiCoordinator.bodyIndent("", null));
        assertEquals("\t", AiCoordinator.bodyIndent("", "\treturn 1"));
    }

    @Test
    void onlyAPatternThatCompilesGoesToTheFindBar() {
        assertTrue(AiCoordinator.validRegex("\\d{4}-\\d{2}"));
        assertFalse(AiCoordinator.validRegex("(unclosed"));
    }

    @Test
    void theShellIsNamedForThePlatform() {
        assertEquals("PowerShell on Windows", AiCoordinator.shellName(true, false));
        assertEquals("zsh on macOS", AiCoordinator.shellName(false, true));
        assertEquals("bash on Linux", AiCoordinator.shellName(false, false));
    }

    @Test
    void thePrCommandUsesGitLabOnlyWhenItIsTheOneTurnedOn() {
        assertEquals(Forge.GITHUB, AiCoordinator.prForge(true, true));
        assertEquals(Forge.GITHUB, AiCoordinator.prForge(true, false));
        assertEquals(Forge.GITLAB, AiCoordinator.prForge(false, true));
        assertEquals(Forge.GITHUB, AiCoordinator.prForge(false, false));
    }

    @Test
    void convertOffersFiveTargetsAndThenOneOfYourOwn() {
        assertEquals(6, AiCoordinator.CONVERSIONS.size());
        assertTrue(AiCoordinator.CONVERSIONS.getLast().target().isEmpty());
        assertTrue(AiCoordinator.CONVERSIONS.subList(0, 5).stream()
                .noneMatch(c -> c.target().isEmpty()));
    }

    @Test
    void fixWithAiComesLastAmongTheQuickFixesAndLightsTheBulbWhereNothingElseDoes() {
        var server = new com.editora.editor.lsp.CodeAction("Import x", "quickfix", true, new Object());
        assertEquals(List.of(server), LspCoordinator.withAiFix(List.of(server), false));
        var rows = LspCoordinator.withAiFix(List.of(server), true);
        assertEquals(2, rows.size());
        assertEquals(server, rows.getFirst());
        assertTrue(rows.getLast().token() == LspCoordinator.AI_FIX);

        assertEquals("fix", LspCoordinator.bulbWithAiFix("fix", true), "the server's own answer stands");
        assertEquals("assist", LspCoordinator.bulbWithAiFix(null, true));
        assertNull(LspCoordinator.bulbWithAiFix(null, false));
    }
}
