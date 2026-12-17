package com.editora.session;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * What the ADE keeps of a chat for its agent's window tools (docs/ade-ccd-gaps-2026-12-11.md, G7 and G9): whether the
 * user named it by hand ({@code titleSetByUser}: the agent's {@code set_title} then leaves the title alone), how its
 * transcript is shown ({@code transcriptView}: {@link #NORMAL}, {@link #EVERY_STEP} or {@link #SUMMARY}), and the side
 * sessions its agent proposed that the user has neither started nor dismissed ({@code proposals}, at most
 * {@link #MAX_PROPOSALS}, each kept {@link #PROPOSAL_DAYS} days), and the forge issue the session was started from
 * ({@code issue}, null for none: Start from an issue, round-2 idea 10), which its pull request then closes.
 *
 * <p>Optional in the catalog with no schema bump, as {@code autofix} is: an older build drops it on its next write,
 * which costs the user a remembered view, a hand-made title's guard and open proposals. Immutable.
 */
public record SessionExtras(
        boolean titleSetByUser,
        String transcriptView,
        List<Proposal> proposals,
        @Nullable IssueLink issue) {

    /** The transcript as it always was: a tool call is one row, opened by hand. */
    public static final String NORMAL = "normal";

    /** Every tool call opened. */
    public static final String EVERY_STEP = "everyStep";

    /** Each run of tool calls between messages folded into one "N steps" line. */
    public static final String SUMMARY = "summary";

    /** The views, in the order the palette command cycles through them. */
    public static final List<String> VIEWS = List.of(NORMAL, EVERY_STEP, SUMMARY);

    /** At most this many proposals wait on one chat. */
    public static final int MAX_PROPOSALS = 3;

    /** A proposal not started or dismissed goes after this many days. */
    public static final int PROPOSAL_DAYS = 7;

    /** How long a proposal waits, in milliseconds. */
    public static final long PROPOSAL_MILLIS = PROPOSAL_DAYS * 24L * 60 * 60 * 1000;

    /** Nothing kept: the user did not name it, the normal view, no proposals. */
    public static final SessionExtras NONE = new SessionExtras(false, NORMAL, List.of(), null);

    /**
     * The forge issue a session was started from: its {@code number} on the session's repository, its {@code title} and
     * its web address ({@code url}, {@code ""} when not known).
     */
    public record IssueLink(int number, String title, String url) {
        public IssueLink {
            title = title == null ? "" : title;
            url = url == null ? "" : url;
        }
    }

    /**
     * A side session the chat's agent proposed with {@code propose_session}: its own {@code id} (unique in the chat),
     * {@code title}, the {@code brief} its first prompt would be, whether it would run in a new worktree, and when it
     * was proposed (epoch milliseconds).
     */
    public record Proposal(String id, String title, String brief, boolean worktree, long createdAt) {
        public Proposal {
            Objects.requireNonNull(id, "id");
            title = title == null ? "" : title;
            brief = brief == null ? "" : brief;
        }

        /** Whether it has waited past {@link #PROPOSAL_DAYS} days at {@code now}. */
        public boolean expired(long now) {
            return now - createdAt >= PROPOSAL_MILLIS;
        }
    }

    public SessionExtras {
        transcriptView = view(transcriptView);
        proposals = proposals == null ? List.of() : List.copyOf(proposals);
        issue = issue == null || issue.number() <= 0 ? null : issue;
    }

    /** Extras with no issue. */
    public SessionExtras(boolean titleSetByUser, String transcriptView, List<Proposal> proposals) {
        this(titleSetByUser, transcriptView, proposals, null);
    }

    /** {@code name} as a known view, {@link #NORMAL} for anything else. */
    public static String view(@Nullable String name) {
        if (name != null) {
            for (String v : VIEWS) {
                if (v.equalsIgnoreCase(name.strip())) {
                    return v;
                }
            }
        }
        return NORMAL;
    }

    /** Whether there is nothing to keep: the catalog writes no {@code extras} then. */
    public boolean isEmpty() {
        return !titleSetByUser && NORMAL.equals(transcriptView) && proposals.isEmpty() && issue == null;
    }

    /** These with the session started from {@code value} (null: none). */
    public SessionExtras withIssue(@Nullable IssueLink value) {
        return new SessionExtras(titleSetByUser, transcriptView, proposals, value);
    }

    public SessionExtras withTitleSetByUser(boolean value) {
        return new SessionExtras(value, transcriptView, proposals, issue);
    }

    public SessionExtras withTranscriptView(String value) {
        return new SessionExtras(titleSetByUser, value, proposals, issue);
    }

    /** These with {@code p} added after the others. */
    public SessionExtras withProposal(Proposal p) {
        List<Proposal> next = new ArrayList<>(proposals);
        next.add(p);
        return new SessionExtras(titleSetByUser, transcriptView, next, issue);
    }

    /** These without proposal {@code id} (the same when it is not here). */
    public SessionExtras withoutProposal(String id) {
        List<Proposal> next = new ArrayList<>(proposals);
        next.removeIf(p -> p.id().equals(id));
        return next.size() == proposals.size() ? this : new SessionExtras(titleSetByUser, transcriptView, next, issue);
    }

    /** These without the proposals expired at {@code now} (the same when none is). */
    public SessionExtras withoutExpired(long now) {
        if (proposals.isEmpty()) {
            return this; // the common case, once per chat per listing: no copy
        }
        List<Proposal> next = new ArrayList<>(proposals);
        next.removeIf(p -> p.expired(now));
        return next.size() == proposals.size() ? this : new SessionExtras(titleSetByUser, transcriptView, next, issue);
    }

    /** Proposal {@code id}, or null when it is not open here. */
    public @Nullable Proposal proposal(String id) {
        for (Proposal p : proposals) {
            if (p.id().equals(id)) {
                return p;
            }
        }
        return null;
    }
}
