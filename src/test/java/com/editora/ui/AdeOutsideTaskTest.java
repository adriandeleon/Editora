package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.editora.agent.AcpJson;
import com.editora.git.GitChanges;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.ui.AdeOutsideTask.Reason.CONFIG;
import static com.editora.ui.AdeOutsideTask.Reason.FORMATTING;
import static com.editora.ui.AdeOutsideTask.Reason.GENERATED;
import static com.editora.ui.AdeOutsideTask.Reason.LOCKFILE;
import static com.editora.ui.AdeOutsideTask.Reason.NOT_IN_PLAN;
import static com.editora.ui.AdeOutsideTask.Reason.RISK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H8 of docs/ade-harness-wants.md, Outside the task: which files a worktree session changed look unrelated to its task.
 * Each reason (the risk list, CI/build/release config, lockfiles, generated files, formatting-only changes, files the
 * plan does not name), the risk list's globs and {@code !} lines as the {@code Risk review} check reads them, Editora's
 * own list, formatting-only diffs read from real Git, and the plan text a chat's transcript gives.
 */
class AdeOutsideTaskTest {

    @TempDir
    Path dir;

    /** A modified file whose one hunk swaps {@code removed} for {@code added}. */
    private static GitChanges.FileDiff modified(String path, List<String> removed, List<String> added) {
        List<GitChanges.Line> lines = new ArrayList<>();
        lines.add(new GitChanges.Line(
                GitChanges.Kind.HUNK, 1, 1, "@@ -1," + removed.size() + " +1," + added.size() + " @@"));
        for (int i = 0; i < removed.size(); i++) {
            lines.add(new GitChanges.Line(GitChanges.Kind.REMOVED, i + 1, 0, removed.get(i)));
        }
        for (int i = 0; i < added.size(); i++) {
            lines.add(new GitChanges.Line(GitChanges.Kind.ADDED, 0, i + 1, added.get(i)));
        }
        return new GitChanges.FileDiff(path, 'M', lines, List.of(0), added.size(), removed.size(), false, false);
    }

    /** A real change to {@code path}. */
    private static GitChanges.FileDiff changed(String path) {
        return modified(path, List.of("int a = 1;"), List.of("int a = 2;"));
    }

    private static GitChanges.Result reading(GitChanges.FileDiff... files) {
        return new GitChanges.Result(List.of(files), false, "");
    }

    private static Map<String, List<AdeOutsideTask.Reason>> reasons(List<AdeOutsideTask.Item> items) {
        return items.stream()
                .collect(Collectors.toMap(
                        AdeOutsideTask.Item::path,
                        AdeOutsideTask.Item::reasons,
                        (a, b) -> a,
                        java.util.LinkedHashMap::new));
    }

    @Test
    void eachReasonIsFoundAndAFileOfTheTaskIsNotListed() {
        AdeOutsideTask.RiskList risks = AdeOutsideTask.RiskList.parse(
                List.of("[secrets]", "src/secrets/**", "[releases]", ".github/workflows/**"));
        GitChanges.Result branch = reading(
                changed(".github/workflows/ci.yml"),
                changed("Dockerfile"),
                changed("pom.xml"),
                changed("package-lock.json"),
                changed("web/vendor.min.js"),
                changed("dist/app.js"),
                changed("web/node_modules/left-pad/index.js"),
                changed("src/main/java/com/shop/build/Builder.java"),
                modified(
                        "src/Tidy.java", List.of("int  a=1;", "  int b = 2;"), List.of("int a = 1;", "int b = 2;", "")),
                changed("src/secrets/Vault.java"),
                changed("src/Feature.java"));

        Map<String, List<AdeOutsideTask.Reason>> got = reasons(AdeOutsideTask.classify(branch, "", risks));

        assertEquals(List.of(RISK, CONFIG), got.get(".github/workflows/ci.yml"));
        assertEquals(List.of(CONFIG), got.get("Dockerfile"));
        assertEquals(List.of(CONFIG), got.get("pom.xml"));
        assertEquals(List.of(LOCKFILE), got.get("package-lock.json"), "a lockfile, not also 'generated'");
        assertEquals(List.of(GENERATED), got.get("web/vendor.min.js"));
        assertEquals(List.of(GENERATED), got.get("dist/app.js"), "a top-level build output directory");
        assertEquals(List.of(GENERATED), got.get("web/node_modules/left-pad/index.js"));
        assertEquals(List.of(FORMATTING), got.get("src/Tidy.java"));
        assertEquals(List.of(RISK), got.get("src/secrets/Vault.java"));
        assertFalse(got.containsKey("src/main/java/com/shop/build/Builder.java"), "a build/ package is source");
        assertFalse(got.containsKey("src/Feature.java"), "an ordinary change, no plan: nothing to say");
        assertEquals(9, got.size());
        AdeOutsideTask.Item vault = AdeOutsideTask.classify(branch, "", risks).stream()
                .filter(i -> i.path().equals("src/secrets/Vault.java"))
                .findFirst()
                .orElseThrow();
        assertEquals("secrets", vault.riskGroup());
        assertTrue(vault.why().contains("secrets"), vault.why());
        assertEquals(List.of(), AdeOutsideTask.classify(GitChanges.Result.UNAVAILABLE, "", risks), "a failed read");
    }

    @Test
    void aFileThePlanNamesIsNotListedAndOneItDoesNotNameIs() {
        GitChanges.Result branch = reading(
                changed("src/main/java/com/shop/Cart.java"),
                changed("src/main/java/com/shop/Checkout.java"),
                changed("README.md"),
                changed("src/main/java/com/shop/Track.java"));
        String plan = "1. Fix the total in Cart.java\n2. Call it from `com.shop.Checkout`\n"
                + "3. Update src\\main\\java\\com\\shop\\Track.java";

        Map<String, List<AdeOutsideTask.Reason>> got = reasons(AdeOutsideTask.classify(branch, plan, null));

        assertEquals(Map.of("README.md", List.of(NOT_IN_PLAN)), got, "named by file name, class name or path");
        assertEquals(
                List.of(),
                AdeOutsideTask.classify(branch, "1. Make the totals right\n2. Add tests", null),
                "a plan that names none of the files says nothing about which are in it");
        assertEquals(List.of(), AdeOutsideTask.classify(branch, "", null), "no plan");
        assertTrue(AdeOutsideTask.named("src/AdeShipTrack.java", AdeOutsideTask.planKey("Change AdeShipTrack")));
        assertFalse(
                AdeOutsideTask.named("src/AdeShipTrack.java", AdeOutsideTask.planKey("the ship track")),
                "a word inside a name is not the name");
        assertFalse(
                AdeOutsideTask.named("src/Track.java", AdeOutsideTask.planKey("AdeShipTrack")), "a whole word only");
    }

    @Test
    void theRiskListReadsGlobsAndNegationsAsTheCheckDoes() {
        AdeOutsideTask.RiskList risks = AdeOutsideTask.RiskList.parse(List.of(
                "# comment",
                "a/stray.txt", // before any group: ignored, as warnings go
                "[saving]",
                "src/io/**",
                "src/ui/Save*.java",
                "!src/io/Schema.java",
                "",
                "[releases]",
                "{scripts,packaging}/release/**",
                "docs/?.md",
                "lib/[ab]*.jar"));
        assertEquals("saving", risks.groupOf("src/io/Writer.java"));
        assertEquals("saving", risks.groupOf("src/io/deep/Writer.java"), "** crosses directories");
        assertEquals("saving", risks.groupOf("src/ui/SaveAs.java"));
        assertNull(risks.groupOf("src/ui/more/SaveAs.java"), "* stays inside a directory");
        assertNull(risks.groupOf("src/io/Schema.java"), "a ! line takes it back out");
        assertEquals("releases", risks.groupOf("scripts/release/tag.sh"));
        assertEquals("releases", risks.groupOf("packaging/release/x/y"));
        assertEquals("releases", risks.groupOf("docs/a.md"));
        assertNull(risks.groupOf("docs/ab.md"), "? is one character");
        assertEquals("releases", risks.groupOf("lib/b-1.jar"));
        assertNull(risks.groupOf("lib/c-1.jar"));
        assertNull(risks.groupOf("a/stray.txt"));
        assertNull(risks.groupOf("src/Main.java"));
    }

    @Test
    void editorasOwnRiskListIsReadFromTheProject() {
        AdeOutsideTask.RiskList risks = AdeOutsideTask.readRisks(Path.of(""));
        assertNotNull(risks, "Editora has " + AdeOutsideTask.RISK_FILE);
        assertEquals("saving and users' files", risks.groupOf("src/main/java/com/editora/io/AtomicFileWrite.java"));
        assertEquals(
                "settings files and their migrations",
                risks.groupOf("src/main/java/com/editora/config/ConfigManager.java"));
        assertNull(
                risks.groupOf("src/main/java/com/editora/config/migration/ConfigSchema.java"),
                "its ! line takes the schema version back out");
        assertEquals("updates, downloads, releases", risks.groupOf(".github/workflows/ci.yml"));
        assertNull(risks.groupOf("src/main/java/com/editora/ui/AdeOutsideTask.java"));
        assertNull(AdeOutsideTask.readRisks(dir), "a project with no list");
    }

    @Test
    void aWhitespaceOnlyDiffFromGitIsFormattingAndARealOneIsNot() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        AdeWaysBackTest.git(repo, "init", "-q", "-b", "main");
        AdeWaysBackTest.git(repo, "config", "core.autocrlf", "false");
        AdeWaysBackTest.git(repo, "config", "user.email", "editora-test@example.invalid");
        AdeWaysBackTest.git(repo, "config", "user.name", "Editora Test");
        AdeWaysBackTest.git(repo, "config", "commit.gpgsign", "false");
        String code = "class A {\n  int a=1;\n  void f() { g(1,2); }\n}\n";
        Files.writeString(repo.resolve("A.java"), code, StandardCharsets.UTF_8);
        Files.writeString(repo.resolve("B.java"), code, StandardCharsets.UTF_8);
        Files.writeString(repo.resolve("C.java"), code, StandardCharsets.UTF_8);
        AdeWaysBackTest.git(repo, "add", ".");
        AdeWaysBackTest.git(repo, "commit", "-q", "-m", "first");
        // A: re-indented, spaced out, a call wrapped over two lines, a blank line added, CRLF line ends.
        Files.writeString(
                repo.resolve("A.java"),
                "class A {\r\n\r\n    int a = 1;\r\n    void f() {\r\n        g(1,\r\n          2);\r\n    }\r\n}\r\n",
                StandardCharsets.UTF_8);
        // B: one value changed among the whitespace.
        Files.writeString(repo.resolve("B.java"), "class A {\n    int a = 2;\n  void f() { g(1,2); }\n}\n");
        // C: whitespace only, in two hunks far apart.
        StringBuilder longer = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            longer.append("line").append(i).append(";\n");
        }
        Files.writeString(repo.resolve("C.java"), longer.toString(), StandardCharsets.UTF_8);
        AdeWaysBackTest.git(repo, "add", "C.java");
        AdeWaysBackTest.git(repo, "commit", "-q", "-m", "longer");
        Files.writeString(
                repo.resolve("C.java"),
                longer.toString().replace("line2;", "line2 ;").replace("line27;", "  line27;"),
                StandardCharsets.UTF_8);

        List<GitChanges.FileDiff> diffs = GitChanges.parse(AdeWaysBackTest.git(repo, "diff", "--no-color", "HEAD"));
        Map<String, GitChanges.FileDiff> byPath =
                diffs.stream().collect(Collectors.toMap(GitChanges.FileDiff::path, d -> d));

        assertTrue(AdeOutsideTask.formattingOnly(byPath.get("A.java")), "whitespace, line breaks and line ends");
        assertFalse(AdeOutsideTask.formattingOnly(byPath.get("B.java")), "a value changed");
        assertEquals(2, byPath.get("C.java").hunks().size());
        assertTrue(AdeOutsideTask.formattingOnly(byPath.get("C.java")), "every hunk whitespace only");
        assertFalse(
                AdeOutsideTask.formattingOnly(GitChanges.untracked("New.java", "  \n", false)),
                "a new file is not a reformat");
        assertFalse(AdeOutsideTask.formattingOnly(
                new GitChanges.FileDiff("img.png", 'M', List.of(), List.of(), 0, 0, true, false)));
    }

    @Test
    void undoFileSaysWhyWhenItCannotPutAFileBack() {
        AdeOutsideTask.Item modifiedItem = new AdeOutsideTask.Item("pom.xml", List.of(CONFIG), "", changed("pom.xml"));
        assertNull(AdeOutsideTask.undoRefusal(modifiedItem));
        AdeOutsideTask.Item added = new AdeOutsideTask.Item(
                "Dockerfile", List.of(CONFIG), "", GitChanges.untracked("Dockerfile", "FROM x\n", false));
        assertEquals("ade.outside.undo.newFile", AdeOutsideTask.undoRefusal(added));
        AdeOutsideTask.Item binary = new AdeOutsideTask.Item(
                "dist/a.bin",
                List.of(GENERATED),
                "",
                new GitChanges.FileDiff("dist/a.bin", 'M', List.of(), List.of(), 0, 0, true, false));
        assertEquals("ade.outside.undo.cannot", AdeOutsideTask.undoRefusal(binary));
    }

    @Test
    void thePlanTextIsEveryPlanTheChatHadSinceItWasCleared() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("Gone.java", "pending"))));
        model.clear();
        model.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("Fix Cart.java", "pending"))));
        model.add(new TranscriptEvent.Plan(List.of(
                new AcpJson.PlanEntry("Fix Cart.java", "completed"), new AcpJson.PlanEntry("Test it", "pending"))));
        model.planWait(new AcpJson.ModeInfo("plan", "Plan", ""), null, "Then touch Checkout.java");

        String plan = AdeOutsideTask.planText(model);

        assertTrue(plan.contains("Cart.java"), plan);
        assertTrue(plan.contains("Test it"), plan);
        assertTrue(plan.contains("Checkout.java"), plan);
        assertFalse(plan.contains("Gone.java"), "cleared away");
        assertEquals(0, model.viewCount(), "nothing left attached");
        assertEquals("", AdeOutsideTask.planText(new TranscriptModel()));
    }
}
