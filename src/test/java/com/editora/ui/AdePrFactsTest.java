package com.editora.ui;

import java.time.Instant;
import java.util.List;

import com.editora.github.Forge;
import com.editora.github.PrFacts;
import com.editora.github.PrViewParser;
import com.editora.github.PrWatchAnswer;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The words the ADE's PR pane puts under a pull request's state (docs/ade-side-panes.md, "What the pane shows"): who
 * opened it and when, its size, whether it can merge, its reviews and its labels. Pure.
 */
class AdePrFactsTest {

    private static final long NOW = Instant.parse("2026-12-16T20:31:00Z").getEpochSecond();

    static PrFacts facts(PrFacts.MergeState state, PrWatchAnswer.Mergeable mergeable) {
        return new PrFacts(
                "2026-12-16T18:31:00Z",
                "2026-12-16T20:30:00Z",
                11,
                mergeable,
                state,
                PrFacts.ReviewDecision.NONE,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                "",
                false);
    }

    static PrViewParser.PrDetail pr(String state, boolean draft, PrFacts facts) {
        return new PrViewParser.PrDetail(
                176,
                "Redesign",
                "",
                "ada",
                "master",
                "agent/redesign",
                state,
                "https://github.com/o/r/pull/176",
                973,
                197,
                "ec57f6c",
                draft,
                facts);
    }

    private static PrViewParser.PrDetail open(PrFacts.MergeState state) {
        return pr("OPEN", false, facts(state, PrWatchAnswer.Mergeable.UNKNOWN));
    }

    /** The parts as the pane joins them, "a · b · c". */
    private static String joined(String... parts) {
        String out = parts[0];
        for (int i = 1; i < parts.length; i++) {
            out = tr("ade.pr.facts.join", out, parts[i]);
        }
        return out;
    }

    @Test
    void metaSaysWhoOpenedItAndWhen() {
        PrViewParser.PrDetail p = open(PrFacts.MergeState.CLEAN);
        String opened =
                GitLogPanel.relativeDate(Instant.parse("2026-12-16T18:31:00Z").getEpochSecond(), "", NOW);
        String updated =
                GitLogPanel.relativeDate(Instant.parse("2026-12-16T20:30:00Z").getEpochSecond(), "", NOW);
        assertEquals(
                tr("ade.pr.meta.updated", tr("ade.pr.meta.opened", "ada", opened), updated),
                AdePrPane.metaText(p, NOW));
        PrViewParser.PrDetail unread = pr("OPEN", false, PrFacts.NONE);
        assertEquals(tr("ade.pr.meta.openedBy", "ada"), AdePrPane.metaText(unread, NOW), "no time read: the author");
    }

    @Test
    void sizeCountsLinesOnGitHubAndFilesWhenKnown() {
        PrViewParser.PrDetail p = open(PrFacts.MergeState.CLEAN);
        assertEquals(
                tr("ade.pr.facts.join", tr("ade.pr.size.lines", 973, 197), tr("ade.pr.size.files", 11)),
                AdePrPane.sizeText(Forge.GITHUB, p));
        PrViewParser.PrDetail gitLab =
                new PrViewParser.PrDetail(4, "T", "", "ada", "main", "f", "OPEN", "u", 0, 0, "", false, p.facts());
        assertEquals(tr("ade.pr.size.files", 11), AdePrPane.sizeText(Forge.GITLAB, gitLab), "GitLab counts no lines");
        PrViewParser.PrDetail none = pr("OPEN", false, PrFacts.NONE);
        assertEquals(tr("ade.pr.size.lines", 973, 197), AdePrPane.sizeText(Forge.GITHUB, none));
    }

    /** The case in the report: the PR pane said nothing of the conflicts GitHub's page showed in red. */
    @Test
    void conflictsAreSaidInRed() {
        PrViewParser.PrDetail p =
                pr("OPEN", false, facts(PrFacts.MergeState.DIRTY, PrWatchAnswer.Mergeable.CONFLICTING));
        AdePrPane.MergeLine m = AdePrPane.mergeLine(p);
        assertEquals(tr("ade.pr.merge.dirty", "master"), m.text());
        assertEquals("✗", m.glyph(), "a shape of its own, not only a colour (ACC-05)");
        assertEquals("conflict", m.kind());
    }

    @Test
    void eachMergeStateHasItsWords() {
        assertEquals(
                tr("ade.pr.merge.behind", "master"),
                AdePrPane.mergeLine(open(PrFacts.MergeState.BEHIND)).text());
        assertEquals(
                tr("ade.pr.merge.blocked"),
                AdePrPane.mergeLine(open(PrFacts.MergeState.BLOCKED)).text());
        assertEquals(
                tr("ade.pr.merge.unstable"),
                AdePrPane.mergeLine(open(PrFacts.MergeState.UNSTABLE)).text());
        assertEquals(
                tr("ade.pr.merge.clean", "master"),
                AdePrPane.mergeLine(open(PrFacts.MergeState.CLEAN)).text());
        assertEquals(
                "ok", AdePrPane.mergeLine(open(PrFacts.MergeState.HAS_HOOKS)).kind());
        assertEquals(
                tr("ade.pr.merge.checking"),
                AdePrPane.mergeLine(open(PrFacts.MergeState.UNKNOWN)).text());
        assertEquals(
                tr("ade.pr.merge.noConflicts", "master"),
                AdePrPane.mergeLine(
                                pr("OPEN", false, facts(PrFacts.MergeState.UNKNOWN, PrWatchAnswer.Mergeable.MERGEABLE)))
                        .text(),
                "Auto-fix's poll reads mergeable without the state: not \"ready to merge\"");
        assertEquals(
                tr("ade.pr.merge.draft"),
                AdePrPane.mergeLine(
                                pr("OPEN", true, facts(PrFacts.MergeState.BLOCKED, PrWatchAnswer.Mergeable.UNKNOWN)))
                        .text());
    }

    @Test
    void noMergeLineForAClosedOrMergedPullRequestOrOneReadWithoutFacts() {
        assertEquals(
                AdePrPane.MergeLine.NONE,
                AdePrPane.mergeLine(
                        pr("MERGED", false, facts(PrFacts.MergeState.CLEAN, PrWatchAnswer.Mergeable.MERGEABLE))));
        assertEquals(
                AdePrPane.MergeLine.NONE,
                AdePrPane.mergeLine(
                        pr("CLOSED", false, facts(PrFacts.MergeState.DIRTY, PrWatchAnswer.Mergeable.CONFLICTING))));
        assertEquals(AdePrPane.MergeLine.NONE, AdePrPane.mergeLine(pr("OPEN", false, PrFacts.NONE)));
    }

    @Test
    void autoMergeIsSaid() {
        PrFacts f = facts(PrFacts.MergeState.BLOCKED, PrWatchAnswer.Mergeable.MERGEABLE);
        PrFacts armed = new PrFacts(
                f.createdAt(),
                f.updatedAt(),
                11,
                f.mergeable(),
                f.mergeState(),
                f.reviewDecision(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                "",
                true);
        assertEquals(
                tr("ade.pr.merge.autoMerge", tr("ade.pr.merge.blocked")),
                AdePrPane.mergeLine(pr("OPEN", false, armed)).text());
    }

    @Test
    void reviewsSayTheDecisionEachVerdictAndWhoIsAsked() {
        PrFacts f = new PrFacts(
                "",
                "",
                -1,
                PrWatchAnswer.Mergeable.UNKNOWN,
                PrFacts.MergeState.BLOCKED,
                PrFacts.ReviewDecision.CHANGES_REQUESTED,
                List.of(
                        new PrFacts.Review("lin", PrFacts.ReviewState.APPROVED),
                        new PrFacts.Review("bo", PrFacts.ReviewState.CHANGES_REQUESTED),
                        new PrFacts.Review("cy", PrFacts.ReviewState.COMMENTED),
                        new PrFacts.Review("di", PrFacts.ReviewState.DISMISSED)),
                List.of("ed", "core"),
                List.of(),
                List.of(),
                "",
                false);
        String expected = joined(
                tr("ade.pr.review.changesRequested"),
                tr("ade.pr.review.approvedBy", "lin"),
                tr("ade.pr.review.changesBy", "bo"),
                tr("ade.pr.review.commentedBy", "cy"),
                tr("ade.pr.review.waiting", "ed, core"));
        assertEquals(expected, AdePrPane.reviewText(Forge.GITHUB, pr("OPEN", false, f)));
        assertEquals(
                tr("ade.pr.review.none"),
                AdePrPane.reviewText(Forge.GITHUB, open(PrFacts.MergeState.CLEAN)),
                "GitHub with no review to tell of");
        assertEquals("", AdePrPane.reviewText(Forge.GITLAB, open(PrFacts.MergeState.CLEAN)), "GitLab cannot tell");
        assertEquals("", AdePrPane.reviewText(Forge.GITHUB, pr("OPEN", false, PrFacts.NONE)), "nothing read");
    }

    @Test
    void gitLabNamesItsReviewersWithoutSayingTheyWait() {
        PrFacts f = new PrFacts(
                "",
                "",
                -1,
                PrWatchAnswer.Mergeable.MERGEABLE,
                PrFacts.MergeState.CLEAN,
                PrFacts.ReviewDecision.NONE,
                List.of(),
                List.of("lin"),
                List.of(),
                List.of(),
                "",
                false);
        assertEquals(tr("ade.pr.review.reviewers", "lin"), AdePrPane.reviewText(Forge.GITLAB, pr("OPEN", false, f)));
    }

    @Test
    void tagsJoinLabelsAssigneesAndMilestone() {
        PrFacts f = new PrFacts(
                "",
                "",
                -1,
                PrWatchAnswer.Mergeable.UNKNOWN,
                PrFacts.MergeState.UNKNOWN,
                PrFacts.ReviewDecision.NONE,
                List.of(),
                List.of(),
                List.of("ade", "bug"),
                List.of("ada"),
                "0.32",
                false);
        assertEquals(
                tr(
                        "ade.pr.facts.join",
                        tr("ade.pr.facts.join", tr("ade.pr.labels", "ade, bug"), tr("ade.pr.assignees", "ada")),
                        tr("ade.pr.milestone", "0.32")),
                AdePrPane.tagsText(f));
        assertEquals("", AdePrPane.tagsText(PrFacts.NONE));
    }

    /** Auto-fix's poll feeds the pane: its answer keeps the description and the facts. */
    @Test
    void autofixsAnswerKeepsTheDescriptionAndFacts() {
        PrFacts f = facts(PrFacts.MergeState.DIRTY, PrWatchAnswer.Mergeable.CONFLICTING);
        PrWatchAnswer.Pr p = new PrWatchAnswer.Pr(
                Forge.GITHUB,
                176,
                "u",
                "T",
                "ada",
                1,
                2,
                PrWatchAnswer.State.OPEN,
                false,
                "h",
                "master",
                "abc",
                "def",
                false,
                PrWatchAnswer.Mergeable.CONFLICTING,
                false,
                List.of(),
                List.of(),
                "me",
                "",
                "Body.",
                f);
        PrViewParser.PrDetail d = AdePr.statusOf(p).pr();
        assertEquals("Body.", d == null ? null : d.body());
        assertEquals(f, d == null ? null : d.facts());
    }

    /** A pull request that turns from "still working out" to conflicts is a change: the poll starts over. */
    @Test
    void theFingerprintSeesTheMergeStateChange() {
        AdePr.Status checking = new AdePr.Status(open(PrFacts.MergeState.UNKNOWN), List.of(), List.of(), "");
        AdePr.Status dirty = new AdePr.Status(open(PrFacts.MergeState.DIRTY), List.of(), List.of(), "");
        assertNotEquals(checking.fingerprint(), dirty.fingerprint());
    }

    private static PrFacts at(String created, String updated) {
        return new PrFacts(
                created,
                updated,
                -1,
                PrWatchAnswer.Mergeable.UNKNOWN,
                PrFacts.MergeState.UNKNOWN,
                PrFacts.ReviewDecision.NONE,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                "",
                false);
    }

    private static PrViewParser.PrDetail by(String author, PrFacts f) {
        return new PrViewParser.PrDetail(1, "T", "", author, "main", "h", "OPEN", "u", 0, 0, "", false, f);
    }

    @Test
    void metaWithoutAnAuthorOrATime() {
        String opened =
                GitLogPanel.relativeDate(Instant.parse("2026-12-16T18:31:00Z").getEpochSecond(), "", NOW);
        assertEquals(
                tr("ade.pr.meta.openedAt", opened), AdePrPane.metaText(by("", at("2026-12-16T18:31:00Z", "")), NOW));
        assertEquals("", AdePrPane.metaText(by("", PrFacts.NONE), NOW));
        assertEquals(
                tr("ade.pr.meta.opened", "ada", opened),
                AdePrPane.metaText(by("ada", at("2026-12-16T18:31:00Z", "2026-12-16T18:31:00Z")), NOW),
                "never changed since: no \"updated\"");
        assertEquals(
                tr("ade.pr.meta.openedBy", "ada"),
                AdePrPane.metaText(by("ada", at("yesterday", "")), NOW),
                "a time that does not read is left out");
    }

    @Test
    void sizeSpokenSaysLinesInWords() {
        PrViewParser.PrDetail p = open(PrFacts.MergeState.CLEAN);
        assertEquals(
                tr("ade.pr.facts.join", tr("ade.pr.size.spoken", 973, 197), tr("ade.pr.size.files", 11)),
                AdePrPane.sizeSpoken(Forge.GITHUB, p));
        PrViewParser.PrDetail noFiles = pr("OPEN", false, PrFacts.NONE);
        assertEquals(tr("ade.pr.size.spoken", 973, 197), AdePrPane.sizeSpoken(Forge.GITHUB, noFiles));
        PrViewParser.PrDetail gitLab =
                new PrViewParser.PrDetail(4, "T", "", "ada", "main", "f", "OPEN", "u", 5, 0, "", false, PrFacts.NONE);
        assertEquals(tr("ade.pr.size.lines", 5, 0), AdePrPane.sizeText(Forge.GITLAB, gitLab), "GitLab with counts");
        PrViewParser.PrDetail filesOnly = new PrViewParser.PrDetail(
                4,
                "T",
                "",
                "ada",
                "main",
                "f",
                "OPEN",
                "u",
                0,
                0,
                "",
                false,
                facts(PrFacts.MergeState.CLEAN, PrWatchAnswer.Mergeable.MERGEABLE));
        assertEquals(null, AdePrPane.sizeSpoken(Forge.GITLAB, filesOnly), "the words say it");
        assertEquals("", AdePrPane.sizeText(null, by("", PrFacts.NONE)));
        assertEquals(null, AdePrPane.sizeSpoken(null, by("", PrFacts.NONE)));
    }

    @Test
    void conflictsWithNoStateAndADraftStateWithNoFlag() {
        assertEquals(
                "conflict",
                AdePrPane.mergeLine(pr(
                                "OPEN", false, facts(PrFacts.MergeState.UNKNOWN, PrWatchAnswer.Mergeable.CONFLICTING)))
                        .kind());
        assertEquals(
                tr("ade.pr.merge.draft"),
                AdePrPane.mergeLine(pr("OPEN", false, facts(PrFacts.MergeState.DRAFT, PrWatchAnswer.Mergeable.UNKNOWN)))
                        .text());
    }

    @Test
    void eachReviewDecisionHasItsWord() {
        for (PrFacts.ReviewDecision d :
                List.of(PrFacts.ReviewDecision.APPROVED, PrFacts.ReviewDecision.REVIEW_REQUIRED)) {
            PrFacts f = new PrFacts(
                    "",
                    "",
                    -1,
                    PrWatchAnswer.Mergeable.UNKNOWN,
                    PrFacts.MergeState.BLOCKED,
                    d,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    "",
                    false);
            assertEquals(
                    tr(d == PrFacts.ReviewDecision.APPROVED ? "ade.pr.review.approved" : "ade.pr.review.required"),
                    AdePrPane.reviewText(Forge.GITHUB, pr("OPEN", false, f)));
        }
    }

    /** GitLab counts no lines, unless its answer carried some: deletions alone count too. */
    @Test
    void deletionsAloneCountLines() {
        PrViewParser.PrDetail p =
                new PrViewParser.PrDetail(4, "T", "", "ada", "main", "f", "OPEN", "u", 0, 3, "", false, PrFacts.NONE);
        assertEquals(tr("ade.pr.size.lines", 0, 3), AdePrPane.sizeText(Forge.GITLAB, p));
    }

    /** The status pieces around the facts: failures with no words, a draft's fingerprint, odd states, the prompt. */
    @Test
    void statusEdges() {
        assertEquals("git failed", AdePr.Branch.failed(" ").error());
        assertEquals("failed", AdePr.Status.failed("").error());
        assertEquals("boom", AdePr.Status.failed(" boom ").error());
        PrViewParser.PrDetail draft = pr("OPEN", true, PrFacts.NONE);
        assertNotEquals(
                new AdePr.Status(draft, List.of(), List.of(), "").fingerprint(),
                new AdePr.Status(open(PrFacts.MergeState.UNKNOWN), List.of(), List.of(), "").fingerprint());
        assertEquals("Locked", AdePr.stateWord(pr("LOCKED", false, PrFacts.NONE)));
        assertEquals("", AdePr.stateWord(pr("", false, PrFacts.NONE)));
        String bare = AdePr.fixChecksPrompt(null, 3, List.of(), "  ");
        assertEquals(tr("ade.pr.fix.prompt", "#3", ""), bare, "no log: the instruction alone");
        String fenced = AdePr.fixChecksPrompt(null, 3, List.of(), "```x```");
        assertEquals(true, fenced.contains("````"), "a log with a fence gets a longer one");
        assertEquals("a\nb", AdePr.tail(java.util.Arrays.asList("a", " ", "b", ""), 5));
    }
}
