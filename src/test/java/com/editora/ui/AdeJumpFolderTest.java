package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.agent.AcpJson;
import com.editora.search.FileResult;
import com.editora.search.FuzzyMatch;
import com.editora.search.LineMatch;
import com.editora.search.SearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shown session's folder in the ADE's Jump To… (T5 of docs/ade-ide-tools.md), without a window: which files match a
 * query and in what order, what the walk leaves out and when it stops, how a line of code is cut and marked, and what a
 * mentioned line sends.
 */
class AdeJumpFolderTest {

    @TempDir
    Path dir;

    @Test
    void aFileMatchesByItsNameOrByItsPathAsTypedButNotByItsFoldersAlone() {
        assertNotEquals(FuzzyMatch.NO_SCORE, AdeJumpFolder.fileScore("src/ui/AdeJump.java", "adejump"));
        assertNotEquals(FuzzyMatch.NO_SCORE, AdeJumpFolder.fileScore("src/ui/AdeJump.java", "ajump"), "fuzzy name");
        assertNotEquals(FuzzyMatch.NO_SCORE, AdeJumpFolder.fileScore("src/ui/AdeJump.java", "ui/ade"), "path as typed");
        assertEquals(
                FuzzyMatch.NO_SCORE,
                AdeJumpFolder.fileScore("src/ui/Other.java", "sui"),
                "the letters only spread over the folders: left out, so a short query cannot fill the cap");
        assertEquals(FuzzyMatch.NO_SCORE, AdeJumpFolder.fileScore("src/ui/Other.java", "walrus"));
    }

    @Test
    void theBestComeFirstThenTheShorterPathsAndTheListIsCut() {
        List<AdeJumpFolder.FileHit> hits = List.of(
                new AdeJumpFolder.FileHit(dir.resolve("b"), "deep/down/Shelf.java", 10),
                new AdeJumpFolder.FileHit(dir.resolve("a"), "Shelf.java", 10),
                new AdeJumpFolder.FileHit(dir.resolve("c"), "ShelfTest.java", 20),
                new AdeJumpFolder.FileHit(dir.resolve("d"), "x/Shelfish.md", 1));
        List<AdeJumpFolder.FileHit> best = AdeJumpFolder.best(hits, 3);
        assertEquals(
                List.of("ShelfTest.java", "Shelf.java", "deep/down/Shelf.java"),
                best.stream().map(AdeJumpFolder.FileHit::rel).toList());
        assertEquals("Shelf.java", best.get(2).name());
        assertEquals("deep/down", best.get(2).folder());
        assertEquals("", best.get(1).folder(), "a file at the top of the folder has no folder to say");
    }

    @Test
    void theWalkLeavesOutIgnoredFoldersAndRanksTheNamesFirst() throws Exception {
        write("src/Shelf.java", "class Shelf {}");
        write("src/shelf/Other.java", "class Other {}");
        write("build/Shelf.java", "class Shelf {}");
        write(".hidden/Shelf.java", "class Shelf {}");
        write(".gitignore", "build/\n");
        List<AdeJumpFolder.FileHit> found = AdeJumpFolder.files(dir, "shelf", () -> false);
        assertEquals(
                List.of("src/Shelf.java", "src/shelf/Other.java"),
                found.stream().map(AdeJumpFolder.FileHit::rel).toList(),
                "the name match leads; build/ (gitignored) and the dot-folder are left out");
        assertTrue(AdeJumpFolder.files(dir, "  ", () -> false).isEmpty(), "no query, no walk");
    }

    @Test
    void theExactNameLeadsAmongMoreMatchesThanTheFilesPaneTakes() throws Exception {
        // 1,500 files whose names hold the query: past the Files pane's 500, inside Jump's 2,000, so wherever the
        // walk meets the exact name it is taken, and it leads.
        for (int i = 0; i < 1500; i++) {
            write("many/d" + (i % 30) + "/shelfish" + i + ".txt", "");
        }
        write("deep/in/here/shelf.txt", "");
        List<AdeJumpFolder.FileHit> found = AdeJumpFolder.files(dir, "shelf", () -> false);
        assertEquals(AdeJumpFolder.MAX_FILES, found.size());
        assertEquals("deep/in/here/shelf.txt", found.getFirst().rel());
        assertTrue(AdeJumpFolder.MAX_WALKED >= 2000);
    }

    @Test
    void anInterruptedWalkStopsAndListsNothing() throws Exception {
        for (int i = 0; i < 20; i++) {
            write("src/f" + i + "/Shelf" + i + ".java", "x");
        }
        AtomicInteger asked = new AtomicInteger();
        // Cancelled once the walk has looked twice: the next character was typed while it ran.
        List<AdeJumpFolder.FileHit> found = AdeJumpFolder.files(dir, "shelf", () -> asked.incrementAndGet() > 2);
        assertTrue(found.isEmpty(), "a stale walk hands nothing back: " + found);
        assertTrue(asked.get() < 40, "it stopped instead of walking the rest: asked " + asked.get() + " times");
    }

    @Test
    void aLineOfCodeIsShownOnOneLineWithTheWordsMarked() {
        String text = "\t\tint walrusCount = shelf.count();";
        LineMatch m = new LineMatch(12, text.indexOf("walrus") + 1, 6, text);
        AdeJumpFolder.CodeHit hit = AdeJumpFolder.hit(dir.resolve("src/Shelf.java"), "src/Shelf.java", m);
        assertEquals("int walrusCount = shelf.count();", hit.snippet(), "the indent is dropped");
        assertEquals("walrus", hit.snippet().substring(hit.markFrom(), hit.markTo()));
        assertEquals(12, hit.line());
        assertEquals(text.indexOf("walrus") + 1, hit.column(), "the column is the file's, for the viewer's mark");
        assertEquals("Shelf.java:12", hit.title());
        assertEquals("src", hit.folder());

        String longLine = "x".repeat(200) + "walrus" + "y".repeat(200);
        AdeJumpFolder.CodeHit cut = AdeJumpFolder.hit(dir, "Long.txt", new LineMatch(1, 201, 6, longLine));
        assertTrue(cut.snippet().startsWith("…") && cut.snippet().endsWith("…"), cut.snippet());
        assertEquals("walrus", cut.snippet().substring(cut.markFrom(), cut.markTo()));
        assertTrue(cut.snippet().length() < AdeJumpFolder.BEFORE + AdeJumpFolder.AFTER + 10);
    }

    @Test
    void theLinesFoundAreCutPerFileAndInAll() {
        List<FileResult> files = new ArrayList<>();
        for (int f = 0; f < 30; f++) {
            List<LineMatch> ms = new ArrayList<>();
            for (int l = 1; l <= 5; l++) {
                ms.add(new LineMatch(l, 1, 3, "abc"));
            }
            files.add(new FileResult(dir.resolve("f" + f + ".txt"), ms));
        }
        List<AdeJumpFolder.CodeHit> lines = AdeJumpFolder.lines(dir, new SearchService.Outcome(files, 150, 30, false));
        assertEquals(AdeJumpFolder.MAX_LINES, lines.size());
        assertEquals(
                AdeJumpFolder.PER_FILE,
                lines.stream().filter(h -> h.rel().equals("f0.txt")).count(),
                "at most three lines from one file");
        assertEquals("f0.txt", AdeJumpFolder.relative(dir, dir.resolve("f0.txt")));
        assertEquals(
                Path.of("/elsewhere/x.txt").toString(),
                AdeJumpFolder.relative(dir, Path.of("/elsewhere/x.txt")),
                "a file outside the folder keeps its whole path");
    }

    @Test
    void aMentionedLineIsSentAsTheFileAtThatLine() {
        Path file = dir.resolve("src/Shelf.java");
        AgentMention line = new AgentMention(AgentMention.Kind.FILE, "Shelf.java:12", "src", file, 12, null);
        AgentMention whole = new AgentMention(AgentMention.Kind.FILE, "Shelf.java", "src", file, 0, null);
        List<AcpJson.Attachment> sent =
                AgentCoordinator.readAttachments(List.of(line, whole), dir, false, why -> {}, null, null);
        assertEquals(file.toUri() + "#L12", sent.get(0).uri());
        assertEquals("src/Shelf.java:12", sent.get(0).name().replace('\\', '/'));
        assertEquals(file.toUri().toString(), sent.get(1).uri(), "a whole file is sent as before");
        assertFalse(sent.get(1).uri().contains("#L"));
    }

    @Test
    void theCodeIsSearchedWithRipgrepOnlyWhenTheSettingIsOnAndItLaunches() {
        List<String> rg = List.of("rg");
        assertTrue(AdeJump.useRipgrep(rg, cmd -> true));
        assertFalse(AdeJump.useRipgrep(rg, cmd -> false), "not found: the walker, as Find in Files");
        assertFalse(
                AdeJump.useRipgrep(List.of(), cmd -> {
                    throw new AssertionError("the setting off: nothing is launched to find out");
                }),
                "the setting off");
    }

    private void write(String rel, String text) throws Exception {
        Path p = dir.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }
}
