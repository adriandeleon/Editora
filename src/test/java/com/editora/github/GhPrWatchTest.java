package com.editora.github;

import java.util.List;

import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GhPrWatch} and {@link GhCli#prWatch} on answers recorded from real {@code gh api graphql} runs of the query
 * (public pull requests of cli/cli and Editora, 2026-12-11; comment bodies replaced by placeholders, lists shortened).
 * {@code gh-unknown-pending-status.json} is the first recording edited to hold what no recorded pull request had at
 * once: an {@code UNKNOWN} mergeability, armed auto-merge, a running check, commit statuses and a deleted head branch.
 */
class GhPrWatchTest {

    private static PrWatchAnswer.Pr pr(String fixture) {
        PrWatchAnswer a = GhPrWatch.parse(ScriptedCalls.fixture(fixture), "");
        assertEquals(PrWatchAnswer.Outcome.OK, a.outcome(), a.error());
        assertNotNull(a.pr());
        return a.pr();
    }

    private static PrWatchAnswer.Check check(PrWatchAnswer.Pr pr, String name) {
        return pr.checks().stream()
                .filter(c -> c.name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private static PrWatchAnswer.Comment comment(PrWatchAnswer.Pr pr, String id) {
        return pr.comments().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void anOpenPullRequestWithAFailingCheckAndABotReview() {
        PrWatchAnswer.Pr pr = pr("gh-open-failing-bot-review.json");
        assertEquals(Forge.GITHUB, pr.forge());
        assertEquals(15293, pr.number());
        assertEquals("Record automated bug-fix terminal outcomes", pr.title());
        assertEquals("tidy-dev", pr.author());
        assertEquals(213, pr.additions());
        assertEquals(0, pr.deletions());
        assertEquals(PrWatchAnswer.State.OPEN, pr.state());
        assertTrue(pr.open());
        assertFalse(pr.draft());
        assertEquals("trunk", pr.baseBranch());
        assertEquals("b0c7667e97d824e98b07c67592e9c5c385cb757d", pr.head());
        assertEquals(40, pr.base().length());
        assertEquals(PrWatchAnswer.Mergeable.MERGEABLE, pr.mergeable());
        assertFalse(pr.autoMerge());
        assertFalse(pr.headGone());
        assertEquals("adriandeleon", pr.viewer());
        assertFalse(pr.pending());

        PrWatchAnswer.Check failing = check(pr, "integration-tests (windows-latest)");
        assertEquals(PrWatchAnswer.CheckState.FAIL, failing.state());
        assertTrue(failing.link().contains("/actions/runs/"), failing.link());
        assertEquals(
                PrWatchAnswer.CheckState.SKIPPED,
                check(pr, "close-from-default-branch").state());
        assertEquals(
                PrWatchAnswer.CheckState.PASS,
                check(pr, "build (ubuntu-latest)").state());

        PrWatchAnswer.Comment bot = comment(pr, "r6241583141");
        assertTrue(bot.app(), "Copilot's reviewer is a Bot");
        assertEquals(PrWatchAnswer.Kind.REVIEW, bot.kind());
        assertEquals("COMMENTED", bot.reviewState());
        assertEquals("2026-12-08T13:32:13Z", bot.at());

        PrWatchAnswer.Comment person = comment(pr, "r6278435392");
        assertFalse(person.app());
        assertEquals(PrWatchAnswer.Access.NONE, person.access(), "a CONTRIBUTOR cannot write");
        assertEquals("CHANGES_REQUESTED", person.reviewState());

        PrWatchAnswer.Comment inline = comment(pr, "t4841519454");
        assertEquals(PrWatchAnswer.Kind.THREAD, inline.kind());
        assertTrue(inline.threadId().startsWith("PRRT_"), "the thread's node id: " + inline.threadId());
        assertEquals("", bot.threadId(), "a review is in no thread");
        assertTrue(inline.outdated(), "GitHub no longer places it on the diff");
        assertEquals(7, inline.line(), "an outdated thread keeps its original line");
        assertEquals(".github/workflows/record-bug-fixer-outcomes.yml", inline.path());
        assertFalse(inline.resolved());
    }

    @Test
    void resolvedThreadsAndReviewsWithNoBody() {
        PrWatchAnswer.Pr pr = pr("gh-resolved-threads.json");
        List<PrWatchAnswer.Comment> threads = pr.comments().stream()
                .filter(c -> c.kind() == PrWatchAnswer.Kind.THREAD)
                .toList();
        assertEquals(8, threads.size(), "four threads of two comments each");
        assertTrue(threads.stream().allMatch(PrWatchAnswer.Comment::resolved));
        assertTrue(threads.stream().anyMatch(c -> !c.inReplyTo().isEmpty()), "a reply names whom it answers");
        List<PrWatchAnswer.Comment> reviews = pr.comments().stream()
                .filter(c -> c.kind() == PrWatchAnswer.Kind.REVIEW)
                .toList();
        assertEquals(4, reviews.size());
        assertTrue(reviews.stream().allMatch(c -> c.body().isEmpty()));
        assertTrue(reviews.stream().allMatch(c -> c.access() == PrWatchAnswer.Access.WRITE), "MEMBERs write");
    }

    @Test
    void aDraftWithOpenThreads() {
        PrWatchAnswer.Pr pr = pr("gh-draft-open-threads.json");
        assertTrue(pr.draft());
        assertTrue(pr.open(), "a draft is still open");
        assertEquals(
                4,
                pr.comments().stream()
                        .filter(c -> c.kind() == PrWatchAnswer.Kind.THREAD && !c.resolved())
                        .count());
    }

    @Test
    void aClosedConflictingPullRequest() {
        PrWatchAnswer.Pr pr = pr("gh-closed-conflicting.json");
        assertEquals(PrWatchAnswer.State.CLOSED, pr.state());
        assertFalse(pr.open());
        assertEquals(PrWatchAnswer.Mergeable.CONFLICTING, pr.mergeable());
        PrWatchAnswer.Comment c = pr.comments().getFirst();
        assertEquals(PrWatchAnswer.Kind.CONVERSATION, c.kind());
        assertEquals(PrWatchAnswer.Access.WRITE, c.access(), "the OWNER");
        assertTrue(c.id().startsWith("c"));
    }

    @Test
    void unknownMergeabilityPendingChecksStatusesAndAGoneHead() {
        PrWatchAnswer.Pr pr = pr("gh-unknown-pending-status.json");
        assertEquals(PrWatchAnswer.Mergeable.UNKNOWN, pr.mergeable());
        assertTrue(pr.autoMerge());
        assertTrue(pr.headGone());
        assertFalse(pr.open(), "a deleted head branch counts as closed");
        assertTrue(pr.pending());
        assertEquals(
                PrWatchAnswer.CheckState.PENDING, check(pr, "label-external").state());
        PrWatchAnswer.Check external = check(pr, "ci/external");
        assertEquals(PrWatchAnswer.CheckState.FAIL, external.state(), "an ERROR status fails");
        assertEquals("https://ci.example.com/build/7", external.link());
        assertEquals("", external.workflow());
        assertEquals(PrWatchAnswer.CheckState.PENDING, check(pr, "ci/pending").state());
        assertEquals("", check(pr, "ci/pending").link(), "a status with no target");
    }

    @Test
    void aMissingPullRequestIsGone() {
        PrWatchAnswer a = GhPrWatch.parse(
                ScriptedCalls.fixture("gh-not-found.json"),
                "gh: Could not resolve to a PullRequest with the number of 999999.");
        assertEquals(PrWatchAnswer.Outcome.GONE, a.outcome());
        assertNull(a.pr());
        assertTrue(a.error().contains("999999"));
    }

    @Test
    void graphqlRateLimitAndOtherErrors() {
        PrWatchAnswer limited = GhPrWatch.parse(
                "{\"data\":null,\"errors\":[{\"type\":\"RATE_LIMITED\",\"message\":\"API rate limit exceeded\"}]}", "");
        assertEquals(PrWatchAnswer.Outcome.PRIMARY_LIMIT, limited.outcome());

        PrWatchAnswer other = GhPrWatch.parse("{\"errors\":[{\"type\":\"FORBIDDEN\",\"message\":\"no\"}]}", "");
        assertEquals(PrWatchAnswer.Outcome.FAILED, other.outcome());
        assertTrue(other.error().contains("FORBIDDEN"), "the errors are the reason when stderr says nothing");

        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                GhPrWatch.parse("", "dial tcp: offline").outcome());
        assertEquals(
                PrWatchAnswer.Outcome.FAILED, GhPrWatch.parse("not json", "").outcome());
        assertEquals(PrWatchAnswer.Outcome.FAILED, GhPrWatch.parse("[1]", "").outcome());
        assertEquals(PrWatchAnswer.Outcome.FAILED, GhPrWatch.parse(null, "").outcome());
    }

    @Test
    void theQueryNamesTheRepositoryFromTheAddressOrLetsGhFillItIn() {
        List<String> pinned = GhPrWatch.args("https://github.example.com/acme/app/pull/12", 12);
        assertEquals("graphql", pinned.get(1));
        assertTrue(pinned.contains("--hostname"));
        assertTrue(pinned.contains("github.example.com"));
        assertTrue(pinned.contains("owner=acme"));
        assertTrue(pinned.contains("name=app"));
        assertTrue(pinned.contains("number=12"));
        assertTrue(pinned.getLast().startsWith("query="));

        List<String> local = GhPrWatch.args(null, 12);
        assertFalse(local.contains("--hostname"));
        assertTrue(local.contains("owner={owner}"));
        assertTrue(local.contains("name={repo}"));
    }

    @Test
    void theQueryAsksNothingThatWrites() {
        assertFalse(GhPrWatch.QUERY.contains("mutation"));
        assertTrue(GhPrWatch.QUERY.startsWith("query("));
    }

    @Test
    void statesMapToOneWord() {
        assertEquals(PrWatchAnswer.CheckState.PENDING, GhPrWatch.runState("QUEUED", ""));
        assertEquals(PrWatchAnswer.CheckState.FAIL, GhPrWatch.runState("COMPLETED", "TIMED_OUT"));
        assertEquals(PrWatchAnswer.CheckState.FAIL, GhPrWatch.runState("COMPLETED", "STARTUP_FAILURE"));
        assertEquals(PrWatchAnswer.CheckState.CANCELLED, GhPrWatch.runState("COMPLETED", "CANCELLED"));
        assertEquals(PrWatchAnswer.CheckState.NEUTRAL, GhPrWatch.runState("COMPLETED", "ACTION_REQUIRED"));
        assertEquals(PrWatchAnswer.CheckState.NEUTRAL, GhPrWatch.runState("COMPLETED", "STALE"));
        assertEquals(PrWatchAnswer.CheckState.PASS, GhPrWatch.statusState("SUCCESS"));
        assertEquals(PrWatchAnswer.CheckState.PENDING, GhPrWatch.statusState("EXPECTED"));
        assertEquals(PrWatchAnswer.CheckState.NEUTRAL, GhPrWatch.statusState("odd"));
        assertEquals(PrWatchAnswer.Access.WRITE, GhPrWatch.access("COLLABORATOR"));
        assertEquals(PrWatchAnswer.Access.NONE, GhPrWatch.access("FIRST_TIME_CONTRIBUTOR"));
        assertEquals(PrWatchAnswer.Access.UNKNOWN, GhPrWatch.access(""));
        assertEquals(PrWatchAnswer.State.MERGED, GhPrWatch.state("MERGED"));
        assertEquals(PrWatchAnswer.Mergeable.UNKNOWN, GhPrWatch.mergeable(""));
    }

    @Test
    void timesAreUtc() {
        assertEquals("2026-12-11T09:05:00Z", GhPrWatch.utc("2026-12-11T09:05:00.000Z"));
        assertEquals("2026-12-11T08:05:00Z", GhPrWatch.utc("2026-12-11T09:05:00+01:00"));
        assertEquals("yesterday", GhPrWatch.utc("yesterday"));
        assertEquals("", GhPrWatch.utc(""));
    }

    @Test
    void ghCliPollsSilentlyInOneCall() {
        ScriptedCalls s = new ScriptedCalls().ok("graphql", ScriptedCalls.fixture("gh-open-failing-bot-review.json"));
        PrWatchAnswer a = GhCli.INSTANCE.prWatch(s, "https://github.com/cli/cli/pull/15293", 15293, new PrWatchMemo());
        assertEquals(PrWatchAnswer.Outcome.OK, a.outcome());
        assertEquals(1, s.calls.size(), "one request per poll");
        assertEquals(1, s.silent.size(), "not written to the transcript");
    }

    @Test
    void ghCliReadsTheAnswerWhateverTheExitCode() {
        ScriptedCalls s = new ScriptedCalls()
                .on(
                        "graphql",
                        new ProcessRunner.Result(
                                1,
                                ScriptedCalls.fixture("gh-not-found.json"),
                                "gh: Could not resolve to a PullRequest"));
        assertEquals(
                PrWatchAnswer.Outcome.GONE,
                GhCli.INSTANCE.prWatch(s, null, 999999, new PrWatchMemo()).outcome());

        ScriptedCalls limit = new ScriptedCalls().fail("graphql", "GraphQL: API rate limit exceeded for user ID 1.");
        assertEquals(
                PrWatchAnswer.Outcome.PRIMARY_LIMIT,
                GhCli.INSTANCE.prWatch(limit, null, 1, new PrWatchMemo()).outcome());

        ScriptedCalls slow = new ScriptedCalls().on("graphql", new ProcessRunner.Result(-1, "", "command timed out"));
        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                GhCli.INSTANCE.prWatch(slow, null, 1, new PrWatchMemo()).outcome());
    }

    @Test
    void theResetIsReadFromRateLimitForFree() {
        String json = "{\"resources\":{\"graphql\":{\"limit\":5000,\"remaining\":0,\"reset\":1797016313}}}";
        ScriptedCalls s = new ScriptedCalls().ok("rate_limit", json);
        assertEquals(1_797_016_313_000L, GhCli.INSTANCE.rateLimitReset(s, "https://github.com/a/b/pull/1"));
        assertTrue(s.calls.getFirst().contains("--hostname github.com"));
        assertEquals(
                1_797_016_313_000L, GhCli.INSTANCE.rateLimitReset(new ScriptedCalls().ok("rate_limit", json), null));
        assertEquals(0, GhCli.INSTANCE.rateLimitReset(new ScriptedCalls().fail("rate_limit", "offline"), null));
        assertEquals(0, GhPrWatch.graphqlReset("{}"));
        assertEquals(0, GhPrWatch.graphqlReset("garbage"));
    }
}
