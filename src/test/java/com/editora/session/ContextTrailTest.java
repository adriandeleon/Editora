package com.editora.session;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.agent.AcpJson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a transcript says of its agent's context (C11): the files its tools named, its compactions and what was said. */
class ContextTrailTest {

    private static final Path FOLDER = Path.of("work").toAbsolutePath();

    private final List<TranscriptEvent> entries = new ArrayList<>();

    private void prompt(int turn, String text) {
        entries.add(new TranscriptEvent.UserPrompt(text, null, false, turn));
    }

    private void call(String kind, String title, String status, String... paths) {
        List<AcpJson.Location> at = new ArrayList<>();
        for (String p : paths) {
            at.add(new AcpJson.Location(p, null));
        }
        entries.add(new TranscriptEvent.ToolCall(
                new AcpJson.ToolCall("t" + entries.size(), title, kind, status, at, "", null)));
    }

    private ContextTrail trail() {
        return ContextTrail.of(entries, FOLDER);
    }

    private static String said(ContextTrail.FileUse f) {
        return f.path() + " r" + f.read() + " s" + f.symbols() + " c" + f.changed() + (f.current() ? "" : " old");
    }

    @Test
    void eachFileIsThereOnceWithTheTurnsThatNamedItTheLastNamedFirst() {
        prompt(1, "go");
        call("read", "Read", "completed", FOLDER.resolve("src/A.java").toString());
        call("read", "Read", "completed", "src/../b.txt");
        call("other", "editora: document_symbols", "completed", "src/A.java");
        call("other", "editora: read_buffer", "completed", "c.txt");
        prompt(2, "more");
        call("edit", "Edit", "completed", "src/A.java");
        call("read", "Read", "completed", "src/A.java");
        assertEquals(
                List.of("src/A.java r[1, 2] s[1] c[2]", "c.txt r[1] s[] c[]", "b.txt r[1] s[] c[]"),
                trail().files().stream().map(ContextTrailTest::said).toList());
    }

    /**
     * Before: an agent names files from its working folder by the real path (macOS: {@code /private/var} for {@code
     * /var}), so under a linked folder no file it read was the session's, and the Context view listed none.
     */
    @Test
    void aFileNamedByTheFoldersRealPathIsUnderTheFolder() {
        Path real = Path.of("elsewhere/work").toAbsolutePath();
        prompt(1, "go");
        call("read", "Read", "completed", real.resolve("src/Retry.java").toString());
        call("read", "Read", "completed", real.toString());
        assertEquals(
                List.of("src/Retry.java r[1] s[] c[]"),
                ContextTrail.of(entries, FOLDER, real).files().stream()
                        .map(ContextTrailTest::said)
                        .toList(),
                "inside, by its path in the folder; the folder itself is no file");
        assertTrue(ContextTrail.of(entries, FOLDER).files().stream()
                .noneMatch(f -> f.path().equals("src/Retry.java")));
    }

    @Test
    void aCallThatFailedOrSearchedOrNamesTheFolderNamesNoFile() {
        prompt(1, "go");
        call("read", "Read", "failed", "refused.txt");
        call("search", "Search", "completed", "src");
        call("execute", "Run", "completed", "src/A.java");
        call("read", "List", "completed", FOLDER.toString());
        call("other", "github: get_issue", "completed", "x");
        assertEquals(List.of(), trail().files());
    }

    @Test
    void aFileElsewhereKeepsItsPathAndIsSaidToBe() {
        prompt(1, "go");
        Path other = FOLDER.resolveSibling("elsewhere/x.txt");
        call("read", "Read", "completed", other.toString());
        ContextTrail.FileUse f = trail().files().getFirst();
        assertFalse(f.inside());
        assertEquals(other.toString().replace('\\', '/'), f.path());
    }

    @Test
    void whatCameBeforeTheLastCompactionIsSaidToBeAndNotCounted() {
        prompt(1, "twelve chars");
        entries.add(new TranscriptEvent.AgentText("an answer"));
        call("read", "Read", "completed", "a.txt");
        call("read", "Read", "completed", "b.txt");
        entries.add(new TranscriptEvent.Compacted("auto", 120_000, 5));
        prompt(2, "four");
        entries.add(new TranscriptEvent.AgentText("eight ch"));
        call("read", "Read", "completed", "b.txt");
        ContextTrail t = trail();
        assertEquals(
                List.of("b.txt r[1, 2] s[] c[]", "a.txt r[1] s[] c[] old"),
                t.files().stream().map(ContextTrailTest::said).toList());
        assertEquals(4, t.promptChars());
        assertEquals(8, t.replyChars());
        assertEquals(1, t.compactions().size());
    }

    @Test
    void aRewoundTurnChangedNothingButWhatItReadWasRead() {
        prompt(1, "go");
        call("edit", "Edit", "completed", "a.txt");
        prompt(2, "more");
        call("edit", "Edit", "completed", "a.txt", "b.txt");
        call("read", "Read", "completed", "c.txt");
        entries.add(new TranscriptEvent.Rewound(2, 2, "rewound"));
        assertEquals(
                List.of("c.txt r[2] s[] c[]", "a.txt r[] s[] c[1]"),
                trail().files().stream().map(ContextTrailTest::said).toList());
    }

    @Test
    void noTranscriptSaysNothing() {
        assertTrue(ContextTrail.of(List.of(), null).files().isEmpty());
        assertEquals(1, ContextTrail.tokens(1));
        assertEquals(2, ContextTrail.tokens(8));
    }
}
