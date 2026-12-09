---
title: Debugging
description: "Start debugging through the Debug Adapter Protocol: the Debug window, its keys and console, and every debugger command and menu."
category: Run & debug
order: 2
---

Editora debugs [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript and TypeScript**](/docs/javascript-typescript#debugging) (Node.js and browsers),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C and C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart and Flutter**](/docs/dart#debugging) and [**Lua**](/docs/lua#debugging) through the Debug Adapter Protocol, with an IntelliJ-style Debug tool window (`M-g d` in Emacs,
Ctrl+Shift+Y in CUA and Sublime Text, Ctrl+Shift+D in VS Code, Alt+5 in
IntelliJ IDEA; ⌘ for Ctrl, and ⌘5 in IntelliJ IDEA, on macOS). Debugging
is **on by default**, and each language's debugger starts once its adapter is
found ([Installing adapters](/docs/debugging-adapters#installing-adapters)); the switch is **Enable
debugging (DAP)** in **Settings → Debugging**. A project's
`.vscode/launch.json` configurations start as VS Code starts them
([launch.json configurations](/docs/debugging-sessions#launchjson-configurations)), and any other
debugger that speaks the protocol can be added
([Debug adapters of your own](/docs/debugging-adapters#debug-adapters-of-your-own)). Several programs
can be debugged at once, each in a session of its own
([Several sessions](/docs/debugging-sessions#several-sessions)), and a [compound](/docs/debugging-sessions#compounds) starts
several together. Scripts of shells other than Bash, such as zsh or fish,
can't be debugged; [Run with Trace](/docs/run-debug#run-with-trace) shows each line of a
script as it runs.

This page starts a session and covers the Debug window and every debugger
command; sessions, breakpoints, values, threads and adapters each have a page of
their own ([More on debugging](#more-on-debugging)). Each language's own setup,
test debugging and quirks are on its page under **Languages** in the sidebar.

## Start debugging

1. **Set a breakpoint** on the line where the program should stop: click the
   strip at the left of the line numbers, or use **Debug: Toggle Breakpoint**
   (`debug.toggleBreakpoint`) on the caret's line. Its key is F9 in the VS
   Code, CUA and Sublime Text keymaps, Ctrl+F8 (⌘F8 on macOS) in the IntelliJ
   IDEA keymap, and `C-c C-b` in Emacs. A dot marks the line.
2. **Start the program** under the debugger with **Debug: Start / Continue**
   (`debug.start`): F5 in the VS Code, CUA and Sublime Text keymaps, Shift+F9
   (⌃D on macOS) in the IntelliJ IDEA keymap, and `C-c C-d d` in Emacs. It
   debugs the current file, as **Debug File** in the editor's right-click menu
   does. In a Maven or Gradle project, **Debug: Debug Main Class…**
   (`debug.mainClass`) picks a main class instead.
3. When the program reaches the breakpoint, it stops there: the line is marked,
   and the [Debug window](#the-debug-window) opens with the call stack, the
   variables and the console. Step through the code with Step Over, Step Into
   and Step Out, run on to the next breakpoint with Start / Continue, and end
   the session with Stop. The keys are in
   [Commands and menus](#commands-and-menus).

What Start / Continue runs for a file, such as a test, a web app's server or a
script, is on each language's page under **Languages**. To start a session
another way, from a launch.json configuration, a saved run configuration or a
program that is already running, see [Starting a session](/docs/debugging-sessions).

When a file cannot be debugged, the status bar says why and what to do: Python
or JavaScript debugging is turned off, debugpy was not found for the Python
interpreter, or vscode-js-debug or Node.js was not found.

## The Debug window

![A Java program paused at a breakpoint in Shelf.java with the Debug tool window below: the call stack, a variables tree with the items list unfolded, and the console](/screenshots/features/debugging.png "Paused at a breakpoint: call stack, variables and console in the Debug window.")

The Debug window has a threads and call-stack view, a lazy variables tree with
**set-value**, **watches**, an [evaluate field](/docs/debugging-values#evaluating-expressions) and a
console. While suspended, **inline
values** appear after each line and hovering a variable shows its value.
Hovering an attribute shows the whole expression: the `x` of `p.x` shows
`p.x`, not a variable named `x`. Hovering stops at a call or an index, so it
never runs code.

In Variables and watches, each row's name, value and type are coloured like
code in the current editor theme: strings, numbers, constants such as `true`,
`null` and `None`, and type names, including each element of a list or dict
value. A watch that cannot be evaluated shows the debugger's message in red
italics instead.

When the panel is wide enough, the call stack, variables, and console sit side
by side; they stack when it is narrow. A deep call stack lists its top 50
frames first, and more when you ask ([The call stack](/docs/debugging-values#the-call-stack)). The
console wraps long lines.
It is cleared at each launch and kept after the session ends, and its
right-click menu has **Clear Console**. Your keymap's Find key in the console,
or **Debug: Find in Console** (`debug.findInConsole`) from anywhere, opens a
find bar over it that searches as you type: Enter goes to the next match,
Shift+Enter to the previous one, and running the command again goes to the
next match too. It keeps the last 200,000 characters;
when older output was dropped, the Debug window's state line says so.

A spinner beside the Debug window's status turns while the before-launch build,
the session start, or the program is running, and stops while the program is
paused (at a breakpoint, a step, or Pause). Pause works only on a running
program, so it is greyed out while the program is paused, starting or being
built. In Java, Pause stops every thread of the program, and Continue resumes
them all (see [Threads in a Java program](/docs/java#threads-in-a-java-program)).
**Restart** is disabled for a debugger attached to a test or build run (its
tooltip says why); a session started with *Debug → Attach* can still be
restarted.

### Which runtime a session runs under

Beside that status, the Debug window names the runtime the debugged program
runs under, as the [Run window does](/docs/run-debug#which-runtime-a-program-runs-under): the
JDK of a Java launch, the Python that debugpy runs the script with, or the
Node.js of a JavaScript launch. The name clears when the session ends. A
session started with *Debug → Attach* shows none, because the program was
already running.

### Keys in the Debug window

Starting a session or stopping at a breakpoint never moves the keyboard focus
into the Debug window: focus stays in the editor, with the caret on the
stopped line. A stop opens the Debug window again if you closed it.

When you click into the Debug window, single keys drive the session, as in
gdb:

| Key | Action |
| --- | --- |
| `c` | Start or continue |
| `p` | Pause |
| `n` | Step over |
| `s` | Step into |
| `f` | Step out (finish) |
| `u` | Run to cursor |
| `b` | [Step back](/docs/debugging-values#stepping-backward) |
| Shift+C | [Reverse continue](/docs/debugging-values#stepping-backward) |
| Shift+K | Stop |
| Shift+R | Restart |

Stop and Restart need Shift, so a stray `k` or `r` typed in a list does nothing
to the program. The keys don't apply while you type in the evaluate field or
the console's input field.
Stepping keeps the focus in the Debug window, so you can step again and again.
A toolbar button's tooltip shows both its key in your keymap and its key in the
Debug window, for example "Step Over (F10 · in this window: N)".

### Program input in the Debug console

A debugged **Java**, **Python**, **JavaScript** or **Rust** program can read its
standard input from the Debug console, so a Python program that calls `input()` waits
for a line typed there.
The field does one of two things, and its prompt says which:

- While the program **runs**, Enter sends the line to the program (an empty
  line counts).
- While it is **paused**, Enter evaluates an expression.

The field takes your keymap's editing keys, as the
[evaluate fields](/docs/debugging-values#typing-an-expression) do.

End the input with `Ctrl+D` in the field, the console's right-click menu, or
*Debug: End Program Input (EOF)* (`debug.endProgramInput`).

In this mode Editora starts the program itself rather than leaving it to
the debugger, and stops it on Stop, Restart, a new launch, a failed launch, or
closing the window. The session ends when the program exits, after its last
output, and the console reports the exit code. A Python program's output is
unbuffered, so a prompt shows before the program waits. Lines written to stdout
and stderr at almost the same moment can appear in either order.

It is **on by default**. The switch, **Run the debugged program in the Debug
console (program input)**, is on the **Debugged programs** card of
**Settings → Debugging** (or use
*Debug: Toggle Program Input in the Debug Console*,
`debug.toggleProgramConsole`) and takes effect at the next launch. It applies
to a launched Java or Rust program, and to a Python or JavaScript program
started on this computer; a Python or JavaScript file on a remote host, in WSL or in a
container is unaffected, and so are attached sessions.

**Run the program in a Terminal tab instead**, just below it, runs that program
in a tab of the [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
tool window rather than the Debug console. Use it for a program that draws on
the screen, reads single keys or asks for a password. Its output and input are
then in that tab, which is titled *Debug: \<file\>* and stays when the program
ends. The Debug console's first line names the tab. The program's exit still
ends the session, and Stop ends the program. It is off by default and needs the
program console switch on.

With the switch off, the debugger starts a Java program itself. A program that
prints a lot then gets its output to the console well after it writes it; the
session ends, and the exit line shows, once the last of it has arrived. Until
then the Debug window's state reads *Program ended, output still arriving*. The
console still reports the program's exit code on Linux and macOS when the
program runs on this machine. On Windows, and on a remote host, in WSL or in a container, it
says "The program ended." instead. A JavaScript program's output, including
`process.stdout.write`, still reaches the console, but the program cannot read
input.

### Values and groups in the Debug console

An object in the Debug console can be opened in place, as in the Variables
tree. A line that starts with ▸ has fields: click it, or move the caret to it
and press Enter, to show them indented below it. A field with fields of its own
opens the same way, and a second click closes the value. This works for:

- An expression you evaluate in the console while the program is paused, with
  any debugger. If the debugger no longer has the value after the program
  moves on (java-debug forgets them), opening it says so.
- An object a JavaScript program logs (`console.log("user", user)`), when the
  JavaScript debugger reports the call itself: in a browser, and when you
  attach to Node.js.

When the JavaScript debugger reports a `console.log`, it also shows:

- **Groups.** The lines of `console.group()` are indented under its label,
  which you can click to fold and unfold once the group has ended.
  A `console.groupCollapsed()` group folds by itself when it ends.
- **Source.** The file and line that printed the line, after its text
  (`app.js:12`). Click it to open that line.

A Node.js program that Editora launches shows its own output as text, so
logged objects show as plain text there too. To open them in place, start the
program with `--inspect` and use [Attach to Process](/docs/debugging-sessions#attach-to-process).
Expressions you evaluate while the program is paused open in place either way.

## Commands and menus

Every debugger action is a command, so it is in the palette and can be given a
key under Settings → Keymaps.

When a file cannot be debugged because its debugger is not installed, and
Editora can install it, the file shows a banner with an **Install** button.
**Debug: Show Debug Adapter Log** (`debug.showAdapterLog`) opens what the
debugger of the last session wrote to its error output; when a session ends
because its debugger exited, the message names the debugger and adds its last
lines.

The **Run** menu grays what the window cannot use, and says why when you point
at the row:

- A row for some languages only names them: **Debug Main Class (Java)…**,
  **Attach to Remote Delve (Go)…**, **Listen for Xdebug (PHP)**, **Debug in
  Browser (JavaScript)…**, **Toggle Method Breakpoint (Java)**. It is grayed
  while a file of another language, or a session of another debugger, is in
  front. With no debuggable file and no session, the launch rows stay lit.
- The breakpoint rows are grayed in a file the debugger cannot stop in.
- While a session runs, the rows its debugger does not offer are grayed: Smart
  Step Into, the instruction steps, Restart Frame, Disassembly, Memory, Loaded
  Sources, Modules and logpoints, depending on the debugger.

| Action | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Start / continue | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Continue | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Pause | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Stop | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Stop every session ([Several sessions](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (palette) | — |
| Restart | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Step over | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Step into | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 while paused (full screen otherwise); IntelliJ: F7 |
| Step out | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Step over / into one machine instruction ([Disassembly](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (palette) | — |
| Run to cursor | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Run to cursor past every breakpoint | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Jump to line | `debug.jumpToLine` | `C-c C-d j` | — |
| Have Step Into go over a frame's code ([Don't step into](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (palette) | — |
| [Step back or reverse continue](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (palette) | — |
| Have GDB record the program ([Record Execution](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (palette) | — |
| Toggle breakpoint | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Toggle temporary breakpoint | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| Toggle [recording breakpoint](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | (palette) | — |
| Toggle method breakpoint (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Toggle field watchpoint (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| Toggle [lambda breakpoint](/docs/debugging-breakpoints#lambda-breakpoints) (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| Toggle [inline breakpoint](/docs/debugging-breakpoints#inline-breakpoints) (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (palette) | — |
| Edit breakpoint | `debug.editBreakpoint` | `C-c C-d e` | — |
| Add a [logpoint](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| Add a [triggered breakpoint](/docs/debugging-breakpoints#triggered-breakpoints) that waits for another | `debug.addTriggeredBreakpoint` | (palette) | — |
| Put the caret line's breakpoint in a [group](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | (palette) | — |
| Turn a group's breakpoints on or off | `debug.toggleBreakpointGroup` | (palette) | — |
| [Export or import breakpoints](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (palette) | — |
| Choose exception breakpoints | `debug.toggleExceptionBreakpoints` | (palette) | — |
| Give an exception filter a [condition the debugger checks](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (palette) | — |
| Stop on an exception [of a type you name](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (palette) | — |
| Show the [exception card](/docs/debugging-breakpoints#exception-card) again | `debug.showException` | (palette) | — |
| Debug the current file on its own, as **Debug File** does | `debug.debugFile` | (palette) | — |
| Debug a project main class | `debug.mainClass` | (palette) | — |
| Debug the main class the caret is on | `debug.mainClassAtCaret` | (palette) | — |
| Debug a saved run configuration | `debug.config` | (palette) | — |
| Start a [launch.json configuration](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | (palette) | — |
| Start a [compound](/docs/debugging-sessions#compounds) | `debug.startCompound` | (palette) | — |
| Make or change the project's compounds | `debug.editCompounds` | (palette) | — |
| Open [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | (palette) | — |
| Debug via build tool | `debug.viaBuild` | (palette) | — |
| Attach to a running JVM or Node.js | `debug.attach` | `C-c C-d a` | — |
| Attach to a program on this machine ([Attach to Process](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (palette) | — |
| Attach to a program under gdbserver elsewhere ([Attach to Remote Program](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (palette) | — |
| Attach to a Go program under a headless Delve ([Attach to Remote Delve](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (palette) | — |
| Attach again to the last address | `debug.reattach` | `C-c C-d S-a` | — |
| Open a [core dump](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | (palette) | — |
| [Listen for Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (palette) | — |
| Open the [Evaluate window](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Go to the [evaluate field](/docs/debugging-values#the-evaluate-field-in-variables) in Variables | `debug.focusEvaluate` | (palette) | — |
| Pin a value to the caret's line ([pinned values](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (palette) | — |
| Unpin the values on the caret's line | `debug.unpinLine` | (palette) | — |
| Show numbers as hexadecimal | `debug.toggleHex` | (palette) | — |
| Show one number in another base ([Show Value As](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (palette) | — |
| Show values without your [type renderers](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (palette) | — |
| Show every thread ([Threads view](/docs/debugging-threads#threads-view)) | `debug.threads` | (palette) | — |
| Hide or list the Go runtime's goroutines, or filter them ([Goroutines](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (palette) | — |
| Take a [thread dump](/docs/debugging-threads#thread-dump) | `debug.threadDump` | (palette) | — |
| Draw every thread's stack as one tree ([Parallel Stacks](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (palette) | — |
| Go back or forward through earlier stops ([Debug History](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (palette) | — |
| List the stops of the session | `debug.showHistory` | (palette) | — |
| Show the [Disassembly or Memory view](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`, `debug.showMemory` | (palette) | — |
| List the program's [loaded sources or modules](/docs/debugging-threads#loaded-sources-and-modules) | `debug.loadedSources`, `debug.modules` | (palette) | — |
| Turn any language's debugger on or off, except Java's and Firefox's | `debug.toggleAdapter` | (palette) | — |
| Set an adapter's path | `debug.setAdapterPath` | (palette) | — |
| Change a setting of **Settings → Debugging** | `debug.changeSetting` | (palette) | — |

The **Emacs key** column is the default Emacs keymap; **Other keymaps** gives
the chords the CUA, Sublime Text, VS Code and IntelliJ IDEA keymaps bind (— where
none does). On macOS those mostly use ⌘ for Ctrl; the
[keybindings reference](/keybindings) lists every keymap, and
[Debugger keys](/docs/keymaps#debugger-keys) compares them.

The step commands are also
buttons in the Debug window, and most debugger actions are in the **Run** menu.
Its top level has Start / Continue, Debug Main Class, Attach, Stop, Stop All
and Restart. The rest is in four submenus:

- **Launch and Attach**: Run and Debug Selected Configuration (`run.selectedConfig`, `debug.selectedConfig`), Start
  Configuration, Start Compound, Edit Compounds, Attach to Process, Attach to
  Remote Program, Attach to Remote Delve, Reattach, Open Core Dump, Listen for
  Xdebug, Debug in Browser and Attach to Browser.
- **Stepping**: Pause, stepping by line or by instruction, Smart Step Into
  ([Java](/docs/java#stepping-through-java-code)), Run to Cursor, Force Run to
  Cursor, Restart Frame, Don't Step Into This, and Record Execution, Step Back
  and Reverse Continue.
- **Breakpoints**: Toggle Breakpoint and the other kinds of breakpoint (with
  logpoints and triggered breakpoints), Edit Breakpoint, the breakpoint list,
  groups, export and import, Mute Breakpoints, the exception breakpoints and
  Add Exception Breakpoint.
- **Debugger**: Apply Code Changes, evaluate, watches, pinned values,
  hexadecimal values, Mute Type Renderers, Show Exception, Debug History, the
  Threads view, Thread Dump, Parallel Stacks, the Loaded Sources, Modules,
  Disassembly and Memory views, and Edit Debug Adapters.

## More on debugging

The rest of the debugger has pages of its own:

- [Debug sessions & attaching](/docs/debugging-sessions): several sessions at once, launch.json configurations, compounds, attaching to a running or remote program, and opening a core dump.
- [Breakpoints](/docs/debugging-breakpoints): line, conditional, logpoint, temporary, triggered, lambda, inline, method, field and exception breakpoints, and managing, grouping and sharing them.
- [Stepping & inspecting values](/docs/debugging-values): stepping, running to the cursor and stepping backward; the Variables tree, watches, evaluating expressions and the ways to view a value.
- [Threads, history & memory](/docs/debugging-threads): Debug History, the Threads view, thread dumps, Parallel Stacks, disassembly and memory, loaded sources and code without a file.
- [Debug adapters & remote debugging](/docs/debugging-adapters): installing each language's debug adapter, adding a debugger of your own, and debugging on a remote host, in a container or in WSL.

## Related pages

For sending HTTP requests from `.http` files, see the
[HTTP client](/docs/http-client). For Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen and Babashka tasks, see
[Build tools](/docs/build-tools). The first build in a folder, wrapper or
not, asks you to [trust the folder](/docs/trusted-folders) first,
because the build runs code the repository supplies; only Go builds are not
asked about, since `go build` never runs a module's code.
