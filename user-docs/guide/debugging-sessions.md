---
title: "Debug sessions & attaching"
description: "Several sessions at once, launch.json configurations, compounds, attaching to a running or remote program, and opening a core dump."
category: Run & debug
order: 3
---

Part of [Debugging](/docs/debugging), which starts a session, describes the Debug window and lists every debugger command.

Besides Start / Continue and **Debug File** on the current file, a session can
start from a launch.json configuration, a compound, a program that is already
running, a remote debug server or a core dump.

## Several sessions

Editora can debug several programs at once, each in a session of its own: a
server and its client, or a program and one of its tests. Start debugging
another file while a session runs, with F5, **Debug File** or **Debug Test at
Caret**, and Editora asks what to do:

- **Debug Both** debugs the new file in a session of its own, beside the one
  that runs.
- **Stop and Debug** stops the session and debugs the new file instead.
- **Cancel** leaves things as they are.

![The question Debug Another File?: main.go is being debugged. Debug shelf_test.go as well, in a session of its own, or stop main.go and debug shelf_test.go instead? with Stop and Debug, Cancel and Debug Both buttons](/screenshots/docs/debug-both-question.png "Debugging another file while a session runs asks first.")

While a session is paused, F5 continues it instead of asking, so start another
file then with **Debug File** or **Debug Test at Caret**. **Debug Both** is
offered beside a session that has started: while one is still getting ready
(its build, say), the question has **Stop and Debug** and **Cancel** only.
Asking to debug a file that a session already debugs starts nothing: that
session is shown, and the status bar says so.

With two sessions or more, a row of tabs at the top of the Debug window has one
tab per session, with its file (or its test) and its state, such as *main.go ·
suspended*. Click a tab to show that session. Each session has its own console,
call stack, variables and [Debug History](/docs/debugging-threads#debug-history). The toolbar, the
debugger keys, the execution line, inline values and hovers follow the session
shown. A session that stops is shown by itself, so you see where it stopped;
a stop on a [recording breakpoint](/docs/debugging-breakpoints#recording-breakpoints) doesn't switch.
Breakpoints, Mute, exception breakpoints and hexadecimal values apply to every
session.

![The Debug window with two Go sessions: tabs main.go · suspended and TestCheckoutTotals · suspended above the toolbar, Stop All at the right, and the test's session shown, paused at line 8 of shelf_test.go with lines and total in Variables](/screenshots/docs/debug-sessions.png "A program and one of its tests, each in a session of its own.")

**Stop** stops the session shown. **Stop All**, at the right of the tabs while
two or more sessions run, ends them all; it is also in the **Run** menu and in
the palette as **Debug: Stop All Sessions** (`debug.stopAll`). A session that
ends keeps its tab and its output, marked *ended*, until you close the tab with
its ×, or with **Debug: Close Ended Session** (`debug.closeEndedSession`) while
it is shown. **Debug: Switch Debug Session…** (`debug.switchSession`) picks the
session to show from the keyboard. A window keeps up to eight sessions: past
that, a new one takes the place of the oldest ended one.

A [launch.json configuration](#launchjson-configurations) started while a
session runs is debugged beside it, as in VS Code, without asking. A
[compound](#compounds) starts several programs together, and a Python
program's [subprocesses](/docs/python#debugging) get sessions of their own.

## launch.json configurations

**Debug: Start Configuration…** (`debug.startConfiguration`, in **Run ▸ Launch
and Attach**) lists the configurations of the project's `.vscode/launch.json`, or
of the nearest one above the active file, and its [compounds](#compounds), and
starts the one you pick as VS Code would. A configuration started while a
session runs is debugged beside it, in a session of its own
([Several sessions](#several-sessions)). Type to filter the list; the configuration you started last is
listed first. With no `launch.json`, the status bar says so.

| `type` | Debugger |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, for Rust, C or C++. Its `cargo` field runs Cargo first and debugs the program Cargo built |
| `gdb` | GDB's own debug adapter mode (GDB 14 or later); attaches by `pid` |
| `cppdbg` | GDB, or CodeLLDB when `MIMode` is `lldb`; attaches by `processId` |
| `go` | Delve, with `exec` for a program you built yourself; `"mode": "remote"` with a `port` attaches to a headless Delve ([Attach to a remote Go program](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; an attach connects to its `connect` address |
| `node`, `pwa-node` | vscode-js-debug; an attach connects to its `address` and `port` |
| `java` | the Java debugger: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` and `env`; it can't attach (use [Debug: Attach](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, `program` being the built assembly; attaches by `processId` |
| `rdbg` | rdbg, with `useBundler` for `bundle exec`; an attach connects to a local `debugPort` |
| `php` | PHP Debug; without a `program`, it listens for Xdebug |
| `bashdb` | Bash Debug, which launches a script under bashdb; it can't attach |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), which launches its `program` (`lua` and `file`) with its `args`; it can't attach |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), which launches a `script` (a file or a command) with its `args`; it can't attach |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug driving a [browser](/docs/javascript-typescript#debugging-in-a-browser): a launch needs a `url` or a `file`; an attach connects to its `port` |
| `firefox` | vscode-firefox-debug driving [Firefox](/docs/javascript-typescript#debugging-in-a-browser), launched or attached to |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), which runs a Mix `task` with its `taskArgs`; it can't attach |

A [debug adapter of your own](/docs/debugging-adapters#debug-adapters-of-your-own) is used by its
`type` too. Any other type, such as C# Dev Kit's `dotnet` or the Dart
extension's `dart`, is refused with a message; Dart and Flutter start from
[Start / Continue](/docs/dart#debugging) instead.

The file is read as VS Code reads it: comments and trailing commas are allowed,
and a configuration's `linux`, `osx` and `windows` parts apply on that system,
merged into the rest (an `env` in both has the variables of both). An
`envFile` (`.env` syntax) is read when the session starts, after the
`preLaunchTask`, and its variables are added to `env`, which wins where both
name one, whichever debugger runs the configuration. An `attach`
configuration for Python or Node.js is sent as written, so its
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` or `skipFiles` apply.

- **Variables:** `${workspaceFolder}`, `${file}` and the rest of the `${file…}`
  family, `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` and `${pathSeparator}` are filled in. `${input:id}` asks for
  its value once per start, as a list to pick from (`pickString`) or a prompt
  (`promptString`), before anything runs. `${command:…}` and `${config:…}` name
  VS Code's own commands and settings, so they are refused with a message.
- **`preLaunchTask`:** a task of `.vscode/tasks.json` that is a `shell` or
  `process` command runs first, in the Debug console, after Editora saves the
  folder's edited files. The command is the folder's own code, so in a folder
  you have not trusted it first asks you to
  [trust the folder](/docs/workspace#trusted-folders), naming the command;
  declining runs nothing. **Restart** runs the task again. It runs in the
  folder its `options.cwd` names, with its `options.env`, and an `${input:…}`
  it uses is asked for too. Any other kind of task, or one with `dependsOn`,
  isn't run: the status bar says to run it yourself first. Neither is a
  background task (`isBackground`, a watcher or a server), which never ends:
  start it yourself, then start the session.
- **`postDebugTask`:** a task of `tasks.json`, of the same kinds, that runs
  when the session ends, in the Debug console after the program's output.
  **Restart** runs it before the `preLaunchTask` and the new launch, as VS Code
  does, and launches again even when the task fails.
- **`serverReadyAction`:** Editora watches the program's output for the
  server's address, and the first time it sees it, opens the address or
  debugs it:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: a regular expression looked for in each line of output, in
    any case, with colour codes taken out. It is `listening on.* (https?://\S+|[0-9]+)`
    when you leave it out, which matches "listening on port 3000" and
    "Now listening on: https://localhost:5001".
  - `uriFormat`: the address made of what the pattern's first group caught,
    with `%s` standing for it. A port number gives `http://localhost:%s` and
    an address gives itself. A pattern with no group uses `uriFormat` as it is.
  - `action`: `openExternally` (the default) opens the address in your
    browser. `debugWithChrome` and `debugWithEdge` open it in Chrome or Edge
    under the debugger, in a session beside the server's, with `webRoot`
    (the workspace folder unless you set it) for the page's scripts.
    `startDebugging` starts another configuration: the one called `name`, or
    the one given as `config`.
  - `killOnServerStop`: when the server's session ends, the session the
    address started stops too.

  The Debug console says what was done with the address. The program's output
  is watched in the Debug console only: a program you run in a Terminal tab
  ([program input](/docs/debugging#program-input-in-the-debug-console)) isn't watched.

## Compounds

A compound starts several configurations together, each in a session of its
own ([Several sessions](#several-sessions)), in the order it lists them: a
server and its client, say. It comes from the project's `.vscode/launch.json`,
or from the project's own saved run configurations.

A **launch.json compound** is a `compounds` entry, read as VS Code reads it.
**Debug: Start Configuration…** lists it beside the configurations, as
*compound · 2 configurations*:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`: the configurations it starts, by name.
- `preLaunchTask`: a task that runs once, before any of them. Each
  configuration's own `preLaunchTask` still runs before that configuration.
- `stopAll`: stopping one session of the compound stops them all.

An `${input:…}` that several of its configurations use is asked once. When a
compound names a configuration that isn't in the file, nothing starts, and the
status bar names the missing one.

A **compound of run configurations** debugs the project's saved
[run configurations](/docs/run-debug#run-configurations) together. **Debug: Edit
Compounds…** (`debug.editCompounds`, in **Run ▸ Launch and Attach**) opens the
**Compounds** window: the project's compounds on the left and, for the one
selected, its **Name**, the **Run configurations to debug together** to tick,
and **Stopping one stops them all**. **Add** (`debug.addCompound`) makes a compound, **Remove**
deletes it, and **Debug** starts it. Every change is saved as you make it, with
the project. The ticked configurations start in the order the run
configurations are listed, each debugged as **Debug a saved run
configuration** debugs it, so each must be a kind that can be debugged (see
[What a configuration can launch](/docs/run-debug#what-a-configuration-can-launch)).

![The Compounds window: a compound named Server and worker on the left; on the right its Name, the list Run configurations to debug together with API server and Restock worker ticked and Web client and Price check not, Stopping one stops them all ticked, and Add, Remove, Debug and Close buttons](/screenshots/docs/debug-compounds.png "A compound of two saved run configurations, made in Debug: Edit Compounds….")

**Debug: Start Compound…** (`debug.startCompound`, in **Run ▸ Launch and Attach**) lists
both kinds, the project's own first. Type to filter; **New Compound…**, last in
the list, opens the Compounds window on a new one.

The sessions of a compound build at the same time. When the compound stops
them all, **Stop** in any of its sessions stops every one that still runs.
**Stop All** stops every session, compound or not, and a program that ends by
itself ends only its own session.

## Attach to Process

**Debug: Attach to Process…** (`debug.attachToProcess`, in **Run ▸ Launch and
Attach**) lists the Java, Node.js, Python, Go, Rust, C and C++ programs
running on this machine under your user, so you can attach to one without typing its address.
It is also the last row, *A program on this machine…*, of the
[Attach list](/docs/java#starting-a-java-session) a Java file shows once the project has
attached before. Type to filter the list. Programs listening for a
debugger come first:

- a **JVM** started with the JDWP agent as a server on a fixed port, such as
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (or
  `-Xrunjdwp:…`). A JVM started with `server=n` or `address=0` can't be
  attached to;
- a **Node.js** started with `--inspect`, `--inspect-brk` or `--inspect-wait`
  (port 9229 unless it names another);
- a **Python** program started under debugpy with
  `python -m debugpy --listen 5678 app.py`;
- any **Go** program, on Linux and macOS. Delve attaches to it by its process
  id, so it needs no flag; Editora tells a Go program by reading its
  executable;
- a **Rust**, **C** or **C++** program built with debug information, on
  Linux. CodeLLDB attaches to it by its process id. Editora tells a Rust
  program from a C or C++ one, listed as *Native (C, C++)*, by reading its
  executable. A program built without debug information isn't listed.

Each row names the main class, jar, script or program and the process id, and
below them the kind of program and where it listens, such as *Java · listening
on localhost:5005*, *Go · Delve attaches by process id* or *Native (C, C++) ·
CodeLLDB attaches by process id*. A program of these kinds that was started without debugging is
listed too, with what to start it with instead: *not started for debugging
(start it with --inspect)*. Picking such a row says the same in the status bar
and attaches nothing. With none of these programs running, the list says so.

![The Attach to Process list over Main.java: com.example.inventory.InventoryServer (pid 11), Java · listening on localhost:5005; server.js (pid 13), Node.js · listening on localhost:9229; worker.py (pid 15), Python · listening on localhost:5678; then com.example.inventory.ReportJob (pid 12) and watch.js (pid 14), not started for debugging, each with what to start it with](/screenshots/docs/debug-attach-to-process.png "Attach to Process: programs listening for a debugger come first, then those started without debugging.")

Picking a listening program attaches the right debugger to it and opens the
Debug window. **Stop** detaches: the program keeps running, and you can attach
again.

- **Java** attaches the way [Attach to Running Program](/docs/java#starting-a-java-session)
  does, through a Java file of the program's project: the active tab if it is
  one, else the first open Java tab. With no Java file open, the status bar
  asks you to open one, since the debugger finds the program's classes through
  it. The address is added to the project's Attach list, so
  **Debug: Reattach** goes back to it.
- **Node.js** attaches through vscode-js-debug, as
  [Attach to a running program](/docs/javascript-typescript#debugging) does.
- **Python** connects to debugpy inside the program, so Editora doesn't need
  a debugpy of its own. A program listening only on another network address of
  this machine, not on `localhost`, can't be attached to yet.
- **Go** attaches [Delve](/docs/go#debugging) to the process, with the breakpoints
  of the project's Go files. On Linux, a debugger may attach to a program it
  didn't start only when `kernel.yama.ptrace_scope` is 0, which many
  distributions don't make the default; `sudo sysctl kernel.yama.ptrace_scope=0`
  sets it until the next restart. Not on Windows.
- **Rust, C and C++** attach [CodeLLDB](/docs/rust#debugging) to the process by
  its process id. The same `ptrace_scope` setting applies. A macOS program keeps its debug information
  outside the executable, so it isn't listed there.

## Attach to a remote program

**Debug: Attach to Remote Program…** (`debug.attachRemote`, also in **Run ▸
Launch and Attach**) debugs a C, C++ or Rust program that runs on another
machine, in a container or on a board under a debug server: start it there
with `gdbserver :2345 ./app` (or `lldb-server gdbserver :2345 ./app`). Editora
asks for the server's address, such as `board:2345` (a port alone means this
machine), then for the program here: the same build, with its debug symbols,
so the debugger knows its functions and source lines. Last, when the program
was built in another folder over there, such as `/build/app` in a container,
give that folder, and leave it blank when the paths are the same: the debugger
then maps it to your project (or the program's folder) so your breakpoints
bind and every stop opens the file here. The answers are offered again the
next time.

C and C++ attach with the debugger chosen for them on **Settings →
Debugging** (CodeLLDB or GDB); Rust with CodeLLDB. The server holds the
program before its first instruction: Editora lets it run on to your
breakpoints instead of showing that stop. **Stop** ends the program, and the
server with it.

A [launch.json](#launchjson-configurations) `cppdbg` configuration with
`miDebuggerServerAddress`, or a `gdb` attach with a `target`, attaches the
same way, as in VS Code. Its `sourceFileMap` maps the folders, on GDB and on
CodeLLDB alike (an `lldb` configuration has CodeLLDB's own `sourceMap`):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## Attach to a remote Go program

**Debug: Attach to Remote Delve…** (`debug.attachRemoteGo`, also in **Run ▸
Launch and Attach**) debugs a Go program that runs under Delve's headless
server on another machine, in a container or on this one. Start it there with:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` runs a binary you built (with
`-gcflags="all=-N -l"` for the best stepping), and `dlv attach --headless …
<pid>` takes a program that is already running. Editora asks for the server's
address, such as `box:2345` (a port alone means this machine). When the
program was built from another folder over there, such as `/app` in a
container, give that folder next, and leave it blank when the paths are the
same: Delve then maps your project's files to that folder and back, so your
breakpoints bind and every stop opens the file here. Both answers are offered
again the next time. Editora needs no Delve of its own for this: it talks to
the server.

Delve has the program waiting until you attach; it then runs on to your
breakpoints. **Stop** takes your breakpoints out, lets the program run on and
detaches. With `--accept-multiclient` the server stays, so you can attach
again later; without it, the server ends when you stop, and ends a program it
started (`dlv debug`, `dlv exec`) with it.

A [launch.json](#launchjson-configurations) `go` configuration with
`"mode": "remote"`, a `port` and, if it is not this machine, a `host`,
attaches the same way, as in VS Code; its `substitutePath` maps the folders:

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Opening a core dump

**Debug: Open Core Dump…** (`debug.openCoreDump`, also in **Run ▸ Launch and
Attach**) opens the core file a crashed **Go**, **C**, **C++** or **Rust**
program left behind, or one made with `gcore`, as GoLand and CLion do. Pick
the core file; on Linux the program it is the memory of is named inside the
core, so Editora finds it. Otherwise, or when the program has moved since,
Editora asks for the program too. A Go core opens in [Delve](/docs/go#debugging),
the others in [CodeLLDB](/docs/rust#debugging).

The session opens stopped where the program crashed, with the signal on the
Debug window's state line, such as *Core dump: SIGSEGV…*. The stop shows the
first frame in the program's own code, not the runtime's or the C library's
frame that raised the signal, so the line drawn as the crash is your line. Every
thread is there with its call stack and variables, and
[evaluating](/docs/debugging-values#evaluating-expressions), [watches](/docs/debugging-values#watches), the
[Threads view](/docs/debugging-threads#threads-view) and [Thread Dump](/docs/debugging-threads#thread-dump) work as at any
stop.

A core is the memory of a program that has ended, so it can't run: Continue,
the steps, Run to Cursor, Jump to Line, Restart Frame and Resume Thread are
disabled, and their tooltips and the command palette say why. A
[launch.json configuration](#launchjson-configurations) that opens a core, such
as Delve's `"mode": "core"`, is treated the same way.
