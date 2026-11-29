package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;

import org.eclipse.lsp4j.FileOperationFilter;
import org.eclipse.lsp4j.FileOperationOptions;
import org.eclipse.lsp4j.FileOperationPattern;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintLabelPart;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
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
