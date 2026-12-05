package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;

import com.editora.command.CommandRegistry;
import com.editora.github.Forge;
import com.editora.github.GlabCliRunJobsTest;
import com.editora.github.RunJobsParser;
import com.editora.github.RunListParser;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A GitLab window's Show Jobs… and Download Artifacts… on a pipeline, against a stand-in {@code glab} (a shell script
 * in the temp folder that answers the REST endpoints from files the test writes; nothing reaches the network).
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GitLabRunJobsFxTest {

    /** Answers {@code glab api} by endpoint from files; everything else succeeds quietly. Logs every call. */
    private static final String FAKE_GLAB = """
            #!/bin/sh
            D="$(dirname "$0")"
            printf '%s\\n' "$*" >> "$D/glab.log"
            case "$1" in
              --version) echo "glab 1.134.0 (test stand-in)"; exit 0;;
              auth) cat "$D/auth.json"; exit 0;;
              api) ;;
              *) exit 0;;
            esac
            case "$*" in
              *"/jobs/"*"/artifacts"*) cat "$D/artifacts.zip";;
              *"/jobs/"*"/trace"*) cat "$D/trace.txt";;
              *"/pipelines/"*"/jobs"*) cat "$D/jobs.json";;
              *) echo '[]';;
            esac
            exit 0
            """;

    private Path base;
    private Path bin;
    private Path file;
    private AsyncTestScope async;
    private GitFeatureFx w;
    private GitHubCoordinator gitlab;

    @BeforeAll
    void setUp() throws Exception {
        Assumptions.assumeFalse(GitTestRepo.windows(), "the glab stand-in is a POSIX shell script");
        FxTestSupport.bootToolkit();
        base = Files.createTempDirectory("editora-glab-jobs").toRealPath();
        bin = Files.createDirectories(base.resolve("bin"));
        Files.writeString(bin.resolve("fakeglab"), FAKE_GLAB);
        Files.writeString(
                bin.resolve("auth.json"),
                "{\"hosts\":[{\"host\":\"gitlab.example.com\",\"state\":\"success\",\"user\":\"alice\","
                        + "\"token_source\":\"keyring\"}]}");

        GitTestRepo testRepo = GitTestRepo.init(base);
        file = testRepo.write("a.txt", "a1\n");
        testRepo.commitAll("first");
        testRepo.git("remote", "add", "origin", "https://gitlab.example.com/g/p.git");

        async = new AsyncTestScope();
        String command = "sh " + bin.resolve("fakeglab");
        FxWindowFixture fx = async.own(FxWindowFixture.create(Files.createDirectories(base.resolve("cfg")), shared -> {
            shared.getSettings().setGitSupport(true);
            shared.getSettings().setGitlabSupport(true);
            shared.getSettings().setGlabPath(command);
        }));
        w = GitFeatureFx.attach(fx);
        gitlab = FxTestSupport.field(fx.controller, "gitlab");
        w.open(file);
        OverlayTestKit.await(
                async,
                "glab to be detected",
                () -> gitlab.service().availability() != null
                        && gitlab.service().availability().ready());
    }

    @AfterAll
    void tearDown() throws Exception {
        if (async != null) {
            async.close();
        }
        if (base != null) {
            try (var paths = Files.walk(base)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    @BeforeEach
    void reset() throws Exception {
        Files.deleteIfExists(bin.resolve("glab.log"));
        Files.writeString(bin.resolve("jobs.json"), GlabCliRunJobsTest.JOBS);
        FxTestSupport.runOnFx(() -> OverlayTestKit.cancelPicker(w.scene()));
        w.open(file);
        w.clearStatus();
    }

    private List<String> calls(String prefix) throws Exception {
        Path log = bin.resolve("glab.log");
        if (!Files.exists(log)) {
            return List.of();
        }
        return Files.readAllLines(log).stream()
                .filter(line -> line.startsWith(prefix))
                .toList();
    }

    private void awaitMessage(String message) throws Exception {
        OverlayTestKit.await(async, "\"" + message + "\"", () -> message.equals(w.status()));
    }

    /** The text of the Output window's GitLab CI console ({@code ""} before the first log). FX thread. */
    private String ciConsole() {
        Object panel = FxTestSupport.<BuildOutput>field(w.fx.controller, "buildOutputPanel")
                .panelIfBuilt();
        if (panel == null) {
            return "";
        }
        Map<Object, Object> consoles = FxTestSupport.field(panel, "consoles");
        Object console = consoles.get(gitlab);
        return console == null
                ? ""
                : FxTestSupport.<CodeArea>field(console, "output").getText();
    }

    @Test
    void aPipelinesJobsArePickedAndThePickedOnesLogIsShown() throws Exception {
        Files.writeString(bin.resolve("trace.txt"), "Running with gitlab-runner\n$ ./gradlew test\nBUILD FAILED\n");
        FxTestSupport.runOnFx(() -> gitlab.showRunJobs(77L, "#12"));
        OverlayTestKit.await(
                async,
                "the job picker",
                () -> OverlayTestKit.pickerItems(w.scene()).size() == 3);
        List<?> offered = FxTestSupport.callOnFx(() -> OverlayTestKit.pickerItems(w.scene()));
        assertEquals(
                List.of("test (test)", "build (build)", "deploy (deploy)"),
                offered.stream().map(j -> ((RunJobsParser.Job) j).name()).toList());
        assertTrue(FxTestSupport.callOnFx(() -> OverlayTestKit.pickRow(w.scene(), 0)));
        OverlayTestKit.await(
                async, "the job's log in the console", () -> ciConsole().contains("BUILD FAILED"));
        assertTrue(FxTestSupport.callOnFx(this::ciConsole).contains("gitlab-runner"), "the whole log");
        assertEquals(
                List.of(
                        "api projects/:fullpath/pipelines/77/jobs?per_page=100&page=1",
                        "api projects/:fullpath/jobs/501/trace"),
                calls("api"));

        Files.writeString(bin.resolve("jobs.json"), "[]");
        FxTestSupport.runOnFx(() -> gitlab.showRunJobs(78L, "#13"));
        awaitMessage(tr("gitlab.status.runJobs.noJobs"));
    }

    @Test
    void aJobsArchiveIsDownloadedAndUnpackedAndAnExpiredOneIsNot(@TempDir Path into) throws Exception {
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(bin.resolve("artifacts.zip")))) {
            z.putNextEntry(new ZipEntry("reports/junit.xml"));
            z.write("<testsuite/>".getBytes(StandardCharsets.UTF_8));
        }
        gitlab.chooseArtifactFolder = c -> into.toFile();
        FxTestSupport.runOnFx(() -> gitlab.downloadRunArtifacts(77L, "#12"));
        OverlayTestKit.await(
                async,
                "the artifact picker",
                () -> OverlayTestKit.pickerItems(w.scene()).size() == 2);
        assertTrue(FxTestSupport.callOnFx(() -> OverlayTestKit.pickRow(w.scene(), 0)));
        Path folder = into.resolve("test");
        awaitMessage(tr("status.runJobs.artifactDownloaded", "test", folder.toString()));
        assertEquals("<testsuite/>", Files.readString(folder.resolve("reports/junit.xml")));
        assertEquals(List.of("api projects/:fullpath/jobs/501/artifacts"), calls("api projects/:fullpath/jobs/"));

        FxTestSupport.runOnFx(() -> gitlab.downloadRunArtifacts(77L, "#12"));
        OverlayTestKit.await(
                async,
                "the artifact picker",
                () -> OverlayTestKit.pickerItems(w.scene()).size() == 2);
        assertTrue(FxTestSupport.callOnFx(() -> OverlayTestKit.pickRow(w.scene(), 1)));
        awaitMessage(tr("status.runJobs.artifactExpired", "build"));
        assertEquals(1, calls("api projects/:fullpath/jobs/").size(), "nothing downloaded for an expired one");

        Files.writeString(bin.resolve("jobs.json"), "[{\"id\":9,\"name\":\"lint\",\"status\":\"success\"}]");
        FxTestSupport.runOnFx(() -> gitlab.downloadRunArtifacts(79L, "#14"));
        awaitMessage(tr("gitlab.status.runJobs.noArtifacts"));
    }

    @Test
    void theCommandsAndAPipelinesRowMenuOfferJobsAndArtifacts() throws Exception {
        CommandRegistry registry = FxTestSupport.field(w.fx.controller, "registry");
        for (String id : List.of("showRunJobs", "downloadRunArtifacts")) {
            assertTrue(registry.get("gitlab." + id).isPresent(), "gitlab." + id);
            assertTrue(tr("command.gitlab." + id).startsWith("GitLab: "), tr("command.gitlab." + id));
        }

        GitWindowCoordinator windows = FxTestSupport.field(w.fx.controller, "gitWindows");
        RunListParser.WorkflowRun pipeline = new RunListParser.WorkflowRun(
                77,
                "main",
                "#12",
                "main",
                "completed",
                "success",
                "push",
                "2026-01-01T00:00:00Z",
                "https://gitlab.example.com/g/p/-/pipelines/77");
        List<String> menu = FxTestSupport.callOnFx(() -> {
            GitHubPanel panel = new GitHubPanel(Forge.GITLAB, windows.forgeActions(Forge.GITLAB));
            panel.select(GitHubPanel.Mode.RUNS);
            panel.setRuns(List.of(pipeline), false);
            ListView<Object> list = FxTestSupport.field(panel, "list");
            ListCell<Object> cell = list.getCellFactory().call(list);
            cell.updateListView(list);
            cell.updateIndex(0);
            ContextMenu m = cell.getContextMenu();
            List<String> texts = new ArrayList<>();
            if (m != null) {
                for (MenuItem item : m.getItems()) {
                    texts.add(item.getText());
                }
            }
            return texts;
        });
        assertTrue(menu.contains(tr("runJobs.menu.jobs")), menu.toString());
        assertTrue(menu.contains(tr("runJobs.menu.artifacts")), menu.toString());
        assertFalse(calls("api").stream().anyMatch(c -> c.contains("/jobs")), "building the menu asks glab nothing");
    }
}
