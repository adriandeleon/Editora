---
title: Command line
description: Command-line flags for opening files, projects, config folders, and the focus modes, and running .http files from the command line.
category: Help
order: 5
---

Editora takes a few command-line arguments. With the native installers the
launcher binary accepts them; from source, build the jar and pass them to it:
`java -jar target/Editora-*.jar <flags>`.

## Where is the launcher?

The examples on this page write the launcher as `editora`. Whether that command
exists depends on how you installed:

| Package | Launcher |
| --- | --- |
| **Linux `.deb`** | `editora` on your `PATH` (a `/usr/bin/editora` link to `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` on your `PATH` after `./install.sh` (`~/.local/bin/editora`, or `/usr/local/bin/editora` with `sudo`); or run `./Editora/bin/Editora` in place |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; no `editora` command is added, so add your own symlink if you want one |
| **Linux `.AppImage`** | The `.AppImage` file itself; nothing is added to your `PATH` |
| **macOS `.dmg`** | The installed application's own launcher; no `editora` command is added to your `PATH` |
| **macOS Homebrew cask** | The same as the `.dmg`: the app goes to Applications, and no `editora` command is added to your `PATH` |
| **Windows `.msi`** | `editora` on your `PATH`: the installer adds Editora's folder to it (and removes it on uninstall). For what prints in the terminal, use `editora-cli` (see below) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (needs JDK 25) |

On Linux, `bin/editora` is a small script that starts the app (`bin/Editora`) with
`MALLOC_ARENA_MAX=2`, which keeps the C library from setting aside memory per thread
and lowers Editora's memory use; a value you set yourself is kept. The `.deb` and
tarball menu entries, the `editora` command and the AppImage all start through it; the
`.rpm`'s menu entry starts `bin/Editora` directly.

Where there is no `editora` command, substitute the launcher in the examples.

On Windows, `Editora.exe` is a window program: it opens files from any
terminal, but whatever it prints is lost and the terminal does not wait for it.
Beside it is a console launcher, **`editora-cli.exe`**, for the commands that
print: `editora-cli --version`, `editora-cli --help` and
`editora-cli http api.http` write to the terminal and return their exit status.

## Flags

| Flag | Effect |
| --- | --- |
| `--version`, `-V`, `-v` | Print the version and exit (no GUI) |
| `--help`, `-h` | Print usage and exit (no GUI) |
| `--config-dir <path>`, `--config-dir=<path>` | Use this config folder (or set `EDITORA_CONFIG_DIR`) |
| `--dev` | Use an isolated `~/.editora-dev/` config |
| `--project <dir>`, `--project=<dir>` | Open this folder as a project (if projects are enabled). A folder given on its own, as in `editora .`, does the same |
| `--new-file[=name]` | Open a new untitled buffer (optionally named) |
| `--zen` | Start in Zen mode (session-only) |
| `--expert` | Start in Expert mode, a lighter focus mode (session-only) |
| `--simple` | Start in Simple UI mode (session-only) |
| `--agent` | Open the AI Agent in the [agent layout](/docs/ai#agent-layout): the chat has the window, and files it shows open beside it. With a folder, as in `editora --agent .`, it is that project's window |
| `--prompt <text>`, `--prompt=<text>` | Send `<text>` to the AI Agent once the window is open, as in `editora --agent . --prompt "Fix the failing tests"` (implies `--agent`) |
| `--resume` | Reopen the project's last AI Agent chat (implies `--agent`); with `--prompt`, the prompt goes to that chat |
| `--ade` | Open the ADE, the agent sessions window (alpha), instead of the IDE; with `--project <dir>`, on that folder. Files named with it still open in the IDE. Settings → Workspace → **Start with** picks the window a plain launch opens |
| `--minimized` | Start the ADE behind its [tray icon](/docs/ade#the-tray-icon), or minimized when the icon is off or none comes (implies `--ade`). It is what [starting at login](/docs/ade#starting-at-login) runs |
| `--disable-plugins` | Start with no plugin loaded (session-only) |
| `--single-window[=project]` | Open just one window, not the whole saved set (session-only) |
| `--no-session` | Open only the files given here; don't restore the saved session |
| `--new-instance` | Start a separate editor process instead of handing the launch to the one already running on the same config folder |
| `--diff-ui LEFT RIGHT` | Open files or folders in an isolated comparison workspace |
| `--wait`, `-w` | Return only when the files given are closed (see [Editora as git's editor](#editora-as-gits-editor)) |
| `-` | Read standard input into a new tab (see [Piping into Editora](#piping-into-editora)) |
| `--report` | Write a redacted problem report (system details and the last two session logs) to the current folder and open a GitHub issue for it, without starting the editor (see [Reporting a problem](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Every argument after it is a file (see [Opening files](#opening-files)) |

An option Editora does not define stops the launch: `editora --config-dri /tmp/x`
prints `Editora: unknown option: --config-dri` and how to get help, and exits
with status 2 before any window opens, rather than starting on your real
settings. This holds for an option with one dash too. The JVM options a
launcher can leave among the arguments (`--add-exports`, `--add-opens`, `-p`)
are passed over, with their values.

`--single-window` opens exactly one window instead of restoring every window
that was open at last quit: bare, it opens the no-project window; with a name
(`--single-window=MyProject`), that project's window (falling back to no-project
if no project matches). It's session-only, so your saved multi-window layout is
untouched and the next normal launch restores everything.

`--no-session` skips the saved session's files entirely and opens only what you
named on the command line. It's for launching from a file manager or a script,
where restoring the last session only costs time: every restored file is a
buffer to load and, once shown, a file to highlight and a language server to
run, for files you didn't ask to see. It is also session-only, so your saved tabs are
left as they were and are not replaced by the files you opened.

`--disable-plugins` loads no plugin at all for the session, whatever Settings
→ Plugins says, and saves nothing: it is the way out of a plugin that hangs or
breaks Editora at startup. Settings → Plugins and the Doctor say when it is on.
Switch the plugin off or remove it there; **Restart Now** starts Editora again
without the flag. See [Plugins](/docs/plugins#if-a-plugin-breaks-startup).

## Editora as git's editor

With `--wait` (or `-w`) the command returns only when the files it opened are
closed, which is what git and other tools expect of an editor:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` then opens the message in Editora: write it, save, and close the
tab to go on. The files open where any launch's do, in the running editor. If
none is running, one is started, and it stays open afterwards. With several
files, the command waits for all of them. Quitting Editora ends the wait too.

With `--diff-ui` it waits until the diff window is closed, for `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

The exit status is 0 once everything is closed, 1 when the editor could not
start or ended without closing the files (a crash, say), and 2 for a usage
error, such as `--wait` with nothing to wait for. Ctrl+C ends the wait and
leaves the tab open. `--wait` cannot be combined with `--new-instance` or
`--disable-plugins`. On Windows, use `editora-cli` in place of `editora`.

## Piping into Editora

`-` reads standard input:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- When the command ends within a second, its output opens in a new tab named
  *stdin*, to edit and save like any unsaved text.
- When it is still running, or prints more than 16 MB, the tab is read-only and
  follows it as a [log](/docs/log-viewer): levels are coloured, and the filter
  and Follow work. As with any log stream, a very long one keeps only its end.
  Closing the tab ends the command.

The input is read as UTF-8. Add `--wait` to have the command return only when
the tab is closed. A file that is really called `-` opens with `editora ./-`.

## Running .http files

`editora http` runs the requests of one or more `.http` files without opening a
window, for CI and scripts, in the manner of JetBrains' `ijhttp`:

```bash
editora http api.http
```

Each file runs as **Run All** runs it in the editor: its requests in order, one
cookie jar, later requests reading earlier responses, and each request's
`# @assert` checks and JavaScript handlers after its response (see the
[HTTP client](/docs/http-client-scripts)). It prints each
response and each test result. Environment files are found as the editor finds
them.

| Option | Effect |
| --- | --- |
| `-e`, `--env <name>` | Use environment `<name>` from the env files |
| `--env-file <file>` | The public env file (default: `http-client.env.json`, found as the editor finds it) |
| `--private-env-file <file>` | The private env file (default: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Set a variable over the env files; repeat it for more |
| `-P`, `--private-env-variables <name=value>` | The same, with the value masked in what is printed |
| `-L`, `--log-level <level>` | `BASIC` (the default), `HEADERS`, or `VERBOSE` (bodies too) |
| `-r`, `--report[=<dir>]` | Write a JUnit XML report to `<dir>/report.xml` (`reports` by default) |
| `--no-scripts` | Don't run JavaScript handlers or pre-request scripts, which need Node.js |
| `--node <path>` | The Node.js that runs them (default: `node`) |
| `-h`, `--help` | Print the options and exit |

Secrets (`$processEnv`, `$env`, `$dotenv`) are read and scripts run without
asking: running the command is the consent the editor would ask for. The exit
status is 0 when every request got a response and every test passed, 1 when a
request failed or was not sent, a test failed or a handler stopped with an
error, and 2 for a usage error, such as an unknown option, a file that can't be
read or an environment no env file defines. A status such as 404 alone is not a
failure; an `# @assert` says what is expected. On Windows, run it as
`editora-cli http …`.

## Connecting an agent over MCP

`editora mcp` serves Editora's [MCP tools](/docs/mcp) over standard input and
output, for an agent that starts its MCP servers as programs. It finds the
running editor by itself, so it is set up once:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Copy Connect Command** on Settings → MCP Server copies that line with your
install's launcher in place of `editora`. The command opens no window; Editora
has to be running with its MCP server on for the tools to work. Pass
`--config-dir <path>` or `--dev` to reach an Editora started with them; without
them, `EDITORA_DEV=1` does what `--dev` does and `EDITORA_CONFIG_DIR` names the
config folder, as for Editora. `--root <folder>` (an absolute path) makes the
tool calls that name no file, such as a search or the Git status, be about that
folder rather than the focused window's; Editora's own agents pass it. On
Windows, use `editora-cli mcp`.

## Opening files

Pass one or more file targets, each optionally with a line and column:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Each target opens in its own focused tab and jumps to the given position. File
targets, `--project`, and `--new-file` combine, so you can open a project and
jump into a file in one command.

Every argument after `--` is a file, so `editora -- -notes.txt` opens a file
whose name starts with a dash. There, a lone `-` is a file name too.

## One editor, not two

If Editora is already running on the same config folder, a second launch **goes
to the running editor and exits**. The running process is reused, with its
language servers and its memory, and no second editor is started. What the
running editor does depends on what the launch asked for:

| Launch | Result |
| --- | --- |
| Files (`editora notes.md`) | The files open in a new window, or in the window of an open project they belong to |
| `--project <dir>` | That project's window opens, or comes forward if it is already open; files named with it open as tabs in that window |
| `--new-file` | The new buffer opens in a new window |
| `--diff-ui LEFT RIGHT` | The comparison opens in its own window |
| `--ade` | The ADE window opens, or comes forward if it is already open (also from behind its tray icon) |
| `--minimized` | The ADE window opens behind its tray icon; one already open stays where it is |
| Nothing to open (`editora`, or the application icon) | The editor's current window is brought to the front |

Files open in a **new window**, brought to the front, with any focus mode
you asked for (`--expert`, say) applied to it, so a desktop entry like "Editora
Expert Mode" still opens in Expert Mode. The window you were working in is left
alone: the files do not arrive as tabs in it, and its chrome is not restyled.

The exception is a file that is **already open**. The window holding it is
brought forward instead of opening it twice, because two independent buffers
over one file lose edits: saving one leaves the other stale.

Files inside the folder of a project that is **open in a window** go to that
window, as they do with `code FILE` or `idea FILE`: running
`editora src/App.java` from a terminal in your project opens it beside the
project's other files, with its build, run configurations and trust, instead
of in a window with no project.

These windows are left out of your saved layout, so a file opened from the file
manager doesn't come back as an empty window on the next launch.

The handoff exists because on Linux and Windows a file manager passes the path
as a command-line argument, which starts a new process. Without the handoff,
clicking a file pays a full cold start and leaves a second editor resident.
macOS does not have the problem, because Finder delivers an event to the running
app, and the handoff routes into that same code path.

Two kinds of launch always start their own process:

- anything passing **`--new-instance`**
- `--disable-plugins`, since the running editor has its plugins loaded

An instance is scoped to its **config directory**. `--dev` and `--config-dir`
do not opt out of the handoff; they choose which folder, and so which running
editor, a launch belongs to. A `--dev` launch goes to the editor already running
on `~/.editora-dev/`, never to your everyday one, and two `--config-dir`
sessions stay independent. If the handoff fails for any reason, the launch
starts its own editor.

`--new-instance` gives two processes on one config folder. Neither overwrites
the other's settings or data, but each sees the other's changes only after a
restart; see
[Configuration](/docs/configuration#two-editors-on-one-config-folder).

## Opening files from the file manager

Editora registers itself as a text editor with the desktop, so it shows up where
your file manager offers a choice of application. What the installer can claim
differs by platform:

| Package | Registration |
| --- | --- |
| **Windows `.msi`** | Editora appears under Explorer's *Open with* for the text and source types it edits |
| **Linux `.deb`** | An *Open With* entry and an `editora` command on your `PATH`; it also sets *Editora Expert Mode* as the system default text editor, which your own per-user choice still overrides |
| **macOS `.dmg`** | Finder's *Open With*, via the app bundle's declared document types |
| **Linux `.rpm`** | No association — run `/opt/editora/bin/Editora`, or open files from inside Editora |
| **Linux `.tar.gz`** | `install.sh` adds an application-menu entry and the `editora` command |
| **Linux `.AppImage`** | Nothing is registered — the file runs in place |

Windows hands a file manager's chosen file to an application as a command-line
argument, and nothing maps an extension to Editora unless the installer says
so. The MSI registers Editora for those types, which is what lets a file
manager hand it a file.

**It doesn't take over your existing defaults.** On Windows 8+ the shell's
per-user choice wins over anything an installer writes, so a type you already
open with something else keeps opening with it and Editora is offered
alongside. An extension nothing else claims does open with Editora, which is the
intended result for types such as `.tfvars`.

The list is every extension Editora resolves to a language, minus `.html`,
`.htm`, `.xhtml` and `.svg`, which are left to the browser and the image viewer.
The Linux package makes the same choice, so the two installers claim the same
types.

## Examples

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` and `--simple` only affect the current session; they don't change your
saved preferences. The config-folder flags are documented in
[Configuration](/docs/configuration).
