package com.editora.claudecli;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Finding and starting the {@code claude} program: where it is ({@link #locate}), the command line that runs it as an
 * agent ({@link #command}) and the environment it gets ({@link #scrub}). Pure: the file system, PATH and home folder
 * come in as arguments, so the tests drive every platform (the modes' names come from the message catalog).
 */
public final class ClaudeCli {

    private ClaudeCli() {}

    /** The program's name, without the Windows extension. */
    public static final String PROGRAM = "claude";

    /** What the CLI's permission mode is for each of the panel's modes. */
    public enum Mode {
        /** Asks before each change and command: the CLI's {@code default}. */
        ASK("ask", "default"),
        /** Edits files without asking; still asks before commands: {@code acceptEdits}. */
        EDIT("edit", "acceptEdits"),
        /** Only looks and plans: {@code plan}. */
        PLAN("plan", "plan"),
        /**
         * Claude Code decides each permission itself, checking every action for risk: {@code auto}, Claude Code
         * Desktop's Auto mode. The CLI starts in another mode when the plan or the model has no Auto, and says which.
         */
        AUTO("auto", "auto");

        public final String id;
        /** The CLI's {@code --permission-mode}. */
        public final String cliMode;

        Mode(String id, String cliMode) {
            this.id = id;
            this.cliMode = cliMode;
        }

        /** Its name on the panel's Mode selector, in the user's language. */
        public String title() {
            return tr("agent.claudeCli.mode." + id);
        }

        /** What it lets Claude Code do, in the user's language. */
        public String description() {
            return tr("agent.claudeCli.mode." + id + ".description");
        }

        /**
         * The mode for a panel id or a CLI permission mode; null when neither. {@code manual} is the CLI's newer name
         * for {@code default} (Ask).
         */
        public static @Nullable Mode from(String id) {
            if (id.equals("manual")) {
                return ASK;
            }
            for (Mode mode : values()) {
                if (mode.id.equals(id) || mode.cliMode.equals(id)) {
                    return mode;
                }
            }
            return null;
        }
    }

    /**
     * Where {@code claude} is, or null when it is nowhere Editora looks. {@code override} is the command the user set
     * in Settings, tokenized (empty: none); a path is taken as it is when it is a file, a bare name is looked up like
     * {@code claude}. Then the PATH, then the places the installers put it, which a GUI-launched editor's PATH often
     * lacks (the native installer's {@code ~/.local/bin}, the old {@code ~/.claude/local}, Homebrew, npm's global
     * folder). On Windows {@code claude.exe} and npm's {@code claude.cmd} are found, never an extension-less shim.
     */
    public static @Nullable Path locate(
            List<String> override,
            @Nullable String pathVariable,
            Map<String, String> env,
            @Nullable Path home,
            boolean windows,
            Predicate<Path> isFile) {
        String name = PROGRAM;
        if (!override.isEmpty() && !override.get(0).isBlank()) {
            String first = override.get(0).strip();
            if (first.indexOf('/') >= 0 || first.indexOf('\\') >= 0) {
                Path given = path(first);
                return given != null && isFile.test(given) ? given : null;
            }
            name = first;
        }
        List<Path> candidates = new ArrayList<>();
        if (pathVariable != null) {
            for (String dir : pathVariable.split(windows ? ";" : File.pathSeparator)) {
                if (!dir.isBlank()) {
                    addNamed(candidates, path(dir.strip()), name, windows);
                }
            }
        }
        if (home != null) {
            addNamed(candidates, home.resolve(".local").resolve("bin"), name, windows);
            addNamed(candidates, home.resolve(".claude").resolve("local"), name, windows);
            addNamed(candidates, home.resolve(".npm-global").resolve("bin"), name, windows);
            addNamed(candidates, home.resolve(".bun").resolve("bin"), name, windows);
            addNamed(candidates, home.resolve(".volta").resolve("bin"), name, windows);
        }
        if (windows) {
            addNamed(candidates, env("APPDATA", env), "npm", name, true);
            addNamed(candidates, env("LOCALAPPDATA", env), "Programs/claude", name, true);
        } else {
            addNamed(candidates, Path.of("/opt/homebrew/bin"), name, false);
            addNamed(candidates, Path.of("/usr/local/bin"), name, false);
        }
        for (Path c : candidates) {
            if (isFile.test(c)) {
                return c;
            }
        }
        return null;
    }

    private static @Nullable Path env(String key, Map<String, String> env) {
        for (Map.Entry<String, String> e : env.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key) && !e.getValue().isBlank()) {
                return path(e.getValue());
            }
        }
        return null;
    }

    private static void addNamed(List<Path> out, @Nullable Path base, String sub, String name, boolean windows) {
        if (base != null) {
            addNamed(out, path(base.toString() + File.separator + sub), name, windows);
        }
    }

    private static void addNamed(List<Path> out, @Nullable Path dir, String name, boolean windows) {
        if (dir == null) {
            return;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (windows && !(lower.endsWith(".exe") || lower.endsWith(".cmd") || lower.endsWith(".bat"))) {
            for (String ext : List.of(".exe", ".cmd")) {
                Path p = path(dir + File.separator + name + ext);
                if (p != null) {
                    out.add(p);
                }
            }
            return;
        }
        Path p = path(dir + File.separator + name);
        if (p != null) {
            out.add(p);
        }
    }

    private static @Nullable Path path(String text) {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * The effort levels Claude Code takes ({@code --effort}, and {@code effortLevel} in its settings), lowest first, as
     * {@code claude --help} lists them (CLI 2.1.332). A model offers its own subset (its {@code supportedEffortLevels}
     * in {@code initialize}); this list orders them and names them.
     */
    public static final List<String> EFFORTS = List.of("low", "medium", "high", "xhigh", "max");

    /** An effort level's name in the user's language ("Extra high" for {@code xhigh}); the level itself if unknown. */
    public static String effortTitle(String level) {
        return EFFORTS.contains(level) ? tr("agent.claudeCli.effort." + level) : level;
    }

    /**
     * What a chat's CLI process is started with. {@code appendPromptFile} is a file whose text is added to the end of
     * Claude Code's system prompt ({@code --append-system-prompt-file}), or null for none. {@code guarded}: Auto-fix is
     * on for the chat, so {@link com.editora.agent.AgentGuards#CLI_DENY} are denied too (docs/ade-autofix.md, D5).
     * {@code effort} is the effort level ({@code --effort}, one of {@link #EFFORTS}), or null for the CLI's own default.
     * {@code resumeAt} is a message of the session to resume at ({@code --resume-session-at}: what came after it is
     * left out, docs/ade-sessions.md, "Rewinding the conversation"), or null for all of it. {@code forkFrom} is
     * another session to start as a copy of ({@code --resume} it with {@code --fork-session}, the copy named
     * {@code sessionId}; docs/ade-side-sessions.md, "Fork"), or null.
     */
    public record Launch(
            String sessionId,
            boolean resume,
            Mode mode,
            String model,
            @Nullable String mcpConfig,
            @Nullable String appendPromptFile,
            boolean guarded,
            @Nullable String effort,
            List<String> addDirs,
            @Nullable String resumeAt,
            @Nullable String forkFrom) {

        public Launch {
            addDirs = List.copyOf(addDirs);
        }

        /** A launch with {@code addDirs} as extra folders, starting the session from its start or its end. */
        public Launch(
                String sessionId,
                boolean resume,
                Mode mode,
                String model,
                @Nullable String mcpConfig,
                @Nullable String appendPromptFile,
                boolean guarded,
                @Nullable String effort,
                List<String> addDirs) {
            this(sessionId, resume, mode, model, mcpConfig, appendPromptFile, guarded, effort, addDirs, null, null);
        }

        /** A launch with no extra folders that resumes at {@code resumeAt} or forks {@code forkFrom}. */
        public Launch(
                String sessionId,
                boolean resume,
                Mode mode,
                String model,
                @Nullable String mcpConfig,
                @Nullable String appendPromptFile,
                boolean guarded,
                @Nullable String effort,
                @Nullable String resumeAt,
                @Nullable String forkFrom) {
            this(
                    sessionId,
                    resume,
                    mode,
                    model,
                    mcpConfig,
                    appendPromptFile,
                    guarded,
                    effort,
                    List.of(),
                    resumeAt,
                    forkFrom);
        }

        /** A launch at {@code effort}, with no extra folders. */
        public Launch(
                String sessionId,
                boolean resume,
                Mode mode,
                String model,
                @Nullable String mcpConfig,
                @Nullable String appendPromptFile,
                boolean guarded,
                @Nullable String effort) {
            this(sessionId, resume, mode, model, mcpConfig, appendPromptFile, guarded, effort, List.of());
        }

        /** A launch with {@code addDirs} as extra folders ({@code --add-dir}), at the CLI's default effort. */
        public Launch(
                String sessionId,
                boolean resume,
                Mode mode,
                String model,
                @Nullable String mcpConfig,
                @Nullable String appendPromptFile,
                boolean guarded,
                List<String> addDirs) {
            this(sessionId, resume, mode, model, mcpConfig, appendPromptFile, guarded, null, addDirs);
        }

        public Launch(
                String sessionId,
                boolean resume,
                Mode mode,
                String model,
                @Nullable String mcpConfig,
                @Nullable String appendPromptFile,
                boolean guarded) {
            this(sessionId, resume, mode, model, mcpConfig, appendPromptFile, guarded, null, List.of());
        }

        public Launch(
                String sessionId,
                boolean resume,
                Mode mode,
                String model,
                @Nullable String mcpConfig,
                @Nullable String appendPromptFile) {
            this(sessionId, resume, mode, model, mcpConfig, appendPromptFile, false);
        }

        public Launch(String sessionId, boolean resume, Mode mode, String model, @Nullable String mcpConfig) {
            this(sessionId, resume, mode, model, mcpConfig, null, false);
        }
    }

    /**
     * What a chat whose agent is offered Editora's MCP server ({@code mcp__editora__*}) is asked, appended to Claude
     * Code's system prompt, while the {@code agentPreferEditoraTools} setting is on: where Editora's tools do better than
     * the CLI's own Bash, Read and Grep. A preference, not a ban; short, because every session pays for it. Each tool it
     * names is one Editora's MCP server lists (McpToolPromptTest checks).
     */
    public static final String EDITORA_TOOLS_PROMPT = """
            Editora, the editor the user is working in, offers MCP tools (mcp__editora__*) that see its language \
            servers, open buffers and test runs. Prefer them where they fit; your own tools stay fine for the rest:
            - after editing code, get_diagnostics for errors, rather than running a compiler or linter for them;
            - lsp_definition, lsp_references, lsp_hover, workspace_symbols, lsp_implementations and call_hierarchy \
            to navigate code, rather than grep;
            - rename_symbol, code_actions and format_buffer to change code by its structure;
            - test_results to read the last test run;
            - debug_test to see inside a failing test (stack, variables) when reading the code does not tell you why;
            - local_history for earlier versions of a file;
            - open_file to show the user a file.
            """;

    /**
     * The argv that runs {@code binary} as the agent of one chat: print mode over stream-json both ways, partial
     * messages, permission prompts and the before-write hook answered by Editora ({@code --permission-prompt-tool
     * stdio}), the chat's id (a new one, or {@code --resume}), its mode and model, and Editora's tools as an MCP
     * server, and its effort level when one was picked ({@code --effort}). The CLI echoes each user message it takes
     * ({@code --replay-user-messages}), so a message written during a turn is known to be taken in. A chat rewound
     * resumes at a message ({@code --resume-session-at}); a fork resumes another session as a copy named by the chat's
     * id ({@code --resume <other> --fork-session --session-id <id>}). {@code AskUserQuestion} comes as a
     * {@code can_use_tool} like any permission, and the transcript's question card answers it (docs/ade-transcript.md,
     * "Questions"). {@code extra} (the rest of the user's command setting) goes right after the program. A Windows
     * {@code .cmd} runs through {@code cmd /c}.
     */
    public static List<String> command(Path binary, List<String> extra, Launch launch, boolean windows) {
        List<String> argv = new ArrayList<>();
        String exe = binary.toString();
        String lower = exe.toLowerCase(Locale.ROOT);
        if (windows && (lower.endsWith(".cmd") || lower.endsWith(".bat"))) {
            argv.add("cmd.exe");
            argv.add("/c");
        }
        argv.add(exe);
        argv.addAll(extra);
        argv.addAll(List.of(
                "-p",
                "--input-format",
                "stream-json",
                "--output-format",
                "stream-json",
                "--verbose",
                "--include-partial-messages",
                "--replay-user-messages",
                "--permission-prompt-tool",
                "stdio",
                "--permission-mode",
                launch.mode().cliMode));
        if (launch.guarded()) {
            // Auto-fix is on: never force-push, rebase, merge or close, in any mode (D5). AskUserQuestion is allowed
            // (G2), so the option is here only for these rules.
            argv.add("--disallowed-tools");
            argv.addAll(com.editora.agent.AgentGuards.CLI_DENY);
        }
        for (String dir : launch.addDirs()) {
            // More folders than the working one (G16): one option each, as the option takes several values.
            argv.add("--add-dir");
            argv.add(dir);
        }
        if (launch.forkFrom() != null) {
            argv.addAll(List.of("--resume", launch.forkFrom()));
            resumeAt(argv, launch);
            argv.addAll(List.of("--fork-session", "--session-id", launch.sessionId()));
        } else {
            argv.add(launch.resume() ? "--resume" : "--session-id");
            argv.add(launch.sessionId());
            if (launch.resume()) {
                resumeAt(argv, launch);
            }
        }
        if (!launch.model().isBlank()) {
            argv.add("--model");
            argv.add(launch.model());
        }
        if (launch.effort() != null && EFFORTS.contains(launch.effort())) {
            argv.add("--effort");
            argv.add(launch.effort());
        }
        if (launch.mcpConfig() != null) {
            argv.add("--mcp-config");
            argv.add(launch.mcpConfig());
        }
        if (launch.appendPromptFile() != null) {
            // A file, as --mcp-config is: a multi-line argument does not survive `cmd /c` quoting on Windows.
            argv.add("--append-system-prompt-file");
            argv.add(launch.appendPromptFile());
        }
        return argv;
    }

    /**
     * {@code --resume-session-at} when the launch names a message to resume at. {@code --resume-drops-turn} is left
     * out: it only makes the CLI check that what is left out is one turn, and a rewind may leave out several.
     */
    private static void resumeAt(List<String> argv, Launch launch) {
        if (launch.resumeAt() != null) {
            argv.addAll(List.of("--resume-session-at", launch.resumeAt()));
        }
    }

    /**
     * The argv that runs {@code binary} once for an AI action: print mode, the prompt on stdin, streamed text out
     * (stream-json with partial messages), and nothing the CLI could act with: no built-in tool ({@code --tools=}),
     * no MCP server ({@code --strict-mcp-config} without a config), plan mode, and no session saved to resume. With
     * no tool at all, {@code AskUserQuestion} is out too: an AI action has no transcript to show a question card in.
     * {@code systemPromptFile} replaces Claude Code's own system prompt; it is a file, not an argument, because a
     * multi-line argument does not survive {@code cmd /c} quoting on Windows, and it should be a name relative to
     * the working folder, so it has no space. {@code extra} (the rest of the user's command setting) goes right
     * after the program; a blank {@code model} is the CLI's own default. Run it with {@link #isolate}d environment.
     *
     * <p>On Windows a {@code claude.cmd} runs through {@code cmd /c}, which keeps the quotes of the command line
     * only when there are exactly two (around the program's path, when it has a space): nothing Editora adds
     * here is quoted (no empty argument, no spaced path).
     */
    public static List<String> actionCommand(
            Path binary, List<String> extra, String model, String systemPromptFile, boolean windows) {
        List<String> argv = new ArrayList<>();
        String exe = binary.toString();
        String lower = exe.toLowerCase(Locale.ROOT);
        if (windows && (lower.endsWith(".cmd") || lower.endsWith(".bat"))) {
            argv.add("cmd.exe");
            argv.add("/c");
        }
        argv.add(exe);
        argv.addAll(extra);
        argv.addAll(List.of(
                "-p",
                "--output-format",
                "stream-json",
                "--verbose",
                "--include-partial-messages",
                // one argument, never an empty one: an empty argument is a quoted "" on the Windows command line,
                // and more than two quotes make `cmd /c` strip the ones around a spaced claude.cmd path
                "--tools=",
                "--strict-mcp-config",
                "--permission-mode",
                Mode.PLAN.cliMode,
                "--no-session-persistence",
                "--system-prompt-file",
                systemPromptFile));
        if (!model.isBlank()) {
            argv.add("--model");
            argv.add(model.strip());
        }
        return argv;
    }

    /** The command that asks the CLI whether it is signed in ({@code claude auth status}, JSON). */
    public static List<String> authStatusCommand(Path binary, boolean windows) {
        List<String> argv = new ArrayList<>();
        String lower = binary.toString().toLowerCase(Locale.ROOT);
        if (windows && (lower.endsWith(".cmd") || lower.endsWith(".bat"))) {
            argv.add("cmd.exe");
            argv.add("/c");
        }
        argv.add(binary.toString());
        argv.add("auth");
        argv.add("status");
        return argv;
    }

    /**
     * Removes from a child's environment what would make the CLI use something other than the user's own sign-in:
     * every {@code ANTHROPIC_*} variable (an API key, an auth token, another endpoint), the switches to a cloud
     * provider's billing, and the markers of a Claude Code session around Editora (an editor started from Claude
     * Code's terminal would otherwise start a nested session). The CLI then signs in as {@code claude auth login}
     * left it, so a chat is billed to the user's Claude plan.
     */
    public static void scrub(Map<String, String> env) {
        env.keySet().removeIf(ClaudeCli::scrubbed);
    }

    /**
     * Turns on the CLI's task tools for a chat ({@code TaskCreate}, {@code TaskUpdate}, …): {@code claude -p} leaves
     * them out unless {@value #TODO_TOOLS} is set, and without them the agent has no task list to keep, so the Plan
     * pane and the plan card never show one (it writes its plan to a file instead). A value the user set is kept.
     */
    public static void taskTools(Map<String, String> env) {
        env.putIfAbsent(TODO_TOOLS, "1");
    }

    /** The environment variable that gives {@code claude -p} its task tools. */
    static final String TODO_TOOLS = "CLAUDE_CODE_ENABLE_TODO_TOOLS";

    /**
     * Makes an AI action's {@code claude -p} run without the user's customizations: {@code CLAUDE_CODE_SAFE_MODE=1},
     * what {@code --safe-mode} sets, leaves out CLAUDE.md files and auto-memory, hooks, installed plugins and their
     * skills, MCP servers, custom commands, agents and output styles, while sign-in and the model work as usual
     * ({@code --bare} would drop the OAuth sign-in). An environment variable, not the flag, because a CLI too old to
     * know safe mode ignores the variable but would refuse an unknown flag. Admin-managed (policy) settings still
     * apply. The Claude Code agent does not use this: a chat keeps the user's setup.
     */
    public static void isolate(Map<String, String> env) {
        scrub(env);
        env.put(SAFE_MODE, "1");
    }

    /** The environment variable that turns on the CLI's safe mode ({@code --safe-mode}). */
    static final String SAFE_MODE = "CLAUDE_CODE_SAFE_MODE";

    /** Whether {@link #scrub} removes the variable {@code key}. Pure. */
    static boolean scrubbed(String key) {
        String k = key.toUpperCase(Locale.ROOT);
        return k.startsWith("ANTHROPIC_")
                || k.equals("CLAUDECODE")
                || k.equals("CLAUDE_CODE_ENTRYPOINT")
                || k.equals("CLAUDE_CODE_USE_BEDROCK")
                || k.equals("CLAUDE_CODE_USE_VERTEX")
                || k.equals("CLAUDE_CODE_USE_FOUNDRY")
                || k.equals("CLAUDE_CODE_SSE_PORT");
    }
}
