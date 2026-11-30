package ci;

import static lib.Assert.assertContains;
import static lib.Assert.assertEquals;
import static lib.Assert.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import lib.Test;

class RiskPathsTest {

    private static final RiskPaths.Rules RULES = RiskPaths.parse(List.of(
            "# comment",
            "[saving]",
            "src/main/java/com/editora/io/**",
            "src/main/java/com/editora/ui/Save*.java",
            "",
            "[settings]",
            "src/main/java/com/editora/config/migration/**",
            "!src/main/java/com/editora/config/migration/ConfigSchema.java"));

    @Test
    void filesFallInTheirGroups() {
        var hits = RULES.match(List.of(
                "src/main/java/com/editora/io/AtomicFileWrite.java",
                "src/main/java/com/editora/io/deep/Nested.java",
                "src/main/java/com/editora/ui/SaveChain.java",
                "src/main/java/com/editora/ui/sub/SaveX.java",
                "src/main/java/com/editora/config/migration/Migration.java",
                "src/main/java/com/editora/vim/Vim.java"));
        assertEquals(Map.of(
                "saving", List.of(
                        "src/main/java/com/editora/io/AtomicFileWrite.java",
                        "src/main/java/com/editora/io/deep/Nested.java",
                        "src/main/java/com/editora/ui/SaveChain.java"),
                "settings", List.of("src/main/java/com/editora/config/migration/Migration.java")), hits);
    }

    @Test
    void anExcludeTakesAPathBackOut() {
        assertEquals(Map.of(), RULES.match(List.of("src/main/java/com/editora/config/migration/ConfigSchema.java")));
    }

    @Test
    void staleGlobsAreNamed() {
        var tracked = List.of("src/main/java/com/editora/io/A.java", "src/main/java/com/editora/ui/SaveChain.java");
        assertEquals(List.of(
                "src/main/java/com/editora/config/migration/**",
                "!src/main/java/com/editora/config/migration/ConfigSchema.java"), RULES.stale(tracked));
    }

    @Test
    void aGlobBeforeAnyGroupIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> RiskPaths.parse(List.of("src/**")));
    }

    @Test
    void theCheckFailsUntilReviewed() {
        var hits = RULES.match(List.of("src/main/java/com/editora/io/A.java"));
        var out = new ByteArrayOutputStream();
        assertEquals(1, RiskPaths.report(hits, false, new PrintStream(out, true, StandardCharsets.UTF_8)));
        assertContains(out.toString(StandardCharsets.UTF_8), "::error");
        assertContains(out.toString(StandardCharsets.UTF_8), "saving");
        assertEquals(0, RiskPaths.report(hits, true, sink()));
        assertEquals(0, RiskPaths.report(Map.of(), false, sink()));
    }

    @Test
    void aLargeProductionChangeWaitsForReviewWherever() {
        var changes = RiskPaths.numstat(List.of(
                "1500\t400\tsrc/main/java/com/editora/vim/Vim.java",
                "90\t20\tscripts/ci/X.java",
                "5000\t0\tsrc/test/java/com/editora/vim/VimTest.java",
                "800\t0\tdocs/vim.md",
                "-\t-\tsrc/main/resources/icon.png"));
        assertEquals(2010, RiskPaths.productionLines(changes));
        assertEquals(Map.of(RiskPaths.LARGE_GROUP, List.of("2010 production lines changed (limit 2000)")),
                RiskPaths.findings(RULES, changes));
    }

    @Test
    void aSmallChangeOutsideTheGroupsIsNotHeld() {
        var changes = RiskPaths.numstat(List.of("1999\t1\tsrc/main/java/com/editora/vim/Vim.java"));
        assertEquals(Map.of(), RiskPaths.findings(RULES, changes));
    }

    /** The real file: every glob still matches a tracked file, so a rename cannot drop a path from review. */
    @Test
    void everyGlobInTheRepositoryMatchesATrackedFile() {
        assertEquals(List.of(), RiskPaths.load().stale(RiskPaths.trackedFiles()));
    }

    private static PrintStream sink() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }
}
