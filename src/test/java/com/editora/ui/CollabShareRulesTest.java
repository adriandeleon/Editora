package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.collab.SessionMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What of a shared project guests may list and open: ignored, secret and outside files never. */
class CollabShareRulesTest {

    @TempDir
    Path root;

    private CollabShareRules project() throws Exception {
        Files.writeString(root.resolve(".gitignore"), "build/\n*.log\n");
        Files.writeString(root.resolve("README.md"), "# hi\n");
        Files.writeString(root.resolve(".env"), "TOKEN=x\n");
        Files.writeString(root.resolve(".env.local"), "TOKEN=y\n");
        Files.writeString(root.resolve("server.pem"), "key\n");
        Files.writeString(root.resolve("notes.md.gpg"), "cipher\n");
        Files.writeString(root.resolve("run.log"), "log\n");
        Files.createDirectories(root.resolve("src/sub"));
        Files.writeString(root.resolve("src/Main.java"), "class Main {}\n");
        Files.writeString(root.resolve("src/.gitignore"), "generated.java\n");
        Files.writeString(root.resolve("src/generated.java"), "x\n");
        Files.createDirectories(root.resolve("build"));
        Files.writeString(root.resolve("build/out.txt"), "out\n");
        Files.createDirectories(root.resolve(".git"));
        Files.writeString(root.resolve(".git/config"), "[core]\n");
        return new CollabShareRules(root);
    }

    private static List<String> names(List<SessionMessage.Entry> entries) {
        return entries.stream().map(e -> e.name() + (e.folder() ? "/" : "")).toList();
    }

    @Test
    void listingsLeaveOutIgnoredAndSecretFiles() throws Exception {
        CollabShareRules rules = project();
        assertEquals(List.of("src/", ".gitignore", "README.md"), names(rules.list("")));
        assertEquals(List.of("sub/", ".gitignore", "Main.java"), names(rules.list("src")), "src/.gitignore applies");
        assertNull(rules.list("build"), "an ignored folder is not listed");
        assertNull(rules.list(".git"));
        assertNull(rules.list("../"), "nor anything above the root");
    }

    @Test
    void onlySharedFilesResolve() throws Exception {
        CollabShareRules rules = project();
        assertNotNull(rules.resolve("README.md", false));
        assertNotNull(rules.resolve("src/Main.java", false));
        for (String no : List.of(
                ".env",
                ".env.local",
                "server.pem",
                "notes.md.gpg",
                "run.log",
                "src/generated.java",
                "build/out.txt",
                ".git/config",
                "../outside.txt",
                "src",
                "missing.txt",
                "/etc/passwd")) {
            assertNull(rules.resolve(no, false), no);
        }
    }

    @Test
    void aLinkLeadingOutOfTheProjectIsNeitherListedNorOpened(@TempDir Path elsewhere) throws Exception {
        CollabShareRules rules = project();
        Path secret = Files.writeString(elsewhere.resolve("secret.txt"), "not yours\n");
        try {
            Files.createSymbolicLink(root.resolve("link.txt"), secret);
            Files.createSymbolicLink(root.resolve("linkdir"), elsewhere);
        } catch (UnsupportedOperationException | java.io.IOException noLinks) {
            return; // a filesystem without links has nothing to test here
        }
        assertNull(rules.resolve("link.txt", false));
        assertNull(rules.resolve("linkdir/secret.txt", false));
        assertEquals(List.of("src/", ".gitignore", "README.md"), names(rules.list("")), "links are not listed");
    }

    @Test
    void aBufferIsKnownByItsPathUnderTheRoot() throws Exception {
        CollabShareRules rules = project();
        assertEquals("src/Main.java", rules.idOf(root.resolve("src/Main.java")));
        assertNull(rules.idOf(root.resolve(".env")));
        assertNull(rules.idOf(root.getParent().resolve("x.txt")));
        assertNull(rules.idOf(null));
    }

    /**
     * COLLAB-2: another spelling of an ignored or secret file is refused. On macOS and Windows a different letter
     * case reaches the same file; a link inside the project does the same anywhere, so it stands in for it here: the
     * checks run again on the path as it is on disk.
     */
    @Test
    void anotherSpellingOfAnIgnoredOrSecretFileIsRefused() throws Exception {
        CollabShareRules rules = project();
        Files.writeString(root.resolve("id_rsa"), "key\n");
        try {
            Files.createSymbolicLink(root.resolve("Build"), root.resolve("build")); // as BUILD/ is build/ on APFS
            Files.createSymbolicLink(root.resolve("notes.txt"), root.resolve("run.log"));
            Files.createSymbolicLink(root.resolve("key.txt"), root.resolve("id_rsa"));
            Files.createSymbolicLink(root.resolve("vcs"), root.resolve(".git"));
        } catch (UnsupportedOperationException | java.io.IOException noLinks) {
            return; // a filesystem without links has nothing to test here
        }
        assertNull(rules.resolve("Build/out.txt", false), "an ignored folder under another name");
        assertNull(rules.list("Build"));
        assertNull(rules.resolve("notes.txt", false), "an ignored file under another name");
        assertNull(rules.resolve("key.txt", false), "a secret file under another name");
        assertNull(rules.resolve("vcs/config", false), ".git under another name");
        assertNotNull(rules.resolve("src/Main.java", false), "the real spelling still opens");
    }

    /** COLLAB-2: Windows drops a trailing dot or space, so {@code id_rsa.} would open {@code id_rsa}. */
    @Test
    void windowsNamesEndingInADotOrASpaceAreRefused() {
        for (String no : List.of("id_rsa.", ".git./config", "server.key.", ".env ", "src./Main.java")) {
            assertFalse(CollabShareRules.pathShared(no, true), no);
        }
        assertTrue(CollabShareRules.pathShared("src/Main.java", true));
        assertTrue(CollabShareRules.pathShared("a.b/c.d", true));
        assertTrue(CollabShareRules.pathShared("notes.", false), "a legal name elsewhere");
    }

    /**
     * COLLAB-11: an id Windows cannot have as a path made {@code root.resolve} throw in the open thread, so the guest
     * never heard back and its copy waited in "opening" for good. It is refused by name now, and a resolve that throws
     * is a refusal.
     */
    @Test
    void namesWindowsCannotHaveAreRefusedThere() {
        for (String no : List.of("a:b", "src/x?.java", "what*", "q\"uote", "pipe|d", "<tag>")) {
            assertFalse(CollabShareRules.pathShared(no, true), no);
        }
        assertTrue(CollabShareRules.pathShared("a:b", false), "a legal name elsewhere");
        assertTrue(CollabShareRules.pathShared("src/Main.java", true));
    }
}
