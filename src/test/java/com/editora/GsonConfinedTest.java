package com.editora;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Editora reads its own JSON with Jackson. Gson is on the module path because LSP4J speaks it, so it belongs only
 * where LSP and DAP payloads arrive as Gson trees; anywhere else it is a second JSON library doing the same job
 * (the r/java review, 2026-11-28, found {@code docker inspect} parsed with Gson).
 */
@Tag("guard")
class GsonConfinedTest {

    /** Packages that handle LSP4J's Gson payloads, and the few UI classes that read jdtls's and lemminx's replies. */
    private static final List<String> ALLOWED = List.of(
            "module-info.java",
            "com/editora/lsp/",
            "com/editora/dap/",
            "com/editora/install/JvmLspSmoke.java",
            "com/editora/ui/LspRefactorings.java",
            // relays LSP4J's completion items and signature help between a shared file's host and guests
            "com/editora/ui/CollabLanguage.java",
            "com/editora/ui/XmlLspActions.java");

    @Test
    void gsonIsUsedOnlyForLanguageServerAndDebugAdapterPayloads() throws Exception {
        Path root = Path.of("src/main/java");
        assertTrue(Files.isDirectory(root), "Run from the Maven project root");
        List<String> found = new ArrayList<>();
        try (var files = Files.walk(root)) {
            for (Path file :
                    files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String rel = root.relativize(file).toString().replace('\\', '/');
                if (ALLOWED.stream().noneMatch(rel::startsWith)
                        && Files.readString(file).contains("com.google.gson")) {
                    found.add(rel);
                }
            }
        }
        assertTrue(found.isEmpty(), "use Jackson (as the rest of Editora does), not Gson, in: " + found);
    }
}
