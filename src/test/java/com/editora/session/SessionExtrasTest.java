package com.editora.session;

import java.nio.file.Path;
import java.util.List;

import com.editora.agent.AcpJson;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chat's optional extras in the session index (docs/ade-ccd-gaps-2026-12-11.md, G7 and G9): whether the user named
 * it by hand, its transcript view and the side sessions its agent proposed; written only when set, read back as
 * written; and the transcript log's chapter and proposal lines.
 */
class SessionExtrasTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final long DAY = 24L * 60 * 60 * 1000;

    private static SessionRecord chat() {
        return SessionRecord.create("claude", "/work/p", "Fix the parser", 1L);
    }

    private static SessionExtras.Proposal proposal(String id, long at) {
        return new SessionExtras.Proposal(id, "Docs " + id, "Write the docs for " + id, true, at);
    }

    @Test
    void theCatalogKeepsTheIssueAndAnOlderIndexReadsNone() throws Exception {
        SessionRecord r = SessionRecord.create("claude", "/p", "Fix the cart total", 1L)
                .withExtras(SessionExtras.NONE.withIssue(new SessionExtras.IssueLink(12, "Fix it", "https://x/12")));
        JsonNode json = MAPPER.readTree(MAPPER.writeValueAsString(SessionCatalogJson.writeRecord(r)));
        assertEquals(12, json.path("issue").path("number").asInt());
        SessionRecord back = SessionCatalogJson.readRecord(json);
        assertNotNull(back);
        assertEquals(r.extras(), back.extras());
        assertFalse(back.extras().isEmpty());

        JsonNode plain = MAPPER.readTree(MAPPER.writeValueAsString(
                SessionCatalogJson.writeRecord(SessionRecord.create("claude", "/p", "t", 1L))));
        assertFalse(plain.has("issue"), "no issue: nothing written");
        assertNull(SessionCatalogJson.readRecord(plain).extras().issue());
        assertNull(
                SessionExtras.NONE
                        .withIssue(new SessionExtras.IssueLink(0, "x", "u"))
                        .issue(),
                "no number: none");
        SessionExtras kept = SessionExtras.NONE
                .withIssue(new SessionExtras.IssueLink(3, null, null))
                .withTitleSetByUser(true)
                .withTranscriptView(SessionExtras.SUMMARY)
                .withProposal(new SessionExtras.Proposal("p", "t", "b", true, 1))
                .withoutProposal("p");
        assertEquals(new SessionExtras.IssueLink(3, "", ""), kept.issue(), "every change keeps the issue");
    }

    @Test
    void extrasRoundTripThroughTheIndexAndNoneIsLeftOut() throws Exception {
        SessionExtras extras = SessionExtras.NONE
                .withTitleSetByUser(true)
                .withTranscriptView(SessionExtras.SUMMARY)
                .withProposal(proposal("p-1", 5))
                .withProposal(new SessionExtras.Proposal("p-2", "Here", "In this folder", false, 6));
        SessionRecord r = chat().withExtras(extras);
        JsonNode json = MAPPER.readTree(MAPPER.writeValueAsString(SessionCatalogJson.writeRecord(r)));
        assertTrue(json.path("titleSetByUser").asBoolean());
        assertEquals("summary", json.path("transcriptView").asText());
        assertEquals(2, json.path("proposals").size());
        SessionRecord back = SessionCatalogJson.readRecord(json);
        assertNotNull(back);
        assertEquals(extras, back.extras());
        assertEquals(r, back);
        assertTrue(back.titleSetByUser());

        JsonNode plain = MAPPER.readTree(MAPPER.writeValueAsString(SessionCatalogJson.writeRecord(chat())));
        assertFalse(plain.has("titleSetByUser"));
        assertFalse(plain.has("transcriptView"));
        assertFalse(plain.has("proposals"), "an older reader sees the index it knows");
        assertEquals(SessionExtras.NONE, SessionCatalogJson.readRecord(plain).extras());
    }

    @Test
    void anUnknownViewReadsAsNormalAndEveryWithKeepsTheExtras() {
        assertEquals(SessionExtras.NORMAL, SessionExtras.view("sideways"));
        assertEquals(SessionExtras.NORMAL, SessionExtras.view(null));
        assertEquals(SessionExtras.EVERY_STEP, SessionExtras.view("everyStep"));
        SessionExtras extras = SessionExtras.NONE.withTitleSetByUser(true).withProposal(proposal("p-1", 1));
        SessionRecord r = chat().withExtras(extras);
        assertEquals(
                extras,
                r.withTitle("t")
                        .withPinned(true)
                        .withStatus(SessionRecord.Status.DONE)
                        .extras());
        assertTrue(SessionExtras.NONE.isEmpty());
        assertFalse(extras.isEmpty());
    }

    @Test
    void proposalsExpireAfterSevenDaysAndGoById() {
        long now = 100 * DAY;
        SessionExtras extras = SessionExtras.NONE
                .withProposal(proposal("old", now - 8 * DAY))
                .withProposal(proposal("new", now - DAY));
        assertEquals(7, SessionExtras.PROPOSAL_DAYS);
        assertEquals(3, SessionExtras.MAX_PROPOSALS);
        assertEquals(
                List.of("new"),
                extras.withoutExpired(now).proposals().stream()
                        .map(SessionExtras.Proposal::id)
                        .toList());
        assertSame(SessionExtras.NONE, SessionExtras.NONE.withoutExpired(now), "nothing to drop: no copy");
        SessionExtras fresh = extras.withoutExpired(now);
        assertSame(fresh, fresh.withoutExpired(now));
        assertNull(extras.withoutProposal("old").proposal("old"));
        assertNotNull(extras.proposal("new"));
        assertTrue(proposal("x", now - SessionExtras.PROPOSAL_MILLIS).expired(now));
        assertFalse(proposal("x", now - SessionExtras.PROPOSAL_MILLIS + 1).expired(now));
    }

    @Test
    void chaptersAndProposalsAreLoggedRedactedAndReadBack() {
        TranscriptEvent.Chapter chapter = new TranscriptEvent.Chapter("Tests", 1_797_000_000_000L);
        assertEquals(chapter, TranscriptLog.parse(TranscriptLog.line(chapter, s -> s)));
        TranscriptEvent.Proposal p =
                new TranscriptEvent.Proposal("p-1", "Docs", "Use key sk-SECRET", false, 1_797_000_000_000L);
        String line = TranscriptLog.line(p, s -> s.replace("sk-SECRET", "[redacted]"));
        assertNotNull(line);
        assertFalse(line.contains("sk-SECRET"), "the brief is redacted as the log is written");
        assertEquals(
                new TranscriptEvent.Proposal("p-1", "Docs", "Use key [redacted]", false, 1_797_000_000_000L),
                TranscriptLog.parse(line));
        assertNull(TranscriptLog.parse("{\"v\":1,\"type\":\"proposal\",\"text\":\"no id\"}"), "no id: no proposal");
    }

    @Test
    void theMarkdownExportHasPromptsRepliesFoldedToolsOneLineAnswersAndChapters() {
        AcpJson.ToolCall first = new AcpJson.ToolCall(
                "t1",
                "Run tests",
                "execute",
                "in_progress",
                List.of(new AcpJson.Location("src/A.java", 12)),
                "",
                "mvn test",
                List.of(),
                null);
        AcpJson.ToolCall last = new AcpJson.ToolCall(
                "t1", null, null, "completed", List.of(), "BUILD ```SUCCESS```", null, List.of(), null);
        List<Object> shown = List.of(
                TranscriptEvent.UserPrompt.sentAt("Fix <the> test", null, true, 0),
                new TranscriptEvent.Chapter("Testing", 0),
                new TranscriptEvent.ToolCall(first),
                new TranscriptEvent.AgentText("Done.\nAll green.", 0),
                new TranscriptEvent.ToolCall(last),
                new TranscriptLog.Note("permission", "Run\nmvn test?"),
                new TranscriptLog.Note("planAnswered", "ACCEPT_EDITS", 1, List.of()),
                new TranscriptLog.Note(
                        "files", "A.java", 0, List.of(new TranscriptEvent.FileChange(Path.of("A.java"), false, 3, 1))),
                new TranscriptEvent.Proposal("p-1", "Docs", "Write them", true, 0),
                new TranscriptEvent.Line("Renamed to “Parser”"));
        String md = TranscriptMarkdown.of("Fix the parser", shown, 0, java.time.ZoneOffset.UTC);
        assertTrue(md.startsWith("# Fix the parser\n\n_Exported from Editora on 1970-01-01 00:00."), md);
        assertTrue(md.contains("### You\n\nFix <the> test\n"), md);
        assertTrue(md.contains("\n## Testing\n"), md);
        assertTrue(md.contains("### Agent\n\nDone.\nAll green.\n"), md);
        assertEquals(1, md.split("<details><summary>⚙ Run tests", -1).length - 1, "one block per call: " + md);
        assertTrue(md.contains("<details><summary>⚙ Run tests · completed</summary>"), "its last state: " + md);
        assertTrue(md.contains("```sh\nmvn test\n```"), md);
        assertTrue(md.contains("- `src/A.java:12`"), md);
        assertTrue(md.contains("````\nBUILD ```SUCCESS```\n````"), "a fence longer than any inside: " + md);
        assertTrue(md.indexOf("Run tests") < md.indexOf("Done."), "the call stays where it began: " + md);
        assertTrue(md.contains("\n- Asked for permission: Run mvn test?\n"), md);
        assertTrue(md.contains("\n- Plan answered: accept edits\n"), md);
        assertTrue(md.contains("\n- Files: `A.java` +3 −1\n"), md);
        assertTrue(md.contains("Proposed side session: **Docs**"), md);
        assertTrue(md.contains("\n- _Renamed to “Parser”_\n"), md);
        assertTrue(md.endsWith("\n") && !md.endsWith("\n\n"), md);
    }

    @Test
    void theExportsFileNameIsTheTitlesWords() {
        assertEquals("fix-the-parser.md", TranscriptMarkdown.fileName(" Fix the parser! "));
        assertEquals("session.md", TranscriptMarkdown.fileName("???"));
        assertEquals("session.md", TranscriptMarkdown.fileName(null));
        assertEquals("añadir-tests.md", TranscriptMarkdown.fileName("Añadir tests"));
        assertTrue(TranscriptMarkdown.fileName("x".repeat(200)).length() <= 63);
        assertEquals("&lt;b&gt; &amp;", TranscriptMarkdown.html("<b> &"));
    }
}
