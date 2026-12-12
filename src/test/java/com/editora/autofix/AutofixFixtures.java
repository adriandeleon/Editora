package com.editora.autofix;

import java.util.List;

import com.editora.github.Forge;
import com.editora.github.PrWatchAnswer;

/** Pull requests, checks and comments for the Auto-fix tests. */
final class AutofixFixtures {

    private AutofixFixtures() {}

    static PrWatchAnswer.Check check(String name, PrWatchAnswer.CheckState state) {
        return new PrWatchAnswer.Check(name, "CI", state, "https://github.com/o/r/actions/runs/1/job/" + name.length());
    }

    static PrWatchAnswer.Comment comment(String id, String author, String body) {
        return new PrWatchAnswer.Comment(
                id,
                "PRRT_" + id,
                author,
                PrWatchAnswer.Access.WRITE,
                false,
                PrWatchAnswer.Kind.THREAD,
                body,
                "2026-12-11T10:00:00Z",
                "https://github.com/o/r/pull/12#discussion_r" + id,
                "src/main/java/com/example/Foo.java",
                42,
                false,
                false,
                "",
                "");
    }

    static PrWatchAnswer.Pr pr(String head, PrWatchAnswer.State state, boolean autoMerge) {
        return new PrWatchAnswer.Pr(
                Forge.GITHUB,
                12,
                "https://github.com/o/r/pull/12",
                "Fix the parser",
                "me",
                3,
                1,
                state,
                false,
                "agent/fix",
                "main",
                head,
                "9ab01c2aa",
                false,
                PrWatchAnswer.Mergeable.MERGEABLE,
                autoMerge,
                List.of(),
                List.of(),
                "me",
                "2026-12-11T10:00:00Z");
    }

    static PrWatchAnswer.Pr open(String head) {
        return pr(head, PrWatchAnswer.State.OPEN, false);
    }

    static AutofixEvents.ChecksFailed failed(String head, String... names) {
        return new AutofixEvents.ChecksFailed(
                head,
                java.util.Arrays.stream(names)
                        .map(n -> check(n, PrWatchAnswer.CheckState.FAIL))
                        .toList(),
                List.of());
    }
}
