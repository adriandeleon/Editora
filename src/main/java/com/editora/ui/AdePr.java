package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.github.ChecksParser;
import com.editora.github.ChecksPoll;
import com.editora.github.Forge;
import com.editora.github.PrDraft;
import com.editora.github.PrThreads;
import com.editora.github.PrViewParser;
import com.editora.github.PrWatchAnswer;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE knows of a chat's branch and pull request (docs/ade-side-panes.md, "The PR pane"), and the decisions
 * made from it: the Open PR draft, the Fix checks prompt, the banner's line, when to ask the forge again. Pure — the
 * values come from git and the Forge layer through {@link AdePrHost}.
 */
final class AdePr {

    private AdePr() {}

    /**
     * The chat's branch against its base, as git reads it in the chat's folder.
     *
     * @param top the repository's top folder (review comments name files relative to it); null when not read
     * @param name the branch checked out ({@code ""}: none, or a detached HEAD)
     * @param base the branch it is compared with ({@code ""}: none known)
     * @param ahead commits the branch has that the base does not
     * @param behind commits the base has that the branch does not
     * @param upstream the branch's upstream ({@code origin/agent/x}; {@code ""}: not pushed yet)
     * @param unpushed commits the upstream does not have yet (0 with no upstream)
     * @param remote the remote a push goes to ({@code ""}: the repository has none)
     * @param error why git could not tell ({@code ""} when it could)
     * @param head the commit the branch points at, a full hash ({@code ""}: not read); the PR pane reads the branch's
     *     commits again when it moves (T10 of docs/ade-ide-tools.md)
     * @param baseRef the ref {@code base} was compared as ({@code main}, else {@code origin/main}; {@code ""}: none)
     */
    record Branch(
            @Nullable Path top,
            String name,
            String base,
            int ahead,
            int behind,
            String upstream,
            int unpushed,
            String remote,
            String error,
            String head,
            String baseRef) {

        /** A branch whose head and base ref were not read. */
        Branch(
                @Nullable Path top,
                String name,
                String base,
                int ahead,
                int behind,
                String upstream,
                int unpushed,
                String remote,
                String error) {
            this(top, name, base, ahead, behind, upstream, unpushed, remote, error, "", "");
        }

        static Branch failed(String error) {
            return new Branch(null, "", "", 0, 0, "", 0, "", error == null || error.isBlank() ? "git failed" : error);
        }

        /** Whether the branch is on the remote with every commit: nothing to push. */
        boolean pushed() {
            return !upstream.isBlank() && unpushed == 0;
        }

        /** Whether a pull request can come from it: a branch that is not its own base. */
        boolean named() {
            return !name.isBlank() && !name.startsWith("(") && !name.equals(base);
        }
    }

    /** Why no pull request can be opened or read here. */
    enum Problem {
        /** Nothing is missing. */
        NONE,
        /** The folder is in no Git repository. */
        NO_REPO,
        /** The repository has no remote to push to. */
        NO_REMOTE,
        /** No remote is on a forge Editora speaks to, or that forge's support is off in Settings. */
        NO_FORGE,
        /** The forge's client ({@code gh}, {@code glab}) is not installed. */
        NO_CLIENT,
        /** The client is installed but not signed in. */
        NO_AUTH
    }

    /**
     * Which forge the chat's repository is on, and whether its client can be asked.
     *
     * @param forge the forge (null with {@link Problem#NO_REPO}, {@link Problem#NO_REMOTE}, {@link Problem#NO_FORGE})
     * @param problem what is missing, or {@link Problem#NONE}
     * @param detail what to say beyond the problem (the forge turned off, the client's own words); may be empty
     */
    record Where(@Nullable Forge forge, Problem problem, String detail) {
        static Where on(Forge forge) {
            return new Where(forge, Problem.NONE, "");
        }

        boolean ready() {
            return forge != null && problem == Problem.NONE;
        }
    }

    /**
     * A pull request as the forge last answered.
     *
     * @param pr its detail; null when the branch has none (or the forge could not tell: then {@code error})
     * @param runs its checks
     * @param threads its review threads; empty when not read
     * @param error why the forge could not answer ({@code ""} when it could)
     */
    record Status(
            PrViewParser.@Nullable PrDetail pr,
            List<ChecksParser.CheckRun> runs,
            List<PrThreads.Thread> threads,
            String error) {
        static final Status NONE = new Status(null, List.of(), List.of(), "");

        Status {
            runs = List.copyOf(runs);
            threads = List.copyOf(threads);
        }

        static Status failed(String error) {
            return new Status(null, List.of(), List.of(), error == null || error.isBlank() ? "failed" : error.strip());
        }

        ChecksParser.ChecksSummary summary() {
            return ChecksParser.ChecksSummary.of(runs);
        }

        /** The checks that failed or were cancelled, in the forge's order. */
        List<ChecksParser.CheckRun> failing() {
            List<ChecksParser.CheckRun> out = new ArrayList<>();
            for (ChecksParser.CheckRun r : runs) {
                String b = r.bucket() == null ? "" : r.bucket().toLowerCase(Locale.ROOT);
                if (b.equals("fail") || b.equals("cancel")) {
                    out.add(r);
                }
            }
            return out;
        }

        /**
         * What a poll compares: the state (a draft too), the head, whether it can merge, what its reviews add up to
         * and the checks' buckets. GitHub works mergeability out lazily, so a first UNKNOWN that turns into conflicts
         * is a change and the poll starts over.
         */
        String fingerprint() {
            PrViewParser.PrDetail p = pr;
            StringBuilder s = new StringBuilder();
            if (p != null) {
                s.append(p.number())
                        .append('|')
                        .append(p.state())
                        .append(p.draft() ? "|draft" : "")
                        .append('|')
                        .append(p.headRefOid())
                        .append('|')
                        .append(p.facts().mergeState())
                        .append('|')
                        .append(p.facts().reviewDecision());
            }
            for (ChecksParser.CheckRun r : runs) {
                s.append('|').append(r.name()).append('=').append(r.bucket());
            }
            return s.toString();
        }
    }

    /** The forge's states as {@link PrViewParser.PrDetail#state} spells them (GitLab's are mapped to these). */
    static boolean merged(PrViewParser.@Nullable PrDetail pr) {
        return pr != null && "MERGED".equalsIgnoreCase(pr.state());
    }

    static boolean open(PrViewParser.@Nullable PrDetail pr) {
        return pr != null && "OPEN".equalsIgnoreCase(pr.state());
    }

    /** The state as a word to show: Open, Draft, Merged, Closed. */
    static String stateWord(PrViewParser.PrDetail pr) {
        String s = pr.state() == null ? "" : pr.state().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "OPEN" -> tr("ade.pr.state.open");
            case "MERGED" -> tr("ade.pr.state.merged");
            case "CLOSED" -> tr("ade.pr.state.closed");
            default -> s.isEmpty() ? "" : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
        };
    }

    /** "#12" on GitHub, "!12" on GitLab. */
    static String mark(@Nullable Forge forge, int number) {
        return (forge == null ? "#" : forge.numberMark()) + number;
    }

    /** The checks as one line, "2 passed, 1 failed, 3 pending"; {@code ""} with none. */
    static String checksLine(Status s) {
        if (s.runs().isEmpty()) {
            return "";
        }
        ChecksParser.ChecksSummary sum = s.summary();
        return tr("github.checks.summary", sum.pass(), sum.fail(), sum.pending(), sum.skipped());
    }

    /** What the banner over the transcript says: "PR #12 · Open · 2 passed, 1 failed". */
    static String bannerLine(@Nullable Forge forge, Status s) {
        PrViewParser.PrDetail pr = s.pr();
        if (pr == null) {
            return "";
        }
        String checks = checksLine(s);
        String head = tr("ade.pr.banner", mark(forge, pr.number()), stateWord(pr));
        return checks.isEmpty() ? head : tr("ade.pr.banner.checks", head, checks);
    }

    /**
     * The pull request Open PR drafts for {@code record}: the chat's title (else its branch, humanised) and its last
     * recap, for the user to edit before anything is sent; a chat started from an issue ends it with {@code Closes #12}
     * (round-2 idea 10), which GitHub and GitLab both read.
     */
    static PrDraft.Draft draft(SessionRecord record, Branch branch) {
        String title = record.title().isBlank()
                ? PrDraft.humanise(branch.name())
                : record.title().strip();
        int nl = title.indexOf('\n');
        if (nl >= 0) {
            title = title.substring(0, nl).strip();
        }
        String recap = record.lastRecap();
        String body = recap == null ? "" : recap.strip();
        com.editora.session.SessionExtras.IssueLink issue = record.extras().issue();
        return new PrDraft.Draft(title, issue == null ? body : AdeIssues.withCloses(body, issue.number()));
    }

    /** At most this many lines of a failed check's log go into the Fix checks prompt. */
    static final int EXCERPT_LINES = 60;

    /** At most this many failing checks' logs are fetched for one prompt. */
    static final int MAX_LOGS = 2;

    /**
     * The Fix checks prompt: the failing checks by name, then the end of their log as the forge gave it, in a fence.
     * It goes in the composer and is never sent by itself.
     */
    static String fixChecksPrompt(@Nullable Forge forge, int number, List<ChecksParser.CheckRun> failing, String log) {
        Set<String> names = new LinkedHashSet<>();
        for (ChecksParser.CheckRun r : failing) {
            names.add(r.name());
        }
        StringBuilder out = new StringBuilder(tr("ade.pr.fix.prompt", mark(forge, number), String.join(", ", names)));
        String excerpt = log == null ? "" : log.strip();
        if (!excerpt.isEmpty()) {
            String fence = excerpt.contains("```") ? "````" : "```";
            out.append("\n\n")
                    .append(tr("ade.pr.fix.log", forge == null ? "" : forge.displayName()))
                    .append('\n')
                    .append(fence)
                    .append('\n')
                    .append(excerpt)
                    .append('\n')
                    .append(fence);
        }
        return out.toString();
    }

    /** The last {@code max} non-blank lines of {@code lines}, joined. */
    static String tail(List<String> lines, int max) {
        List<String> kept = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0 && kept.size() < max; i--) {
            String l = lines.get(i);
            if (l != null && !l.isBlank()) {
                kept.add(0, l.stripTrailing());
            }
        }
        return String.join("\n", kept);
    }

    private static final Pattern NUMBER = Pattern.compile("/(?:pull|merge_requests)/(\\d{1,9})(?:\\b|/|$)");

    /**
     * The number of the pull request a create call printed: its address is the last line of {@code gh pr create}'s
     * and {@code glab mr create}'s output. 0 when none can be read.
     */
    static int numberFrom(@Nullable String out) {
        if (out == null) {
            return 0;
        }
        int found = 0;
        Matcher m = NUMBER.matcher(out);
        while (m.find()) {
            found = Integer.parseInt(m.group(1));
        }
        return found;
    }

    /**
     * When to ask the forge again, in milliseconds, after the {@code attempt}-th answer with no change; -1: not again
     * (no pull request, merged or closed, or asked {@link ChecksPoll#MAX_ATTEMPTS} times with nothing new). The waits
     * are the IDE's status-bar checks poll ({@link ChecksPoll#delaySeconds}): 15 s, 30 s, 1 min, 2 min, then 5 min.
     */
    static long nextPollMillis(Status s, int attempt) {
        if (!open(s.pr()) || attempt >= ChecksPoll.MAX_ATTEMPTS) {
            return -1;
        }
        return ChecksPoll.delaySeconds(attempt) * 1000L;
    }

    /**
     * What Auto-fix's watch read of a pull request, as the PR pane and the banner show a status: its detail, its checks
     * in gh's buckets, and its review threads (a thread's comments, oldest first). The watch reads only the last few
     * comments of a thread. Pure.
     */
    static Status statusOf(PrWatchAnswer.Pr p) {
        PrViewParser.PrDetail detail = new PrViewParser.PrDetail(
                p.number(),
                p.title(),
                p.body(),
                p.author(),
                p.baseBranch(),
                p.headBranch(),
                p.state().name(),
                p.url(),
                p.additions(),
                p.deletions(),
                p.head(),
                p.draft(),
                p.facts());
        List<ChecksParser.CheckRun> runs = new ArrayList<>();
        for (PrWatchAnswer.Check c : p.checks()) {
            runs.add(new ChecksParser.CheckRun(c.name(), c.workflow(), bucket(c.state()), c.link()));
        }
        java.util.Map<String, List<PrWatchAnswer.Comment>> byThread = new java.util.LinkedHashMap<>();
        for (PrWatchAnswer.Comment c : p.comments()) {
            if (c.kind() == PrWatchAnswer.Kind.THREAD && !c.threadId().isEmpty()) {
                byThread.computeIfAbsent(c.threadId(), k -> new ArrayList<>()).add(c);
            }
        }
        List<PrThreads.Thread> threads = new ArrayList<>();
        for (java.util.Map.Entry<String, List<PrWatchAnswer.Comment>> e : byThread.entrySet()) {
            List<PrWatchAnswer.Comment> cs = e.getValue();
            PrWatchAnswer.Comment first = cs.get(0);
            List<PrThreads.Comment> comments = new ArrayList<>();
            for (PrWatchAnswer.Comment c : cs) {
                comments.add(new PrThreads.Comment(c.author(), c.body(), c.at(), c.url()));
            }
            int line = first.outdated() ? 0 : first.line();
            threads.add(new PrThreads.Thread(
                    e.getKey(),
                    first.path(),
                    false,
                    line,
                    line,
                    first.resolved(),
                    first.outdated(),
                    comments,
                    first.line()));
        }
        return new Status(detail, runs, threads, "");
    }

    /** A watched check's state as gh's bucket ({@link ChecksParser.CheckRun#bucket}): neutral passes, as gh says. */
    static String bucket(PrWatchAnswer.CheckState state) {
        return switch (state) {
            case PASS, NEUTRAL -> "pass";
            case FAIL -> "fail";
            case PENDING -> "pending";
            case CANCELLED -> "cancel";
            case SKIPPED -> "skipping";
        };
    }

    /** What to say for {@code where}'s problem, or {@code ""} with none. */
    static String problemText(Where where) {
        Forge f = where.forge();
        String detail = where.detail() == null ? "" : where.detail().strip();
        String text = switch (where.problem()) {
            case NONE -> "";
            case NO_REPO -> tr("ade.pr.problem.noRepo");
            case NO_REMOTE -> tr("ade.pr.problem.noRemote");
            case NO_FORGE -> detail.isEmpty() ? tr("ade.pr.problem.noForge") : detail;
            case NO_CLIENT -> tr("ade.pr.problem.noClient", f == null ? "gh" : f.command());
            case NO_AUTH ->
                tr(
                        "ade.pr.problem.noAuth",
                        f == null ? "gh" : f.command(),
                        f == null ? "gh auth login" : String.join(" ", f.cli().loginCommand()));
        };
        return where.problem() == Problem.NO_FORGE || detail.isEmpty() ? text : text + " " + detail;
    }
}
