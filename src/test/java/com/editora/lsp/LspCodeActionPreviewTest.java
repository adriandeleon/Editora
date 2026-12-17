package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A code action resolved for an agent's preview ({@link LspCodeActions#resolvedForPreview}): its edit drafted, the
 * command it would also run named, the action kept as resolved so applying it does not ask the server again.
 */
class LspCodeActionPreviewTest {

    private static final Path FILE = Path.of("/p/A.java").toAbsolutePath();

    private static LspManager.CodeActionItem item(Object raw) {
        return new LspManager.CodeActionItem("Import List", "quickfix", true, raw, Map.of(), 0);
    }

    @Test
    void anActionsEditIsDraftedAndTheActionKeptAsResolved() {
        CodeAction action = new CodeAction("Import List");
        action.setEdit(new WorkspaceEdit(Map.of(
                FILE.toUri().toString(),
                List.of(new TextEdit(new Range(new Position(0, 0), new Position(0, 0)), "import java.util.List;\n")))));
        LspManager.ResolvedAction r =
                LspCodeActions.resolvedForPreview(item(action), action, WorkspaceEditDrafts.EditBasis.UNKNOWN, null);
        assertNull(r.failure());
        assertNull(r.commandTitle());
        assertNotNull(r.mapped());
        assertEquals(FILE, r.mapped().edits().getFirst().file());
        assertSame(action, r.item().raw(), "applied as resolved");
        assertEquals("Import List", r.item().title());
    }

    @Test
    void theCommandItAlsoRunsIsNamedByItsTitle() {
        CodeAction action = new CodeAction("Implement methods");
        action.setCommand(new Command("Add unimplemented methods", "java.action.implement"));
        LspManager.ResolvedAction r =
                LspCodeActions.resolvedForPreview(item(action), action, WorkspaceEditDrafts.EditBasis.UNKNOWN, null);
        assertNull(r.mapped());
        assertEquals("Add unimplemented methods", r.commandTitle());
        assertNull(r.failure());
    }

    @Test
    void anActionThatResolvesToNothingSaysSo() {
        CodeAction action = new CodeAction("Inline method");
        LspManager.ResolvedAction r =
                LspCodeActions.resolvedForPreview(item(action), action, WorkspaceEditDrafts.EditBasis.UNKNOWN, null);
        assertEquals("it resolved to no change", r.failure());
        LspManager.ResolvedAction failed = LspCodeActions.resolvedForPreview(
                item(action), action, WorkspaceEditDrafts.EditBasis.UNKNOWN, "server error");
        assertEquals("server error", failed.failure(), "the server's own reason first");
    }
}
