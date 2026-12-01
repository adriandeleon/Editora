---
title: "Debug adapters & remote debugging"
description: "Installing each language's debug adapter, adding a debugger of your own, and debugging on a remote host, in a container or in WSL."
category: Run & debug
order: 7
---

Part of [Debugging](/docs/debugging), which starts a session, describes the Debug window and lists every debugger command.

Where each debugger comes from, how to add one of your own, and debugging a
program on another machine, in a container or in WSL.

## Installing adapters

Adapters are not bundled. Most languages' cards on **Settings → Debugging**
have an **Install…** button that downloads what is missing into your config folder:
for Java and Python, the adapter together with its language server. The same
installs are three palette commands:

| Command | Installs | Needs |
| --- | --- | --- |
| **Install: Java Language Support** (`install.javaSupport`) | jdtls and the Microsoft java-debug plugin | `tar`, and a JDK to run `jdtls` |
| **Install: Python Language Support (Pyright, debugpy)** (`install.pythonSupport`) | Pyright and debugpy | Python with `pip` for debugpy; Node.js with `npm` for Pyright |
| **Install: TypeScript / JavaScript (Node.js) Language Support** (`install.jsSupport`) | `typescript-language-server` 5.3.0 with TypeScript 5.9.3, and vscode-js-debug v1.117.0 | Node.js with `npm`, and `tar` |

The Java and Python cards on the **Settings → Debugging** page have the same
**Install…** button; the JavaScript card's **Install…** installs only
vscode-js-debug. The **Go (Delve)** card's **Install…** runs `go install` for
Delve, the **Rust, C and C++ (CodeLLDB)** card's downloads CodeLLDB, the **C#
(netcoredbg)** card's downloads netcoredbg, the **Ruby (rdbg)** card's runs
`gem install` for the debug gem, the **PHP (Xdebug)** card's downloads PHP
Debug, and the **Bash (bashdb)** card's downloads Bash Debug with its own bashdb, the
**Lua (local-lua-debugger)** card's downloads Local Lua Debugger, the
**Firefox (vscode-firefox-debug)** card's downloads vscode-firefox-debug, and
the **Elixir (ElixirLS)** card's downloads ElixirLS. Dart's debugger comes with
the Dart SDK, and PowerShell's (PowerShell Editor Services) you install
yourself, so those two cards have no Install…. See
[Debugging Go](/docs/go#debugging), [Debugging Rust](/docs/rust#debugging),
[Debugging C#](/docs/csharp#debugging), [Debugging Ruby](/docs/ruby#debugging),
[Debugging PHP](/docs/php#debugging), [Debugging Bash](/docs/shell#debugging),
[Debugging Lua](/docs/lua#debugging), [Debugging Dart](/docs/dart#debugging),
[Debugging in Firefox](/docs/javascript-typescript#debugging-in-a-browser),
[Debugging Elixir](/docs/elixir#debugging) and
[Debugging PowerShell](/docs/powershell#debugging). An install fetches only what is missing. When one tool's
runtime is missing, the others still install and the status bar names the one
that waits (debugpy installs without Node.js, for example). When Python has no
`pip`, the error says so. After a debugger installs while debugging is off, the
status bar says where to turn it on.

Editora does not install those runtimes for you. A downloaded server or adapter
is checked against a pinned SHA-256 or the one its publisher lists (Open VSX
for the java-debug plugin), and one that does not match is not installed. It
is unpacked beside the installed version and replaces it only once it is
complete, so a failed install leaves the working one in place.

To install an adapter by hand instead, the Editora repository has a helper
script for each:

- **Java**: the Microsoft java-debug plugin (layered onto `jdtls`),
  `scripts/install-java-debug.sh`. If your `jdtls` distribution already bundles
  and loads java-debug itself (Homebrew's does), Editora detects that and needs
  no second copy.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Settings → Debugging** shows one language's card at a time: pick it in
**Language**, under **Enable debugging (DAP)**. The cards every language
shares follow it. A search in Settings ignores the pick and shows the
matching settings of every language.

Each language's card has a **Detected** line, for example
*debugpy: found (/usr/bin/python3)* (the interpreter that has debugpy) or
*js-debug: not found*, also while that language's debugging is switched off.
Every card but Python's also has the adapter's path field with **Browse…** (C
and C++ use Rust's CodeLLDB path, or the **GDB path**), and every card but
Java's a switch that turns that language's
debugging on or off. While **Enable debugging (DAP)** is off, the cards are greyed and
a note says to turn it on. Python has no path field there: debugpy runs under
a Python interpreter, and the **Python interpreter (fallback for Run, Debug and
code intelligence)** is on the Python card of **Settings → LSP**, which stays
editable with debugging off. It is the Python used when a project has no
interpreter of its own, and the one that runs debugpy when the project's
interpreter cannot import it. A link at the top of the Debugging page leads
there.

![The Language picker of Settings → Debugging set to Go (Delve), and under it the Go (Delve) card: Enable Go debugging (Delve) on, an empty Delve (dlv) path field with Browse…, and Detected dlv: found (/home/ada/go/bin/dlv) with the Install button reading Installed](/screenshots/docs/debug-settings-go.png "The Go card: Delve found where go install puts it.")

![The Language picker of Settings → Debugging open, listing Java, Python, JavaScript (Node.js), Go (Delve), Rust, C and C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart and Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) and PowerShell (PowerShell Editor Services), with C# picked; behind it the C# (netcoredbg) card with its Enable switch, netcoredbg path field and an Install… button](/screenshots/docs/debug-settings-languages.png "One language at a time: the Language picker lists every language with a debugger.")

## Debug adapters of your own

Any program that speaks the Debug Adapter Protocol can debug in Editora, such
as `lldb-dap` or a language's own debugger. **Debug: Edit Debug Adapters**
(`debug.editCustomAdapters`, in **Run ▸ Debugger**) opens
`debug-adapters.json` in your [config folder](/docs/configuration#config-directory),
written with a commented example the first time. Each adapter says:

- `type`: the name a launch.json configuration uses for it. It can't be one of
  the types Editora handles itself, such as `lldb`, `node`, `chrome` or
  `bashdb`; for an adapter that names one, the status bar says so.
- `command`: the program and its arguments, as a list.
- `transport`: how Editora talks to it: `stdio` (the default), `port` (Editora
  picks a free port and puts it where the command says `{port}`), or `announce`
  (the adapter prints the port it listens on; `announce` is a pattern whose
  first group is the port).
- `languages`: the file types F5 debugs with it, such as `["zig"]`.
- `name` and `adapterID`, optional.
- `launch`: what F5 sends it, with VS Code's variables filled in. An adapter
  without one is started only from a launch.json configuration.

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

A [trusted](/docs/workspace#trusted-folders) project can bring its own in
`.editora/debug-adapters.json`; they replace yours of the same type. An entry
that can't be read is named in the status bar, and the others still work.

## Debugging on a remote host

A file in a [remote folder](/docs/remote) is debugged on its host, when that
host [may run commands](/docs/remote#allowing-a-host-to-run-commands), with
breakpoints, stepping, variables and the call stack as for a local file.
Breakpoints of a remote file are kept across reconnects. Remote is in Beta.

- **Python** runs debugpy on the host, which needs its own
  (`pip install debugpy`). The program itself runs as Run runs it there: under
  the project's virtual environment on the host, else the host's **Python for
  Run and tests**, with the project root and `src/` on `PYTHONPATH`. debugpy
  runs under the host's **Python for debugging**. The program's output reaches
  the Debug console, but it can't read typed input there.
- **JavaScript** runs vscode-js-debug and `node` on the host, from the
  script's package folder there, as Run does. The program's output reaches the
  Debug console, but it can't read typed input there.
- **Java** in a Maven or Gradle project goes through the host's `jdtls`: Debug,
  Debug Main Class, Attach (where `localhost` is the host), Debug Test, and a
  saved configuration. Editora copies its java-debug plugin to
  `~/.cache/editora` on the host. A Java file outside a project is compiled on
  the host for the debugger.

The adapters' locations can be set per host in Settings → Remote (**Python for
debugging**, **JavaScript debugger (vscode-js-debug)**, **Node.js**,
**java-debug plugin jar**). Other
languages cannot be debugged on a host yet.

A Java configuration that runs on a [deployment](/docs/deployments#debugging-on-a-deployment)
is debugged on its host too: the program starts there and the debugger attaches
through a tunnel, with breakpoints in the local files.

## Debugging in a container or WSL

A project whose tools [run in a container](/docs/remote#tools-in-a-container)
or [in a WSL distribution](/docs/remote#tools-in-wsl-windows) is debugged there,
as on a remote host: Python with the debugpy installed there (the program under
the project's virtual environment there, as Run uses it), JavaScript with
vscode-js-debug and `node` there, and Java through the jdtls running there, with
Editora's java-debug plugin copied into `~/.cache/editora`. A Java file outside
a project is compiled there for the debugger. The debugger's port inside is
reached from here whatever the container's network, through a relay that needs
`nc`, `bash` or `python3` inside (see
[Ports and debuggers](/docs/remote#ports-and-debuggers)). Containers and WSL
are part of [Remote](/docs/remote), which is in Beta.
