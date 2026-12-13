package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link PythonProjectSize}: the Python files pyright would parse, counted with its default excludes. */
class PythonProjectSizeTest {

    @TempDir
    Path dir;

    private void file(String relative) throws Exception {
        Path p = dir.resolve(relative);
        Files.createDirectories(p.getParent());
        Files.writeString(p, "x = 1\n");
    }

    @Test
    void countsPySourcesAndStubsOnly() throws Exception {
        file("a.py");
        file("pkg/b.py");
        file("pkg/c.pyi");
        file("pkg/readme.md");
        file("pkg/d.pyc");
        assertEquals(3, PythonProjectSize.count(dir, 100, 1_000));
    }

    @Test
    void skipsWhatPyrightExcludesByDefault() throws Exception {
        file("src/a.py");
        file(".venv/lib/python3.13/x.py");
        file(".tox/py/y.py");
        file("node_modules/pkg/z.py");
        file("pkg/__pycache__/a.py");
        file("lib/site-packages/w.py");
        file("env/pyvenv.cfg");
        file("env/lib/v.py");
        assertEquals(1, PythonProjectSize.count(dir, 100, 1_000), "only src/a.py");
    }

    @Test
    void stopsAtTheThresholdAndAfterTheEntryLimit() throws Exception {
        for (int i = 0; i < 6; i++) {
            file("m" + i + ".py");
        }
        assertEquals(4, PythonProjectSize.count(dir, 4, 1_000), "no need to count past the threshold");
        assertTrue(PythonProjectSize.large(dir, 6));
        assertFalse(PythonProjectSize.large(dir, 7));
        assertTrue(PythonProjectSize.count(dir, 100, 3) < 6, "a huge root is not walked to the end");
    }

    @Test
    void aMissingOrPlainFileRootCountsNothing() throws Exception {
        file("a.py");
        assertEquals(0, PythonProjectSize.count(dir.resolve("missing"), 10, 100));
        assertEquals(0, PythonProjectSize.count(dir.resolve("a.py"), 10, 100));
    }
}
