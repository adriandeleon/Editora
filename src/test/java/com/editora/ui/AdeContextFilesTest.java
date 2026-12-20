package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.harness.SecretRedactor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** What the Context view says of a file (C11): its size, whether it is there, and how many values look like secrets. */
class AdeContextFilesTest {

    @TempDir
    Path dir;

    private AdeContextFiles.Found read(String... paths) {
        SecretRedactor redactor = SecretRedactor.of(List.of(), java.util.Map.of());
        return AdeContextFiles.read(dir, List.of(paths), t -> redactor.redact(t).text());
    }

    @Test
    void aFilesSizeAndSecretsAreCountedAndItsTextIsNotKept() throws Exception {
        Files.writeString(dir.resolve("a.txt"), "eight ch");
        String key = "q7Zk2LmP9xRt4VbN";
        Files.writeString(dir.resolve(".env"), "DB_PASSWORD=" + key + "\nAPI_TOKEN=" + key + "x\nNAME=demo\n");
        Files.write(dir.resolve("logo.png"), new byte[] {1, 0, 2, 0});
        Files.createDirectories(dir.resolve("gen"));
        AdeContextFiles.Found found = read("a.txt", ".env", "logo.png", "gen/", "gone.txt");
        assertEquals(new AdeContextFiles.Stat(true, false, 2, 0), found.stats().get("a.txt"));
        assertEquals(2, found.stats().get(".env").secrets());
        assertEquals(-1, found.stats().get("logo.png").tokens(), "no text, so no tokens are claimed");
        assertEquals(new AdeContextFiles.Stat(true, true, -1, 0), found.stats().get("gen/"));
        assertEquals(AdeContextFiles.Stat.GONE, found.stats().get("gone.txt"));
        assertFalse(found.toString().contains(key));
    }

    @Test
    void aPlaceholderAlreadyInAFileIsNoSecret() throws Exception {
        Files.writeString(dir.resolve("log.txt"), "token [REDACTED:api-key] used\n");
        assertEquals(0, read("log.txt").stats().get("log.txt").secrets());
    }

    @Test
    void theRuleFilesThatAreThereAreNamed() throws Exception {
        assertEquals(List.of(), read().rules());
        Files.writeString(dir.resolve("AGENTS.md"), "x");
        Files.createDirectories(dir.resolve(".editora"));
        Files.writeString(dir.resolve(".editora/agent.md"), "x");
        assertEquals(List.of("AGENTS.md", ".editora/agent.md"), read().rules());
    }
}
