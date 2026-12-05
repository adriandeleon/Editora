package com.editora.ai;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Pure builders for the Anthropic Messages API requests + the feature prompts (commit message /
 * explain / rewrite / review walkthrough). JSON is mapped by hand (Jackson tree API), so no {@code module-info opens};
 * everything here is side-effect-free and unit-tested. {@link AiClient} sends the request.
 */
public final class AiRequests {

    /** Output cap per response — generous for explanations, far above any commit message. */
    public static final int MAX_TOKENS = 8192;

    /** Diffs/selections larger than this are truncated so a huge staged diff can't blow the request. */
    public static final int MAX_INPUT_CHARS = 120_000;

    private AiRequests() {}

    /** A streaming Messages API request: one system prompt + one user turn. */
    public static ObjectNode streamingRequest(ObjectMapper m, String model, String system, String user) {
        return streamingRequest(m, model, system, user, MAX_TOKENS, List.of());
    }

    /** The full form: an explicit output cap + optional stop sequences (inline completion stops at EOL). */
    public static ObjectNode streamingRequest(
            ObjectMapper m, String model, String system, String user, int maxTokens, List<String> stopSequences) {
        ObjectNode msg = m.createObjectNode();
        msg.put("role", "user");
        msg.put("content", user);
        ArrayNode messages = m.createArrayNode();
        messages.add(msg);
        ObjectNode r = m.createObjectNode();
        r.put("model", model);
        r.put("max_tokens", maxTokens);
        r.put("stream", true);
        r.put("system", system);
        r.set("messages", messages);
        if (!stopSequences.isEmpty()) {
            ArrayNode stops = m.createArrayNode();
            stopSequences.forEach(stops::add);
            r.set("stop_sequences", stops);
        }
        return r;
    }

    // --- feature prompts ------------------------------------------------------------------------------

    public static String commitMessageSystem() {
        return "You write git commit messages. Reply with ONLY the commit message: an imperative subject"
                + " line under 72 characters, then (only when the change genuinely needs it) a blank line"
                + " and a short body wrapped at 72 columns explaining what and why. No markdown, no code"
                + " fences, no quotes, no trailing commentary.";
    }

    public static String commitMessageUser(String stagedDiff) {
        return "Write the commit message for this staged diff:\n\n" + truncate(stagedDiff);
    }

    public static String explainSystem() {
        return "You are a senior engineer explaining code to a colleague. Explain what the code does, how"
                + " it works, and anything surprising (edge cases, pitfalls, hidden costs). Be concrete and"
                + " concise; use Markdown with short sections.";
    }

    public static String explainUser(String language, String code) {
        return "Explain this " + (language == null || language.isEmpty() ? "code" : language) + " snippet:\n\n```"
                + safeLang(language) + "\n" + truncate(code) + "\n```";
    }

    /** The Project Map's Explain on a folder (Map gaps round 3, item 7): what the folder is for. */
    public static String explainFolderSystem() {
        return "You are a senior engineer orienting a colleague in an unfamiliar codebase. From a folder's listing"
                + " (and its README, when there is one) explain what the folder is for, how it is organised, and"
                + " where to start reading. Say when the listing is not enough to tell. Be concise; use Markdown"
                + " with short sections.";
    }

    /** The folder {@code name} of a project: {@code entries} (one per line, folders ending in "/"), its README. */
    public static String explainFolderUser(String name, List<String> entries, @Nullable String readme) {
        StringBuilder out =
                new StringBuilder("Explain the folder \"").append(name).append("\" of a project.\n\n");
        out.append("Its entries:\n");
        for (String entry : entries) {
            out.append("- ").append(entry).append('\n');
        }
        if (readme != null && !readme.isBlank()) {
            out.append("\nIts README:\n\n```\n").append(truncate(readme)).append("\n```\n");
        }
        return out.toString();
    }

    public static String rewriteSystem() {
        return "You rewrite code exactly as instructed. Reply with ONLY the rewritten code — no markdown"
                + " fences, no explanation, no leading or trailing commentary. Preserve the original"
                + " indentation style and only change what the instruction requires.";
    }

    public static String rewriteUser(String language, String instruction, String code) {
        return "Instruction: " + instruction + "\n\nRewrite this "
                + (language == null || language.isEmpty() ? "code" : language) + ":\n\n" + truncate(code);
    }

    // --- the preset rewrites: each is Rewrite with a built-in instruction ----------------------------------

    /** Fix: the instruction for the selection, naming the problems the language server reports in it. */
    public static String fixInstruction(List<String> problems) {
        if (problems.isEmpty()) {
            return "Fix the bugs in this code. Change only what is wrong; keep everything else as it is.";
        }
        StringBuilder out = new StringBuilder("Fix these problems that the language server reports in this code:\n");
        for (String problem : problems) {
            out.append("- ").append(problem).append('\n');
        }
        return out.append("Change only what the fixes need; keep everything else as it is.")
                .toString();
    }

    /** Simplify: clearer code with the same behaviour. */
    public static String simplifyInstruction() {
        return "Simplify this code: make it clearer and shorter where that helps, without changing what it does."
                + " Keep its public names and signatures.";
    }

    /** Add types: type annotations, type hints or null annotations, whichever the language uses. */
    public static String addTypesInstruction() {
        return "Add the type information this language supports: type annotations or hints on parameters, return"
                + " values and variables, and nullability annotations where the code already uses them. Do not"
                + " change what the code does.";
    }

    /** Convert: rewrite into {@code target} (a short phrase such as "async/await"), keeping the behaviour. */
    public static String convertInstruction(String target) {
        return "Convert this code to " + target + ", keeping what it does.";
    }

    // --- Add docs: a doc comment inserted above the selection -------------------------------------------------

    public static String docCommentSystem() {
        return "You write documentation comments. Reply with ONLY the doc comment for the code you are given, in"
                + " the form its language uses (Javadoc, JSDoc, KDoc, a Python docstring, /// in Rust, and so on),"
                + " with no code after it, no markdown fences and no commentary. Describe what the code does and"
                + " its parameters, return value and errors where the language's convention lists them. Be brief.";
    }

    public static String docCommentUser(String language, String code) {
        return "Write the doc comment for this " + (language == null || language.isEmpty() ? "code" : language)
                + ":\n\n" + truncate(code);
    }

    /**
     * The doc comment as it goes into the buffer: each line of {@code comment} (fence stripped, LF line ends) after
     * {@code indent}, its own leading indentation removed as a block, ending in a newline. Empty when the reply is.
     */
    public static String indentedComment(String comment, String indent) {
        String text = stripCodeFence(comment).replace("\r\n", "\n").stripTrailing();
        if (text.isBlank()) {
            return "";
        }
        List<String> lines = text.lines().toList();
        int common = Integer.MAX_VALUE;
        for (String line : lines) {
            if (!line.isBlank()) {
                common = Math.min(common, line.length() - line.stripLeading().length());
            }
        }
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            out.append(line.isBlank() ? "" : indent + line.substring(common)).append('\n');
        }
        return out.toString();
    }

    // --- Generate tests -----------------------------------------------------------------------------------------

    public static String testsSystem() {
        return "You write unit tests. Reply with ONLY the source of one complete test file — no markdown fences, no"
                + " commentary. Use the test framework most usual for the language and the file name you are given"
                + " (JUnit 5 for Java, pytest for Python, and so on), cover the normal case, the edge cases and the"
                + " errors, and give each test a name that says what it checks.";
    }

    /** {@code code} is the selection to test; {@code fileName} (or null) is where it lives. */
    public static String testsUser(String language, @Nullable String fileName, String code) {
        return "Write unit tests for this " + (language == null || language.isEmpty() ? "code" : language)
                + (fileName == null || fileName.isBlank() ? "" : " from " + fileName) + ":\n\n```" + safeLang(language)
                + "\n" + truncate(code) + "\n```";
    }

    /**
     * The usual name of the test file for {@code fileName}: {@code Foo.java} → {@code FooTest.java}, {@code foo.py}
     * → {@code test_foo.py}, {@code foo.ts} → {@code foo.test.ts}, {@code foo.go} → {@code foo_test.go}. A buffer
     * with no name gets {@code tests} with {@code extension}, or {@code tests.txt}.
     */
    public static String testFileName(@Nullable String fileName, @Nullable String extension) {
        if (fileName == null || fileName.isBlank()) {
            return "tests." + (extension == null || extension.isBlank() ? "txt" : extension);
        }
        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot + 1) : "";
        return switch (ext) {
            case "java", "kt", "kts", "scala", "groovy", "cs", "swift", "php" -> stem + "Test." + ext;
            case "py" -> "test_" + fileName;
            case "js", "jsx", "ts", "tsx", "mjs", "cjs" -> stem + ".test." + ext;
            case "rb" -> stem + "_spec.rb";
            case "ex", "exs" -> stem + "_test.exs";
            case "" -> stem + "_test";
            default -> stem + "_test." + ext;
        };
    }

    // --- Review selection ---------------------------------------------------------------------------------------

    public static String reviewSelectionSystem() {
        return "You are a careful code reviewer. Find the real problems in the code you are given: bugs, edge"
                + " cases it misses, unsafe or slow operations, and misleading names. For each, quote the line, say"
                + " what goes wrong and how to fix it. Skip style nits. If you find nothing, say so in one line."
                + " Use Markdown with short sections.";
    }

    public static String reviewSelectionUser(String language, String code) {
        return "Review this " + (language == null || language.isEmpty() ? "code" : language) + ":\n\n```"
                + safeLang(language) + "\n" + truncate(code) + "\n```";
    }

    // --- Explain error ------------------------------------------------------------------------------------------

    public static String explainErrorSystem() {
        return "You are a senior engineer helping a colleague with an error. Say in plain words what the error means,"
                + " why this code causes it, and how to fix it, with the corrected code. Be concrete and concise; use"
                + " Markdown with short sections.";
    }

    /**
     * {@code error} is the diagnostic's message (or a stack trace the user selected); {@code code} is the code around
     * it, or empty.
     */
    public static String explainErrorUser(String language, String error, String code) {
        StringBuilder out = new StringBuilder("Explain this error:\n\n```\n")
                .append(truncate(error))
                .append("\n```\n");
        if (code != null && !code.isBlank()) {
            out.append("\nThe ")
                    .append(language == null || language.isEmpty() ? "code" : language)
                    .append(" it is reported on:\n\n```")
                    .append(safeLang(language))
                    .append('\n')
                    .append(truncate(code))
                    .append("\n```\n");
        }
        return out.toString();
    }

    // --- Suggest a name -----------------------------------------------------------------------------------------

    /** How many names Suggest Name asks for. */
    public static final int NAME_SUGGESTIONS = 5;

    public static String nameSystem() {
        return "You name things in code. Reply with ONLY " + NAME_SUGGESTIONS + " candidate names, one per line, best"
                + " first: no numbering, no quotes, no explanation. Each must be a valid identifier in the language"
                + " and follow its naming convention for this kind of symbol.";
    }

    public static String nameUser(String language, String current, String context) {
        return "Suggest better names for \"" + current + "\" in this "
                + (language == null || language.isEmpty() ? "code" : language) + ":\n\n" + truncate(context);
    }

    /**
     * The names in a Suggest Name reply: one per line, list markers, numbering, quotes and backticks dropped,
     * anything that is not a single identifier skipped, duplicates and {@code current} left out. At most
     * {@link #NAME_SUGGESTIONS}.
     */
    public static List<String> parseNames(String reply, String current) {
        Set<String> names = new LinkedHashSet<>();
        for (String raw : stripCodeFence(reply).split("\\R")) {
            String name = raw.strip()
                    .replaceFirst("^(?:[-*•]|\\d+[.)])\\s*", "")
                    .replaceAll("^[`\"']+|[`\"',;]+$", "")
                    .strip();
            if (!name.isEmpty() && name.matches("[\\p{L}_$][\\p{L}\\p{N}_$-]*") && !name.equals(current)) {
                names.add(name);
            }
            if (names.size() == NAME_SUGGESTIONS) {
                break;
            }
        }
        return List.copyOf(names);
    }

    // --- Regex and shell command from a description -------------------------------------------------------------

    public static String regexSystem() {
        return "You write regular expressions in the Java (java.util.regex) dialect. Reply with ONLY the pattern on"
                + " one line: no slashes around it, no flags, no quotes, no markdown, no explanation.";
    }

    public static String regexUser(String description) {
        return "A regular expression that matches: " + description;
    }

    public static String shellCommandSystem() {
        return "You write shell commands. Reply with ONLY the command on one line (join steps with && or a pipe):"
                + " no markdown, no prompt sign, no explanation. Prefer standard tools that are installed by"
                + " default, and never write a command that deletes or overwrites files unless asked to.";
    }

    /** {@code shell} names the shell and its platform, such as "bash on Linux" or "PowerShell on Windows". */
    public static String shellCommandUser(String shell, String description) {
        return "A command for " + shell + " that does this: " + description;
    }

    /**
     * The first non-blank line of a one-line reply (a regex or a shell command), with a fence and a leading
     * {@code $ } prompt dropped; empty when there is none.
     */
    public static String oneLine(String reply) {
        for (String line : stripCodeFence(reply).split("\\R")) {
            String t = line.strip();
            if (t.startsWith("$ ")) {
                t = t.substring(2).strip();
            }
            if (!t.isEmpty()) {
                return t;
            }
        }
        return "";
    }

    // --- PR description -----------------------------------------------------------------------------------------

    public static String prDescriptionSystem() {
        return "You write pull request descriptions. Reply in Markdown with: a one-line summary, a short \"What\""
                + " section listing the changes, a \"Why\" section when the diff shows the reason, and a \"How to"
                + " test\" section. Be concrete and concise; do not invent changes the diff does not show.";
    }

    /** {@code log} is the branch's commit subjects (may be empty); {@code diff} its diff against the base branch. */
    public static String prDescriptionUser(String base, String log, String diff) {
        StringBuilder out = new StringBuilder("Write the description of a pull request into ")
                .append(base)
                .append(".\n");
        if (log != null && !log.isBlank()) {
            out.append("\nIts commits:\n\n").append(log.strip()).append('\n');
        }
        return out.append("\nIts diff:\n\n").append(truncate(diff)).toString();
    }

    /** The system prompt for a review walkthrough: a reviewer briefing a colleague before they read a change set. */
    public static String reviewWalkthroughSystem() {
        return "You are a senior engineer briefing a colleague before they review a change set. Read the unified"
                + " diffs and answer in Markdown with short sections: what the change does as a whole, the spots"
                + " most likely to be wrong (name the file and line), and the order to read the files in, with why."
                + " Be concrete and concise; do not rewrite the code.";
    }

    /**
     * The user turn for a review walkthrough: {@code walkthroughPrompt} (the request plus each file's diff, already
     * bounded by the caller) with the same input cap as every other request.
     */
    public static String reviewWalkthroughUser(String walkthroughPrompt) {
        return truncate(walkthroughPrompt);
    }

    /** The request body for {@code provider}'s dialect (one system prompt + one user turn, streamed). */
    public static ObjectNode requestFor(
            ObjectMapper m,
            AiProvider provider,
            String model,
            String system,
            String user,
            int maxTokens,
            List<String> stopSequences) {
        return provider.usesOpenAiApi()
                ? openAiStreamingRequest(m, model, system, user, maxTokens, stopSequences)
                : streamingRequest(m, model, system, user, maxTokens, stopSequences);
    }

    /**
     * An OpenAI-compatible chat-completions request (LM Studio, Ollama, vLLM): the system prompt is a
     * leading {@code system} message and stops go under {@code stop}. A blank {@code model} is omitted
     * entirely — LM Studio then serves the currently loaded model (Ollama requires an explicit name).
     */
    public static ObjectNode openAiStreamingRequest(
            ObjectMapper m, String model, String system, String user, int maxTokens, List<String> stopSequences) {
        ObjectNode sys = m.createObjectNode();
        sys.put("role", "system");
        sys.put("content", system);
        ObjectNode msg = m.createObjectNode();
        msg.put("role", "user");
        msg.put("content", user);
        ArrayNode messages = m.createArrayNode();
        messages.add(sys);
        messages.add(msg);
        ObjectNode r = m.createObjectNode();
        if (model != null && !model.isBlank()) {
            r.put("model", model.strip());
        }
        r.put("max_tokens", maxTokens);
        r.put("stream", true);
        r.set("messages", messages);
        if (!stopSequences.isEmpty()) {
            ArrayNode stops = m.createArrayNode();
            stopSequences.forEach(stops::add);
            r.set("stop", stops);
        }
        return r;
    }

    /** A minimal, <em>non-streaming</em> request for the Settings connection check (dialect-aware). */
    public static ObjectNode pingRequest(ObjectMapper m, AiProvider provider, String model) {
        ObjectNode r = requestFor(m, provider, model, "You are a health check.", "Reply with OK.", 1, List.of());
        r.put("stream", false);
        return r;
    }

    /** Output cap for inline completion — one short line, never an essay. */
    public static final int COMPLETION_MAX_TOKENS = 128;

    public static String completionSystem() {
        return "You are an inline code-completion engine. The user gives text before and after a <CURSOR>"
                + " marker. Reply with ONLY the text to insert at the cursor — no explanation, no markdown"
                + " fences, no repetition of the surrounding text. Prefer completing the current line or"
                + " statement. Reply with nothing when no useful continuation exists.";
    }

    public static String completionUser(String language, String prefix, String suffix) {
        return "Language: " + (language == null || language.isEmpty() ? "plain text" : language) + "\n\n" + prefix
                + "<CURSOR>" + suffix;
    }

    // --- helpers --------------------------------------------------------------------------------------

    /**
     * Strips one surrounding Markdown code fence if the model added one anyway (defensive), and blank lines around
     * the answer. The first line's indentation stays: a rewrite of whole indented lines starts with it, and trimming
     * it pulled that line to the left margin.
     */
    public static String stripCodeFence(String text) {
        String whole = text == null ? "" : text.stripTrailing().replaceFirst("^(?:[ \\t]*\\R)+", "");
        String t = whole.stripLeading();
        if (!t.startsWith("```")) {
            return whole;
        }
        int firstNewline = t.indexOf('\n');
        int lastFence = t.lastIndexOf("```");
        if (firstNewline < 0 || lastFence <= firstNewline) {
            return t;
        }
        return t.substring(firstNewline + 1, lastFence).stripTrailing();
    }

    /**
     * Whether {@code text} is sent whole. A caller that will <em>replace</em> the text with the answer must
     * refuse when this is false: the model would see only the head, and its answer would overwrite it all.
     */
    public static boolean fitsInput(String text) {
        return text == null || text.length() <= MAX_INPUT_CHARS;
    }

    /** Caps huge inputs (a giant staged diff / selection) with an explicit truncation marker. */
    static String truncate(String text) {
        String t = text == null ? "" : text;
        return t.length() <= MAX_INPUT_CHARS ? t : t.substring(0, MAX_INPUT_CHARS) + "\n…(truncated)";
    }

    private static String safeLang(String language) {
        return language == null ? "" : language.replaceAll("[^a-zA-Z0-9+#-]", "");
    }
}
