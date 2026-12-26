package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Whether a test fails on the code before the change, and why (O5, docs/design/ade/objectives.md): the answer a
 * regression test owes (AGENTS.md: a fix ships a test that fails before it). Editora runs the test class a criterion
 * names on its objective's base, the files before its first turn, with only that test's file as it is now; this is
 * what the run showed. Pure.
 *
 * <p>The point is the reason, which the CI check ({@code scripts/ci/FailBefore.java}) does not tell apart: a test that
 * fails on an assertion shows the bug; one that throws something else (a {@code NullPointerException} in its own
 * set-up) may show nothing; one that does not compile against the old code (it calls what the change adds) cannot
 * show anything, and is inconclusive as in CI.
 *
 * @param result what the run showed
 * @param reason in short: the exception type of the first failure when it threw ({@code NullPointerException}), the
 *     file that did not compile; empty when there is none. A type or a file name, never a message
 * @param base the base's tree it ran on, abbreviated
 * @param test the test class it ran, as the criterion names it ({@code ParserTest}, or qualified)
 */
public record FailBefore(Result result, String reason, String base, String test) {

    /** Longest reason kept, in characters. */
    public static final int MAX_REASON = 120;

    /** What running a test on the code before the change showed. */
    public enum Result {
        /** At least one test failed on an assertion: it shows what the change fixes. */
        FAILS_ASSERTION,
        /** Tests failed, none on an assertion: each threw something else, which may not be the bug. */
        FAILS_ERROR,
        /** The test does not compile against the old code (it uses what the change adds): it cannot tell. */
        DOES_NOT_COMPILE,
        /** Every test of it passed on the old code: it does not show the change. */
        PASSES,
        /** The build failed before any test ran, or no test ran: nothing is known. */
        NOT_RUN;

        static Result parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's result: nothing is known
                }
            }
            return NOT_RUN;
        }

        /** Whether the test failed on the old code, for whatever reason. */
        public boolean failed() {
            return this == FAILS_ASSERTION || this == FAILS_ERROR;
        }
    }

    public FailBefore {
        Objects.requireNonNull(result, "result");
        reason = cut(Objects.requireNonNull(reason, "reason").strip().replaceAll("\\s+", " "), MAX_REASON);
        base = Objects.requireNonNull(base, "base").strip();
        test = Objects.requireNonNull(test, "test").strip();
    }

    /** Whether it ran the class {@code check} names: the same name, or the one's simple name the other's. */
    public boolean ran(String check) {
        return test.equals(check) || test.endsWith("." + check) || check.endsWith("." + test);
    }

    /** The newest run on the base of the test {@code check} names among {@code evidence}; null for none. */
    public static @Nullable FailBefore newest(List<Evidence> evidence, String check) {
        FailBefore newest = null;
        long at = Long.MIN_VALUE;
        for (Evidence e : evidence) {
            FailBefore before = e.failBefore();
            if (before != null && !check.isEmpty() && before.ran(check) && e.finishedAt() >= at) {
                newest = before;
                at = e.finishedAt();
            }
        }
        return newest;
    }

    /** {@code name}'s result, read back: an unknown one is {@link Result#NOT_RUN}. */
    public static Result result(@Nullable String name) {
        return Result.parse(name);
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    /**
     * One test of the run, as its report gave it.
     *
     * @param failed whether it failed on an assertion ({@code <failure>} in a JUnit report)
     * @param errored whether it threw something else ({@code <error>})
     * @param skipped whether it was skipped
     * @param type the failure's or error's exception type, qualified as the report gave it; empty for none
     */
    public record Test(boolean failed, boolean errored, boolean skipped, String type) {
        public Test {
            type = Objects.requireNonNull(type, "type").strip();
        }
    }

    /**
     * Maven's and Gradle's words for a compiler that stopped: {@code COMPILATION ERROR}, {@code Compilation failure},
     * {@code Compilation failed} (Gradle's javac), {@code Compilation error} (kotlinc, scalac).
     */
    private static final Pattern COMPILE_FAILED = Pattern.compile("(?i)\\bcompilation (error|failure|failed)\\b");

    /**
     * The file of a compiler error line: Maven's {@code [ERROR] /x/src/test/java/a/ParserTest.java:[12,5] …} and
     * javac's or kotlinc's {@code /x/ParserTest.java:12: error: …} or {@code e: file:///x/ParserTest.kt:12:5 …}.
     */
    private static final Pattern ERROR_FILE =
            Pattern.compile("(?:\\[ERROR\\] |e: (?:file://)?)?(\\S+\\.(?:java|kt|groovy|scala))(?::\\[?\\d+|:\\d+)");

    /**
     * What a run of test file {@code testFile} (its name, {@code ParserTest.java}) on the old code showed, from its
     * exit code, the tests its reports name, and the lines of its output ({@code output}, at least the last ones).
     *
     * <ul>
     *   <li>A test that failed on an assertion: {@link Result#FAILS_ASSERTION}, whatever else failed.
     *   <li>Failures, each an error: {@link Result#FAILS_ERROR}, the first error's simple type as the reason.
     *   <li>No test ran and the compiler stopped on the test file: {@link Result#DOES_NOT_COMPILE}. On another file
     *       (the old code itself, another test), or on a file it does not say: {@link Result#NOT_RUN}, that file as
     *       the reason.
     *   <li>Tests ran and every one passed: {@link Result#PASSES}, but only when the build succeeded; a build that
     *       failed though its tests passed is {@link Result#NOT_RUN}.
     * </ul>
     */
    public static FailBefore classify(
            int exitCode, List<Test> tests, List<String> output, String testFile, String testClass, String base) {
        Test assertion = null;
        Test error = null;
        int ran = 0;
        for (Test t : tests) {
            if (t.skipped() && !t.failed() && !t.errored()) {
                continue;
            }
            ran++;
            if (t.failed() && assertion == null) {
                assertion = t;
            } else if (t.errored() && !t.failed() && error == null) {
                error = t;
            }
        }
        if (assertion != null) {
            return new FailBefore(Result.FAILS_ASSERTION, simple(assertion.type()), base, testClass);
        }
        if (error != null) {
            return new FailBefore(Result.FAILS_ERROR, simple(error.type()), base, testClass);
        }
        if (ran > 0) {
            return new FailBefore(exitCode == 0 ? Result.PASSES : Result.NOT_RUN, "", base, testClass);
        }
        boolean compiler = false;
        String firstFile = "";
        for (String line : output) {
            if (COMPILE_FAILED.matcher(line).find()) {
                compiler = true;
            }
            var m = ERROR_FILE.matcher(line);
            boolean anError = line.contains("[ERROR]") || line.contains(": error:") || line.startsWith("e: ");
            if (firstFile.isEmpty() && anError && m.find()) {
                firstFile = m.group(1);
            }
        }
        String fileName = fileName(firstFile);
        if (compiler && !firstFile.isEmpty() && fileName.equals(testFile)) {
            return new FailBefore(Result.DOES_NOT_COMPILE, testFile, base, testClass);
        }
        return new FailBefore(Result.NOT_RUN, fileName, base, testClass);
    }

    /** {@code type}'s simple name: {@code org.opentest4j.AssertionFailedError} → {@code AssertionFailedError}. */
    static String simple(String type) {
        int dot = type.lastIndexOf('.');
        return dot < 0 ? type : type.substring(dot + 1);
    }

    private static String fileName(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash < 0 ? path : path.substring(slash + 1);
    }
}
