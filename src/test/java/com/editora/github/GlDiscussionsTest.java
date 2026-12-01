package com.editora.github;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A merge request's diff discussions read as review threads, and the calls that answer them. */
class GlDiscussionsTest {

    private static final String URL = "https://gitlab.com/g/p/-/merge_requests/9";

    private static final String DISCUSSIONS = """
            [{"id":"6a9c1750b37d513a43987b574953fceb50b03ce7","individual_note":false,"notes":[
               {"id":101,"type":"DiffNote","body":"Rename this","author":{"username":"alice"},
                "created_at":"2026-12-01T10:00:00Z","system":false,"resolvable":true,"resolved":false,
                "position":{"base_sha":"b","start_sha":"s","head_sha":"head1","old_path":"A.java","new_path":"A.java",
                            "position_type":"text","old_line":null,"new_line":14,
                            "line_range":{"start":{"new_line":12},"end":{"new_line":14}}}},
               {"id":102,"type":"DiffNote","body":"Done","author":{"username":"bob"},"system":false,
                "resolvable":true,"resolved":false,"position":{"new_line":14,"head_sha":"head1"}}]},
             {"id":"bbbb","individual_note":true,"notes":[
               {"id":103,"type":null,"body":"LGTM overall","author":{"username":"carol"},"system":false}]},
             {"id":"cccc","individual_note":false,"notes":[
               {"id":104,"type":"DiffNote","body":"Old line gone","author":{"username":"dan"},"system":false,
                "resolvable":true,"resolved":true,
                "position":{"old_path":"B.java","new_path":"B.java","old_line":7,"new_line":null,"head_sha":"head0"}}]}]
            """;

    @Test
    void readsDiffDiscussionsAsThreads() {
        List<PrThreads.Thread> threads = GlDiscussions.INSTANCE.parse(DISCUSSIONS, "head1", URL);
        assertEquals(2, threads.size(), "a general comment is not a thread on the diff");
        PrThreads.Thread t = threads.get(0);
        assertEquals("6a9c1750b37d513a43987b574953fceb50b03ce7", t.id());
        assertEquals("A.java", t.path());
        assertFalse(t.left(), "a new line is the head side");
        assertEquals(12, t.startLine());
        assertEquals(14, t.line());
        assertFalse(t.resolved());
        assertFalse(t.outdated());
        assertEquals(2, t.comments().size());
        assertEquals("alice", t.comments().get(0).author());
        assertEquals(URL + "#note_101", t.comments().get(0).url());

        PrThreads.Thread old = threads.get(1);
        assertTrue(old.left(), "only an old line: the base side");
        assertTrue(old.resolved());
        assertTrue(old.outdated(), "placed on another head than the one shown");
        assertEquals(0, old.line(), "not marked on the diff");
        assertEquals(7, old.originalLine());
    }

    @Test
    void callsAddressTheMergeRequestsOwnProject() {
        GhInvocation read = GlDiscussions.INSTANCE.read(URL, 9);
        assertNotNull(read);
        assertEquals(
                List.of(
                        "api",
                        "--hostname",
                        "gitlab.com",
                        "--paginate",
                        "projects/g%2Fp/merge_requests/9/discussions?per_page=100"),
                read.args());
        GhInvocation reply = GlDiscussions.INSTANCE.reply(URL, 9, "6a9c", "Thanks\nfixed");
        assertNotNull(reply);
        assertTrue(reply.args().contains("body=@-"));
        assertEquals("Thanks\nfixed", reply.stdin(), "the body never goes on the command line");
        GhInvocation resolve = GlDiscussions.INSTANCE.resolve(URL, 9, "6a9c", true);
        assertNotNull(resolve);
        assertTrue(resolve.args().containsAll(List.of("PUT", "resolved=true")));
        assertNull(GlDiscussions.INSTANCE.reply(URL, 9, "../../x", "b"), "an id is never a path");
        assertNull(GlDiscussions.INSTANCE.read("https://github.com/o/r/pull/9", 9));
    }

    @Test
    void draftsGoOnlyWithAPinnedReview() {
        assertTrue(GlDiscussions.INSTANCE.canCarryDrafts("abc", URL, 9));
        assertFalse(GlDiscussions.INSTANCE.canCarryDrafts("", URL, 9));
        assertFalse(GlDiscussions.INSTANCE.canCarryDrafts("abc", "https://gitlab.com/g/p/-/merge_requests/8", 9));
    }

    @Test
    void anErrorAnswerIsAFailure() {
        assertTrue(GlDiscussions.INSTANCE.failed("{\"message\":\"403 Forbidden\"}"));
        assertFalse(GlDiscussions.INSTANCE.failed("{\"id\":105,\"body\":\"Thanks\"}"));
    }
}
