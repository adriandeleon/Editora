package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.github.GitHubService;
import com.editora.github.PrWatchAnswer;
import com.editora.github.PrWatchMemo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GitHubService#prWatch} against an offline stand-in for {@code gh}: one silent GraphQL call per poll answered
 * on the FX thread, and on a primary rate limit the reset read from {@code gh api rate_limit} in the same task.
 * Nothing touches the network.
 */
@Tag("fx")
class GitHubServicePrWatchFxTest {

    private static final String FAKE_GH = """
            #!/bin/sh
            D="$(dirname "$0")"
            printf '%s\\n' "$*" >> "$D/gh.log"
            if [ "$1" = "--version" ]; then echo "gh version 2.96.0 (test stand-in)"; exit 0; fi
            case "$*" in
              *rate_limit*) echo '{"resources":{"graphql":{"remaining":0,"reset":1797016313}}}'; exit 0;;
              *graphql*)
                if [ -f "$D/limited" ]; then echo "GraphQL: API rate limit exceeded for user ID 1." >&2; exit 1; fi
                cat "$D/answer.json"; exit 0;;
            esac
            echo "unexpected: $*" >&2; exit 2
            """;

    private static final String ANSWER = "{\"data\":{\"viewer\":{\"login\":\"me\"},\"repository\":{\"pullRequest\":{"
            + "\"number\":12,\"url\":\"https://github.com/o/r/pull/12\",\"state\":\"OPEN\",\"isDraft\":false,"
            + "\"headRefName\":\"agent/fix\",\"baseRefName\":\"main\",\"headRefOid\":\"h1\",\"baseRefOid\":\"b1\","
            + "\"headRef\":{\"id\":\"x\"},\"mergeable\":\"MERGEABLE\",\"updatedAt\":\"2026-12-11T14:00:00Z\","
            + "\"autoMergeRequest\":null,\"commits\":{\"nodes\":[]},\"reviewThreads\":{\"nodes\":[]},"
            + "\"reviews\":{\"nodes\":[]},\"comments\":{\"nodes\":[]}}}}}";

    private Path dir;
    private GitHubService service;

    @BeforeEach
    void setUp() throws Exception {
        Assumptions.assumeFalse(GitTestRepo.windows(), "the gh stand-in is a POSIX shell script");
        FxTestSupport.bootToolkit();
        dir = Files.createTempDirectory("editora-pr-watch").toRealPath();
        Path gh = Files.writeString(dir.resolve("gh"), FAKE_GH);
        assertTrue(gh.toFile().setExecutable(true));
        Files.writeString(dir.resolve("answer.json"), ANSWER);
        service = new GitHubService();
        service.setCommand(gh.toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        if (service != null) {
            service.shutdown();
        }
        if (dir != null) {
            try (var paths = Files.walk(dir)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private PrWatchAnswer poll() throws Exception {
        CompletableFuture<PrWatchAnswer> got = new CompletableFuture<>();
        service.prWatch(dir, "https://github.com/o/r/pull/12", 12, new PrWatchMemo(), a -> {
            assertTrue(Platform.isFxApplicationThread(), "answered on the FX thread");
            got.complete(a);
        });
        return got.get(30, TimeUnit.SECONDS);
    }

    private List<String> calls() throws Exception {
        return Files.readAllLines(dir.resolve("gh.log")).stream()
                .filter(l -> !l.equals("--version"))
                .toList();
    }

    @Test
    void onePollIsOneGraphqlCall() throws Exception {
        PrWatchAnswer a = poll();
        assertEquals(PrWatchAnswer.Outcome.OK, a.outcome(), a.error());
        assertNotNull(a.pr());
        assertEquals("me", a.pr().viewer());
        List<String> calls = calls();
        assertEquals(1, calls.size(), calls::toString);
        assertTrue(calls.getFirst().startsWith("api graphql --hostname github.com"), calls::toString);
    }

    @Test
    void aPrimaryLimitCarriesTheReset() throws Exception {
        Files.writeString(dir.resolve("limited"), "");
        PrWatchAnswer a = poll();
        assertEquals(PrWatchAnswer.Outcome.PRIMARY_LIMIT, a.outcome());
        assertEquals(1_797_016_313_000L, a.resetAtMillis());
        assertTrue(calls().getLast().contains("rate_limit"));
    }
}
