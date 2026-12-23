package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;

import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceFoldersOptions;
import org.eclipse.lsp4j.WorkspaceServerCapabilities;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiRootFoldersTest {

    private static ServerCapabilities caps(Boolean supported, Either<String, Boolean> changes) {
        var folders = new WorkspaceFoldersOptions();
        folders.setSupported(supported);
        folders.setChangeNotifications(changes);
        var ws = new WorkspaceServerCapabilities();
        ws.setWorkspaceFolders(folders);
        var c = new ServerCapabilities();
        c.setWorkspace(ws);
        return c;
    }

    @Test
    void supportsChangesNeedsSupportedAndChangeNotifications() {
        assertTrue(MultiRootFolders.supportsChanges(caps(true, Either.forRight(true))), "pyright, yaml");
        assertTrue(MultiRootFolders.supportsChanges(caps(true, Either.forLeft("ws-folders"))), "gopls: an id");
        assertFalse(MultiRootFolders.supportsChanges(caps(true, Either.forRight(false))));
        assertFalse(MultiRootFolders.supportsChanges(caps(true, Either.forLeft(" "))));
        assertFalse(MultiRootFolders.supportsChanges(caps(true, null)), "folders at initialize only");
        assertFalse(MultiRootFolders.supportsChanges(caps(false, Either.forRight(true))));
        assertFalse(MultiRootFolders.supportsChanges(caps(null, Either.forRight(true))));
        assertFalse(MultiRootFolders.supportsChanges(new ServerCapabilities()), "typescript-language-server");
        assertFalse(MultiRootFolders.supportsChanges(null));
    }

    @Test
    void serversWhoseStartDependsOnTheRootStayOnePerRoot() {
        for (String id : List.of("java", "maven-pom", "xml", "html", "bash", "typescript", "astro", "spring-boot")) {
            assertFalse(MultiRootFolders.eligible(id), id);
        }
        for (String id : List.of("python", "go", "rust", "yaml", "clangd")) {
            assertTrue(MultiRootFolders.eligible(id), id);
        }
        assertFalse(MultiRootFolders.eligible(null));
    }

    @Test
    void aPythonRootSharesOnlyWithRootsBesideIt() {
        List<Path> folders = List.of(Path.of("/w/app"), Path.of("/w/tools"));
        assertFalse(MultiRootFolders.mayShare("python", folders, Path.of("/w/app/backend")), "inside one");
        assertFalse(MultiRootFolders.mayShare("python", folders, Path.of("/w")), "around them");
        assertFalse(MultiRootFolders.mayShare("python", folders, Path.of("/w/x/../tools/gen")), "normalized");
        assertTrue(MultiRootFolders.mayShare("python", folders, Path.of("/w/application")), "not a prefix match");
        assertTrue(MultiRootFolders.mayShare("python", List.of(), Path.of("/w")));
        assertTrue(MultiRootFolders.mayShare("go", folders, Path.of("/w/app/backend")), "Pyright's alone");
    }

    @Test
    void deepestHoldingPicksTheNearestFolderByPathComponents() {
        Path a = Path.of("/w/app");
        Path inner = Path.of("/w/app/backend");
        List<Path> folders = List.of(a, inner);
        assertEquals(inner, MultiRootFolders.deepestHolding(folders, Path.of("/w/app/backend/x.py")));
        assertEquals(a, MultiRootFolders.deepestHolding(folders, Path.of("/w/app/x.py")));
        assertNull(MultiRootFolders.deepestHolding(folders, Path.of("/w/application/x.py")), "not a prefix match");
        assertNull(MultiRootFolders.deepestHolding(folders, null));
    }

    @Test
    void pathOfReadsFileUrisOnly() {
        assertEquals(Path.of("/w/app"), MultiRootFolders.pathOf("file:///w/app"));
        assertNull(MultiRootFolders.pathOf("jdt://contents/x"));
        assertNull(MultiRootFolders.pathOf("file://bad host/%"));
        assertNull(MultiRootFolders.pathOf(null));
    }

    @Test
    void eventsUnderFoldersKeepsEachChangeOnceWhateverTheNesting() {
        Path a = Path.of("/w/app");
        Path inner = Path.of("/w/app/backend");
        var changes = List.of(
                new LspManager.WatchedFile(Path.of("/w/app/backend/m.py"), LspManager.WatchedKind.CHANGED),
                new LspManager.WatchedFile(Path.of("/w/other/n.py"), LspManager.WatchedKind.CREATED),
                new LspManager.WatchedFile(Path.of("/w/app/o.py"), LspManager.WatchedKind.DELETED));
        var events = LspFileWatching.eventsUnderFolders(changes, List.of(a, inner), WireUris.LOCAL);
        assertEquals(2, events.size());
        assertEquals(
                DocumentUris.of(Path.of("/w/app/backend/m.py")), events.get(0).getUri());
        assertEquals(DocumentUris.of(Path.of("/w/app/o.py")), events.get(1).getUri());
    }
}
