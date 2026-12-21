package com.editora.process;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every place Editora starts a child process, classified by which locale the child gets.
 *
 * <p>{@code LC_ALL=C} is for output Editora <em>parses</em>. It was once the default for everything, which
 * broke the user's own programs, builds and language servers on any path or text outside ASCII. The split is
 * only as good as the call sites, and a new one written by analogy with the nearest existing one would
 * silently pick a side. So the sides are written down here: a file that starts spawning processes fails this
 * test until someone decides, on purpose, which locale its child needs.
 *
 * <p>The two rules: <b>parse-stable</b> ({@code ProcessRunner.run}/{@code runBytes}/{@code applyStandardEnv})
 * only where the output is parsed or only the exit code matters; <b>user locale</b>
 * ({@code runInUserLocale}/{@code applyUserEnv}) for anything long-lived, anything whose output the user
 * reads, and any JVM tool handed the user's paths.
 */
@Tag("guard")
class ChildLocalePolicyTest {

    private static final Path MAIN = Path.of("src/main/java/com/editora");
    private static final String RUNNER = "process/ProcessRunner.java";

    private static final Pattern PARSE_STABLE =
            Pattern.compile("ProcessRunner\\s*\\.\\s*(?:run|runBytes|applyStandardEnv)\\s*\\(");
    private static final Pattern USER_LOCALE = Pattern.compile("ProcessRunner\\s*\\.\\s*"
            + "(?:runInUserLocale|runLiveInUserLocale|runWithInputInUserLocale|runScrubbed|applyUserEnv)\\s*\\(");
    /** Starting a process any other way (pty4j's builder included) bypasses both environments and the augmented
     *  PATH. */
    private static final Pattern RAW_SPAWN =
            Pattern.compile("new\\s+(?:Pty)?ProcessBuilder\\s*\\(|getRuntime\\(\\)\\s*\\.exec\\s*\\(");

    /** Output is parsed, or only the exit code is read: these may start a child with {@code LC_ALL=C}. */
    private static final Set<String> PARSE_STABLE_FILES = Set.of(
            "browser/PosixPipeLaunch.java", // mkfifo: its failure is read into a log line
            "activity/MemoryReaders.java", // `ps` (macOS) and `tasklist` (Windows): memory columns, parsed
            "crypto/Pinentry.java", // `gpgconf --list-dirs homedir`: a path
            "dap/AdapterDetection.java", // probe(): `node --version` (also js-debug's minimum), `python -c "import
            // debugpy"`
            "dap/JsSessions.java", // where a remote host's vscode-js-debug is: a path
            "dap/PythonSessions.java", // whether debugpy, and pytest for a test, import on a remote host (exit codes)
            "dap/DotnetLaunch.java", // `dotnet build -getProperty:TargetPath`: the assembly to debug
            "dap/LocalProcesses.java", // Windows: Win32_Process command lines, parsed
            "tray/Autostart.java", // Windows: `reg query/import/delete` of the start-at-login Run value, parsed
            "dap/RustLaunch.java", // Cargo's JSON artifact messages, parsed for the executable to debug
            "diagram/DiagramRenderer.java", // detect(): --version / --help
            "doctor/DoctorProbes.java", // version probes
            "git/BuildCheckout.java", // git rev-parse of the build's own checkout
            "git/GitService.java", // background reads: porcelain output
            "git/SshHosts.java", // ssh -G: its hostname line
            "git/QuietGit.java", // settings sync: hooks are off, and push rejections are read from the output
            "git/RepoFilters.java", // git config --get-regexp: the filter keys, parsed
            "github/GitHubService.java", // gh JSON
            "install/InstallService.java", // `npm root -g`: a path
            "lsp/JavaServerEnvironment.java", // whether a host's jdtls is the launcher script (exit code)
            "lsp/LspManager.java", // `command -v` on a remote host: whether a server is there (exit code)
            "lsp/RemoteJavaRuntimes.java", // a host's JDK folders and their release versions
            "mermaid/Mermaid.java", // detect() + maid's JSON report
            "run/RunService.java", // `java -version`
            "run/RuntimeProbe.java", // the Run/Debug runtime chip: `java -XshowSettings`, `--version`
            "toolchain/JkitCli.java", // jkit's --json documents and `jkit --version`
            "ui/AdeSetupCheck.java", // `git config --get-regexp`: the remote URLs that pick a forge
            "ui/NodeRunLauncher.java", // `node --version`: whether this Node strips TypeScript types
            "search/RemoteFiles.java", // rg --version and file lists on a remote host
            "search/Ripgrep.java", // rg --version
            "search/SearchService.java", // rg matches
            "typst/TypstRenderer.java", // detect()
            "io/Trash.java", // `gio trash` (exit code)
            "ui/EncryptionCoordinator.java", // `git ls-files --error-unmatch`: whether a file is tracked (exit code)
            "ui/FileWorkflowCoordinator.java", // pkexec probe + elevated save (exit code)
            "ui/GitPathScope.java", // `find` on a remote host: where a project's .git entries are
            "ui/PythonTestRunner.java", // `python -c "import pytest"`: whether pytest is there (exit code)
            "ui/TerminalCoordinator.java", // `ps -A -o ppid=,comm=` on a target: what a remote shell is running
            "update/InstallKind.java", // `rpm -q editora`: whether the rpm owns this install (exit code)
            "process/ProcessRegistry.java", // `kill -INT` before Stop escalates (exit code)
            "process/LsofListeningScan.java", // the Run pane's scan (macOS): `lsof -F` fields, parsed
            "process/NetstatListeningScan.java", // the Run pane's scan (Windows): `netstat -ano` + command lines
            "container/ContainerEngine.java", // the engine's inspect / ps output
            "deploy/Deployer.java", // a deployment folder's file listing on its host, and removing files there
            "deploy/LocalFiles.java"); // `git ls-files`: what a deploy sends

    /**
     * Long-lived, shown to the user, or a JVM tool on the user's paths: the inherited locale. The number is
     * how many such children the file starts at least — a count that drops means one of them went back to
     * the parse-stable environment (or to none).
     */
    private static final Map<String, Integer> USER_LOCALE_FILES = Map.ofEntries(
            Map.entry("agent/ProcessAcpTransport.java", 1), // the agent CLI
            // the ADE's headless browser: pages in the user's language; its log lines, which name a policy, are English
            Map.entry("browser/ChromiumProcess.java", 1),
            Map.entry("browser/PosixPipeLaunch.java", 1), // the same browser, started with its DevTools pipe
            Map.entry("claudecli/ClaudeCodeAgent.java", 1), // the claude program, less its ANTHROPIC_ variables
            Map.entry("build/BuildService.java", 1), // Maven/Gradle/npm/cargo/go builds
            Map.entry("build/BuildTool.java", 1), // `gradle tasks` (a JVM in the project dir)
            Map.entry("build/GradleHostClasspath.java", 1), // Gradle building a deployment's copy on its host
            // `env` on a run host: the variables a Spring Boot app run there inherits, its locale ones included
            Map.entry("run/HostEnvironment.java", 1),
            Map.entry("dap/ExternalLaunches.java", 1), // an external adapter (Delve, CodeLLDB, GDB, …)
            Map.entry("dap/JsSessions.java", 1), // the js-debug adapter (one helper: launch and attach)
            Map.entry("dap/PythonSessions.java", 1), // the debugpy adapter
            Map.entry("dap/JavaCompilation.java", 2), // javac of the user's file, here and on its host
            Map.entry("dap/jvm/JvmDebugAdapter.java", 1), // the debugged program, when the client cannot start it
            Map.entry("diagram/DiagramRenderer.java", 2), // render + export, scrubbed (PlantUML is a JVM)
            Map.entry("externaltool/ExternalToolService.java", 1), // the user's own filters
            Map.entry("format/PythonFormatter.java", 1), // Ruff/Black on the user's file names (decision 4)
            Map.entry("git/GitService.java", 1), // user-initiated commands: they run the user's hooks
            Map.entry("github/GitHubService.java", 1), // a failed CI log, streamed to keep its tail: shown, not parsed
            Map.entry("harness/RunTools.java", 1), // the Editora Agent's run_shell: shown to the model, like a terminal
            Map.entry("install/InstallService.java", 5), // npm/pip/gem/… installs + tar extraction
            Map.entry("container/ContainerExecTarget.java", 1), // the engine's exec client of a container command
            Map.entry("wsl/WslExecTarget.java", 1), // wsl.exe, the launcher of a command in a WSL distribution
            Map.entry("lsp/LanguageServerSession.java", 1), // language servers
            Map.entry("install/JvmLspSmoke.java", 1), // a just-installed JVM language server, asked one request
            Map.entry("maven/MavenClasspathResolver.java", 1), // Maven on the user's project
            Map.entry("mermaid/Mermaid.java", 2), // render + export
            Map.entry("process/DesktopActions.java", 1), // terminal / file manager
            Map.entry("process/Relaunch.java", 1), // Editora itself, started again by Restart Now
            Map.entry("run/RunService.java", 1), // the user's program
            Map.entry("terminal/DesktopNotifier.java", 1), // a program's notification: notify-send, osascript, a toast
            Map.entry("terminal/LocalShell.java", 1), // the integrated terminal's shell
            Map.entry("terminal/PrimarySelection.java", 2), // wl-copy/xclip and wl-paste/xclip: the user's text
            Map.entry("terminal/TerminalImageCheck.java", 1), // a shell on a pseudo-terminal
            Map.entry("toolchain/JkitCli.java", 1), // a jkit install or upgrade: its progress lines are shown
            Map.entry("typst/TypstRenderer.java", 2), // render + export
            Map.entry(
                    "ui/AdeConfigRuns.java",
                    1), // a run configuration started from the ADE's Run pane: the user's program
            Map.entry("ui/PluginCoordinator.java", 1), // a plugin's own command
            Map.entry("web/HtmlPreviewService.java", 1)); // the browser

    /** Build their own {@code ProcessBuilder} and then apply one of the two environments above. */
    private static final Set<String> RAW_SPAWN_FILES = Set.of(
            "browser/ChromiumProcess.java", // the ADE's browser, with applyUserEnv
            "browser/PosixPipeLaunch.java", // the browser on its pipe, applyUserEnv; mkfifo, applyStandardEnv
            "dap/jvm/JvmDebugAdapter.java", // the debugged program, with applyUserEnv
            "dap/LocalProcesses.java", // powershell.exe for Win32_Process, applyStandardEnv
            "agent/ProcessAcpTransport.java",
            "claudecli/ClaudeCodeAgent.java", // applyUserEnv, then ClaudeCli.scrub
            "container/ContainerExecTarget.java", // the engine's exec client: the user's environment, here only
            "wsl/WslExecTarget.java", // wsl.exe: the user's environment, here only
            "build/BuildService.java",
            "dap/AdapterDetection.java", // the availability probe, applyStandardEnv
            "dap/ExternalLaunches.java", // an external adapter, applyUserEnv
            "dap/JsSessions.java", // the js-debug adapter, applyUserEnv
            "dap/PythonSessions.java", // the debugpy adapter, applyUserEnv
            "harness/RunTools.java", // the Editora Agent's run_shell, applyUserEnv like a terminal
            "install/JvmLspSmoke.java", // the post-install smoke: a JVM server, applyUserEnv like a session
            "lsp/LanguageServerSession.java",
            "process/DesktopActions.java",
            "process/LocalExecTarget.java", // what run() starts for a local working directory
            "process/ProcessRegistry.java", // `kill -INT` for Stop on a Python program, standard environment
            "process/Relaunch.java", // applyUserEnv: Editora itself, started again by Restart Now
            RUNNER, // the login-shell PATH probe
            "run/RunService.java",
            "terminal/LocalShell.java", // pty4j's PtyProcessBuilder, with applyUserEnv
            "terminal/PrimarySelection.java", // wl-copy/xclip -i fork and keep serving: output discarded, applyUserEnv
            "terminal/PtyChannel.java", // pty4j's PtyProcessBuilder, with its caller's applyUserEnv environment
            "terminal/TerminalImageCheck.java", // pty4j's PtyProcessBuilder, with applyUserEnv
            "ui/AdeConfigRuns.java", // a run configuration from the ADE's Run pane, applyUserEnv like RunService
            "web/HtmlPreviewService.java");

    @Test
    void onlyOutputParsersStartAChildInTheCLocale() throws IOException {
        Set<String> unexpected = new TreeSet<>(count(PARSE_STABLE).keySet());
        unexpected.removeAll(PARSE_STABLE_FILES);

        assertEquals(Set.of(), unexpected, """
                These files start a child with LC_ALL=C but are not known output parsers. That environment is \
                only for output Editora parses; a long-lived or user-facing child needs \
                ProcessRunner.runInUserLocale / applyUserEnv. Decide which it is, then list the file.""");
    }

    @Test
    void userFacingChildrenKeepTheUsersLocale() throws IOException {
        Map<String, Integer> found = count(USER_LOCALE);
        Map<String, String> regressed = new TreeMap<>();
        USER_LOCALE_FILES.forEach((file, atLeast) -> {
            int actual = found.getOrDefault(file, 0);
            if (actual < atLeast) {
                regressed.put(file, actual + " of " + atLeast);
            }
        });

        assertEquals(Map.of(), regressed, "user-facing children that no longer inherit the user's locale");

        Set<String> unlisted = new TreeSet<>(found.keySet());
        unlisted.removeAll(USER_LOCALE_FILES.keySet());
        assertEquals(Set.of(), unlisted, """
                These files start a child in the user's locale but are not listed. If Editora parses the \
                output, use ProcessRunner.run instead; otherwise list the file.""");
    }

    @Test
    void theOneParseStableChildOfTheDebuggerIsItsProbe() throws IOException {
        // The debugger starts both kinds. Its adapters (and JavaCompilation's javac) are counted above; what
        // may still use the C locale is the local availability probe and, for a remote file, the host's three
        // (whether debugpy imports there, and pytest for a test: exit codes; where its vscode-js-debug is: a
        // path), plus the Node version js-debug needs.
        Map<String, Integer> parseStable = count(PARSE_STABLE);
        int debugger = 0;
        for (String file : List.of("dap/AdapterDetection.java", "dap/JsSessions.java", "dap/PythonSessions.java")) {
            debugger += parseStable.getOrDefault(file, 0);
        }
        assertTrue(debugger <= 5);
        // The language server session has none at all.
        assertEquals(0, count(PARSE_STABLE).getOrDefault("lsp/LanguageServerSession.java", 0));
    }

    @Test
    void nothingStartsAProcessWithoutChoosingAnEnvironment() throws IOException {
        Set<String> unexpected = new TreeSet<>(count(RAW_SPAWN).keySet());
        unexpected.removeAll(RAW_SPAWN_FILES);

        assertEquals(Set.of(), unexpected, """
                These files start a process outside ProcessRunner's two environments (no augmented PATH, no \
                decision about the locale). Use ProcessRunner.run / runInUserLocale, or build the \
                ProcessBuilder and apply applyStandardEnv / applyUserEnv, then list the file.""");
    }

    /** {@code relative path → matches} over the production sources. {@code ProcessRunner}'s own definitions
     *  of the two environments are not call sites, so it is skipped for those patterns. */
    private static Map<String, Integer> count(Pattern pattern) throws IOException {
        assertTrue(Files.isDirectory(MAIN), "Run from the Maven project root");
        Map<String, Integer> found = new TreeMap<>();
        try (Stream<Path> files = Files.walk(MAIN)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String relative = MAIN.relativize(file).toString().replace('\\', '/');
                if (pattern != RAW_SPAWN && relative.equals(RUNNER)) {
                    continue;
                }
                Matcher m = pattern.matcher(stripComments(Files.readString(file)));
                int n = 0;
                while (m.find()) {
                    n++;
                }
                if (n > 0) {
                    found.put(relative, n);
                }
            }
        }
        return found;
    }

    /** Drops {@code //} and block comments, so a call named in prose (or a {@code {@link}}) is not counted. */
    private static String stripComments(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }
}
