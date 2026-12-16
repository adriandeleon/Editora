package com.editora.github;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PrFacts}: what a pull request's page says beyond its title, read from {@code gh pr view --json}, from the
 * GraphQL answer Auto-fix's watch reads, and from a GitLab merge request, for the ADE's PR pane.
 */
class PrFactsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String s) throws Exception {
        return MAPPER.readTree(s);
    }

    /** A {@code gh pr view --json} answer, as gh 2.96 prints it (labels with ids and colours, a team request). */
    private static final String GH = """
            {"number":176,"title":"Redesign","body":"## What changes","author":{"login":"ada"},
             "baseRefName":"master","headRefName":"agent/redesign","headRefOid":"ec57f6c","state":"OPEN",
             "url":"https://github.com/o/r/pull/176","additions":973,"deletions":197,"isDraft":false,
             "createdAt":"2026-12-16T18:31:00Z","updatedAt":"2026-12-16T18:31:30Z","changedFiles":11,
             "mergeable":"CONFLICTING","mergeStateStatus":"DIRTY","reviewDecision":"CHANGES_REQUESTED",
             "latestReviews":[{"author":{"login":"lin"},"state":"COMMENTED"},
                              {"author":{"login":"bo"},"state":"CHANGES_REQUESTED"},
                              {"author":{"login":"lin"},"state":"APPROVED"}],
             "reviewRequests":[{"__typename":"User","login":"cy"},{"__typename":"Team","name":"core","slug":"core"}],
             "labels":[{"id":"LA_1","name":"ade","color":"5319e7"},{"id":"LA_2","name":"site","color":"BFD4F2"}],
             "assignees":[{"login":"ada"}],"milestone":{"title":"0.32"},"autoMergeRequest":{"enabledAt":"x"}}
            """;

    @Test
    void ghPrViewAnswerGivesEveryFact() throws Exception {
        PrFacts f = PrFacts.fromGh(json(GH));
        assertEquals("2026-12-16T18:31:00Z", f.createdAt());
        assertEquals("2026-12-16T18:31:30Z", f.updatedAt());
        assertEquals(11, f.changedFiles());
        assertEquals(PrWatchAnswer.Mergeable.CONFLICTING, f.mergeable());
        assertEquals(PrFacts.MergeState.DIRTY, f.mergeState());
        assertEquals(PrFacts.ReviewDecision.CHANGES_REQUESTED, f.reviewDecision());
        assertEquals(
                List.of(
                        new PrFacts.Review("lin", PrFacts.ReviewState.APPROVED),
                        new PrFacts.Review("bo", PrFacts.ReviewState.CHANGES_REQUESTED)),
                f.reviews(),
                "one review per reviewer, the later one winning, in first-seen order");
        assertEquals(List.of("cy", "core"), f.requested(), "a user by login, a team by name");
        assertEquals(List.of("ade", "site"), f.labels());
        assertEquals(List.of("ada"), f.assignees());
        assertEquals("0.32", f.milestone());
        assertTrue(f.autoMerge());
        assertTrue(f.known());
    }

    @Test
    void prViewParserCarriesTheFacts() {
        PrViewParser.PrDetail d = PrViewParser.parse(GH);
        assertNotNull(d);
        assertEquals(11, d.facts().changedFiles());
        assertEquals(PrFacts.MergeState.DIRTY, d.facts().mergeState());
        assertEquals(d.facts(), d.unpinned().facts(), "unpinning keeps the facts");
    }

    /** Every field {@link PrFacts#fromGh} reads is asked of {@code gh pr view}: one left out reads as empty. */
    @Test
    void ghIsAskedForEveryFieldTheFactsRead() {
        for (String field : List.of(
                "createdAt",
                "updatedAt",
                "changedFiles",
                "mergeable",
                "mergeStateStatus",
                "reviewDecision",
                "latestReviews",
                "reviewRequests",
                "labels",
                "assignees",
                "milestone",
                "autoMergeRequest")) {
            assertTrue(List.of(GhCli.viewFields(true).split(",")).contains(field), field);
            assertFalse(List.of(GhCli.viewFields(false).split(",")).contains(field), "only the ADE asks: " + field);
            if (!field.equals("mergeStateStatus")) {
                assertTrue(GhPrWatch.QUERY.contains(field), "Auto-fix's query asks for " + field + " too");
            }
        }
        assertFalse(GhPrWatch.QUERY.contains("mergeStateStatus"), "about 110 ms of every Auto-fix poll");
    }

    /**
     * The merge state made each {@code gh pr view} about 200 ms slower: the IDE's status-bar poll does not ask for the
     * facts, the ADE's PR pane does.
     */
    @Test
    void onlyAReadThatShowsTheFactsAsksForThem() {
        ScriptedCalls plain = new ScriptedCalls().ok("pr view", GH).ok("pr checks", "[]");
        GitHubService.BranchChecks without = GhCli.INSTANCE.branchChecks(plain);
        assertFalse(plain.calls.getFirst().contains("mergeStateStatus"), plain.calls.toString());
        assertNotNull(without.pr());
        ScriptedCalls ade = new ScriptedCalls().ok("pr view", GH).ok("pr checks", "[]");
        GitHubService.BranchChecks with = GhCli.INSTANCE.branchChecks(ade, true);
        assertTrue(ade.calls.getFirst().contains("mergeStateStatus"), ade.calls.toString());
        assertEquals(
                PrFacts.MergeState.DIRTY,
                with.pr() == null ? null : with.pr().facts().mergeState());

        ScriptedCalls byNumber = new ScriptedCalls().ok("pr view 176", GH);
        GhCli.INSTANCE.prView(byNumber, 176);
        GhCli.INSTANCE.prView(byNumber, 176, true);
        assertFalse(byNumber.calls.get(0).contains("mergeStateStatus"));
        assertTrue(byNumber.calls.get(1).contains("mergeStateStatus"));
    }

    @Test
    void graphQlAnswerWithNodesReadsTheSame() throws Exception {
        String graphql = """
                {"data":{"viewer":{"login":"me"},"repository":{"pullRequest":{
                 "number":7,"url":"https://github.com/o/r/pull/7","title":"T","author":{"login":"ada"},
                 "additions":1,"deletions":2,"state":"OPEN","isDraft":false,"headRefName":"h","baseRefName":"main",
                 "headRefOid":"abc","baseRefOid":"def","headRef":{"id":"x"},"mergeable":"MERGEABLE",
                 "updatedAt":"2026-12-16T18:31:30Z","autoMergeRequest":null,"body":"Fixes the parser.",
                 "createdAt":"2026-12-16T18:00:00Z","changedFiles":3,
                 "reviewDecision":"REVIEW_REQUIRED","milestone":null,
                 "labels":{"nodes":[{"name":"bug"}]},"assignees":{"nodes":[]},
                 "reviewRequests":{"nodes":[{"requestedReviewer":{"__typename":"Bot","login":"copilot"}},
                                            {"requestedReviewer":{"__typename":"Team","name":"core"}}]},
                 "latestReviews":{"nodes":[{"author":{"login":"lin"},"state":"APPROVED"}]},
                 "commits":{"nodes":[]},"reviewThreads":{"nodes":[]},"reviews":{"nodes":[]},
                 "comments":{"nodes":[]}}}}}
                """;
        PrWatchAnswer a = GhPrWatch.parse(graphql, "");
        PrWatchAnswer.Pr pr = a.pr();
        assertNotNull(pr);
        assertEquals("Fixes the parser.", pr.body());
        PrFacts f = pr.facts();
        assertEquals(3, f.changedFiles());
        assertEquals(PrFacts.MergeState.UNKNOWN, f.mergeState(), "not asked");
        assertEquals(PrWatchAnswer.Mergeable.MERGEABLE, f.mergeable());
        assertEquals(PrFacts.ReviewDecision.REVIEW_REQUIRED, f.reviewDecision());
        assertEquals(List.of("bug"), f.labels());
        assertEquals(List.of("copilot", "core"), f.requested());
        assertEquals(List.of(new PrFacts.Review("lin", PrFacts.ReviewState.APPROVED)), f.reviews());
        assertFalse(f.autoMerge());
        assertEquals("", f.milestone());
    }

    @Test
    void gitLabMergeRequestReadsItsOwnShape() throws Exception {
        PrFacts f = PrFacts.fromGitLab(json("""
                {"iid":4,"created_at":"2026-12-16T18:00:00.000Z","updated_at":"2026-12-16T19:00:00.000Z",
                 "changes_count":"1000+","has_conflicts":false,"detailed_merge_status":"need_rebase",
                 "labels":["ade","bug"],"assignees":[{"username":"ada"}],"reviewers":[{"username":"lin"}],
                 "milestone":{"title":"0.32"},"merge_when_pipeline_succeeds":true}
                """));
        assertEquals(1000, f.changedFiles(), "GitLab caps its count as a string");
        assertEquals(PrFacts.MergeState.BEHIND, f.mergeState());
        assertEquals(PrWatchAnswer.Mergeable.MERGEABLE, f.mergeable());
        assertEquals(PrFacts.ReviewDecision.NONE, f.reviewDecision(), "approvals are another call");
        assertEquals(List.of("lin"), f.requested());
        assertEquals(List.of("ade", "bug"), f.labels());
        assertEquals(List.of("ada"), f.assignees());
        assertEquals("0.32", f.milestone());
        assertTrue(f.autoMerge());

        PrFacts conflicts =
                PrFacts.fromGitLab(json("{\"has_conflicts\":true,\"detailed_merge_status\":\"mergeable\"}"));
        assertEquals(PrFacts.MergeState.DIRTY, conflicts.mergeState());
        assertEquals(PrWatchAnswer.Mergeable.CONFLICTING, conflicts.mergeable());
        assertEquals(
                PrFacts.MergeState.UNKNOWN,
                PrFacts.fromGitLab(json("{\"detailed_merge_status\":\"checking\"}"))
                        .mergeState());
        assertEquals(PrFacts.MergeState.CLEAN, PrFacts.gitLabMergeState("", "can_be_merged"));
        assertEquals(PrFacts.MergeState.BLOCKED, PrFacts.gitLabMergeState("not_approved", ""));
    }

    @Test
    void gitLabMergeRequestDetailCarriesTheFacts() {
        PrViewParser.PrDetail d = GlabJson.mergeRequest("""
                {"iid":4,"title":"T","description":"D","author":{"username":"ada"},"target_branch":"main",
                 "source_branch":"f","state":"opened","web_url":"u","changes_count":"2","labels":["x"]}
                """);
        assertNotNull(d);
        assertEquals(2, d.facts().changedFiles());
        assertEquals(List.of("x"), d.facts().labels());
        assertEquals(
                List.of("x"),
                GlabJson.mergeRequestFacts("[{\"iid\":4,\"labels\":[\"x\"]}]").labels());
    }

    @Test
    void anAnswerWithoutTheFieldsReadsAsNone() throws Exception {
        assertEquals(PrFacts.NONE, PrFacts.fromGh(null));
        assertEquals(PrFacts.NONE, PrFacts.fromGh(json("[]")));
        assertEquals(PrFacts.NONE, PrFacts.fromGh(json("{\"number\":1,\"title\":\"T\"}")));
        assertEquals(PrFacts.NONE, PrFacts.fromGitLab(json("{\"iid\":1}")));
        assertFalse(PrFacts.NONE.known());
        PrViewParser.PrDetail old = PrViewParser.parse("{\"number\":1,\"title\":\"T\"}");
        assertNotNull(old);
        assertEquals(PrFacts.NONE, old.facts());
    }
}
