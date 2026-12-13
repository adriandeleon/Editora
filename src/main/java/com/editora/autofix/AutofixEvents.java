package com.editora.autofix;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.editora.github.PrWatchAnswer;
import org.jspecify.annotations.Nullable;

/**
 * What in a watched pull request wakes its chat (docs/ade-autofix.md, "The events"): a <b>failed check</b>, a
 * <b>merge conflict</b> with the base, or a <b>review comment</b> from someone who can write to the repository. Each
 * poll's snapshot is compared with what was already {@link Handled}, which is kept with the chat so a relaunch fires
 * only what is newer. Pure; unit-tested.
 *
 * <ul>
 *   <li>A check fails at most once per head commit. Failures settle for {@link #SETTLE} after the first, so checks
 *       that fail together come in one event, unless nothing else of the head is still running (D3).
 *   <li>A conflict fires once per (head, base).
 *   <li>Comments settle for {@link #SETTLE} of quiet; a submitted review comes as one batch at once. The signed-in
 *       account's own comments never count (the agent posts as it), nor resolved threads, nor authors {@link Rules}
 *       does not allow (D2).
 *   <li>Cancelled, skipped, neutral and pending checks are never events, nor are ignored checks (D12).
 * </ul>
 */
public final class AutofixEvents {

    /** How long failures, and comments, settle before they fire. */
    public static final Duration SETTLE = Duration.ofMinutes(2);

    private AutofixEvents() {}

    /** Whose review comments wake the chat (Settings' {@code adeAutofixComments}). */
    public enum CommentPolicy {
        /** None. */
        OFF,
        /** People who can write to the repository. */
        WRITE_ACCESS,
        /** People who can write, and apps. */
        WRITE_ACCESS_AND_APPS
    }

    /**
     * What the user set.
     *
     * @param conflicts whether merge conflicts wake the chat
     * @param comments whose comments do
     * @param ignoredChecks check names (globs, {@code *} and {@code ?}, case ignored) never acted on
     */
    public record Rules(boolean conflicts, CommentPolicy comments, List<String> ignoredChecks) {

        public static final Rules DEFAULT = new Rules(true, CommentPolicy.WRITE_ACCESS, List.of());

        public Rules {
            ignoredChecks = List.copyOf(ignoredChecks);
        }
    }

    /**
     * What Auto-fix has already acted on, kept with the chat.
     *
     * @param checksHead the head whose failures were handled
     * @param checkNames the checks of {@code checksHead} handled
     * @param conflictHead the head of the last conflict handled
     * @param conflictBase its base
     * @param commentId the newest comment handled ({@link PrWatchAnswer.Comment#id})
     * @param commentAt its time (ISO-8601)
     */
    public record Handled(
            String checksHead,
            List<String> checkNames,
            String conflictHead,
            String conflictBase,
            String commentId,
            String commentAt) {

        public static final Handled NONE = new Handled("", List.of(), "", "", "", "");

        public Handled {
            checkNames = List.copyOf(checkNames);
        }

        /** Handled as of turning the switch on: what is there now is not news, only what comes after it. */
        public static Handled baseline(PrWatchAnswer.Pr pr) {
            Comment newest = null;
            for (PrWatchAnswer.Comment c : pr.comments()) {
                Comment k = new Comment(c.at(), c.id());
                if (newest == null || k.compareTo(newest) > 0) {
                    newest = k;
                }
            }
            return new Handled(
                    "", List.of(), "", "", newest == null ? "" : newest.id(), newest == null ? "" : newest.at());
        }
    }

    /**
     * When settling started, which is not kept with the chat: after a relaunch, what is pending settles again.
     *
     * @param failHead the head whose new failures are settling, {@code ""} when none
     * @param failSeenAt when they were first seen (epoch milliseconds)
     * @param commentKey the newest new comment seen, {@code ""} when none
     * @param commentSeenAt when it was first seen
     */
    public record Clock(String failHead, long failSeenAt, String commentKey, long commentSeenAt) {
        public static final Clock NONE = new Clock("", 0, "", 0);
    }

    /** One thing that wakes the chat. */
    public sealed interface Event permits ChecksFailed, Conflict, Comments {}

    /**
     * Checks of {@code head} failed.
     *
     * @param failed the newly failed checks, one per name
     * @param pending the names of the head's checks still running
     */
    public record ChecksFailed(String head, List<PrWatchAnswer.Check> failed, List<String> pending) implements Event {
        public ChecksFailed {
            failed = List.copyOf(failed);
            pending = List.copyOf(pending);
        }
    }

    /** The head conflicts with {@code baseBranch}, now at {@code base}. */
    public record Conflict(String head, String base, String baseBranch) implements Event {}

    /**
     * New review comments, oldest first.
     *
     * @param upToId the newest comment this event covers, empty reviews included
     * @param upToAt its time
     */
    public record Comments(List<PrWatchAnswer.Comment> comments, String upToId, String upToAt) implements Event {
        public Comments {
            comments = List.copyOf(comments);
        }
    }

    /**
     * What one snapshot gives.
     *
     * @param ready the events to fire now, in the order checks, conflict, comments
     * @param clock the settling clock to keep for the next snapshot
     * @param settlesAt when an event now settling becomes ready (epoch milliseconds), {@code 0} when none is
     */
    public record Result(List<Event> ready, Clock clock, long settlesAt) {
        public Result {
            ready = List.copyOf(ready);
        }
    }

    /** The events {@code pr} holds that {@code handled} does not, at {@code now}. */
    public static Result diff(PrWatchAnswer.Pr pr, Handled handled, Clock clock, Rules rules, long now) {
        if (!pr.open()) {
            return new Result(List.of(), Clock.NONE, 0);
        }
        List<Event> ready = new ArrayList<>();
        long settlesAt = 0;
        String failHead = "";
        long failSeenAt = 0;
        List<PrWatchAnswer.Check> failed = newFailures(pr, handled, rules);
        if (!failed.isEmpty()) {
            failHead = pr.head();
            failSeenAt = pr.head().equals(clock.failHead()) ? clock.failSeenAt() : now;
            List<String> pending = pendingNames(pr, rules);
            long at = failSeenAt + SETTLE.toMillis();
            if (pending.isEmpty() || now >= at) {
                ready.add(new ChecksFailed(pr.head(), failed, pending));
            } else {
                settlesAt = at;
            }
        }
        if (rules.conflicts()
                && pr.mergeable() == PrWatchAnswer.Mergeable.CONFLICTING
                && !(pr.head().equals(handled.conflictHead()) && pr.base().equals(handled.conflictBase()))) {
            ready.add(new Conflict(pr.head(), pr.base(), pr.baseBranch()));
        }
        String commentKey = "";
        long commentSeenAt = 0;
        List<PrWatchAnswer.Comment> fresh = newComments(pr, handled, rules);
        List<PrWatchAnswer.Comment> worded =
                fresh.stream().filter(c -> !c.body().isBlank()).toList();
        if (!worded.isEmpty()) {
            PrWatchAnswer.Comment newest = fresh.getLast();
            commentKey = newest.id();
            commentSeenAt = commentKey.equals(clock.commentKey()) ? clock.commentSeenAt() : now;
            boolean review = fresh.stream().anyMatch(c -> c.kind() == PrWatchAnswer.Kind.REVIEW);
            long at = commentSeenAt + SETTLE.toMillis();
            if (review || now >= at) {
                ready.add(new Comments(worded, newest.id(), newest.at()));
            } else {
                settlesAt = settlesAt == 0 ? at : Math.min(settlesAt, at);
            }
        }
        return new Result(ready, new Clock(failHead, failSeenAt, commentKey, commentSeenAt), settlesAt);
    }

    /** {@code handled} with {@code fired} added: called when they reach the chat. */
    public static Handled handled(Handled handled, List<Event> fired) {
        Handled h = handled;
        for (Event e : fired) {
            h = switch (e) {
                case ChecksFailed f -> {
                    Set<String> names = new LinkedHashSet<>();
                    if (f.head().equals(h.checksHead())) {
                        names.addAll(h.checkNames());
                    }
                    f.failed().forEach(c -> names.add(c.name()));
                    yield new Handled(
                            f.head(),
                            List.copyOf(names),
                            h.conflictHead(),
                            h.conflictBase(),
                            h.commentId(),
                            h.commentAt());
                }
                case Conflict c ->
                    new Handled(h.checksHead(), h.checkNames(), c.head(), c.base(), h.commentId(), h.commentAt());
                case Comments c -> {
                    Comment up = new Comment(c.upToAt(), c.upToId());
                    boolean newer =
                            h.commentId().isEmpty() || up.compareTo(new Comment(h.commentAt(), h.commentId())) > 0;
                    yield newer
                            ? new Handled(
                                    h.checksHead(),
                                    h.checkNames(),
                                    h.conflictHead(),
                                    h.conflictBase(),
                                    c.upToId(),
                                    c.upToAt())
                            : h;
                }
            };
        }
        return h;
    }

    /**
     * The events of {@code held} still true in {@code latest}: a failure on a head that has since moved is gone, a
     * check that passes on a re-run is gone, and so is a conflict that cleared or whose head or base moved. Comments
     * stay until handled. Nothing is left when the pull request is no longer open.
     */
    public static List<Event> fresh(List<Event> held, PrWatchAnswer.Pr latest) {
        if (!latest.open()) {
            return List.of();
        }
        List<Event> out = new ArrayList<>();
        for (Event e : held) {
            switch (e) {
                case ChecksFailed f -> {
                    if (!f.head().equals(latest.head())) {
                        continue;
                    }
                    Set<String> stillFailing = new LinkedHashSet<>();
                    latest.checks().stream()
                            .filter(c -> c.state() == PrWatchAnswer.CheckState.FAIL)
                            .forEach(c -> stillFailing.add(c.name()));
                    List<PrWatchAnswer.Check> kept = f.failed().stream()
                            .filter(c -> stillFailing.contains(c.name()))
                            .toList();
                    if (!kept.isEmpty()) {
                        out.add(new ChecksFailed(f.head(), kept, pendingNames(latest, Rules.DEFAULT)));
                    }
                }
                case Conflict c -> {
                    if (latest.mergeable() == PrWatchAnswer.Mergeable.CONFLICTING
                            && c.head().equals(latest.head())
                            && c.base().equals(latest.base())) {
                        out.add(c);
                    }
                }
                case Comments c -> out.add(c);
            }
        }
        return out;
    }

    /** Whether comment {@code c} may wake the chat under {@code rules}, {@code viewer} being the signed-in login. */
    public static boolean counts(PrWatchAnswer.Comment c, Rules rules, String viewer) {
        if (c.resolved() || rules.comments() == CommentPolicy.OFF || c.author().equalsIgnoreCase(viewer)) {
            return false;
        }
        if (c.app()) {
            return rules.comments() == CommentPolicy.WRITE_ACCESS_AND_APPS;
        }
        return c.access() == PrWatchAnswer.Access.WRITE;
    }

    /** Whether check {@code name} matches one of {@code globs} ({@code *}, {@code ?}; case ignored). */
    public static boolean ignored(String name, List<String> globs) {
        for (String g : globs) {
            if (!g.isBlank() && glob(g.strip().toLowerCase(Locale.ROOT), name.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static boolean glob(String pattern, String text) {
        int p = 0;
        int t = 0;
        int star = -1;
        int mark = 0;
        while (t < text.length()) {
            if (p < pattern.length() && (pattern.charAt(p) == '?' || pattern.charAt(p) == text.charAt(t))) {
                p++;
                t++;
            } else if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                mark = t;
            } else if (star >= 0) {
                p = star + 1;
                t = ++mark;
            } else {
                return false;
            }
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') {
            p++;
        }
        return p == pattern.length();
    }

    /** The head's failed checks not ignored and not handled, one per name. */
    private static List<PrWatchAnswer.Check> newFailures(PrWatchAnswer.Pr pr, Handled handled, Rules rules) {
        Set<String> done = pr.head().equals(handled.checksHead()) ? Set.copyOf(handled.checkNames()) : Set.of();
        Map<String, PrWatchAnswer.Check> out = new LinkedHashMap<>();
        for (PrWatchAnswer.Check c : pr.checks()) {
            if (c.state() == PrWatchAnswer.CheckState.FAIL
                    && !done.contains(c.name())
                    && !ignored(c.name(), rules.ignoredChecks())) {
                out.putIfAbsent(c.name(), c);
            }
        }
        return List.copyOf(out.values());
    }

    private static List<String> pendingNames(PrWatchAnswer.Pr pr, Rules rules) {
        Set<String> out = new LinkedHashSet<>();
        for (PrWatchAnswer.Check c : pr.checks()) {
            if (c.state() == PrWatchAnswer.CheckState.PENDING && !ignored(c.name(), rules.ignoredChecks())) {
                out.add(c.name());
            }
        }
        return List.copyOf(out);
    }

    /** The comments that count and are newer than the last handled, oldest first. */
    private static List<PrWatchAnswer.Comment> newComments(PrWatchAnswer.Pr pr, Handled handled, Rules rules) {
        @Nullable
        Comment mark = handled.commentId().isEmpty() ? null : new Comment(handled.commentAt(), handled.commentId());
        List<PrWatchAnswer.Comment> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (PrWatchAnswer.Comment c : pr.comments()) {
            if (counts(c, rules, pr.viewer())
                    && (mark == null || new Comment(c.at(), c.id()).compareTo(mark) > 0)
                    && seen.add(c.id())) {
                out.add(c);
            }
        }
        out.sort(Comparator.comparing((PrWatchAnswer.Comment c) -> new Comment(c.at(), c.id())));
        return out;
    }

    /** A comment's place in time: its time, then its id, so two at the same second still order. */
    record Comment(String at, String id) implements Comparable<Comment> {
        @Override
        public int compareTo(Comment o) {
            int byTime = instant(at).compareTo(instant(o.at));
            return byTime != 0 ? byTime : id.compareTo(o.id);
        }

        private static Instant instant(String at) {
            try {
                return Instant.parse(at);
            } catch (RuntimeException notIso) {
                return Instant.EPOCH;
            }
        }
    }
}
