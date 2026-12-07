package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A Rust file's server root in a project window (LSP/DAP review 2026-12-06, M7): rust-analyzer looks for a
 * {@code Cargo.toml} only in its root and one folder down, so a crate nested deeper is served from its own folder,
 * or from the outermost workspace that holds it.
 */
class LspRustRootTest {

    @TempDir
    Path project;

    private static Path write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }

    private Path root(Path file) {
        return LspCoordinator.diskRoot(new LspRootMemo.Key(project, file, "rust", null), "");
    }

    @Test
    void aCrateTwoLevelsDownIsItsOwnRootAndOneServerServesAllItsFiles() throws Exception {
        write(project.resolve("services/api/Cargo.toml"), "[package]\nname = \"api\"\n");
        Path main = write(project.resolve("services/api/src/main.rs"), "fn main() {}\n");
        Path deep = write(project.resolve("services/api/src/handlers/users.rs"), "\n");

        assertEquals(project.resolve("services/api"), root(main));
        assertEquals(root(main), root(deep), "two files of one crate: one session");
    }

    @Test
    void theOutermostWorkspaceHoldsItsMembers() throws Exception {
        write(project.resolve("rust/Cargo.toml"), "[workspace]\nmembers = [\"crates/*\"]\n");
        write(project.resolve("rust/crates/core/Cargo.toml"), "[package]\nname = \"core\"\n");
        write(project.resolve("rust/crates/cli/Cargo.toml"), "[package]\nname = \"cli\"\n");
        Path core = write(project.resolve("rust/crates/core/src/lib.rs"), "\n");
        Path cli = write(project.resolve("rust/crates/cli/src/main.rs"), "\n");

        assertEquals(project.resolve("rust"), root(core));
        assertEquals(project.resolve("rust"), root(cli), "every member on the workspace's one server");
    }

    @Test
    void aWorkspaceAtTheProjectRootStaysTheProjectRoot() throws Exception {
        write(project.resolve("Cargo.toml"), "[workspace.package]\nversion = \"0.1.0\"\n\n[workspace]\n");
        write(project.resolve("services/api/Cargo.toml"), "[package]\nname = \"api\"\n");
        Path main = write(project.resolve("services/api/src/main.rs"), "\n");
        Path top = write(project.resolve("src/lib.rs"), "\n");

        assertEquals(project, root(main));
        assertEquals(project, root(top));
    }

    @Test
    void aPlainCrateAtTheRootLeavesANestedCrateItsOwn() throws Exception {
        write(project.resolve("Cargo.toml"), "[package]\nname = \"app\"\n# not a [workspace] here\n");
        write(project.resolve("tools/gen/Cargo.toml"), "[package]\nname = \"gen\"\n");
        Path gen = write(project.resolve("tools/gen/src/main.rs"), "\n");
        Path app = write(project.resolve("src/main.rs"), "\n");

        assertEquals(project.resolve("tools/gen"), root(gen));
        assertEquals(project, root(app));
    }

    @Test
    void withoutAProjectTheMembersOfAWorkspaceShareItsServer() throws Exception {
        write(project.resolve("ws/Cargo.toml"), "[workspace]\nmembers = [\"a\", \"b\"]\n");
        write(project.resolve("ws/a/Cargo.toml"), "[package]\nname = \"a\"\n");
        write(project.resolve("ws/b/Cargo.toml"), "[package]\nname = \"b\"\n");
        Path a = write(project.resolve("ws/a/src/lib.rs"), "\n");
        Path b = write(project.resolve("ws/b/src/lib.rs"), "\n");

        assertEquals(project.resolve("ws"), LspCoordinator.diskRoot(new LspRootMemo.Key(null, a, "rust", null), ""));
        assertEquals(project.resolve("ws"), LspCoordinator.diskRoot(new LspRootMemo.Key(null, b, "rust", null), ""));
    }

    @Test
    void aFileWithNoCrateKeepsTheProjectRoot() throws Exception {
        Path loose = write(project.resolve("scripts/build.rs"), "\n");

        assertEquals(project, root(loose));
    }
}
