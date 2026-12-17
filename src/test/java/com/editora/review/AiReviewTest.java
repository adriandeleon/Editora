package com.editora.review;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewThread;
import com.editora.git.GitChanges;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link AiReview}: the reviewer's prompt, the findings block of its answer, and where each finding lands. */
class AiReviewTest {

    private static final String PATCH = """
            diff --git a/src/A.java b/src/A.java
            --- a/src/A.java
            +++ b/src/A.java
            @@ -1,3 +1,4 @@
             class A {
            -  int x;
            +  int x = 1;
            +  int y;
             }
            """;

    private static GitChanges.Result changes() {
        return new GitChanges.Result(GitChanges.parse(PATCH), false, "");
    }

    private final ReviewThreads ops = new ReviewThreads(new AtomicLong(1)::incrementAndGet);

    private static AiReview.Finding finding(String path, int line, String body) {
        return new AiReview.Finding(path, line, line, ReviewThread.Severity.IMPORTANT, "correctness", body, null);
    }

    private List<ReviewThread> agentThread(String path, String text, int line, ReviewThread.State state) {
        List<ReviewThread> one = ops.start(
                List.of(),
                new ReviewThreads.Start(
                        path,
                        ReviewThread.Side.NEW,
                        null,
                        ReviewAnchors.capture(text, line - 1, line - 1),
                        ReviewThread.Severity.MINOR,
                        "style"),
                ReviewAuthor.agent("Claude Code"),
                "Name y better.",
                null);
        String id = one.get(0).id();
        return switch (state) {
            case OPEN -> one;
            case RESOLVED -> ops.resolve(one, id, null);
            case DISMISSED -> ops.dismiss(one, id, "it is fine");
        };
    }

    // --- the prompt ------------------------------------------------------------------------------------------

    @Test
    void thePromptSaysItIsReadOnlyNamesTheScopeAndShowsTheDiffWithLineNumbers() {
        String p = AiReview.prompt("branch feat/x against main", "/work/tree", changes(), List.of(), "");
        assertTrue(p.contains("read-only review: do not change, create or delete any file"), p);
        assertTrue(p.contains("What is reviewed: branch feat/x against main."), p);
        assertTrue(p.contains("Paths are relative to /work/tree."), p);
        assertTrue(p.contains("### src/A.java (modified)"), p);
        assertTrue(p.contains("    2 +   int x = 1;"), p);
        assertTrue(p.contains("    3 +   int y;"), p);
        assertTrue(p.contains("      -   int x;"), p);
        assertTrue(p.contains("    1   class A {"), p);
        assertTrue(p.contains("```" + AiReview.FENCE + "\n["), p);
        assertTrue(p.contains("The changes (1 file):"), p);
        assertFalse(p.contains("already raised"), "no known findings, no list");
    }

    @Test
    void thePromptListsTheAgentsOpenAndDismissedFindingsInTheFolderNotToRaiseAgain() {
        String text = "class A {\n  int x = 1;\n  int y;\n}\n";
        List<ReviewThread> known = new ArrayList<>();
        known.addAll(agentThread("app/src/A.java", text, 3, ReviewThread.State.OPEN));
        known.addAll(agentThread("app/src/B.java", text, 2, ReviewThread.State.DISMISSED));
        known.addAll(agentThread("app/src/C.java", text, 2, ReviewThread.State.RESOLVED));
        known.addAll(agentThread("other/D.java", text, 2, ReviewThread.State.OPEN)); // outside the folder
        known.addAll(ops.start(
                List.of(),
                ReviewThreads.Start.onFile("app/src/E.java", ReviewAnchors.capture(text, 0, 0)),
                ReviewAuthor.user(),
                "Mine",
                null)); // a person's comment, not a finding
        String p = AiReview.prompt("the uncommitted changes", "/repo/app", changes(), known, "app");
        assertTrue(
                p.contains("already raised and still open: do not raise them again.\n- src/A.java:3 (minor) Name y"),
                p);
        assertTrue(
                p.contains("The user dismissed these findings: do not raise them again.\n- src/B.java:2 (minor) Name y"
                        + " better. Dismissed: it is fine"),
                p);
        assertFalse(p.contains("C.java"), "a resolved finding is not listed");
        assertFalse(p.contains("D.java"), "outside the folder");
        assertFalse(p.contains("E.java"), "a person's comment");
    }

    @Test
    void aDiffTooLongNamesTheFilesLeftOutAndABinaryFileHasNoLines() {
        StringBuilder big = new StringBuilder("diff --git a/big.txt b/big.txt\n--- a/big.txt\n+++ b/big.txt\n");
        big.append("@@ -0,0 +1,4000 @@\n");
        for (int i = 0; i < 4000; i++) {
            big.append('+').append("x".repeat(60)).append('\n');
        }
        List<GitChanges.FileDiff> files = new ArrayList<>(GitChanges.parse(big.toString()));
        files.add(new GitChanges.FileDiff("img.png", 'M', List.of(), List.of(), 0, 0, true, false));
        files.addAll(GitChanges.parse(PATCH));
        String p = AiReview.diff(new GitChanges.Result(files, true, ""));
        assertTrue(p.length() < AiReview.MAX_DIFF_CHARS + 2_000, "capped: " + p.length());
        assertTrue(p.contains("These changed files are not shown: read them.\n- big.txt\n"), p);
        assertTrue(p.contains("### img.png (binary)\n"), p);
        assertTrue(p.contains("### src/A.java (modified)"), "a file after the one left out still fits");
        assertTrue(p.contains("Git listed more changed files than are shown here."), p);
    }

    // --- parsing ---------------------------------------------------------------------------------------------

    @Test
    void theLastFindingsBlockIsReadAndEachFindingKeepsItsFields() {
        String reply = """
                I read the prompt's example:
                ```editora-review
                [{"path": "src/Example.java", "line": 42, "body": "the example"}]
                ```
                Here are mine.

                ```editora-review
                [{"path": "./src/A.java", "line": 2, "end_line": 3, "severity": "blocker", "category": "concurrency",
                  "body": "  x races with y.  ", "suggestion": "  int x = 2;\\n  int y = 0;\\n"},
                 {"file": "src\\\\B.java", "start_line": "7", "message": "Leak", "severity": "high"},
                 {"path": "C.java", "line": 1, "body": "Rename", "severity": "whatever"}]
                ```
                """;
        AiReview.Parsed parsed = AiReview.parse(reply);
        assertTrue(parsed.found());
        assertEquals(0, parsed.skipped());
        assertEquals(3, parsed.findings().size());
        AiReview.Finding a = parsed.findings().get(0);
        assertEquals("./src/A.java", a.path());
        assertEquals(2, a.startLine());
        assertEquals(3, a.endLine());
        assertEquals(ReviewThread.Severity.BLOCKER, a.severity());
        assertEquals("concurrency", a.category());
        assertEquals("x races with y.", a.body());
        assertEquals("  int x = 2;\n  int y = 0;", a.suggestion());
        AiReview.Finding b = parsed.findings().get(1);
        assertEquals("src/B.java", b.path());
        assertEquals(7, b.startLine());
        assertEquals(7, b.endLine(), "no end line: the start line alone");
        assertEquals(ReviewThread.Severity.IMPORTANT, b.severity());
        assertNull(b.category());
        assertNull(b.suggestion());
        assertEquals(ReviewThread.Severity.MINOR, parsed.findings().get(2).severity(), "unknown is minor");
    }

    @Test
    void anObjectWithFindingsAJsonBlockAndAnEmptyArrayAreReadToo() {
        AiReview.Parsed object = AiReview.parse(
                "```editora-review\n{\"findings\": [{\"path\": \"a\", \"line\": 1, \"body\": \"b\"}]}\n```");
        assertEquals(1, object.findings().size());
        AiReview.Parsed json = AiReview.parse("```json\n[{\"path\": \"a\", \"line\": 1, \"body\": \"b\"}]\n```");
        assertEquals(1, json.findings().size(), "no findings block: the last json block");
        AiReview.Parsed none = AiReview.parse("Nothing to raise.\n\n```editora-review\n[]\n```");
        assertTrue(none.found(), "an empty block is a clean review");
        assertTrue(none.findings().isEmpty());
        AiReview.Parsed longer =
                AiReview.parse("````editora-review\n[{\"path\": \"a\", \"line\": 1, \"body\": \"x ``` y\"}]\n````");
        assertEquals("x ``` y", longer.findings().get(0).body(), "a longer fence holds a shorter one");
    }

    @Test
    void anAnswerWithoutABlockOrWithBrokenJsonIsNotAReview() {
        assertFalse(AiReview.parse("Looks good to me!").found());
        assertFalse(AiReview.parse("```editora-review\n[{\"path\": \n```").found());
        assertFalse(AiReview.parse("```editora-review\n\"just text\"\n```").found());
    }

    @Test
    void entriesWithoutAPathALineOrABodyAreSkippedAndAtMostTheCapIsKept() {
        StringBuilder many = new StringBuilder("```editora-review\n[");
        many.append("{\"line\": 1, \"body\": \"no path\"},");
        many.append("{\"path\": \"a\", \"body\": \"no line\"},");
        many.append("{\"path\": \"a\", \"line\": 0, \"body\": \"line 0\"},");
        many.append("{\"path\": \"a\", \"line\": 1, \"body\": \"  \"},");
        many.append("42,");
        for (int i = 0; i < AiReview.MAX_FINDINGS + 5; i++) {
            many.append("{\"path\": \"a\", \"line\": ").append(i + 1).append(", \"body\": \"f\"},");
        }
        many.setLength(many.length() - 1);
        many.append("]\n```");
        AiReview.Parsed parsed = AiReview.parse(many.toString());
        assertEquals(5, parsed.skipped());
        assertEquals(AiReview.MAX_FINDINGS, parsed.findings().size());
    }

    @Test
    void severityWordsMapToTheFourSeverities() {
        assertEquals(ReviewThread.Severity.BLOCKER, AiReview.severity("Critical"));
        assertEquals(ReviewThread.Severity.IMPORTANT, AiReview.severity("major"));
        assertEquals(ReviewThread.Severity.MINOR, AiReview.severity("medium"));
        assertEquals(ReviewThread.Severity.NIT, AiReview.severity(" nitpick "));
        assertEquals(ReviewThread.Severity.MINOR, AiReview.severity(null));
    }

    // --- placing ---------------------------------------------------------------------------------------------

    @Test
    void aPathIsMadeRelativeToTheFolderAndOneLeavingItIsRefused() {
        assertEquals("src/A.java", AiReview.relative("./src/A.java", "/work/tree"));
        assertEquals("src/A.java", AiReview.relative("/work/tree/src/A.java", "/work/tree"));
        assertEquals("src/A.java", AiReview.relative("src\\A.java", "/work/tree"));
        assertNull(AiReview.relative("/etc/passwd", "/work/tree"));
        assertNull(AiReview.relative("C:/x/y.java", "/work/tree"));
        assertNull(AiReview.relative("../outside.java", "/work/tree"));
        assertNull(AiReview.relative("src/../../outside.java", "/work/tree"));
        assertNull(AiReview.relative("./", "/work/tree"));
    }

    @Test
    void findingsAreAnchoredOnTheirLinesUnderTheRepositoryPathClampedToTheFile() {
        String text = "class A {\n  int x = 1;\n  int y;\n}\n";
        AiReview.Plan plan = AiReview.place(
                List.of(
                        new AiReview.Finding("src/A.java", 2, 3, ReviewThread.Severity.BLOCKER, null, "two lines", "x"),
                        finding("src/A.java", 99, "past the end")),
                Map.of("src/A.java", text),
                "app",
                List.of());
        assertEquals(2, plan.add().size());
        AiReview.Placed first = plan.add().get(0);
        assertEquals("app/src/A.java", first.repoPath());
        assertEquals(1, first.anchor().line());
        assertEquals(2, first.anchor().endLine());
        assertEquals("  int x = 1;\n  int y;", first.anchor().selectedText());
        assertEquals("", plan.add().get(1).anchor().selectedText(), "clamped to the last line, which is empty");
        assertEquals(0, plan.duplicates());
        assertEquals(0, plan.unplaced());
    }

    @Test
    void aFindingRepeatingAnOpenOrDismissedFindingOrOneBeforeItIsLeftOutAResolvedOneIsNot() {
        String text = "class A {\n  int x = 1;\n  int y;\n}\n";
        List<ReviewThread> existing = new ArrayList<>();
        existing.addAll(agentThread("src/A.java", text, 2, ReviewThread.State.OPEN));
        existing.addAll(agentThread("src/A.java", text, 3, ReviewThread.State.DISMISSED));
        existing.addAll(agentThread("src/A.java", text, 1, ReviewThread.State.RESOLVED));
        existing.addAll(ops.start(
                List.of(),
                ReviewThreads.Start.onFile("src/A.java", ReviewAnchors.capture(text, 3, 3)),
                ReviewAuthor.user(),
                "my own comment",
                null));
        AiReview.Plan plan = AiReview.place(
                List.of(
                        finding("src/A.java", 2, "again, open"),
                        finding("src/A.java", 3, "again, dismissed"),
                        finding("src/A.java", 1, "again, resolved"),
                        finding("src/A.java", 4, "beside a person's comment"),
                        finding("src/A.java", 4, "twice in one answer"),
                        finding("src/Gone.java", 1, "no such file")),
                Map.of("src/A.java", text),
                "",
                existing);
        assertEquals(
                List.of("again, resolved", "beside a person's comment"),
                plan.add().stream().map(p -> p.finding().body()).toList());
        assertEquals(3, plan.duplicates());
        assertEquals(1, plan.unplaced());
    }

    @Test
    void eachFileStatusHasItsWordAndANoteOrACutDiffIsSaid() {
        List<GitChanges.Line> lines = List.of(
                new GitChanges.Line(GitChanges.Kind.HUNK, 0, 1, "@@ -0,0 +1 @@"),
                new GitChanges.Line(GitChanges.Kind.ADDED, 0, 1, "only"),
                new GitChanges.Line(GitChanges.Kind.NOTE, 0, 0, "No newline at end of file"));
        List<GitChanges.FileDiff> files = List.of(
                new GitChanges.FileDiff("a.txt", 'A', lines, List.of(0), 1, 0, false, false),
                new GitChanges.FileDiff("d.txt", 'D', List.of(), List.of(), 0, 1, false, false),
                new GitChanges.FileDiff("u.txt", 'U', List.of(), List.of(), 1, 0, false, false),
                new GitChanges.FileDiff("r.txt", 'R', List.of(), List.of(), 0, 0, false, false),
                new GitChanges.FileDiff("cut.txt", 'M', lines, List.of(0), 1, 0, false, true));
        String p = AiReview.diff(new GitChanges.Result(files, false, ""));
        assertTrue(p.contains("The changes (5 files):"), p);
        assertTrue(p.contains("### a.txt (added)"), p);
        assertTrue(p.contains("### d.txt (deleted)"), p);
        assertTrue(p.contains("### u.txt (new, untracked)"), p);
        assertTrue(p.contains("### r.txt (renamed)"), p);
        assertTrue(p.contains("### cut.txt (modified)"), p);
        assertTrue(p.contains("    1 + only\n\\ No newline at end of file\n"), p);
        assertTrue(p.contains("(the rest of this file's diff is left out: read the file)"), p);
        assertEquals(1, p.split("the rest of this file's diff", -1).length - 1, "only the cut file says so");
        assertFalse(p.contains("Git listed more changed files"), p);
    }

    @Test
    void aKnownFindingsBodyIsFlattenedAndCutAndADismissalWithoutANoteSaysNothingMore() {
        String text = "class A {\n  int x = 1;\n  int y;\n}\n";
        List<ReviewThread> one = ops.start(
                List.of(),
                new ReviewThreads.Start(
                        "src/A.java",
                        ReviewThread.Side.NEW,
                        null,
                        ReviewAnchors.capture(text, 1, 1),
                        ReviewThread.Severity.BLOCKER,
                        "correctness"),
                ReviewAuthor.agent("Claude Code"),
                "Line one\n\n   line two " + "z".repeat(AiReview.KNOWN_BODY_CHARS),
                null);
        List<ReviewThread> blank = ops.dismiss(one, one.get(0).id(), "  ");
        String p = AiReview.prompt("the branch", "/w", changes(), blank, "");
        int at = p.indexOf("- src/A.java:2 (blocker) Line one line two zz");
        assertTrue(at >= 0, p);
        String listed = p.substring(at, p.indexOf('\n', at));
        assertTrue(listed.endsWith("…"), "cut with an ellipsis: " + listed);
        assertFalse(listed.contains("Dismissed:"), "a blank note adds nothing: " + listed);
    }

    @Test
    void lenientFieldsAreReadAndUnusableOnesSkipTheEntry() {
        String reply = """
                ```editora-review
                [{"path": "a", "line": 3, "end_line": 1, "body": 42, "category": "  ", "suggestion": ""},
                 {"path": "b", "startLine": 2, "endLine": "4", "description": "d", "type": "perf",
                  "replacement": "one\\r\\ntwo\\r\\n", "priority": "trivial"},
                 {"filename": "c", "start": "5", "comment": "c", "kind": "%s", "level": "blocking"},
                 {"path": "d", "line": "seven", "body": "words are no line"},
                 {"path": {"nested": true}, "line": 1, "body": "an object is no path"},
                 {"path": "e", "line": 1, "body": null},
                 {"path": "f", "line": 1, "message": "  ", "body": "body is read before message"}]
                ```
                """.formatted("k".repeat(60));
        AiReview.Parsed parsed = AiReview.parse(reply);
        assertTrue(parsed.found());
        assertEquals(3, parsed.skipped());
        assertEquals(4, parsed.findings().size());
        assertEquals("body is read before message", parsed.findings().get(3).body());
        AiReview.Finding a = parsed.findings().get(0);
        assertEquals("42", a.body(), "a number is read as text");
        assertEquals(3, a.endLine(), "an end before the start is the start");
        assertNull(a.category(), "a blank category is unsaid");
        assertNull(a.suggestion(), "an empty suggestion is none");
        AiReview.Finding b = parsed.findings().get(1);
        assertEquals(2, b.startLine());
        assertEquals(4, b.endLine());
        assertEquals("perf", b.category());
        assertEquals("one\ntwo", b.suggestion(), "CRLF made LF and the final newline dropped");
        assertEquals(ReviewThread.Severity.NIT, b.severity());
        AiReview.Finding c = parsed.findings().get(2);
        assertEquals("c", c.path());
        assertEquals(5, c.startLine());
        assertEquals(ReviewThread.Severity.BLOCKER, c.severity());
        assertEquals(40, c.category().length(), "a long category is cut");
        assertTrue(c.category().endsWith("…"));
    }

    @Test
    void anEmptyBlockIsACleanReviewAndAnObjectWithoutFindingsOrAScalarIsNot() {
        AiReview.Parsed empty = AiReview.parse("All good.\n```editora-review\n```");
        assertTrue(empty.found());
        assertTrue(empty.findings().isEmpty());
        assertFalse(
                AiReview.parse("```editora-review\n{\"summary\": \"ok\"}\n```").found());
        assertFalse(AiReview.parse("```editora-review\n{\"findings\": 3}\n```").found());
        assertFalse(AiReview.parse("```editora-review\nnull\n```").found());
    }

    @Test
    void aFolderWithATrailingSlashAndARepoPathOutsideThePrefix() {
        assertEquals("src/A.java", AiReview.relative("/work/tree/src/A.java", "/work/tree/"));
        assertEquals("src/A.java", AiReview.relative("././src/A.java", "C:\\work"));
        assertEquals("src/A.java", AiReview.folderPath("src/A.java", ""));
        assertEquals("src/A.java", AiReview.folderPath("app/src/A.java", "app"));
        assertNull(AiReview.folderPath("application/A.java", "app"), "a prefix of the name is not the folder");
    }
}
