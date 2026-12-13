package com.editora.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.text.LspDiagnostic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ProjectDiagnosticsTest {

    @TempDir
    Path work;

    private Path linkTo(Path target) throws IOException {
        try {
            return Files.createSymbolicLink(work.resolve("link"), target);
        } catch (UnsupportedOperationException | IOException e) {
            assumeTrue(false, "no symbolic links here: " + e);
            throw e;
        }
    }

    private static LspDiagnostic error(String message) {
        return new LspDiagnostic(0, 0, 0, 1, LspDiagnostic.Severity.ERROR, message, "", "test");
    }

    @Test
    void aSymlinkedPathAndTheRealPathMeetOnOneEntry() throws Exception {
        // Review O5: the set's root is the real path; a server or a tool may name a file through a symlink.
        Path real = Files.createDirectories(work.resolve("real"));
        Path file = Files.writeString(real.resolve("A.java"), "class A {}");
        Path link = linkTo(real);
        ProjectDiagnostics diagnostics = new ProjectDiagnostics();

        diagnostics.accept(link.resolve("A.java"), List.of(error("reported through the link")));
        assertEquals("reported through the link", diagnostics.of(file).get(0).message());
        assertTrue(diagnostics.version(file) > 0, "the real path sees the report's stamp");

        diagnostics.accept(file, List.of(error("reported by the real path")));
        assertEquals(
                "reported by the real path",
                diagnostics.of(link.resolve("A.java")).get(0).message());
        assertEquals(1, diagnostics.all().size(), "one entry, not one per spelling");
    }

    @Test
    void aFileThatIsNotThereYetIsKeyedByItsRealFolder() throws Exception {
        Path real = Files.createDirectories(work.resolve("real"));
        Path link = linkTo(real);
        ProjectDiagnostics diagnostics = new ProjectDiagnostics();
        diagnostics.accept(link.resolve("New.java"), List.of(error("x")));
        assertEquals(1, diagnostics.of(real.resolve("New.java")).size());
        diagnostics.accept(real.resolve("New.java"), List.of());
        assertTrue(diagnostics.of(link.resolve("New.java")).isEmpty(), "an empty report clears it");
    }
}
