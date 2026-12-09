package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link TypeScriptProjectSize}: the TypeScript and JavaScript a tsserver would load, counted without packages or builds. */
class TypeScriptProjectSizeTest {

    @TempDir
    Path dir;

    private void file(String relative) throws Exception {
        Path p = dir.resolve(relative);
        Files.createDirectories(p.getParent());
        Files.writeString(p, "export {};\n");
    }

    @Test
    void countsTypeScriptAndJavaScriptSourcesOnly() throws Exception {
        file("src/a.ts");
        file("src/b.tsx");
        file("src/c.d.ts");
        file("src/d.mts");
        file("src/e.cts");
        file("lib/f.js");
        file("lib/g.jsx");
        file("lib/h.mjs");
        file("lib/i.cjs");
        file("src/readme.md");
        file("src/style.css");
        file("src/data.json");
        file("src/.ts"); // a dotfile named like an extension
        assertEquals(9, TypeScriptProjectSize.count(dir, 100, 1_000));
    }

    @Test
    void skipsPackagesBuildOutputAndHiddenFolders() throws Exception {
        file("src/a.ts");
        file("node_modules/pkg/index.d.ts");
        file("bower_components/x/x.js");
        file("jspm_packages/y/y.js");
        file("dist/a.js");
        file("out/a.js");
        file(".git/hooks/z.js");
        file("packages/p/node_modules/q/q.ts");
        assertEquals(1, TypeScriptProjectSize.count(dir, 100, 1_000), "only src/a.ts");
    }

    @Test
    void stopsAtTheThresholdAndAfterTheEntryLimit() throws Exception {
        for (int i = 0; i < 6; i++) {
            file("m" + i + ".ts");
        }
        assertEquals(4, TypeScriptProjectSize.count(dir, 4, 1_000), "no need to count past the threshold");
        assertTrue(TypeScriptProjectSize.large(dir, 6));
        assertFalse(TypeScriptProjectSize.large(dir, 7));
        assertTrue(TypeScriptProjectSize.count(dir, 100, 3) < 6, "a huge root is not walked to the end");
    }

    @Test
    void aMissingOrPlainFileRootCountsNothing() throws Exception {
        file("a.ts");
        assertEquals(0, TypeScriptProjectSize.count(dir.resolve("missing"), 10, 100));
        assertEquals(0, TypeScriptProjectSize.count(dir.resolve("a.ts"), 10, 100));
    }
}
