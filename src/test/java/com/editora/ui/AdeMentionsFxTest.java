package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.perf.OffFx;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE composer's {@code @} source (ADE review 2026-12-10, U4): a chat folder's Git changes, files and symbols,
 * walked once and walked again when stale. Off-FX work runs in place, on the FX thread, so each search answers at once.
 */
@Tag("fx")
class AdeMentionsFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void inPlace() {
        OffFx.runnerForTest((name, task) -> task.run());
    }

    @AfterEach
    void restore() {
        OffFx.runnerForTest(null);
    }

    private static List<String> labels(List<AgentMention> rows) {
        return rows.stream().map(AgentMention::label).toList();
    }

    /** What {@code query} finds in {@code folder}: the last answer {@code mentions} gives. */
    private static List<AgentMention> search(AdeMentions mentions, Path folder, String query) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<List<AgentMention>> heard = new ArrayList<>();
            mentions.search(folder, query, heard::add);
            return heard.getLast();
        });
    }

    @Test
    void theFoldersFilesAndSymbolsAreOfferedAfterTheGitChanges() throws Exception {
        Files.createDirectories(dir.resolve(".git"));
        Files.createDirectories(dir.resolve("src"));
        Files.writeString(dir.resolve("src/Foo.java"), "class Foo {\n    void bar() {\n    }\n}\n");
        AdeMentions mentions = new AdeMentions();
        assertEquals(
                tr("agent.mention.gitChanges"),
                search(mentions, dir, "").getFirst().label(),
                "Git changes first");
        List<String> found = labels(search(mentions, dir, "Foo"));
        assertTrue(found.contains("Foo.java"), found.toString());
        assertTrue(found.contains("Foo"), "the class, a symbol: " + found);
        List<String> bar = labels(search(mentions, dir, "bar"));
        assertTrue(bar.contains("Foo.bar"), bar.toString());
    }

    @Test
    void aFolderWithNoGitOffersNoGitChangesAndNoFolderOffersNothing() throws Exception {
        Files.writeString(dir.resolve("a.txt"), "x");
        assertTrue(search(new AdeMentions(), dir, "git").isEmpty());
        assertTrue(search(new AdeMentions(), null, "").isEmpty());
    }

    /**
     * UI/UX review 2026-12-11, C18. Before: the first @ in a folder not yet read showed only Git changes until the walk
     * landed, and a session with no folder showed nothing, saying nothing. A row says the folder's files are being
     * found while its first walk runs, and a session with no folder is told to attach files instead.
     */
    @Test
    void theListSaysWhileTheFolderIsFirstReadAndWhenThereIsNone() throws Exception {
        List<Runnable> held = new ArrayList<>();
        OffFx.runnerForTest((name, task) -> {
            if (AdeMentions.WALK_SITE.equals(name)) {
                held.add(task); // the walk lands when the test says
            } else {
                task.run();
            }
        });
        Files.writeString(dir.resolve("One.txt"), "1");
        AdeMentions mentions = new AdeMentions();
        assertEquals(tr("ade.mention.noFolder"), FxTestSupport.callOnFx(() -> mentions.note(null)));
        FxTestSupport.runOnFx(() -> mentions.search(dir, "", rows -> {}));
        assertEquals(
                tr("ade.mention.finding", dir.getFileName().toString()),
                FxTestSupport.callOnFx(() -> mentions.note(dir)),
                "the first walk runs");
        FxTestSupport.runOnFx(() -> held.forEach(Runnable::run));
        FxTestSupport.drainFx(); // the walk's answer
        assertNull(FxTestSupport.callOnFx(() -> mentions.note(dir)), "walked: nothing to say");
        FxTestSupport.runOnFx(mentions::clear);
    }

    /** A walk answers for a while; then the next @ walks the folder again, so a new file is found. */
    @Test
    void aStaleWalkIsWalkedAgain() throws Exception {
        AtomicLong now = new AtomicLong(1_000);
        AdeMentions mentions = new AdeMentions(now::get);
        Files.writeString(dir.resolve("One.txt"), "1");
        assertTrue(search(mentions, dir, "Two").isEmpty());
        Files.writeString(dir.resolve("Two.txt"), "2");
        assertTrue(search(mentions, dir, "Two").isEmpty(), "fresh: the walk that did not see it answers");
        now.addAndGet(AdeMentions.FRESH_MILLIS + 1);
        assertTrue(
                search(mentions, dir, "Two").isEmpty(), "stale: the old walk answers while the folder is walked again");
        assertTrue(labels(search(mentions, dir, "Two")).contains("Two.txt"), "walked again");
        FxTestSupport.runOnFx(mentions::clear);
    }
}
