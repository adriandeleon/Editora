package com.editora.agent;

import java.nio.file.Path;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The files a tool call announces it changes, and an edit's text before worked out backwards (docs/ade-acp-v2.md §2). */
class AcpEditsTest {

    private static final ObjectMapper M = new ObjectMapper();
    private static final Path ROOT = Path.of("/work/project").toAbsolutePath();

    private static JsonNode json(String text) throws Exception {
        return M.readTree(text);
    }

    /** Resolves inside {@link #ROOT}; anything outside it is refused, as {@link AcpFsGuard} refuses it. */
    private static Path resolve(String path) {
        Path p = ROOT.resolve(path).normalize();
        return p.startsWith(ROOT) ? p : null;
    }

    @Test
    void anEditCallNamesItsLocationsAndDiffs() throws Exception {
        AcpEdits.Hint hint = AcpEdits.of(json("""
                        {"toolCallId":"c1","kind":"edit","status":"pending",
                         "locations":[{"path":"a.txt","line":3},{"path":"b.txt"}],
                         "content":[{"type":"diff","path":"a.txt","oldText":"x","newText":"y"},
                                    {"type":"content","content":{"type":"text","text":"note"}}]}"""), AcpEditsTest::resolve);
        assertNotNull(hint);
        assertEquals("c1", hint.toolCallId());
        assertFalse(hint.done());
        assertEquals(List.of(ROOT.resolve("a.txt"), ROOT.resolve("b.txt")), hint.files(), "diff paths first, once");
        assertEquals(List.of(new AcpEdits.Edit(ROOT.resolve("a.txt"), "x", "y")), hint.edits());
    }

    @Test
    void readsSearchesAndCommandsAreNotEdits() throws Exception {
        for (String kind : List.of("read", "search", "execute", "fetch", "think")) {
            assertNull(
                    AcpEdits.of(
                            json("{\"toolCallId\":\"c\",\"kind\":\"" + kind + "\",\"locations\":[{\"path\":\"a\"}]}"),
                            AcpEditsTest::resolve),
                    kind);
        }
        assertNull(
                AcpEdits.of(json("{\"toolCallId\":\"c\",\"status\":\"in_progress\"}"), AcpEditsTest::resolve),
                "a status update with no kind and no diff names nothing");
        AcpEdits.Hint ended =
                AcpEdits.of(json("{\"toolCallId\":\"c\",\"status\":\"completed\"}"), AcpEditsTest::resolve);
        assertNotNull(ended, "a call's end is told: the files it announced earlier are as it left them");
        assertTrue(ended.done());
        assertTrue(ended.files().isEmpty());
    }

    @Test
    void aDiffMakesAnyCallAnEditAndDeleteAndMoveCount() throws Exception {
        assertNotNull(AcpEdits.of(
                json("{\"toolCallId\":\"c\",\"status\":\"completed\","
                        + "\"content\":[{\"type\":\"diff\",\"path\":\"n.txt\",\"newText\":\"new\"}]}"),
                AcpEditsTest::resolve));
        for (String kind : List.of("delete", "move")) {
            AcpEdits.Hint hint = AcpEdits.of(
                    json("{\"toolCallId\":\"c\",\"kind\":\"" + kind + "\",\"locations\":[{\"path\":\"a\"}]}"),
                    AcpEditsTest::resolve);
            assertNotNull(hint, kind);
            assertTrue(hint.edits().isEmpty());
        }
    }

    @Test
    void pathsOutsideTheFolderAreLeftOutAndACallWithNoneLeftIsNoHint() throws Exception {
        AcpEdits.Hint hint = AcpEdits.of(
                json("{\"toolCallId\":\"c\",\"kind\":\"edit\","
                        + "\"locations\":[{\"path\":\"../../etc/passwd\"},{\"path\":\"ok.txt\"}]}"),
                AcpEditsTest::resolve);
        assertNotNull(hint);
        assertEquals(List.of(ROOT.resolve("ok.txt")), hint.files());
        assertNull(AcpEdits.of(
                json("{\"toolCallId\":\"c\",\"kind\":\"edit\",\"locations\":[{\"path\":\"/etc/passwd\"}]}"),
                AcpEditsTest::resolve));
        assertNull(
                AcpEdits.of(json("{\"kind\":\"edit\",\"locations\":[{\"path\":\"a\"}]}"), AcpEditsTest::resolve),
                "no call id");
    }

    @Test
    void failedAndCompletedCallsAreDone() throws Exception {
        for (String status : List.of("completed", "failed")) {
            AcpEdits.Hint hint = AcpEdits.of(
                    json("{\"toolCallId\":\"c\",\"kind\":\"edit\",\"status\":\"" + status
                            + "\",\"locations\":[{\"path\":\"a\"}]}"),
                    AcpEditsTest::resolve);
            assertNotNull(hint);
            assertTrue(hint.done(), status);
        }
    }

    @Test
    void aWholeFileEditGivesItsOldTextBack() {
        assertEquals("old\n", AcpEdits.before("new\n", "old\n", "new\n"));
        assertNull(AcpEdits.before("new\n", null, "new\n"), "created by the edit: there was no text before");
    }

    @Test
    void aSnippetFoundOnceIsPutBack() {
        assertEquals("one\nbefore\nthree\n", AcpEdits.before("one\nafter\nthree\n", "before", "after"));
    }

    @Test
    void aSnippetFoundTwiceOrNotAtAllIsNotGuessed() {
        assertNull(AcpEdits.before("after after", "before", "after"), "two places: which one is unknown");
        assertNull(AcpEdits.before("something else", "before", "after"), "edited again since");
        assertNull(AcpEdits.before("text", "before", ""), "an empty new text matches everywhere");
        assertNull(AcpEdits.before("text", null, "new"), "a created file that no longer is just its new text");
    }

    @Test
    void crlfFilesMatchLfEditsAndKeepTheirLineEnds() {
        assertEquals(
                "one\r\nold line\r\nthree\r\n",
                AcpEdits.before("one\r\nnew line\r\nthree\r\n", "old line\n", "new line\n"));
    }
}
