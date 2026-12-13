package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.editora.config.Settings;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrCreateArgs;
import com.editora.process.ProcessRunner;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The app's PR host ({@link AdePrServices}) against a {@code gh} stand-in: a shell script that answers from files
 * and logs its calls. Nothing reaches a forge; the repository's remote is never pushed to or fetched.
 */
@Tag("fx")
class AdePrServicesFxTest {

    private static final String FAKE_GH = """
            #!/bin/sh
            D="$(dirname "$0")"
            printf '%s\\n' "$*" >> "$D/gh.log"
            if [ "$1" = "--version" ]; then echo "gh version 2.96.0 (test stand-in)"; exit 0; fi
            if [ "$1 $2" = "auth status" ]; then cat "$D/auth.json"; exit 0; fi
            if [ "$1" = "api" ]; then echo '{}'; exit 0; fi
            case "$1 $2" in
              "pr view")
                if [ -f "$D/view.fail" ]; then echo "HTTP 502 from api.github.com" >&2; exit 1; fi
                if [ -f "$D/view.none" ]; then echo "no pull requests found for branch \\"agent/x\\"" >&2; exit 1; fi
                echo '{"number":7,"title":"Fix the parser","state":"OPEN","headRefName":"agent/x",'\\
            '"baseRefName":"main","url":"https://github.com/o/r/pull/7","headRefOid":"abc123"}'; exit 0;;
              "pr checks")
                echo '[{"name":"build","state":"FAILURE","bucket":"fail","workflow":"CI",'\\
            '"link":"https://github.com/o/r/actions/runs/4242/job/1"},'\\
            '{"name":"lint","state":"SUCCESS","bucket":"pass","workflow":"CI","link":""}]'; exit 1;;
              "run view") printf 'line one\\nBUILD FAILURE\\n'; exit 0;;
              "pr create") echo "https://github.com/o/r/pull/8"; exit 0;;
            esac
            exit 0
            """;
    private static final String SIGNED_IN = "{\"hosts\":{\"github.com\":[{\"state\":\"success\",\"active\":true,"
            + "\"host\":\"github.com\",\"login\":\"octocat\"}]}}";
    private static final String SIGNED_OUT = "{\"hosts\":{}}";

    @TempDir
    Path tmp;

    private Path bin;
    private Path repo;
    private final Settings settings = new Settings();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        Assumptions.assumeFalse(GitTestRepo.windows(), "the gh stand-in is a POSIX shell script");
        bin = Files.createDirectories(tmp.resolve("bin"));
        Path gh = Files.writeString(bin.resolve("gh"), FAKE_GH);
        assertTrue(gh.toFile().setExecutable(true));
        Files.writeString(bin.resolve("auth.json"), SIGNED_IN);
        settings.setGithubSupport(true);
        settings.setGitlabSupport(false);
        settings.setGhPath(gh.toString());

        repo = Files.createDirectories(tmp.resolve("repo"));
        git("init", "-q", "-b", "main");
        git("-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "one");
        git("checkout", "-q", "-b", "agent/x");
        git("remote", "add", "origin", "https://github.com/o/r.git");
    }

    private void git(String... args) {
        ProcessRunner.Result r = AdeWorktrees.SYSTEM.run(repo, true, args);
        assertTrue(r.ok(), String.join(" ", args) + ": " + r.message());
    }

    private <T> T ask(BiConsumer<AdePrServices, Consumer<T>> call) throws Exception {
        AdePrServices services = FxTestSupport.callOnFx(() -> new AdePrServices(null, () -> settings));
        AtomicReference<T> got = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> call.accept(services, got::set));
        try {
            Await.until(() -> got.get() != null, "the host answered");
        } finally {
            FxTestSupport.runOnFx(services::dispose);
        }
        return got.get();
    }

    private String log() throws Exception {
        Path log = bin.resolve("gh.log");
        return Files.exists(log) ? Files.readString(log) : "";
    }

    @Test
    void aSignedInClientWithAnAccountOnTheRemotesHostIsReady() throws Exception {
        AdePr.Where w = ask((s, done) -> s.where(repo, done));
        assertTrue(w.ready(), "ready: " + w);
        assertEquals(Forge.GITHUB, w.forge());
    }

    @Test
    void aClientThatIsNotSignedInOrNotThereIsSaid() throws Exception {
        Files.writeString(bin.resolve("auth.json"), SIGNED_OUT);
        AdePr.Where out = ask((s, done) -> s.where(repo, done));
        assertEquals(AdePr.Problem.NO_AUTH, out.problem(), "signed out: " + out);
        assertEquals(Forge.GITHUB, out.forge());

        settings.setGhPath(tmp.resolve("no-such-gh").toString());
        AdePr.Where missing = ask((s, done) -> s.where(repo, done));
        assertTrue(
                missing.problem() == AdePr.Problem.NO_CLIENT || missing.problem() == AdePr.Problem.NO_FORGE,
                "no client: " + missing);
    }

    @Test
    void theBranchsPullRequestComesWithItsChecksAndThreads() throws Exception {
        AdePr.Status s = ask((h, done) -> h.status(repo, Forge.GITHUB, 7, true, done));
        assertEquals("", s.error());
        assertNotNull(s.pr());
        assertEquals(7, s.pr().number());
        assertEquals(
                List.of("build", "lint"),
                s.runs().stream().map(ChecksParser.CheckRun::name).toList());
        assertEquals(
                List.of("build"),
                s.failing().stream().map(ChecksParser.CheckRun::name).toList());
        assertTrue(log().contains("api"), "the review threads were read: " + log());
    }

    @Test
    void anotherNumberIsReadByNumberAndAFailedLookupIsAnError() throws Exception {
        AdePr.Status byNumber = ask((h, done) -> h.status(repo, Forge.GITHUB, 12, false, done));
        assertNotNull(byNumber.pr(), "read by its number: " + byNumber);
        assertTrue(log().contains("pr view 12"), log());

        Files.writeString(bin.resolve("view.none"), "1");
        AdePr.Status none = ask((h, done) -> h.status(repo, Forge.GITHUB, 0, false, done));
        assertEquals(AdePr.Status.NONE, none, "no pull request on the branch");

        Files.delete(bin.resolve("view.none"));
        Files.writeString(bin.resolve("view.fail"), "1");
        AdePr.Status failed = ask((h, done) -> h.status(repo, Forge.GITHUB, 0, false, done));
        assertTrue(!failed.error().isEmpty(), "a failed lookup says why: " + failed);
        AdePr.Status failedByNumber = ask((h, done) -> h.status(repo, Forge.GITHUB, 12, false, done));
        assertTrue(!failedByNumber.error().isEmpty(), "and by number: " + failedByNumber);
    }

    @Test
    void theFailedLogIsTheEndOfTheFailingRunsLog() throws Exception {
        ChecksParser.CheckRun build =
                new ChecksParser.CheckRun("build", "CI", "fail", "https://github.com/o/r/actions/runs/4242/job/1");
        ChecksParser.CheckRun noLink = new ChecksParser.CheckRun("lint", "CI", "fail", "");
        String text = ask((h, done) -> h.failedLog(repo, Forge.GITHUB, List.of(build, noLink), done));
        assertTrue(text.contains("BUILD FAILURE"), text);
        assertTrue(log().contains("run view 4242"), log());
    }

    @Test
    void createGoesThroughTheForgesClient() throws Exception {
        ProcessRunner.Result r = ask((h, done) -> h.create(
                repo,
                Forge.GITHUB,
                new PrCreateArgs.Request("Fix the parser", "Body", "main", false, "", "", ""),
                done));
        assertTrue(r.ok(), r.message());
        assertEquals(8, AdePr.numberFrom(r.out()));
        assertTrue(log().contains("pr create"), log());
    }
}
