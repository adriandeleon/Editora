package com.editora.objective;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reading a project's recipes and what may happen with one (O9): used only in a trusted folder and as approved; a file
 * changed since is asked about again.
 */
class RecipeLoaderTest {

    @TempDir
    Path dir;

    private Path workflows(Path project) throws IOException {
        return Files.createDirectories(project.resolve(RecipeLoader.FOLDER));
    }

    @Test
    void aProjectsRecipesAreListedByNameEachWithItsRecipeOrWhyNot() throws Exception {
        Path project = dir.resolve("p");
        assertEquals(List.of(), RecipeLoader.list(project), "no folder: none");
        Path w = workflows(project);
        Files.writeString(w.resolve("b-bugfix.json"), RecipeTest.BUG_FIX);
        Files.writeString(
                w.resolve("a-wide.json"),
                "{\"version\": 1, \"name\": \"W\", \"permissions\": {}, " + "\"stages\": [{\"title\": \"T\"}]}");
        Files.writeString(w.resolve("notes.txt"), "not a recipe");
        Files.writeString(w.resolve("c-big.json"), " ".repeat(Recipe.MAX_BYTES + 1));
        Files.write(w.resolve("d-latin.json"), new byte[] {'{', (byte) 0xE9, '}'});
        Path outside = Files.writeString(dir.resolve("elsewhere.json"), RecipeTest.BUG_FIX);
        boolean links = true;
        try {
            Files.createSymbolicLink(w.resolve("e-link.json"), outside);
        } catch (IOException | UnsupportedOperationException e) {
            links = false; // a system with no links: that part is not checked here
        }

        List<RecipeLoader.Entry> listed = RecipeLoader.list(project);
        assertEquals(
                links
                        ? List.of("a-wide.json", "b-bugfix.json", "c-big.json", "d-latin.json", "e-link.json")
                        : List.of("a-wide.json", "b-bugfix.json", "c-big.json", "d-latin.json"),
                listed.stream().map(RecipeLoader.Entry::file).toList());
        assertEquals("field", listed.get(0).parsed().problem().key());
        RecipeLoader.Entry bugfix = listed.get(1);
        assertNotNull(bugfix.recipe());
        assertEquals(Recipe.fingerprint(RecipeTest.BUG_FIX), bugfix.fingerprint());
        assertEquals(new Recipe.Chosen("b-bugfix.json", bugfix.fingerprint(), bugfix.recipe()), bugfix.chosen());
        assertEquals("size", listed.get(2).parsed().problem().key());
        assertEquals("json", listed.get(3).parsed().problem().key());
        if (links) {
            assertEquals("link", listed.get(4).parsed().problem().key(), "a link is not followed out of the project");
            assertNull(listed.get(4).chosen());
        }
    }

    @Test
    void atMostFiftyFilesAreRead() throws Exception {
        Path w = workflows(dir.resolve("p"));
        for (int i = 0; i < RecipeLoader.MAX_FILES + 5; i++) {
            Files.writeString(w.resolve(String.format("r%02d.json", i)), RecipeTest.BUG_FIX);
        }
        List<RecipeLoader.Entry> listed = RecipeLoader.list(dir.resolve("p"));
        assertEquals(RecipeLoader.MAX_FILES, listed.size());
        assertEquals("r00.json", listed.getFirst().file());
    }

    /** Untrusted: never offered. Trusted: asked until this very file is approved, and again once it changed. */
    @Test
    void aRecipeIsUsedOnlyTrustedAndAsApprovedAndATamperedOneAsksAgain() {
        String fp = Recipe.fingerprint(RecipeTest.BUG_FIX);
        assertEquals(RecipeLoader.Gate.UNTRUSTED, RecipeLoader.gate(false, fp, fp), "approved, but not trusted");
        assertEquals(RecipeLoader.Gate.ASK, RecipeLoader.gate(true, null, fp));
        assertEquals(RecipeLoader.Gate.USE, RecipeLoader.gate(true, fp, fp));
        String tampered = Recipe.fingerprint(RecipeTest.BUG_FIX.replace("collaborative", "autonomous"));
        assertEquals(RecipeLoader.Gate.ASK, RecipeLoader.gate(true, fp, tampered));
        assertEquals(RecipeLoader.Gate.ASK, RecipeLoader.gate(true, "", ""), "unread: never used");
    }

    /** An approval is kept on disk for the next start; an unreadable file approves nothing. */
    @Test
    void approvalsAreKeptAndAnUnreadableFileApprovesNothing() throws Exception {
        Path config = dir.resolve("config");
        Path project = Files.createDirectories(dir.resolve("p"));
        RecipeApprovals approvals = new RecipeApprovals(config);
        assertNull(approvals.approved(project, "bugfix.json"));
        approvals.approve(project, "bugfix.json", "abc").get(10, TimeUnit.SECONDS);
        assertEquals("abc", approvals.approved(project, "bugfix.json"));
        assertNull(approvals.approved(project, "other.json"));
        assertNull(approvals.approved(Files.createDirectories(dir.resolve("q")), "bugfix.json"), "per project");

        RecipeApprovals again = new RecipeApprovals(config);
        assertEquals("abc", again.approved(project, "bugfix.json"), "read back after a restart");

        Path file = config.resolve(ObjectiveStore.DIRECTORY_NAME).resolve(RecipeApprovals.FILE);
        assertTrue(Files.isRegularFile(file));
        Files.writeString(file, "{ not json");
        assertNull(new RecipeApprovals(config).approved(project, "bugfix.json"), "unreadable: asked again");
    }
}
