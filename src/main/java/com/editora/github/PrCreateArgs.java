package com.editora.github;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Builds the {@code gh pr create} argument list from the create-PR form fields. The argv <em>decision</em> is
 * pure and unit-tested even though the invocation itself isn't: the body goes to gh's standard input
 * ({@code --body-file -}, {@link #invocation}) — never an argument, where a long description could pass the system's
 * command-line limit — and is always passed, blank too, so {@code gh} never drops into an interactive editor; a
 * blank base is omitted (gh uses the repo's default branch), and {@code --draft}
 * is added only when requested.
 *
 * <p>Reviewers / assignees / labels arrive as raw comma-separated form fields and are emitted as one repeated
 * flag per value ({@code --reviewer a --reviewer b}) rather than one comma-joined flag — gh accepts both, but
 * the repeated form can't be confused by a value that itself contains a comma. Pure.
 */
public final class PrCreateArgs {

    private PrCreateArgs() {}

    /**
     * What the create-PR form asked for, whatever the forge: the title, the description, the base (target) branch
     * ({@code ""}: the repository's default), whether it is a draft, and the raw comma-separated reviewers, assignees
     * and labels.
     */
    public record Request(
            String title, String body, String base, boolean draft, String reviewers, String assignees, String labels) {
        public Request {
            title = title == null ? "" : title;
            body = body == null ? "" : body;
            base = base == null ? "" : base.strip();
            reviewers = reviewers == null ? "" : reviewers;
            assignees = assignees == null ? "" : assignees;
            labels = labels == null ? "" : labels;
        }

        /** The {@code gh pr create} call for this request. */
        public GhInvocation ghInvocation() {
            return invocation(title, body, base, draft, reviewers, assignees, labels);
        }
    }

    /** The {@code gh} sub-args (i.e. without the leading {@code "gh"}) for creating a PR. */
    public static List<String> build(String title, String body, String base, boolean draft) {
        return build(title, body, base, draft, null, null, null);
    }

    /** {@link #build(String, String, String, boolean, String, String, String)} with the body for gh's standard input. */
    public static GhInvocation invocation(
            String title,
            @Nullable String body,
            String base,
            boolean draft,
            @Nullable String reviewers,
            @Nullable String assignees,
            @Nullable String labels) {
        return new GhInvocation(
                build(title, body, base, draft, reviewers, assignees, labels), body == null ? "" : body);
    }

    /**
     * As {@link #build(String, String, String, boolean)}, plus the three people/label fields. Each is a raw
     * comma-separated field straight from the form ({@code null}/blank ⇒ the flag is omitted entirely).
     */
    public static List<String> build(
            String title,
            @Nullable String body,
            String base,
            boolean draft,
            @Nullable String reviewers,
            @Nullable String assignees,
            @Nullable String labels) {
        List<String> args = new ArrayList<>();
        args.add("pr");
        args.add("create");
        args.add("--title");
        args.add(title == null ? "" : title);
        args.add("--body-file"); // the body itself goes to gh's standard input
        args.add("-");
        if (base != null && !base.isBlank()) {
            args.add("--base");
            args.add(base.strip());
        }
        if (draft) {
            args.add("--draft");
        }
        addRepeated(args, "--reviewer", handles(reviewers));
        addRepeated(args, "--assignee", handles(assignees));
        addRepeated(args, "--label", split(labels));
        return args;
    }

    private static void addRepeated(List<String> args, String flag, List<String> values) {
        for (String v : values) {
            args.add(flag);
            args.add(v);
        }
    }

    /**
     * Splits a comma-separated field into trimmed, non-blank, de-duplicated (case-insensitively) values,
     * preserving the order they were typed in.
     */
    static List<String> split(@Nullable String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String v = part.strip();
            if (!v.isEmpty() && seen.add(v.toLowerCase(Locale.ROOT))) {
                out.add(v);
            }
        }
        return out;
    }

    /**
     * {@link #split} for a user/team field, additionally dropping a leading {@code @} that a user naturally
     * types ({@code @octocat} → {@code octocat}) — gh wants the bare handle (or {@code owner/team}) and errors
     * on the {@code @} form. The one exception is the literal {@code @me}, which gh defines as the
     * authenticated user, so it must survive verbatim.
     */
    static List<String> handles(@Nullable String raw) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String v : split(raw)) {
            String handle = v.length() > 1 && v.charAt(0) == '@' && !"@me".equalsIgnoreCase(v) ? v.substring(1) : v;
            // De-duplicated again after the strip: "@a, a" names one person, and gh would be told twice.
            if (seen.add(handle.toLowerCase(Locale.ROOT))) {
                out.add(handle);
            }
        }
        return out;
    }
}
