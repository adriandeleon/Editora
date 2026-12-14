package com.editora.agent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * How long an answer to an agent's permission request lasts: once, for the rest of the agent session, or always in
 * the project (the approval card's scope menu), and what a remembered answer covers. Pure but for
 * {@link #ruleFor}, which asks the file system where a change would land.
 *
 * <p>A remembered answer is a <b>rule</b>, a key that a later request must produce exactly:
 *
 * <ul>
 *   <li>{@code shell:git status}: a command's program and its plain subcommand ({@link #commandKey}). Only this kind
 *       of command rule may be kept "Always".
 *   <li>{@code shell=<the whole command>}: a command with no safe prefix, kept for the session only.
 *   <li>{@code edit:project}: changes to files inside the project, where the editor writes on the agent's behalf
 *       ({@link AcpFsGuard#checkWrite}); a change anywhere else gets no rule and is asked about every time.
 *   <li>{@code ask:<kind>:<title>}: any other request, the same request again, for the session only.
 * </ul>
 *
 * <p>An allow is the only answer remembered here. A deny is never kept by the editor: Esc and the Reject command
 * answer the agent's one-time reject (or nothing, when it offers only a standing one); a standing reject is sent only
 * when the user picks the agent's own "never" option.
 */
public final class PermissionScopes {

    /** The option id of "Allow for this session" on a card the editor built; never sent to the agent. */
    public static final String SESSION_OPTION = "editora.scope.session";

    /** The option id of "Always allow in this project"; never sent to the agent. */
    public static final String ALWAYS_OPTION = "editora.scope.always";

    /**
     * The kind of the session option: what the {@code agent.permission.allowAlways} command answers, as it did when it
     * meant "Allow for this chat".
     */
    public static final String SESSION_KIND = "allow_always";

    /** The kind of the "Always" option; no command answers it, so it is only ever picked by hand. */
    public static final String ALWAYS_KIND = "allow_project";

    /** The ACP kind of a request to leave plan mode. */
    private static final String SWITCH_MODE = "switch_mode";

    /** The rule of changes to files inside the project. */
    public static final String EDIT_RULE = "edit:project";

    /** How long an answer lasts. */
    public enum Scope {
        ONCE,
        SESSION,
        ALWAYS
    }

    /** What a remembered answer is about. */
    public enum Kind {
        COMMAND,
        EDIT,
        OTHER
    }

    /**
     * A rule a request produces: its {@code key}, what it is about, the command prefix or command it names (or the
     * request's title, for {@link Kind#OTHER}), and whether it may be kept for the project ("Always").
     */
    public record Rule(String key, Kind kind, String subject, boolean mayBeAlways) {}

    /** An answer from the card in the agent's terms: the option to send (null: none, the request ends) and its scope. */
    public record Choice(@Nullable String optionId, Scope scope) {}

    private PermissionScopes() {}

    // --- commands ----------------------------------------------------------------------------------------

    /** Shell syntax that chains, pipes, redirects or substitutes: a command with any of it has no prefix. */
    private static final Pattern COMPOUND = Pattern.compile("[;&|<>`$()\\n\\r\\\\]");

    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9._:+@/=-]+");

    /**
     * A program as a rule may name it: a plain name or path. No assignment ({@code CI=1 npm}, which would make the
     * rule {@code CI=1} plus any program), quote, brace or glob, which the shell would turn into another program
     * ({@code "sudo"}, {@code {sudo,}}, {@code su?o}).
     */
    private static final Pattern PROGRAM = Pattern.compile("[A-Za-z0-9._+@/-]+");

    /**
     * Programs whose arguments are code, or that run another command or reach another machine: allowing one call of
     * them must not allow the next, so they never get a prefix.
     */
    private static final Pattern RUNS_CODE = Pattern.compile(
            "(?:[a-z]*sh|python[0-9.]*|py|pypy[0-9.]*|node(?:js)?|deno|bun|bunx|npx|pnpx|uvx|ruby|irb|perl[0-9.]*"
                    + "|php[0-9.]*|lua[0-9.]*|tclsh|rscript|osascript|pwsh|powershell|cmd|env|xargs|sudo|doas|su"
                    + "|nohup|time|timeout|nice|ionice|exec|eval|command|builtin|busybox|watch|parallel|find"
                    + "|awk|gawk|sed|jshell|groovy|kotlinc|scala|java|jbang|sqlite3|psql|mysql|ssh|mosh|telnet"
                    + "|scp|sftp|rsync|start|open|xdg-open|runas|call|source|wsl|script"
                    // and those that run the program named after them (strace python x.py, flock f rm …)
                    + "|strace|ltrace|stdbuf|taskset|setsid|flock|unshare|chroot|pkexec|systemd-run|xcrun|chrt"
                    + "|firejail|bwrap|nsenter|valgrind|gdb|lldb|fakeroot|proot|unbuffer|torsocks|proxychains[0-9]*"
                    + "|caffeinate|dbus-run-session|catchsegv|runuser|setpriv|prlimit|cgexec|numactl|nix-shell"
                    + "|direnv|entr|hyperfine)",
            Pattern.CASE_INSENSITIVE);

    /**
     * Subcommands that run the command or code given after them ({@code npm exec}, {@code uv run},
     * {@code docker run}, {@code kubectl exec}), or set up what later commands run ({@code git config}): a prefix
     * ending in one would allow any program at all.
     */
    private static final Set<String> RUNS_ARGUMENT = Set.of(
            "exec",
            "x",
            "dlx",
            "run",
            "run-script",
            "shell",
            "eval",
            "sh",
            "bash",
            "do",
            "with",
            "debug",
            // and those that set up what later commands run (git config core.sshCommand, an alias)
            "config",
            "alias",
            // and those whose own subcommands run code (git submodule foreach, docker compose run, git rebase -x,
            // git bisect run, gh extension exec, git difftool -x)
            "submodule",
            "foreach",
            "compose",
            "rebase",
            "bisect",
            "extension",
            "filter-branch",
            "difftool",
            "mergetool");

    /**
     * Options that run a program or write a file of the caller's choosing ({@code git fetch --upload-pack=…},
     * {@code go test -exec …}, {@code git grep -O…}, {@code git log --output=…}): a command with one has no prefix,
     * as a rule for its program and subcommand would allow them too. Matched as the word, or the word then {@code =}.
     */
    private static final Set<String> RUNS_OPTION = Set.of(
            "--upload-pack",
            "--receive-pack",
            "--exec",
            "-exec",
            "--open-files-in-pager",
            "--output",
            "--config",
            "--script-shell",
            "--shell",
            "--pager");

    /**
     * The key allowing {@code command} again remembers: {@code shell:} its program and its plain subcommand
     * ({@code git status}, {@code mvn test}), so allowing {@code git status} does not allow {@code git push}; never
     * broader. A command whose second word is not a plain subcommand (a flag such as {@code git --no-pager push} or
     * {@code bash -c}, a path, an assignment, or nothing), a program that runs code, other commands or another
     * machine (a shell, {@code python}, {@code env}, {@code sudo}, {@code ssh}, …), a subcommand that runs its
     * argument ({@code npm exec}, {@code uv run}), and a command that chains, pipes, redirects or substitutes all get
     * {@code shell=} and their whole text, so allowing one allows only that text again. Pure.
     */
    public static String commandKey(String command) {
        String prefix = commandPrefix(command);
        return prefix != null ? "shell:" + prefix : "shell=" + command.strip();
    }

    /**
     * The prefix a rule for {@code command} may cover ({@code git status}), or null when it has none: see
     * {@link #commandKey}. Pure.
     */
    public static @Nullable String commandPrefix(String command) {
        String c = command.strip();
        if (c.isEmpty() || COMPOUND.matcher(c).find()) {
            return null;
        }
        String[] words = c.split("\\s+");
        if (words.length < 2
                || words[0].startsWith("-")
                || !PROGRAM.matcher(words[0]).matches()
                || runsCode(words[0])) {
            return null;
        }
        String sub = words[1];
        if (sub.startsWith("-")
                || !WORD.matcher(sub).matches()
                || sub.contains("/")
                || sub.contains("=")
                || RUNS_ARGUMENT.contains(sub.toLowerCase(Locale.ROOT))
                || runsCode(sub)) { // yarn node x.js, npm python …: the subcommand is itself a program
            return null;
        }
        for (int i = 2; i < words.length; i++) {
            if (runsOption(words[i])) {
                return null;
            }
        }
        return words[0] + " " + sub;
    }

    /** Whether {@code word} is an option that runs a program or writes a file it names ({@link #RUNS_OPTION}). */
    private static boolean runsOption(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        int eq = w.indexOf('=');
        String name = eq < 0 ? w : w.substring(0, eq);
        return RUNS_OPTION.contains(name) || word.startsWith("-O"); // git grep -O<pager>, -Ocmd
    }

    /** Whether {@code program} (a name or path, maybe with a Windows extension) runs code or other commands. */
    private static boolean runsCode(String program) {
        String name = program.substring(Math.max(program.lastIndexOf('/'), program.lastIndexOf('\\')) + 1);
        name = name.replaceFirst("(?i)\\.(exe|cmd|bat|com|ps1)$", "");
        return RUNS_CODE.matcher(name).matches();
    }

    // --- rules -------------------------------------------------------------------------------------------

    /** Whether {@code request} asks to change files: an edit, a delete or a move, or it carries a diff. Pure. */
    public static boolean isEdit(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        if (call == null) {
            return false;
        }
        String kind = call.kind();
        return "edit".equals(kind)
                || "delete".equals(kind)
                || "move".equals(kind)
                || !call.diffs().isEmpty();
    }

    /**
     * The command {@code request} runs, or null: an {@code execute} call that names it. Any other kind of call with a
     * {@code command} in its input (an MCP tool's {@code {host, command}}, a terminal tool) is not a shell command of
     * this folder, and must not share rules with one. Pure.
     */
    public static @Nullable String commandOf(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        String command = call == null || !"execute".equals(call.kind()) ? null : call.command();
        return command == null || command.isBlank() || isEdit(request) ? null : command.strip();
    }

    /**
     * The rule remembering an answer to {@code request} would keep, or null when none may be kept (it is asked about
     * every time). A change may be remembered only when every file it names is somewhere the editor would write for
     * the agent ({@link AcpFsGuard#checkWrite}: inside {@code folder}, not through a link, not in version-control
     * metadata, a project's {@code .editora} folder or {@code protectedDir}, the editor's own configuration); with no
     * folder it is never remembered. {@link Rule#mayBeAlways} says whether the kind of rule may be kept "Always" at
     * all; whether this request may is its caller's to decide, with the project.
     */
    public static @Nullable Rule ruleFor(
            AcpJson.PermissionRequest request, @Nullable Path folder, @Nullable Path protectedDir) {
        if (isEdit(request)) {
            return editsStayInside(request, folder, protectedDir) ? new Rule(EDIT_RULE, Kind.EDIT, "", true) : null;
        }
        String command = commandOf(request);
        if (command != null) {
            String prefix = commandPrefix(command);
            return prefix != null
                    ? new Rule("shell:" + prefix, Kind.COMMAND, prefix, true)
                    : new Rule("shell=" + command, Kind.COMMAND, command, false);
        }
        String kind = kindOf(request);
        AcpJson.ToolCall call = request.toolCall();
        String callTitle = call == null ? null : call.title();
        String title = request.title().isBlank() && callTitle != null ? callTitle : request.title();
        if (title.isBlank() || "execute".equals(kind)) {
            return null; // a command it does not name could be anything
        }
        if (SWITCH_MODE.equals(kind)) {
            // Leaving plan mode ("Ready to code?"): each plan is its own to approve, and the agent's own options
            // (Claude Code's "Yes, and auto-accept edits") are mode switches the scope menu must not replace.
            return null;
        }
        return new Rule("ask:" + kind + ":" + title, Kind.OTHER, title, false);
    }

    /** Whether every file {@code request}'s change names may be written for the agent in {@code projectRoot}. */
    public static boolean editsStayInside(
            AcpJson.PermissionRequest request, @Nullable Path projectRoot, @Nullable Path protectedDir) {
        AcpJson.ToolCall call = request.toolCall();
        if (projectRoot == null || call == null) {
            return false;
        }
        List<String> paths = new ArrayList<>();
        call.locations().forEach(l -> paths.add(l.path()));
        call.diffs().forEach(d -> paths.add(d.path()));
        if (paths.isEmpty()) {
            return false;
        }
        for (String p : paths) {
            try {
                AcpFsGuard.checkWrite(projectRoot, protectedDir, p);
            } catch (IOException | RuntimeException refused) {
                return false;
            }
        }
        return true;
    }

    // --- the card's options ------------------------------------------------------------------------------

    /**
     * {@code request} with the scope menu as its options: the agent's one-time allow, "Allow for this session",
     * "Always allow in this project" when {@code always} and {@code rule} may be kept so, then the agent's rejects as they were. Returns
     * {@code request} as it is when it has no one-time allow to answer with, or when one of its options already uses an
     * id of the menu's; with no rule, as it is too, but a change loses the agent's own standing allow. Pure.
     */
    public static AcpJson.PermissionRequest withScopes(
            AcpJson.PermissionRequest request, @Nullable Rule rule, boolean always) {
        AcpJson.PermissionOption once = optionOf(request.options(), "allow_once");
        if (once == null || request.isQuestion()) {
            return request; // a question is answered on its own card, never with a scope
        }
        if (rule == null) {
            // A change outside the project (or into the editor's own configuration) is allowed one at a time: the
            // agent's own standing allow would cover the next such change unseen.
            return isEdit(request)
                    ? new AcpJson.PermissionRequest(
                            request.title(),
                            request.options().stream()
                                    .filter(o -> !o.kind().equals("allow_always"))
                                    .toList(),
                            request.toolCall(),
                            request.sessionId())
                    : request;
        }
        for (AcpJson.PermissionOption o : request.options()) {
            if (o.optionId().equals(SESSION_OPTION) || o.optionId().equals(ALWAYS_OPTION)) {
                return request;
            }
        }
        List<AcpJson.PermissionOption> options = new ArrayList<>();
        options.add(new AcpJson.PermissionOption(once.optionId(), tr("agent.scope.once"), "allow_once"));
        options.add(new AcpJson.PermissionOption(SESSION_OPTION, tr("agent.scope.session"), SESSION_KIND));
        if (always && rule.mayBeAlways()) {
            options.add(new AcpJson.PermissionOption(ALWAYS_OPTION, tr("agent.scope.always"), ALWAYS_KIND));
        }
        for (AcpJson.PermissionOption o : request.options()) {
            if (o.kind().startsWith("reject")) {
                options.add(o);
            }
        }
        return new AcpJson.PermissionRequest(
                request.title(), List.copyOf(options), request.toolCall(), request.sessionId());
    }

    /** Whether {@code request}'s options are the scope menu ({@link #withScopes}). Pure. */
    public static boolean hasScopes(AcpJson.PermissionRequest request) {
        return request.options().stream().anyMatch(o -> o.optionId().equals(SESSION_OPTION));
    }

    /**
     * The answer to send the agent for option {@code chosen} of the card built from {@code original}: a scoped allow
     * is the agent's one-time allow, remembered by the editor. Anything else goes as it is. Pure.
     */
    public static Choice resolve(AcpJson.PermissionRequest original, @Nullable String chosen) {
        if (SESSION_OPTION.equals(chosen) || ALWAYS_OPTION.equals(chosen)) {
            AcpJson.PermissionOption once = optionOf(original.options(), "allow_once");
            return new Choice(
                    once == null ? null : once.optionId(),
                    SESSION_OPTION.equals(chosen) ? Scope.SESSION : Scope.ALWAYS);
        }
        return new Choice(chosen, Scope.ONCE);
    }

    /** The first of {@code options} of {@code kind}, or null. Pure. */
    public static AcpJson.@Nullable PermissionOption optionOf(List<AcpJson.PermissionOption> options, String kind) {
        for (AcpJson.PermissionOption o : options) {
            if (kind.equals(o.kind())) {
                return o;
            }
        }
        return null;
    }

    /**
     * What rule {@code key} covers, for the card and Settings: "commands starting with “git status”", "changes to
     * files in this project", "this exact command", "this same request". Pure.
     */
    public static String describe(String key) {
        AgentOutward.Kind outward = AgentOutward.Kind.ofRule(key);
        if (outward != null) {
            return tr("agent.outward.rule", AgentOutward.label(outward));
        }
        if (key.startsWith("shell:")) {
            return tr("agent.scope.rule.prefix", key.substring("shell:".length()));
        }
        if (key.startsWith("shell=")) {
            return tr("agent.scope.rule.command", key.substring("shell=".length()));
        }
        if (key.equals(EDIT_RULE)) {
            return tr("agent.scope.rule.edits");
        }
        int title = key.indexOf(':', "ask:".length());
        return tr("agent.scope.rule.same", title < 0 ? key : key.substring(title + 1));
    }

    /**
     * What a remembered answer to {@code request} would cover, from the request alone, as the card shows it: the
     * rule {@link #ruleFor} keeps for it, its folder checks aside. Pure.
     */
    public static String describe(AcpJson.PermissionRequest request) {
        if (isEdit(request)) {
            return describe(EDIT_RULE);
        }
        String command = commandOf(request);
        if (command != null) {
            return describe(commandKey(command));
        }
        return describe("ask:" + kindOf(request) + ":" + request.title());
    }

    /** {@code request}'s ACP kind, {@code other} when it names none. Pure. */
    private static String kindOf(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        String kind = call == null ? null : call.kind();
        return kind == null ? "other" : kind;
    }
}
