package com.editora.github;

import java.util.List;

import com.editora.github.NotificationListParser.Notification;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A repository's notifications read from GitHub's REST answer, tolerant of what it leaves out. */
public class NotificationListParserTest {

    /** Four threads as GitHub lists them: a pull request, an issue, a check suite without an address, a release. */
    public static final String FOUR = """
            [
              {"id":"101","unread":true,"reason":"review_requested","updated_at":"2026-12-03T10:00:00Z",
               "repository":{"full_name":"o/r","html_url":"https://github.com/o/r"},
               "subject":{"title":"Add the thing","type":"PullRequest",
                          "url":"https://api.github.com/repos/o/r/pulls/7",
                          "latest_comment_url":"https://api.github.com/repos/o/r/issues/comments/1"}},
              {"id":"102","unread":false,"reason":"mention","updated_at":"2026-12-02T10:00:00Z",
               "repository":{"html_url":"https://github.com/o/r"},
               "subject":{"title":"It breaks","type":"Issue","url":"https://api.github.com/repos/o/r/issues/12"}},
              {"id":"103","unread":true,"reason":"ci_activity","updated_at":"2026-12-01T10:00:00Z",
               "repository":{"html_url":"https://github.com/o/r"},
               "subject":{"title":"CI workflow run failed for main branch","type":"CheckSuite","url":null}},
              {"id":"104","unread":true,"reason":"subscribed","updated_at":"2026-11-30T10:00:00Z",
               "repository":{"html_url":"https://github.com/o/r"},
               "subject":{"title":"v1.2.0","type":"Release","url":"https://api.github.com/repos/o/r/releases/987"}}
            ]""";

    @Test
    void readsEachThread() {
        List<Notification> n = NotificationListParser.parse(FOUR);
        assertEquals(
                List.of("101", "102", "103", "104"),
                n.stream().map(Notification::id).toList());

        Notification pr = n.get(0);
        assertTrue(pr.unread());
        assertTrue(pr.isPullRequest());
        assertEquals(7, pr.number());
        assertEquals("Add the thing", pr.title());
        assertEquals("review_requested", pr.reason());
        assertEquals("2026-12-03T10:00:00Z", pr.updatedAt());
        assertEquals("https://github.com/o/r/pull/7", pr.htmlUrl());

        Notification issue = n.get(1);
        assertFalse(issue.unread());
        assertTrue(issue.isIssue());
        assertEquals(12, issue.number());
        assertEquals("https://github.com/o/r/issues/12", issue.htmlUrl());

        Notification ci = n.get(2);
        assertEquals("", ci.apiUrl(), "a null address is no address");
        assertEquals(0, ci.number());
        assertEquals("https://github.com/o/r/actions", ci.htmlUrl(), "a check suite opens the Actions page");

        assertEquals(0, n.get(3).number());
        assertEquals("https://github.com/o/r/releases", n.get(3).htmlUrl(), "a release is named by id, not tag");
    }

    @Test
    void theWebAddressFollowsTheKindOfSubject() {
        assertEquals(
                "https://github.com/o/r/commit/abc123",
                web("Commit", "https://api.github.com/repos/o/r/commits/abc123", "https://github.com/o/r"));
        assertEquals(
                "https://github.com/o/r/discussions/4",
                web("Discussion", "https://api.github.com/repos/o/r/discussions/4", "https://github.com/o/r/"));
        assertEquals("https://github.com/o/r/discussions", web("Discussion", "", "https://github.com/o/r"));
        assertEquals("https://github.com/o/r/actions", web("WorkflowRun", "", "https://github.com/o/r"));
        assertEquals("https://github.com/o/r", web("SomethingNew", "", "https://github.com/o/r"));
        // No repository address: it is worked out from the API address, on github.com and on an Enterprise server.
        assertEquals(
                "https://github.com/o/r/pull/9", web("PullRequest", "https://api.github.com/repos/o/r/pulls/9", ""));
        assertEquals(
                "https://ghe.example.com/o/r/issues/3",
                web("Issue", "https://ghe.example.com/api/v3/repos/o/r/issues/3", ""));
        assertEquals("", web("CheckSuite", "", ""), "nothing known, nothing to open");
    }

    @Test
    void toleratesWhatIsNotAList() {
        assertEquals(List.of(), NotificationListParser.parse(null));
        assertEquals(List.of(), NotificationListParser.parse(""));
        assertEquals(List.of(), NotificationListParser.parse("{\"message\":\"Not Found\"}"));
        assertEquals(List.of(), NotificationListParser.parse("[{"));
        // A thread without a usable id cannot be marked read, so it is left out; a numeric id is read as text.
        List<Notification> n = NotificationListParser.parse(
                "[{\"subject\":{\"title\":\"no id\"}},{\"id\":\"../x\"},{\"id\":55,\"subject\":{\"title\":\"t\"}}]");
        assertEquals(1, n.size());
        assertEquals("55", n.get(0).id());
        assertFalse(n.get(0).unread());
        assertEquals("", n.get(0).htmlUrl());
    }

    @Test
    void theEndpointAsksForUnreadOrAllAndAPage() {
        assertEquals("repos/{owner}/{repo}/notifications?per_page=50", NotificationListParser.endpoint(false, 1));
        assertEquals(
                "repos/{owner}/{repo}/notifications?per_page=50&all=true", NotificationListParser.endpoint(true, 1));
        assertEquals(
                "repos/{owner}/{repo}/notifications?per_page=50&all=true&page=3",
                NotificationListParser.endpoint(true, 3));
    }

    @Test
    void aRefusalForWantOfTheScopeIsToldFromOtherFailures() {
        assertTrue(NotificationListParser.scopeMissing("gh: Not Found (HTTP 404)"));
        assertTrue(
                NotificationListParser.scopeMissing("gh: Resource not accessible by personal access token (HTTP 403)"));
        assertTrue(
                NotificationListParser.scopeMissing(
                        "This API operation needs the \"notifications\" scope. To request it, run:  gh auth refresh -s notifications"));
        assertFalse(NotificationListParser.scopeMissing("HTTP 502: Bad gateway"));
        assertFalse(NotificationListParser.scopeMissing(null));
        assertFalse(
                NotificationListParser.scopeMissing("HTTP 403: Resource protected by organization SAML enforcement"),
                "single sign-on is refused for another reason");
    }

    private static String web(String type, String apiUrl, String repoUrl) {
        return new Notification("1", true, "t", type, apiUrl, "mention", "", repoUrl).htmlUrl();
    }
}
