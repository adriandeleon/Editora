package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A project folder reached through a symlink has two spellings, like macOS's {@code /var} and {@code /private/var} or
 * Windows' {@code RUNNER~1} and {@code runneradmin}. The agent's guard took the real spelling (the one language
 * servers and the debugger report) for a path outside the project.
 */
class ProjectPathsTest {

    @TempDir
    Path tmp;

    private Path real;
    private Path link;

    @BeforeEach
    void setUp() throws Exception {
        real = Files.createDirectories(tmp.resolve("real/project")).toRealPath();
        Files.writeString(real.resolve("A.java"), "class A {}\n");
        Files.createDirectories(tmp.resolve("outside"));
        try {
            link = Files.createSymbolicLink(tmp.resolve("link"), real);
        } catch (UnsupportedOperationException | java.io.IOException | SecurityException e) {
            assumeTrue(false, "no symlinks here: " + e);
        }
    }

    @Test
    void aPathInTheRealSpellingIsInsideAndComesBackInTheFoldersSpelling() {
        assertEquals(link.resolve("A.java"), ProjectPaths.inside(link, real.resolve("A.java")));
        assertEquals(link.resolve("src/New.java"), ProjectPaths.inside(link, real.resolve("src/New.java")), "not yet");
        assertEquals("A.java", ProjectPaths.relative(link, real.resolve("A.java")));
        assertEquals(
                "A.java", ProjectPaths.relativeOr(link, real.resolve("A.java").toString()));
    }

    @Test
    void theFoldersOwnSpellingAndRelativePathsStayAsTheyAre() {
        assertEquals(link.resolve("A.java"), ProjectPaths.inside(link, Path.of("A.java")));
        assertEquals(real.resolve("A.java"), ProjectPaths.inside(real, link.resolve("A.java")));
    }

    @Test
    void outsideIsOutsideInEitherSpelling() {
        assertNull(ProjectPaths.inside(link, Path.of("../outside/x.txt")));
        assertNull(ProjectPaths.inside(link, tmp.resolve("outside/x.txt")));
        assertNull(ProjectPaths.inside(link, real.resolve("../x.txt")));
        assertNull(ProjectPaths.relative(link, tmp.resolve("outside/x.txt")));
        String outside = tmp.resolve("outside/x.txt").toString();
        assertEquals(outside, ProjectPaths.relativeOr(link, outside));
    }

    @Test
    void theToolGuardTakesAFileTheLanguageServerReportedInTheRealSpelling() throws Exception {
        Tool.Context ctx = new Tool.Context() {
            @Override
            public Path root() {
                return link;
            }

            @Override
            public McpBridge bridge() {
                throw new UnsupportedOperationException();
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                throw new Tool.Failure("not here");
            }

            @Override
            public boolean stopped() {
                return false;
            }
        };
        ObjectMapper m = new ObjectMapper();
        String abs = real.resolve("A.java").toString().replace("\\", "\\\\");
        assertEquals(link.resolve("A.java"), ReadTools.path(ctx, m.readTree("{\"path\":\"" + abs + "\"}"), "path"));
        assertEquals("A.java", ReadTools.rel(ctx, real.resolve("A.java")));
        assertThrows(
                Tool.Failure.class, () -> ReadTools.path(ctx, m.readTree("{\"path\":\"../outside/x.txt\"}"), "path"));
        assertEquals(
                new EditoraAgent.Location(link.resolve("A.java").toString(), 3),
                EditoraAgent.location(link, m.readTree("{\"path\":\"" + abs + "\",\"line\":3}")));
    }
}
