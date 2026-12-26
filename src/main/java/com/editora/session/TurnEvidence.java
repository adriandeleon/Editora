package com.editora.session;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import org.jspecify.annotations.Nullable;

/**
 * What a finished turn shows of its own verification (H6 of docs/ade-harness-wants.md; docs/ade-sessions.md, "Turn
 * evidence"): read from the turn's tool calls, whether it changed code and whether a build, test, diagnostics or
 * browser check ran after its last code edit, with that check's result; and from the agent's last reply, whether it
 * claims success ("tests pass", "fixed", "done").
 *
 * <p>The turn's footer shows one chip from it: <b>Checked</b> (a passing check ran after the last edit), <b>Checks
 * failed</b> (the last check after it failed) or <b>Not verified</b> (code changed, no check after it). A turn that
 * changed no file, or only documentation, gets none. When the reply claims success and the chip is not Checked, the
 * chip is drawn in the accent and the recap offers to draft a message asking the agent to verify; nothing is sent and
 * nothing blocks (decision D5).
 *
 * <p>Pure, and run once per finished turn over its calls ({@link #of}), never per streamed chunk.
 */
public final class TurnEvidence {

    private TurnEvidence() {}

    /** The chip a turn shows. */
    public enum Chip {
        /** A passing check ran after the last code edit. */
        CHECKED,
        /** The last check after the last code edit failed. */
        FAILED,
        /** Code changed and no check ran after it. */
        NOT_VERIFIED
    }

    /**
     * A turn's evidence: its {@code chip}, whether its last reply {@code claimed} success, and the check the chip
     * rests on ({@code check}: a command such as {@code mvn test}, or a tool such as {@code test_results}; null for
     * Not verified).
     */
    public record Verdict(
            Chip chip, boolean claimed, @Nullable String check) {
        /** The reply claims success that the evidence does not show: the chip takes the accent, the recap an offer. */
        public boolean attention() {
            return claimed && chip != Chip.CHECKED;
        }
    }

    /** A check a call ran: what it was ({@code label}) and whether it passed. */
    record Check(String label, boolean passed) {}

    /**
     * A check a turn's agent ran, as its own tool calls tell it (O4: evidence reported, not observed): what it was and
     * whether it passed.
     */
    public record Reported(String label, boolean passed) {}

    /** The last finished check among {@code calls}, as they report it; null when they ran none. Pure. */
    public static @Nullable Reported lastCheck(List<AcpJson.ToolCall> calls) {
        Reported out = null;
        for (AcpJson.ToolCall call : calls) {
            Check c = check(call);
            if (c != null) {
                out = new Reported(c.label(), c.passed());
            }
        }
        return out;
    }

    /** Most characters of the last reply read for a claim: the end of it, where an agent sums up. */
    static final int CLAIM_WINDOW = 4_000;

    /**
     * The evidence of a turn whose calls, in order and in their final state, are {@code calls} and whose last reply
     * is {@code reply} ("" for none); null when it shows no chip (no file changed, or only documentation).
     */
    public static @Nullable Verdict of(List<AcpJson.ToolCall> calls, String reply) {
        int lastEdit = -1;
        for (int i = 0; i < calls.size(); i++) {
            if (editsCode(calls.get(i))) {
                lastEdit = i;
            }
        }
        if (lastEdit < 0) {
            return null; // no change, or documentation alone
        }
        Check last = null;
        for (int i = lastEdit + 1; i < calls.size(); i++) {
            Check c = check(calls.get(i));
            if (c != null) {
                last = c;
            }
        }
        Chip chip = last == null ? Chip.NOT_VERIFIED : last.passed() ? Chip.CHECKED : Chip.FAILED;
        return new Verdict(chip, claimsSuccess(reply), last == null ? null : last.label());
    }

    // --- edits ---------------------------------------------------------------------------------------------------

    /** Editora's MCP tools, and its agent's, that change a file although their ACP kind is not {@code edit}. */
    private static final Set<String> EDIT_TOOLS = Set.of(
            "edit_buffer",
            "propose_edit",
            "write_file",
            "edit_file",
            "rename_symbol",
            "apply_code_action",
            "format_buffer",
            "format_file");

    /** Whether {@code call} changed a file that is not documentation (a call that failed changed nothing). */
    static boolean editsCode(AcpJson.ToolCall call) {
        if ("failed".equals(call.status())) {
            return false;
        }
        String kind = call.kind();
        boolean edit = "edit".equals(kind) || "delete".equals(kind) || "move".equals(kind);
        if (!edit && !EDIT_TOOLS.contains(toolName(call.title()))) {
            return false;
        }
        List<String> paths = new ArrayList<>();
        for (AcpJson.Location l : call.locations()) {
            paths.add(l.path());
        }
        for (DiffPreview d : call.diffs()) {
            paths.add(d.path());
        }
        if (paths.isEmpty()) {
            return true; // a change to a file not named: counted, as it may be code
        }
        for (String p : paths) {
            if (!isDocs(p)) {
                return true;
            }
        }
        return false;
    }

    private static final Set<String> DOC_EXTENSIONS =
            Set.of("md", "markdown", "mdx", "rst", "adoc", "asciidoc", "txt", "org");
    private static final Set<String> DOC_NAMES =
            Set.of("readme", "changelog", "license", "licence", "notice", "authors", "contributing", "todo");

    /** Whether {@code path} is documentation: prose a build or test does not check. */
    static boolean isDocs(String path) {
        String p = path.replace('\\', '/');
        String name = p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot > 0 && DOC_EXTENSIONS.contains(name.substring(dot + 1))) {
            return true;
        }
        return DOC_NAMES.contains(dot > 0 ? name.substring(0, dot) : name);
    }

    // --- checks --------------------------------------------------------------------------------------------------

    /** Browser tools that look at the page: a browser check. */
    private static final Set<String> BROWSER_CHECKS =
            Set.of("browser_screenshot", "browser_read", "browser_console", "browser_find");

    /** The check {@code call} ran, with its result; null when it ran none or did not finish. */
    static @Nullable Check check(AcpJson.ToolCall call) {
        String status = call.status();
        boolean failed = "failed".equals(status);
        if (!failed && !"completed".equals(status)) {
            return null; // pending, running or abandoned: no result
        }
        String title = call.title() == null ? "" : call.title().strip();
        String name = toolName(title);
        String out = call.output();
        if (name.equals("test_results")
                || name.equals("run_tests")
                || title.startsWith("Test results")
                || title.startsWith("Run tests")
                || title.startsWith("Run all tests")) {
            if (NO_RESULT.matcher(out).find()) {
                return null; // no run to read, or one still running
            }
            boolean ran =
                    name.equals("run_tests") || title.startsWith("Run tests") || title.startsWith("Run all tests");
            return new Check(
                    ran ? "run_tests" : "test_results",
                    !failed && !TESTS_FAILED.matcher(out).find());
        }
        if (name.equals("get_diagnostics") || name.equals("diagnostics") || title.startsWith("Diagnostics")) {
            return new Check(
                    "get_diagnostics", !failed && !DIAGNOSTIC_ERROR.matcher(out).find());
        }
        if (BROWSER_CHECKS.contains(name)) {
            return new Check(name, !failed);
        }
        String command = call.command();
        if (command == null && "execute".equals(call.kind()) && title.startsWith("Run ")) {
            command = title.substring(4).strip(); // the card's title names it ("Run mvn test")
        }
        if (command == null || command.isBlank()) {
            return null;
        }
        String checked = checkCommand(command);
        if (checked == null) {
            return null;
        }
        return new Check(checked, !failed && !SHELL_FAILED.matcher(out).find());
    }

    /** A test result with no finished run in it: none ran yet, or one still runs. */
    private static final Pattern NO_RESULT = Pattern.compile(
            "\"ran\"\\s*:\\s*false|\"running\"\\s*:\\s*true|(?m:^No tests have run|^Tests still running)");

    /** A test result that counts a failure or an error: Editora's JSON ({@code test_results}) or its agent's text. */
    private static final Pattern TESTS_FAILED = Pattern.compile(
            "\"(failed|errored)\"\\s*:\\s*[1-9]|\\b[1-9]\\d* (failed|errored)\\b|\"exitCode\"\\s*:\\s*[1-9]");

    /** A diagnostic of error severity: Editora's JSON ({@code get_diagnostics}) or its agent's text. */
    private static final Pattern DIAGNOSTIC_ERROR =
            Pattern.compile("\"severity\"\\s*:\\s*\"error\"|(?m)^\\d+:\\d+ error:", Pattern.CASE_INSENSITIVE);

    /** What a build or test run's output says when it failed, though its exit code may be hidden (a pipe). */
    private static final Pattern SHELL_FAILED = Pattern.compile(String.join(
            "|",
            "(?i:\\bexit(ed with)? code:? [1-9])",
            "BUILD FAILURE",
            "BUILD FAILED",
            "FAILURE: Build failed",
            "COMPILATION ERROR",
            "Tests run: \\d+, Failures: [1-9]",
            "Tests run: \\d+, Failures: \\d+, Errors: [1-9]",
            "(?m:^(--- )?FAIL\\b)",
            "test result: FAILED",
            "\\b[1-9]\\d* (failed|failing)\\b",
            "npm ERR!",
            "error\\[E\\d+\\]",
            "error TS\\d+",
            "Found [1-9]\\d* errors?",
            "(?m:^\\s*[1-9]\\d* errors?\\s*$)"));

    /**
     * The name of the tool a call's {@code title} names, as the CLI ({@code editora: test_results}) and ACP agents
     * ({@code mcp__editora__test_results}) title an MCP tool; "" for a title that is not a tool's name.
     */
    static String toolName(@Nullable String title) {
        if (title == null) {
            return "";
        }
        String t = title.strip();
        if (t.startsWith("mcp__")) {
            int cut = t.indexOf("__", 5);
            t = cut < 0 ? t.substring(5) : t.substring(cut + 2);
        } else {
            int colon = t.indexOf(": ");
            if (colon > 0 && t.substring(0, colon).matches("[\\w.-]+")) {
                t = t.substring(colon + 2);
            }
        }
        int end = 0;
        while (end < t.length() && (Character.isLetterOrDigit(t.charAt(end)) || t.charAt(end) == '_')) {
            end++;
        }
        String name = t.substring(0, end);
        return name.contains("_") ? name : name.toLowerCase(Locale.ROOT).equals("diagnostics") ? "diagnostics" : "";
    }

    /** Words a command line may start with that only wrap the program it runs. */
    private static final Set<String> WRAPPERS =
            Set.of("nice", "time", "timeout", "env", "sudo", "exec", "command", "xvfb-run", "nohup", "stdbuf");

    private static final Pattern SEGMENTS = Pattern.compile("&&|\\|\\||[;|\\n]");

    /**
     * The build or test {@code command} runs ({@code mvn test}, {@code npm test}, {@code pytest}, {@code go test},
     * {@code cargo test}, {@code gradle test}, {@code make test}, …), as a short label; null when it runs none. A
     * chained command ({@code cd app && npm test | tail}) is read part by part.
     */
    static @Nullable String checkCommand(String command) {
        for (String segment : SEGMENTS.split(command)) {
            List<String> words = words(segment);
            if (!words.isEmpty() && isCheck(words)) {
                return String.join(" ", words.subList(0, Math.min(words.size(), 4)));
            }
        }
        return null;
    }

    /** A segment's words, from the program on: its environment, {@code nice} and the like left out. */
    private static List<String> words(String segment) {
        List<String> out = new ArrayList<>();
        boolean program = false;
        boolean skipNumber = false;
        for (String w : segment.strip().split("\\s+")) {
            if (w.isEmpty()) {
                continue;
            }
            if (!program) {
                String bare = w.replaceAll("^[(\"']+", "");
                if (bare.matches("[A-Za-z_][A-Za-z0-9_]*=.*")
                        || WRAPPERS.contains(bare)
                        || bare.startsWith("-")
                        || (skipNumber && bare.matches("\\d+[smh]?"))) {
                    skipNumber = bare.equals("timeout") || bare.equals("-n");
                    continue;
                }
                program = true;
                String base = bare.substring(bare.lastIndexOf('/') + 1);
                out.add(base);
                continue;
            }
            out.add(w.replaceAll("[)\"']+$", ""));
        }
        return out;
    }

    private static final Pattern MAVEN_GOAL =
            Pattern.compile("(.*:)?(test|verify|install|package|compile|test-compile|integration-test)");
    private static final Pattern GRADLE_TASK =
            Pattern.compile("(.*:)?(test|build|check|assemble|compile\\w*|\\w*[tT]est)");
    private static final Pattern SCRIPT =
            Pattern.compile("(test|tests|build|lint|check|typecheck|type-check|tsc|verify|e2e|ci)([:-].*)?|.*test.*");
    private static final Set<String> DIRECT = Set.of(
            "tsc",
            "jest",
            "vitest",
            "mocha",
            "eslint",
            "playwright",
            "pytest",
            "py.test",
            "tox",
            "nox",
            "mypy",
            "pyright",
            "rspec",
            "ctest",
            "phpunit",
            "javac",
            "ava");
    private static final Set<String> PACKAGE_MANAGERS = Set.of("npm", "pnpm", "yarn", "bun");

    private static boolean isCheck(List<String> words) {
        String program = words.getFirst().toLowerCase(Locale.ROOT);
        List<String> args = new ArrayList<>();
        for (String w : words.subList(1, words.size())) {
            if (!w.startsWith("-")) {
                args.add(w);
            }
        }
        String first = args.isEmpty() ? "" : args.getFirst();
        return switch (program) {
            case "mvn", "mvnw", "mvnd" ->
                args.stream().anyMatch(a -> MAVEN_GOAL.matcher(a).matches());
            case "gradle", "gradlew" ->
                args.stream().anyMatch(a -> GRADLE_TASK.matcher(a).matches());
            case "npm", "pnpm", "yarn", "bun" -> {
                if (first.equals("test") || first.equals("t")) {
                    yield true;
                }
                String script = first.equals("run") || first.equals("run-script")
                        ? (args.size() > 1 ? args.get(1) : "")
                        : PACKAGE_MANAGERS.contains(program) && !program.equals("npm") ? first : "";
                yield first.equals("exec") || first.equals("dlx")
                        ? args.size() > 1 && DIRECT.contains(args.get(1))
                        : !script.isEmpty() && SCRIPT.matcher(script).matches();
            }
            case "npx", "bunx" -> DIRECT.contains(first) || first.equals("tsc");
            case "python", "python3", "py" ->
                words.contains("-m")
                        && Set.of("pytest", "unittest", "mypy", "tox", "compileall", "py_compile")
                                .contains(first);
            case "go" -> Set.of("test", "build", "vet").contains(first);
            case "cargo" ->
                Set.of("test", "build", "check", "clippy", "nextest").contains(first);
            case "make", "gmake", "just" ->
                first.isEmpty()
                        || Set.of("test", "tests", "check", "build", "ci", "lint", "all", "verify")
                                .contains(first);
            case "dotnet" -> Set.of("test", "build").contains(first);
            case "deno" -> Set.of("test", "check", "lint").contains(first);
            case "mix" -> Set.of("test", "compile").contains(first);
            case "swift" -> Set.of("build", "test").contains(first);
            case "rake" -> Set.of("test", "spec").contains(first);
            case "bundle" ->
                first.equals("exec")
                        && args.size() > 1
                        && Set.of("rspec", "rake").contains(args.get(1));
            case "ruff" -> first.equals("check");
            case "cmake" -> words.contains("--build");
            default -> DIRECT.contains(program);
        };
    }

    // --- claims --------------------------------------------------------------------------------------------------

    /** What claims the work is done and works. English: the language agents answer in by default. */
    private static final Pattern CLAIM = Pattern.compile(
            String.join(
                    "|",
                    "\\btests?\\b[^.!?\\n]{0,30}\\b(pass|passes|passed|passing|green|succeed|succeeds|succeeded)\\b",
                    "\\ball (tests? )?(green|passing|pass)\\b",
                    "\\b(build|compilation|compile|checks?)\\b[^.!?\\n]{0,20}\\b(pass|passes|passed|succeeds|succeeded"
                            + "|green|clean)\\b",
                    "\\b(fixed|resolved|done|complete|completed|finished|implemented)\\b",
                    "\\b(now works|works now|is working|works correctly|works as expected|should (now )?work)\\b",
                    "\\bsuccessfully\\b",
                    "\\bverified\\b",
                    "✅"),
            Pattern.CASE_INSENSITIVE);

    /** A sentence that says what is not done or not known: no claim in it counts. */
    private static final Pattern HEDGE =
            Pattern.compile("\\b(not|never|cannot|unable)\\b|n['’]t\\b", Pattern.CASE_INSENSITIVE);

    /**
     * Whether {@code reply} claims success: a sentence of its end that says tests pass, the build is green, or the
     * work is fixed or done, with no "not", "never" or "couldn't" in the same sentence.
     */
    static boolean claimsSuccess(String reply) {
        String text = reply.length() > CLAIM_WINDOW ? reply.substring(reply.length() - CLAIM_WINDOW) : reply;
        for (String sentence : text.split("(?<=[.!?])\\s+|\\n+")) {
            if (CLAIM.matcher(sentence).find() && !HEDGE.matcher(sentence).find()) {
                return true;
            }
        }
        return false;
    }
}
