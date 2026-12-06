package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;

import com.editora.text.LspTextEdit;
import org.eclipse.lsp4j.FileOperationFilter;
import org.eclipse.lsp4j.FileOperationOptions;
import org.eclipse.lsp4j.FileOperationPattern;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintLabelPart;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code window/showDocument}, the file operations a server
 * registers for, and what an inlay hint says when hovered and where Ctrl/Cmd-click on it goes.
 */
class LspProtocolFeaturesTest {

    @Test
    void showDocumentOpensFilesHereAndWebPagesInTheBrowserAndNothingElse() {
        LanguageServerSession.ShownDocument file = LanguageServerSession.shownDocument("file:///work/a%20b.rs", false);
        assertEquals(Path.of("/work/a b.rs"), file.file());
        assertEquals(
                "https://docs.rs/serde",
                LanguageServerSession.shownDocument("https://docs.rs/serde", true)
                        .url());
        assertEquals(
                "http://localhost:8080/",
                LanguageServerSession.shownDocument("http://localhost:8080/", false)
                        .url());
        assertNull(LanguageServerSession.shownDocument("file:///work/a.rs", true), "a file shown externally: not here");
        assertNull(LanguageServerSession.shownDocument("jdt://contents/x", false));
        assertNull(LanguageServerSession.shownDocument("javascript:alert(1)", true));
        assertNull(LanguageServerSession.shownDocument("", false));
    }

    @Test
    void aServerErrorMessageIsTaggedAsAnError() {
        List<String> statuses = new java.util.ArrayList<>();
        var spec = new LspServerRegistry.ServerSpec("rust", List.of("rust-analyzer"), List.of());
        var s = new LanguageServerSession(
                spec, Path.of("/p"), d -> {}, (type, message) -> statuses.add(type + "|" + message));
        s.showMessage(
                new org.eclipse.lsp4j.MessageParams(org.eclipse.lsp4j.MessageType.Error, "Failed to load workspace"));
        s.showMessage(new org.eclipse.lsp4j.MessageParams(org.eclipse.lsp4j.MessageType.Info, "Indexing"));
        assertEquals(List.of(LspManager.MESSAGE_ERROR + "|Failed to load workspace", "Message|Indexing"), statuses);
    }

    @Test
    void showDocumentReadsAFileUriWhereTheServerRuns() {
        // A server in a container knows the project as /workspace: its file: URI names the local copy (M11).
        WireUris container = new WireUris() {
            @Override
            public String toWire(String key) {
                return key.replace("file:///home/me/proj/", "file:///workspace/");
            }

            @Override
            public String toKey(String wireUri) {
                return wireUri.replace("file:///workspace/", "file:///home/me/proj/");
            }
        };
        assertEquals(
                Path.of("/home/me/proj/main.go"),
                LanguageServerSession.shownDocument("file:///workspace/main.go", false, container)
                        .file());
        // On an SSH host the file is that host's: never the local file that happens to have the same path.
        assertNull(
                LanguageServerSession.shownDocument("file:///home/ana/x.go", false, WireUris.remote("ana@build:22")),
                "a host not connected opens nothing here, rather than /home/ana/x.go of this machine");
    }

    private static FileOperationOptions options(String... globs) {
        FileOperationOptions o = new FileOperationOptions();
        if (globs.length > 0) {
            o.setFilters(List.of(globs).stream()
                    .map(g -> {
                        FileOperationFilter f = new FileOperationFilter();
                        f.setPattern(new FileOperationPattern(g));
                        f.setScheme("file");
                        return f;
                    })
                    .toList());
        }
        return o;
    }

    @Test
    void aFileOperationGoesToAServerWhoseFiltersTakeThePath() {
        assertFalse(LanguageServerSession.fileOperationTakes(null, Path.of("/w/a.ts")), "not registered: none");
        assertTrue(LanguageServerSession.fileOperationTakes(options(), Path.of("/w/a.ts")), "no filters: every path");
        assertTrue(LanguageServerSession.fileOperationTakes(options("**/*.{ts,tsx}"), Path.of("/w/src/a.ts")));
        assertTrue(LanguageServerSession.fileOperationTakes(options("*.rs"), Path.of("/w/src/lib.rs")));
        assertFalse(LanguageServerSession.fileOperationTakes(options("**/*.ts"), Path.of("/w/src/a.py")));
        FileOperationOptions untitled = options("**/*");
        untitled.getFilters().getFirst().setScheme("untitled");
        assertFalse(LanguageServerSession.fileOperationTakes(untitled, Path.of("/w/a.ts")), "another scheme");
    }

    @Test
    void aCreatedFileOrFolderGoesToAServerThatTakesItsKind() {
        assertTrue(
                LanguageServerSession.clientCapabilities()
                        .getWorkspace()
                        .getFileOperations()
                        .getDidCreate(),
                "declared");
        FileOperationOptions rust = options("**/*.rs");
        rust.getFilters().getFirst().getPattern().setMatches("file");
        Path lib = Path.of("/w/src/lib.rs");
        Path notes = Path.of("/w/notes.md");
        assertEquals(List.of(lib), LanguageServerSession.takenBy(rust, List.of(notes, lib), false));
        Path folder = Path.of("/w/src/parser.rs");
        assertEquals(List.of(), LanguageServerSession.takenBy(rust, List.of(folder), true), "a folder: not a file");
        FileOperationOptions folders = options("**/*");
        folders.getFilters().getFirst().getPattern().setMatches("folder");
        assertEquals(List.of(folder), LanguageServerSession.takenBy(folders, List.of(folder), true));
        assertEquals(List.of(), LanguageServerSession.takenBy(folders, List.of(lib), false));
        assertTrue(LanguageServerSession.fileOperationTakes(folders, lib), "a path that is gone: either kind");
        assertEquals(List.of(), LanguageServerSession.takenBy(null, List.of(lib), false), "not registered");
    }

    @Test
    void aHintsEditsAreKeptWholeOrNotAtAll() {
        InlayHint hint = new InlayHint(new Position(0, 5), Either.forLeft(": i32"));
        assertEquals(List.of(), LspInlineHints.inlayEdits(hint), "none");
        hint.setTextEdits(List.of(
                new TextEdit(new Range(new Position(0, 5), new Position(0, 5)), ": i32"),
                new TextEdit(new Range(new Position(0, 0), new Position(0, 4)), "")));
        assertEquals(
                List.of(new LspTextEdit(0, 5, 0, 5, ": i32"), new LspTextEdit(0, 0, 0, 4, "")),
                LspInlineHints.inlayEdits(hint));
        hint.setTextEdits(List.of(
                new TextEdit(new Range(new Position(0, 5), new Position(0, 5)), ": i32"), new TextEdit()));
        assertEquals(List.of(), LspInlineHints.inlayEdits(hint), "a malformed one drops the set");
    }

    @Test
    void aHintsTooltipAndTargetComeFromItOrItsLabelParts() {
        InlayHint plain = new InlayHint(new Position(0, 4), Either.forLeft(": i32"));
        assertNull(LspInlineHints.inlayTooltip(plain));
        assertNull(LspInlineHints.inlayTarget(plain));
        plain.setTooltip(Either.forRight(new MarkupContent("markdown", "  the inferred type  ")));
        assertEquals("the inferred type", LspInlineHints.inlayTooltip(plain));

        InlayHintLabelPart colon = new InlayHintLabelPart(": ");
        InlayHintLabelPart type = new InlayHintLabelPart("Vec<Item>");
        type.setTooltip(Either.forLeft("struct Item"));
        Location at = new Location("file:///w/src/item.rs", new Range(new Position(3, 11), new Position(3, 15)));
        type.setLocation(at);
        InlayHint parts = new InlayHint(new Position(1, 8), Either.forRight(List.of(colon, type)));
        assertEquals("struct Item", LspInlineHints.inlayTooltip(parts));
        assertEquals(at, LspInlineHints.inlayTarget(parts));
        assertEquals(": Vec<Item>", LspInlineHints.inlayLabel(parts));
    }
}
